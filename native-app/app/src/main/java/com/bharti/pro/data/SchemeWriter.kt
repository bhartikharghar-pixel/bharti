package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.ZoneId

/** BC Scheme kist jama (schemes.html payInstallment) hubahu */
object SchemeWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }

    class Result(val months: Int, val matured: Boolean)

    @Suppress("UNCHECKED_CAST")
    suspend fun payKist(docId: String, payAmt: Double, mode: String, lock: Writer.Lock?): Result = pakka { payKist0(docId, payAmt, mode, lock) } // v116
    private suspend fun payKist0(docId: String, payAmt: Double, mode: String, lock: Writer.Lock?): Result {
        val ref = db.collection("schemes").document(docId)
        val s = ref.bGet().data ?: throw IllegalStateException("Scheme nahi mili")
        val base = QuickDay.pf(s["amount"])
        val paidReq = anyNum(s["paidMonthsRequired"]).toInt().let { if (it == 0) 11 else it }
        if (payAmt < base) throw IllegalStateException("Kam se kam ${Fmt.rs(base)} (1 kist) daaliye")
        val months = Math.floor(payAmt / base).toInt()
        val ledger = ((s["ledger"] as? List<*>) ?: emptyList<Any>()).map { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } ?: LinkedHashMap() }
        var marked = 0
        val now = Instant.now().toString()
        for (m in ledger) {
            if (marked >= months) break
            if (m["status"] == "pending") { m["status"] = "paid"; m["mode"] = mode; m["paidDate"] = now; marked++ }
        }
        if (marked == 0) throw IllegalStateException("Koi kist baaki nahi hai!")
        val applied = marked * base
        val sid = s["id"] ?: docId
        val cid = newId()
        db.collection("cashflow").document(cid).bSet(linkedMapOf("id" to cid,
            "date" to (lock?.let { it.target.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString() } ?: now),
            "type" to "IN", "mode" to mode, "category" to "Scheme Installment", "amount" to OrderWriter.jsNum(applied),
            "note" to "Paid $marked month(s) for Scheme #${if (s.str("schemeNo").isNotEmpty()) "BC-" + s.str("schemeNo") else sid.toString()}", "schemeId" to sid))
        // v182 (malik ki haan 30 Dec): kist se upar ka paisa gum na ho, grahak ke khaate me jama (website payInstallment hubahu)
        val bacha = Math.round((payAmt - applied) * 100) / 100.0
        if (bacha > 0) {
            val nm = s.str("custName"); val why = "BC ${if (s.str("schemeNo").isNotEmpty()) "BC-" + s.str("schemeNo") else sid.toString()} kist se bacha"
            val dt = lock?.let { it.target.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString() } ?: now
            val c2 = newId(); val dp = newId()
            db.collection("cashflow").document(c2).bSet(linkedMapOf("id" to c2, "date" to dt, "type" to "IN", "mode" to mode, "category" to "Customer Deposit (Jama)",
                "amount" to OrderWriter.jsNum(bacha), "customerId" to s["customerId"], "customerName" to nm, "note" to "$nm - $why"))
            db.collection("deposits").document(dp).bSet(linkedMapOf("id" to dp, "date" to dt, "customerId" to s["customerId"], "custName" to nm, "type" to "IN",
                "amount" to OrderWriter.jsNum(bacha), "mode" to mode, "note" to why))
        }
        val upd = linkedMapOf<String, Any?>("ledger" to ledger)
        var matured = false
        val paidCount = ledger.count { it["status"] == "paid" }
        if (paidCount >= paidReq && s.str("status") != "completed" && s.str("status") != "redeemed") {
            ledger.forEach { m ->
                if (anyNum(m["monthNumber"]) > paidReq && m["status"] != "bonus_applied") { m["status"] = "bonus_applied"; m["mode"] = "System"; m["paidDate"] = Instant.now().toString(); matured = true }
            }
            if (matured) upd["status"] = "completed"
        }
        ref.bSet(upd, SetOptions.merge())
        return Result(marked, matured)
    }
}
