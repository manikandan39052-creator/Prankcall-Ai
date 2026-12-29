package com.prankcallai.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.prankcallai.app.PrankCallApplication
import com.prankcallai.app.ai.CharacterCatalog
import com.prankcallai.app.data.model.AiCharacter
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.CallHistoryItem
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.PersonalityIntensity
import com.prankcallai.app.data.model.PrankCallConfig
import com.prankcallai.app.data.model.ProviderStatusUi
import com.prankcallai.app.data.model.UserPreferences
import com.prankcallai.app.data.remote.OptOutApiItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as PrankCallApplication).repository

    val characters: List<AiCharacter> = CharacterCatalog.allCharacters

    val preferences: StateFlow<UserPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val callHistory: StateFlow<List<CallHistoryItem>> = repository.callHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalCallCount: StateFlow<Int> = repository.totalCallCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _config = MutableStateFlow(PrankCallConfig())
    val config: StateFlow<PrankCallConfig> = _config.asStateFlow()

    private val _providerStatus = MutableStateFlow(ProviderStatusUi())
    val providerStatus: StateFlow<ProviderStatusUi> = _providerStatus.asStateFlow()

    private val _isCheckingProvider = MutableStateFlow(false)
    val isCheckingProvider: StateFlow<Boolean> = _isCheckingProvider.asStateFlow()

    private val _optOuts = MutableStateFlow<List<OptOutApiItem>>(emptyList())
    val optOuts: StateFlow<List<OptOutApiItem>> = _optOuts.asStateFlow()

    init {
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                _config.update { current ->
                    current.copy(
                        selectedCallerId = current.selectedCallerId.ifBlank { prefs.preferredCallerId }
                    )
                }
            }
        }
        refreshProviderStatus()
    }

    fun selectCharacter(characterId: String) {
        val chosen = CharacterCatalog.findById(characterId)
        _config.update {
            it.copy(
                characterId = chosen.id,
                scenario = chosen.scenarios.firstOrNull() ?: "Friendly Comedy Surprise"
            )
        }
    }

    fun updateMode(mode: AppMode) {
        _config.update { it.copy(mode = mode) }
        viewModelScope.launch { repository.setDefaultMode(mode) }
    }

    fun updateCountryCode(code: String) {
        _config.update { it.copy(countryCode = code) }
        viewModelScope.launch { repository.setDefaultCountryCode(code) }
    }

    fun updateLocalPhoneNumber(phone: String) {
        _config.update { it.copy(localPhoneNumber = phone.filter { ch -> ch.isDigit() || ch == ' ' }.take(16)) }
    }

    fun updateRecipientName(name: String) {
        _config.update { it.copy(recipientName = name.take(36)) }
    }

    fun updateLanguage(language: CallLanguage) {
        _config.update { it.copy(language = language) }
    }

    fun updateScenario(scenario: String) {
        _config.update { it.copy(scenario = scenario) }
    }

    fun updateSelectedCallerId(callerId: String) {
        _config.update { it.copy(selectedCallerId = callerId) }
        viewModelScope.launch { repository.setPreferredCallerId(callerId) }
    }

    fun updateDurationLimitSec(seconds: Int) {
        _config.update { it.copy(durationLimitSec = seconds.coerceIn(60, 600)) }
    }

    fun updateIntensity(intensity: PersonalityIntensity) {
        _config.update { it.copy(intensity = intensity) }
    }

    fun updateAiDisclosureConfirmed(confirmed: Boolean) {
        _config.update { it.copy(aiDisclosureConfirmed = confirmed) }
    }

    fun updateRecipientConsentConfirmed(confirmed: Boolean) {
        _config.update { it.copy(recipientConsentConfirmed = confirmed) }
    }

    fun updateConsentToTranscribe(enabled: Boolean) {
        _config.update { it.copy(consentToTranscribe = enabled) }
    }

    fun refreshProviderStatus(overridePrefs: UserPreferences? = null) {
        viewModelScope.launch {
            _isCheckingProvider.value = true
            val prefs = overridePrefs ?: preferences.value
            val status = repository.fetchProviderStatus(prefs)
            _providerStatus.value = status
            if (status.authorizedCallerIds.isNotEmpty() && _config.value.selectedCallerId.isBlank()) {
                _config.update { it.copy(selectedCallerId = status.authorizedCallerIds.first()) }
            }
            if (status.reachable) {
                _optOuts.value = repository.fetchOptOuts(prefs)
            }
            _isCheckingProvider.value = false
        }
    }

    fun addOptOutNumber(phoneE164: String, reason: String = "User opted out") {
        viewModelScope.launch {
            val prefs = preferences.value
            if (repository.addOptOut(phoneE164, reason, prefs)) {
                _optOuts.value = repository.fetchOptOuts(prefs)
            }
        }
    }

    fun removeOptOutNumber(phoneE164: String) {
        viewModelScope.launch {
            val prefs = preferences.value
            if (repository.removeOptOut(phoneE164, prefs)) {
                _optOuts.value = repository.fetchOptOuts(prefs)
            }
        }
    }

    fun deleteCallRecord(callId: Long) {
        viewModelScope.launch { repository.deleteCall(callId) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { repository.clearAllHistory(preferences.value) }
    }

    // Settings persistence
    fun saveDefaultLanguage(language: CallLanguage) {
        _config.update { it.copy(language = language) }
        viewModelScope.launch { repository.setDefaultLanguage(language) }
    }

    fun saveSelectedVoice(voiceName: String) {
        viewModelScope.launch { repository.setSelectedVoiceName(voiceName) }
    }

    fun saveSpeechSpeed(speed: Float) {
        viewModelScope.launch { repository.setSpeechSpeed(speed) }
    }

    fun saveAiResponseDelay(delayMs: Int) {
        viewModelScope.launch { repository.setAiResponseDelayMs(delayMs) }
    }

    fun saveSoundEffects(enabled: Boolean) {
        viewModelScope.launch { repository.setSoundEffectsEnabled(enabled) }
    }

    fun saveDarkTheme(enabled: Boolean) {
        viewModelScope.launch { repository.setDarkThemeEnabled(enabled) }
    }

    fun saveConsentTranscribeDefault(enabled: Boolean) {
        _config.update { it.copy(consentToTranscribe = enabled) }
        viewModelScope.launch { repository.setConsentToTranscribeDefault(enabled) }
    }

    fun saveBackendConfig(url: String, apiKey: String) {
        viewModelScope.launch {
            repository.setBackendBaseUrl(url)
            repository.setApiAuthToken(apiKey)
            val updated = preferences.value.copy(
                backendBaseUrl = url.trim().trimEnd('/').ifEmpty { "http://10.0.2.2:8000" },
                apiAuthToken = apiKey.trim()
            )
            refreshProviderStatus(updated)
        }
    }
}
