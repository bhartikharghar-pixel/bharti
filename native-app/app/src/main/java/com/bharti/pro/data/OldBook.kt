package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * v171 (website old-book.js hubahu): purani book (diary) ka hisaab. Purani girvi / purani udhari par PEHLE aaya hua paisa grahak ke khaate me,
 * daybook / Quick Book / galla / bank me kahin nahi (na aaj, na purani tareekh me). Payment par oldBook = true, mode "Purani book"; cashflow nahi banta.
 */
object OldBook {
    const val MODE = "Purani book"
    private const val FAR = "1900-01-01T00:00:00.000Z"
    private val db get() = Repo.db
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun r2(v: Double) = Math.round(v * 100) / 100.0
    fun isOld(p: Map<String, Any?>) = p["oldBook"] == true

    /** Din wale hisaab (daybook / Quick) ke liye: purani udhari ka bill aur purana jama us din me na gine. Asli record nahi badalta. */
    fun sales(l: List<Doc>): List<Doc> = l.map { s ->
        if (!truthy(s["isOldKhataEntry"])) s
        else HashMap(s).also { c -> c["date"] = FAR; val ps = s.list("payments"); if (ps.any(::isOld)) c["payments"] = ps.filterNot(::isOld) }
    }

    fun loans(l: List<Doc>): List<Doc> = l.map { x ->
        val ps = x.list("payments"); val has = ps.any(::isOld)
        if (x["oldBook"] != true && !has) x
        else HashMap(x).also { c ->
            if (x["oldBook"] == true) c["date"] = FAR
            if (has) {
                c["payments"] = ps.filterNot(::isOld)
                val last = ps.maxByOrNull { Fmt.parse(it["date"]) ?: LocalDateTime.MIN }
                if (x.str("status") == "closed" && last != null && isOld(last)) c["closeDate"] = FAR
            }
        }
    }

    fun loanPay(iso: String, amt: Double): MutableMap<String, Any?> = linkedMapOf("date" to iso, "totalAmount" to LoanEngine.jn(amt), "cashAmount" to 0L, "bankAmount" to 0L,
        "interestPaid" to 0L, "principalPaid" to 0L, "mode" to MODE, "oldBook" to true)

    class Jama(val day: LocalDate, val amt: Double)
    private fun billPay(cur: Map<String, Any?>, amt: Double, iso: String): Map<String, Any?> = mapOf(
        "pendingAmount" to LoanEngine.jn(r2(pf(cur["pendingAmount"]) - amt)), "paidAmount" to LoanEngine.jn(r2(pf(cur["paidAmount"]) + amt)),
        "payments" to ((cur["payments"] as? List<*>) ?: emptyList<Any?>()) + linkedMapOf("mode" to MODE, "amount" to LoanEngine.jn(amt), "date" to iso, "note" to "Purani book ka jama (daybook me nahi)", "oldBook" to true))

    /** Nayi purani udhari banate waqt: bill me jama jodo */
    fun addToBill(bill: MutableMap<String, Any?>, jama: List<Jama>) { jama.sortedBy { it.day }.forEach { bill.putAll(billPay(bill, it.amt, CustKhata.dayIso(it.day))) } }

    /** Khaate se: sirf "purani udhari" wale bill par (purana pehle), cashbook me kuch nahi */
    suspend fun payBills(bills: List<Doc>, amount: Double, day: LocalDate) = pakka { payBills0(bills, amount, day) }
    private suspend fun payBills0(bills: List<Doc>, amount: Double, day: LocalDate) {
        if (amount <= 0) throw IllegalStateException("Sahi raqam likhein")
        val old = bills.filter { truthy(it["isOldKhataEntry"]) }
        if (old.isEmpty()) throw IllegalStateException("Is grahak ki koi purani udhari (Purana khata) baaki nahi hai. Purani book ka paisa sirf purani udhari par lagta hai.")
        val open = r2(old.sumOf { pf(it["pendingAmount"]) })
        if (amount > open + 0.005) throw IllegalStateException("Purani udhari sirf ${Fmt.rs(open)} baaki hai. Isse zyada nahi likh sakte.")
        var left = amount
        for (b in old) {
            if (left <= 0.004) break
            val ref = db.collection("sales").document(b.str("_docId")); val cur = ref.bGet().data ?: continue
            val take = Math.min(pf(cur["pendingAmount"]), left); if (take <= 0) continue
            ref.bSet(billPay(cur, take, CustKhata.dayIso(day)), SetOptions.merge()); left = r2(left - take)
        }
    }

    private fun same(p: Map<String, Any?>, q: Map<String, Any?>, k: String) = isOld(p) && p["date"]?.toString() == q["date"]?.toString() && pf(p[k]) == pf(q[k])

    /** Galat likha purana jama hatao: udhari utni wapas */
    suspend fun delBillPay(docId: String, pay: Map<String, Any?>) = pakka {
        val ref = db.collection("sales").document(docId); val cur = ref.bGet().data ?: throw IllegalStateException("Bill nahi mila")
        val ps = ((cur["payments"] as? List<*>) ?: emptyList<Any?>()).toMutableList()
        @Suppress("UNCHECKED_CAST") val i = ps.indexOfFirst { val m = it as? Map<String, Any?>; m != null && same(m, pay, "amount") }
        if (i < 0) throw IllegalStateException("Ye jama nahi mila")
        ps.removeAt(i); val a = pf(pay["amount"])
        ref.bSet(mapOf("pendingAmount" to LoanEngine.jn(r2(pf(cur["pendingAmount"]) + a)), "paidAmount" to LoanEngine.jn(r2(pf(cur["paidAmount"]) - a)), "payments" to ps), SetOptions.merge())
    }

    /** Girvi ka galat purana jama hatao: byaaj / muddal dobara gine */
    suspend fun delLoanPay(docId: String, pay: Map<String, Any?>) = pakka {
        val ref = db.collection("loans").document(docId); val l = LoanEngine.copy(ref.bGet().data ?: throw IllegalStateException("Loan nahi mila"))
        @Suppress("UNCHECKED_CAST") val ps = l["payments"] as? MutableList<MutableMap<String, Any?>> ?: throw IllegalStateException("Ye jama nahi mila")
        val i = ps.indexOfFirst { same(it, pay, "totalAmount") }
        if (i < 0) throw IllegalStateException("Ye jama nahi mila")
        ps.removeAt(i); LoanEngine.recalc(l)
        if (l["status"] != "closed") l["closeDate"] = null
        l.remove("_docId"); ref.bSet(l, SetOptions.merge())
    }
}
