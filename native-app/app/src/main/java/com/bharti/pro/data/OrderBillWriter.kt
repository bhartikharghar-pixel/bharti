package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Tayyar order ka bill (orders.html openBillingModal / makeBillEditItem / calcBillingAdjustment / confirmFinalBill) — hubahu.
 * Order ke hisse: ek saath bill (billSibs / billSibOn / billTotalAdv hubahu). Stock se extra item (extraBillingItems hubahu).
 */
object OrderBillWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String {
        var n = System.currentTimeMillis()
        if (n <= lastId) n = lastId + 1
        lastId = n
        return n.toString()
    }
    private fun jsNum(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun jsRound(v: Double) = Math.floor(v + 0.5)
    /** JS parseFloat jo NaN de sakta hai */
    private fun pfn(v: Any?): Double? = when (v) {
        null -> null
        is Number -> v.toDouble().takeIf { !it.isNaN() }
        is Boolean -> null
        else -> Regex("^\\s*[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?").find(v.toString())?.value?.trim()?.toDoubleOrNull()
    }

    fun canBillHere(o: Doc, orders: List<Doc>): String? {
        val st = o.str("status")
        if (st != "completed" && st != "ready" || truthy(o["isDeleted"])) return "Sirf tayyar (Ready) order ka bill banta hai."
        return null
    }

    private fun idOf(x: Doc) = (x["id"] ?: x.str("_docId")).toString()
    fun isReadyOrd(x: Doc) = (x.str("status") == "completed" || x.str("status") == "ready") && !truthy(x["isDeleted"])
    /** orderGroup: main + saare hisse */
    fun group(o: Doc, orders: List<Doc>): List<Doc> {
        val r = o.str("parentOrderId").ifEmpty { idOf(o) }
        return orders.filter { idOf(it) == r || it.str("parentOrderId") == r }
    }
    /** openBillingModal: hissa khola ho aur main order bhi tayyar ho to main order se ek saath bill */
    fun billRoot(o: Doc, orders: List<Doc>): Doc {
        if (!truthy(o["parentOrderId"])) return o
        val root = orders.firstOrNull { idOf(it) == o.str("parentOrderId") }
        return if (root != null && isReadyOrd(root)) root else o
    }
    /** billSibs: isi order ke baaki tayyar hisse */
    fun sibs(o: Doc, orders: List<Doc>) = group(o, orders).filter { idOf(it) != idOf(o) && isReadyOrd(it) }
    /** Abhi tayyar nahi wale hisse (unka bill baad me alag) */
    fun notReady(o: Doc, orders: List<Doc>) = group(o, orders).filter { idOf(it) != idOf(o) && !isReadyOrd(it) && it.str("status") !in setOf("billed", "delivered", "cancelled", "deleted") && !truthy(it["isDeleted"]) }

    class Item(val src: Map<String, Any?>, var net: Double, var rate: Double, var mkType: String, var mkVal: Double, var mkAmt: Double, var fromOrder: Doc? = null) {
        /** updateBillOrderItem: kuch badla to making dobara */
        fun recalc() { val gv = net * rate; mkAmt = jsRound(if (mkType == "pct") gv * (mkVal / 100) else net * mkVal) }
        val rowTotal get() = jsRound(net * rate + mkAmt)
    }

    /** makeBillEditItem */
    fun editItem(i: Map<String, Any?>, o: Doc, rates: Map<String, Any?>): Item {
        val net = (if (i.containsKey("finalNet")) pfn(i["finalNet"]) else pfn(i["netWt"])) ?: 0.0
        val orderRate = pfn(i["rate"]) ?: 0.0
        val todayR = if (o["rateLock"] == "delivery" && !truthy(i["fromStock"]) && !truthy(i["stockId"])) OrderWriter.ratePerGram(i.str("purity"), rates) else 0.0
        val rate = if (todayR > 0) todayR else orderRate
        val gv = net * rate
        val rateChanged = todayR > 0 && todayR != orderRate
        var mkType = i["makingType"]?.toString()?.ifEmpty { null } ?: "pct"
        var mkVal = pfn(i["makingVal"])
        val existing = if (i.containsKey("finalMaking")) pfn(i["finalMaking"]) else pfn(i["makingTotal"])
        if (existing != null && mkVal == null) { mkType = "per_gram"; mkVal = if (net > 0) Math.round(existing / net * 100) / 100.0 else 0.0 }
        else if (mkVal == null) mkVal = 0.0
        val mk = if (existing != null && !(rateChanged && mkType == "pct")) existing else (if (mkType == "pct") gv * (mkVal / 100) else net * mkVal)
        return Item(i, net, rate, mkType, mkVal, jsRound(mk))
    }

    /** Purana sona bill me (order ka) */
    fun oldGold(o: Doc, rates: Map<String, Any?>): List<LinkedHashMap<String, Any?>> {
        val r24 = anyNum(rates["rate24k"])
        val items = o.list("oldGoldItems")
        if (items.isNotEmpty()) return items.map { og ->
            val pur = og.str("purity").ifEmpty { "22K" }
            linkedMapOf("metal" to og.str("metal").ifEmpty { "Gold" }, "description" to og.str("description").ifEmpty { "Old Gold" }, "purity" to pur,
                "rate" to jsNum(pfn(og["rate"])?.takeIf { it != 0.0 } ?: jsRound(r24 / 10 * OrderWriter.purityFactor(pur, rates))),
                "grossWt" to jsNum(pf(og.or("grossWt", "netWt"))), "stoneWt" to jsNum(pf(og["stoneWt"])), "netWt" to jsNum(pf(og["netWt"])),
                "fineWt" to jsNum(pf(og["fineWt"])), "exchangePct" to jsNum(pf(og["exchangePct"]).takeIf { it != 0.0 } ?: 100.0), "value" to jsNum(pf(og["value"])))
        }
        if (anyNum(o["oldGoldValue"]) > 0) {
            val pur = o.str("oldGoldPurity").ifEmpty { "22K" }
            val net = pf(o["oldGoldNet"])
            return listOf(linkedMapOf("description" to "Old Gold", "purity" to pur,
                "rate" to jsNum(pf(o["oldGoldRate"]).takeIf { it != 0.0 } ?: jsRound(r24 / 10 * OrderWriter.purityFactor(pur, rates))),
                "grossWt" to jsNum(pf(o["oldGoldGross"]).takeIf { it != 0.0 } ?: net), "stoneWt" to jsNum(pf(o["oldGoldStone"])), "netWt" to jsNum(net),
                "fineWt" to jsNum(pf(o["oldGoldFine"]).takeIf { it != 0.0 } ?: (net * OrderWriter.purityFactor(pur, rates))),
                "exchangePct" to jsNum(pf(o["oldGoldPct"]).takeIf { it != 0.0 } ?: 100.0), "value" to jsNum(pf(o["oldGoldValue"]))))
        }
        return emptyList()
    }

    class Pay(val mode: String, val amount: Double)

    /** addBillingOldGoldItem */
    fun newOldGold(rates: Map<String, Any?>): LinkedHashMap<String, Any?> = linkedMapOf("description" to "Old Gold", "purity" to "22K",
        "rate" to jsNum(jsRound(anyNum(rates["rate24k"]) / 10)), "grossWt" to 0L, "stoneWt" to 0L, "netWt" to 0L, "fineWt" to 0L, "exchangePct" to 100L, "value" to 0L)
    /** updateBillingOldGoldItem: field = desc / purity / netWt / rate / pct */
    fun updateOldGold(og: LinkedHashMap<String, Any?>, field: String, v: String, rates: Map<String, Any?>) {
        val n = pfn(v) ?: 0.0
        when (field) {
            "desc" -> og["description"] = v
            "purity" -> og["purity"] = OrderWriter.jsNum(n).toString() + "%"
            "netWt" -> { og["netWt"] = jsNum(n); og["grossWt"] = jsNum(n + pf(og["stoneWt"])) }
            "rate" -> og["rate"] = jsNum(n)
            "pct" -> og["exchangePct"] = jsNum(n)
        }
        val fine = pf(og["netWt"]) * OrderWriter.purityFactor(og["purity"]?.toString() ?: "", rates)
        og["fineWt"] = jsNum(fine)
        og["value"] = jsNum(jsRound(fine * pf(og["rate"]) * (pf(og["exchangePct"]) / 100)))
    }

    /** extraBillingItems: stock ka taiyaar item bill me (addExtraItemFromSearch) */
    class Extra(val id: Any?, val docId: String, val barcode: Any?, val category: Any?, val weight: Any?, val purity: Any?, val makingCharge: Any?)
    fun extraOf(inv: Doc) = Extra(inv["id"] ?: inv.str("_docId"), inv.str("_docId"), inv["barcode"], inv["category"]?.takeIf { truthy(it) } ?: inv["name"],
        inv["netWt"]?.takeIf { truthy(it) } ?: 0L, inv["purity"], inv["makingCharge"]?.takeIf { truthy(it) } ?: 0L)
    /** searchInventoryForBill */
    fun extraSearch(inv: List<Doc>, term: String): List<Doc> {
        val t = term.lowercase()
        if (t.isEmpty()) return emptyList()
        return inv.filter { it.str("status") == "stock" && pf(it["netWt"]?.takeIf { v -> truthy(v) } ?: it["weight"]) > 0 }
            .filter { i -> i.str("barcode").lowercase().contains(t) && truthy(i["barcode"]) || i.str("category").lowercase().contains(t) && truthy(i["category"]) || i.str("name").lowercase().contains(t) && truthy(i["name"]) }
            .take(10)
    }
    /** extraItemRate */
    fun extraRate(p: Any?, rates: Map<String, Any?>): Double {
        val ps = p?.toString() ?: ""
        return if (OrderWriter.isSilverPurity(ps)) OrderWriter.silverRatePerGram(ps, rates) else (anyNum(rates["rate24k"]) / 10) * OrderWriter.purityFactor(ps, rates)
    }
    fun extraTotal(e: Extra, rates: Map<String, Any?>) = jsRound(pf(e.weight) * extraRate(e.purity, rates) + pf(e.makingCharge))

    class Calc(val mainBase: Double, val pure: Double, val gst: Double, val rawGrand: Double, val og: Double, val adv: Double, val paid: Double,
               val roundOff: Double, val grand: Double, val side: String, val need: Double, val due0: Double = 0.0) {
        val netDue get() = grand - og - adv
        val remaining get() = Math.max(0.0, netDue - paid)
    }

    /** calcBillingAdjustment (manual GST ke bina) */
    fun calc(o: Doc, items: List<Item>, og: List<Map<String, Any?>>, mkAdj: Double, other: Double, discount: Double, gstOn: Boolean,
             pays: List<Pay>, finalAmt: Double?, roundOffTyped: Double, sibAdv: Double = 0.0, extraTot: Double = 0.0): Calc {
        val main = items.sumOf { it.rowTotal }
        val pure = Math.max(0.0, main + extraTot + mkAdj + other - discount)
        val gst = if (gstOn) jsRound(pure * OrderWriter.orderGstFrac(o, true) * 0.03) else 0.0
        val raw = pure + gst
        val ogV = og.sumOf { pf(it["value"]) }
        val adv = pf(o["advancePaid"]) + sibAdv
        val paid = pays.sumOf { it.amount }
        val rawNet = raw - ogV - adv - paid
        val side = if (raw - ogV - adv < 0) "diya" else "liya" // v165: abhi liya paisa zyada hone se khaana chupchap "Final diya" na bane
        // v181 (malik ki haan 29 Dec): "liya" taraf ab "Final bill" = advance / purana maal ke baad grahak se kitna lena TAY hua (jaise ₹4,000).
        // Ye paisa liya nahi maana jaata: paisa sirf neeche ki Payment lines (pays) se. Baaki udhaar = Final bill - payments.
        // v182: "diya" taraf bhi tay rakam ("Dena tay hua"). Jitna abhi diya wo Refund (Cash / UPI) se, baaki khaate me jama.
        val ro = if (finalAmt != null) {
            val f = Math.abs(finalAmt)
            val r = if (side == "diya") (ogV + adv + paid - f - raw) else (ogV + adv + f - raw)
            Math.round(r * 100) / 100.0
        } else roundOffTyped
        return Calc(main, pure, gst, raw, ogV, adv, paid, ro, raw + ro, side, jsRound(if (side == "liya") Math.max(0.0, rawNet) else Math.abs(rawNet)), jsRound(raw - ogV - adv))
    }

    /** v165: bill save se pehle. null = theek. Wajah: ₹1,100 "+ Jodo" aur "Final" dono me likha, app ne ₹1,100 Cash wapas likh diya */
    fun payError(c: Calc, finalAmt: Double?, excess: Double, ref: Refund): String? {
        if (c.side == "diya" && c.paid > 0) return "Is bill me grahak ko paisa dena banta hai, par ${Fmt.rs(c.paid)} liya hua bhi likha hai. \"Aur payment\" me se wo hatao."
        if (excess > 0 && ref.given > excess + 0.5) return "Grahak ko ${Fmt.rs(excess)} dena hai, par Cash + UPI ${Fmt.rs(ref.given)} likha hai. Rakam theek karo."
        return null
    }

    /** v182 (malik ki haan 30 Dec): grahak ko dena = abhi diya (Cash / UPI) + baaki khaate me jama. Website orders.html refParts / billRefGet hubahu */
    data class Refund(val cash: Double = 0.0, val upi: Double = 0.0) {
        val given get() = cash + upi
        /** [mode, rakam]; ADV = khaate me jama */
        fun parts(excess: Double): List<Pair<String, Double>> = if (excess <= 0) emptyList() else
            listOf("Cash" to jsRound(cash), "UPI" to jsRound(upi), "ADV" to excess - jsRound(cash) - jsRound(upi)).filter { it.second > 0 }
    }

    data class Locks(val rec: OfficeWriter.DayLock?, val cash: Writer.Lock?)
    suspend fun locks() = Locks(OfficeWriter.recordLock(), Writer.checkLock())
    private fun lockIso(t: LocalDate) = t.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString()

    class Result(val saleDocId: String, val excess: Double)

    /** Zyada advance (refund) kitna banega — save se pehle poochhne ke liye */
    fun excessOf(o: Doc, c: Calc, finalLiya: Double?): Double {
        val newlyPaid = c.paid + (finalLiya ?: 0.0)
        val total = c.adv + newlyPaid
        val ogVal = c.og
        val grand = c.pure + c.gst + c.roundOff
        return jsRound(Math.max(0.0, total + ogVal - grand))
    }

    /** confirmFinalBill */
    @Suppress("UNCHECKED_CAST")
    suspend fun bill(
        o: Doc, custId: String, custName: String, items: List<Item>, ogIn: List<LinkedHashMap<String, Any?>>, rates: Map<String, Any?>,
        mkAdj: Double, other: Double, discount: Double, gstOn: Boolean, pays: List<Pay>, finalAmt: Double?, finalMode: String,
        roundOffTyped: Double, ref: Refund, locks: Locks, sibs: List<Doc> = emptyList(), extras: List<Extra> = emptyList(),
    ): Result = pakka { bill0(o, custId, custName, items, ogIn, rates, mkAdj, other, discount, gstOn, pays, finalAmt, finalMode, roundOffTyped, ref, locks, sibs, extras) } // v116
    private suspend fun bill0(
        o: Doc, custId: String, custName: String, items: List<Item>, ogIn: List<LinkedHashMap<String, Any?>>, rates: Map<String, Any?>,
        mkAdj: Double, other: Double, discount: Double, gstOn: Boolean, pays: List<Pay>, finalAmt: Double?, finalMode: String,
        roundOffTyped: Double, ref: Refund, locks: Locks, sibs: List<Doc>, extras: List<Extra>,
    ): Result {
        orderStillIn(o, "completed", "ready"); sibs.forEach { orderStillIn(it, "completed", "ready") }
        val docId = o.str("_docId"); val oid = o["id"] ?: docId
        val ordRef = db.collection("orders").document(docId)
        // billTotalAdv: har saath jode hisse ka apna advance (ek hi baar)
        val seen = hashSetOf(oid.toString())
        var partsAdv = 0.0
        sibs.forEach { x -> if (seen.add(idOf(x))) partsAdv += pf(x["advancePaid"]) }
        val c = calc(o, items, ogIn, mkAdj, other, discount, gstOn, pays, finalAmt, roundOffTyped, partsAdv, extras.sumOf { extraTotal(it, rates) })
        val now = Instant.now().toString()
        val billing = ArrayList<LinkedHashMap<String, Any?>>()
        pays.forEach { p -> billing.add(linkedMapOf("mode" to p.mode, "amount" to jsNum(p.amount), "date" to now, "stage" to "billing")) }
        // v181: "Final bill" (liya taraf) paisa nahi hai, sirf tay rakam; isliye yahan koi payment nahi judti
        val roundOff = c.roundOff

        val updated = items.mapIndexed { idx, it ->
            var fm = it.mkAmt
            if (idx == 0 && mkAdj != 0.0) fm += mkAdj
            val stone = (if (it.src.containsKey("finalStone")) pfn(it.src["finalStone"]) else pfn(it.src["stoneWt"])) ?: 0.0
            val fg = it.net + stone
            val bt = jsRound(it.net * it.rate + fm)
            it.fromOrder to LinkedHashMap(it.src).also { m ->
                m["netWt"] = jsNum(it.net); m["grossWt"] = jsNum(fg); m["finalNet"] = jsNum(it.net); m["finalGross"] = jsNum(fg)
                m["rate"] = jsNum(it.rate); m["makingType"] = it.mkType; m["makingVal"] = jsNum(it.mkVal); m["makingTotal"] = jsNum(fm); m["finalMaking"] = jsNum(fm); m["baseTotal"] = jsNum(bt)
            }
        }
        val allUpd = updated
        val mainItems = allUpd.filter { it.first == null }.map { it.second }
        val upd = linkedMapOf<String, Any?>("otherCharge" to jsNum(other), "discount" to jsNum(discount), "roundOff" to jsNum(roundOff), "orderItems" to mainItems)
        if (o["oldGoldAtOrder"] == null) upd["oldGoldAtOrder"] = linkedMapOf("value" to jsNum(pf(o["oldGoldValue"])), "net" to jsNum(pf(o["oldGoldNet"])),
            "gross" to jsNum(pf(o["oldGoldGross"])), "stone" to jsNum(pf(o["oldGoldStone"])), "purity" to o.str("oldGoldPurity"))
        upd["oldGoldItems"] = ogIn
        val ogf = OrderWriter.ogFields(ogIn)
        upd.putAll(ogf)
        val ogValue = anyNum(ogf["oldGoldValue"])
        var mainBase = 0.0; var tG = 0.0; var tN = 0.0; var tF = 0.0; var tMk = 0.0
        allUpd.forEach { (_, i) -> mainBase += anyNum(i["baseTotal"]) }
        mainItems.forEach { i -> tG += anyNum(i["finalGross"]); tN += anyNum(i["finalNet"]); tF += anyNum(i["finalNet"]) * OrderWriter.purityFactor(i.str("purity"), rates); tMk += anyNum(i["finalMaking"]) }
        upd["finalGross"] = jsNum(tG); upd["finalNet"] = jsNum(tN); upd["finalFineWt"] = jsNum(tF); upd["makingCharge"] = jsNum(tMk)
        val extraTot = extras.sumOf { extraTotal(it, rates) }
        val pure = Math.max(0.0, mainBase + extraTot + other - discount)
        val baseAmount = mainBase + extraTot + other
        // website confirmFinalBill: o.orderItems = naye item, phir unka GST hissa (purane order me order ka GST)
        val gst = if (gstOn) jsRound(pure * OrderWriter.orderGstFrac(linkedMapOf<String, Any?>("orderItems" to mainItems, "gstAmount" to o["gstAmount"]), true) * 0.03) else 0.0
        val grand = pure + gst + roundOff
        upd["baseAmount"] = jsNum(baseAmount); upd["gstAmount"] = jsNum(gst); upd["grandTotal"] = jsNum(grand)
        val newly = billing.sumOf { anyNum(it["amount"]) }
        val adv = pf(o["advancePaid"])
        val totalCash = adv + partsAdv + newly
        val remaining = Math.max(0.0, grand - ogValue - totalCash)
        val inv = o.str("invoiceNo").ifEmpty { "ORD-INV" + oid.toString().padStart(3, '0') }
        val excess = jsRound(Math.max(0.0, totalCash + ogValue - grand))

        val saleItems = ArrayList<LinkedHashMap<String, Any?>>()
        for ((fo, i) in allUpd) {
            val io = fo ?: o
            val silverOrder = KarigarWriter.isSilverOrder(io)
            val w = anyNum(i["finalNet"]); val mk = anyNum(i["finalMaking"]); val rate = anyNum(i["rate"])
            val metalSilver = if (truthy(i["metal"])) i["metal"] == "Silver" else (silverOrder || OrderWriter.isSilverPurity(i.str("purity")))
            saleItems.add(linkedMapOf("id" to (i["stockId"].takeIf { truthy(it) } ?: i["id"]), "stockId" to (i["stockId"].takeIf { truthy(it) }), "fromInventory" to true,
                "barcode" to (i["barcode"].takeIf { truthy(it) } ?: io["barcode"].takeIf { truthy(it) } ?: "NO-BC"), "category" to i["category"], "purity" to i["purity"],
                "metal" to if (metalSilver) "Silver" else "Gold", "weight" to jsNum(w), "netWt" to jsNum(w), "rate" to jsNum(rate), "makingAmount" to jsNum(mk),
                "grossWt" to (i["finalGross"]?.takeIf { it != "" } ?: jsNum(w)), "sellQty" to 1L, "total" to jsNum(jsRound(w * rate + mk))))
            val sid = i["stockId"]
            if (truthy(sid)) {
                val r = db.collection("inventory").document(sid.toString())
                if (r.bGet().exists()) r.bSet(mapOf("status" to "sold", "soldDate" to Instant.now().toString()), SetOptions.merge())
            }
        }
        for (ext in extras) {
            val rate = extraRate(ext.purity, rates)
            saleItems.add(linkedMapOf("id" to ext.id, "stockId" to ext.id, "fromInventory" to true, "barcode" to ext.barcode, "category" to ext.category, "purity" to ext.purity,
                "weight" to ext.weight, "netWt" to ext.weight, "rate" to jsNum(rate), "makingAmount" to (ext.makingCharge?.takeIf { truthy(it) } ?: 0L),
                "total" to jsNum(extraTotal(ext, rates))))
            val r = db.collection("inventory").document(ext.docId)
            r.bGet().data?.let { if (it.str("status") != "stock") throw IllegalStateException("${it.str("barcode")} ab stock me nahi hai (bik gaya / kisi order me hai). Bill se hata kar dobara karein.") }
            if (r.bGet().exists()) r.bSet(mapOf("status" to "sold", "soldDate" to Instant.now().toString()), SetOptions.merge())
        }
        val exchWt = ogIn.sumOf { pf(it["netWt"]) }
        val payList = ArrayList<Any?>((o["payments"] as? List<*>) ?: emptyList<Any>())
        sibs.forEach { x -> ((x["payments"] as? List<*>) ?: emptyList<Any>()).forEach { p -> payList.add(LinkedHashMap((p as? Map<String, Any?>) ?: emptyMap()).also { it["partInvoiceNo"] = x.str("invoiceNo") }) } }
        payList.addAll(billing)
        if (excess > 0 && ref.given > excess + 0.5) throw IllegalStateException("Wapas ki rakam zyada likhi hai")
        val refParts = ref.parts(excess)
        refParts.forEach { (m, a) -> payList.add(linkedMapOf("mode" to if (m == "ADV") "Advance" else m, "amount" to jsNum(-a), "date" to Instant.now().toString(),
            "stage" to "billing", "note" to if (m == "ADV") "Zyada advance: khaate me jama" else "Zyada advance wapas")) }
        val billPaid = if (excess > 0) totalCash - excess else totalCash
        val recDate = locks.rec?.let { lockIso(it.target) } ?: Instant.now().toString()
        val saleId = newId()
        db.collection("sales").document(saleId).bSet(linkedMapOf(
            "date" to recDate, "customerId" to custId, "jobType" to "Order", "invoiceNo" to inv, "orderId" to oid,
            "items" to saleItems, "subTotal" to jsNum(baseAmount), "discount" to jsNum(discount), "gst" to jsNum(gst), "oldGoldDeduction" to jsNum(ogValue),
            "roundOff" to jsNum(roundOff), "grandTotal" to jsNum(grand), "paidAmount" to jsNum(billPaid), "pendingAmount" to jsNum(if (excess > 0) 0.0 else remaining),
            "status" to "completed", "isGstBill" to (gst > 0), "totalExchWt" to jsNum(exchWt), "orderPayments" to payList, "orderIds" to listOf(oid) + sibs.map { it["id"] ?: it.str("_docId") }, "id" to saleId,
        ))

        val billedIds = listOf(oid.toString()) + sibs.map { idOf(it) }
        db.collection("inventory").bGet().documents.forEach { d ->
            val r = d.data ?: return@forEach
            if (r.str("status") == "sold") return@forEach
            if (billedIds.any { idS -> r.str("source") == "order_$idS" || r.str("reservedOrderId") == idS })
                d.reference.bSet(mapOf("status" to "sold", "soldDate" to Instant.now().toString()), SetOptions.merge())
        }
        if (ogValue > 0) for (og in ogIn) {
            val gid = newId()
            db.collection("old_gold").document(gid).bSet(linkedMapOf("date" to recDate, "customerId" to custId, "orderId" to oid, "category" to og["description"],
                "purity" to og["purity"], "metal" to (og["metal"]?.takeIf { truthy(it) } ?: "Gold"), "grossWt" to (og["grossWt"].takeIf { truthy(it) } ?: og["netWt"]),
                "stoneWt" to (og["stoneWt"].takeIf { truthy(it) } ?: 0L), "netWt" to og["netWt"], "fineWt" to og["fineWt"], "amount" to og["value"],
                "status" to "received_in_bill", "id" to gid))
        }
        val billedDate = Instant.now().toString()
        val pays2 = ArrayList<Any?>((o["payments"] as? List<*>) ?: emptyList<Any>()); pays2.addAll(billing)
        upd["status"] = "billed"; upd["billedDate"] = billedDate; upd["customerId"] = custId; upd["billedSaleId"] = saleId
        if (sibs.isNotEmpty()) upd["billedWithParts"] = sibs.map { it.str("invoiceNo").ifEmpty { null } ?: (it["id"] ?: it.str("_docId")) }
        upd["partsAdvancePaid"] = jsNum(partsAdv); upd["payments"] = pays2
        ordRef.bSet(upd, SetOptions.merge())
        // Saath jode hisse: unka maal bhi bik gaya, bill isi number me
        for (so in sibs) {
            val its = allUpd.filter { it.first != null && idOf(it.first!!) == idOf(so) }.map { it.second }
            val su = linkedMapOf<String, Any?>("orderItems" to its,
                "finalGross" to jsNum(its.sumOf { pf(it["finalGross"]) }), "finalNet" to jsNum(its.sumOf { pf(it["finalNet"]) }),
                "finalFineWt" to jsNum(its.sumOf { pf(it["finalNet"]) * OrderWriter.purityFactor(it.str("purity"), rates) }),
                "makingCharge" to jsNum(its.sumOf { pf(it["finalMaking"]) }))
            val base = its.sumOf { pf(it["baseTotal"]) }
            su["baseAmount"] = jsNum(base); su["grandTotal"] = jsNum(base); su["gstAmount"] = 0L
            su["status"] = "billed"; su["billedDate"] = billedDate; su["customerId"] = custId
            su["billedWithOrderId"] = oid; su["billedInvoiceNo"] = inv; su["billedSaleId"] = saleId
            db.collection("orders").document(so.str("_docId").ifEmpty { idOf(so) }).bSet(su, SetOptions.merge())
        }

        val cfDate = locks.cash?.let { lockIso(it.target) }
        for (p in billing) {
            val cid = newId()
            db.collection("cashflow").document(cid).bSet(linkedMapOf("id" to cid, "date" to (cfDate ?: Instant.now().toString()), "type" to "IN", "mode" to p["mode"],
                "category" to "Order Final Payment", "amount" to p["amount"], "note" to "Final pay for $inv", "orderId" to oid))
        }
        if (excess > 0) {
            val ex = Instant.now().toString()
            refParts.forEach { (m, a) -> if (m == "ADV") {
                val did = newId()
                db.collection("deposits").document(did).bSet(linkedMapOf("id" to did, "date" to (locks.rec?.let { lockIso(it.target) } ?: ex), "customerId" to custId, "custName" to custName,
                    "type" to "IN", "amount" to jsNum(a), "mode" to "Order Advance", "note" to "Order $inv ka zyada advance", "orderId" to oid, "saleId" to saleId))
            } else {
                val cid = newId()
                db.collection("cashflow").document(cid).bSet(linkedMapOf("id" to cid, "date" to (cfDate ?: ex), "type" to "OUT", "mode" to m, "category" to "Order Excess Refund",
                    "amount" to jsNum(a), "note" to "Zyada advance wapas: $inv", "refId" to oid, "orderId" to oid, "customerId" to custId))
            } }
            val exr = linkedMapOf<String, Any?>("amount" to jsNum(excess), "mode" to if (refParts.size == 1) refParts[0].first else "Mix", "date" to ex)
            if (refParts.size > 1) exr["parts"] = refParts.map { linkedMapOf("mode" to it.first, "amount" to jsNum(it.second)) }
            ordRef.bSet(mapOf("excessRefund" to exr), SetOptions.merge())
        }
        return Result(saleId, excess)
    }
}
