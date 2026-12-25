package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * Naya Order + Advance jama — orders.html saveJob / addOrderItem / addOldGoldItem / addAdvance hubahu.
 *  - invoiceNo = ORD-INV + (sabse bada + 1, 3 ank) (db.js _assignShortNo)
 *  - orderDate / dueDate = date input jaisa "YYYY-MM-DDT00:00:00.000Z"
 *  - har payment mode ki alag cashflow entry "Order Advance" / "Order Payment" (cashflow day-lock: agle khule din)
 *  - order ka din khud LOCK ho to order bhi agle din (db.js _applyDayLockGuard)
 */
object OrderWriter {
    private val db get() = Repo.db

    private var lastId = 0L
    @Synchronized private fun newId(): String {
        var n = System.currentTimeMillis()
        if (n <= lastId) n = lastId + 1
        lastId = n
        return n.toString()
    }

    fun jsNum(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v
    private fun jsStr(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    // ---------------- bhav / purity (orders.html) ----------------
    fun isSilverPurity(p: String) = p.uppercase().let { it.contains("SIL") || it.contains("92.5") }

    @Suppress("UNCHECKED_CAST")
    fun silverList(rates: Map<String, Any?>): List<Pair<String, Double>> {
        val l = arrayListOf("Silver 99.9" to 99.9, "Silver 92.5" to 92.5)
        ((rates["customSilverPurities"] as? List<*>) ?: emptyList<Any>()).mapNotNull { it as? Map<String, Any?> }.forEach { cp ->
            val name = cp["name"]?.toString() ?: ""
            val nm = if (Regex("SIL", RegexOption.IGNORE_CASE).containsMatchIn(name)) name else "Silver $name"
            val pct = QuickDay.pf(cp["pct"]).takeIf { it != 0.0 } ?: QuickDay.pf(name.replace(Regex("[^0-9.]"), "")).takeIf { it != 0.0 } ?: 100.0
            if (l.none { it.first == nm }) l.add(nm to pct)
        }
        return l
    }

    fun silverFactor(p: String, rates: Map<String, Any?>): Double {
        silverList(rates).firstOrNull { it.first == p }?.let { return it.second / 100 }
        val n = QuickDay.pf(p.replace(Regex("[^0-9.]"), ""))
        return if (n > 0 && n <= 100) n / 100 else 1.0
    }

    @Suppress("UNCHECKED_CAST")
    fun purityFactor(key: String, rates: Map<String, Any?>): Double {
        if (key.isEmpty()) return 1.0
        if (isSilverPurity(key)) return silverFactor(key, rates)
        when (key) { "24K" -> return 1.0; "22K" -> return 0.9166; "18K" -> return 0.75 }
        ((rates["customPurities"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }?.firstOrNull { it["name"]?.toString() == key })?.let { return anyNum(it["pct"]) / 100 }
        if (key.contains("%")) { val v = key.replace("%", "").trim().toDoubleOrNull(); if (v != null) return v / 100 }
        return 1.0
    }

    fun silverRatePerGram(p: String, rates: Map<String, Any?>): Double {
        val base = anyNum(rates["rateSilver"]) / 1000
        if (p.isEmpty() || p == "Silver 99.9") return Math.round(base * 100) / 100.0
        return Math.round(base * silverFactor(p, rates) * 100) / 100.0
    }

    /** todayRatePerGram */
    fun ratePerGram(p: String, rates: Map<String, Any?>): Double {
        if (isSilverPurity(p)) return silverRatePerGram(p, rates)
        val r = when (p) {
            "22K" -> anyNum(rates["rate22k"]); "24K" -> anyNum(rates["rate24k"])
            "18K" -> anyNum(rates["rate18k"]).takeIf { it != 0.0 } ?: (anyNum(rates["rate22k"]) * 0.82)
            else -> anyNum(rates["rate24k"]) * purityFactor(p, rates)
        }
        return (r / 10).roundToLong().toDouble()
    }

    @Suppress("UNCHECKED_CAST")
    fun goldPurities(rates: Map<String, Any?>): List<String> =
        (listOf("24K", "22K", "18K") + ((rates["customPurities"] as? List<*>)?.filter { CatSetup.shown(it) }?.mapNotNull { (it as? Map<*, *>)?.get("name")?.toString() } ?: emptyList())).distinct()

    /** v148: chunne ki list (chhupi purity ke bina); hisaab silverList se hi */
    fun silverPurities(rates: Map<String, Any?>): List<String> {
        val hid = (rates["customSilverPurities"] as? List<*>)?.filter { !CatSetup.shown(it) } ?: return silverList(rates).map { it.first }
        if (hid.isEmpty()) return silverList(rates).map { it.first }
        return silverList(rates + ("customSilverPurities" to (rates["customSilverPurities"] as List<*>).filter { CatSetup.shown(it) })).map { it.first }
    }

    // ---------------- item banana (addOrderItem / addOldGoldItem) ----------------
    class ItemIn(
        val category: String, val description: String, val purity: String, val metal: String, val size: String,
        val gross: Double, val stone: Double, val rate: Double, val makingType: String, val makingVal: Double,
        val stoneOwner: String, val custStonePcs: Int, val custStoneDesc: String, val stoneAmt: Double,
        val gstOn: Boolean = true,
    )

    fun makeItem(i: ItemIn): LinkedHashMap<String, Any?> {
        val net = Math.max(0.0, i.gross - i.stone)
        val goldVal = net * i.rate
        val mk = if (i.makingType == "pct") goldVal * (i.makingVal / 100) else net * i.makingVal
        val o = linkedMapOf<String, Any?>(
            "id" to "oi_" + System.currentTimeMillis() + Math.random(),
            "category" to i.category, "description" to i.description, "purity" to i.purity, "metal" to i.metal, "size" to i.size.trim(),
            "grossWt" to jsNum(i.gross), "stoneWt" to jsNum(i.stone), "netWt" to jsNum(net),
            "rate" to jsNum(i.rate), "makingType" to i.makingType, "makingVal" to jsNum(i.makingVal),
            "makingTotal" to jsNum(mk), "baseTotal" to jsNum(goldVal + mk),
            "stockId" to null, "barcode" to null, "fromStock" to false,
            "gstOn" to i.gstOn,
        )
        if (i.stone > 0) {
            o["stoneOwner"] = i.stoneOwner
            o["custStonePcs"] = i.custStonePcs.toLong(); o["custStoneDesc"] = i.custStoneDesc.trim() // v125: dukan ke stone ke bhi
            if (i.stoneOwner != "customer") o["stoneAmt"] = jsNum(i.stoneAmt)
        }
        return o
    }

    fun makeOldGold(desc: String, metal: String, pp: Double, rate: Double, gross: Double, stone: Double): LinkedHashMap<String, Any?> {
        val net = Math.max(0.0, gross - stone)
        val fine = Math.round(net * pp / 100 * 1000) / 1000.0
        val v = Math.round(fine * rate).toDouble()
        return linkedMapOf(
            "id" to "og_" + System.currentTimeMillis() + Math.random(),
            "description" to desc.ifBlank { if (metal == "Silver") "Purani Chandi" else "Old Gold" }, "purity" to jsStr(pp) + "%", "rate" to jsNum(rate), "metal" to metal,
            "grossWt" to jsNum(gross), "stoneWt" to jsNum(stone), "netWt" to jsNum(net), "fineWt" to jsNum(fine), "exchangePct" to 100L, "value" to jsNum(v),
        )
    }

    private fun n(v: Any?) = anyNum(v)
    private fun itemIsSilver(i: Map<String, Any?>) = if (truthy(i["metal"])) i["metal"] == "Silver" else isSilverPurity(i["purity"]?.toString() ?: "")

    /** ogOrderFields */
    fun ogFields(items: List<Map<String, Any?>>): LinkedHashMap<String, Any?> {
        var gG = 0.0; var gS = 0.0; var gN = 0.0; var gF = 0.0; var gP = ""
        var sG = 0.0; var sS = 0.0; var sN = 0.0; var sF = 0.0; var sV = 0.0; var sP = ""; var tot = 0.0
        items.forEach { i ->
            val gross = QuickDay.pf(i.or("grossWt", "netWt")); val st = QuickDay.pf(i["stoneWt"]); val net = QuickDay.pf(i["netWt"])
            val fine = QuickDay.pf(i["fineWt"]); val v = QuickDay.pf(i["value"]); val p = i["purity"]?.toString() ?: ""
            if (i["metal"] == "Silver") { sG += gross; sS += st; sN += net; sF += fine; sV += v; if (sP.isEmpty()) sP = p }
            else { gG += gross; gS += st; gN += net; gF += fine; if (gP.isEmpty()) gP = p }
            tot += v
        }
        return linkedMapOf(
            "oldGoldGross" to jsNum(gG), "oldGoldStone" to jsNum(gS), "oldGoldNet" to jsNum(gN), "oldGoldFine" to jsNum(gF),
            "oldGoldValue" to jsNum(tot), "oldGoldPurity" to gP.ifEmpty { "22K" },
            "oldSilverGross" to jsNum(sG), "oldSilverStone" to jsNum(sS), "oldSilverNet" to jsNum(sN), "oldSilverFine" to jsNum(sF), "oldSilverValue" to jsNum(sV),
            "oldSilverPurity" to if (sN > 0) "Silver $sP" else "",
        )
    }

    // ---------------- GST har item par (orders.html itemGstOn / gstFracOf / orderGstFrac) ----------------
    /** Item ka GST: naye item par gstOn; purane order me nahi ho to fb (order ka GST tha ya nahi) */
    fun itemGstOn(i: Map<String, Any?>?, fb: Boolean): Boolean {
        if (i == null || !i.containsKey("gstOn") || i["gstOn"] == null) return fb
        return truthy(i["gstOn"])
    }

    /** Kul rakam me GST wale item ka hissa (0..1) */
    fun gstFrac(items: List<Map<String, Any?>>?, fb: Boolean): Double {
        var t = 0.0; var g = 0.0
        (items ?: emptyList()).forEach { i -> val b = QuickDay.pf(i["baseTotal"]) + QuickDay.pf(i["stoneAmt"]); t += b; if (itemGstOn(i, fb)) g += b }
        return if (t > 0) g / t else if (fb) 1.0 else 0.0
    }

    /** Maal lete / bill banate waqt: tick on ho to item wala hissa; kisi item par GST na ho aur tick lagaya to poore par */
    @Suppress("UNCHECKED_CAST")
    fun orderGstFrac(o: Map<String, Any?>?, ticked: Boolean): Double {
        if (!ticked) return 0.0
        val items = (o?.get("orderItems") as? List<*>)?.mapNotNull { it as? Map<String, Any?> }
        val f = gstFrac(items, QuickDay.pf(o?.get("gstAmount")) > 0)
        return if (f > 0) f else 1.0
    }

    class Totals(val base: Double, val gst: Double, val grand: Double, val og: Double, val adv: Double) { val pending get() = grand - og - adv }

    /** calcOrderGrandTotal: GST har item ka apna (item.gstOn); making badla to usi hisse me */
    fun totals(items: List<Map<String, Any?>>, og: List<Map<String, Any?>>, mkAdj: Double, roundOff: Double, adv: Double): Totals {
        val base = items.sumOf { n(it["baseTotal"]) + n(it["stoneAmt"]) } + mkAdj
        val f = gstFrac(items, false)
        val gst = if (f > 0) Math.round(base * f * 0.03).toDouble() else 0.0
        return Totals(base, gst, base + gst + roundOff, og.sumOf { n(it["value"]) }, adv)
    }

    // ---------------- lock ----------------
    data class Locks(val order: OfficeWriter.DayLock?, val cash: Writer.Lock?)
    suspend fun locks(orderDay: LocalDate, withCash: Boolean): Locks =
        Locks(OfficeWriter.recordLock(orderDay), if (withCash) Writer.checkLock() else null)

    private fun lockIso(t: LocalDate) = t.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString()

    private suspend fun nextInvoice(): String {
        val rx = Regex("^ORD-INV(\\d{1,6})$")
        var mx = 0
        db.collection("orders").bGet().documents.forEach { d ->
            val r = d.data ?: return@forEach
            if (r["jobType"] == "Repair") return@forEach
            val inv = r.str("invoiceNo").ifEmpty { "ORD-INV" + r.str("id").padStart(3, '0') }
            rx.find(inv)?.let { m -> val v = m.groupValues[1].toInt(); if (v > mx) mx = v }
        }
        return "ORD-INV" + (mx + 1).toString().padStart(3, '0')
    }

    /** Naya grahak (orders.html saveJob: name, mobile, address, dateAdded) — mobile pehle se ho to mana (db.js) */
    suspend fun newCustomer(name: String, mobile: String): String {
        val mob = mobile.filter { it.isDigit() }.takeLast(10)
        if (mob.isNotEmpty() && !Regex("^0+$").matches(mob)) {
            val same = db.collection("customers").bGet().documents.mapNotNull { it.data }.filter { it.str("mobile").filter { c -> c.isDigit() }.takeLast(10) == mob }
            if (same.isNotEmpty()) throw IllegalStateException("Mobile $mobile pehle se in customer ka hai: " + same.take(5).joinToString { it.str("name").ifBlank { "Customer" } } + ". Search karke purana customer chuniye.")
        }
        val id = newId()
        db.collection("customers").document(id).bSet(hashMapOf("id" to id, "name" to name.trim(), "mobile" to mobile.trim(), "address" to "", "dateAdded" to Instant.now().toString()))
        return id
    }

    /** saveJob (naya order, stock item / photo ke bina). Lautata hai invoiceNo. */
    @Suppress("UNCHECKED_CAST")
    suspend fun saveOrder(
        custId: String, itemsIn: List<LinkedHashMap<String, Any?>>, og: List<LinkedHashMap<String, Any?>>, rates: Map<String, Any?>,
        mkAdj: Double, roundOff: Double, pays: List<Pair<Double, String>>,
        orderDay: LocalDate, dueDay: LocalDate, rateLock: String, locks: Locks,
        extra: Map<String, Any?> = emptyMap(), photo: String = "", itemPhotos: Map<String, String> = emptyMap(),
    ): String = pakka { saveOrder0(custId, itemsIn, og, rates, mkAdj, roundOff, pays, orderDay, dueDay, rateLock, locks, extra, photo, itemPhotos) } // v116
    private suspend fun saveOrder0(
        custId: String, itemsIn: List<LinkedHashMap<String, Any?>>, og: List<LinkedHashMap<String, Any?>>, rates: Map<String, Any?>,
        mkAdj: Double, roundOff: Double, pays: List<Pair<Double, String>>,
        orderDay: LocalDate, dueDay: LocalDate, rateLock: String, locks: Locks,
        extra: Map<String, Any?>, photo: String, itemPhotos: Map<String, String>,
    ): String {
        val items = itemsIn.map { LinkedHashMap(it) }
        if (items.isEmpty()) throw IllegalStateException("Kam se kam ek item jodiye")
        // website: GST ka hissa making badalne se pehle ke item se (calcOrderGrandTotal)
        val gFrac = gstFrac(items, false)
        if (mkAdj != 0.0) {
            items[0]["makingTotal"] = jsNum(n(items[0]["makingTotal"]) + mkAdj)
            items[0]["baseTotal"] = jsNum(n(items[0]["baseTotal"]) + mkAdj)
        }
        var tG = 0.0; var tS = 0.0; var tN = 0.0; var tF = 0.0; var tMk = 0.0; var tB = 0.0
        items.forEach { i -> tG += n(i["grossWt"]); tS += n(i["stoneWt"]); tN += n(i["netWt"]); tF += n(i["netWt"]) * purityFactor(i["purity"]?.toString() ?: "", rates); tMk += n(i["makingTotal"]); tB += n(i["baseTotal"]) }
        val ogVal = og.sumOf { n(it["value"]) }
        val stoneSum = items.sumOf { QuickDay.pf(it["stoneAmt"]) }
        tB += stoneSum
        val gst = if (gFrac > 0) Math.round(tB * gFrac * 0.03).toDouble() else 0.0
        val grand = tB + gst + roundOff
        val adv = pays.sumOf { it.first }
        var orderDate = orderDay.toString() + "T00:00:00.000Z"
        val payIso = Instant.now().toString()
        val sv = items.count { itemIsSilver(it) }
        val f = ogFields(og)
        val payments = pays.map { (a, m) -> hashMapOf<String, Any?>("date" to payIso, "amount" to jsNum(a), "mode" to m) }
        // order ka din lock: order (aur usi din ki payment) agle din
        locks.order?.let { l ->
            val nv = lockIso(l.target)
            orderDate = nv
            payments.forEach { p -> if (dk(p["date"]) == orderDay.toString()) p["date"] = nv }
        }
        val id = newId()
        val inv = nextInvoice()
        val firstItemPhoto = OrderItemPhoto.attach(id, items, itemPhotos, dueDay.toString()) // v154: har item ki photo
        val job = linkedMapOf<String, Any?>(
            "jobType" to "Order", "metal" to if (sv == items.size) "Silver" else if (sv > 0) "Mix" else "Gold",
            "customerId" to custId, "orderDate" to orderDate, "dueDate" to dueDay.toString() + "T00:00:00.000Z", "designPhoto" to "",
            "orderItems" to items, "oldGoldItems" to og,
            "category" to items.joinToString(", ") { it["category"]?.toString() ?: "" },
            "description" to items.joinToString(" | ") { it["description"]?.toString() ?: "" },
            "purity" to if (items.size == 1) items[0]["purity"] else "Mixed",
            "grossWt" to jsNum(tG), "stoneWt" to jsNum(tS), "netWt" to jsNum(tN), "fineWt" to jsNum(tF),
            "makingCharge" to jsNum(tMk), "baseAmount" to jsNum(tB), "roundOff" to jsNum(roundOff), "otherCharge" to jsNum(stoneSum),
            "finalGross" to 0L, "finalNet" to 0L, "finalFineWt" to 0L, "barcode" to "",
        )
        job.putAll(f)
        job["rateLock"] = rateLock
        job["oldGoldAtOrder"] = linkedMapOf("value" to jsNum(ogVal), "net" to f["oldGoldNet"], "gross" to f["oldGoldGross"], "stone" to f["oldGoldStone"],
            "purity" to if (og.any { it["metal"] != "Silver" }) f["oldGoldPurity"] else "", "silverNet" to f["oldSilverNet"])
        job["gstAmount"] = jsNum(gst); job["estAmount"] = jsNum(grand); job["grandTotal"] = jsNum(grand)
        job["status"] = "pending"; job["advancePaid"] = jsNum(adv); job["payments"] = payments
        job["invoiceNo"] = inv; job["id"] = id
        job.putAll(extra) // photo se bana order: kitaab ka OD No (njExtraOrderFields)
        OrderStock.prepare(job, items)
        db.collection("orders").document(id).bSet(job)
        // v154: order ki design photo na ho to pehle item ki photo hi design (list / website / karigar parchi)
        val design = photo.ifEmpty { firstItemPhoto?.substringAfter(",", "") ?: "" }
        OrderSlip.savePhoto(id, design)
        OrderStock.afterSave(id, job, design.isNotEmpty())

        val cfDate = locks.cash?.let { lockIso(it.target) } ?: payIso
        for ((a, m) in pays) {
            val cid = newId()
            db.collection("cashflow").document(cid).bSet(hashMapOf("id" to cid, "date" to cfDate, "type" to "IN", "mode" to m, "category" to "Order Advance",
                "amount" to jsNum(a), "note" to "Adv for $inv", "orderId" to id))
        }
        return inv
    }

    /** addAdvance: pehle cashbook, phir order me payment */
    @Suppress("UNCHECKED_CAST")
    suspend fun addPayment(orderDocId: String, amtIn: Double, mode: String, cashLock: Writer.Lock?) = pakka { addPayment0(orderDocId, amtIn, mode, cashLock) } // v116
    private suspend fun addPayment0(orderDocId: String, amtIn: Double, mode: String, cashLock: Writer.Lock?) {
        val ref = db.collection("orders").document(orderDocId)
        val o = ref.bGet().data ?: throw IllegalStateException("Order nahi mila")
        if (o["jobType"] == "Repair") { addRepairPayment(ref, o, amtIn, mode, cashLock); return }
        val amt = amtIn.roundToLong().toDouble()
        if (amt <= 0) throw IllegalStateException("Sahi rakam likhein")
        if (o.str("status") in setOf("billed", "delivered", "cancelled", "deleted") || truthy(o["isDeleted"])) throw IllegalStateException("Is order me ab advance nahi jud sakta")
        val oid = o.str("id").ifEmpty { orderDocId }
        val inv = o.str("invoiceNo").ifEmpty { "ORD-INV" + oid.padStart(3, '0') }
        val now = Instant.now().toString()
        val cid = newId()
        db.collection("cashflow").document(cid).bSet(hashMapOf("id" to cid, "date" to (cashLock?.let { lockIso(it.target) } ?: now), "type" to "IN", "mode" to mode,
            "category" to "Order Payment", "amount" to jsNum(amt), "note" to "Payment for $inv", "orderId" to oid))
        val pays = ((o["payments"] as? List<*>) ?: emptyList<Any>()).toMutableList<Any?>()
        pays.add(hashMapOf("date" to now, "amount" to jsNum(amt), "mode" to mode))
        ref.bSet(mapOf("advancePaid" to jsNum(n(o["advancePaid"]) + amt), "payments" to pays), SetOptions.merge())
    }

    /** repairs.html addAdvance hubahu: category "Repair Payment", rakam jaisi likhi */
    private suspend fun addRepairPayment(ref: com.google.firebase.firestore.DocumentReference, o: Map<String, Any?>, amt: Double, mode: String, cashLock: Writer.Lock?) {
        if (amt <= 0) throw IllegalStateException("Sahi rakam likhein")
        if (o.str("status") in setOf("completed", "cancelled", "billed", "ready", "delivered")) throw IllegalStateException("Is repair me ab advance nahi jud sakta")
        val inv = o.str("invoiceNo").ifEmpty { "ORD-INVR" + o.str("id").padStart(3, '0') }
        val now = Instant.now().toString()
        val pays = ((o["payments"] as? List<*>) ?: emptyList<Any>()).toMutableList<Any?>()
        pays.add(linkedMapOf("date" to now, "amount" to jsNum(amt), "mode" to mode))
        ref.bSet(mapOf("advancePaid" to jsNum(n(o["advancePaid"]) + amt), "payments" to pays), SetOptions.merge())
        val cid = newId()
        db.collection("cashflow").document(cid).bSet(linkedMapOf("date" to (cashLock?.let { lockIso(it.target) } ?: now), "type" to "IN", "mode" to mode,
            "category" to "Repair Payment", "amount" to jsNum(amt), "note" to "Payment for $inv", "id" to cid))
    }
}
