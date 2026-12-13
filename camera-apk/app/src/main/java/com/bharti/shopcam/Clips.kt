package com.bharti.shopcam

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clip phone ke apne folder me rehte hain:
 *   files/segs/   -> ghoomta buffer (chhote tukde, apne aap mitte rehte hain)
 *   files/clips/  -> save hue clip + uski jaankari (.json)
 */
object Clips {
    fun segDir(c: Context) = File(c.filesDir, "segs").apply { mkdirs() }
    fun clipDir(c: Context) = File(c.getExternalFilesDir(null) ?: c.filesDir, "clips").apply { mkdirs() }

    fun stamp(t: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(t))

    /** Ek clip ki jaankari likho */
    fun writeInfo(c: Context, mp4: File, at: Long, reason: String, bill: String?, tags: String?) {
        val j = JSONObject()
            .put("at", at)
            .put("reason", reason)
            .put("bill", bill ?: "")
            .put("tags", tags ?: "")
            .put("size", mp4.length())
        File(mp4.parentFile, mp4.nameWithoutExtension + ".json").writeText(j.toString())
    }

    fun list(c: Context): List<File> =
        (clipDir(c).listFiles { f -> f.name.endsWith(".mp4") } ?: emptyArray())
            .sortedByDescending { it.lastModified() }

    fun info(mp4: File): JSONObject = try {
        val j = File(mp4.parentFile, mp4.nameWithoutExtension + ".json")
        if (j.exists()) JSONObject(j.readText()) else JSONObject()
    } catch (e: Exception) { JSONObject() }

    /** Clip ki chhoti photo (entry ke pal ki) */
    fun thumb(mp4: File) = File(mp4.parentFile, mp4.nameWithoutExtension + ".jpg")
    fun saveThumb(mp4: File, b: android.graphics.Bitmap) {
        try {
            thumb(mp4).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, it) }
        } catch (e: Exception) {}
    }

    fun delete(mp4: File) {
        File(mp4.parentFile, mp4.nameWithoutExtension + ".json").delete()
        thumb(mp4).delete()
        mp4.delete()
    }

    fun usedBytes(c: Context): Long = list(c).sumOf { it.length() }

    /** Purane clip hatao: din ki seema aur jagah ki seema, dono se */
    fun cleanup(c: Context): Int {
        var removed = 0
        val days = Prefs.keepDays(c)
        val cutoff = System.currentTimeMillis() - days * 24L * 3600_000L
        for (f in list(c)) if (f.lastModified() < cutoff) { delete(f); removed++ }

        val cap = Prefs.maxGb(c) * 1024L * 1024L * 1024L
        var used = usedBytes(c)
        if (used > cap) {
            // sabse purane pehle hatao
            for (f in list(c).reversed()) {
                if (used <= cap) break
                used -= f.length(); delete(f); removed++
            }
        }
        return removed
    }
}
