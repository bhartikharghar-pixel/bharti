package com.bharti.camviewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Viewer apna update khud: GitHub se naya APK utaro, phir Install ki screen.
 * (Android ka niyam: "Install" ek baar dabana padta hai.)
 */
object SelfUpdate {
    private const val REPO = "https://api.github.com/repos/bhartikharghar-pixel/bharti/releases/tags/"
    private const val APK = "https://github.com/bhartikharghar-pixel/bharti/releases/download/viewer-apk-latest/BhartiCamViewer.apk"

    @Volatile var viewerLatest = 0
    @Volatile var cameraLatest = 0

    fun current(): Int = BuildConfig.VERSION_CODE

    private fun build(tag: String): Int = try {
        val k = URL(REPO + tag).openConnection() as HttpURLConnection
        k.connectTimeout = 10000; k.readTimeout = 15000
        k.setRequestProperty("Accept", "application/vnd.github+json")
        val body = JSONObject(k.inputStream.bufferedReader().readText()).optString("body")
        k.disconnect()
        Regex("build no\\.\\)\\s*:\\s*(\\d+)").find(body)?.groupValues?.get(1)?.toInt() ?: 0
    } catch (e: Exception) { 0 }

    /** Dono app ke sabse naye number (peeche ke thread me), phir done() main thread par */
    fun check(done: () -> Unit) {
        Thread {
            val v = build("viewer-apk-latest"); val c = build("camera-apk-latest")
            if (v > 0) viewerLatest = v
            if (c > 0) cameraLatest = c
            Handler(Looper.getMainLooper()).post(done)
        }.start()
    }

    fun run(a: Activity) {
        val h = Handler(Looper.getMainLooper())
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(a).setTitle("Ek baar ki ijazat")
                .setMessage("Viewer ko apna update install karne ki ijazat do. Agli screen par \"Allow\" chalu karo, phir wapas aakar dobara Update dabao.")
                .setPositiveButton("Theek") { _, _ ->
                    try {
                        a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName)))
                    } catch (e: Exception) {}
                }.setNegativeButton("Rehne do", null).show()
            return
        }
        val tv = TextView(a).apply { text = "Utar raha hai… 0%"; textSize = 16f; setPadding(Ui.dp(a, 24), Ui.dp(a, 20), 0, 0) }
        val dlg = AlertDialog.Builder(a).setTitle("📱 Viewer update").setView(tv).setCancelable(false).show()
        Thread {
            var f: File? = null
            try {
                val dir = File(a.cacheDir, "apk").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val out = File(dir, "BhartiCamViewer.apk")
                val k = URL(APK).openConnection() as HttpURLConnection
                k.connectTimeout = 15000; k.readTimeout = 30000; k.instanceFollowRedirects = true
                val total = k.contentLengthLong
                var got = 0L; var last = -1
                k.inputStream.use { ins ->
                    out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = ins.read(buf); if (n < 0) break
                            os.write(buf, 0, n); got += n
                            if (total > 0) {
                                val p = (got * 100 / total).toInt()
                                if (p != last) { last = p; h.post { tv.text = "Utar raha hai… $p%" } }
                            }
                        }
                    }
                }
                k.disconnect()
                if (total <= 0 || got >= total) f = out
            } catch (e: Exception) {}
            val res = f
            h.post {
                try { dlg.dismiss() } catch (e: Exception) {}
                if (res == null) { Toast.makeText(a, "Update nahi utra — internet check karo", Toast.LENGTH_LONG).show(); return@post }
                try {
                    val uri = FileProvider.getUriForFile(a, a.packageName + ".fileprovider", res)
                    a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                } catch (e: Exception) { Toast.makeText(a, "Install screen nahi khuli", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }
}
