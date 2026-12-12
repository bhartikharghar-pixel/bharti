package com.bharti.jewellers

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebResourceResponse
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Chupke se backup: dikhne wala screen nahi. Ek chhupa WebView settings.html?autobackup=1 kholta hai
 * (wahi login jo app me hai), poora data JSON me nikalta hai, hum use Drive me daalte hain.
 */
class DriveBackupService : Service() {
    companion object {
        @Volatile var running = false
        private const val CH_PROGRESS = "drive_backup_progress"
        private const val CH_RESULT = "drive_backup_result"
        private const val NOTIF_PROGRESS = 7301
        private const val NOTIF_RESULT = 7302
        private const val BACKUP_URL = "https://appassets.androidplatform.net/assets/www/settings.html?autobackup=1"
        private const val TIMEOUT_MS = 8 * 60 * 1000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var wake: PowerManager.WakeLock? = null
    private var tmp: File? = null
    private var out: FileOutputStream? = null
    @Volatile private var finished = false
    private var manual = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_NOT_STICKY
        running = true
        finished = false
        manual = intent?.getBooleanExtra("manual", false) == true
        startFg()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bharti:drivebackup").apply { acquire(TIMEOUT_MS + 60_000L) }
        } catch (_: Exception) { }

        if (BuildConfig.SALES_APP || !DriveBackup.connected(this)) {
            end(false, "Google Drive jura nahi hai")
            return START_NOT_STICKY
        }
        handler.post { startWebView() }
        handler.postDelayed({ end(false, "Time khatam. Backup poora nahi ho paya, internet check karo.") }, TIMEOUT_MS)
        return START_NOT_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CH_PROGRESS, "Backup chal raha hai", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel(CH_RESULT, "Backup ka nateeja", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val n: Notification = NotificationCompat.Builder(this, CH_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_kaam)
            .setContentTitle("Drive backup ho raha hai...")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIF_PROGRESS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIF_PROGRESS, n)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun startWebView() {
        if (finished) return
        try {
            val wv = WebView(applicationContext)
            webView = wv
            val s = wv.settings
            s.javaScriptEnabled = true
            s.domStorageEnabled = true
            s.databaseEnabled = true
            s.userAgentString = s.userAgentString + " BhartiJewellersApp/1.0"
            wv.addJavascriptInterface(Bridge(), "BackupBridge")
            // Offline: page app ke andar assets/www se aata hai
            val loader = WebViewAssetLoader.Builder()
                .setDomain(MainActivity.SITE_HOST)
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
                .build()
            wv.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    return loader.shouldInterceptRequest(request.url)
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) end(false, "Page nahi khula.")
                }
            }
            wv.resumeTimers()
            wv.loadUrl(BACKUP_URL)
        } catch (e: Exception) {
            end(false, "Backup shuru nahi hua: ${e.message}")
        }
    }

    /** settings.html ka JS yahan data bhejta hai: begin() -> chunk()... -> done() ya fail() */
    inner class Bridge {
        @JavascriptInterface
        fun begin() {
            try {
                out?.close()
                val f = File(cacheDir, "drive_backup.json")
                tmp = f
                out = FileOutputStream(f)
            } catch (e: Exception) { end(false, "Phone me jagah nahi mili") }
        }

        @JavascriptInterface
        fun chunk(s: String) {
            try { out?.write(s.toByteArray(Charsets.UTF_8)) } catch (e: Exception) { end(false, "File likhne me galti") }
        }

        @JavascriptInterface
        fun done(info: String) {
            try { out?.close() } catch (_: Exception) { }
            out = null
            val f = tmp
            if (f == null || finished) return
            Thread {
                try {
                    val size = DriveBackup.upload(this@DriveBackupService, f)
                    var failedParts = ""
                    var records = 0
                    try {
                        val j = JSONObject(info)
                        records = j.optInt("records")
                        val fa = j.optJSONArray("failed")
                        if (fa != null && fa.length() > 0) {
                            val names = (0 until fa.length()).joinToString(", ") { fa.getString(it) }
                            failedParts = " (ye hissa nahi aaya: $names)"
                        }
                    } catch (_: Exception) { }
                    val mb = String.format(java.util.Locale.US, "%.1f", size / 1048576.0)
                    end(true, "Backup Drive me gaya: $records records, $mb MB$failedParts", failedParts.isNotEmpty())
                } catch (e: DriveBackup.DriveException) {
                    end(false, e.message ?: "Drive me upload nahi hua")
                } catch (e: Exception) {
                    end(false, "Upload nahi hua. Internet check karo.")
                }
            }.start()
        }

        @JavascriptInterface
        fun fail(msg: String) { end(false, msg) }
    }

    @Synchronized
    private fun end(ok: Boolean, msg: String, partial: Boolean = false) {
        if (finished) return
        finished = true
        DriveBackup.record(this, ok, msg)
        showResult(ok, msg, partial)
        handler.post {
            try { webView?.stopLoading(); webView?.destroy() } catch (_: Exception) { }
            webView = null
            try { out?.close() } catch (_: Exception) { }
            try { tmp?.delete() } catch (_: Exception) { }
            try { if (wake?.isHeld == true) wake?.release() } catch (_: Exception) { }
            running = false
            stopForeground(true)
            stopSelf()
        }
    }

    private fun showResult(ok: Boolean, msg: String, partial: Boolean) {
        val open = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_URL, "https://appassets.androidplatform.net/assets/www/settings.html")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(this, 7303, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = if (ok && !partial) "✅ Drive backup ho gaya" else if (ok) "⚠️ Backup gaya, par adhura" else "❌ Drive backup nahi hua"
        val n = NotificationCompat.Builder(this, CH_RESULT)
            .setSmallIcon(R.drawable.ic_stat_kaam)
            .setContentTitle(title)
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(this).notify(NOTIF_RESULT, n) } catch (_: SecurityException) { }
    }

    override fun onDestroy() {
        running = false
        try { if (wake?.isHeld == true) wake?.release() } catch (_: Exception) { }
        super.onDestroy()
    }
}
