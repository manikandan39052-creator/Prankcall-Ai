package com.prankcallai.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.prankcallai.app.data.model.CallLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages Android SpeechRecognizer safely on the main thread with graceful error handling
 * for missing recognition engines, Tamil language fallback, empty speech, and offline state.
 */
class SpeechInputManager(
    context: Context,
    private val onFinalResult: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun isAvailable(): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        } catch (_: Exception) {
            false
        }
    }

    fun startListening(language: CallLanguage, preferOffline: Boolean = false) {
        mainHandler.post {
            _errorMessage.value = null
            _partialText.value = ""

            if (!isAvailable()) {
                _errorMessage.value = "Speech recognition service is not installed on this device. You can type your reply below!"
                _isListening.value = false
                return@post
            }

            try {
                if (recognizer == null) {
                    recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                        setRecognitionListener(createListener(language))
                    }
                } else {
                    recognizer?.setRecognitionListener(createListener(language))
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
                }

                _isListening.value = true
                recognizer?.startListening(intent)
            } catch (_: Exception) {
                _isListening.value = false
                _errorMessage.value = "Could not start microphone listener. Type your message instead!"
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    fun cancel() {
        mainHandler.post {
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _partialText.value = ""
            _rmsLevel.value = 0f
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun destroy() {
        mainHandler.post {
            try {
                recognizer?.destroy()
            } catch (_: Exception) {
            }
            recognizer = null
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    private fun createListener(language: CallLanguage) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
            _errorMessage.value = null
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _isListening.value = false
            _rmsLevel.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _rmsLevel.value = 0f
            _errorMessage.value = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio capture error. Please try speaking again or type."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed to talk. You can still type!"
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Speech recognition needs internet on this device. Switch to text input anytime!"
                SpeechRecognizer.ERROR_NO_MATCH ->
                    "Didn't catch that clearly — tap Mic to retry or type your line."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    "No speech heard — tap the Mic button when you're ready."
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    if (language == CallLanguage.TAMIL) {
                        "Tamil voice recognition isn't installed on this device. Try Thanglish/English or type in Tamil!"
                    } else {
                        "Selected speech language isn't installed on this device. Type your reply below!"
                    }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    "Mic engine is busy — wait a moment and tap Mic again."
                else -> "Speech input unavailable — type your reply to keep the prank going!"
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val text = matches.firstOrNull { it.isNotBlank() }?.trim()
            _partialText.value = ""
            if (text.isNullOrEmpty()) {
                _errorMessage.value = "Didn't catch any words. Try again or type your message."
            } else {
                onFinalResult(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
            if (!partial.isNullOrEmpty()) {
                _partialText.value = partial
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
