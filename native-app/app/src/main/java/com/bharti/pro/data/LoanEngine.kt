package com.bharti.pro.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * loan-engine.js (recalculateLoanLedger / checkAndMarkClosed / loanNetPayable) ka HUBAHU Kotlin roop.
 * Loan ka Firestore map hi badalta hai, taaki website aur app ka likha loan ek jaisa rahe.
 * JS ke Date niyam bhi wahi: setMonth() mahina aage badhne par din "overflow" karta hai.
 */
@Suppress("UNCHECKED_CAST")
object LoanEngine {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val isoFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
    private val monFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))

    fun iso(t: LocalDateTime): String = isoFmt.format(t.atZone(zone).toInstant())
    fun isoNow(): String = isoFmt.format(Instant.now())
    private fun mStr(t: LocalDateTime) = t.format(monFmt)

    /** JS: new Date(x).setMonth(getMonth()+n) - din overflow ke saath */
    fun jsAddMonths(t: LocalDateTime, n: Int): LocalDateTime {
        val base = t.toLocalDate().withDayOfMonth(1).plusMonths(n.toLong())
        return LocalDateTime.of(base.plusDays((t.dayOfMonth - 1).toLong()), t.toLocalTime())
    }

    private fun jsRound(v: Double): Double = floor(v + 0.5)

    /** JS number jaisa Firestore me: poora ho to Long */
    fun jn(v: Double): Any = if (v % 1.0 == 0.0 && abs(v) < 9e15) v.toLong() else v

    private fun n(v: Any?): Double = anyNum(v)
    private fun lst(m: MutableMap<String, Any?>, k: String): MutableList<MutableMap<String, Any?>> {
        val cur = m[k] as? List<*>
        val out = cur?.mapNotNull { (it as? Map<String, Any?>)?.let { x -> LinkedHashMap(x) as MutableMap<String, Any?> } }?.toMutableList() ?: ArrayList()
        m[k] = out
        return out
    }
    private fun date(v: Any?): LocalDateTime = Fmt.parse(v) ?: LocalDateTime.now()

    private fun months(from: LocalDateTime, now: LocalDateTime): Int {
        var e = (now.year - from.year) * 12 + (now.monthValue - from.monthValue)
        if (now.dayOfMonth < from.dayOfMonth) e--
        return max(0, e)
    }

    /** Deep copy jisme sab list/map badle ja sakein */
    fun copy(l: Doc): MutableMap<String, Any?> {
        fun deep(v: Any?): Any? = when (v) {
            is Map<*, *> -> LinkedHashMap<String, Any?>().apply { v.forEach { (k, x) -> put(k.toString(), deep(x)) } }
            is List<*> -> v.map { deep(it) }.toMutableList()
            else -> v
        }
        return deep(l) as MutableMap<String, Any?>
    }

    fun recalc(l: MutableMap<String, Any?>, nowT: LocalDateTime = LocalDateTime.now()) {
        val start = date(l["date"])
        val amount = n(l["amount"]); val rate = n(l["ratePercent"])
        val totalMain = months(start, nowT) + 1
        val ledger = ArrayList<MutableMap<String, Any?>>()
        ledger.add(linkedMapOf("month" to mStr(start), "cycleDate" to iso(start), "openPrincipal" to jn(amount),
            "interestCharged" to jn(jsRound(amount * rate / 100)), "paidInterest" to 0L, "paidPrincipal" to 0L,
            "closingPrincipal" to jn(amount), "status" to "active"))
        l["ledger"] = ledger

        val tops = lst(l, "topUps")
        data class TM(val idx: Int, val tStart: LocalDateTime, val total: Int)
        val meta = ArrayList<TM>()
        tops.forEachIndexed { i, t ->
            t["paidPrincipal"] = 0L; t["ledger"] = ArrayList<MutableMap<String, Any?>>()
            val ts = date(t["date"]); meta.add(TM(i, ts, months(ts, nowT) + 1))
        }

        data class Ev(val type: Int, val at: LocalDateTime, val idx: Int)
        val evs = ArrayList<Ev>()
        for (i in 1 until totalMain) evs.add(Ev(1, jsAddMonths(start, i), i))
        meta.forEach { tm -> for (i in 0 until tm.total) evs.add(Ev(2, jsAddMonths(tm.tStart, i), tm.idx)) }
        val pays = lst(l, "payments")
        val sorted = pays.sortedBy { date(it["date"]).atZone(zone).toInstant().toEpochMilli() }.toMutableList()
        pays.clear(); pays.addAll(sorted)
        pays.forEachIndexed { i, p -> evs.add(Ev(3, date(p["date"]), i)) }
        evs.sortWith(compareBy<Ev>({ it.at.atZone(zone).toInstant().toEpochMilli() }, { it.type }))

        fun tLedger(t: MutableMap<String, Any?>) = t["ledger"] as MutableList<MutableMap<String, Any?>>

        for (ev in evs) {
            val curMainP = n(ledger.last()["closingPrincipal"])
            var curTopP = 0.0
            tops.forEach { t -> if (tLedger(t).isNotEmpty()) curTopP += max(0.0, n(t["amount"]) - n(t["paidPrincipal"])) }
            var unpaid = ledger.sumOf { n(it["interestCharged"]) - n(it["paidInterest"]) }
            tops.forEach { t -> unpaid += tLedger(t).sumOf { n(it["interestCharged"]) - n(it["paidInterest"]) } }
            val settled = pays.isNotEmpty() && curMainP <= 0 && curTopP <= 0 && unpaid <= 0

            when (ev.type) {
                1 -> {
                    if (settled || curMainP <= 0) continue
                    ledger.add(linkedMapOf("month" to mStr(ev.at), "cycleDate" to iso(ev.at), "openPrincipal" to jn(curMainP),
                        "interestCharged" to jn(jsRound(curMainP * rate / 100)), "paidInterest" to 0L, "paidPrincipal" to 0L,
                        "closingPrincipal" to jn(curMainP), "status" to "active"))
                }
                2 -> {
                    val t = tops[ev.idx]
                    val cur = max(0.0, n(t["amount"]) - n(t["paidPrincipal"]))
                    if (cur <= 0) continue
                    tLedger(t).add(linkedMapOf("month" to mStr(ev.at), "cycleDate" to iso(ev.at),
                        "interestCharged" to jn(jsRound(cur * rate / 100)), "paidInterest" to 0L))
                }
                3 -> {
                    val p = pays[ev.idx]
                    val disc = n(p["discountDays"]).toInt()
                    var discAmt = 0.0
                    if (disc > 0) {
                        val pd = date(p["date"]).toLocalDate()
                        fun adj(row: MutableMap<String, Any?>?) {
                            if (row == null || row["cycleDate"] == null) return
                            val cd = Fmt.parse(row["cycleDate"])?.toLocalDate() ?: return
                            val days = java.time.temporal.ChronoUnit.DAYS.between(cd, pd)
                            if (days < 0) return
                            val left = days - disc
                            val f = if (left <= 0) 0.0 else if (left <= 15) 0.5 else 1.0
                            val old = n(row["interestCharged"])
                            val nv = max(n(row["paidInterest"]), jsRound(old * f))
                            if (nv < old) { row["interestCharged"] = jn(nv); row["discAmt"] = jn(n(row["discAmt"]) + old - nv); row["discDays"] = disc.toLong(); discAmt += old - nv }
                        }
                        adj(ledger.lastOrNull()); tops.forEach { t -> tLedger(t).lastOrNull()?.let { adj(it) } }
                    }
                    p["discountAmt"] = jn(discAmt)
                    var rem = n(p["totalAmount"]); var intP = 0.0; var prinP = 0.0
                    for (r in ledger) { val u = n(r["interestCharged"]) - n(r["paidInterest"]); if (u > 0 && rem > 0) { val x = min(rem, u); r["paidInterest"] = jn(n(r["paidInterest"]) + x); rem -= x; intP += x } }
                    if (rem > 0) for (t in tops) for (r in tLedger(t)) { val u = n(r["interestCharged"]) - n(r["paidInterest"]); if (u > 0 && rem > 0) { val x = min(rem, u); r["paidInterest"] = jn(n(r["paidInterest"]) + x); rem -= x; intP += x } }
                    val last = ledger.last()
                    if (rem > 0 && n(last["closingPrincipal"]) > 0) {
                        val x = min(rem, n(last["closingPrincipal"]))
                        last["paidPrincipal"] = jn(n(last["paidPrincipal"]) + x); last["closingPrincipal"] = jn(n(last["closingPrincipal"]) - x); rem -= x; prinP += x
                    }
                    if (rem > 0) for (t in tops) { val u = n(t["amount"]) - n(t["paidPrincipal"]); if (u > 0 && rem > 0) { val x = min(rem, u); t["paidPrincipal"] = jn(n(t["paidPrincipal"]) + x); rem -= x; prinP += x } }
                    p["interestPaid"] = jn(intP); p["principalPaid"] = jn(prinP)
                }
            }
        }
        l["status"] = "active"
        markClosed(l)
    }

    private fun markClosed(l: MutableMap<String, Any?>): Boolean {
        val pays = (l["payments"] as? List<Map<String, Any?>>) ?: return false
        if (pays.isEmpty()) return false
        val ledger = (l["ledger"] as? List<MutableMap<String, Any?>>) ?: emptyList()
        val tops = (l["topUps"] as? List<Map<String, Any?>>) ?: emptyList()
        var udhar = n(l["amount"]) + ledger.sumOf { n(it["interestCharged"]) }
        tops.forEach { t -> udhar += n(t["amount"]) + ((t["ledger"] as? List<Map<String, Any?>>) ?: emptyList()).sumOf { n(it["interestCharged"]) } }
        val jama = pays.sumOf { n(it["totalAmount"]) }
        val net = udhar - jama
        val remMain = if (ledger.isNotEmpty()) n(ledger.last()["closingPrincipal"]) else n(l["amount"])
        val remTop = tops.sumOf { max(0.0, n(it["amount"]) - n(it["paidPrincipal"])) }
        var remInt = ledger.sumOf { n(it["interestCharged"]) - n(it["paidInterest"]) }
        tops.forEach { t -> remInt += ((t["ledger"] as? List<Map<String, Any?>>) ?: emptyList()).sumOf { n(it["interestCharged"]) - n(it["paidInterest"]) } }
        if (net <= 0 || (remMain <= 0 && remTop <= 0 && remInt <= 0)) {
            if (l["status"] != "closed") {
                l["status"] = "closed"
                if (l["closeDate"] == null || l["closeDate"] == "") l["closeDate"] = pays.last()["date"] ?: isoNow()
                if (ledger.isNotEmpty()) ledger.last()["closingPrincipal"] = 0L
                return true
            }
        }
        return false
    }

    /** Girvi detail me jama kaise aaya: Cash / Bank / dono (loans.html openLedger jaisa). Jama me "mode" nahi hota, cashAmount + bankAmount hote hain. */
    fun payMode(p: Doc): String {
        val c = n(p["cashAmount"]); val b = n(p["bankAmount"])
        return when {
            c > 0 && b > 0 -> "Cash ${Fmt.rs(c)} + Bank ${Fmt.rs(b)}"
            b > 0 -> "Bank"
            c > 0 -> "Cash"
            else -> p.str("mode").ifBlank { "Cash" }
        }
    }

    data class Net(val net: Double, val interest: Double)
    fun net(l: Map<String, Any?>): Net {
        val ledger = (l["ledger"] as? List<Map<String, Any?>>) ?: emptyList()
        val tops = (l["topUps"] as? List<Map<String, Any?>>) ?: emptyList()
        var udhar = n(l["amount"]) + ledger.sumOf { n(it["interestCharged"]) }
        tops.forEach { t -> udhar += n(t["amount"]) + ((t["ledger"] as? List<Map<String, Any?>>) ?: emptyList()).sumOf { n(it["interestCharged"]) } }
        val jama = ((l["payments"] as? List<Map<String, Any?>>) ?: emptyList()).sumOf { n(it["totalAmount"]) }
        var remInt = ledger.sumOf { n(it["interestCharged"]) - n(it["paidInterest"]) }
        tops.forEach { t -> remInt += ((t["ledger"] as? List<Map<String, Any?>>) ?: emptyList()).sumOf { n(it["interestCharged"]) - n(it["paidInterest"]) } }
        return Net(jsRound(udhar - jama), jsRound(max(0.0, remInt)))
    }

}
