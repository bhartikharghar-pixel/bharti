package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant

/**
 * Stock me naya item — inventory.html saveManualEntry hubahu (photo ke bina; photo website ke HUID & Photo page par):
 *  - Individual: 1 piece = 1 barcode (Sona: generateSafeBarcode = category ke 3 akshar + sabse bada + 1, 3 ank;
 *    Chaandi: SIL-<3 akshar>-<Date.now ke aakhri 4>); kai piece = har piece ka alag barcode, naam "<naam> 1", "<naam> 2"
 *  - Bulk / Loose (MIX ya category mode bulk): barcode LOOSE-<CAT>-<FOLDER>-<PURITY>; pehle se stock me ho to usi me wazan/piece jodo
 *  - id = Date.now() (db.js addItem), docNo = DOC-<Date.now()>
 */
object StockWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized internal fun newId(): Long { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n }
    private fun j(v: Double) = OrderWriter.jsNum(v)
    private fun r3(v: Double) = Math.round(v * 1000) / 1000.0

    /** inventory.html getPurityFactor */
    fun purityFactor(key: String): Double {
        if (key.isEmpty()) return 1.0
        if (key == "24K" || key == "Silver") return 1.0
        if (key == "22K") return 0.9166
        if (key == "18K") return 0.75
        if (key == "Silver 92.5%") return 0.925
        if (key.contains("%")) key.replace("%", "").trim().toDoubleOrNull()?.let { return it / 100 }
        return 1.0
    }

    /** populatePurityDropdowns: (value, label) */
    @Suppress("UNCHECKED_CAST")
    fun purities(metal: String, rates: Map<String, Any?>?): List<Pair<String, String>> {
        val l = ArrayList<Pair<String, String>>()
        val key: String
        if (metal == "Gold") { l += "24K" to "24K"; l += "22K" to "22K"; l += "18K" to "18K"; key = "customPurities" }
        else { l += "Silver" to "Chaandi 99.9"; l += "Silver 92.5%" to "Chaandi 92.5"; key = "customSilverPurities" }
        ((rates?.get(key) as? List<*>) ?: emptyList<Any>()).mapNotNull { it as? Map<String, Any?> }.forEach { cp ->
            val pct = cp["pct"]?.toString() ?: return@forEach
            l += "$pct%" to "${cp["name"] ?: pct} ($pct%)"
        }
        return l
    }

    /** getCategoryMode */
    fun isBulk(cat: String, modes: Map<*, *>?): Boolean {
        val u = cat.uppercase()
        if (u == "MIX" || u.contains("LOOSE") || u.contains("BULK")) return true
        if (cat == "Fine") return true
        return modes?.get(cat) == "bulk"
    }

    internal fun safeBarcode(cat: String, taken: MutableList<String>, codes: Map<*, *>?): String {
        val prefix = CatCode.of(cat, codes) // v174
        var mx = 0
        taken.forEach { b -> if (b.startsWith(prefix)) Regex("^\\d+").find(b.substring(prefix.length))?.value?.toIntOrNull()?.let { if (it > mx) mx = it } }
        val code = prefix + (mx + 1).toString().padStart(3, '0')
        taken.add(code)
        return code
    }

    /**
     * v167: Naya item form me dikhane ke liye agle tag (save jaisa hi hisaab). filled = us piece ka wazan likha hai.
     * Khaali chhoda piece (jiske baad wala bhara ho) save me jodta nahi, isliye uska tag "" aur number aage nahi badhta. Chandi ka number samay se banta hai: khaali.
     */
    fun nextTags(cat: String, silver: Boolean, filled: List<Boolean>, inv: List<Doc>, codes: Map<*, *>? = null): List<String> {
        if (cat.isEmpty() || silver) return filled.map { "" }
        val taken = inv.map { it.str("barcode") }.toMutableList(); val last = filled.lastIndexOf(true)
        return filled.mapIndexed { k, f -> if (!f && k < last) "" else safeBarcode(cat, taken, codes) }
    }

    /** SIL-<3 akshar>-<Date.now ke aakhri 4><piece>; pehle se ho to aage ank */
    internal fun silBarcode(prefix: String, k: Int, taken: MutableList<String>): String {
        var b: String; var x = 0
        do { b = "SIL-$prefix-" + System.currentTimeMillis().toString().takeLast(4) + (if (k >= 0) k.toString() else "") + (if (x > 0) x.toString() else ""); x++ } while (taken.contains(b))
        taken.add(b); return b
    }

    class Piece(val gross: Double, val stone: Double)
    class In(
        val metal: String, val category: String, val purity: String, val bulk: Boolean, val useFolder: Boolean, val subCat: String,
        /** v148: 0 = sirf wazan wali category (piece nahi gine jate) */
        val pieces: Int, val gross: Double, val stone: Double, val perPiece: List<Piece>,
    )

    /** Lautata hai naye (tag wale) item ke docId — inhi ka tag chhapta hai */
    suspend fun save(i: In): List<String> {
        val prod = LooseKey.takeProduct() // v105: chaandi product (box = category). pakka dobara chal sakta hai, isliye bahar
        return pakka { save0(i, prod) } // v119
    }
    private suspend fun save0(i: In, prod: String): List<String> {
        if (i.category.isBlank()) throw IllegalStateException("Category chuniye")
        // v119: do phone ek saath naya maal daalein to ek hi barcode na bane. Stock padhne se PEHLE ye nishan padho:
        // beech me doosre phone ne maal daala to nishan badla milega aur poora kaam taaze stock par dobara chalega.
        val mark = db.collection("settings").document("stock_add_mark")
        mark.bGet()
        val codes = CatCode.read() // v174
        val all = db.collection("inventory").bGet().documents.map { d -> (d.data ?: emptyMap()) + ("_docId" to d.id) }
        val taken = all.map { it.str("barcode") }.toMutableList()
        val now = Instant.now().toString()
        val docNo = "DOC-" + System.currentTimeMillis()
        val cat = i.category
        val purity = i.purity
        val pf = purityFactor(purity)
        var name = ""
        if (!i.bulk || i.useFolder) name = i.subCat.trim()
        if (name.isEmpty()) name = if (i.bulk) "General Loose" else cat
        val out = ArrayList<String>()
        mark.bSet(mapOf("key" to "stock_add_mark", "value" to docNo + "-" + (1000..9999).random()))

        if (i.bulk && prod.isNotBlank()) {
            if (i.gross <= 0) throw IllegalStateException("Sahi wazan likhiye")
            val g = i.gross; val s = i.stone; val n = Math.max(0.0, g - s); val f = n * pf
            val ex = all.firstOrNull { it.str("category") == cat && it.str("product").equals(prod, true) && it.str("purity") == purity && it.str("status") == "stock" && it.str("barcode").uppercase().startsWith("LOOSE") }
                ?: all.firstOrNull { it.str("category") == cat && it.str("product").isBlank() && it.str("purity") == purity && it.str("status") == "stock" && it.str("barcode").uppercase().startsWith("LOOSE")
                    && all.none { o -> o.str("category") == cat && o.str("status") == "stock" && o.str("product").isNotBlank() } }
            if (ex != null) {
                db.collection("inventory").document(ex.str("_docId")).bSet(mapOf(
                    "grossWt" to j(r3(QuickDay.pf(ex["grossWt"]) + g)), "stoneWt" to j(r3(QuickDay.pf(ex["stoneWt"]) + s)),
                    "netWt" to j(r3(QuickDay.pf(ex["netWt"]) + n)), "fineWt" to j(r3(QuickDay.pf(ex["fineWt"]) + f)),
                    "pieces" to (QuickDay.pf(ex["pieces"]).toLong() + i.pieces), "metal" to i.metal, "product" to prod,
                    "addLog" to com.google.firebase.firestore.FieldValue.arrayUnion(LooseKey.logEntry(LooseKey.newKey(), now, g, n, f, i.pieces.toLong()).toMutableMap().also { it["by"] = "manual" }),
                ), SetOptions.merge())
            } else {
                val id = newId().toString()
                db.collection("inventory").document(id).bSet(linkedMapOf<String, Any?>(
                    "barcode" to SilverBox.barcode(cat, prod, purity), "category" to cat, "product" to prod, "name" to "Loose $prod ($purity)",
                    "purity" to purity, "metal" to i.metal, "grossWt" to j(g), "stoneWt" to j(s), "netWt" to j(n), "fineWt" to j(f),
                    "pieces" to maxOf(1, i.pieces).toLong(), "status" to "stock", "source" to "manual", "addedDate" to now, "docNo" to docNo,
                    "huid" to "", "image" to "", "imageUrl" to "", "id" to id,
                ))
            }
            return out
        }
        if (i.bulk) {
            if (i.gross <= 0) throw IllegalStateException("Sahi wazan likhiye")
            val g = i.gross; val s = i.stone; val n = Math.max(0.0, g - s); val f = n * pf
            val folder = if (i.useFolder) name else "General Loose"
            val clean = { x: String -> x.replace(Regex("[^a-zA-Z0-9]"), "").uppercase() }
            val barcode = "LOOSE-${clean(cat)}-${clean(folder)}-${clean(purity)}"
            val ex = all.firstOrNull { it.str("barcode") == barcode && it.str("purity") == purity && it.str("status") == "stock" }
            if (ex != null) {
                db.collection("inventory").document(ex.str("_docId")).bSet(mapOf(
                    "grossWt" to j(r3(QuickDay.pf(ex["grossWt"]) + g)), "stoneWt" to j(r3(QuickDay.pf(ex["stoneWt"]) + s)),
                    "netWt" to j(r3(QuickDay.pf(ex["netWt"]) + n)), "fineWt" to j(r3(QuickDay.pf(ex["fineWt"]) + f)),
                    "pieces" to (QuickDay.pf(ex["pieces"]).toLong() + i.pieces), "subFolder" to folder, "metal" to i.metal,
                ), SetOptions.merge())
            } else {
                val id = newId().toString()
                db.collection("inventory").document(id).bSet(linkedMapOf<String, Any?>(
                    "barcode" to barcode, "category" to cat, "name" to if (i.useFolder) folder else "Loose $cat $purity", "subFolder" to folder,
                    "purity" to purity, "metal" to i.metal, "grossWt" to j(g), "stoneWt" to j(s), "netWt" to j(n), "fineWt" to j(f),
                    "pieces" to maxOf(1, i.pieces).toLong(), "status" to "stock", "source" to "manual", "addedDate" to now, "docNo" to docNo,
                    "huid" to "", "image" to "", "imageUrl" to "", "id" to id,
                ))
            }
            return out // loose ka tag nahi chhapta (autoPrint)
        }

        val silv = i.metal == "Silver"
        val prefix = if (cat == "MIX") "MIX" else cat.take(3).uppercase()
        val list = if (i.pieces <= 1) listOf(Piece(i.gross, i.stone)) else i.perPiece.filter { it.gross > 0 }
        if (list.isEmpty() || list.any { it.gross <= 0 }) throw IllegalStateException("Sahi wazan likhiye")
        list.forEachIndexed { k, p ->
            val one = i.pieces <= 1
            val barcode = if (silv) silBarcode(prefix, if (one) -1 else k, taken) else safeBarcode(cat, taken, codes)
            val n = if (one) Math.max(0.0, p.gross - p.stone) else p.gross - p.stone
            val id = newId().toString()
            val item = linkedMapOf<String, Any?>(
                "barcode" to barcode, "category" to cat, "name" to if (one) name else "$name ${k + 1}", "purity" to purity, "metal" to i.metal,
                "grossWt" to j(p.gross), "stoneWt" to j(p.stone), "netWt" to j(n), "fineWt" to j(n * pf), "pieces" to 1L, "status" to "stock",
            )
            if (one) item["source"] = "manual"
            item["addedDate"] = now; item["docNo"] = docNo; item["huid"] = ""; item["image"] = ""; item["imageUrl"] = ""; item["id"] = id
            db.collection("inventory").document(id).bSet(item)
            if (cat != "MIX" && !barcode.contains("MIX")) out.add(id)
        }
        return out
    }

    /** Nayi sub-category (toggleManSubCatInput): settings/sub_categories me jodo */
    @Suppress("UNCHECKED_CAST")
    suspend fun addSubCat(cat: String, sub: String) = pakka { addSubCat0(cat, sub) } // v119
    @Suppress("UNCHECKED_CAST")
    private suspend fun addSubCat0(cat: String, sub: String) {
        val ref = db.collection("settings").document("sub_categories")
        val cur = (ref.bGet().get("value") as? Map<String, Any?>)?.toMutableMap() ?: mutableMapOf()
        val l = ((cur[cat] as? List<*>)?.map { it.toString() } ?: emptyList()).toMutableList()
        if (!l.contains(sub)) { l.add(sub); cur[cat] = l; ref.bSet(mapOf("key" to "sub_categories", "value" to cur), SetOptions.merge()) }
    }
}
