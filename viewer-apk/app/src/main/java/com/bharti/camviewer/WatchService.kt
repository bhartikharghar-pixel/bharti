package com.bharti.camviewer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Base64
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Peeche chalta rehta hai (ghar par bhi, internet se).
 * Firebase par camera ki khabar sunta hai:
 *   alarm      -> tez alarm + poori screen
 *   open/late  -> saada notification (dukaan khuli)
 */
class WatchService : Service() {

    companion object {
        const val CH_RUN = "watch"
        const val CH_ALARM = "alarm2"
        const val CH_INFO = "info"
        const val ID_RUN = 7
        const val ID_ALARM = 8
        const val ACTION_STOP_ALARM = "com.bharti.camviewer.STOP_ALARM"
        @Volatile var running = false
        @Volatile var status = "band"
        @Volatile var ringing = false
        @Volatile var lastText = ""
        @Volatile var lastPic: String = ""
        @Volatile var lastAt = 0L
        @Volatile private var svc: WatchService? = null

        fun start(c: Context) {
            if (!Cam.alarmOn(c) || !Cam.rtdb(c).startsWith("https://") || Cam.code(c).isEmpty()) return
            val i = Intent(c, WatchService::class.java)
            try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i) } catch (e: Exception) {}
        }
        fun stop(c: Context) { c.stopService(Intent(c, WatchService::class.java)) }
        fun stopAlarm() { svc?.silence() }
    }

    private val h = Handler(Looper.getMainLooper())
    @Volatile private var alive = false
    @Volatile private var conn: HttpURLConnection? = null
    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        svc = this
        channels()
        val n = runNote("Raat ka alarm sun raha hai…")
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID_RUN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(ID_RUN, n)
        running = true
        alive = true
        Thread { loop() }.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALARM) silence()
        return START_STICKY
    }

    override fun onDestroy() {
        alive = false; running = false; status = "band"; svc = null
        silence()
        Thread { try { conn?.disconnect() } catch (e: Exception) {} }.start()
        super.onDestroy()
    }

    // ---------- Firebase sunna (EventSource / text/event-stream) ----------

    private fun loop() {
        var first = true
        while (alive) {
            try {
                val u = Cam.rtdb(this) + "/bjcam/" + Cam.enc(Cam.code(this)) + "/last.json"
                val k = URL(u).openConnection() as HttpURLConnection
                k.setRequestProperty("Accept", "text/event-stream")
                k.connectTimeout = 10000
                k.readTimeout = 90_000          // Firebase har ~30 sec "keep-alive" bhejta hai
                k.instanceFollowRedirects = true
                conn = k
                if (k.responseCode !in 200..299) {
                    setStatus("⚠️ Firebase ne mana kiya (" + k.responseCode + ") — rules check karo")
                    k.disconnect(); sleep(30_000); continue
                }
                setStatus("✅ Sun raha hai (internet se)")
                val r = BufferedReader(InputStreamReader(k.inputStream, Charsets.UTF_8))
                var ev = ""
                while (alive) {
                    val line = r.readLine() ?: break
                    when {
                        line.startsWith("event:") -> ev = line.substringAfter(":").trim()
                        line.startsWith("data:") -> {
                            val d = line.substringAfter(":").trim()
                            if (ev == "put" || ev == "patch") onData(d, first)
                            if (ev == "auth_revoked" || ev == "cancel") throw java.io.IOException(ev)
                            first = false
                        }
                    }
                }
                k.disconnect()
            } catch (e: Exception) {
                if (alive) setStatus("⚠️ Internet nahi / judav toota — dobara jod raha hai")
            }
            if (alive) sleep(5000)
        }
    }

    /** {"path":"/","data":{...}} */
    private fun onData(d: String, first: Boolean) {
        val j = try { JSONObject(d) } catch (e: Exception) { return }
        val data = j.optJSONObject("data") ?: return
        if (j.optString("path") != "/") return          // poori cheez hi aati hai (camera PUT karta hai)
        val at = data.optLong("at")
        val seen = Cam.seenAt(this)
        if (at <= seen) return
        Cam.setSeenAt(this, at)
        // pehli baar judte waqt purani khabar (2 min se purani) par alarm nahi
        val fresh = System.currentTimeMillis() - at < 120_000
        if (first && !fresh) return
        val kind = data.optString("kind")
        val text = data.optString("text")
        lastText = text; lastPic = data.optString("pic"); lastAt = at
        h.post {
            when (kind) {
                "alarm" -> if (fresh) ring(text)
                "open", "late" -> info(text, kind == "late")
            }
        }
    }

    // ---------- alarm ----------

    private fun ring(text: String) {
        ringing = true
        try {
            wake = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bjview:alarm").apply { acquire(3 * 60_000L) }
        } catch (e: Exception) {}
        // awaaz poori (alarm wali awaaz silent mode me bhi bajti hai)
        try {
            val am = getSystemService(AUDIO_SERVICE) as AudioManager
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (e: Exception) {}
        try {
            player?.release()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@WatchService, uri)
                isLooping = true
                prepare(); start()
            }
        } catch (e: Exception) {}
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            val pat = longArrayOf(0, 800, 400, 800, 400)
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(pat, 0))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pat, 0)
            }
        } catch (e: Exception) {}

        val full = PendingIntent.getActivity(this, 2,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 3,
            Intent(this, WatchService::class.java).setAction(ACTION_STOP_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, CH_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("🚨 Dukaan me halchal!")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Band karo", stop)
            .build()
        try { getSystemService(NotificationManager::class.java).notify(ID_ALARM, n) } catch (e: Exception) {}
        // screen khuli ho to seedha alarm wali screen
        try { startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {}
        // 3 minute baad apne aap chup
        h.removeCallbacks(autoStop)
        h.postDelayed(autoStop, 3 * 60_000L)
    }

    private val autoStop = Runnable { silence() }

    fun silence() {
        ringing = false
        h.removeCallbacks(autoStop)
        try { player?.stop() } catch (e: Exception) {}
        try { player?.release() } catch (e: Exception) {}
        player = null
        try { (getSystemService(VIBRATOR_SERVICE) as Vibrator).cancel() } catch (e: Exception) {}
        try { getSystemService(NotificationManager::class.java).cancel(ID_ALARM) } catch (e: Exception) {}
        try { if (wake?.isHeld == true) wake?.release() } catch (e: Exception) {}
    }

    private fun info(text: String, late: Boolean) {
        val pi = PendingIntent.getActivity(this, 4, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(this, CH_INFO)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(if (late) "⏰ Dukaan late khuli" else "🔓 Dukaan khuli")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
        try {
            if (lastPic.isNotEmpty()) {
                val bytes = Base64.decode(lastPic, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) b.setLargeIcon(bmp).setStyle(NotificationCompat.BigPictureStyle().bigPicture(bmp))
            }
        } catch (e: Exception) {}
        try { getSystemService(NotificationManager::class.java).notify(9, b.build()) } catch (e: Exception) {}
    }

    // ---------- notification ----------

    private fun channels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_RUN, "Alarm sun raha hai", NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, "Raat ka alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)            // awaaz hum khud bajate hain (alarm wali)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CH_INFO, "Dukaan khuli", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun runNote(text: String): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CH_RUN)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Dukaan Camera — pehra")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun setStatus(s: String) {
        if (status == s) return
        status = s
        try { getSystemService(NotificationManager::class.java).notify(ID_RUN, runNote(s)) } catch (e: Exception) {}
    }

    private fun sleep(ms: Long) { try { Thread.sleep(ms) } catch (e: Exception) {} }
}
