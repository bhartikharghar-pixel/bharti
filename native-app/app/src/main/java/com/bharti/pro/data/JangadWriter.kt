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
}
