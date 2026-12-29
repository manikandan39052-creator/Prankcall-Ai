package com.prankcallai.app.voice

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Plays harmless simulated ringing, connect, and end-call tones via ToneGenerator.
 * Never initiates real phone calls or triggers telecom APIs.
 */
class SoundEffectPlayer(context: Context) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var toneGenerator: ToneGenerator? = null

    init {
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 45)
        } catch (_: Exception) {
            toneGenerator = null
        }
    }

    fun playRingTone(enabled: Boolean) {
        if (!enabled) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 420)
        } catch (_: Exception) {
        }
    }

    fun playConnectedBeep(enabled: Boolean) {
        if (!enabled) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 160)
        } catch (_: Exception) {
        }
    }

    fun playEndCallTone(enabled: Boolean) {
        if (!enabled) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_PROMPT, 220)
        } catch (_: Exception) {
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        try {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = enabled
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }
}
