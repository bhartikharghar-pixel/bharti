package com.bharti.pro.data

import java.time.LocalDate

/**
 * v101: Purchase ka loose (Bulk) maal.
 * Pehle barcode category ke sirf 3 akshar se banta tha ("S box 1", "S box 12" dono = LOOSE-S B-...),
 * isliye alag box ka maal ek hi item me jud jaata tha. Ab:
 *  - purana item tabhi milta hai jab category + purity dono wahi hon (purana ya naya barcode),
 *  - naya item poori category ke barcode se banta hai (LOOSE-SBOX12-SILVER925),
 *  - purane item me maal judne par "addLog" me entry, taaki Stock / report me "+" dikhe.
 */
object LooseKey {
    fun clean(s: String) = s.replace(Regex("[^a-zA-Z0-9]"), "").uppercase()

    fun barcode(cat: String, purity: String) = "LOOSE-" + (if (cat == "MIX") "MIX" else clean(cat)) + "-" + clean(purity)

    /** Isi category + purity ka stock me pada loose item (naya ya purana barcode) */
    fun find(inv: List<Doc>, cat: String, purity: String, oldBarcode: String, product: String = ""): Doc? {
        val nb = barcode(cat, purity)
        val same = inv.filter { i -> i.str("status") == "stock" && i["purity"] == purity && i.str("category") == cat && i.str("barcode").uppercase().startsWith("LOOSE") }
        if (product.isNotBlank()) {
            // v103: product chuna hai - usi product ka item; box me koi product nahi likha to purana item hi
            same.firstOrNull { it.str("product").equals(product, true) }?.let { return it }
            if (same.any { it.str("product").isNotBlank() }) return null
        }
        return same.firstOrNull { i -> i.str("barcode") == nb || i.str("barcode") == oldBarcode }
            ?: same.firstOrNull { i -> i.str("product").isBlank() && i.str("subFolder").isBlank() } // v105: box ka naam badla ho to bhi usi box ka loose
    }

    /** v103: kharidi ka product (screen save se pehle rakhta hai, PurchaseWriter ek baar leta hai) */
    @Volatile var product: String = ""
    fun takeProduct(): String = product.also { product = "" }

    fun newKey(): String = System.currentTimeMillis().toString(36) + (1000..9999).random().toString()

    fun logEntry(k: String, date: String, gross: Double, net: Double, fine: Double, pieces: Long): Map<String, Any?> =
        linkedMapOf("k" to k, "date" to date, "grossWt" to OrderWriter.jsNum(gross), "netWt" to OrderWriter.jsNum(net),
            "fineWt" to OrderWriter.jsNum(fine), "pieces" to pieces, "by" to "purchase")

    /** Purchase hatane / badalne par us purchase ki entry log se hatao */
    fun dropLog(item: Map<String, Any?>, detail: Doc): List<Any?> {
        val k = detail.str("logKey")
        val log = (item["addLog"] as? List<*>).orEmpty()
        if (k.isEmpty()) return log
        return log.filter { (it as? Map<*, *>)?.get("k")?.toString() != k }
    }

    /** Is din loose item me kitna wazan juda (purane item me) */
    fun addedOn(item: Doc, day: LocalDate): Double =
        (item["addLog"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
            .filter { Fmt.day(it["date"]) == day }.sumOf { anyNum(it["netWt"]) }

    // ---- Save ke baad sandesh: har line ka maal kahan gaya ----
    data class Where(val cat: String, val barcode: String, val name: String, val net: Double, val merged: Boolean)
    @Volatile var last: Where? = null
}
