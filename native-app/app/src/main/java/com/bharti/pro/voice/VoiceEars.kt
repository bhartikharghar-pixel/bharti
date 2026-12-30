package com.bharti.pro.voice

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.Intent as AIntent

/**
 * v184 Voice: sunna (Hindi, bina net). Do tareeke: phone ka on-device recognizer (Android 12+, Hindi pack),
 * ya phone ka aam (Google) recognizer "bina net pasand" (EXTRA_PREFER_OFFLINE). Gemini / internet nahi.
 * v186: ek hi recognizer baar-baar (har baar naya banane par asli phone doosri baar galti deta tha: 11 / 8 / 5),
 * galti par aadha second ruk kar ek baar dobara, jo tareeka chal gaya wahi yaad (phone me), aur "pack nahi" sirf
 * tab jab dono tareeke fail hon.
 */
class VoiceEars(private val ctx: Context, private val cb: Cb) {
    /** error: code, dono tareeke aazma liye ya nahi, aur kaunse */
    interface Cb { fun partial(t: String); fun results(alts: List<String>); fun error(code: Int, both: Boolean, mode: String) }

    private val main = Handler(Looper.getMainLooper())
    private val prefs = ctx.getSharedPreferences("bj_voice", Context.MODE_PRIVATE)
    private val canDevice = Build.VERSION.SDK_INT >= 31 && try { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) } catch (_: Exception) { false }
    private val canGoogle = try { SpeechRecognizer.isRecognitionAvailable(ctx) } catch (_: Exception) { false }
    /** "device" ya "google": pichhli baar jo chala, warna on-device pehle */
    private var mode = prefs.getString("ears_mode", null)?.takeIf { it == "device" && canDevice || it == "google" && canGoogle }
        ?: if (canDevice) "device" else "google"
    private var sr: SpeechRecognizer? = null
    private var srMode = ""
    var listening = false; private set
    private var retry = 0          // isi tareeke par dobara (11 / 8 / 5 / 3)
    private var switched = false   // is baar doosra tareeka aazmaya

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

    private fun remember() { prefs.edit().putString("ears_mode", mode).apply(); retry = 0; switched = false }

    private val listener = object : RecognitionListener {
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
            listening = false; remember() // ye tareeka chal gaya
            val alts = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.filter { it.isNotBlank() } ?: emptyList()
            if (alts.isEmpty()) cb.error(SpeechRecognizer.ERROR_NO_MATCH, false, mode) else cb.results(alts)
        }
        override fun onError(e: Int) {
            listening = false
            when {
                // chup / kuch samajh nahi aaya: recognizer theek hai
                e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { remember(); cb.error(e, false, mode) }
                // recognizer atka / jud nahi paya: naya bana kar aadha second baad ek baar
                (e == 11 || e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT || e == SpeechRecognizer.ERROR_AUDIO) && retry < 1 -> {
                    retry++; listening = true; drop(); main.postDelayed({ begin() }, 500)
                }
                // ye tareeka nahi chala: doosra tareeka ek baar
                !switched && other() != null -> { switched = true; retry = 0; mode = other()!!; listening = true; drop(); main.postDelayed({ begin() }, 300) }
                else -> {
                    val both = switched || other() == null
                    val m = if (switched) "device+google" else mode
                    retry = 0; switched = false
                    cb.error(e, both, m)
                }
            }
        }
    }

    private fun other(): String? = when (mode) { "device" -> if (canGoogle) "google" else null; else -> if (canDevice) "device" else null }

    private fun make(): SpeechRecognizer? = try {
        if (mode == "device" && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
        else if (canGoogle) SpeechRecognizer.createSpeechRecognizer(ctx) else null
    } catch (_: Exception) { null }

    private fun drop() { try { sr?.destroy() } catch (_: Exception) {}; sr = null; srMode = "" }

    /** Ek hi recognizer: tareeka badle (ya galti aaye) tabhi naya */
    private fun begin() {
        if (sr == null || srMode != mode) {
            drop()
            val r = make()
            if (r == null) {
                if (!switched && other() != null) { switched = true; mode = other()!!; begin(); return }
                switched = false; cb.error(NONE, true, mode); return
            }
            sr = r; srMode = mode
            r.setRecognitionListener(listener)
        }
        listening = true
        try { sr?.startListening(intent(ctx)) } catch (_: Exception) { listening = false; drop(); cb.error(NONE, true, mode) }
    }

    fun start() { retry = 0; switched = false; begin() }

    /** Bolna khatam: jo suna uska natija do */
    fun stop() { try { sr?.stopListening() } catch (_: Exception) {} }
    fun cancel() { main.removeCallbacksAndMessages(null); listening = false; try { sr?.cancel() } catch (_: Exception) {} }
    fun destroy() { cancel(); drop() }
}
