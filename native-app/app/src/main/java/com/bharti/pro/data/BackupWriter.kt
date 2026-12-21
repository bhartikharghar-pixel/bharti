package com.bharti.pro.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Backup & Restore — settings.html buildBackupObject / exportData / importData hubahu:
 * har khaane ki saari record + __docId, __meta (counts); restore = har record set(merge) usi id par.
 * __localStorage (website ki phone wali cheezein) app me nahi hoti, isliye khaali jaata hai / restore me chhoda jaata hai.
 */
object BackupWriter {
    private val db get() = Repo.db
    val STORE_NAMES = listOf("settings", "merchants", "customers", "inventory", "sales", "loans", "purchases", "rate_cuts", "merchant_payments",
        "orders", "karigars", "schemes", "deposits", "cashflow", "old_gold", "employees", "salary_payments", "leaves", "daybook_closures", "jangads", "photos", "kaam")

    class Out(val json: String, val total: Int, val failed: List<String>)

    private fun toJson(v: Any?): Any? = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put(k.toString(), toJson(x)) } }
        is List<*> -> JSONArray().also { a -> v.forEach { a.put(toJson(it)) } }
        is Timestamp -> JSONObject().put("seconds", v.seconds).put("nanoseconds", v.nanoseconds)
        is Double -> if (v.isNaN() || v.isInfinite()) JSONObject.NULL else v
        is Float -> if (v.isNaN() || v.isInfinite()) JSONObject.NULL else v.toDouble()
        is Number, is Boolean, is String -> v
        else -> v.toString()
    }

    suspend fun build(onStep: (String) -> Unit = {}): Out {
        val root = JSONObject()
        val counts = JSONObject()
        var total = 0
        val failed = ArrayList<String>()
        for (s in STORE_NAMES) {
            onStep(s)
            try {
                val snap = db.collection(s).get().await()
                val arr = JSONArray()
                snap.documents.forEach { d -> val m = LinkedHashMap<String, Any?>(d.data ?: emptyMap()); m["__docId"] = d.id; arr.put(toJson(m)) }
                root.put(s, arr); counts.put(s, arr.length()); total += arr.length()
            } catch (_: Exception) { failed.add(s) }
        }
        root.put("__meta", JSONObject().put("app", "BhartiJewellers").put("version", 2).put("createdAt", Instant.now().toString()).put("counts", counts))
        root.put("__localStorage", JSONObject())
        return Out(root.toString(), total, failed)
    }

    private fun fromJson(v: Any?): Any? = when (v) {
        JSONObject.NULL, null -> null
        is JSONObject -> LinkedHashMap<String, Any?>().also { m -> v.keys().forEach { k -> m[k] = fromJson(v.get(k)) } }
        is JSONArray -> (0 until v.length()).map { fromJson(v.get(it)) }
        is Int -> v.toLong()
        else -> v
    }

    /** Restore: lautata hai (likhe, bina id ke chhode) */
    suspend fun restore(text: String, onStep: (Int) -> Unit = {}): Pair<Int, Int> {
        val data = JSONObject(text)
        var done = 0; var skipped = 0
        for (s in STORE_NAMES) {
            val arr = data.optJSONArray(s) ?: continue
            for (i in 0 until arr.length()) {
                @Suppress("UNCHECKED_CAST")
                val item = fromJson(arr.get(i)) as? LinkedHashMap<String, Any?> ?: continue
                val docId = item.remove("__docId")?.toString()?.takeIf { it.isNotEmpty() }
                val id = (docId ?: item["id"] ?: item["key"])?.toString()
                if (id.isNullOrEmpty()) { skipped++; continue }
                db.collection(s).document(id).set(item, SetOptions.merge()).await()
                done++
                if (done % 50 == 0) onStep(done)
            }
        }
        return done to skipped
    }
}
