package com.bharti.shopcam

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ghar wale Viewer phone tak khabar - Firebase Realtime Database ke zariye.
 * Camera yahan likhta hai:  <link>/bjcam/<code>/last.json
 * Viewer wahi jagah lagataar sunta rehta hai, badalte hi alarm.
 */
object Remote {
    @Volatile var lastErr = ""
    @Volatile var lastOk = 0L

    fun on(c: Context) = Prefs.rtdbUrl(c).startsWith("https://")

    fun push(c: Context, kind: String, text: String, bmp: Bitmap?): Boolean {
        if (!on(c)) { lastErr = "Firebase link nahi bhara"; return false }
        return try {
            val j = JSONObject()
                .put("at", System.currentTimeMillis())
                .put("kind", kind)
                .put("text", text)
                .put("cam", Prefs.camName(c))
            if (bmp != null && !bmp.isRecycled) j.put("pic", small(bmp))
            val k = URL(Prefs.rtdbUrl(c) + "/bjcam/" + Prefs.pairCode(c) + "/last.json")
                .openConnection() as HttpURLConnection
            k.requestMethod = "PUT"; k.doOutput = true
            k.connectTimeout = 8000; k.readTimeout = 10000
            k.setRequestProperty("Content-Type", "application/json")
            k.outputStream.use { it.write(j.toString().toByteArray(Charsets.UTF_8)) }
            val code = k.responseCode
            if (code !in 200..299) {
                lastErr = "Firebase ne mana kiya ($code) — rules check karo"
                try { lastErr += ": " + (k.errorStream?.bufferedReader()?.readText() ?: "").take(120) } catch (e: Exception) {}
                k.disconnect(); return false
            }
            k.inputStream.close(); k.disconnect()
            lastErr = ""; lastOk = System.currentTimeMillis()
            true
        } catch (e: Exception) { lastErr = e.message ?: "net ki galti"; false }
    }

    /** 320px ki chhoti photo, base64 me (Firebase me 15-20 KB) */
    private fun small(b: Bitmap): String {
        val sc = minOf(1f, 320f / maxOf(b.width, b.height))
        val s = Bitmap.createScaledBitmap(b, (b.width * sc).toInt().coerceAtLeast(1), (b.height * sc).toInt().coerceAtLeast(1), true)
        val o = ByteArrayOutputStream()
        s.compress(Bitmap.CompressFormat.JPEG, 60, o)
        if (s !== b) s.recycle()
        return Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    }
}
