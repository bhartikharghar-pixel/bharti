package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.ZoneId

/** merchants.html payMerchant hubahu: vyapari se/ko paisa + sona/chaandi (unfixed ya bhav se fixed), stock se maal dena, purchase se jodna */
object SettleWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)

    /** merchants.html getPurityFactor */
    fun purityFactor(p: String?): Double {
        if (p.isNullOrEmpty()) return 1.0
        val up = p.uppercase().trim()
        if (up.contains("24K")) return 1.0
        if (up.contains("22K")) return 0.9166
        if (up.contains("18K")) return 0.750
        val ns = up.replace(Regex("[^0-9.]"), "")
        if (ns.isNotEmpty()) {
            val num = Regex("^\\d*\\.?\\d+|^\\d+").find(ns)?.value?.toDoubleOrNull()
            if (num != null) { if (num > 100) return num / 1000; if (num > 0) return num / 100 }
        }
        return 1.0
    }

    fun isSilvInv(i: Doc) = i["metal"] == "Silver" || i.str("category").uppercase().contains("SILVER") ||
        i.str("purity").uppercase().contains("SIL") || i.str("purity").contains("92.5")

    /** populateInventorySelect: sirf fine/MIX/BAR/melt wala stock, is vyapari ka khud ka nahi */
    fun stockFor(inv: List<Doc>, mId: String, metal: String) = inv.filter { i ->
        if (i.str("status") != "stock") return@filter false
        if (truthy(i["merchantId"]) && i.str("merchantId") == mId) return@filter false
        val sv = isSilvInv(i)
        if (metal == "Silver" && !sv) return@filter false
        if (metal == "Gold" && sv) return@filter false
        val p = i.str("purity"); val c = i.str("category"); val b = i.str("barcode")
        c == "MIX" || c.uppercase().contains("MIXED") || b.contains("MIX") || b.startsWith("BAR") || i.str("source").startsWith("melt_") ||
            p == "24K" || p.contains("99.9") || p.contains("99.5") || p.uppercase().contains("FINE")
    }
    fun invGross(i: Doc) = (i["grossWt"].takeIf { truthy(it) } ?: i["netWt"].takeIf { truthy(it) } ?: i["weight"]).let { pf(it) }
    fun isPending(i: Doc) = i.str("purity").let { it.isEmpty() || it == "Pending" || it.trim().isEmpty() || it.lowercase().contains("pending") }

    /** openPay: is vyapari ki purchases (clear ke baad), Fixed sirf baaki wali */
    fun purchasesFor(all: List<Doc>, m: Doc): List<Doc> {
        val id = m.str("id")
        val cut = Fmt.parse(m["_effectiveClearDate"] ?: m["lastClearDate"])
        return all.filter { p ->
            if (p.str("merchantId") != id || p.str("status") == "cancelled") return@filter false
            if (cut != null) { val d = Fmt.parse(p["date"]); if (d != null && !d.isAfter(cut)) return@filter false }
            if (p.str("type") == "Fixed") pf(p["dueAmount"]) > 0 else true
        }.sortedByDescending { Fmt.parse(it["date"])?.toString() ?: "" }
    }

    class In(val dir: String, val amt: Double, val mode: String, val metal: String, val wt: Double, val purityPct: Double,
             val fixed: Boolean, val rate: Double, val inv: Doc?, val purchaseId: String)

    suspend fun save(m: Doc, x: In, rec: OfficeWriter.DayLock?, cash: Writer.Lock?) = pakka { save0(m, x, rec, cash) } // v116
    private suspend fun save0(m: Doc, x: In, rec: OfficeWriter.DayLock?, cash: Writer.Lock?): String { // v172: payment id (bhav kata ke liye)
        val id = m.str("id")
        val pct = x.purityPct.let { if (it.isNaN() || it < 0) 100.0 else if (it > 100) 100.0 else it }
        val gold = jsFixed(x.wt * (pct / 100), 3)
        val goldType = if (x.wt > 0) (if (x.fixed) "fixed" else "unfixed") else "unfixed"
        if (goldType == "fixed" && gold > 0 && x.rate <= 0) throw IllegalStateException("Fixed ke liye bhav bhariye")
        if (x.amt <= 0 && gold <= 0) throw IllegalStateException("Paisa ya wazan bhariye")
        var invId: Any? = null; var invBc: Any? = null; var pend = false
        var transferPurity = "${RepairFlow.js(pct)}%"
        if (x.dir == "OUT" && x.inv != null) {
            invId = x.inv["id"]; invBc = x.inv["barcode"]; pend = isPending(x.inv)
            if (pct == jsFixed(purityFactor(x.inv.str("purity")) * 100, 2)) transferPurity = x.inv.str("purity").trim()
        }
        val fixedVal = Math.round(gold * x.rate).toDouble()
        val name = m.str("name").ifEmpty { "Merchant" }
        val now = Instant.now().toString()
        val recDate = rec?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: now
        val pid = newId()
        db.collection("merchant_payments").document(pid).bSet(linkedMapOf(
            "merchantId" to id, "merchantName" to name, "purchaseId" to x.purchaseId, "amount" to j(x.amt), "cash" to j(x.amt), "gold" to j(gold), "metal" to x.metal,
            "goldType" to goldType, "rate" to j(x.rate), "paymentType" to x.dir, "inventoryId" to invId, "inventoryBarcode" to invBc,
            "purity" to transferPurity, "purityPercent" to j(pct), "wasPending" to pend, "originalGrossWt" to j(x.wt), "date" to recDate, "mode" to x.mode, "id" to pid))
        val mult = if (x.dir == "OUT") -1 else 1
        var cashImp = x.amt; var goldImp = gold
        if (goldType == "fixed" && gold > 0) { cashImp += fixedVal; goldImp = 0.0 }
        if (x.amt > 0) {
            val cid = newId()
            db.collection("cashflow").document(cid).bSet(linkedMapOf("date" to (cash?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: now),
                "type" to x.dir, "mode" to x.mode, "merchantId" to id, "merchantName" to name, "partyName" to name, "category" to "Merchant Settlement",
                "amount" to j(x.amt), "refId" to pid, "note" to "Ledger Settlement - $name (ID #${if (truthy(m["merchantNo"])) "V-" + m.str("merchantNo") else id})", "id" to cid))
        }
        if (invId != null && x.dir == "OUT") {
            val ir = db.collection("inventory").document(invId.toString())
            ir.bGet().data?.let { it ->
                val g = invGross(it)
                val tag = "ID #${if (truthy(m["merchantNo"])) "V-" + m.str("merchantNo") else id}"
                if (x.wt >= g - 0.005) ir.bSet(mapOf("status" to "sold", "soldDate" to now, "note" to "Transferred to Merchant ($tag)"), SetOptions.merge())
                else {
                    val ratio = (g - x.wt) / g
                    ir.bSet(mapOf("fineWt" to j(jsFixed(pf(it["fineWt"]) * ratio, 3)), "netWt" to j(jsFixed(pf(it["netWt"]) * ratio, 3)),
                        "grossWt" to j(jsFixed(pf(it["grossWt"]) * ratio, 3)), "note" to (if (truthy(it["note"])) it.str("note") + " | Partial Transfer" else "Partial Transfer")), SetOptions.merge())
                }
            }
        }
        if (x.purchaseId.isNotEmpty() && cashImp > 0) {
            val pr = db.collection("purchases").document(x.purchaseId)
            pr.bGet().data?.let { p ->
                if (p["type"] == "Fixed") {
                    val paid = if (x.dir == "OUT") pf(p["paidAmount"]) + cashImp else Math.max(0.0, pf(p["paidAmount"]) - cashImp)
                    val due = if (x.dir == "OUT") Math.max(0.0, pf(p["totalAmount"]) - paid) else pf(p["totalAmount"]) - paid
                    pr.bSet(mapOf("paidAmount" to j(paid), "dueAmount" to j(due)), SetOptions.merge())
                }
            }
        }
        val mr = db.collection("merchants").document(m.str("_docId").ifEmpty { id })
        mr.bGet().data?.let { md ->
            val fk = if (x.metal == "Silver") "silverBalance" else "goldBalance"
            mr.bSet(mapOf("balance" to j(pf(md["balance"]) + cashImp * mult), fk to j(pf(md[fk]) + goldImp * mult)), SetOptions.merge())
        }
        return pid
    }
}
