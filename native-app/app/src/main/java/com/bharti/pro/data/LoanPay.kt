package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * loans.html hubahu (girvi ka apna page):
 *  processPayment — jama ki tareekh, Cash + Bank/UPI, byaaj chhoot (din), poora chukane par wapas wajan, zyada rakam wapas (sirf jitna lagta hai utna jama),
 *  salesman: sirf Cash, aaj ki date, poora band nahi; payDiscSettle / fillSettleAmount; saveTopUp (tareekh + Cash/UPI/Bank).
 */
object LoanPay {
    private val db get() = Repo.db
    private val zone = ZoneId.systemDefault()
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun n(v: Any?) = anyNum(v)
    private fun r(v: Double) = Math.floor(v + 0.5)
    private val showFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))

    /** <input type=date> → new Date("YYYY-MM-DD").toISOString() */
    fun dayIso(d: LocalDate) = d.toString() + "T00:00:00.000Z"

    /**
     * v135: jama ka samay. App / Dashboard ki girvi (ya top-up) ki date me asli samay hota hai; jama 05:30 ka ho to mahina poora
     * hone wale din naya mahina jama ke BAAD ginta tha (1 mahine ka byaaj kam). Isliye jama us din girvi ke samay ke theek baad.
     * Din wahi rehta hai, aur website ka loan-engine bhi yahi ginega.
     */
    @Suppress("UNCHECKED_CAST")
    fun payIso(l: Map<String, Any?>, day: LocalDate): String {
        val base = java.time.Instant.parse(dayIso(day)).atZone(zone).toLocalDateTime()
        val tops = (l["topUps"] as? List<Map<String, Any?>>) ?: emptyList()
        val late = (listOf(l["date"]) + tops.map { it["date"] }).mapNotNull { Fmt.parse(it)?.toLocalTime() }.maxOrNull() ?: return dayIso(day)
        if (late <= base.toLocalTime()) return dayIso(day)
        val end = java.time.LocalTime.of(23, 59, 59)
        val t = if (late >= end) java.time.LocalTime.of(23, 59, 59, 999_000_000) else late.withNano(0).plusSeconds(1)
        return LoanEngine.iso(day.atTime(t))
    }

    private fun payMap(iso: String, cash: Double, bank: Double, disc: Int): MutableMap<String, Any?> {
        val m = linkedMapOf<String, Any?>("date" to iso, "totalAmount" to LoanEngine.jn(cash + bank), "cashAmount" to LoanEngine.jn(cash),
            "bankAmount" to LoanEngine.jn(bank), "interestPaid" to 0L, "principalPaid" to 0L)
        if (disc > 0) m["discountDays"] = disc.toLong()
        return m
    }

    @Suppress("UNCHECKED_CAST")
    private fun pays(l: MutableMap<String, Any?>): MutableList<MutableMap<String, Any?>> {
        val p = (l["payments"] as? MutableList<MutableMap<String, Any?>>) ?: ArrayList<MutableMap<String, Any?>>().also { l["payments"] = it }
        return p
    }

    /** recalc payment ki copy banata hai: probe wali ko nishan se dhoondho */
    @Suppress("UNCHECKED_CAST")
    private fun found(c: Map<String, Any?>) = (c["payments"] as? List<Map<String, Any?>>)?.firstOrNull { it["_probe"] == true }

    /** payDiscSettle: is tareekh (aur chhoot) par poora chukane ki rakam */
    class Settle(val settle: Double, val disc: Double)
    fun settle(l: Doc, day: LocalDate, disc: Int): Settle? {
        val c = LoanEngine.copy(l)
        val probe = payMap(payIso(l, day), 1e12, 0.0, disc)
        probe["discountDays"] = disc.toLong(); probe["_probe"] = true
        pays(c).add(probe)
        LoanEngine.recalc(c)
        val pp = found(c) ?: return null
        return Settle(r(n(pp["interestPaid"]) + n(pp["principalPaid"])), n(pp["discountAmt"]))
    }

    /** fillSettleAmount: dikhaye baaki se zyada kabhi nahi */
    fun fillAmount(l: Doc, day: LocalDate, disc: Int): Double {
        val c = LoanEngine.copy(l); LoanEngine.recalc(c)
        val net = LoanEngine.net(c).net
        val s = try { settle(l, day, disc) } catch (_: Exception) { null }
        return if (disc > 0 && s != null) Math.min(s.settle, net) else if (s != null && s.settle >= 0 && s.settle < net) s.settle else net
    }

    /** processPayment ka test2: kitna lagega, kitna zyada, band hoga ya nahi */
    class Probe(val applied: Double, val extra: Double, val willClose: Boolean)
    fun probe(l: Doc, day: LocalDate, cash: Double, bank: Double, disc: Int): Probe {
        val c = LoanEngine.copy(l)
        val p = payMap(payIso(l, day), cash, bank, disc); p["_probe"] = true
        pays(c).add(p)
        LoanEngine.recalc(c)
        val pp = found(c) ?: p
        val applied = r(n(pp["interestPaid"]) + n(pp["principalPaid"]))
        return Probe(applied, r(cash + bank - applied), c["status"] == "closed" && l["status"] != "closed")
    }

    /** Salesman: is jama se loan band ho jaayega? (band karna sirf malik) */
    fun wouldClose(l: Doc, day: LocalDate, cash: Double): Boolean {
        val c = LoanEngine.copy(l)
        pays(c).add(payMap(payIso(l, day), cash, 0.0, 0))
        LoanEngine.recalc(c)
        return c["status"] == "closed"
    }

    /** extra ho to pehle cash se kaato, phir bank se (website jaisa) */
    fun cutExtra(cash: Double, bank: Double, extra: Double): Pair<Double, Double> {
        val cc = Math.min(cash, extra)
        return (cash - cc) to Math.max(0.0, bank - (extra - cc))
    }

    private suspend fun smWho(): Pair<String, String>? {
        if (!Repo.isSalesman) return null
        val email = Repo.user.value ?: return null
        val name = try {
            @Suppress("UNCHECKED_CAST")
            val list = (db.collection("settings").document("salesmen").bGet().get("value") as? List<Map<String, Any?>>) ?: emptyList()
            list.firstOrNull { (it["email"] as? String)?.lowercase() == email.lowercase() }?.get("name")?.toString()
        } catch (_: Exception) { null }
        return (name ?: "") to email
    }

    /** Lautata hai true = loan poora band. cash/bank yahan tak zyada-wala kaat kar aaye hon. */
    suspend fun pay(docId: String, day: LocalDate, cash: Double, bank: Double, disc: Int, relWt: Double, willClose: Boolean, lock: Writer.Lock?, oldBook: Boolean = false): Boolean = pakka { pay0(docId, day, cash, bank, disc, relWt, willClose, lock, oldBook) } // v116
    private suspend fun pay0(docId: String, day: LocalDate, cash: Double, bank: Double, disc: Int, relWt: Double, willClose: Boolean, lock: Writer.Lock?, oldBook: Boolean): Boolean {
        val ref = db.collection("loans").document(docId)
        val l = LoanEngine.copy(ref.bGet().data ?: throw IllegalStateException("Error: Loan record not found."))
        val start = Fmt.parse(l["date"])?.toLocalDate()
        if (start != null && day.isBefore(start)) throw IllegalStateException("Jama Date loan shuru hone ki date (${start.dayOfMonth}/${start.monthValue}/${start.year}) se pehle ki nahi ho sakti!")
        val iso = dayIso(day)
        val p = if (oldBook) OldBook.loanPay(payIso(l, day), cash + bank).also { if (disc > 0) it["discountDays"] = disc.toLong() } // v171: purani book, cashbook me nahi
            else payMap(payIso(l, day), cash, bank, if (Repo.isSalesman) 0 else disc)
        smWho()?.let { (nm, em) -> p["by"] = nm; p["byEmail"] = em }
        pays(l).add(p)
        LoanEngine.recalc(l)
        if (willClose && l["status"] == "closed" && relWt > 0) {
            l["releaseWt"] = LoanEngine.jn(Math.floor(relWt * 1000 + 0.5) / 1000); l["releaseWtAt"] = java.time.Instant.now().toString(); l["releaseWtKanta"] = false
        }
        l.remove("_docId")
        ref.bSet(l, SetOptions.merge())

        if (oldBook) return l["status"] == "closed"
        val no = if (truthy(l["loanNo"])) QuickDay.js(l["loanNo"]) else docId
        val show = day.atStartOfDay(ZoneId.of("UTC")).withZoneSameInstant(zone).toLocalDate().format(showFmt)
        val cfDate = lock?.let { it.target.atTime(0, 5).atZone(zone).toInstant().toString() } ?: iso
        for ((mode, amt) in listOf("Cash" to cash, "Bank" to bank)) if (amt > 0) {
            val id = newId()
            val cf = linkedMapOf<String, Any?>("date" to cfDate, "type" to "IN", "mode" to mode, "category" to "Loan Payment", "amount" to LoanEngine.jn(amt),
                "note" to "$mode Jama ($show) for Loan #$no", "customerId" to l["customerId"], "id" to id)
            smWho()?.let { (nm, em) -> cf["salesmanName"] = nm; cf["salesmanEmail"] = em }
            db.collection("cashflow").document(id).bSet(cf)
        }
        return l["status"] == "closed"
    }

    /** saveTopUp (loans.html): tareekh + mode */
    suspend fun topUp(docId: String, day: LocalDate, amt: Double, mode: String, lock: Writer.Lock?) = pakka { topUp0(docId, day, amt, mode, lock) } // v116
    private suspend fun topUp0(docId: String, day: LocalDate, amt: Double, mode: String, lock: Writer.Lock?) {
        if (amt <= 0) throw IllegalStateException("Enter Valid Top-Up Amount")
        val ref = db.collection("loans").document(docId)
        val l = LoanEngine.copy(ref.bGet().data ?: throw IllegalStateException("Loan not found in Database"))
        val iso = dayIso(day)
        val month = day.atStartOfDay(ZoneId.of("UTC")).withZoneSameInstant(zone).toLocalDate().format(showFmt)
        @Suppress("UNCHECKED_CAST")
        val tops = (l["topUps"] as? MutableList<Any?>) ?: ArrayList<Any?>().also { l["topUps"] = it }
        tops.add(linkedMapOf("date" to iso, "amount" to LoanEngine.jn(amt), "paidPrincipal" to 0L, "mode" to mode,
            "ledger" to mutableListOf(linkedMapOf("month" to month, "interestCharged" to LoanEngine.jn(r(amt * n(l["ratePercent"]) / 100)), "paidInterest" to 0L))))
        LoanEngine.recalc(l)
        l.remove("_docId")
        ref.bSet(l, SetOptions.merge())
        val no = if (truthy(l["loanNo"])) QuickDay.js(l["loanNo"]) else docId
        val id = newId()
        db.collection("cashflow").document(id).bSet(linkedMapOf("date" to (lock?.let { it.target.atTime(0, 5).atZone(zone).toInstant().toString() } ?: iso),
            "type" to "OUT", "mode" to mode, "category" to "Loan Top-Up", "amount" to LoanEngine.jn(amt), "note" to "Extra money given for Loan #$no",
            "customerId" to l["customerId"], "id" to id))
    }
}
