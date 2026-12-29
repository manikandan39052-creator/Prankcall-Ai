package com.prankcallai.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "prankcall_preferences_v2")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val DEFAULT_LANGUAGE = stringPreferencesKey("default_language")
        val DEFAULT_COUNTRY_CODE = stringPreferencesKey("default_country_code")
        val SELECTED_VOICE = stringPreferencesKey("selected_voice_name")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val AI_RESPONSE_DELAY_MS = intPreferencesKey("ai_response_delay_ms")
        val SOUND_EFFECTS = booleanPreferencesKey("sound_effects_enabled")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
        val BACKEND_URL = stringPreferencesKey("backend_base_url")
        val API_AUTH_TOKEN = stringPreferencesKey("api_auth_token")
        val PREFERRED_CALLER_ID = stringPreferencesKey("preferred_caller_id")
        val CONSENT_TRANSCRIBE = booleanPreferencesKey("consent_to_transcribe_default")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            UserPreferences(
                defaultMode = AppMode.fromStored(prefs[Keys.DEFAULT_MODE] ?: AppMode.FREE_DEV_MODE.name),
                defaultLanguage = CallLanguage.fromStored(prefs[Keys.DEFAULT_LANGUAGE] ?: CallLanguage.THANGLISH.name),
                defaultCountryCode = prefs[Keys.DEFAULT_COUNTRY_CODE] ?: "+91",
                selectedVoiceName = prefs[Keys.SELECTED_VOICE] ?: "",
                speechSpeed = (prefs[Keys.SPEECH_SPEED] ?: 1.0f).coerceIn(0.65f, 1.55f),
                aiResponseDelayMs = (prefs[Keys.AI_RESPONSE_DELAY_MS] ?: 550).coerceIn(150, 2000),
                soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS] ?: true,
                darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
                backendBaseUrl = prefs[Keys.BACKEND_URL] ?: "http://10.0.2.2:8000",
                apiAuthToken = prefs[Keys.API_AUTH_TOKEN] ?: "",
                preferredCallerId = prefs[Keys.PREFERRED_CALLER_ID] ?: "",
                consentToTranscribeDefault = prefs[Keys.CONSENT_TRANSCRIBE] ?: true
            )
        }

    suspend fun setDefaultMode(mode: AppMode) {
        context.dataStore.edit { it[Keys.DEFAULT_MODE] = mode.name }
    }

    suspend fun setDefaultLanguage(language: CallLanguage) {
        context.dataStore.edit { it[Keys.DEFAULT_LANGUAGE] = language.name }
    }

    suspend fun setDefaultCountryCode(code: String) {
        context.dataStore.edit { it[Keys.DEFAULT_COUNTRY_CODE] = code }
    }

    suspend fun setSelectedVoiceName(voiceName: String) {
        context.dataStore.edit { it[Keys.SELECTED_VOICE] = voiceName }
    }

    suspend fun setSpeechSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.SPEECH_SPEED] = speed.coerceIn(0.65f, 1.55f) }
    }

    suspend fun setAiResponseDelayMs(delayMs: Int) {
        context.dataStore.edit { it[Keys.AI_RESPONSE_DELAY_MS] = delayMs.coerceIn(150, 2000) }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_EFFECTS] = enabled }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setBackendBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/').ifEmpty { "http://10.0.2.2:8000" }
        context.dataStore.edit { it[Keys.BACKEND_URL] = cleaned }
    }

    suspend fun setApiAuthToken(token: String) {
        context.dataStore.edit { it[Keys.API_AUTH_TOKEN] = token.trim() }
    }

    suspend fun setPreferredCallerId(callerId: String) {
        context.dataStore.edit { it[Keys.PREFERRED_CALLER_ID] = callerId.trim() }
    }

    suspend fun setConsentToTranscribeDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CONSENT_TRANSCRIBE] = enabled }
    }
}
