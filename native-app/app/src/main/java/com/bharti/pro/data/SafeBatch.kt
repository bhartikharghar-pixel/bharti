package com.bharti.pro.data

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * v115: Pakka save. Ek kaam (bill, cancel, edit, purchase) ki saari entry ek hi WriteBatch me,
 * taaki ya to sab save ho ya kuch nahi. Net jaane par bhi batch phone me ek saath likha jata hai
 * aur net aate hi ek saath server par jata hai (beech ka aadha-adhoora save nahi hota).
 * read() isi batch ki pending entry dikhata hai (jaise edit me pehle maal wapas, phir dobara bika).
 */
class SafeBatch {
    private val db = Repo.db
    private val b = db.batch()
    private val server = HashMap<String, Map<String, Any?>?>()
    private val ops = HashMap<String, MutableList<Pair<Char, Map<String, Any?>?>>>()
    var count = 0; private set

    private fun add(ref: DocumentReference, kind: Char, data: Map<String, Any?>?) {
        count++
        if (count > 490) throw IllegalStateException("Ek saath bahut saari entry ($count). Kaam ko chhote hisson me karein.")
        ops.getOrPut(ref.path) { mutableListOf() }.add(kind to data)
    }

    /** Server/cache ka data + is batch ki pending entry */
    suspend fun read(ref: DocumentReference): MutableMap<String, Any?>? {
        val p = ref.path
        if (!server.containsKey(p)) server[p] = ref.get().await().data
        var cur: MutableMap<String, Any?>? = server[p]?.toMutableMap()
        for ((k, d) in ops[p].orEmpty()) when (k) {
            'S' -> cur = d!!.filterValues { it !is FieldValue }.toMutableMap()
            'M', 'U' -> { val c = cur ?: HashMap(); d!!.forEach { (kk, v) -> if (v !is FieldValue) c[kk] = v }; cur = c }
            'D' -> cur = null
        }
        return cur
    }

    fun set(ref: DocumentReference, data: Map<String, Any?>, merge: Boolean = false) {
        add(ref, if (merge) 'M' else 'S', data)
        if (merge) b.set(ref, data, SetOptions.merge()) else b.set(ref, data)
    }

    fun update(ref: DocumentReference, data: Map<String, Any?>) {
        add(ref, 'U', data)
        b.update(ref, data)
    }

    fun delete(ref: DocumentReference) {
        add(ref, 'D', null)
        b.delete(ref)
    }

    /** Kuch docs ki list par is batch ki pending entry lagao (list me "_docId" ho) */
    fun overlay(col: String, list: List<MutableMap<String, Any?>>): List<MutableMap<String, Any?>> {
        val out = ArrayList<MutableMap<String, Any?>>()
        for (d in list) {
            val p = "$col/" + (d["_docId"]?.toString() ?: "")
            var cur: MutableMap<String, Any?>? = d
            for ((k, x) in ops[p].orEmpty()) when (k) {
                'S' -> cur = x!!.filterValues { it !is FieldValue }.toMutableMap().also { it["_docId"] = d["_docId"] }
                'M', 'U' -> { val c = cur ?: HashMap(); x!!.forEach { (kk, v) -> if (v !is FieldValue) c[kk] = v }; cur = c }
                'D' -> cur = null
            }
            cur?.let { out.add(it) }
        }
        // is batch me bane naye docs
        ops.forEach { (p, l) ->
            if (!p.startsWith("$col/")) return@forEach
            val id = p.substringAfter("/")
            if (list.any { it["_docId"]?.toString() == id }) return@forEach
            var cur: MutableMap<String, Any?>? = null
            for ((k, x) in l) when (k) {
                'S' -> cur = x!!.filterValues { it !is FieldValue }.toMutableMap()
                'M', 'U' -> { val c = cur ?: HashMap(); x!!.forEach { (kk, v) -> if (v !is FieldValue) c[kk] = v }; cur = c }
                'D' -> cur = null
            }
            cur?.let { it["_docId"] = id; out.add(it) }
        }
        return out
    }

    /**
     * Sab ek saath. Batch commit hote hi phone me poora likha jata hai; server ka jawab 8 second tak dekhte hain.
     * Net na ho to entry phone me surakshit rehti hai aur net aate hi apne aap chali jaati hai.
     * Lautata hai: true = server par pahunch gaya, false = abhi phone me (net aane par jayega).
     */
    suspend fun commit(): Boolean {
        if (count == 0) return true
        val t = b.commit()
        return withTimeoutOrNull(8000) { t.await(); true } ?: false
    }
}
