package com.prankcallai.app.ai

import com.prankcallai.app.data.model.AiCharacter
import com.prankcallai.app.data.model.AiEngineResult
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.ChatTurn
import com.prankcallai.app.data.model.PersonalityIntensity
import com.prankcallai.app.data.model.ProviderStatusUi
import com.prankcallai.app.data.model.UserPreferences
import com.prankcallai.app.data.remote.AiRespondApiRequest
import com.prankcallai.app.data.remote.BackendNetworkFactory

/**
 * Coordinates the PrankCall AI 2.0 FastAPI backend (via Retrofit) with the local fallback engine
 * for Free Development Mode.
 */
class AiConversationManager(
    private val localEngine: LocalConversationEngine = LocalConversationEngine()
) {
    suspend fun fetchProviderStatus(preferences: UserPreferences): ProviderStatusUi {
        return try {
            val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
            val resp = api.getProviderStatus()
            if (resp.isSuccessful && resp.body() != null) {
                val b = resp.body()!!
                ProviderStatusUi(
                    reachable = true,
                    provider = b.provider,
                    configured = b.configured,
                    streamingSupported = b.streamingSupported,
                    streamingReady = b.streamingReady,
                    authorizedCallerIds = b.authorizedCallerIds,
                    region = b.region,
                    estimatedCostPerMinInr = b.estimatedCostPerMinInr,
                    sttConfigured = b.sttConfigured,
                    ttsConfigured = b.ttsConfigured,
                    ollamaAvailable = b.ollamaAvailable,
                    ollamaModel = b.ollamaModel,
                    missingEnvVars = b.missingEnvVars,
                    notes = b.notes,
                    statusMessage = when {
                        b.configured && b.streamingReady -> "Exotel Ready • Live AI Streaming Ready"
                        b.configured -> "Exotel Configured • Configure STT/TTS for live audio"
                        else -> "Backend Online • Exotel credentials missing (Dev Mode active)"
                    }
                )
            } else {
                ProviderStatusUi(
                    reachable = false,
                    statusMessage = "Backend responded HTTP ${resp.code()}"
                )
            }
        } catch (e: Exception) {
            ProviderStatusUi(
                reachable = false,
                statusMessage = "Backend offline — Free Development Mode works locally"
            )
        }
    }

    suspend fun generateOpening(
        character: AiCharacter,
        friendName: String,
        language: CallLanguage
    ): AiEngineResult {
        return AiEngineResult(
            text = localEngine.buildOpeningLine(character, friendName, language),
            provider = "local-ai-disclosure",
            resolvedCharacter = character
        )
    }

    suspend fun generateResponse(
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
    ): AiEngineResult {
        if (useBackend) {
            try {
                val api = BackendNetworkFactory.createApi(preferences.backendBaseUrl, preferences.apiAuthToken)
                val mappedHistory = history.takeLast(12).map {
                    mapOf("role" to it.sender.role, "content" to it.text)
                }
                val resp = api.aiRespond(
                    AiRespondApiRequest(
                        callId = remoteCallId,
                        characterId = character.id,
                        recipientName = friendName,
                        language = language.apiValue,
                        scenario = scenario,
                        history = mappedHistory,
                        userMessage = userMessage
                    )
                )
                if (resp.isSuccessful && resp.body() != null) {
                    val b = resp.body()!!
                    if (b.response.isNotBlank() && !excludedReplies.contains(b.response)) {
                        return AiEngineResult(
                            text = b.response,
                            provider = b.provider,
                            resolvedCharacter = character,
                            shouldEndCall = b.shouldEndCall,
                            optOutRequested = b.optOutRequested
                        )
                    }
                }
            } catch (_: Exception) {
                // Fall back to local engine in Free Dev Mode when backend is unreachable.
            }
        }

        val low = userMessage.lowercase()
        val optOut = listOf("stop calling", "don't call", "wrong number", "opt out", "வேண்டாம்", "போன் பண்ணாத")
            .any { low.contains(it) }
        if (optOut) {
            val bye = when (language) {
                CallLanguage.TAMIL -> "தொந்தரவு செய்ததற்கு மன்னிக்கவும்! உங்கள் எண்ணை நீக்கிவிடுகிறேன். வணக்கம்!"
                CallLanguage.THANGLISH -> "Sorry to bother you! Unga number-ai opt-out list-la add panren. Bye!"
                CallLanguage.ENGLISH -> "Sorry to bother you! I will add your number to the opt-out list immediately. Goodbye!"
            }
            return AiEngineResult(
                text = bye,
                provider = "safety-opt-out",
                resolvedCharacter = character,
                shouldEndCall = true,
                optOutRequested = true
            )
        }

        val fallback = localEngine.generateReply(
            character = character,
            friendName = friendName,
            language = language,
            history = history,
            userMessage = userMessage,
            intensity = intensity,
            excludedReplies = excludedReplies
        )
        return AiEngineResult(
            text = fallback,
            provider = "local-dev-ai",
            resolvedCharacter = character
        )
    }
}
