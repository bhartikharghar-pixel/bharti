package com.bharti.pro.offline

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.JsonReader
import android.util.JsonToken
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.io.File
import java.io.InputStream
import java.io.Writer
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/**
 * Offline app ka backup (v144). File wahi roop ki hai jo website / live app banati hai (har khaana = record ki list + __docId),
 * par ek-ek record karke likhi / padhi jaati hai: photo wala bada data bhi memory me ek saath nahi aata.
 */
object OfflineBackup {
    const val FOLDER = "Offline App Backup"
    const val PREFIX = "Offline_Backup_"
    private const val KEEP_LOCAL = 7
    private val db get() = FirebaseFirestore.getInstance()
    private fun q(s: String) = Js.str(mapOf("k" to s)).let { it.substring(5, it.length - 1) }

    /** Poora data file me. Lautata hai: kitne record. Beech me koi save nahi chalta, isliye aadha hisaab nahi aata. (background thread se bulao) */
    fun export(f: File): Int {
        val n = Tasks.await(db.exclusive {
            var total = 0; val counts = LinkedHashMap<String, Any?>()
            f.outputStream().bufferedWriter(Charsets.UTF_8).use { w ->
                w.write("{")
                for (col in SqlStore.cols()) {
                    w.write(q(col)); w.write(":[")
                    var c = 0
                    SqlStore.each(col) { id, json -> if (c++ > 0) w.write(","); row(w, id, json) }
                    w.write("],"); counts[col] = c.toLong(); total += c
                }
                w.write("\"__meta\":" + Js.str(mapOf("app" to "BhartiJewellers", "from" to "offline", "version" to 2L, "createdAt" to Instant.now().toString(), "counts" to counts)))
                w.write(",\"__localStorage\":{}}")
            }
            total
        })
        // Bani hui file dobara padh kar gino: adhoori file ko "backup ho gaya" kabhi na kahein
        var seen = 0; f.inputStream().use { read(it) { _, _, _ -> seen++ } }
        if (seen != n) { f.delete(); throw IllegalStateException("Backup file poori nahi bani ($seen / $n). Phone me jagah dekho.") }
        BackupLock.seal(f) { var k = 0; read(it) { _, _, _ -> k++ }; drain(it); k == n } // v149: password laga ho to file lock
        return n
    }
    @Suppress("UNCHECKED_CAST")
    private fun row(w: Writer, id: String, json: String) {
        val j = if (json.contains("\"__ts\"")) Js.str(plain(Js.map(json)) as M) else json // Timestamp website wale roop me
        w.write("{\"__docId\":" + q(id))
        if (j.length > 2) { w.write(","); w.write(j, 1, j.length - 1) } else w.write("}")
    }
    private fun plain(v: Any?): Any? = when (v) {
        is Timestamp -> mapOf("seconds" to v.seconds, "nanoseconds" to v.nanoseconds.toLong())
        is Map<*, *> -> LinkedHashMap<String, Any?>().also { m -> v.forEach { (k, x) -> m[k as String] = plain(x) } }
        is List<*> -> v.map { plain(it) }
        else -> v
    }

    /** File padho: har record par [on] (khaana, id, data). id na mile to "" */
    private fun read(s: InputStream, on: (String, String, MutableMap<String, Any?>) -> Unit) {
        val r = JsonReader(s.bufferedReader(Charsets.UTF_8)); r.beginObject()
        while (r.hasNext()) {
            val col = r.nextName()
            if (col.startsWith("__") || r.peek() != JsonToken.BEGIN_ARRAY) { r.skipValue(); continue }
            r.beginArray()
            while (r.hasNext()) {
                @Suppress("UNCHECKED_CAST") val m = value(r) as? MutableMap<String, Any?> ?: continue
                on(col, m.remove("__docId")?.toString()?.ifEmpty { null } ?: m["id"]?.toString() ?: m["key"]?.toString() ?: "", m)
            }
            r.endArray()
        }
        r.endObject()
    }
    private fun value(r: JsonReader): Any? = when (r.peek()) {
        JsonToken.BEGIN_OBJECT -> LinkedHashMap<String, Any?>().also { m -> r.beginObject(); while (r.hasNext()) { val k = r.nextName(); m[k] = value(r) }; r.endObject() }
        JsonToken.BEGIN_ARRAY -> ArrayList<Any?>().also { l -> r.beginArray(); while (r.hasNext()) l.add(value(r)); r.endArray() }
        JsonToken.STRING -> r.nextString()
        JsonToken.BOOLEAN -> r.nextBoolean()
        JsonToken.NULL -> { r.nextNull(); null }
        else -> r.nextString().let { t -> if (t.any { it == '.' || it == 'e' || it == 'E' }) t.toDouble() else t.toLongOrNull() ?: t.toDouble() }
    }

    /** aakhri tukde tak padho, taaki kati hui file pakdi jaye */
    private fun drain(s: InputStream) { val b = ByteArray(8192); while (s.read(b) >= 0) { } }

    /** Wapas lao: pehle poori file jaancho (kharab file se aadha data na chadhe), phir record set(merge). Lautata hai (likhe, bina id ke chhode) */
    fun restore(open0: () -> InputStream, onStep: (Int) -> Unit): Pair<Int, Int> {
        val open = { BackupLock.plain(open0) }
        var ok = 0
        try { open().use { s -> read(s) { _, id, _ -> if (id.isNotEmpty()) ok++ }; drain(s) } }
        catch (e: Exception) { throw IllegalStateException("Ye backup file kharab ya adhoori hai, kuch nahi badla") }
        if (ok == 0) throw IllegalStateException("Is file me koi data nahi mila")
        var done = 0; var skip = 0; var size = 0; var n = 0; var b = db.batch()
        fun flush() { if (n > 0) { Tasks.await(b.commit()); onStep(done) }; b = db.batch(); n = 0; size = 0 }
        open().use { s ->
            read(s) { col, id, m ->
                if (id.isEmpty() || id.contains('/')) skip++
                else {
                    b.set(db.collection(col).document(id), m, SetOptions.merge()); done++; n++
                    size += m.values.sumOf { (it as? String)?.length ?: 50 }
                    if (n >= 300 || size > 3_000_000) flush()
                }
            }
        }
        flush()
        BackupLock.adopt()
        return done to skip
    }

    /** password wali file = .ssb */
    fun ext(f: File) = if (BackupCrypt.isLocked(f)) ".ssb" else ".json"

    /** Phone ke Downloads/Offline App Backup me copy: app hatane par bhi ye file rehti hai. Aakhri 7 rakhte hain. */
    fun saveToDownloads(ctx: Context, f: File) {
        val nm = PREFIX + SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date()) + ext(f)
        if (Build.VERSION.SDK_INT < 29) {
            val dir = File(ctx.getExternalFilesDir(null), FOLDER).apply { mkdirs() }
            f.copyTo(File(dir, nm), true)
            dir.listFiles()?.filter { it.name.startsWith(PREFIX) }?.sortedByDescending { it.name }?.drop(KEEP_LOCAL)?.forEach { it.delete() }
            return
        }
        val cr = ctx.contentResolver; val base = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = cr.insert(base, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, nm); put(MediaStore.Downloads.MIME_TYPE, if (nm.endsWith(".ssb")) "application/octet-stream" else "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER); put(MediaStore.Downloads.IS_PENDING, 1)
        }) ?: throw IllegalStateException("Downloads me file nahi bani")
        try {
            (cr.openOutputStream(uri) ?: throw IllegalStateException("Downloads me file nahi bani")).use { o -> f.inputStream().use { it.copyTo(o, 64 * 1024) } }
            cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { try { cr.delete(uri, null, null) } catch (_: Exception) {}; throw e }
        try { // sirf apni banayi hui purani file
            cr.query(base, arrayOf(MediaStore.Downloads._ID), MediaStore.Downloads.DISPLAY_NAME + " LIKE ?", arrayOf("$PREFIX%"), MediaStore.Downloads.DISPLAY_NAME + " DESC")?.use { c ->
                var i = 0; while (c.moveToNext()) if (i++ >= KEEP_LOCAL) try { cr.delete(ContentUris.withAppendedId(base, c.getLong(0)), null, null) } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }
}
