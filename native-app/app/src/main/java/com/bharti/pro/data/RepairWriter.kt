package com.bharti.pro.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** repairs.html saveJob hubahu (photo ke bina) */
object RepairWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }

    val GOLD = listOf("24" to "24K", "22" to "22K", "18" to "18K", "14" to "14K")
    val SILVER = listOf("99" to "99", "92.5" to "92.5", "80" to "80", "70" to "70")

    /** selectRepairMetal: Gold = rate22k/10, Silver = rateSilver/1000 (khaali agar nahi) */
    fun defaultRate(metal: String, rates: Map<String, Any?>?): String {
        if (rates == null) return ""
        return if (metal == "Gold") { val r = QuickDay.pf(rates["rate22k"]); if (truthy(rates["rate22k"])) Math.round(r / 10).toString() else "" }
        else { val r = QuickDay.pf(rates["rateSilver"]); if (truthy(rates["rateSilver"])) Math.round(r / 1000).toString() else "" }
    }

    private suspend fun nextNo(): String {
        val rx = Regex("^ORD-INVR(\\d{1,6})$")
        var mx = 0
        db.collection("orders").bGet().documents.forEach { d ->
            val r = d.data ?: return@forEach
            val inv = r.str("invoiceNo").ifEmpty { (if (r["jobType"] == "Repair") "ORD-INVR" else "ORD-INV") + r.str("id").padStart(3, '0') }
            rx.find(inv)?.let { m -> val v = m.groupValues[1].toInt(); if (v > mx) mx = v }
        }
        return "ORD-INVR" + (mx + 1).toString().padStart(3, '0')
    }

    private suspend fun newCustomer(name: String, mobile: String): String {
        val mob = mobile.filter { it.isDigit() }.takeLast(10)
        if (mob.isNotEmpty() && !Regex("^0+$").matches(mob)) {
            val same = db.collection("customers").bGet().documents.mapNotNull { it.data }.filter { it.str("mobile").filter { c -> c.isDigit() }.takeLast(10) == mob }
            if (same.isNotEmpty()) throw IllegalStateException("Mobile $mobile pehle se in customer ka hai: " + same.take(5).joinToString { it.str("name").ifBlank { "Customer" } } + ". Search karke purana customer chuniye.")
        }
        val id = newId()
        db.collection("customers").document(id).bSet(linkedMapOf("name" to name, "mobile" to mobile, "city" to "", "bcBalance" to 0L, "createdAt" to Instant.now().toString(), "id" to id))
        return id
    }

    class In(val custId: String?, val custName: String, val custMobile: String, val desc: String, val metal: String, val custWt: Double,
             val purity: String, val estExtra: Double, val rate: Double, val labour: Double, val adv: Double, val mode: String, val due: LocalDate?)

    private fun j(v: Double): Any = OrderWriter.jsNum(v)

    /** Lautata hai invoiceNo */
    suspend fun save(x: In, existingName: String?, orderLock: OfficeWriter.DayLock?, cashLock: Writer.Lock?): String = pakka { save0(x, existingName, orderLock, cashLock) } // v116
    private suspend fun save0(x: In, existingName: String?, orderLock: OfficeWriter.DayLock?, cashLock: Writer.Lock?): String {
        if (x.custId == null && x.custName.isBlank()) throw IllegalStateException("Grahak ka naam likhiye")
        if (x.desc.isBlank()) throw IllegalStateException("Repair me kya karna hai, likhiye")
        val mobile = if (x.custMobile == "1234") "" else x.custMobile
        val cid = x.custId ?: newCustomer(x.custName, mobile)
        val name = if (x.custId != null) (existingName ?: x.custName) else x.custName
        val now = Instant.now().toString()
        val orderIso = orderLock?.let { it.target.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString() } ?: now
        val payDate = if (orderLock != null) orderIso else now
        val parsedCid: Any = cid.toLongOrNull() ?: cid
        val purity = x.purity.toDoubleOrNull()?.takeIf { it != 0.0 } ?: if (x.metal == "Silver") 92.5 else 22.0
        val inv = nextNo()
        val id = newId()
        val job = linkedMapOf<String, Any?>(
            "jobType" to "Repair", "customerId" to parsedCid, "customerName" to name, "orderDate" to orderIso,
            "dueDate" to (x.due?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toString()?.let { if (it.length == 20) it.dropLast(1) + ".000Z" else it } ?: now),
            "description" to x.desc, "category" to "Repair", "status" to "pending", "image" to "",
            "advancePaid" to j(x.adv),
            "payments" to (if (x.adv > 0) listOf(linkedMapOf("date" to payDate, "amount" to j(x.adv), "mode" to x.mode)) else emptyList<Any>()),
            "repairMeta" to linkedMapOf(
                "metal" to x.metal, "custOldWt" to j(x.custWt), "inWtKanta" to false, "inWtAt" to now,
                "custOldPurity" to j(purity), "estExtraGold" to j(x.estExtra), "estRate" to j(x.rate), "estLabour" to j(x.labour),
                "merchantId" to null, "shopGoldIssued" to 0L, "sourceStockId" to null,
                "finishedWt" to 0L, "rawReturned" to 0L, "karigarLabour" to 0L, "karigarPaid" to 0L, "allowedLoss" to 0L, "actualLoss" to 0L, "excessLoss" to 0L,
                "finalRate" to 0L, "finalCustLabour" to 0L, "finalBill" to 0L, "issuedDate" to null, "auditDate" to null),
            "invoiceNo" to inv, "id" to id)
        db.collection("orders").document(id).bSet(job)
        if (x.adv > 0) {
            val fid = newId()
            val d = cashLock?.let { it.target.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString() } ?: now
            db.collection("cashflow").document(fid).bSet(linkedMapOf("date" to d, "type" to "IN", "mode" to x.mode, "category" to "Repair Advance",
                "amount" to j(x.adv), "note" to "Adv for $inv", "orderId" to id, "id" to fid))
        }
        return inv
    }
}
