package com.prankcallai.app.data.repository

import com.google.gson.Gson
import com.prankcallai.app.ai.AiConversationManager
import com.prankcallai.app.ai.CharacterCatalog
import com.prankcallai.app.data.local.AppDatabase
import com.prankcallai.app.data.local.CallEntity
import com.prankcallai.app.data.local.CharacterEntity
import com.prankcallai.app.data.local.MessageEntity
import com.prankcallai.app.data.local.UserPreferencesRepository
import com.prankcallai.app.data.model.AiCharacter
import com.prankcallai.app.data.model.AiEngineResult
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.CallHistoryItem
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.ChatTurn
import com.prankcallai.app.data.model.PersonalityIntensity
import com.prankcallai.app.data.model.PrankCallConfig
import com.prankcallai.app.data.model.ProviderStatusUi
import com.prankcallai.app.data.model.Sender
import com.prankcallai.app.data.model.UserPreferences
import com.prankcallai.app.data.remote.BackendNetworkFactory
import com.prankcallai.app.data.remote.CallApiResponse
import com.prankcallai.app.data.remote.EndCallApiRequest
import com.prankcallai.app.data.remote.InitiateCallApiRequest
import com.prankcallai.app.data.remote.OptOutApiItem
import com.prankcallai.app.data.remote.OptOutApiRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed class RemoteCallStartResult {
    data class Success(val call: CallApiResponse) : RemoteCallStartResult()
    data class Failure(val errorMessage: String, val providerMissing: Boolean = false) : RemoteCallStartResult()
}

class PrankCallRepository(
    private val database: AppDatabase,
    private val preferencesRepository: UserPreferencesRepository,
    val aiManager: AiConversationManager = AiConversationManager()
) {
    private val gson = Gson()

    val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow
    val totalCallCountFlow: Flow<Int> = database.callDao().observeTotalCallCount()

    val callHistoryFlow: Flow<List<CallHistoryItem>> =
        database.callDao().observeAllCalls().map { calls ->
            calls.map { call ->
                val messages = if (call.consentToTranscribe) {
                    database.messageDao().getMessagesForCall(call.id).map { entity ->
                        ChatTurn(
                            id = entity.id,
                            sender = if (entity.sender == Sender.AI.dbValue) Sender.AI else Sender.USER,
                            text = entity.message,
                            timestamp = entity.timestamp
                        )
                    }
                } else {
                    emptyList()
                }
                CallHistoryItem(
                    id = call.id,
                    remoteCallId = call.remoteCallId,
                    mode = AppMode.fromStored(call.mode),
                    characterName = call.characterName,
                    friendNickname = call.friendNickname,
                    recipientNumber = call.recipientNumber,
                    callerId = call.callerId,
                    scenario = call.scenario,
                    startTime = call.startTime,
                    durationSeconds = call.duration,
                    language = CallLanguage.fromStored(call.language),
                    status = call.status,
                    consentToTranscribe = call.consentToTranscribe,
                    estimatedCostInr = call.estimatedCostInr,
                    messages = messages
                )
            }
        }

    suspend fun seedCharactersIfNeeded() {
        val entities = CharacterCatalog.allCharacters.map {
            CharacterEntity(
                id = it.id,
                name = it.name,
                personality = it.personality,
                language = it.defaultLanguage.apiValue
            )
        }
        database.characterDao().upsertAll(entities)
    }

    suspend fun initiateRemoteCall(
        config: PrankCallConfig,
        preferences: UserPreferences
    ): RemoteCallStartResult {
        return try {
            val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
            val resp = api.initiateCall(
                InitiateCallApiRequest(
                    recipientNumber = config.fullE164Number,
                    recipientName = config.recipientName.trim().ifEmpty { "Friend" },
                    characterId = config.characterId,
                    language = config.language.apiValue,
                    scenario = config.scenario,
                    callerId = config.selectedCallerId.ifBlank { preferences.preferredCallerId }.ifBlank { null },
                    durationLimitSec = config.durationLimitSec,
                    mode = config.mode.apiValue,
                    aiDisclosureConfirmed = config.aiDisclosureConfirmed,
                    recipientConsentConfirmed = config.recipientConsentConfirmed,
                    consentToTranscribe = config.consentToTranscribe
                )
            )
            if (resp.isSuccessful && resp.body() != null) {
                RemoteCallStartResult.Success(resp.body()!!)
            } else {
                val rawErr = resp.errorBody()?.string().orEmpty()
                val msg = extractErrorMessage(rawErr, resp.code())
                RemoteCallStartResult.Failure(
                    errorMessage = msg,
                    providerMissing = resp.code() == 503 || rawErr.contains("REAL_CALL_PROVIDER_NOT_CONFIGURED")
                )
            }
        } catch (e: Exception) {
            RemoteCallStartResult.Failure(
                errorMessage = "Could not connect to backend (${preferences.backendBaseUrl}): ${e.message}"
            )
        }
    }

    suspend fun pollRemoteCallStatus(callId: String, preferences: UserPreferences): CallApiResponse? {
        return try {
            val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
            val resp = api.getCallStatus(callId, syncProvider = true)
            if (resp.isSuccessful) resp.body() else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun endRemoteCall(callId: String, preferences: UserPreferences, reason: String = "Ended by user"): CallApiResponse? {
        return try {
            val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
            val resp = api.endCall(EndCallApiRequest(callId = callId, reason = reason))
            if (resp.isSuccessful) resp.body() else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchOptOuts(preferences: UserPreferences): List<OptOutApiItem> {
        return try {
            val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
            val resp = api.listOptOuts()
            if (resp.isSuccessful) resp.body()?.optOuts.orEmpty() else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun addOptOut(phoneE164: String, reason: String, preferences: UserPreferences): Boolean {
        return try {
            val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
            api.addOptOut(OptOutApiRequest(phoneNumber = phoneE164, reason = reason)).isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    suspend fun removeOptOut(phoneE164: String, preferences: UserPreferences): Boolean {
        return try {
            val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
            api.removeOptOut(phoneE164).isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    suspend fun startLocalCallRecord(
        remoteCallId: String,
        mode: AppMode,
        characterName: String,
        friendNickname: String,
        recipientNumber: String,
        callerId: String,
        scenario: String,
        language: CallLanguage,
        initialStatus: String,
        consentToTranscribe: Boolean,
        estimatedCostInr: Double?
    ): Long {
        return database.callDao().insertCall(
            CallEntity(
                remoteCallId = remoteCallId,
                mode = mode.apiValue,
                characterName = characterName,
                friendNickname = friendNickname,
                recipientNumber = recipientNumber,
                callerId = callerId,
                scenario = scenario,
                startTime = System.currentTimeMillis(),
                duration = 0L,
                language = language.apiValue,
                status = initialStatus,
                consentToTranscribe = consentToTranscribe,
                estimatedCostInr = estimatedCostInr
            )
        )
    }

    suspend fun saveMessageIfConsented(callId: Long, consent: Boolean, sender: Sender, text: String) {
        if (!consent || text.isBlank()) return
        database.messageDao().insertMessage(
            MessageEntity(
                callId = callId,
                sender = sender.dbValue,
                message = text,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun finishCallRecord(callId: Long, durationSeconds: Long, status: String) {
        database.callDao().finishCall(callId, durationSeconds, status)
    }

    suspend fun deleteCall(callId: Long) {
        database.messageDao().deleteMessagesForCall(callId)
        database.callDao().deleteCall(callId)
    }

    suspend fun clearAllHistory(preferences: UserPreferences? = null) {
        database.messageDao().deleteAllMessages()
        database.callDao().deleteAllCalls()
        if (preferences != null) {
            try {
                BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
                    .clearAllHistory()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun fetchProviderStatus(preferences: UserPreferences): ProviderStatusUi =
        aiManager.fetchProviderStatus(preferences)

    suspend fun generateOpeningLine(
        character: AiCharacter,
        friendName: String,
        language: CallLanguage
    ): AiEngineResult = aiManager.generateOpening(character, friendName, language)

    suspend fun generateAiReply(
        remoteCallId: String?,
        character: AiCharacter,
        friendName: String,
        language: CallLanguage,
        scenario: String,
        history: List<ChatTurn>,
        userMessage: String,
        intensity: PersonalityIntensity,
        preferences: UserPreferences,
        useBackend: Boolean,
        excludedReplies: Set<String> = emptySet()
    ): AiEngineResult = aiManager.generateResponse(
        remoteCallId, character, friendName, language, scenario, history, userMessage, intensity, preferences, useBackend, excludedReplies
    )

    private fun extractErrorMessage(raw: String, code: Int): String {
        if (raw.isBlank()) return "Server error HTTP $code"
        return try {
            val map = gson.fromJson(raw, Map::class.java)
            val detail = map["detail"]
            when (detail) {
                is String -> detail
                is Map<*, *> -> (detail["message"] ?: detail["error"] ?: raw).toString()
                else -> raw.take(240)
            }
        } catch (_: Exception) {
            raw.take(240)
        }
    }

    // Preferences setters
    suspend fun setDefaultMode(mode: AppMode) = preferencesRepository.setDefaultMode(mode)
    suspend fun setDefaultLanguage(language: CallLanguage) = preferencesRepository.setDefaultLanguage(language)
    suspend fun setDefaultCountryCode(code: String) = preferencesRepository.setDefaultCountryCode(code)
    suspend fun setSelectedVoiceName(voiceName: String) = preferencesRepository.setSelectedVoiceName(voiceName)
    suspend fun setSpeechSpeed(speed: Float) = preferencesRepository.setSpeechSpeed(speed)
    suspend fun setAiResponseDelayMs(delayMs: Int) = preferencesRepository.setAiResponseDelayMs(delayMs)
    suspend fun setSoundEffectsEnabled(enabled: Boolean) = preferencesRepository.setSoundEffectsEnabled(enabled)
    suspend fun setDarkThemeEnabled(enabled: Boolean) = preferencesRepository.setDarkThemeEnabled(enabled)
    suspend fun setBackendBaseUrl(url: String) = preferencesRepository.setBackendBaseUrl(url)
    suspend fun setApiAuthToken(token: String) = preferencesRepository.setApiAuthToken(token)
    suspend fun setPreferredCallerId(callerId: String) = preferencesRepository.setPreferredCallerId(callerId)
    suspend fun setConsentToTranscribeDefault(enabled: Boolean) = preferencesRepository.setConsentToTranscribeDefault(enabled)
}
