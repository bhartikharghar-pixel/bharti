package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** repairs.html: confirmAssignOrder / confirmReceiveOrder / confirmFinalBill hubahu (photo/print ke bina) */
object RepairFlow {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun r3(v: Double) = Math.round(v * 1000.0) / 1000.0
    private fun t3(v: Double) = jsFixed(v, 3)   // parseFloat(x.toFixed(3))
    private fun lockIso(t: LocalDate) = t.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString()
    /** JS `${n}` */
    fun js(v: Double): String = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()

    data class Locks(val rec: OfficeWriter.DayLock?, val cash: Writer.Lock?)
    suspend fun locks(withCash: Boolean) = Locks(OfficeWriter.recordLock(), if (withCash) Writer.checkLock() else null)

    @Suppress("UNCHECKED_CAST")
    fun meta(o: Doc): Map<String, Any?> = (o["repairMeta"] as? Map<String, Any?>) ?: emptyMap()
    fun isSilver(o: Doc) = meta(o)["metal"] == "Silver"
    fun fineBase(o: Doc) = if (isSilver(o)) 99.0 else 24.0
    fun workBase(o: Doc) = pf(meta(o)["custOldPurity"]).takeIf { it != 0.0 } ?: if (isSilver(o)) 92.5 else 22.0
    fun sym(o: Doc) = if (isSilver(o)) "%" else "K"
    fun ref(o: Doc) = o.str("invoiceNo").ifEmpty { "Rep #" + o.str("id") }

    /** Karigar ko diya (work purity me) */
    fun issuedWork(o: Doc): Double {
        val m = meta(o); val wb = workBase(o)
        val custKarat = pf(m["custOldPurity"]).takeIf { it != 0.0 } ?: wb
        return pf(m["custOldWt"]) * (custKarat / wb) + pf(m["shopGoldIssued"]) * (fineBase(o) / wb)
    }

    /** populateRepSourceDropdown */
    fun sources(inv: List<Doc>, silver: Boolean): List<Doc> = inv.filter { i ->
        if (i.str("status") != "stock" || pf(i["netWt"]) <= 0) return@filter false
        val nm = i.str("name").uppercase(); val cat = i.str("category").uppercase()
        val p = i["purity"]
        val sv = cat.contains("SILVER") || nm.contains("SILVER") || p == "99" || p == "999"
        if (silver) sv else !sv && (p == "24K" || cat.contains("FINE") || cat == "MIX")
    }

    private suspend fun nextPurchaseNo(): Long {
        var mx = 0L
        db.collection("purchases").bGet().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > mx) mx = n }
        return mx + 1
    }

    /** addRepKhataRow */
    suspend fun khataRow(o: Doc, merchantId: Any?, side: String, label: String, row: Map<String, Any?>, lock: OfficeWriter.DayLock?) = pakka { khataRow0(o, merchantId, side, label, row, lock) } // v116
    private suspend fun khataRow0(o: Doc, merchantId: Any?, side: String, label: String, row: Map<String, Any?>, lock: OfficeWriter.DayLock?) {
        val id = newId()
        val rec = linkedMapOf<String, Any?>("merchantId" to merchantId, "date" to Instant.now().toString(), "type" to "Unfixed",
            "category" to "Jobwork Liability (Repair ${ref(o)}) - $label", "metal" to if (isSilver(o)) "Silver" else "Gold",
            "totalFineWeight" to 0L, "totalNetWeight" to 0L, "purity" to "", "paidAmount" to 0L, "dueAmount" to 0L, "totalAmount" to 0L,
            "orderId" to o["id"], "jobworkSide" to side)
        rec.putAll(row)
        if (lock != null) rec["date"] = lockIso(lock.target)
        rec["purchaseNo"] = nextPurchaseNo(); rec["id"] = id
        db.collection("purchases").document(id).bSet(rec)
    }

    private fun oid(o: Doc) = o.str("_docId").ifEmpty { o.str("id") }

    // ---------------- KARIGAR KO DO ----------------
    suspend fun assign(o: Doc, mId: String, shopGold: Double, stockId: String, locks: Locks) = pakka { assign0(o, mId, shopGold, stockId, locks) } // v116
    private suspend fun assign0(o: Doc, mId: String, shopGold: Double, stockId: String, locks: Locks) {
        orderStillIn(o, o.str("status"))
        if (mId.isEmpty()) throw IllegalStateException("Karigar chuniye")
        if (shopGold > 0 && stockId.isEmpty()) throw IllegalStateException("Fine sona/chaandi kis stock se ghatana hai, chuniye")
        // v117: stock se zyada sona mat do
        val src = if (shopGold > 0) db.collection("inventory").document(stockId).bGet().data else null
        if (shopGold > 0) {
            val have = if (src != null && src.str("status") == "stock") pf(src["netWt"]) else 0.0
            if (shopGold > have + 0.0005) throw IllegalStateException("Is stock me sirf ${Fmt.wt(have)} hai, ${js(shopGold)}g nahi de sakte")
        }
        val parsedM: Any = mId.toLongOrNull() ?: mId
        val m0 = LinkedHashMap(meta(o))
        val now = Instant.now().toString()
        m0["issuedDate"] = now; m0["merchantId"] = parsedM; m0["shopGoldIssued"] = j(shopGold); m0["sourceStockId"] = stockId
        val silver = isSilver(o); val fb = fineBase(o)
        val custKarat = pf(m0["custOldPurity"]).takeIf { it != 0.0 } ?: if (silver) 92.5 else 22.0
        val custFine = pf(m0["custOldWt"]) * (custKarat / fb)
        val added = custFine + shopGold
        if (shopGold > 0) {
            val ir = db.collection("inventory").document(stockId)
            val it = ir.bGet().data
            if (it != null) {
                var net = pf(it["netWt"]) - shopGold
                val upd = linkedMapOf<String, Any?>("grossWt" to j(pf(it["grossWt"]) - shopGold))
                if (net <= 0.05) { upd["status"] = "sold"; net = 0.0 }
                upd["netWt"] = j(net); upd["weight"] = j(net)
                ir.bSet(upd, SetOptions.merge())
            }
        }
        val issueFine = t3(added)
        m0["khataIssueFine"] = j(if (issueFine > 0) issueFine else 0.0)
        db.collection("orders").document(oid(o)).bSet(mapOf("status" to "with_karigar", "repairMeta" to m0), SetOptions.merge())
        if (issueFine > 0) {
            val s = sym(o)
            khataRow(o, parsedM, "repair_issue", "${if (silver) "Chandi" else "Sona"} Diya", linkedMapOf(
                "totalFineWeight" to j(-issueFine), "totalNetWeight" to j(t3(pf(m0["custOldWt"]) + shopGold)),
                "purity" to "Cust ${js(custKarat)}$s${if (shopGold > 0) " + Shop fine ${js(shopGold)}g" else ""}"), locks.rec)
            val mr = db.collection("merchants").document(mId)
            mr.bGet().data?.let { m ->
                val fk = if (silver) "silverBalance" else "goldBalance"
                mr.bSet(mapOf(fk to j(t3(pf(m[fk]) - issueFine))), SetOptions.merge())
            }
        }
    }

    // ---------------- MAAL AAYA (audit) ----------------
    class Audit(val issued: Double, val returned: Double, val actual: Double, val allowed: Double, val excess: Double, val excessFine: Double)
    fun audit(o: Doc, finW: Double, retW: Double, lossVal: Double, pct: Boolean): Audit {
        val iw = issuedWork(o)
        val allowed = if (pct) iw * (lossVal / 100) else lossVal
        val ret = finW + retW
        val actual = Math.max(0.0, iw - ret)
        val excess = Math.max(0.0, actual - allowed)
        return Audit(iw, ret, actual, allowed, excess, excess * (workBase(o) / fineBase(o)))
    }

    suspend fun nextBarcode(prefix: String): String {
        var mx = 0
        db.collection("inventory").bGet().documents.forEach { d ->
            val bc = d.get("barcode") as? String ?: return@forEach
            if (!bc.startsWith(prefix)) return@forEach
            Regex("^\\d+").find(bc.substring(prefix.length))?.let { mm -> val n = mm.value.toIntOrNull() ?: 0; if (n > mx) mx = n }
        }
        return prefix + (mx + 1).toString().padStart(3, '0')
    }

    suspend fun receive(o: Doc, finW: Double, retW: Double, lab: Double, paidNow: Double, mode: String, lossVal: Double, pct: Boolean, locks: Locks) = pakka { receive0(o, finW, retW, lab, paidNow, mode, lossVal, pct, locks) } // v116
    private suspend fun receive0(o: Doc, finW: Double, retW: Double, lab: Double, paidNow: Double, mode: String, lossVal: Double, pct: Boolean, locks: Locks) {
        orderStillIn(o, o.str("status"))
        if (finW <= 0) throw IllegalStateException("Bana hua wazan bhariye")
        val silver = isSilver(o); val fb = fineBase(o); val wb = workBase(o); val s = sym(o)
        val a = audit(o, finW, retW, lossVal, pct)
        val m0 = LinkedHashMap(meta(o))
        val nowIso = Instant.now().toString()
        m0["finishedWt"] = j(finW); m0["rawReturned"] = j(retW); m0["karigarLabour"] = j(lab); m0["karigarPaid"] = j(paidNow)
        m0["allowedLoss"] = j(a.allowed); m0["actualLoss"] = j(a.actual); m0["excessLoss"] = j(a.excess); m0["auditDate"] = nowIso
        val ord = db.collection("orders").document(oid(o))
        ord.bSet(mapOf("status" to "ready", "repairMeta" to m0), SetOptions.merge())

        val allowedFine = a.allowed * (wb / fb)
        val pendingLab = lab - paidNow
        val recvFine = t3(finW * (wb / fb) + retW * (wb / fb) + allowedFine)
        val mId = m0["merchantId"]
        var lateIssue = 0.0
        if (!m0.containsKey("khataIssueFine")) {
            val ck = pf(m0["custOldPurity"]).takeIf { it != 0.0 } ?: if (silver) 92.5 else 22.0
            lateIssue = t3(pf(m0["custOldWt"]) * (ck / fb) + pf(m0["shopGoldIssued"]))
            if (lateIssue > 0) {
                val iss = Fmt.parse(m0["issuedDate"])?.let { " " + it.toLocalDate().let { d -> "${d.dayOfMonth}/${d.monthValue}/${d.year}" } } ?: ""
                khataRow(o, mId, "repair_issue", "${if (silver) "Chandi" else "Sona"} Diya$iss", linkedMapOf("date" to nowIso, "totalFineWeight" to j(-lateIssue),
                    "totalNetWeight" to j(t3(pf(m0["custOldWt"]) + pf(m0["shopGoldIssued"]))), "purity" to "Cust ${js(ck)}$s"), locks.rec)
            }
            m0["khataIssueFine"] = j(lateIssue)
            ord.bSet(mapOf("repairMeta" to m0), SetOptions.merge())
        }
        if (recvFine > 0) khataRow(o, mId, "repair_receive", "Maal Aaya", linkedMapOf("date" to nowIso, "totalFineWeight" to j(recvFine), "totalNetWeight" to j(t3(finW + retW)),
            "purity" to "${js(wb)}$s${if (allowedFine > 0) " + Ghaat ${js(t3(allowedFine))}g" else ""}"), locks.rec)
        if (lab > 0) khataRow(o, mId, "repair_labour", "Mazdoori", linkedMapOf("date" to nowIso, "type" to "Fixed", "totalAmount" to j(lab)), locks.rec)

        var mName = ""
        if (mId != null) {
            val mr = db.collection("merchants").document(mId.toString())
            mr.bGet().data?.let { m ->
                mName = m.str("name")
                val fk = if (silver) "silverBalance" else "goldBalance"
                mr.bSet(mapOf(fk to j(t3(pf(m[fk]) + recvFine - lateIssue)), "balance" to j(pf(m["balance"]) + pendingLab)), SetOptions.merge())
            }
        }
        if (retW > 0) {
            val bc = nextBarcode("RAW-RET"); val iid = newId()
            db.collection("inventory").document(iid).bSet(linkedMapOf("barcode" to bc, "metal" to (if (silver) "Silver" else "Gold"), "category" to "Raw Metal Returned", "name" to "From Repair ${o.str("invoiceNo").ifEmpty { "#" + o.str("id") }}",
                "purity" to "${js(wb)}$s", "grossWt" to j(retW), "stoneWt" to 0L, "netWt" to j(retW), "weight" to j(retW), "pieces" to 1L, "status" to "stock",
                "source" to "order_${o.str("id")}", "addedDate" to Instant.now().toString(), "id" to iid))
        }
        if (paidNow > 0) {
            val cf = newId()
            db.collection("cashflow").document(cf).bSet(linkedMapOf("date" to (locks.cash?.let { lockIso(it.target) } ?: nowIso), "type" to "OUT", "mode" to mode,
                "category" to "Karigar Repair Payment", "amount" to j(paidNow), "note" to "Paid to Karigar for ${ref(o)}", "id" to cf))
            val mp = newId()
            db.collection("merchant_payments").document(mp).bSet(linkedMapOf("merchantId" to mId, "merchantName" to mName, "purchaseId" to "", "amount" to j(paidNow), "cash" to j(paidNow),
                "gold" to 0L, "goldType" to "fixed", "metal" to "Cash", "rate" to 0L, "paymentType" to "OUT", "date" to (locks.rec?.let { lockIso(it.target) } ?: nowIso), "mode" to mode,
                "orderId" to o["id"], "note" to "Cash/UPI Paid for ${ref(o)}", "id" to mp))
        }
    }

    // ---------------- BILL ----------------
    fun shopUsed(o: Doc) = Math.max(0.0, pf(meta(o)["finishedWt"]) - pf(meta(o)["custOldWt"]))
    fun billTotal(o: Doc, rate: Double, lab: Double) = Math.round(shopUsed(o) * rate + lab).toDouble()

    /** v160: dukaan wale repair me delivery par laga sona (RepairShop.lateLaga) */
    class Laga(val wt: Double, val tunch: Double, val stockId: String)
    suspend fun bill(o: Doc, rate: Double, lab: Double, pays: List<Pair<String, Double>>, refundMode: String, outWt: Double, locks: Locks, laga: Laga? = null) = pakka { bill0(o, rate, lab, pays, refundMode, outWt, locks, laga) } // v116
    private suspend fun bill0(o: Doc, rate: Double, lab: Double, pays: List<Pair<String, Double>>, refundMode: String, outWt: Double, locks: Locks, laga: Laga?) {
        orderStillIn(o, o.str("status"))
        val inv = o.str("invoiceNo").ifEmpty { "ORD-INVR" + o.str("id").padStart(3, '0') }
        val newly = pays.sumOf { it.second }
        val m0 = LinkedHashMap(meta(o))
        if (laga != null) RepairShop.lateLaga(o, m0, laga.wt, laga.tunch, laga.stockId, locks.rec)
        val used = Math.max(0.0, pf(m0["finishedWt"]) - pf(m0["custOldWt"])) // = shopUsed(o)
        val fb = Math.round(used * rate + lab).toDouble() // = billTotal(o, rate, lab)
        val totalRecv = pf(o["advancePaid"]) + newly
        val refund = if (totalRecv > fb) totalRecv - fb else 0.0
        if (fb <= 0 && totalRecv > 0) throw IllegalStateException("Kul bill ₹0 hai. Majduri ya bhav bhariye.") // v163
        val now = Instant.now().toString()
        if (outWt > 0) {
            m0["outWt"] = j(Math.round(outWt * 1000) / 1000.0); m0["outWtAt"] = now; m0["outWtKanta"] = false
            m0["outDiff"] = j(Math.round((outWt - pf(m0["custOldWt"])) * 1000) / 1000.0)
        }
        m0["finalRate"] = j(rate); m0["finalCustLabour"] = j(lab); m0["finalBill"] = j(fb)
        val cid: Any? = o["customerId"]?.let { c -> c.toString().toLongOrNull() ?: c }
        val payments = ((o["payments"] as? List<*>) ?: emptyList<Any>()).toMutableList<Any?>()
        pays.forEach { (md, a) -> payments.add(linkedMapOf("mode" to md, "amount" to j(a))) }
        val upd = linkedMapOf<String, Any?>("invoiceNo" to inv, "status" to "delivered", "repairMeta" to m0, "grandTotal" to j(fb), "customerId" to cid, "payments" to payments)
        if (refund > 0) upd["refundedAmount"] = j(pf(o["refundedAmount"]) + refund)
        db.collection("orders").document(oid(o)).bSet(upd, SetOptions.merge())

        val sid = newId()
        db.collection("sales").document(sid).bSet(linkedMapOf("date" to (locks.rec?.let { lockIso(it.target) } ?: now), "customerId" to cid, "jobType" to "Repair",
            "invoiceNo" to inv, "orderId" to o["id"],
            "items" to listOf(linkedMapOf("id" to "rep_" + o.str("id"), "category" to "Repair Service", "purity" to "-", "weight" to j(used), "rate" to j(rate), "makingAmount" to j(lab), "total" to j(fb))),
            "subTotal" to j(fb), "discount" to 0L, "gst" to 0L, "oldGoldDeduction" to 0L, "grandTotal" to j(fb),
            "paidAmount" to j(Math.min(fb, totalRecv)), "pendingAmount" to j(Math.max(0.0, fb - totalRecv)), "status" to "completed", "id" to sid))
        val cfd = locks.cash?.let { lockIso(it.target) } ?: now
        for ((md, a) in pays) {
            val id = newId()
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to cfd, "type" to "IN", "mode" to md, "category" to "Repair Final Payment", "amount" to j(a), "note" to "Final pay for $inv", "id" to id))
        }
        if (refund > 0 && refundMode == "ADV") { // v163: khaate me jama (website repairs.html jaisa, order bill ka ADV)
            val id = newId()
            db.collection("deposits").document(id).bSet(linkedMapOf("date" to (locks.rec?.let { lockIso(it.target) } ?: now), "customerId" to cid, "custName" to o.str("custName"),
                "type" to "IN", "amount" to j(refund), "mode" to "Order Advance", "note" to "Repair $inv ka zyada advance", "orderId" to o["id"], "id" to id))
        } else if (refund > 0) {
            val id = newId()
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to cfd, "type" to "OUT", "mode" to refundMode.ifEmpty { "Cash" }, "category" to "Repair Excess Refund", "amount" to j(refund), "note" to "Refunded excess advance for $inv", "id" to id))
        }
    }
}
