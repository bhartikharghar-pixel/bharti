package com.bharti.pro.data

import com.google.firebase.firestore.FieldValue
import java.time.Instant

/**
 * v153 (sirf offline app): "Item badlo" aur "Is maal me se tag banao" bina website ke.
 * Live app me ye kaam website ke hi code se hote hain (InvJob), wahan ye file nahi chalti.
 *  - edit = inventory.html saveEdit, tag = confirmTagging (wahi khaane, wahi barcode, wahi Fine).
 *  - Sab ek saath likhta hai (pakka): ya poora, ya kuch nahi.
 *  - Website se ek farak: poora loose tag ho jaye to alag "extracted" record NAHI, sirf asli maal "removed".
 *    Dono likhne par wahi wazan do baar Gaya ginta hai.
 */
object StockFix {
    private val db get() = Repo.db
    private fun j(v: Double) = OrderWriter.jsNum(v)
    private fun r3(v: Double) = jsFixed(v, 3)
    private fun gross(d: Doc) = anyNum(d["grossWt"]).let { if (it != 0.0) it else anyNum(d["weight"]) }

    /** Tag wala maal sirf tag wali category me, loose sirf loose wali me. Abhi wali category hamesha rahe. */
    fun cats(item: Doc, all: List<String>, modes: Map<*, *>?): List<String> {
        val loose = item.str("barcode").uppercase().startsWith("LOOSE"); val cur = item.str("category")
        return all.filter { it == cur || it == "Other" || StockWriter.isBulk(it, modes) == loose }
    }

    suspend fun edit(id: String, metal: String, cat: String, name: String, huid: String, g: Double, s: Double) = pakka {
        if (g <= 0) throw IllegalStateException("Gross wazan likho")
        if (s < 0 || s >= g) throw IllegalStateException("Stone ka wazan gross se kam hona chahiye")
        val ref = db.collection("inventory").document(id)
        val it = ref.bGet().data ?: throw IllegalStateException("Item nahi mila")
        if (it.str("status") in setOf("sold", "removed", "extracted", "cancelled")) throw IllegalStateException("Ye maal ab stock me nahi hai")
        val n = Math.max(0.0, r3(g - s)); val nm = name.trim()
        val u = linkedMapOf<String, Any?>("metal" to metal, "category" to cat, "huid" to huid.trim(), "grossWt" to j(g), "stoneWt" to j(s),
            "netWt" to j(n), "fineWt" to j(n * StockWriter.purityFactor(it.str("purity"))))
        u["wtLog"] = MetalMilan.wtLog(it, n)
        if (nm.isNotEmpty()) { u["name"] = nm; if (it.str("barcode").startsWith("LOOSE")) u["subFolder"] = nm }
        ref.bUpdate(u)
    }

    /** Lautata hai naye tag wale item ki id */
    suspend fun tag(srcId: String, cat: String, sub: String, weights: List<Double>, photo: String, thumb: String): List<String> = pakka {
        val ref = db.collection("inventory").document(srcId)
        val it = ref.bGet().data ?: throw IllegalStateException("Maal nahi mila")
        if (it.str("status") != "stock") throw IllegalStateException("Ye maal ab stock me nahi hai")
        val ws = weights.filter { w -> w > 0 }
        val sum = r3(ws.sum()); val have = gross(it)
        if (sum <= 0) throw IllegalStateException("Sahi wazan likho")
        if (sum > have + 0.01) throw IllegalStateException("Itna maal nahi hai, bacha ${String.format(java.util.Locale.US, "%.3f", have)} g")
        val taken = db.collection("inventory").bGet().documents.map { d -> d.getString("barcode") ?: "" }.toMutableList()
        val codes = CatCode.read() // v174
        val now = Instant.now().toString(); val doc = "EXT-" + StockWriter.newId()
        val pur = it.str("purity"); val pf = StockWriter.purityFactor(pur)
        val silv = Calc.isSilver(it); val metal = if (silv) "Silver" else "Gold"
        val out = ArrayList<String>()
        ws.forEachIndexed { k, g ->
            val id = StockWriter.newId().toString()
            val bc = if (silv) StockWriter.silBarcode(cat.take(3).uppercase(), k, taken) else StockWriter.safeBarcode(cat, taken, codes)
            val m = linkedMapOf<String, Any?>("barcode" to bc, "category" to cat, "name" to sub.ifBlank { cat }, "purity" to pur, "metal" to metal,
                "grossWt" to j(g), "netWt" to j(g), "fineWt" to j(g * pf), "pieces" to 1L, "status" to "stock", "source" to "extraction",
                "addedDate" to now, "docNo" to doc, "image" to "", "imageUrl" to "", "photoRef" to photo.isNotEmpty(), "photoThumb" to thumb, "photoSig" to "", "id" to id)
            db.collection("inventory").document(id).bSet(m)
            if (photo.isNotEmpty()) db.collection("photos").document("inv_photo_$id").bSet(linkedMapOf("id" to "inv_photo_$id", "kind" to "inv_photo", "refId" to id, "data" to photo, "savedAt" to now))
            out.add(id)
        }
        val up = LinkedHashMap<String, Any?>()
        if (have - sum <= 0.01) {
            up["status"] = "removed"; up["removeDocNo"] = doc; up["removeDate"] = now; up["removeCancelled"] = false
        } else {
            val id = StockWriter.newId().toString()
            db.collection("inventory").document(id).bSet(linkedMapOf("barcode" to it.str("barcode") + "-EXT-" + id, "category" to it["category"],
                "name" to it.str("name").ifBlank { it.str("category") } + " (Extracted)", "purity" to it["purity"], "metal" to metal, "grossWt" to j(sum), "stoneWt" to 0L,
                "netWt" to j(sum), "fineWt" to j(sum * pf), "pieces" to ws.size.toLong(), "status" to "extracted", "addedDate" to it["addedDate"],
                "removeDate" to now, "removeDocNo" to doc, "source" to "extraction", "id" to id))
            val net0 = if (it["netWt"] != null) anyNum(it["netWt"]) else have
            val net = Math.max(0.0, r3(net0 - sum))
            up["grossWt"] = j(r3(have - sum)); up["netWt"] = j(net); up["fineWt"] = j(r3(net * pf))
            up["pieces"] = Math.max(1L, (anyNum(it["pieces"]).toLong().let { p -> if (p == 0L) 1L else p }) - ws.size)
        }
        // chaandi ka product hisaab (SilverHisaab) bikri / badlav se chalta hai: tag me gaya wazan "Badlav" me dikhe
        if (SilverHisaab.isLoose(it)) { val b = Calc.itemWt(it); up["adjustLog"] = FieldValue.arrayUnion(linkedMapOf("date" to now, "before" to j(b), "after" to j(if (have - sum <= 0.01) 0.0 else r3(b - sum)), "why" to "Tag banaya $doc")) }
        ref.bUpdate(up)
        out
    }

    // ───── v156: History ki parchi (StockDocEdit / StockHistory) ─────
    class Row(val id: String, val pur: String, val met: String, val g: Double, val s: Double)

    /** saveDocumentChanges: sirf badle item */
    suspend fun saveDoc(rows: List<Row>) = pakka {
        for (r in rows) {
            if (r.g <= 0) throw IllegalStateException("Gross wazan likho")
            if (r.s < 0 || r.s >= r.g) throw IllegalStateException("Stone ka wazan gross se kam hona chahiye")
            val ref = db.collection("inventory").document(r.id)
            val it = ref.bGet().data ?: throw IllegalStateException("Item nahi mila")
            val n = r3(r.g - r.s)
            ref.bUpdate(mapOf("purity" to r.pur, "metal" to r.met, "grossWt" to j(r.g), "stoneWt" to j(r.s), "netWt" to j(n), "fineWt" to j(n * StockWriter.purityFactor(r.pur)), "wtLog" to MetalMilan.wtLog(it, n)))
        }
    }

    /** cancelDocument. Tag wali parchi (EXT-) dono taraf se poori ulti hoti hai: naye tag radd, wazan wapas asli loose me. */
    suspend fun cancelDoc(docNo: String, inn: Boolean) = pakka {
        val inv = db.collection("inventory").bGet().documents.map { d -> (d.data ?: emptyMap()) + ("_docId" to d.id) }
        fun ref(d: Doc) = db.collection("inventory").document(d.str("_docId"))
        val came = inv.filter { it.str("docNo") == docNo }; val went = inv.filter { it.str("removeDocNo") == docNo }
        val stuck = "Ye parchi cancel nahi ho sakti! Iska kuch maal bik gaya, order me rakha hai ya hata diya gaya hai."
        if (docNo.startsWith("EXT-")) {
            if (came.any { it.str("status") !in setOf("stock", "cancelled") }) throw IllegalStateException(stuck)
            if (went.none { it.str("status") == "removed" || it.str("status") == "extracted" }) throw IllegalStateException("Ye parchi pehle hi cancel ho chuki hai")
            came.forEach { ref(it).bUpdate(mapOf("status" to "cancelled")) }
            val now = Instant.now().toString(); val dup = StockRange.tagDup(inv)
            for (x in went) {
                if (x.str("status") == "removed") {
                    val u = linkedMapOf<String, Any?>("status" to "stock", "removeCancelled" to true); u["backLog"] = MetalMilan.backLog(x); log(x, 0.0, Calc.itemWt(x), now, docNo, u); ref(x).bUpdate(u)
                } else if (x.str("status") == "extracted") {
                    if (dup(x)) { ref(x).bUpdate(mapOf("status" to "cancelled", "removeCancelled" to true)); continue }
                    val bc = x.str("barcode").replace(Regex("-EXT-\\d+$"), "")
                    val src = inv.firstOrNull { it.str("barcode") == bc && it.str("purity") == x.str("purity") && it.str("status") == "stock" }
                    if (src == null) { ref(x).bUpdate(mapOf("status" to "stock", "removeCancelled" to true, "backLog" to MetalMilan.backLog(x))); continue } // asli loose ab nahi: alag item bankar wapas
                    val net = r3(Calc.itemWt(src) + Calc.itemWt(x))
                    val u = linkedMapOf<String, Any?>("grossWt" to j(r3(gross(src) + gross(x))), "netWt" to j(net), "fineWt" to j(r3(net * StockWriter.purityFactor(src.str("purity")))),
                        "pieces" to anyNum(src["pieces"]).toLong() + anyNum(x["pieces"]).toLong())
                    log(src, Calc.itemWt(src), net, now, docNo, u); ref(src).bUpdate(u)
                    ref(x).bUpdate(mapOf("status" to "cancelled", "removeCancelled" to true))
                }
            }
        } else if (inn) {
            if (came.any { it.str("status") in setOf("sold", "removed", "order_reserved") }) throw IllegalStateException(stuck)
            came.forEach { ref(it).bUpdate(mapOf("status" to "cancelled")) }
        } else went.filter { it.str("status") == "removed" }.forEach { ref(it).bUpdate(mapOf("status" to "stock", "removeCancelled" to true, "backLog" to MetalMilan.backLog(it))) }
    }
    private fun log(d: Doc, before: Double, after: Double, now: String, docNo: String, u: MutableMap<String, Any?>) {
        if (SilverHisaab.isLoose(d)) u["adjustLog"] = FieldValue.arrayUnion(linkedMapOf("date" to now, "before" to j(before), "after" to j(after), "why" to "Tag radd $docNo"))
    }
}
