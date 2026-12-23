package com.bharti.pro.data

import java.time.LocalDateTime

/**
 * v136: ek grahak ki chalu girvi ka Jama-Nama khata (Girvi > grahak > Khata).
 * Hisaab LoanEngine.recalc se hi (Girvi page jaisa), yahan sirf lines banti hain. Har girvi me: Nama (mool + top-up + byaaj) − Jama = baaki.
 */
object LoanKhata {
    /** [months] mahine × [each]. chhoot = aakhri mahine me di hui din ki chhoot */
    class Byaaj(val months: Int, val each: Double, val discDays: Int, val discAmt: Double) { val total get() = months * each }
    class Diya(val amount: Double, val date: String, val byaaj: List<Byaaj>)
    class Jama(val amount: Double, val date: String, val mode: String, val toInt: Double, val toPrin: Double)
    class Row(
        val docId: String, val no: String, val item: String, val weight: Double, val rate: String, val overdue: Boolean,
        val main: Diya, val tops: List<Diya>, val jama: List<Jama>,
        /** off (band) girvi: band hone ki date; date na mile to "" ; chalu girvi: null */
        val offDate: String? = null,
    ) {
        val mool = main.amount + tops.sumOf { it.amount }
        val byaaj = (listOf(main) + tops).sumOf { d -> d.byaaj.sumOf { it.total } }
        val jamaTotal = jama.sumOf { it.amount }
        val baaki = Math.max(0.0, Math.round(mool + byaaj - jamaTotal).toDouble())
    }
    /** [rows] chalu, [off] band. Neeche ke saare total sirf chalu ke. */
    class Out(val rows: List<Row>, val off: List<Row>) {
        val offIds = off.map { it.docId }.toSet()
        val weight = rows.sumOf { it.weight }; val mool = rows.sumOf { it.mool }; val byaaj = rows.sumOf { it.byaaj }
        val jama = rows.sumOf { it.jamaTotal }; val baaki = rows.sumOf { it.baaki }
    }

    /** Ek jaise byaaj wale lagataar mahine ek line me */
    private fun byaaj(ledger: List<Doc>): List<Byaaj> {
        val out = ArrayList<Byaaj>()
        for (r in ledger) {
            val v = r.num("interestCharged"); val dd = r.num("discDays").toInt(); val da = r.num("discAmt")
            if (v == 0.0 && da == 0.0) continue
            val p = out.lastOrNull()
            if (p != null && p.each == v && p.discAmt == 0.0 && da == 0.0) out[out.size - 1] = Byaaj(p.months + 1, v, 0, 0.0)
            else out.add(Byaaj(1, v, dd, da))
        }
        return out
    }

    private fun List<Doc>.dateWise() = sortedBy { Fmt.parse(it["date"]) ?: LocalDateTime.MAX }

    /** v138: bahi jaisa order: purani girvi upar, nayi niche; same din ho to chhota number pehle */
    fun build(loans: List<Doc>, now: LocalDateTime = LocalDateTime.now()): Out {
        val rows = ArrayList<Row>(); val off = ArrayList<Row>()
        for (l in loans.sortedWith(compareBy({ Fmt.parse(it["date"])?.toLocalDate() ?: java.time.LocalDate.MAX }, { it.num("loanNo") }))) {
            // Band girvi: jaisi band hui thi waisi hi (dobara hisaab nahi)
            val c: Doc = if (l["status"] != "active") l else LoanEngine.copy(l).also { LoanEngine.recalc(it, now) }
            val isOff = c["status"] != "active"
            val rt = l.num("ratePercent")
            (if (isOff) off else rows).add(Row(
                l.str("_docId"), l.str("loanNo").ifBlank { l.str("id").takeLast(4) }, l.str("description").ifBlank { "Gahna" }, l.num("weight"),
                if (rt % 1.0 == 0.0) rt.toLong().toString() else rt.toString(),
                !isOff && Fmt.parse(l["dueDate"])?.isBefore(now) == true,
                Diya(c.num("amount"), Fmt.date(c["date"]), byaaj(c.list("ledger"))),
                c.list("topUps").dateWise().map { Diya(it.num("amount"), Fmt.date(it["date"]), byaaj(it.list("ledger"))) },
                c.list("payments").dateWise().map { Jama(it.num("totalAmount"), Fmt.date(it["date"]), LoanEngine.payMode(it), it.num("interestPaid"), it.num("principalPaid")) },
                if (!isOff) null else (Fmt.parse(c["closeDate"]) ?: c.list("payments").lastOrNull()?.let { Fmt.parse(it["date"]) })?.let { Fmt.date(it) } ?: "",
            ))
        }
        return Out(rows, off)
    }
}
