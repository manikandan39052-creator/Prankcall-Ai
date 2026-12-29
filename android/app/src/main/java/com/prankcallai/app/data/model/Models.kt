package com.prankcallai.app.data.model

enum class AppMode(val apiValue: String, val label: String, val shortLabel: String) {
    FREE_DEV_MODE("DEV_MODE", "Free Development Mode", "DEV MODE"),
    REAL_CALL_MODE("REAL_CALL", "Real Call Mode (Paid Telecom)", "REAL CALL");

    companion object {
        fun fromStored(value: String): AppMode {
            return entries.firstOrNull {
                it.name.equals(value, ignoreCase = true) || it.apiValue.equals(value, ignoreCase = true)
            } ?: FREE_DEV_MODE
        }
    }
}

enum class RealCallState(val displayLabel: String, val isTerminal: Boolean = false) {
    IDLE("Idle"),
    VALIDATING("Validating"),
    INITIATING("Initiating"),
    RINGING("Ringing"),
    ANSWERED("Answered"),
    AI_GREETING("AI Greeting"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    COMPLETED("Completed", isTerminal = true),
    FAILED("Failed", isTerminal = true);

    companion object {
        fun fromApi(value: String?): RealCallState {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: IDLE
        }
    }
}

enum class CallLanguage(
    val displayName: String,
    val shortLabel: String,
    val localeTag: String,
    val apiValue: String
) {
    TAMIL("Tamil", "தமிழ்", "ta-IN", "Tamil"),
    ENGLISH("English", "ENG", "en-IN", "English"),
    THANGLISH("Tamil + English (Thanglish)", "Thanglish", "en-IN", "Thanglish");

    companion object {
        fun fromStored(value: String): CallLanguage {
            return entries.firstOrNull {
                it.name.equals(value, ignoreCase = true) ||
                    it.apiValue.equals(value, ignoreCase = true) ||
                    it.displayName.equals(value, ignoreCase = true)
            } ?: THANGLISH
        }
    }
}

data class CountryCode(
    val iso: String,
    val dialCode: String,
    val name: String,
    val flag: String
)

val SUPPORTED_COUNTRY_CODES = listOf(
    CountryCode("IN", "+91", "India", "\uD83C\uDDEE\uD83C\uDDF3"),
    CountryCode("US", "+1", "United States", "\uD83C\uDDFA\uD83C\uDDF8"),
    CountryCode("GB", "+44", "United Kingdom", "\uD83C\uDDEC\uD83C\uDDE7"),
    CountryCode("AE", "+971", "UAE", "\uD83C\uDDE6\uD83C\uDDEA"),
    CountryCode("SG", "+65", "Singapore", "\uD83C\uDDF8\uD83C\uDDEC"),
    CountryCode("AU", "+61", "Australia", "\uD83C\uDDE6\uD83C\uDDFA")
)

enum class PersonalityIntensity(val displayName: String, val apiValue: String) {
    CHILL("Light Comedy", "chill"),
    FUNNY("Classic Funny", "funny"),
    WILD("Extra Dramatic", "wild");

    companion object {
        fun fromStored(value: String): PersonalityIntensity {
            return entries.firstOrNull {
                it.name.equals(value, ignoreCase = true) ||
                    it.apiValue.equals(value, ignoreCase = true)
            } ?: FUNNY
        }
    }
}

data class AiCharacter(
    val id: String,
    val name: String,
    val tagline: String,
    val personality: String,
    val avatarEmoji: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val voicePitch: Float,
    val voiceRate: Float,
    val defaultLanguage: CallLanguage,
    val systemPrompt: String,
    val styleTraits: List<String>,
    val scenarios: List<String>,
    val greetings: Map<CallLanguage, String>,
    val isRandomPicker: Boolean = false
)

data class PrankCallConfig(
    val mode: AppMode = AppMode.FREE_DEV_MODE,
    val countryCode: String = "+91",
    val localPhoneNumber: String = "",
    val recipientName: String = "Friend",
    val characterId: String = "detective_kumar",
    val language: CallLanguage = CallLanguage.THANGLISH,
    val scenario: String = "Missing Fridge Chocolate",
    val selectedCallerId: String = "",
    val durationLimitSec: Int = 180,
    val intensity: PersonalityIntensity = PersonalityIntensity.FUNNY,
    val aiDisclosureConfirmed: Boolean = false,
    val recipientConsentConfirmed: Boolean = false,
    val consentToTranscribe: Boolean = true
) {
    val fullE164Number: String
        get() {
            val digits = localPhoneNumber.filter { it.isDigit() }
            return if (digits.isEmpty()) "" else "$countryCode$digits"
        }

    fun isPhoneValid(): Boolean {
        val e164 = fullE164Number
        return Regex("^\\+[1-9]\\d{7,14}$").matches(e164)
    }
}

data class ChatTurn(
    val id: Long = 0,
    val sender: Sender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val provider: String = "local-ai"
)

enum class Sender(val dbValue: String, val role: String) {
    AI("AI", "assistant"),
    USER("USER", "user")
}

data class CallHistoryItem(
    val id: Long,
    val remoteCallId: String,
    val mode: AppMode,
    val characterName: String,
    val friendNickname: String,
    val recipientNumber: String,
    val callerId: String,
    val scenario: String,
    val startTime: Long,
    val durationSeconds: Long,
    val language: CallLanguage,
    val status: String,
    val consentToTranscribe: Boolean,
    val estimatedCostInr: Double?,
    val messages: List<ChatTurn> = emptyList()
)

data class UserPreferences(
    val defaultMode: AppMode = AppMode.FREE_DEV_MODE,
    val defaultLanguage: CallLanguage = CallLanguage.THANGLISH,
    val defaultCountryCode: String = "+91",
    val selectedVoiceName: String = "",
    val speechSpeed: Float = 1.0f,
    val aiResponseDelayMs: Int = 550,
    val soundEffectsEnabled: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    val backendBaseUrl: String = "http://10.0.2.2:8000",
    val apiAuthToken: String = "",
    val preferredCallerId: String = "",
    val consentToTranscribeDefault: Boolean = true
)

data class ProviderStatusUi(
    val reachable: Boolean = false,
    val provider: String = "exotel",
    val configured: Boolean = false,
    val streamingSupported: Boolean = true,
    val streamingReady: Boolean = false,
    val authorizedCallerIds: List<String> = emptyList(),
    val region: String = "",
    val estimatedCostPerMinInr: Double? = null,
    val sttConfigured: Boolean = false,
    val ttsConfigured: Boolean = false,
    val ollamaAvailable: Boolean = false,
    val ollamaModel: String? = null,
    val missingEnvVars: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    val statusMessage: String = "Not checked yet"
)

data class AiEngineResult(
    val text: String,
    val provider: String,
    val resolvedCharacter: AiCharacter,
    val shouldEndCall: Boolean = false,
    val optOutRequested: Boolean = false
)
