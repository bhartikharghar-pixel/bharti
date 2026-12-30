package com.bharti.pro.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import android.content.Intent as AIntent

/**
 * v184 Voice mode: chalti service (upar notification "app sun sakti hai").
 *  - MediaSession: Bluetooth earbud ka Play / Pause (ya HEADSETHOOK) tap = bolo.
 *  - VoiceEars (sunna), VoiceMouth (bolna + earbud ka mic), VoiceBrain (samajhna + save).
 * Sirf app saamne ho tab shuru hoti hai (Android 14 ka mic niyam). Band = sab pehle jaisa.
 */
class VoiceService : Service() {
    companion object {
        private const val CH = "bj_voice"; private const val CH_OPEN = "bj_voice_open"
        private const val ID = 7301; private const val ID_OPEN = 7302
        const val A_TAP = "com.bharti.pro.voice.TAP"; const val A_STOP = "com.bharti.pro.voice.STOP"

        fun start(ctx: Context, tap: Boolean = false) {
            val i = AIntent(ctx, VoiceService::class.java).apply { if (tap) action = A_TAP }
            try { ContextCompat.startForegroundService(ctx, i) } catch (_: Exception) {
                VoiceBus.problem = "Voice service shuru nahi hui. App khol kar dobara try karo."
            }
        }
        fun stop(ctx: Context) { try { ctx.stopService(AIntent(ctx, VoiceService::class.java)) } catch (_: Exception) {} }
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var session: MediaSession
    private lateinit var ears: VoiceEars
    private lateinit var mouth: VoiceMouth
    private var lastTap = 0L
    private var started = false

    override fun onBind(intent: AIntent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        channels()
        if (!goForeground()) { stopSelf(); return }
        started = true
        mouth = VoiceMouth(this) { silence() }
        ears = VoiceEars(this, object : VoiceEars.Cb {
            override fun partial(t: String) { VoiceBus.partial = t }
            override fun results(alts: List<String>) { VoiceBus.listening = false; VoiceBrain.input(alts.first()) }
            override fun error(code: Int, both: Boolean, mode: String) { VoiceBus.listening = false; VoiceBus.partial = ""; onEarError(code, both, mode) }
        })
        session = MediaSession(this, "bj_voice").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(i: AIntent): Boolean {
                    val k = IntentCompat.getParcelableExtra(i, AIntent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return super.onMediaButtonEvent(i)
                    if (k.keyCode in setOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE)) {
                        if (k.action == KeyEvent.ACTION_DOWN && k.repeatCount == 0) main.post { tap() }
                        return true
                    }
                    return super.onMediaButtonEvent(i)
                }
                override fun onPlay() { main.post { tap() } }
                override fun onPause() { main.post { tap() } }
            })
            setPlaybackState(PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE)
                .setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
            isActive = true
        }
        VoiceBrain.service = this
        VoiceBus.serviceOn = true
        silence()
    }

    private fun goForeground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        try { ServiceCompat.startForeground(this, ID, note(), type) }
        catch (_: Exception) { ServiceCompat.startForeground(this, ID, note(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0) } // mic wala na chale to sirf earbud tap
        true
    } catch (_: Exception) { VoiceBus.problem = "Voice mode shuru nahi hua (mic ki ijaazat / app saamne nahi tha). App khol kar dobara chalu karo."; false }

    override fun onStartCommand(intent: AIntent?, flags: Int, startId: Int): Int {
        if (!started) { stopSelf(); return START_NOT_STICKY }
        when (intent?.action) {
            A_TAP -> { VoiceBus.panel = true; main.post { tap() } }
            A_STOP -> { stopSelf() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (started) {
            try { ears.destroy() } catch (_: Exception) {}
            try { mouth.shutdown() } catch (_: Exception) {}
            try { session.isActive = false; session.release() } catch (_: Exception) {}
        }
        if (VoiceBrain.service === this) VoiceBrain.service = null
        VoiceBus.serviceOn = false; VoiceBus.listening = false; VoiceBus.speaking = false
        super.onDestroy()
    }

    /** Earbud / 🎤 tap: bol rahi ho to chup kar ke suno; sun rahi ho to sunna khatam; warna suno */
    fun tap() {
        val t = System.currentTimeMillis()
        if (t - lastTap < 600) return
        lastTap = t
        VoiceBus.panel = true; VoiceBus.problem = null
        when {
            mouth.speaking -> { mouth.stop(); listen() }
            ears.listening -> ears.stop()
            else -> listen()
        }
    }

    fun listen() {
        if (ears.listening) return
        VoiceBus.partial = ""
        mouth.beep { VoiceBus.listening = true; ears.start() }
    }

    fun say(text: String, thenListen: Boolean) {
        ears.cancel(); VoiceBus.listening = false
        // v186: sawaal ke baad thoda ruk kar suno (earbud ki awaaz "bolne" se "sunne" par badle)
        mouth.say(text) { if (thenListen) main.postDelayed({ if (!mouth.speaking) listen() }, 600) else mouth.releaseLater() }
    }

    fun idle() = mouth.releaseLater()

    private fun online(): Boolean = try {
        val cm = getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    } catch (_: Exception) { false }

    /** v186: "pack nahi" sirf tab jab dono tareeke Hindi na hone / bina net na chalne ki galti dein; screen par code bhi */
    private fun onEarError(code: Int, both: Boolean, mode: String) {
        val tag = "(code $code, $mode)"
        val lang = code == 12 || code == 13
        val net = code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || code == SpeechRecognizer.ERROR_SERVER
        when {
            code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceBrain.silence()
            code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceBrain.trouble("माइक की इजाज़त नहीं है।", "Mic ki ijaazat nahi hai. Phone ki Settings > Apps me mic chalu karo. $tag")
            code == VoiceEars.NONE -> VoiceBrain.trouble("इस फ़ोन में सुनने वाला सिस्टम नहीं मिला।", "Phone me bolne-se-likhne wala system (Google) nahi mila. $tag")
            both && (lang || net && !online()) -> VoiceBrain.trouble("बिना नेट हिंदी सुनने का पैक नहीं मिला। सेटिंग्स में वॉइस मोड देखिए।",
                "Bina net Hindi sunne ka pack nahi mila $tag. Settings > Voice mode me \"Jaanch\" dabao.")
            else -> VoiceBrain.trouble("सुनने में दिक्कत हुई, फिर से टैप कीजिए।", "Sunne me dikkat $tag. Dobara tap karo.")
        }
    }

    /** Chhoti chup awaaz: Android earbud ka tap usi app ko deta hai jisne aakhir me awaaz chalayi */
    private fun silence() {
        try {
            val sr = 8000; val n = sr / 4
            val tr = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sr).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(n * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
            tr.write(ShortArray(n), 0, n); tr.play()
            main.postDelayed({ try { tr.stop(); tr.release() } catch (_: Exception) {} }, 700)
        } catch (_: Exception) {}
    }

    private fun channels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Voice mode", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(CH_OPEN, "Voice se page kholna", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun launch(): PendingIntent {
        val i = packageManager.getLaunchIntentForPackage(packageName)?.apply { addFlags(AIntent.FLAG_ACTIVITY_NEW_TASK or AIntent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) }
            ?: AIntent(this, com.bharti.pro.MainActivity::class.java)
        return PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun note(): Notification {
        val tapPi = PendingIntent.getService(this, 2, AIntent(this, VoiceService::class.java).setAction(A_TAP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stopPi = PendingIntent.getService(this, 3, AIntent(this, VoiceService::class.java).setAction(A_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("🎧 Voice mode chalu")
            .setContentText("App sun sakti hai: earbud par tap karke bolo, jaise \"खर्चा चाय 150 कैश\"")
            .setOngoing(true).setSilent(true).setContentIntent(launch())
            .addAction(0, "🎤 Bolo", tapPi).addAction(0, "Abhi band", stopPi)
            .build()
    }

    /** App peeche ho to page kholne ke liye notification (Android peeche se page khud kholne nahi deta) */
    fun notifyOpen(route: String) {
        val label = when (route) { "sales" -> "Naya Bill"; "loans" -> "Girvi"; else -> "Vyapari" }
        val n = NotificationCompat.Builder(this, CH_OPEN)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("$label kholo").setContentText("Dabao, $label ka page khulega")
            .setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(launch()).build()
        try { getSystemService(NotificationManager::class.java).notify(ID_OPEN, n) } catch (_: Exception) {}
    }

    fun clearOpen() { try { getSystemService(NotificationManager::class.java).cancel(ID_OPEN) } catch (_: Exception) {} }
}
