package com.bharti.pro.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Kaam & Yaad (kaam.html) — dukaan ka kaam ('kaam') + grahak ka kaam (customers.inquiries) hubahu */
object KaamWriter {
    private val db get() = Repo.db
    val REASONS = listOf(
        "Kaam (Yaad)" to "Kaam (customer ne diya)", "Item Not in Stock" to "Maal mangwana (stock me nahi)",
        "Waiting for Rate Drop" to "Rate girne ka intezaar", "Out of Budget" to "Budget kam",
        "Didn't Like Design" to "Design pasand nahi", "Just Browsing" to "Sirf dekhne aaye",
    )

    /** stamp(): "20 Dec, 03:45 pm" */
    fun stamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM, hh:mm a", Locale("en", "IN"))).replace("AM", "am").replace("PM", "pm")

    data class K(val src: String, val key: String, val cid: String, val qid: Any?, val idx: Int, val id: String,
                 val name: String, val mobile: String, val title: String, val task: String, val reason: String,
                 val due: String, val status: String, val history: List<String>, val price: String, val doneAt: String)

    private fun dueOf(q: Doc): String = q.str("dueDate").ifEmpty { if (q.str("reason") == "Kaam (Yaad)" || (truthy(q["occasion"]) && q.str("occasion") != "None")) q.str("date") else "" }

    /** build() */
    fun build(custs: List<Doc>, shop: List<Doc>): List<K> {
        val out = ArrayList<K>()
        custs.forEach { c -> c.list("inquiries").forEachIndexed { idx, q ->
            val qid = q["id"]
            val item = q.str("item").ifEmpty { q.str("task") }
            out.add(K("c", "c|${c.str("id")}|${if (qid != null) q.str("id") else "i$idx"}", c.str("_docId").ifEmpty { c.str("id") }, qid, idx, "",
                c.str("name"), c.str("mobile"), item, if (q.str("task").isNotEmpty() && q.str("task") != q.str("item")) q.str("task") else "",
                q.str("reason"), dueOf(q), q.str("status").ifEmpty { "Active" }, (q["history"] as? List<*>)?.map { it.toString() } ?: emptyList(),
                q.str("price"), q.str("doneAt")))
        } }
        shop.forEach { k -> out.add(K("s", "s|${k.str("id")}", "", null, 0, k.str("_docId").ifEmpty { k.str("id") }, k.str("party").ifEmpty { "Dukaan" }, "",
            k.str("title"), "", "Dukaan", k.str("dueDate"), k.str("status").ifEmpty { "Active" }, (k["history"] as? List<*>)?.map { it.toString() } ?: emptyList(), "", k.str("doneAt"))) }
        return out
    }

    /** mutate(): kaam badlo. fn = (record) -> "delete" ya null */
    @Suppress("UNCHECKED_CAST")
    private suspend fun mutate(x: K, fn: (MutableMap<String, Any?>) -> Unit) {
        if (x.src == "c") {
            val ref = db.collection("customers").document(x.cid)
            val c = ref.get().await().data ?: throw IllegalStateException("Customer nahi mila")
            val inq = ((c["inquiries"] as? List<*>) ?: throw IllegalStateException("Customer nahi mila")).map { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } }.toMutableList()
            var i = if (x.qid != null) inq.indexOfFirst { it?.get("id") != null && it["id"].toString() == x.qid.toString() } else -1
            if (i < 0) i = x.idx
            val q = inq.getOrNull(i) ?: throw IllegalStateException("Kaam nahi mila")
            if (q["history"] !is List<*>) q["history"] = ArrayList<String>()
            fn(q)
            ref.set(mapOf("inquiries" to inq), SetOptions.merge()).await()
        } else {
            val ref = db.collection("kaam").document(x.id)
            val k = ref.get().await().data ?: throw IllegalStateException("Kaam nahi mila")
            val m = LinkedHashMap<String, Any?>(k)
            if (m["history"] !is List<*>) m["history"] = ArrayList<String>()
            fn(m)
            val upd = HashMap<String, Any?>(m)
            if (!m.containsKey("doneAt") && k.containsKey("doneAt")) upd["doneAt"] = FieldValue.delete()
            ref.update(upd).await()
        }
    }

    private fun hist(q: MutableMap<String, Any?>, line: String) {
        val h = ArrayList<Any?>((q["history"] as? List<*>) ?: emptyList<Any>()); h.add(0, line); q["history"] = h
    }

    suspend fun done(x: K) = mutate(x) { q -> q["status"] = "Done"; q["doneAt"] = Instant.now().toString(); hist(q, "[${stamp()}] ✓ Kaam ho gaya") }
    suspend fun reopen(x: K) = mutate(x) { q -> q["status"] = "Active"; q.remove("doneAt"); hist(q, "[${stamp()}] ↩ Wapas khola") }

    /** shift(): tarikh aage (aaj ya aage wali tarikh se) */
    suspend fun shift(x: K, n: Long): String {
        val t = LocalDate.now().toString()
        val base = if (x.due.isNotEmpty() && x.due > t) x.due else t
        val nd = LocalDate.parse(base).plusDays(n).toString()
        mutate(x) { q ->
            q["dueDate"] = nd
            if (x.src == "c" && q["reason"] == "Kaam (Yaad)") q["date"] = nd
            hist(q, "[${stamp()}] Tarikh aage: ${fmtD(nd)}")
        }
        return nd
    }

    suspend fun note(x: K, text: String) = mutate(x) { q -> hist(q, "[${stamp()}] 📝 $text") }

    /** saveForm (badlo) hubahu */
    suspend fun edit(x: K, title: String, reason: String, price: String, party: String, due: String, note: String) = mutate(x) { q ->
        if (x.src == "c") {
            q["item"] = title; if (q["reason"] == "Kaam (Yaad)") q["task"] = title
            q["reason"] = reason; q["price"] = price; q["dueDate"] = due; if (q["reason"] == "Kaam (Yaad)") q["date"] = due
        } else { q["title"] = title; q["party"] = party.trim(); q["dueDate"] = due }
        hist(q, "[${stamp()}] Badla" + if (note.isNotEmpty()) ": $note" else "")
    }

    /** del hubahu: grahak ka kaam inquiries se nikalo, dukaan ka kaam mitao */
    @Suppress("UNCHECKED_CAST")
    suspend fun delete(x: K) {
        if (x.src == "c") {
            val ref = db.collection("customers").document(x.cid)
            val c = ref.get().await().data ?: throw IllegalStateException("Customer nahi mila")
            val inq = ((c["inquiries"] as? List<*>) ?: throw IllegalStateException("Customer nahi mila")).toMutableList()
            var i = if (x.qid != null) inq.indexOfFirst { (it as? Map<String, Any?>)?.get("id")?.toString() == x.qid.toString() } else -1
            if (i < 0) i = x.idx
            if (inq.getOrNull(i) == null) throw IllegalStateException("Kaam nahi mila")
            inq.removeAt(i)
            ref.set(mapOf("inquiries" to inq), SetOptions.merge()).await()
        } else {
            val ref = db.collection("kaam").document(x.id)
            if (!ref.get().await().exists()) throw IllegalStateException("Kaam nahi mila")
            ref.delete().await()
        }
    }

    fun fmtD(s: String): String = try { LocalDate.parse(s).format(DateTimeFormatter.ofPattern("d MMM", Locale("en", "IN"))) } catch (_: Exception) { s }

    private var lastId = 0L
    @Synchronized private fun newId(): Long { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n }

    /** saveForm (naya): dukaan ka kaam */
    suspend fun addShop(title: String, party: String, due: String, note: String, viaVoice: Boolean = false) {
        val id = newId().toString()
        val m = linkedMapOf<String, Any?>("title" to title, "party" to party, "dueDate" to due, "status" to "Active", "createdAt" to Instant.now().toString())
        if (viaVoice) m["viaVoice"] = true // smart-voice.js jaisa
        m["history"] = listOf("[${stamp()}] Kaam joda" + (if (viaVoice) " (🎤 se)" else "") + if (note.isNotEmpty()) ": $note" else ""); m["id"] = id
        db.collection("kaam").document(id).set(m).await()
    }

    /** saveForm (naya): grahak ka kaam — purana grahak (docId) ya naya (naam + mobile) */
    @Suppress("UNCHECKED_CAST")
    suspend fun addCustomer(custDocId: String?, newName: String, newMob: String, title: String, reason: String, price: String, due: String, note: String) {
        var docId = custDocId
        if (docId == null) {
            if (newName.isBlank()) throw IllegalStateException("Customer chuno ya naya customer ka naam likho")
            val mob = newMob.filter { it.isDigit() }.takeLast(10)
            val same = if (mob.length == 10) db.collection("customers").get().await().documents.firstOrNull { (it.getString("mobile") ?: it.get("mobile")?.toString() ?: "").filter { ch -> ch.isDigit() }.takeLast(10) == mob } else null
            docId = same?.id ?: run {
                val id = newId().toString()
                db.collection("customers").document(id).set(linkedMapOf("name" to newName.trim(), "mobile" to newMob.trim(), "tags" to emptyList<Any>(), "redeemedCoins" to 0L,
                    "joined" to Instant.now().toString(), "inquiries" to emptyList<Any>(), "id" to id)).await()
                id
            }
        }
        val ref = db.collection("customers").document(docId!!)
        val c = ref.get().await().data ?: throw IllegalStateException("Customer nahi mila")
        val inq = ArrayList<Any?>((c["inquiries"] as? List<*>) ?: emptyList<Any>())
        inq.add(linkedMapOf("id" to newId(), "item" to title, "task" to if (reason == "Kaam (Yaad)") title else "", "reason" to reason, "price" to price,
            "occasion" to "None", "date" to due, "dueDate" to due, "status" to "Active", "history" to listOf("[${stamp()}] Kaam joda" + if (note.isNotEmpty()) ": $note" else "")))
        ref.set(mapOf("inquiries" to inq), SetOptions.merge()).await()
    }
}
