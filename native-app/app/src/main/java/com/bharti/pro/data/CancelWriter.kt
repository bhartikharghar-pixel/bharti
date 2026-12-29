package com.bharti.pro.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.ZoneId

/** Order cancel (orders.html confirmCancelOrder) aur Repair cancel (repairs.html confirmCancelOrder) hubahu */
object CancelWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun t3(v: Double) = jsFixed(v, 3)
    private fun lockIso(l: Writer.Lock?) = l?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString()
    private fun recIso(l: OfficeWriter.DayLock?) = l?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString()
    private fun oid(o: Doc) = o.str("_docId").ifEmpty { o.str("id") }

    // ================= ORDER =================
    fun refundMax(o: Doc) = Math.max(0.0, pf(o["advancePaid"]) + pf(o["partsAdvancePaid"]))
    fun canCancelOrder(o: Doc) = !(o.str("status") in setOf("cancelled", "deleted", "billed", "delivered") || o["isDeleted"] == true)
    fun withKarigar(o: Doc) = (o.str("status") == "in_progress" || o.str("status") == "with_karigar") && truthy(o["merchantId"]) && pf(o["issuedGrossWt"]) > 0
    fun activeParts(o: Doc, all: List<Doc>) = all.filter { x -> x.str("parentOrderId") == o.str("id") && o.str("id").isNotEmpty() && x["isDeleted"] != true && x.str("status") !in setOf("cancelled", "deleted", "billed", "delivered") }

    class KCalc(val gross: Double, val ret: Double, val short: Double, val pct: Double, val naamFine: Double, val needPurity: Boolean)
    /** cKarigarCalc */
    fun kCalc(o: Doc, returnMode: Boolean, retWt: Double, purityTyped: Double, rates: Map<String, Any?>): KCalc {
        val gross = pf(o["issuedGrossWt"])
        val ret = if (returnMode) Math.min(gross, Math.max(0.0, retWt)) else 0.0
        val short = t3(gross - ret)
        val pending = truthy(o["issuedPurityPending"])
        val ip = o.str("issuedPurity")
        val pct = if (pending) purityTyped
            else if (ip.isNotEmpty() && ip != "N/A") OrderWriter.purityFactor(ip, rates) * 100
            else if (gross > 0) pf(o["issuedFineWt"]) / gross * 100 else 0.0
        var naam = t3(short * pct / 100)
        if (!pending && Math.abs(short - gross) < 0.0005) naam = pf(o["issuedFineWt"]).takeIf { truthy(o["issuedFineWt"]) && it != 0.0 } ?: naam
        return KCalc(gross, ret, short, pct, naam, pending && short > 0.0005)
    }

    /** orderRecvItems + orderStockBackItems */
    fun recvItems(o: Doc, inv: List<Doc>) = inv.filter { it.str("status") == "stock" && it.str("source") == "order_${o.str("id")}" }
    fun stockBack(o: Doc, inv: List<Doc>): List<Doc> {
        val ids = o.list("orderItems").filter { it["fromStock"] == true && truthy(it["stockId"]) }.map { it.str("stockId") }
        return inv.filter { it.str("id") in ids && it.str("status") == "order_reserved" }
    }

    suspend fun releaseReserved(o: Doc) = pakka { releaseReserved0(o) } // v116
    private suspend fun releaseReserved0(o: Doc) {
        for (item in o.list("orderItems")) {
            if (item["fromStock"] != true || !truthy(item["stockId"])) continue
            val ref = db.collection("inventory").document(item.str("stockId"))
            val r = ref.bGet().data ?: continue
            if (r["status"] == "order_reserved" && truthy(r["splitFromId"])) {
                val pr = db.collection("inventory").document(r.str("splitFromId"))
                val p = pr.bGet().data
                if (p != null) {
                    val upd = linkedMapOf<String, Any?>(
                        "pieces" to (anyNum(p["pieces"]).toLong() + (anyNum(r["pieces"]).toLong().let { if (it == 0L) 1L else it })),
                        "grossWt" to j(t3(pf(p["grossWt"]) + pf(r["grossWt"]))), "stoneWt" to j(t3(pf(p["stoneWt"]) + pf(r["stoneWt"]))),
                        "netWt" to j(t3(pf(p["netWt"]) + pf(r["netWt"]))), "fineWt" to j(t3(pf(p["fineWt"]) + pf(r["fineWt"]))))
                    upd["weight"] = upd["grossWt"]
                    if (p["status"] == "sold") { upd["status"] = "stock"; upd["soldDate"] = null }
                    pr.bSet(upd, SetOptions.merge())
                    ref.bDelete()
                    continue
                }
            }
            if (r["status"] == "order_reserved") {
                ref.bUpdate(mapOf("status" to "stock", "reservedOrderId" to FieldValue.delete(), "reservedInvoiceNo" to FieldValue.delete(),
                    "reservedCustName" to FieldValue.delete(), "reservedDate" to FieldValue.delete()))
            }
        }
    }

    /** moveRecvToShopStock: karigar ka maal naye tag ke saath Tagged stock me. Lautata hai naye barcode */
    suspend fun moveRecv(items: List<Doc>, o: Doc): List<String> = pakka { moveRecv0(items, o) } // v116
    private suspend fun moveRecv0(items: List<Doc>, o: Doc): List<String> {
        val moved = mutableListOf<String>()
        val codes = CatCode.read() // v174
        for (inv in items) {
            val cat = inv.str("category").ifEmpty { "Other" }
            val prefix = if (cat.uppercase() == "MIX") "MIX" else if (cat.length >= 3) cat.substring(0, 3).uppercase() else cat.uppercase()
            val silv = inv.str("barcode").uppercase().startsWith("SIL") || inv.str("metal").lowercase() == "silver" || OrderWriter.isSilverPurity(inv.str("purity"))
            val bc = if (silv) "SIL-$prefix-${System.currentTimeMillis().toString().takeLast(4)}${moved.size}" else RepairFlow.nextBarcode(CatCode.of(cat, codes))
            val name = inv.str("name").replace(Regex("^Custom:\\s*"), "").ifEmpty { cat }
            db.collection("inventory").document(inv.str("_docId").ifEmpty { inv.str("id") }).bSet(linkedMapOf(
                "barcode" to bc, "oldBarcode" to inv.str("barcode"), "source" to "cancel_order", "cancelledOrderId" to o.str("id"),
                "cancelledOrderNo" to o.str("invoiceNo"), "status" to "stock", "name" to name), SetOptions.merge())
            moved += bc
        }
        return moved
    }

    /**
     * v183 (malik ki haan 30 Dec): cancel ka poora hisaab, website orders.html cSettleGet hubahu.
     * purana maal (rakha to uska daam) + advance - pehle diya - cancel charge = dena (+) / lena (-). way: "return" | "keep" | "none" | "" (chuna nahi)
     */
    data class Settle(val way: String, val ogOrder: Double, val ogToday: Double, val ogPriceIn: Double, val advIn: Double, val givenIn: Double, val chargeIn: Double, val cashIn: Double, val upiIn: Double) {
        private fun r(v: Double) = Math.round(Math.max(0.0, v)).toDouble()
        val ogPrice = if (way == "keep") r(ogPriceIn) else 0.0
        val adv = r(advIn); val given = r(givenIn); val charge = r(chargeIn)
        val net = ogPrice + adv - given - charge
        val cash = if (net == 0.0) 0.0 else r(cashIn); val upi = if (net == 0.0) 0.0 else r(upiIn)
        val rest = Math.abs(net) - cash - upi
        val dena get() = net >= 0
        fun error(): String? = when {
            way == "" -> "Purane maal ka kya kiya? Pehle chuno: grahak ko wapas diya, ya dukaan ne rakha."
            way == "keep" && ogPrice <= 0 -> "Purane maal ka daam likho"
            rest < 0 -> "${if (dena) "Dena" else "Lena"} ${Fmt.rs(Math.abs(net))} hai, par Cash + UPI ${Fmt.rs(cash + upi)} likha hai. Rakam theek karo."
            else -> null
        }
    }
    /** cOgToday: aaj ke bhav se purane maal ka daam, bhav na ho to 0 */
    fun ogToday(o: Doc, rates: Map<String, Any?>): Double {
        var v = 0.0
        for (g in o.list("oldGoldItems")) {
            val rt = if (g.str("metal") == "Silver") pf(rates["rateSilver"]) / 1000 else pf(rates["rate24k"]) / 10
            val fine = pf(g["fineWt"])
            if (rt <= 0 || fine <= 0) return 0.0
            v += fine * rt * (pf(g["exchangePct"]).takeIf { it != 0.0 } ?: 100.0) / 100
        }
        return Math.round(v).toDouble()
    }

    class OrderIn(val s: Settle, val kReturn: Boolean, val kRetWt: Double, val kPurity: Double, val recvPick: List<Doc>)

    /** Lautata hai naye tag (barcode) jo stock me aaye */
    suspend fun cancelOrder(o0: Doc, x: OrderIn, rates: Map<String, Any?>, rec: OfficeWriter.DayLock?, cash: Writer.Lock?): List<String> = pakka { cancelOrder0(o0, x, rates, rec, cash) } // v116
    private suspend fun cancelOrder0(o0: Doc, x: OrderIn, rates: Map<String, Any?>, rec: OfficeWriter.DayLock?, cash: Writer.Lock?): List<String> {
        orderStillIn(o0, o0.str("status"))
        val o = LinkedHashMap(o0)
        val s = x.s
        s.error()?.let { throw IllegalStateException(it) }
        val upd = linkedMapOf<String, Any?>()
        val now = Instant.now().toString()
        if (withKarigar(o) && !truthy(o["karigarCancelSettle"])) {
            val c = kCalc(o, x.kReturn, x.kRetWt, x.kPurity, rates)
            if (c.needPurity && !(c.pct > 0 && c.pct <= 100)) throw IllegalStateException("Karigar ke paas wale sone ki purity % bharein")
            val silver = KarigarWriter.isSilverOrder(o)
            if (c.ret > 0) {
                if (truthy(o["issuedFromOldGold"])) {
                    val recs = db.collection("old_gold").bGet().documents.mapNotNull { d -> d.data?.toMutableMap()?.also { it["_docId"] = d.id } }
                    val r = recs.firstOrNull { it["type"] == "KARIGAR_ISSUE" && it.str("orderId") == o.str("id") && it.str("merchantId") == o.str("merchantId") }
                        ?: recs.firstOrNull { it["type"] == "KARIGAR_ISSUE" && it.str("orderId") == o.str("id") }
                    if (r != null) db.collection("old_gold").document(r.str("_docId")).bSet(mapOf("sentWt" to j(t3(pf(r["sentWt"]) - c.ret)),
                        "returnedWt" to j(pf(r["returnedWt"]) + c.ret), "returnNote" to "Order cancel, karigar ne wapas kiya"), SetOptions.merge())
                } else if (truthy(o["sourceStockId"])) {
                    val ir = db.collection("inventory").document(o.str("sourceStockId"))
                    ir.bGet().data?.let { it ->
                        val pfac = if (pf(it["fineWt"]) > 0 && pf(it["netWt"]) > 0) pf(it["fineWt"]) / pf(it["netWt"]) else null
                        val net = t3(pf(it["netWt"]) + c.ret)
                        val u = linkedMapOf<String, Any?>("netWt" to j(net), "grossWt" to j(t3(pf(it["grossWt"]) + c.ret)), "weight" to j(net))
                        if (pfac != null) u["fineWt"] = j(t3(net * pfac))
                        else if (it["fineWt"] != null && c.pct > 0) u["fineWt"] = j(t3(pf(it["fineWt"]) + c.ret * c.pct / 100))
                        u["status"] = "stock"
                        u["issueLog"] = ((it["issueLog"] as? List<*>) ?: emptyList<Any>()) + listOf(linkedMapOf("date" to now, "wt" to j(-c.ret), "orderId" to o["id"], "note" to "Order cancel, karigar ne wapas kiya"))
                        ir.bSet(u, SetOptions.merge())
                    }
                }
            }
            if (c.naamFine > 0.0005) {
                val id = newId()
                var pno = 0L
                db.collection("purchases").bGet().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > pno) pno = n }
                db.collection("purchases").document(id).bSet(linkedMapOf("merchantId" to o["merchantId"], "date" to (recIso(rec) ?: now), "type" to "Unfixed",
                    "category" to "Jobwork Liability (Ord #${o.str("id")}) - Order Cancel, ${if (silver) "chandi" else "sona"} karigar ke paas", "metal" to if (silver) "Silver" else "Gold",
                    "totalFineWeight" to j(-c.naamFine), "totalNetWeight" to j(c.short), "purity" to "${RepairFlow.js(jsFixed(c.pct, 2))}%", "paidAmount" to 0L, "dueAmount" to 0L,
                    "totalAmount" to 0L, "orderId" to o["id"], "jobworkSide" to "cancel", "purchaseNo" to pno + 1, "id" to id))
                val mr = db.collection("merchants").document(o.str("merchantId"))
                mr.bGet().data?.let { m -> val fk = if (silver) "silverBalance" else "goldBalance"; mr.bSet(mapOf(fk to j(t3(pf(m[fk]) - c.naamFine))), SetOptions.merge()) }
            }
            if (truthy(o["issuedPurityPending"]) && c.pct > 0) { upd["issuedPurity"] = "${RepairFlow.js(jsFixed(c.pct, 2))}%"; upd["issuedPurityPending"] = false }
            upd["karigarCancelSettle"] = linkedMapOf("mode" to if (x.kReturn) "return" else "keep", "returnedWt" to j(c.ret), "keptWt" to j(c.short), "keptFine" to j(c.naamFine), "date" to now)
        }
        upd["status"] = "cancelled"; upd["isDeleted"] = false; upd["refundedAmount"] = j(if (s.dena) s.cash + s.upi else 0.0)
        upd["refundMode"] = if (s.cash > 0 && s.upi > 0) "Cash + UPI" else if (s.upi > 0) "UPI" else "Cash"
        upd["cancelledAt"] = o["cancelledAt"]?.takeIf { truthy(it) } ?: now
        upd["oldGoldReturned"] = s.way != "keep"
        upd["cancelSettle"] = linkedMapOf("og" to s.way, "ogOrderValue" to j(s.ogOrder), "ogTodayValue" to j(s.ogToday), "ogPrice" to j(s.ogPrice), "advance" to j(s.adv), "given" to j(s.given),
            "charge" to j(s.charge), "net" to j(s.net), "cash" to j(s.cash), "upi" to j(s.upi), "rest" to j(s.rest), "date" to upd["cancelledAt"])
        db.collection("orders").document(oid(o)).bSet(upd, SetOptions.merge())
        releaseReserved(o)
        val moved = if (x.recvPick.isNotEmpty()) moveRecv(x.recvPick, o) else emptyList()
        val inv = o.str("invoiceNo").ifEmpty { "ORD-INV" + o.str("id").padStart(3, '0') }
        val dt = lockIso(cash) ?: now
        // Pichhli baar beech me ruka ho to dobara mat likho
        val cfOld = try { db.collection("cashflow").whereEqualTo("orderId", o["id"]).bGet().documents.filter { it.getString("category") in setOf("Job Cancel Refund", "Order Cancel Charge") }.mapNotNull { it.getString("mode") } } catch (_: Exception) { emptyList() }
        for ((m, a) in listOf("Cash" to s.cash, "UPI" to s.upi)) {
            if (a <= 0 || m in cfOld) continue
            val id = newId()
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to dt, "type" to if (s.dena) "OUT" else "IN", "mode" to m, "category" to if (s.dena) "Job Cancel Refund" else "Order Cancel Charge",
                "amount" to j(a), "note" to if (s.dena) "${if (m == "Cash") "Cash" else "UPI/GPay"} Refund for $inv" else "Order cancel ka hisaab: $inv", "orderId" to o["id"], "customerId" to o["customerId"], "id" to id))
        }
        val depOld = try { db.collection("deposits").whereEqualTo("orderId", o["id"]).bGet().documents.any { it.get("orderCancel") == true } } catch (_: Exception) { false }
        if (s.rest > 0 && !depOld) {
            val id = newId()
            val cn = o.str("custName").ifEmpty { try { db.collection("customers").document(o.str("customerId")).bGet().data?.str("name") ?: "" } catch (_: Exception) { "" } }
            val m = linkedMapOf<String, Any?>("date" to dt, "customerId" to o["customerId"], "custName" to cn, "amount" to j(s.rest), "mode" to "Order Cancel", "orderId" to o["id"], "orderCancel" to true, "id" to id)
            if (s.dena) { m["type"] = "IN"; m["note"] = "Order $inv cancel: grahak ko dena baaki" }
            else { m["type"] = "DUE_CORRECTION"; m["source"] = "udhari_given"; m["origAmount"] = j(s.rest); m["payments"] = emptyList<Any>(); m["note"] = "Order $inv cancel: grahak se lena baaki" }
            db.collection("deposits").document(id).bSet(m)
        }
        return moved
    }

    // ================= REPAIR =================
    fun canCancelRepair(o: Doc) = o.str("status") !in setOf("completed", "cancelled", "billed", "ready", "delivered")

    suspend fun cancelRepair(o: Doc, refund: Double, mode: String, rec: OfficeWriter.DayLock?, cash: Writer.Lock?) = pakka { cancelRepair0(o, refund, mode, rec, cash) } // v116
    private suspend fun cancelRepair0(o: Doc, refund: Double, mode: String, rec: OfficeWriter.DayLock?, cash: Writer.Lock?) {
        orderStillIn(o, o.str("status"))
        val maxRef = Math.max(0.0, pf(o["advancePaid"]))
        if (refund < 0) throw IllegalStateException("Refund minus me nahi ho sakta")
        if (refund > maxRef) throw IllegalStateException("Refund ${Fmt.rs(refund)} hai, par is job pe advance sirf ${Fmt.rs(maxRef)} mila hai. Advance se zyada wapas nahi kar sakte.")
        val inv = o.str("invoiceNo").ifEmpty { "ORD-INVR" + o.str("id").padStart(3, '0') }
        val oldStatus = o.str("status")
        db.collection("orders").document(oid(o)).bSet(mapOf("status" to "cancelled", "refundedAmount" to j(refund)), SetOptions.merge())
        val now = Instant.now().toString()
        if (refund > 0) {
            val id = newId()
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to (lockIso(cash) ?: now), "type" to "OUT", "mode" to mode, "category" to "Job Cancel Refund",
                "amount" to j(refund), "note" to "Refund for $inv", "id" to id))
        }
        val meta = RepairFlow.meta(o)
        if (oldStatus == "with_karigar" && truthy(meta["merchantId"])) {
            val silver = meta["metal"] == "Silver"
            val fb = if (silver) 99.0 else 24.0
            val ck = pf(meta["custOldPurity"]).takeIf { it != 0.0 } ?: if (silver) 92.5 else 22.0
            val totalIssued = pf(meta["custOldWt"]) * (ck / fb) + pf(meta["shopGoldIssued"])
            val mr = db.collection("merchants").document(meta["merchantId"].toString())
            val m = mr.bGet().data
            val kIssue = pf(meta["khataIssueFine"])
            if (!meta.containsKey("khataIssueFine")) {
                if (m != null) mr.bSet(mapOf("goldBalance" to j(pf(m["goldBalance"]) - totalIssued)), SetOptions.merge())
            } else if (kIssue > 0) {
                RepairFlow.khataRow(o, meta["merchantId"], "repair_cancel", "Repair Cancel, ${if (silver) "chandi" else "sona"} wapas aaya",
                    linkedMapOf("date" to now, "totalFineWeight" to j(kIssue), "totalNetWeight" to j(t3(pf(meta["custOldWt"]) + pf(meta["shopGoldIssued"])))), rec)
                if (m != null) { val fk = if (silver) "silverBalance" else "goldBalance"; mr.bSet(mapOf(fk to j(t3(pf(m[fk]) + kIssue))), SetOptions.merge()) }
            }
            if (pf(meta["shopGoldIssued"]) > 0 && truthy(meta["sourceStockId"])) {
                val ir = db.collection("inventory").document(meta["sourceStockId"].toString())
                ir.bGet().data?.let { it ->
                    val net = pf(it["netWt"]) + pf(meta["shopGoldIssued"])
                    ir.bSet(mapOf("netWt" to j(net), "grossWt" to j(pf(it["grossWt"]) + pf(meta["shopGoldIssued"])), "weight" to j(net), "status" to "stock"), SetOptions.merge())
                }
            }
        }
    }
}
