package com.prankcallai.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.prankcallai.app.PrankCallApplication
import com.prankcallai.app.ai.CharacterCatalog
import com.prankcallai.app.data.model.AiCharacter
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.ChatTurn
import com.prankcallai.app.data.model.PrankCallConfig
import com.prankcallai.app.data.model.RealCallState
import com.prankcallai.app.data.model.Sender
import com.prankcallai.app.data.model.UserPreferences
import com.prankcallai.app.data.remote.BackendNetworkFactory
import com.prankcallai.app.data.repository.RemoteCallStartResult
import com.prankcallai.app.voice.SoundEffectPlayer
import com.prankcallai.app.voice.SpeechInputManager
import com.prankcallai.app.voice.TtsManager
import com.prankcallai.app.voice.VoiceOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.WebSocket

data class LiveCallState(
    val localCallDbId: Long? = null,
    val remoteCallId: String = "",
    val providerCallSid: String? = null,
    val providerRawStatus: String? = null,
    val mode: AppMode = AppMode.FREE_DEV_MODE,
    val callState: RealCallState = RealCallState.IDLE,
    val config: PrankCallConfig = PrankCallConfig(),
    val activeCharacter: AiCharacter = CharacterCatalog.allCharacters.first(),
    val activeCallerId: String = "DEV-LOCAL-AI",
    val elapsedSeconds: Long = 0L,
    val estimatedCostInr: Double? = null,
    val actualCostInr: Double? = null,
    val isMuted: Boolean = false,
    val isGenerating: Boolean = false,
    val activeProviderLabel: String = "local-dev-ai",
    val latestSpeechText: String = "",
    val failureReason: String? = null,
    val providerMissingError: Boolean = false,
    val messages: List<ChatTurn> = emptyList(),
    val timelineEvents: List<String> = emptyList(),
    val bannerMessage: String? = null
)

class CallViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as PrankCallApplication).repository

    val ttsManager = TtsManager(application)
    val soundPlayer = SoundEffectPlayer(application)
    val speechInputManager = SpeechInputManager(application) { recognizedText ->
        sendDevUserMessage(recognizedText)
    }

    val isSpeaking: StateFlow<Boolean> = ttsManager.isSpeaking
    val isListening: StateFlow<Boolean> = speechInputManager.isListening
    val partialSpeechText: StateFlow<String> = speechInputManager.partialText
    val speechError: StateFlow<String?> = speechInputManager.errorMessage
    val ttsStatus: StateFlow<String?> = ttsManager.statusMessage
    val availableVoices: StateFlow<List<VoiceOption>> = ttsManager.availableVoices

    private val _state = MutableStateFlow(LiveCallState())
    val state: StateFlow<LiveCallState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var pollJob: Job? = null
    private var activeWebSocket: WebSocket? = null
    private var cachedPrefs: UserPreferences = UserPreferences()
    private val excludedReplies = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repository.preferencesFlow.collect { cachedPrefs = it }
        }
    }

    fun startCall(config: PrankCallConfig) {
        cleanupJobs()
        excludedReplies.clear()

        val resolved = CharacterCatalog.resolveForCall(config.characterId)
        val normalized = config.copy(
            recipientName = config.recipientName.trim().ifEmpty { "Friend" }
        )

        if (config.mode == AppMode.REAL_CALL_MODE) {
            startRealOutboundCall(normalized, resolved)
        } else {
            startFreeDevSession(normalized, resolved)
        }
    }

    private fun startRealOutboundCall(config: PrankCallConfig, character: AiCharacter) {
        val callerDisplay = config.selectedCallerId.ifBlank { cachedPrefs.preferredCallerId }.ifBlank { "Pending server ExoPhone" }
        _state.value = LiveCallState(
            mode = AppMode.REAL_CALL_MODE,
            callState = RealCallState.VALIDATING,
            config = config,
            activeCharacter = character,
            activeCallerId = callerDisplay,
            activeProviderLabel = "exotel",
            latestSpeechText = "Validating consent, E.164 number, and authorized caller ID with backend…",
            timelineEvents = listOf("VALIDATING • Checking consent & phone format")
        )

        viewModelScope.launch {
            val prefs = repository.preferencesFlow.first()
            cachedPrefs = prefs

            if (!config.aiDisclosureConfirmed || !config.recipientConsentConfirmed) {
                failCall("Both AI disclosure and recipient consent confirmations are required before dialing.")
                return@launch
            }
            if (!config.isPhoneValid()) {
                failCall("Enter a valid mobile number in E.164 format (e.g., +919876543210).")
                return@launch
            }

            _state.update {
                it.copy(
                    callState = RealCallState.INITIATING,
                    latestSpeechText = "Sending real outbound call request to FastAPI → Exotel…",
                    timelineEvents = it.timelineEvents + "INITIATING • Calling POST /api/calls/initiate"
                )
            }

            when (val result = repository.initiateRemoteCall(config, prefs)) {
                is RemoteCallStartResult.Success -> {
                    val call = result.call
                    val mappedState = RealCallState.fromApi(call.status)
                    val localId = repository.startLocalCallRecord(
                        remoteCallId = call.callId,
                        mode = AppMode.REAL_CALL_MODE,
                        characterName = call.characterName,
                        friendNickname = call.recipientName,
                        recipientNumber = call.recipientNumber,
                        callerId = call.callerId,
                        scenario = call.scenario,
                        language = config.language,
                        initialStatus = mappedState.name,
                        consentToTranscribe = config.consentToTranscribe,
                        estimatedCostInr = call.estimatedCostInr
                    )

                    _state.update {
                        it.copy(
                            localCallDbId = localId,
                            remoteCallId = call.callId,
                            providerCallSid = call.providerCallSid,
                            providerRawStatus = call.providerRawStatus,
                            activeCallerId = call.callerId,
                            callState = mappedState,
                            estimatedCostInr = call.estimatedCostInr,
                            actualCostInr = call.actualCostInr,
                            latestSpeechText = "Provider accepted call (SID: ${call.providerCallSid ?: "pending"}). Waiting for real network status…",
                            timelineEvents = it.timelineEvents + "${mappedState.name} • Exotel SID=${call.providerCallSid ?: "n/a"}"
                        )
                    }
                    soundPlayer.playRingTone(prefs.soundEffectsEnabled)
                    startDurationTimer()
                    connectCallWebSocket(call.callId, prefs)
                    startProviderStatusPolling(call.callId, prefs)
                }

                is RemoteCallStartResult.Failure -> {
                    val localId = repository.startLocalCallRecord(
                        remoteCallId = "",
                        mode = AppMode.REAL_CALL_MODE,
                        characterName = character.name,
                        friendNickname = config.recipientName,
                        recipientNumber = config.fullE164Number,
                        callerId = callerDisplay,
                        scenario = config.scenario,
                        language = config.language,
                        initialStatus = RealCallState.FAILED.name,
                        consentToTranscribe = false,
                        estimatedCostInr = null
                    )
                    repository.finishCallRecord(localId, 0L, RealCallState.FAILED.name)
                    failCall(result.errorMessage, providerMissing = result.providerMissing)
                }
            }
        }
    }

    private fun startFreeDevSession(config: PrankCallConfig, character: AiCharacter) {
        _state.value = LiveCallState(
            mode = AppMode.FREE_DEV_MODE,
            callState = RealCallState.AI_GREETING,
            config = config,
            activeCharacter = character,
            activeCallerId = "DEV-LOCAL-AI",
            estimatedCostInr = 0.0,
            activeProviderLabel = "local-dev-ai",
            latestSpeechText = "Starting Free Development Mode (no real phone call placed)…",
            timelineEvents = listOf("AI_GREETING • Free Development Mode (₹0 • local AI & TTS)")
        )

        viewModelScope.launch {
            val prefs = repository.preferencesFlow.first()
            cachedPrefs = prefs

            val localId = repository.startLocalCallRecord(
                remoteCallId = "",
                mode = AppMode.FREE_DEV_MODE,
                characterName = character.name,
                friendNickname = config.recipientName,
                recipientNumber = config.fullE164Number.ifEmpty { "LOCAL-TEST" },
                callerId = "DEV-LOCAL-AI",
                scenario = config.scenario,
                language = config.language,
                initialStatus = RealCallState.AI_GREETING.name,
                consentToTranscribe = config.consentToTranscribe,
                estimatedCostInr = 0.0
            )
            val opening = repository.generateOpeningLine(character, config.recipientName, config.language)
            repository.saveMessageIfConsented(localId, config.consentToTranscribe, Sender.AI, opening.text)

            _state.update {
                it.copy(
                    localCallDbId = localId,
                    callState = RealCallState.SPEAKING,
                    latestSpeechText = opening.text,
                    messages = listOf(ChatTurn(sender = Sender.AI, text = opening.text, provider = opening.provider)),
                    timelineEvents = it.timelineEvents + "SPEAKING • AI disclosed itself in greeting"
                )
            }
            startDurationTimer()
            speakLine(opening.text, character, config.language)
            delay(400)
            _state.update {
                if (it.callState == RealCallState.SPEAKING) it.copy(callState = RealCallState.LISTENING) else it
            }
        }
    }

    fun sendDevUserMessage(rawText: String) {
        val current = _state.value
        val text = rawText.trim()
        if (current.mode != AppMode.FREE_DEV_MODE || text.isEmpty() || current.callState.isTerminal) return

        ttsManager.stop()
        speechInputManager.clearError()

        val userTurn = ChatTurn(sender = Sender.USER, text = text)
        _state.update {
            it.copy(
                messages = it.messages + userTurn,
                callState = RealCallState.THINKING,
                isGenerating = true,
                latestSpeechText = "Thinking…",
                timelineEvents = (it.timelineEvents + "LISTENING • \"$text\"").takeLast(12)
            )
        }

        viewModelScope.launch {
            val localId = current.localCallDbId
            if (localId != null) {
                repository.saveMessageIfConsented(localId, current.config.consentToTranscribe, Sender.USER, text)
            }
            delay(cachedPrefs.aiResponseDelayMs.toLong())

            val result = repository.generateAiReply(
                remoteCallId = current.remoteCallId.ifBlank { null },
                character = current.activeCharacter,
                friendName = current.config.recipientName,
                language = current.config.language,
                scenario = current.config.scenario,
                history = _state.value.messages,
                userMessage = text,
                intensity = current.config.intensity,
                preferences = cachedPrefs,
                useBackend = true,
                excludedReplies = excludedReplies
            )

            if (localId != null) {
                repository.saveMessageIfConsented(localId, current.config.consentToTranscribe, Sender.AI, result.text)
            }
            if (result.optOutRequested && current.config.isPhoneValid()) {
                repository.addOptOut(current.config.fullE164Number, "Refusal detected during dev test", cachedPrefs)
            }

            _state.update {
                it.copy(
                    isGenerating = false,
                    activeProviderLabel = result.provider,
                    callState = if (result.shouldEndCall) RealCallState.COMPLETED else RealCallState.SPEAKING,
                    latestSpeechText = result.text,
                    messages = it.messages + ChatTurn(sender = Sender.AI, text = result.text, provider = result.provider),
                    timelineEvents = (it.timelineEvents + "${if (result.shouldEndCall) "COMPLETED" else "SPEAKING"} • ${result.provider}").takeLast(12)
                )
            }
            speakLine(result.text, current.activeCharacter, current.config.language)

            if (result.shouldEndCall) {
                timerJob?.cancel()
                localId?.let { repository.finishCallRecord(it, _state.value.elapsedSeconds, RealCallState.COMPLETED.name) }
            }
        }
    }

    fun retryDevResponse() {
        val current = _state.value
        if (current.mode != AppMode.FREE_DEV_MODE || current.callState.isTerminal || current.isGenerating) return
        current.messages.lastOrNull { it.sender == Sender.AI }?.let { excludedReplies.add(it.text) }
        val lastUser = current.messages.lastOrNull { it.sender == Sender.USER }?.text ?: "Tell me a different joke!"
        sendDevUserMessage(lastUser)
    }

    fun startMicListening() {
        if (_state.value.mode != AppMode.FREE_DEV_MODE || _state.value.callState.isTerminal) return
        ttsManager.stop()
        speechInputManager.startListening(_state.value.config.language, preferOffline = false)
    }

    fun stopMicListening() = speechInputManager.stopListening()

    fun onMicPermissionDenied() {
        _state.update { it.copy(bannerMessage = "Microphone permission denied. Type your message below to continue testing.") }
    }

    fun toggleMute() {
        val next = !_state.value.isMuted
        if (next) ttsManager.stop()
        _state.update { it.copy(isMuted = next) }
    }

    fun endCall() {
        val current = _state.value
        if (current.callState.isTerminal || current.callState == RealCallState.IDLE) return

        cleanupJobs()
        soundPlayer.playEndCallTone(cachedPrefs.soundEffectsEnabled)

        val finalElapsed = current.elapsedSeconds
        _state.update {
            it.copy(
                callState = RealCallState.COMPLETED,
                latestSpeechText = if (it.mode == AppMode.REAL_CALL_MODE) {
                    "Ending real call via backend…"
                } else {
                    "Free Development Mode session ended & saved to History."
                },
                timelineEvents = (it.timelineEvents + "COMPLETED • Ended by user").takeLast(12)
            )
        }

        viewModelScope.launch {
            current.localCallDbId?.let { repository.finishCallRecord(it, finalElapsed, RealCallState.COMPLETED.name) }
            if (current.mode == AppMode.REAL_CALL_MODE && current.remoteCallId.isNotBlank()) {
                val res = repository.endRemoteCall(current.remoteCallId, cachedPrefs)
                if (res != null && res.providerStreamClosed == false) {
                    _state.update {
                        it.copy(
                            bannerMessage = "Marked completed locally. Note: Exotel Voice v1 ends live bot calls when the Voicebot WebSocket attaches."
                        )
                    }
                }
            }
        }
    }

    fun previewVoice(character: AiCharacter, language: CallLanguage) {
        val line = (character.greetings[language] ?: character.greetings[CallLanguage.ENGLISH].orEmpty())
            .replace("{friend}", "Friend")
        speakLine(line, character, language)
    }

    fun resetToIdle() {
        cleanupJobs()
        _state.value = LiveCallState()
    }

    fun dismissBanner() {
        _state.update { it.copy(bannerMessage = null) }
        speechInputManager.clearError()
        ttsManager.clearStatusMessage()
    }

    private fun failCall(reason: String, providerMissing: Boolean = false) {
        cleanupJobs()
        _state.update {
            it.copy(
                callState = RealCallState.FAILED,
                failureReason = reason,
                providerMissingError = providerMissing,
                latestSpeechText = reason,
                timelineEvents = (it.timelineEvents + "FAILED • $reason").takeLast(12)
            )
        }
    }

    private fun connectCallWebSocket(callId: String, prefs: UserPreferences) {
        activeWebSocket?.cancel()
        activeWebSocket = BackendNetworkFactory.connectCallSocket(
            baseUrl = prefs.backendBaseUrl,
            apiKey = prefs.apiAuthToken,
            callId = callId,
            onEvent = { ev ->
                val remoteCall = ev.call
                val newState = RealCallState.fromApi(ev.status ?: remoteCall?.status)
                _state.update { current ->
                    val updatedEvents = if (!ev.detail.isNullOrBlank()) {
                        (current.timelineEvents + "${newState.name} • ${ev.detail}").takeLast(12)
                    } else {
                        current.timelineEvents
                    }
                    current.copy(
                        callState = if (newState != RealCallState.IDLE) newState else current.callState,
                        providerRawStatus = remoteCall?.providerRawStatus ?: current.providerRawStatus,
                        actualCostInr = remoteCall?.actualCostInr ?: current.actualCostInr,
                        latestSpeechText = ev.text ?: ev.detail ?: current.latestSpeechText,
                        timelineEvents = updatedEvents
                    )
                }
                if (newState.isTerminal) {
                    viewModelScope.launch {
                        _state.value.localCallDbId?.let {
                            repository.finishCallRecord(it, _state.value.elapsedSeconds, newState.name)
                        }
                    }
                    cleanupJobs()
                }
            },
            onFailure = { /* Polling loop continues gracefully */ }
        )
    }

    private fun startProviderStatusPolling(callId: String, prefs: UserPreferences) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (!_state.value.callState.isTerminal) {
                delay(4000)
                val remote = repository.pollRemoteCallStatus(callId, prefs) ?: continue
                val next = RealCallState.fromApi(remote.status)
                val transcripts = remote.transcript.orEmpty().map {
                    ChatTurn(
                        sender = if (it.speaker == "AI") Sender.AI else Sender.USER,
                        text = it.text,
                        provider = it.provider ?: "exotel"
                    )
                }
                _state.update { current ->
                    current.copy(
                        callState = next,
                        providerRawStatus = remote.providerRawStatus,
                        actualCostInr = remote.actualCostInr,
                        messages = if (transcripts.isNotEmpty()) transcripts else current.messages
                    )
                }
                if (next.isTerminal) {
                    _state.value.localCallDbId?.let {
                        repository.finishCallRecord(it, remote.durationSec.toLong().coerceAtLeast(_state.value.elapsedSeconds), next.name)
                    }
                    cleanupJobs()
                    break
                }
            }
        }
    }

    private fun speakLine(text: String, character: AiCharacter, language: CallLanguage) {
        ttsManager.speak(
            text = text,
            language = language,
            characterPitch = character.voicePitch,
            characterRate = character.voiceRate,
            userSpeedMultiplier = cachedPrefs.speechSpeed,
            preferredVoiceName = cachedPrefs.selectedVoiceName,
            muted = _state.value.isMuted
        )
    }

    private fun startDurationTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (!_state.value.callState.isTerminal && _state.value.callState != RealCallState.IDLE) {
                delay(1000)
                _state.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    private fun cleanupJobs() {
        timerJob?.cancel()
        pollJob?.cancel()
        activeWebSocket?.cancel()
        activeWebSocket = null
        ttsManager.stop()
        speechInputManager.cancel()
    }

    override fun onCleared() {
        cleanupJobs()
        ttsManager.shutdown()
        speechInputManager.destroy()
        soundPlayer.release()
        super.onCleared()
    }
}
