package com.bharti.pro.data

/** v114: Quick Book ke upar / neeche ke dabbe — quick.html checkLockedDayMismatch, bhavKataBanner, salesmanCashBox hubahu (sirf padhna) */
object QuickWarn {
    private fun pn(v: Any?) = QuickDay.pn(v)
    private fun rs(v: Double) = "₹" + QuickDay.fmtNum(Math.abs(v))

    /** Lock hue din ka snapshot aur abhi ki cashbook alag ho to line */
    @Suppress("UNCHECKED_CAST")
    fun lockedMismatch(cashflow: List<Doc>, history: Map<String, Any?>, opening: ShopOpening.O? = ShopOpening.cur): List<String> {
        fun snap(d: String) = if (QuickDay.isLocked(history, d)) (history[d] as? Map<String, Any?>)?.get("snapshot") as? Map<String, Any?> else null
        val snaps = history.keys.sorted().mapNotNull { d -> snap(d)?.let { d to it } }
        if (snaps.isEmpty()) return emptyList()
        class F(val d: String, val bank: Boolean, val isIn: Boolean, val amt: Double)
        val fl = cashflow.mapNotNull { c ->
            val mt = QuickCash.moneyType(c.str("mode")); val d = QuickDay.day(c["date"])
            if (mt == "none" || d.isEmpty()) return@mapNotNull null
            val raw = pn(c["amount"])
            F(d, mt == "bank", c.str("type") == "IN" && raw >= 0, Math.abs(raw))
        }
        val sums = HashMap<String, Double>()
        fl.forEach { f -> val k = f.d + (if (f.bank) "|Bank " else "|Cash ") + (if (f.isIn) "IN" else "OUT"); sums[k] = (sums[k] ?: 0.0) + f.amt }
        val out = ArrayList<String>()
        for ((d, s) in snaps) {
            val bits = listOf("Cash IN" to s["todayCashIn"], "Cash OUT" to s["todayCashOut"], "Bank IN" to s["todayBankIn"], "Bank OUT" to s["todayBankOut"]).mapNotNull { (k, v) ->
                val df = (sums["$d|$k"] ?: 0.0) - pn(v)
                if (Math.abs(df) > 0.5) "$k ${if (df > 0) "+" else "-"}${rs(df)}" else null
            }
            if (bits.isNotEmpty()) out += "${Fmt.date(d)}: ${bits.joinToString(", ")}"
        }
        for (i in 1 until snaps.size) {
            val (p, ps) = snaps[i - 1]; val (l, ls) = snaps[i]
            var ec = pn(ps["closingCash"]); var eb = pn(ps["closingBank"])
            fl.forEach { f -> if (f.d > p && f.d < l) { val a = if (f.isIn) f.amt else -f.amt; if (f.bank) eb += a else ec += a } }
            ShopOpening.forDay(l, p, opening)?.let { ec += it.cash; eb += it.bank } // v152 dukaan ka opening
            val dc = ec - pn(ls["openCash"]); val db = eb - pn(ls["openBank"])
            val bits = ArrayList<String>()
            if (Math.abs(dc) > 0.5) bits += "Cash ${if (dc > 0) "+" else "-"}${rs(dc)}"
            if (Math.abs(db) > 0.5) bits += "Bank ${if (db > 0) "+" else "-"}${rs(db)}"
            if (bits.isNotEmpty()) out += "${Fmt.date(p)} aur ${Fmt.date(l)} ke beech (lock ke baad entry, ${Fmt.date(l)} ka opening galat): ${bits.joinToString(", ")}"
        }
        return out
    }

    /** Us din ka bhav kata: sirf vyapari khaate me, Jama / Naame me nahi */
    fun bhavKata(purchases: List<Doc>, merchants: List<Doc>, day: String): List<String> =
        purchases.filter { QuickDay.day(it["date"]) == day && it.str("type") == "Rate Cut (Settlement)" && !it.str("category").contains("Jobwork") }.map { p ->
            val amt = Math.abs(pn(p["totalAmount"])); val fine = Math.abs(pn(p["totalFineWeight"]))
            val rate = if (fine > 0) Math.round(amt / fine).toDouble() else 0.0
            val nm = merchants.firstOrNull { it.str("id") == p.str("merchantId") }?.str("name") ?: "Merchant"
            val time = QuickKhaane.timeOf(p)
            "$nm: ${String.format(java.util.Locale.US, "%.3f", fine)} g × ${rs(rate)}/g = ${rs(amt)} (${if (p.str("cutMode") == "cash_to_gold") (if (p.str("metal") == "Silver") "Paisa → Chandi" else "Paisa → Sona") else "Sona → Paisa"}${if (time.isNotEmpty()) ", $time" else ""})"
        }

    class Sm(val name: String, var cash: Double, var other: Double, var n: Int)
    fun salesmen(cashflow: List<Doc>, day: String): List<Sm> {
        val m = LinkedHashMap<String, Sm>()
        cashflow.forEach { c ->
            val nm = c.str("salesmanName")
            if (nm.isEmpty() || c.str("type").uppercase() != "IN" || QuickDay.day(c["date"]) != day) return@forEach
            val s = m.getOrPut(nm) { Sm(nm, 0.0, 0.0, 0) }; val a = Math.abs(pn(c["amount"]))
            if (c.str("mode").lowercase() == "cash") s.cash += a else s.other += a
            s.n++
        }
        return m.values.toList()
    }

    class Jg(val liya: Boolean, val party: String, val no: String, val items: String, val wt: String, val days: Long)
    /** jangadOpenOnDate + renderJangad: us din ke ant me khule jangad, aur kul (humara bahar, unka paas) */
    fun jangad(list: List<Doc>, day: String): Triple<List<Jg>, String, String> {
        val op = list.filter { it.str("date").isNotEmpty() && it.str("date") <= day }.mapNotNull { j ->
            val its = j.list("items").filter { it.str("status") == "out" || (it.str("closedDate").isNotEmpty() && it.str("closedDate") > day) }
            if (its.isEmpty()) null else j to its
        }
        val rows = op.map { (j, its) ->
            val dn = try { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(j.str("date").take(10)), java.time.LocalDate.parse(day)).coerceAtLeast(0) } catch (_: Exception) { 0L }
            Jg(j.str("dir") == "liya", j.str("party"), j.str("no"), its.joinToString(", ") { it.str("name") + (if (it.str("barcode").isNotEmpty()) " " + it.str("barcode") else "") }, JangadWriter.wtTxt(its), dn)
        }
        return Triple(rows, JangadWriter.wtTxt(op.filter { it.first.str("dir") != "liya" }.flatMap { it.second }), JangadWriter.wtTxt(op.filter { it.first.str("dir") == "liya" }.flatMap { it.second }))
    }
}
