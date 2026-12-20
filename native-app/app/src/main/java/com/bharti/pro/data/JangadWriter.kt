package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/** jangad.html closeItem hubahu: ek item wapas / rakh liya, sab band to jangad band, inventory ka onJangad saaf */
object JangadWriter {
    private val db get() = Repo.db

    fun isSilv(i: Doc): Boolean {
        val m = i["metal"]; if (m != null && m != "" && m != false) return m.toString().lowercase() == "silver"
        return Regex("SIL|CHANDI|92\\.5|99\\.9", RegexOption.IGNORE_CASE).containsMatchIn(i.str("purity")) || i.str("barcode").uppercase().startsWith("SIL")
    }

    fun wtTxt(items: List<Doc>): String {
        var g = 0.0; var s = 0.0
        items.forEach { val w = QuickDay.pf(it["wt"]); if (isSilv(it)) s += w else g += w }
        val p = mutableListOf<String>()
        if (g > 0 || s == 0.0) p += "Sona ${f3(g)} g"
        if (s > 0) p += "Chaandi ${f3(s)} g"
        return p.joinToString(" + ")
    }
    fun f3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)

    /** how = "returned" | "kept"; d = YYYY-MM-DD */
    @Suppress("UNCHECKED_CAST")
    suspend fun closeItem(docId: String, k: Int, how: String, d: String) {
        val ref = db.collection("jangads").document(docId)
        val j = ref.get().await().data ?: throw IllegalStateException("Jangad nahi mila")
        if (d < j.str("date")) throw IllegalStateException("Jangad ki tareekh se pehle ki tareekh nahi ho sakti")
        val items = ((j["items"] as? List<*>) ?: emptyList<Any>()).map { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } ?: LinkedHashMap() }
        val it = items.getOrNull(k) ?: throw IllegalStateException("Item nahi mila")
        if (it["status"] != "out") throw IllegalStateException("Ye item pehle hi band ho chuka hai")
        it["status"] = how; it["closedDate"] = d
        val upd = linkedMapOf<String, Any?>("items" to items)
        if (items.all { x -> x["status"] != "out" }) { upd["status"] = "closed"; upd["closedDate"] = d }
        ref.set(upd, SetOptions.merge()).await()
        val isL = j["dir"] == "liya"
        val inv = it["invId"]
        if (!isL && inv != null && inv.toString().isNotEmpty()) {
            val ir = db.collection("inventory").document(inv.toString())
            val snap = ir.get().await()
            val on = snap.data?.get("onJangad")
            if (snap.exists() && on != null && on != false && on != "" && on != 0L) ir.set(mapOf("onJangad" to null), SetOptions.merge()).await()
        }
    }

    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }

    /** Stock item → jangad row (pickInv) */
    fun rowFromInv(i: Doc): LinkedHashMap<String, Any?> = linkedMapOf(
        "invId" to i["id"], "barcode" to i.str("barcode"), "name" to (i.str("category").ifEmpty { i.str("name") }.ifEmpty { "Item" }),
        "purity" to i.str("purity"), "wt" to OrderWriter.jsNum(if (truthy(i["netWt"])) QuickDay.pf(i["netWt"]) else QuickDay.pf(i["grossWt"])),
        "grossWt" to OrderWriter.jsNum(QuickDay.pf(i["grossWt"])), "huid" to i.str("huid"), "pcs" to 1L, "metal" to if (isSilv(i)) "Silver" else "Gold")

    /** Haath se row (addLiyaRow) */
    fun manualRow(name: String, wt: Double, pcs: Int, purity: String, metal: String): LinkedHashMap<String, Any?> =
        linkedMapOf("name" to name, "wt" to OrderWriter.jsNum(wt), "pcs" to pcs.toLong(), "purity" to purity, "metal" to metal)

    /** saveNew hubahu. Lautata hai jangad no. */
    suspend fun saveNew(dir: String, party: String, mobile: String, date: String, note: String, rows: List<LinkedHashMap<String, Any?>>, allJ: List<Doc>, merchants: List<Doc>, lock: OfficeWriter.DayLock?): String {
        if (party.isBlank()) throw IllegalStateException("Party ka naam bharein")
        if (rows.isEmpty()) throw IllegalStateException("Kam se kam ek maal jodein")
        val prefix = if (dir == "liya") "JNL-" else "JNG-"
        val n = allJ.count { it.str("dir") == dir } + 1
        val m = merchants.firstOrNull { it.str("name").trim().lowercase() == party.trim().lowercase() }
        val no = prefix + n.toString().padStart(3, '0')
        val id = newId()
        val rec = linkedMapOf<String, Any?>("dir" to dir, "no" to no, "party" to party.trim(), "merchantId" to m?.get("id"),
            "mobile" to (mobile.trim().ifEmpty { m?.str("mobile") ?: "" }), "date" to (lock?.target?.toString() ?: date), "note" to note.trim(),
            "status" to "open", "createdAt" to java.time.Instant.now().toString(),
            "items" to rows.map { r -> LinkedHashMap(r).also { it["status"] = "out"; it["closedDate"] = null } }, "id" to id)
        db.collection("jangads").document(id).set(rec).await()
        if (dir == "diya") for (r in rows) {
            val inv = r["invId"]?.toString() ?: continue
            val ir = db.collection("inventory").document(inv)
            if (ir.get().await().exists()) ir.set(mapOf("onJangad" to linkedMapOf("id" to id, "no" to no, "party" to party.trim(), "date" to date)), SetOptions.merge()).await()
        }
        return no
    }
}
