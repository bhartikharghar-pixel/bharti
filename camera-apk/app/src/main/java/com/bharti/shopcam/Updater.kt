package com.bharti.shopcam

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Viewer se "update karo": GitHub se naya APK utaro, phir install ki screen.
 * Android ka niyam: camera phone par ek baar "Install" dabana padta hai.
 */
object Updater {
    private const val API = "https://api.github.com/repos/bhartikharghar-pixel/bharti/releases/tags/camera-apk-latest"
    private const val APK = "https://github.com/bhartikharghar-pixel/bharti/releases/download/camera-apk-latest/BhartiShopCam.apk"

    @Volatile var msg = ""
    @Volatile var busy = false
    @Volatile var latest = 0

    fun current(): Int = BuildConfig.VERSION_CODE

    /** GitHub par sabse naya build number (0 = pata nahi chala) */
    fun check(): Int = try {
        val k = URL(API).openConnection() as HttpURLConnection
        k.connectTimeout = 10000; k.readTimeout = 15000
        k.setRequestProperty("Accept", "application/vnd.github+json")
        val body = JSONObject(k.inputStream.bufferedReader().readText()).optString("body")
        k.disconnect()
        Regex("build no\\.\\)\\s*:\\s*(\\d+)").find(body)?.groupValues?.get(1)?.toInt() ?: 0
    } catch (e: Exception) { 0 }

    fun start(c: Context, force: Boolean) {
        if (busy) return
        busy = true
        val app = c.applicationContext
        Thread {
            try {
                msg = "GitHub dekh raha hai…"
                latest = check()
                if (!force && latest > 0 && latest <= current()) {
                    msg = "✅ Sabse naya version pehle se hai (" + current() + ")"
                    return@Thread
                }
                val dir = File(app.getExternalFilesDir(null) ?: app.filesDir, "apk").apply { mkdirs() }
                val f = File(dir, "BhartiShopCam.apk")
                val tmp = File(dir, "dl.part")
                val k = URL(APK).openConnection() as HttpURLConnection
                k.connectTimeout = 15000; k.readTimeout = 30000
                k.instanceFollowRedirects = true
                val total = k.contentLengthLong
                var got = 0L; var lastPct = -1
                k.inputStream.use { ins ->
                    tmp.outputStream().use { os ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val n = ins.read(buf); if (n < 0) break
                            os.write(buf, 0, n); got += n
                            if (total > 0) {
                                val p = (got * 100 / total).toInt()
                                if (p != lastPct) { lastPct = p; msg = "Utar raha hai… $p%" }
                            }
                        }
                    }
                }
                k.disconnect()
                if (total > 0 && got < total) { msg = "❌ Adhoora utra, dobara try karo"; tmp.delete(); return@Thread }
                f.delete(); tmp.renameTo(f)
                install(app, f)
            } catch (e: Exception) {
                msg = "❌ Update nahi utra: " + (e.message ?: "")
            } finally { busy = false }
        }.start()
    }

    private fun install(c: Context, f: File) {
        val allowed = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()
        val i = if (allowed) {
            val uri = FileProvider.getUriForFile(c, c.packageName + ".fileprovider", f)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        msg = if (allowed) "📲 Camera phone par \"Install\" dabao (notification me bhi hai)"
              else "⚠️ Camera phone par pehle \"Unknown apps\" ki ijazat do, phir Viewer se dobara Update dabao"
        // screen khuli ho to seedha khul jayega; warna notification
        try { c.startActivity(i) } catch (e: Exception) {}
        try {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("upd") == null)
                nm.createNotificationChannel(NotificationChannel("upd", "App update", NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(c, 11, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(c, "upd")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(if (allowed) "📲 Dukaan Camera ka naya update" else "⚠️ Update ke liye ijazat chahiye")
                .setContentText(if (allowed) "Dabao aur Install karo" else "Dabao aur \"Allow\" karo")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi).setAutoCancel(true).build()
            nm.notify(78, n)
        } catch (e: Exception) {}
    }
}
