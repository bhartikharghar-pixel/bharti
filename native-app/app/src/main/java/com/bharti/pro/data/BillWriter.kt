package com.bharti.pro.data

import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToLong

/** Bill ki ek line (sales.html addToCart jaisi) */
data class CartLine(
    val invId: String, val barcode: String, val category: String, val purity: String, val metal: String,
    val huid: String, val grossWt: Double, val stoneWt: Double, val netWt: Double, val sellQty: Int,
    val rate: Double, val goldValue: Double, val makingType: String, val makingRate: Double,
    val makingAmount: Double, val baseAmount: Double, val gstPct: Double, val gstAmount: Double, val total: Double,
    val extra: Map<String, Any?> = emptyMap(), // v131: bill edit me purane item ke baaki khaane (website cart = sale.items jaisa hi)
) {
    fun toMap(): Map<String, Any?> = LinkedHashMap<String, Any?>(extra.filterKeys { it != "_docId" }).also { it.putAll(core()) }
    private fun core(): Map<String, Any?> = linkedMapOf<String, Any?>(
        "id" to invId, "isOldGold" to false, "barcode" to barcode, "category" to category, "purity" to purity,
    ).apply {
        if (metal.isNotBlank()) put("metal", metal)
        putAll(linkedMapOf<String, Any?>(
            "huid" to huid, "weight" to grossWt, "grossWt" to grossWt, "stoneWt" to stoneWt, "netWt" to netWt,
            "sellQty" to sellQty.toLong(), "rate" to rate, "goldValue" to goldValue, "makingType" to makingType,
            "makingRate" to makingRate, "makingAmount" to makingAmount, "baseAmount" to baseAmount,
            "gstPct" to gstPct, "gstAmount" to gstAmount, "total" to total,
        ))
    }

    companion object {
        /** Hubahu website ka hisaab: sona round, making round, GST round */
        fun make(item: Doc, grossWt: Double, stoneWt: Double, qty: Int, rate: Double, mkType: String, mkVal: Double, gstPct: Double): CartLine {
            val net = max(0.0, grossWt - stoneWt)
            val gold = (net * rate).roundToLong().toDouble()
            val mk = when (mkType) { "pct" -> net * rate * mkVal / 100; "gm" -> net * mkVal; else -> mkVal }.roundToLong().toDouble()
            val base = gold + mk
            val gst = (base * gstPct / 100).roundToLong().toDouble()
            return CartLine(item.str("id"), item.str("barcode"), item.str("category"), item.str("purity"), item.str("metal"),
                item.str("huid").ifBlank { item.str("mark") }, grossWt, stoneWt, net, qty, rate, gold, mkType, mkVal, mk, base, gstPct, gst, base + gst)
        }
    }
}

data class Payment(val mode: String, val amount: Double)

/** Purana sona/chaandi exchange (sales.html addExchangeToCart hubahu) */
data class OldLine(
    val id: String, val metal: String, val title: String, val purityPct: Double, val grossWt: Double, val stoneWt: Double,
    val netWt: Double, val fineWt: Double, val rate: Double, val value: Double,
) {
    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v
    private fun ps() = if (purityPct % 1.0 == 0.0) purityPct.toLong().toString() else purityPct.toString()
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "isOldGold" to true, "metal" to metal, "barcode" to if (metal == "Silver") "OLD SILVER" else "OLD GOLD",
        "category" to "$title (${ps()}%)", "purity" to "${ps()}%", "purityPct" to j(purityPct), "weight" to j(netWt), "grossWt" to j(grossWt),
        "stoneWt" to j(stoneWt), "netWt" to j(netWt), "fineWt" to j(fineWt), "exchangePct" to 100L, "rate" to j(rate), "baseAmount" to 0L,
        "gstPct" to 0L, "gstAmount" to 0L, "total" to j(-value), "sellQty" to 1L,
    )
    companion object {
        private fun r2(v: Double) = jsFixed(v, 2)
        private fun r3(v: Double) = jsFixed(v, 3)
        /** Aaj ka bhav: Silver = rateSilver/1000, Gold = rate24k/10 (toFixed 2) */
        fun todayRate(metal: String, rates: Map<*, *>?): Double = r2(if (metal == "Silver") anyNum(rates?.get("rateSilver")) / 1000 else anyNum(rates?.get("rate24k")) / 10)
        fun value(net: Double, pur: Double, rate: Double) = Math.round(r3(net * (pur / 100)) * rate).toDouble()
        /** minus (round figure) likha: P = purity badle, R = bhav badle. Lautata hai (purity, rate) */
        fun adjust(minus: Double, net: Double, pur: Double, rate: Double, byPurity: Boolean): Pair<Double, Double> {
            if (minus <= 0 || net <= 0) return pur to rate
            return if (byPurity) { if (rate <= 0) pur to rate else r2(minus / (net * rate) * 100) to rate }
            else { val f = r3(net * pur / 100); if (f <= 0) pur to rate else pur to r2(minus / f) }
        }
        fun make(metal: String, name: String, gross: Double, stone: Double, pur: Double, rate: Double, minusFixed: Double?): OldLine {
            val net = Math.max(0.0, gross - stone)
            val fine = r3(net * (pur / 100))
            var v = Math.round(fine * rate).toDouble()
            if (minusFixed != null && minusFixed > 0 && Math.abs(minusFixed - v) <= Math.max(50.0, v * 0.005)) v = minusFixed
            val id = "manual_old_" + System.currentTimeMillis() + "_" + (Math.random() * 1000).toInt()
            return OldLine(id, metal, name.ifBlank { "Old $metal" }, pur, gross, stone, net, fine, rate, v)
        }
    }
}

object BillWriter {
    fun purityFactor(p: String, rates: Map<*, *>?): Double {
        if (p.isBlank()) return 1.0
        if (p.endsWith("%")) p.dropLast(1).trim().toDoubleOrNull()?.let { return it / 100 }
        when (p) { "24K", "Silver" -> return 1.0; "22K" -> return 0.9166; "18K" -> return 0.75; "Silver 92.5%" -> return 0.925 }
        listOf("customPurities", "customSilverPurities").forEach { k ->
            (rates?.get(k) as? List<*>)?.forEach { cp -> val m = cp as? Map<*, *>; if (m?.get("name") == p) return anyNum(m["pct"]) / 100 }
        }
        return 1.0
    }

    /** sales.html loadItem: item chunne par rate (v131: checkIsSilver + toFixed(2) hubahu, SaleRules) */
    fun rateFor(item: Doc, rates: Map<*, *>?): Double = SaleRules.rateFor(item, rates)

    /** v131: updateStockStatusInternal isLooseStock hubahu (checkIsSilver, SaleRules) */
    fun isLot(item: Doc, modes: Map<*, *>?, rates: Map<*, *>? = null): Boolean = SaleRules.isLot(item, modes, rates)

    private fun nextInvSeq(list: List<Doc>, prefix: String): Int {
        var mx = 0
        list.forEach { s ->
            val inv = s.str("invoiceNo")
            if (inv.startsWith(prefix)) Regex("^(\\d+)").find(inv.substring(prefix.length))?.value?.toIntOrNull()?.let { mx = max(mx, it) }
        }
        return mx + 1
    }

    private suspend fun lockedDays(): List<String> = try {
        val d = Repo.db.collection("settings").document("cash_milan_history").get().await()
        @Suppress("UNCHECKED_CAST")
        val h = (d.get("value") as? Map<String, Any?>) ?: emptyMap()
        h.filter { (_, v) -> (v as? Map<*, *>)?.get("isLocked") == true }.keys.sorted()
    } catch (_: Exception) { emptyList() }

    data class Result(val docId: String, val invoiceNo: String)

    /**
     * Naya bill save (sales.html saveSale ka naya-bill hissa):
     * bill number MMYY+seq, stock ghatao, bill likho, har payment ki cashflow entry.
     * lockTarget != null = din lock tha, user ne agle din par haan kaha.
     */
    suspend fun save(
        customerId: String, cart: List<CartLine>, applyGst: Boolean, discount: Double,
        payments: List<Payment>, modes: Map<*, *>?, rates: Map<*, *>?, lockTarget: LocalDate?,
        olds: List<OldLine> = emptyList(),
        bcInfo: BcWallet.Info? = null, bcApplied: Double = 0.0,
        overAdv: Boolean = false,
        roundOff: Double = 0.0, // v131: website jaisa round-off (likha total)
    ): Result {
        val db = Repo.db
        val now = Instant.now()
        val dateIso = if (lockTarget != null) lockTarget.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString() else now.toString()
        val local = Instant.parse(dateIso).atZone(ZoneId.systemDefault())

        val sub = cart.sumOf { it.baseAmount }
        val gst = if (applyGst) cart.sumOf { it.gstAmount } else 0.0
        val oldTot = olds.sumOf { it.value }
        val exchWt = olds.sumOf { it.netWt }
        val grand = SaleRules.grand(sub + gst - oldTot - discount - bcApplied, roundOff)
        val paid = payments.sumOf { it.amount }
        // Zyada paisa (saveBill): total se zyada jama -> advance (grahak ke khaate me) ya Cash wapas. Salesman advance nahi likh sakta.
        val adv = overAdv && !Repo.isSalesman
        // v182: total minus (purana maal zyada) aur dena bacha = khaate me jama (DenaDialog "ADV")
        val overPaid = if ((grand >= 0 || adv) && grand - paid < -0.5) Math.round((paid - grand) * 100) / 100.0 else 0.0
        val nowIso = now.toString()

        // v115: bill number counter se (do phone par bhi double nahi)
        val prefix = String.format("%02d", local.monthValue) + (local.year % 100).toString().padStart(2, '0')
        val invNo = prefix + BillNo.next(prefix)
        val sb = SafeBatch() // v115: pakka save, sab ek saath

        // 1) Stock ghatao
        for (l in cart) {
            if (l.invId.startsWith("manual_")) continue
            val ref = db.collection("inventory").document(l.invId)
            val item = sb.read(ref) ?: throw IllegalStateException(StockCheck.missing(l.barcode)) // v125: stock check
            StockCheck.check(item, l, isLot(item, modes, rates))?.let { throw IllegalStateException(it) }
            val up = HashMap<String, Any?>()
            if (isLot(item, modes, rates)) {
                val pcs = max(0, (item.num("pieces").toInt().let { if (it == 0) 1 else it }) - l.sellQty)
                val g = max(0.0, item.num("grossWt") - l.grossWt)
                val st = max(0.0, item.num("stoneWt") - l.stoneWt)
                val n = max(0.0, item.num("netWt") - l.netWt)
                up["grossWt"] = g; up["stoneWt"] = st; up["netWt"] = n; up["weight"] = g
                up["fineWt"] = n * purityFactor(item.str("purity"), rates)
                if (n <= 0.01) { up["status"] = "sold"; up["soldDate"] = now.toString(); up["pieces"] = 0L }
                else { up["status"] = "stock"; up["pieces"] = (if (pcs <= 0) 1 else pcs).toLong() }
            } else {
                up["status"] = "sold"; up["soldDate"] = now.toString()
            }
            sb.update(ref, up)
        }

        // 2) Bill
        val saleId = System.currentTimeMillis().toString()
        val sale = linkedMapOf<String, Any?>(
            "invoiceNo" to invNo, "date" to dateIso, "customerId" to customerId, "items" to cart.map { it.toMap() } + olds.map { it.toMap() },
            "subTotal" to sub, "gst" to gst, "oldGoldDeduction" to oldTot, "totalExchWt" to exchWt,
            "discountMode" to "flat", "discount" to discount, "bcWalletDeduction" to bcApplied, "roundOff" to roundOff,
            "grandTotal" to grand, "paidAmount" to if (overPaid > 0) grand else paid, "pendingAmount" to if (overPaid > 0) 0.0 else grand - paid,
            "payments" to payments.map { mapOf<String, Any?>("mode" to it.mode, "amount" to it.amount, "date" to dateIso) } +
                (if (overPaid > 0) listOf(mapOf<String, Any?>("mode" to if (adv) "Advance" else "Cash", "amount" to -overPaid, "date" to dateIso, // v125: lock din
                    "note" to if (adv) "Bill: Advance me" else "Bill Extra Refund")) else emptyList()),
            "isGstBill" to applyGst, "status" to "completed", "id" to saleId, "madeIn" to "BhartiPro",
        )
        if (Repo.isSalesman) { sale["salesmanEmail"] = Repo.user.value }
        sb.set(db.collection("sales").document(saleId), sale)
        bcInfo?.let { BcWallet.settle(it, bcApplied, batch = sb) }

        // 2b) Purana sona: old_gold me BUY (POS Exchange)
        var ot = System.currentTimeMillis() + 500
        for (o in olds) {
            val id = (ot++).toString()
            val m = o.toMap()
            sb.set(db.collection("old_gold").document(id), linkedMapOf(
                "saleId" to saleId, "type" to "BUY", "metal" to o.metal, "customerId" to customerId, "date" to dateIso,
                "description" to m["category"], "purity" to m["purity"], "grossWt" to m["grossWt"], "stoneWt" to m["stoneWt"],
                "netWt" to m["netWt"], "fineWt" to m["fineWt"], "rate" to m["rate"], "exchPct" to 100L,
                "amount" to (if (o.value % 1.0 == 0.0) o.value.toLong() else o.value), "mode" to "POS Exchange", "id" to id,
            ))
        }

        // 2c) Zyada paisa: advance (deposits) ya Cash wapas (cashflow)
        var t = System.currentTimeMillis() + 1
        if (overPaid > 0) {
            val id = (t++).toString()
            val amt: Any = if (overPaid % 1.0 == 0.0) overPaid.toLong() else overPaid
            if (adv) {
                val cn = try { db.collection("customers").document(customerId).get().await().data?.str("name") ?: "" } catch (_: Exception) { "" }
                sb.set(db.collection("deposits").document(id), linkedMapOf("date" to dateIso, "customerId" to customerId, "custName" to cn, "type" to "IN", "amount" to amt,
                    "mode" to "POS Bill", "saleId" to saleId, "note" to if (grand < 0) "Bill #$invNo: purana maal zyada, dena baaki khaate me" else "Bill #$invNo: zyada diya paisa advance me", "id" to id))
            } else {
                sb.set(db.collection("cashflow").document(id), linkedMapOf("date" to dateIso, "type" to "OUT", "mode" to "Cash", "category" to "Bill Extra Refund", "amount" to amt,
                    "customerId" to customerId, "refId" to saleId, "note" to "Bill #$invNo: zyada diya paisa wapas", "id" to id))
            }
        }

        // 3) Har payment ki cashflow entry
        for (p in payments) {
            val id = (t++).toString()
            sb.set(db.collection("cashflow").document(id), hashMapOf(
                "id" to id, "date" to dateIso, "type" to if (p.amount < 0) "OUT" else "IN", "mode" to p.mode,
                "category" to if (p.amount < 0) "POS Refund (Payout)" else "POS Sale",
                "amount" to kotlin.math.abs(p.amount), "note" to "Payment for Bill #$invNo",
            ))
        }
        sb.commit()
        return Result(saleId, invNo)
    }

    /** Lock: aaj ki entry locked din me? (cashflow niyam: aakhri locked din tak) */
    suspend fun lockFor(): Writer.Lock? = Writer.checkLock()

    /** Naya grahak (new-cust.js jaisa), mobile pehle se ho to mana */
    suspend fun newCustomer(name: String, mobile: String, existing: List<Doc>): String {
        val d = mobile.filter { it.isDigit() }.takeLast(10)
        if (d.length == 10 && existing.any { it.str("mobile").filter { c -> c.isDigit() }.takeLast(10) == d })
            throw IllegalStateException("Ye mobile pehle se kisi grahak ka hai")
        val id = System.currentTimeMillis().toString()
        Repo.db.collection("customers").document(id).set(hashMapOf(
            "id" to id, "name" to name.trim(), "mobile" to if (d.length == 10) d else "", "city" to "", "bcBalance" to 0L,
            "tags" to emptyList<String>(), "redeemedCoins" to 0L, "joined" to Instant.now().toString(), "inquiries" to emptyList<Any>(),
        )).await()
        return id
    }

}
