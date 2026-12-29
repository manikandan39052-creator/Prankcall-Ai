package com.prankcallai.app.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.prankcallai.app.data.model.CallLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceOption(
    val name: String,
    val label: String,
    val localeTag: String
)

class TtsManager(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    _isReady.value = true
                    refreshAvailableVoices()
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            _statusMessage.value = "Speech playback interrupted; captions remain visible."
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                            _statusMessage.value = "Voice output unavailable on this device; reading captions instead."
                        }
                    })
                } else {
                    _isReady.value = false
                    _statusMessage.value = "Text-to-Speech engine unavailable. Install Google Speech Services for audio."
                }
            }
        } catch (_: Exception) {
            _isReady.value = false
            _statusMessage.value = "Text-to-Speech could not initialize; captions mode is active."
        }
    }

    private fun refreshAvailableVoices() {
        val engine = tts ?: return
        try {
            val voices = engine.voices.orEmpty()
                .filter { voice ->
                    val lang = voice.locale.language.lowercase()
                    lang == "en" || lang == "ta"
                }
                .sortedWith(compareBy({ it.locale.language }, { it.name }))
                .take(20)
                .map { voice ->
                    VoiceOption(
                        name = voice.name,
                        label = formatVoiceLabel(voice),
                        localeTag = voice.locale.toLanguageTag()
                    )
                }
            _availableVoices.value = voices
        } catch (_: Exception) {
            _availableVoices.value = emptyList()
        }
    }

    private fun formatVoiceLabel(voice: Voice): String {
        val langName = voice.locale.displayLanguage.ifEmpty { voice.locale.language }
        val country = voice.locale.displayCountry
        val tag = if (country.isNotEmpty()) "$langName ($country)" else langName
        val shortName = voice.name.substringAfterLast("-").take(14)
        return "$tag • $shortName"
    }

    fun speak(
        text: String,
        language: CallLanguage,
        characterPitch: Float,
        characterRate: Float,
        userSpeedMultiplier: Float,
        preferredVoiceName: String,
        muted: Boolean
    ) {
        if (muted || text.isBlank()) {
            stop()
            return
        }
        val engine = tts
        if (!isInitialized || engine == null) {
            _statusMessage.value = "Voice engine warming up — showing text caption."
            return
        }

        try {
            selectBestVoiceOrLocale(engine, language, preferredVoiceName)
            engine.setPitch(characterPitch.coerceIn(0.65f, 1.45f))
            engine.setSpeechRate((characterRate * userSpeedMultiplier).coerceIn(0.6f, 1.6f))

            val utteranceId = UUID.randomUUID().toString()
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (_: Exception) {
            _isSpeaking.value = false
            _statusMessage.value = "Could not play audio on this device; captions are still live."
        }
    }

    private fun selectBestVoiceOrLocale(
        engine: TextToSpeech,
        language: CallLanguage,
        preferredVoiceName: String
    ) {
        val voices = try { engine.voices.orEmpty() } catch (_: Exception) { emptySet() }

        if (preferredVoiceName.isNotBlank()) {
            val chosen = voices.firstOrNull { it.name == preferredVoiceName }
            if (chosen != null) {
                engine.voice = chosen
                return
            }
        }

        val targetLocale = when (language) {
            CallLanguage.TAMIL -> Locale("ta", "IN")
            CallLanguage.THANGLISH -> Locale("en", "IN")
            CallLanguage.ENGLISH -> Locale("en", "IN")
        }

        val result = engine.setLanguage(targetLocale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (language == CallLanguage.TAMIL) {
                _statusMessage.value = "Tamil voice pack not installed; falling back to available English voice."
            }
            val fallbackRes = engine.setLanguage(Locale.US)
            if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.getDefault()
            }
        } else {
            _statusMessage.value = null
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isInitialized = false
        _isReady.value = false
        _isSpeaking.value = false
    }
}
