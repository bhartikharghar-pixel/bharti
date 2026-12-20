package com.bharti.pro.data

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

fun LocalDateTime.k(): Long = toEpochSecond(java.time.ZoneOffset.UTC)

// ======================= ROKAD / PASSBOOK (index.html updateUI jaisa) =======================

data class Tx(
    val doc: Doc,
    val at: LocalDateTime?,
    val dayKey: String,
    val isIn: Boolean,
    val amount: Double,
    val isCash: Boolean,
    val category: String,
    val title: String,
    val mode: String,
    val cashBal: Double,
    val bankBal: Double,
)

data class DayBook(
    val day: String,
    val openCash: Double, val openBank: Double,
    val closeCash: Double, val closeBank: Double,
    val txs: List<Tx>,
) {
    val totalIn get() = txs.filter { it.isIn && !it.isContra }.sumOf { it.amount }
    val totalOut get() = txs.filter { !it.isIn && !it.isContra }.sumOf { it.amount }
}

val Tx.isContra get() = category == "Contra (Transfer)"

data class Cashbook(
    val cash: Double, val bank: Double,
    val todayIn: Double, val todayOut: Double,
    val days: Map<String, DayBook>,
) {
    val total get() = cash + bank
    fun dayOf(d: LocalDate): DayBook {
        val k = d.toString()
        days[k]?.let { return it }
        val prior = days.keys.filter { it < k }.maxOrNull()?.let { days[it] }
        val c = prior?.closeCash ?: 0.0; val b = prior?.closeBank ?: 0.0
        return DayBook(k, c, b, c, b, emptyList())
    }
}

object Calc {
    private fun isBankMode(m: String): Boolean {
        val s = m.lowercase()
        return s.contains("upi") || s.contains("bank") || s.contains("card") || s.contains("online") || s.contains("cheque")
    }

    fun cashbook(cashflow: List<Doc>): Cashbook {
        val rows = cashflow.filter {
            val m = it.str("mode").lowercase()
            !m.contains("system") && !m.contains("metal") && it.num("amount") > 0
        }.map { it to Fmt.parse(it["date"]) }
            .sortedBy { it.second?.k() ?: Long.MIN_VALUE }

        var cash = 0.0; var bank = 0.0; var tIn = 0.0; var tOut = 0.0
        val today = LocalDate.now().toString()
        val days = LinkedHashMap<String, MutableList<Tx>>()
        val open = HashMap<String, Pair<Double, Double>>()
        val close = HashMap<String, Pair<Double, Double>>()

        for ((d, at) in rows) {
            var amt = d.num("amount")
            var type = d.str("type").ifEmpty { "OUT" }.uppercase()
            if (amt < 0 && type == "IN") { type = "OUT"; amt = abs(amt) }
            val isCash = !isBankMode(d.str("mode"))
            val cat = d.str("category").ifEmpty { "Other" }
            val key = at?.toLocalDate()?.toString() ?: d.str("date").take(10)
            if (!open.containsKey(key)) open[key] = cash to bank
            val inn = type == "IN"
            if (inn) { if (isCash) cash += amt else bank += amt } else { if (isCash) cash -= amt else bank -= amt }
            if (key == today && cat != "Contra (Transfer)") { if (inn) tIn += amt else tOut += amt }
            val title = d.str("note").ifBlank { d.str("partyName") }.ifBlank { cat }
            days.getOrPut(key) { ArrayList() }.add(
                Tx(d, at, key, inn, amt, isCash, cat, title, d.str("mode").ifEmpty { "Cash" }, cash, bank)
            )
            close[key] = cash to bank
        }
        val books = days.mapValues { (k, list) ->
            val o = open[k]!!; val c = close[k]!!
            DayBook(k, o.first, o.second, c.first, c.second, list)
        }
        return Cashbook(cash, bank, tIn, tOut, books)
    }

    // ======================= RATES =======================
    data class Rates(val r24: Double, val r22: Double, val r18: Double, val silver: Double) {
        val any get() = r24 > 0 || r22 > 0 || silver > 0
    }

    @Suppress("UNCHECKED_CAST")
    fun rates(v: Any?): Rates {
        val m = v as? Map<String, Any?> ?: return Rates(0.0, 0.0, 0.0, 0.0)
        val r22 = anyNum(m["rate22k"])
        val r18 = anyNum(m["rate18k"]).let { if (it > 0) it else if (r22 > 0) (r22 * 0.82).roundToLong().toDouble() else 0.0 }
        return Rates(anyNum(m["rate24k"]), r22, r18, anyNum(m["rateSilver"]))
    }

    // ======================= GIRVI (loan-engine.js se hubahu) =======================
    data class LedgerRow(
        val month: String, val cycleDate: LocalDateTime,
        var openPrincipal: Double, var interestCharged: Double,
        var paidInterest: Double = 0.0, var paidPrincipal: Double = 0.0, var closingPrincipal: Double,
    )

    class TopUp(val amount: Double, val date: LocalDateTime, var paidPrincipal: Double = 0.0, val ledger: MutableList<LedgerRow> = ArrayList())

    data class LoanState(
        val principalLeft: Double,  // mool baaki (top-up sahit)
        val interestDue: Double,    // byaaj baaki
        val net: Double,            // kul lena hai
        val totalPaid: Double,
        val months: Int,
        val ledger: List<LedgerRow>,
        val closed: Boolean,
    )

    private fun monthsBetween(a: LocalDateTime, b: LocalDateTime): Int {
        var m = (b.year - a.year) * 12 + (b.monthValue - a.monthValue)
        if (b.dayOfMonth < a.dayOfMonth) m--
        return max(0, m)
    }

    fun loan(l: Doc, now: LocalDateTime = LocalDateTime.now()): LoanState {
        val amount = l.num("amount")
        val rate = l.num("ratePercent")
        val start = Fmt.parse(l["date"]) ?: now
        val stored = l.str("status")
        val payments = l.list("payments").map { it to (Fmt.parse(it["date"]) ?: now) }.sortedBy { it.second.k() }
        val totalPaid = payments.sumOf { it.first.num("totalAmount") }

        val ledger = ArrayList<LedgerRow>()
        ledger.add(LedgerRow(Fmt.date(start), start, amount, Math.round(amount * rate / 100).toDouble(), closingPrincipal = amount))
        val tops = l.list("topUps").map { TopUp(it.num("amount"), Fmt.parse(it["date"]) ?: now) }

        // Ghatnayein: mahine, top-up ke mahine, jama
        data class Ev(val type: Int, val at: LocalDateTime, val idx: Int, val p: Doc? = null)
        val evs = ArrayList<Ev>()
        val mainMonths = monthsBetween(start, now) + 1
        for (i in 1 until mainMonths) evs.add(Ev(1, start.plusMonths(i.toLong()), i))
        tops.forEachIndexed { ti, t -> val n = monthsBetween(t.date, now) + 1; for (i in 0 until n) evs.add(Ev(2, t.date.plusMonths(i.toLong()), ti)) }
        payments.forEach { (p, at) -> evs.add(Ev(3, at, 0, p)) }
        evs.sortWith(compareBy<Ev>({ it.at.k() }, { it.type }))

        fun unpaidInt(): Double = ledger.sumOf { it.interestCharged - it.paidInterest } +
            tops.sumOf { t -> t.ledger.sumOf { it.interestCharged - it.paidInterest } }

        for (ev in evs) {
            val curMain = ledger.last().closingPrincipal
            val curTop = tops.filter { it.ledger.isNotEmpty() }.sumOf { max(0.0, it.amount - it.paidPrincipal) }
            val settled = payments.isNotEmpty() && curMain <= 0 && curTop <= 0 && unpaidInt() <= 0
            when (ev.type) {
                1 -> {
                    if (settled || curMain <= 0) continue
                    ledger.add(LedgerRow(Fmt.date(ev.at), ev.at, curMain, Math.round(curMain * rate / 100).toDouble(), closingPrincipal = curMain))
                }
                2 -> {
                    val t = tops[ev.idx]; val p = max(0.0, t.amount - t.paidPrincipal)
                    if (p <= 0) continue
                    t.ledger.add(LedgerRow(Fmt.date(ev.at), ev.at, p, Math.round(p * rate / 100).toDouble(), closingPrincipal = p))
                }
                3 -> {
                    val p = ev.p!!
                    val disc = p.num("discountDays").toInt()
                    if (disc > 0) {
                        val pd = ev.at.toLocalDate()
                        fun adj(r: LedgerRow?) {
                            if (r == null) return
                            val days = java.time.temporal.ChronoUnit.DAYS.between(r.cycleDate.toLocalDate(), pd)
                            if (days < 0) return
                            val left = days - disc
                            val f = if (left <= 0) 0.0 else if (left <= 15) 0.5 else 1.0
                            val nv = max(r.paidInterest, Math.round(r.interestCharged * f).toDouble())
                            if (nv < r.interestCharged) r.interestCharged = nv
                        }
                        adj(ledger.lastOrNull()); tops.forEach { adj(it.ledger.lastOrNull()) }
                    }
                    var rem = p.num("totalAmount")
                    for (r in ledger) { val u = r.interestCharged - r.paidInterest; if (u > 0 && rem > 0) { val x = min(rem, u); r.paidInterest += x; rem -= x } }
                    for (t in tops) for (r in t.ledger) { val u = r.interestCharged - r.paidInterest; if (u > 0 && rem > 0) { val x = min(rem, u); r.paidInterest += x; rem -= x } }
                    val last = ledger.last()
                    if (rem > 0 && last.closingPrincipal > 0) { val x = min(rem, last.closingPrincipal); last.paidPrincipal += x; last.closingPrincipal -= x; rem -= x }
                    for (t in tops) { val u = t.amount - t.paidPrincipal; if (u > 0 && rem > 0) { val x = min(rem, u); t.paidPrincipal += x; rem -= x } }
                }
            }
        }

        val totalUdhar = amount + ledger.sumOf { it.interestCharged } + tops.sumOf { it.amount + it.ledger.sumOf { r -> r.interestCharged } }
        val net = Math.round(totalUdhar - totalPaid).toDouble()
        val remMain = ledger.last().closingPrincipal
        val remTop = tops.sumOf { max(0.0, it.amount - it.paidPrincipal) }
        val remInt = max(0.0, unpaidInt())
        val closed = stored == "closed" || (payments.isNotEmpty() && (net <= 0 || (remMain <= 0 && remTop <= 0 && remInt <= 0)))
        return LoanState(remMain + remTop, Math.round(remInt).toDouble(), max(0.0, net), totalPaid, ledger.size, ledger, closed)
    }

    // ======================= STOCK =======================
    fun inStock(i: Doc): Boolean = i.str("status").ifEmpty { "stock" } == "stock"
    fun isSilver(i: Doc): Boolean {
        val m = i.str("metal").lowercase(); val p = i.str("purity").lowercase()
        return m.contains("silver") || m.contains("chandi") || p.contains("silver") || p.startsWith("s") && p.length <= 4 && p.any { it.isDigit() }
    }
    fun itemWt(i: Doc): Double = i.num("netWt").let { if (it > 0) it else i.num("grossWt") }
}
