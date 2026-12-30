package com.example.core

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class TtsSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingText: String? = null
    private var pendingRate: Float = 0.95f

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val selectedLocale = listOf(Locale.US, Locale.UK, Locale.ENGLISH).firstOrNull { locale ->
                    val res = tts?.setLanguage(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                }
                if (selectedLocale != null) {
                    ready = true
                    Log.d("TtsSpeaker", "TTS initialized with locale=$selectedLocale")
                } else {
                    Log.w("TtsSpeaker", "No English TTS voice data found on device; falling back to default engine.")
                    ready = true
                }
                pendingText?.let { text ->
                    speakNow(text, pendingRate)
                    pendingText = null
                }
            } else {
                Log.e("TtsSpeaker", "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    fun speak(text: String, rate: Float = 0.95f) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        if (!ready) {
            pendingText = cleaned
            pendingRate = rate
            return
        }
        speakNow(cleaned, rate)
    }

    private fun speakNow(text: String, rate: Float) {
        try {
            tts?.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lingodeck_tts_${System.nanoTime()}")
        } catch (e: Exception) {
            Log.e("TtsSpeaker", "Failed to speak text", e)
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w("TtsSpeaker", "Error releasing TTS", e)
        } finally {
            tts = null
            ready = false
        }
    }
}
