package com.bharti.shopcam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * Mic sunta rehta hai. Kaam ke shabd (payment, paisa, haar, tola...) sunte hi clip.
 *
 * Saaf baat: dukaan ke shor me ye har baar sahi nahi pakdega. Kabhi bina baat
 * clip ban jayegi, kabhi chook jayegi. Isliye ye app se aane wale trigger ke
 * saath chalta hai, uski jagah nahi.
 */
class VoiceTrigger(private val ctx: Context, private val onWord: (String) -> Unit) {

    companion object {
        val DEFAULT_WORDS = listOf(
            "payment", "paisa", "paise", "rupay", "rupaye", "cash", "online",
            "gpay", "phonepe", "upi", "bill", "udhari", "jama", "byaaj",
            "haar", "chain", "angoothi", "ring", "payal", "kangan", "mangalsutra",
            "tola", "gram", "sona", "chandi", "girvi", "bhav", "rate"
        )
        fun words(c: Context): List<String> {
            val s = Prefs.sp(c).getString("words", null)
            return if (s.isNullOrBlank()) DEFAULT_WORDS
            else s.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        }
        fun setWords(c: Context, csv: String) = Prefs.sp(c).edit().putString("words", csv).apply()
        fun enabled(c: Context) = Prefs.sp(c).getBoolean("voiceOn", false)
        fun setEnabled(c: Context, v: Boolean) = Prefs.sp(c).edit().putBoolean("voiceOn", v).apply()
    }

    private var sr: SpeechRecognizer? = null
    @Volatile private var alive = false
    @Volatile var lastHeard = ""
    @Volatile var lastErr = ""
    @Volatile var hits = 0
    @Volatile var heardCount = 0
    private var lastFire = 0L
    private var offlineOk = true
    private var noMatch = 0

    fun start() {
        if (alive) return
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            lastErr = "mic ki permission nahi di gayi"; return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            lastErr = "is phone me aawaz pehchanne ka system nahi hai"; return
        }
        alive = true
        android.os.Handler(android.os.Looper.getMainLooper()).post { make() }
    }

    fun stop() {
        alive = false
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            try { sr?.destroy() } catch (e: Exception) {}
            sr = null
        }
    }

    private fun restart(delay: Long = 600) {
        if (!alive) return
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (alive) { try { sr?.destroy() } catch (e: Exception) {}; sr = null; make() }
        }, delay)
    }

    private fun make() {
        if (!alive) return
        try {
            val s = SpeechRecognizer.createSpeechRecognizer(ctx)
            sr = s
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                // Pehle bina net; wo na chale to net se (phone me Hindi pack na ho to yahi bachata hai)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offlineOk)
            }
            s.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(b: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(e: Int) {
                    lastErr = errName(e)
                    // bar-bar kuch na samajh aaye to net wala tarika aazmao
                    if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        noMatch++
                        if (noMatch == 12 && offlineOk) { offlineOk = false; lastErr = "net se sun raha hai" }
                    }
                    restart(if (e == SpeechRecognizer.ERROR_NO_MATCH) 300 else 1500)
                }
                override fun onPartialResults(b: Bundle?) { check(b) }
                override fun onResults(b: Bundle?) { check(b); restart(300) }
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            s.startListening(i)
        } catch (e: Exception) {
            Log.w("VoiceTrigger", "mic", e); restart(2000)
        }
    }

    private fun errName(e: Int) = when (e) {
        SpeechRecognizer.ERROR_AUDIO -> "mic ki dikkat"
        SpeechRecognizer.ERROR_CLIENT -> "client"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "mic ki permission nahi hai"
        SpeechRecognizer.ERROR_NETWORK -> "net nahi"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "net slow"
        SpeechRecognizer.ERROR_NO_MATCH -> "kuch samajh nahi aaya"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "busy"
        SpeechRecognizer.ERROR_SERVER -> "server"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "chup"
        else -> "galti $e"
    }

    private fun check(b: Bundle?) {
        val list = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val text = list.joinToString(" ").lowercase()
        if (text.isBlank()) return
        lastHeard = text.take(60); heardCount++; noMatch = 0
        val now = System.currentTimeMillis()
        if (now - lastFire < 25_000) return        // ek baar me baar-baar nahi
        for (w in words(ctx)) {
            if (text.contains(w)) {
                lastFire = now; hits++
                onWord(w)
                return
            }
        }
    }
}
