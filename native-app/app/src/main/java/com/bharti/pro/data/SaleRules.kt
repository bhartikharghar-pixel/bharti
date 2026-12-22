package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * v131: Sales page ke chhote niyam, website sales.html / bill-print.js hubahu
 * (pure app ki jaanch me mile farak yahan theek kiye).
 */
object SaleRules {
    /** sales.html checkIsSilver(purity, metal, category): pehle metal, phir category ki Sona / Chaandi list, phir purity (22 Dec, malik) */
    fun silver(item: Doc, rates: Map<*, *>?): Boolean =
        SaleCancel.silver(item["purity"], item.str("metal").ifBlank { catMetal(item.str("category")) }, rates)

    /** bjCatMetal: settings gold_categories / silver_categories; MIX / Other dono me, isliye "" */
    fun catMetal(cat: String): String {
        val c = cat.trim().lowercase()
        if (c.isEmpty() || c == "mix" || c == "other") return ""
        fun has(key: String) = try { (Repo.setting(key).value as? List<*>)?.any { it?.toString()?.trim()?.lowercase() == c } == true } catch (_: Exception) { false }
        val g = has("gold_categories"); val sv = has("silver_categories")
        return if (sv && !g) "silver" else if (g && !sv) "gold" else ""
    }

    /** getCategoryMode(cat) === 'bulk' */
    fun bulkCat(cat: String, modes: Map<*, *>?): Boolean {
        if (cat.isEmpty()) return false
        val u = cat.uppercase()
        if (u == "MIX" || u.contains("LOOSE") || u.contains("BULK")) return true
        return modes?.get(cat) == "bulk"
    }

    /** isLotSale / updateStockStatusInternal ka isLooseStock */
    fun isLot(item: Doc, modes: Map<*, *>?, rates: Map<*, *>?): Boolean =
        silver(item, rates) || bulkCat(item.str("category"), modes) || item.str("barcode").startsWith("LOOSE") || item.num("pieces").toInt() > 1

    /** loadItem: rate parseFloat(r.toFixed(2)) */
    fun rateFor(item: Doc, rates: Map<*, *>?): Double {
        val r24 = anyNum(rates?.get("rate24k")); val r22 = anyNum(rates?.get("rate22k"))
        val r18 = anyNum(rates?.get("rate18k")); val rs = anyNum(rates?.get("rateSilver"))
        val p = item.str("purity")
        val r = when (p) {
            "22K" -> r22 / 10
            "18K" -> (if (r18 != 0.0) r18 else r22 * 0.82) / 10
            else -> (if (silver(item, rates)) rs / 1000 else r24 / 10) * BillWriter.purityFactor(p, rates)
        }
        return jsFixed(r, 2)
    }

    /** addToCart smMakingOk ka silver: metal silver ya barcode SIL se */
    fun smSilver(item: Doc): Boolean = item.str("metal").lowercase() == "silver" || item.str("barcode").uppercase().startsWith("SIL")

    /** calcItemLive: lot ka hissa — stone khud na likha ho to 0, poora lot bik raha ho to lot ka pura stone */
    fun autoStone(item: Doc, gross: Double): Double {
        val lotWt = item.num("grossWt").let { if (it != 0.0) it else item.num("netWt").let { n -> if (n != 0.0) n else item.num("weight") } }
        return if (gross > 0 && gross >= lotWt - 0.0005) item.num("stoneWt") else 0.0
    }

    // ───── Round-off (applyAutoRoundOff / calcBillSummary) ─────
    fun r2(v: Double) = Math.round(v * 100) / 100.0
    /** likha total laane ke liye roundOff (+/-) */
    fun roundOffFor(target: Double, preRound: Double) = r2(target - preRound)
    fun grand(preRound: Double, roundOff: Double) = if (roundOff != 0.0) r2(preRound + roundOff) else preRound

    // ───── HUID nahi to bill banate waqt bharne ka dabba (bill-print.js huidNeeded / askMissingHuid) ─────
    private fun silverItem(l: CartLine): Boolean {
        if (l.metal == "Silver") return true
        if (l.metal == "Gold") return false
        val p = l.purity.uppercase()
        return p.contains("SIL") || p.contains("92.5") || p.contains("S BOX")
    }
    fun huidNeeded(l: CartLine): Boolean {
        if (silverItem(l)) return false
        val bc = l.barcode.uppercase()
        if (bc.startsWith("SIL") || bc.startsWith("LOOSE") || bc.startsWith("URD")) return false
        return l.netWt >= 2 && l.huid.isBlank()
    }
    /** Settings -> Gold bill me HUID column chalu hai? */
    suspend fun huidColOn(): Boolean = try {
        val g = BillFormat.load()["gold"] as? Map<*, *>
        (g?.get("cols") as? Map<*, *>)?.get("huid") != false
    } catch (_: Exception) { false }
    fun huidOk(v: String) = v.isEmpty() || Regex("^[A-Z0-9]{6}$").matches(v)
    /** Bhara HUID stock (inventory) me bhi */
    suspend fun saveHuidToStock(l: CartLine, h: String) {
        if (h.isBlank() || l.invId.isBlank() || Regex("^(manual_|qs_item_|urd_)").containsMatchIn(l.invId) || l.barcode.uppercase() == "CUSTOM") return
        try {
            val ref = Repo.db.collection("inventory").document(l.invId)
            if (ref.get().await().exists()) ref.set(mapOf("huid" to h), SetOptions.merge()).await()
        } catch (_: Exception) { }
    }

    /** renderHistory: salesman sirf apni aaj ki sale dekhe */
    fun salesmanSees(s: Doc, today: java.time.LocalDate): Boolean =
        s.str("salesmanEmail").lowercase() == (Repo.user.value ?: "").lowercase() && Fmt.parse(s["date"])?.toLocalDate() == today
}
