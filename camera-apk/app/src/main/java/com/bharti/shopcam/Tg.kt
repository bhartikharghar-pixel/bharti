package com.bharti.shopcam

import android.content.Context
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Telegram par alert bhejna. Mufat hai, kahin se bhi pahunchta hai,
 * Firebase ki zaroorat nahi. Setup: @BotFather se bot banao, token yahan daalo.
 *
 * Saari call background thread se karni hai (net ka kaam hai).
 */
object Tg {

    @Volatile var lastErr = ""
    @Volatile var sent = 0
    @Volatile var lastAt = 0L

    fun on(c: Context) = Prefs.tgToken(c).isNotBlank() && Prefs.tgChat(c).isNotBlank()

    /** Sirf likha hua message */
    fun text(c: Context, msg: String): Boolean {
        if (!on(c)) { lastErr = "token / chat id nahi bhara"; return false }
        return try {
            val u = "https://api.telegram.org/bot" + Prefs.tgToken(c) + "/sendMessage" +
                    "?chat_id=" + URLEncoder.encode(Prefs.tgChat(c), "UTF-8") +
                    "&text=" + URLEncoder.encode(msg, "UTF-8")
            val cn = URL(u).openConnection() as HttpURLConnection
            cn.connectTimeout = 10000; cn.readTimeout = 15000
            done(cn)
        } catch (e: Exception) { lastErr = e.message ?: "net ki galti"; false }
    }

    /** Tasveer ke saath (us pal ka camera frame) */
    fun photo(c: Context, msg: String, bmp: Bitmap?): Boolean {
        if (bmp == null || bmp.isRecycled) return text(c, msg)
        if (!on(c)) { lastErr = "token / chat id nahi bhara"; return false }
        return try {
            val jpg = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, jpg)
            val bd = "bjcam" + System.currentTimeMillis()
            val cn = URL("https://api.telegram.org/bot" + Prefs.tgToken(c) + "/sendPhoto")
                .openConnection() as HttpURLConnection
            cn.requestMethod = "POST"; cn.doOutput = true
            cn.connectTimeout = 10000; cn.readTimeout = 25000
            cn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$bd")
            val o = DataOutputStream(cn.outputStream)
            fun field(n: String, v: String) {
                o.writeBytes("--$bd\r\nContent-Disposition: form-data; name=\"$n\"\r\n\r\n")
                o.write(v.toByteArray(Charsets.UTF_8)); o.writeBytes("\r\n")
            }
            field("chat_id", Prefs.tgChat(c))
            field("caption", msg)
            o.writeBytes("--$bd\r\nContent-Disposition: form-data; name=\"photo\"; " +
                    "filename=\"cam.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n")
            o.write(jpg.toByteArray()); o.writeBytes("\r\n--$bd--\r\n")
            o.flush(); o.close()
            done(cn)
        } catch (e: Exception) { lastErr = e.message ?: "net ki galti"; false }
    }

    /**
     * File bhejo: method = sendAudio / sendVideo, field = audio / video
     */
    fun file(c: Context, method: String, field: String, f: java.io.File, mime: String, caption: String,
             extra: Map<String, String> = emptyMap()): Boolean {
        if (!on(c)) { lastErr = "token / chat id nahi bhara"; return false }
        return try {
            val bd = "bjcam" + System.currentTimeMillis()
            val cn = URL("https://api.telegram.org/bot" + Prefs.tgToken(c) + "/" + method)
                .openConnection() as HttpURLConnection
            cn.requestMethod = "POST"; cn.doOutput = true
            cn.connectTimeout = 15000; cn.readTimeout = 90000
            cn.setChunkedStreamingMode(64 * 1024)
            cn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$bd")
            val o = DataOutputStream(cn.outputStream)
            fun fieldW(n: String, v: String) {
                o.writeBytes("--$bd\r\nContent-Disposition: form-data; name=\"$n\"\r\n\r\n")
                o.write(v.toByteArray(Charsets.UTF_8)); o.writeBytes("\r\n")
            }
            fieldW("chat_id", Prefs.tgChat(c))
            fieldW("caption", caption)
            for ((k, v) in extra) fieldW(k, v)
            o.writeBytes("--$bd\r\nContent-Disposition: form-data; name=\"$field\"; " +
                    "filename=\"" + f.name + "\"\r\nContent-Type: $mime\r\n\r\n")
            f.inputStream().use { it.copyTo(o) }
            o.writeBytes("\r\n--$bd--\r\n")
            o.flush(); o.close()
            done(cn)
        } catch (e: Exception) { lastErr = e.message ?: "net ki galti"; false }
    }

    /** Bot ko ek message bhejne ke baad chat id khud dhoondh lo */
    fun findChat(c: Context): String {
        val t = Prefs.tgToken(c)
        if (t.isBlank()) { lastErr = "pehle token bharo"; return "" }
        return try {
            val cn = URL("https://api.telegram.org/bot$t/getUpdates")
                .openConnection() as HttpURLConnection
            cn.connectTimeout = 10000; cn.readTimeout = 15000
            val ok = cn.responseCode in 200..299
            val body = (if (ok) cn.inputStream else cn.errorStream).bufferedReader().readText()
            cn.disconnect()
            val j = org.json.JSONObject(body)
            if (!j.optBoolean("ok")) { lastErr = why(body); return "" }
            val a = j.optJSONArray("result")
            if (a == null || a.length() == 0) { lastErr = "bot ko pehle Telegram me 'hi' bhejo"; return "" }
            for (i in a.length() - 1 downTo 0) {
                val e = a.getJSONObject(i)
                val m = e.optJSONObject("message") ?: e.optJSONObject("channel_post")
                val id = m?.optJSONObject("chat")?.opt("id")?.toString()
                if (!id.isNullOrBlank()) { lastErr = ""; return id }
            }
            lastErr = "chat id nahi mila"; ""
        } catch (e: Exception) { lastErr = e.message ?: "net ki galti"; "" }
    }

    private fun done(cn: HttpURLConnection): Boolean {
        val ok = cn.responseCode in 200..299
        val body = try {
            (if (ok) cn.inputStream else cn.errorStream).bufferedReader().readText()
        } catch (e: Exception) { "" }
        cn.disconnect()
        return if (ok) { sent++; lastAt = System.currentTimeMillis(); lastErr = ""; true }
        else { lastErr = why(body); false }
    }

    private fun why(s: String): String = try {
        val d = org.json.JSONObject(s).optString("description")
        if (d.isNotBlank()) d else s.take(120)
    } catch (e: Exception) { if (s.isBlank()) "Telegram ne mana kiya" else s.take(120) }
}
