package com.bharti.pro.voice

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.Intent as AIntent

/**
 * v183 Voice: sunna (Hindi, bina net). Pehle phone ka on-device recognizer (Android 12+, Hindi pack download ho),
 * warna phone ka aam recognizer "bina net pasand" (EXTRA_PREFER_OFFLINE) ke saath. Gemini / internet nahi.
 */
class VoiceEars(private val ctx: Context, private val cb: Cb) {
    interface Cb { fun partial(t: String); fun results(alts: List<String>); fun error(code: Int) }

    private var sr: SpeechRecognizer? = null
    private var onDevice = Build.VERSION.SDK_INT >= 31 && try { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) } catch (_: Exception) { false }
    var listening = false; private set
    private var retried = false

    companion object {
        const val NONE = -1
        fun intent(ctx: Context): AIntent = AIntent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
    }

    private fun make(): SpeechRecognizer? = try {
        if (onDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
        else if (SpeechRecognizer.isRecognitionAvailable(ctx)) SpeechRecognizer.createSpeechRecognizer(ctx) else null
    } catch (_: Exception) { null }

    fun start() {
        sr?.destroy(); sr = null
        val r = make()
        if (r == null) { if (onDevice) { onDevice = false; start(); return }; cb.error(NONE); return }
        sr = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { cb.partial(it) }
            }
            override fun onResults(b: Bundle?) {
                listening = false; retried = false
                val alts = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.filter { it.isNotBlank() } ?: emptyList()
                if (alts.isEmpty()) cb.error(SpeechRecognizer.ERROR_NO_MATCH) else cb.results(alts)
            }
            override fun onError(e: Int) {
                listening = false
                // on-device Hindi nahi mila: aam recognizer se ek baar aur
                if (onDevice && !retried && (e == 12 || e == 13 || e == SpeechRecognizer.ERROR_CLIENT)) { retried = true; onDevice = false; start(); return }
                if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && !retried) { retried = true; sr?.cancel(); start(); return }
                retried = false
                cb.error(e)
            }
        })
        listening = true
        try { r.startListening(intent(ctx)) } catch (_: Exception) { listening = false; cb.error(NONE) }
    }

    /** Bolna khatam: jo suna uska natija do */
    fun stop() { try { sr?.stopListening() } catch (_: Exception) {} }
    fun cancel() { listening = false; try { sr?.cancel() } catch (_: Exception) {} }
    fun destroy() { cancel(); try { sr?.destroy() } catch (_: Exception) {}; sr = null }
}
