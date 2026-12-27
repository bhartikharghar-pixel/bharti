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

    class OrderIn(val refund: Double, val mode: String, val returnOld: Boolean, val kReturn: Boolean, val kRetWt: Double, val kPurity: Double, val recvPick: List<Doc>)

    /** Lautata hai naye tag (barcode) jo stock me aaye */
    suspend fun cancelOrder(o0: Doc, x: OrderIn, rates: Map<String, Any?>, rec: OfficeWriter.DayLock?, cash: Writer.Lock?): List<String> = pakka { cancelOrder0(o0, x, rates, rec, cash) } // v116
    private suspend fun cancelOrder0(o0: Doc, x: OrderIn, rates: Map<String, Any?>, rec: OfficeWriter.DayLock?, cash: Writer.Lock?): List<String> {
        orderStillIn(o0, o0.str("status"))
        val o = LinkedHashMap(o0)
        val maxRef = refundMax(o)
        if (x.refund < 0) throw IllegalStateException("Refund minus me nahi ho sakta")
        if (x.refund > maxRef) throw IllegalStateException("Refund ${Fmt.rs(x.refund)} hai, par is order pe advance sirf ${Fmt.rs(maxRef)} mila hai. Advance se zyada wapas nahi kar sakte.")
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
        upd["status"] = "cancelled"; upd["isDeleted"] = false; upd["refundedAmount"] = j(x.refund); upd["refundMode"] = x.mode
        upd["cancelledAt"] = o["cancelledAt"]?.takeIf { truthy(it) } ?: now
        upd["oldGoldReturned"] = x.returnOld
        db.collection("orders").document(oid(o)).bSet(upd, SetOptions.merge())
        releaseReserved(o)
        val moved = if (x.recvPick.isNotEmpty()) moveRecv(x.recvPick, o) else emptyList()
        if (x.refund > 0) {
            val inv = o.str("invoiceNo").ifEmpty { "ORD-INV" + o.str("id").padStart(3, '0') }
            val already = try { db.collection("cashflow").whereEqualTo("orderId", o["id"]).bGet().documents.any { it.getString("category") == "Job Cancel Refund" } } catch (_: Exception) { false }
            if (!already) {
                val id = newId()
                db.collection("cashflow").document(id).bSet(linkedMapOf("date" to (lockIso(cash) ?: now), "type" to "OUT", "mode" to x.mode, "category" to "Job Cancel Refund",
                    "amount" to j(x.refund), "note" to "${if (x.mode == "Cash") "Cash" else "UPI/GPay"} Refund for $inv", "orderId" to o["id"], "id" to id))
            }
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
