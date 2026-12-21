package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** sales.html openDueModal / saveDuePayment hubahu: bill ka baaki paisa jama */
object SaleDue {
    private val db get() = Repo.db

    class Done(val inv: String, val left: Double, val cashWarn: String?)

    /** day = jis din ka jama; lock = Writer.checkLock(day) ka jawab (haan bola to agle khule din par) */
    suspend fun save(saleDocId: String, amt: Double, cash: Boolean, day: LocalDate, lock: Writer.Lock?): Done = pakka { save0(saleDocId, amt, cash, day, lock) } // v116
    private suspend fun save0(saleDocId: String, amt: Double, cash: Boolean, day: LocalDate, lock: Writer.Lock?): Done {
        val ref = db.collection("sales").document(saleDocId)
        val sale = ref.bGet().data ?: throw IllegalStateException("Bill nahi mila.")
        val due = anyNum(sale["pendingAmount"])
        if (amt <= 0) throw IllegalStateException("Raqam daalein.")
        if (amt > due + 0.5) throw IllegalStateException("Baki sirf ${Fmt.rs(due)} hai. Isse zyada nahi le sakte.")
        val mode = if (cash) "Cash" else "Bank Transfer"
        val now = LocalTime.now()
        val dateIso = if (day == LocalDate.now()) Instant.now().toString()
            else LocalDateTime.of(day, now.withNano(0)).atZone(ZoneId.systemDefault()).toInstant().toString()
        // cashbook me lock hua din ho to agle khule din ki date (db.js _applyDayLockGuard)
        val cfDate = if (lock != null) LocalDateTime.of(lock.target, LocalTime.of(0, 5)).atZone(ZoneId.systemDefault()).toInstant().toString() else dateIso
        val custId = sale.str("customerId")
        val cust = if (custId.isNotBlank()) try {
            db.collection("customers").document(custId).bGet().data
                ?: db.collection("customers").whereEqualTo("id", sale["customerId"]).bGet().documents.firstOrNull()?.data
        } catch (_: Exception) { null } else null
        val cName = cust?.str("name")?.ifBlank { null } ?: sale.str("customerName").ifBlank { "Customer" }
        val inv = sale.str("invoiceNo").ifBlank { sale.str("id") }
        // pehle cashbook, phir bill
        val id = System.currentTimeMillis().toString()
        db.collection("cashflow").document(id).bSet(hashMapOf<String, Any?>(
            "date" to cfDate, "type" to "IN", "mode" to mode, "category" to "Purani Udhari Jama", "amount" to amt,
            "customerId" to sale["customerId"], "customerName" to cName, "partyName" to cName, "saleId" to sale["id"],
            "note" to "Purani Udhari Jama from $cName (Bill #$inv)", "isManual" to true, "id" to id,
        ))
        val left = Math.max(0.0, Math.round((due - amt) * 100) / 100.0)
        val pays = (sale["payments"] as? List<*>)?.toMutableList() ?: mutableListOf()
        pays.add(linkedMapOf("mode" to mode, "amount" to amt, "date" to dateIso, "note" to "Due Payment"))
        try {
            ref.bSet(mapOf("pendingAmount" to left, "paidAmount" to anyNum(sale["paidAmount"]) + amt, "payments" to pays), SetOptions.merge())
        } catch (e: Exception) {
            throw IllegalStateException("Cash entry save ho gayi, par Bill $inv me jama nahi chadha. Bill check karein (dobara jama mat karein).")
        }
        return Done(inv, left, if (cash) cashWarn(sale["customerId"], cfDate, amt) else null)
    }

    /** db.js _complianceWarnings: ek grahak se ek din me ₹2 lakh ya zyada cash (269ST) — sirf chetavani */
    private suspend fun cashWarn(cid: Any?, iso: String, nowAmt: Double): String? = try {
        val d = Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()
        val from = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toString()
        val to = d.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toString()
        val snap = db.collection("cashflow").whereGreaterThanOrEqualTo("date", from).whereLessThan("date", to).bGet()
        val total = snap.documents.mapNotNull { it.data }.filter {
            it.str("type").uppercase() == "IN" && it.str("mode").lowercase() == "cash" && !it.str("category").lowercase().contains("contra") && it.str("customerId") == cid?.toString()
        }.sumOf { Math.abs(anyNum(it["amount"])) } + nowAmt // ye entry abhi likhi ja rahi hai
        if (total >= 200000) "Is grahak se aaj kul ${Fmt.rs(total)} CASH ho gaya. ₹2 lakh ya usse zyada cash ek vyakti se ek din me lena mana hai (Section 269ST). Baaki paisa UPI / Bank se lein." else null
    } catch (_: Exception) { null }
}
