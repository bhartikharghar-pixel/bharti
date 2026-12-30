package com.bharti.pro.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * v184 Voice: bolna (phone ka Hindi TTS, bina net wali awaaz chuni jaati hai) + Bluetooth earbud ka mic / speaker.
 * Earbud juda ho to baat-cheet ke dauran "call" wala Bluetooth (SCO) chalu: mic aur awaaz dono earbud me.
 * Baat khatam hone ke kuch second baad band, taaki earbud ka tap phir se app tak aaye.
 */
class VoiceMouth(private val ctx: Context, private val onReleased: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    var ok = false; private set
    var offlineVoice = false; private set
    var speaking = false; private set
    private var curId = ""
    private var then: (() -> Unit)? = null
    private var n = 0
    var scoUp = false; private set
    private var routing = false
    private var scoBroken = false // ek baar earbud ka mic na jude to is baar phone ka hi

    init {
        tts = TextToSpeech(ctx.applicationContext) { st -> if (st == TextToSpeech.SUCCESS) main.post { setup() } }
    }

    private fun setup() {
        val t = tts ?: return
        val r = try { t.setLanguage(Locale("hi", "IN")) } catch (_: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
        ok = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        try {
            val v = t.voices?.filter { it.locale.language == "hi" && !it.isNetworkConnectionRequired && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
                ?.maxByOrNull { it.quality }
            if (v != null) { t.voice = v; offlineVoice = true; ok = true }
        } catch (_: Exception) {}
        t.setSpeechRate(1.05f)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { main.post { finished(id) } }
            @Deprecated("purana") override fun onError(id: String?) { main.post { finished(id) } }
            override fun onError(id: String?, errorCode: Int) { main.post { finished(id) } }
            override fun onStop(id: String?, interrupted: Boolean) { main.post { if (id == curId) { speaking = false; VoiceBus.speaking = false } } }
        })
    }

    private fun finished(id: String?) {
        if (id != curId || !speaking) return
        speaking = false; VoiceBus.speaking = false
        val f = then; then = null; f?.invoke()
    }

    /** Bolo, phir then() */
    fun say(text: String, then: () -> Unit) {
        cancelRelease()
        val t = tts
        if (t == null || !ok) { main.post(then); return }
        routeUp {
            val attrs = AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setUsage(if (scoUp) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANT).build()
            t.setAudioAttributes(attrs)
            curId = "v" + (++n); this.then = then; speaking = true; VoiceBus.speaking = true
            val id = curId // v186: kuch phone onDone nahi bhejte: andaaze ke samay baad khud aage badho
            main.postDelayed({ finished(id) }, 4000L + text.length * 110L)
            val p = Bundle().apply { putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, if (scoUp) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC) }
            if (t.speak(text, TextToSpeech.QUEUE_FLUSH, p, curId) != TextToSpeech.SUCCESS) { speaking = false; VoiceBus.speaking = false; this.then = null; then() }
        }
    }

    fun stop() { then = null; speaking = false; VoiceBus.speaking = false; try { tts?.stop() } catch (_: Exception) {} }

    /** Sunne se pehle chhoti "beep" (earbud me) */
    fun beep(after: () -> Unit) {
        cancelRelease()
        routeUp {
            try {
                val g = ToneGenerator(if (scoUp) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC, 70)
                g.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
                main.postDelayed({ try { g.release() } catch (_: Exception) {} }, 400)
            } catch (_: Exception) {}
            main.postDelayed(after, 260)
        }
    }

    fun hasBt(): Boolean = try {
        if (Build.VERSION.SDK_INT >= 31) am.availableCommunicationDevices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        else @Suppress("DEPRECATION") (am.isBluetoothScoAvailableOffCall && am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP })
    } catch (_: Exception) { false }

    /** Earbud ho to uska mic / speaker chalu karo (2.5 second tak intezaar), phir ready() */
    private fun routeUp(ready: () -> Unit) {
        if (scoUp || scoBroken || !hasBt()) { ready(); return }
        if (routing) { main.postDelayed({ routeUp(ready) }, 150); return }
        routing = true
        try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= 31) {
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }?.let { am.setCommunicationDevice(it) }
            } else @Suppress("DEPRECATION") { am.startBluetoothSco(); am.isBluetoothScoOn = true }
        } catch (_: Exception) {}
        val start = System.currentTimeMillis()
        val poll = object : Runnable {
            override fun run() {
                val up = try {
                    if (Build.VERSION.SDK_INT >= 31) am.communicationDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO else @Suppress("DEPRECATION") am.isBluetoothScoOn
                } catch (_: Exception) { false }
                if (up) { routing = false; scoUp = true; main.postDelayed(ready, 300) }
                else if (System.currentTimeMillis() - start > 2500) { routing = false; scoUp = true; scoBroken = true; release(); ready() } // earbud ka mic nahi juda: phone ka mic / aam awaaz
                else main.postDelayed(this, 120)
            }
        }
        main.postDelayed(poll, 120)
    }

    private val releaseR = Runnable { release() }
    private fun cancelRelease() = main.removeCallbacks(releaseR)

    /** Baat khatam: thodi der baad earbud ka "call" band */
    fun releaseLater(ms: Long = 5000) { cancelRelease(); main.postDelayed(releaseR, ms) }

    fun release() {
        cancelRelease()
        if (scoUp) try {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice()
            else @Suppress("DEPRECATION") { am.isBluetoothScoOn = false; am.stopBluetoothSco() }
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {}
        val was = scoUp
        scoUp = false
        if (was) main.postDelayed({ onReleased() }, 700)
    }

    fun shutdown() { stop(); release(); try { tts?.shutdown() } catch (_: Exception) {}; tts = null }
}
