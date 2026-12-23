package com.bharti.pro.data

import com.bharti.pro.data.MerchantStatement.Tx

/**
 * v139: vyapari ka bahi jaisa Jama | Nama khata (Poora khaata > Khata). Hisaab MerchantStatement.build ka hi, yahan sirf do khaane bante hain.
 * Dono khaane date wise: purani upar. Hisab Clear se pehle ki entry [Out.old] me (total me nahi judti).
 */
object MerchantKhata {
    /** Ek khaane ki ek entry; wajan / rakam hamesha + me */
    class Ent(val t: Tx, val gold: Double, val silver: Double, val cash: Double) {
        val small: String get() = when {
            t.isRateCut -> "Bhav kata" + (if (t.rcRate > 0) " @ ₹" + MerchantStatement.inr(t.rcRate) + (if (t.rcBasis.isNotEmpty()) " (${t.rcBasis})" else "") else "")
            else -> t.desc.replace(Regex(" ?\\(Total Bill: ₹[^)]*\\)"), "").ifBlank { t.type }
        }
    }
    /** [clear] = is hisse ke baad hisaab saaf hone ki date (ms); chalu hisse me null */
    class Part(val jama: List<Ent>, val nama: List<Ent>, val clear: Long?) { val lines get() = Math.max(jama.size, nama.size) }
    class Sum(val gold: Double, val silver: Double, val cash: Double)
    class Out(val now: Part, val old: List<Part>, val open: Sum, val jama: Sum, val nama: Sum, val baaki: Sum, val showG: Boolean, val showS: Boolean) {
        val oldCount = old.sumOf { p -> (p.jama + p.nama).map { it.t }.distinct().size }
    }

    private fun part(txs: List<Tx>, clear: Long?): Part {
        val j = ArrayList<Ent>(); val n = ArrayList<Ent>()
        for (t in txs) {
            val a = Ent(t, Math.max(0.0, t.gold), Math.max(0.0, t.silver), Math.max(0.0, t.cash))
            val b = Ent(t, Math.max(0.0, -t.gold), Math.max(0.0, -t.silver), Math.max(0.0, -t.cash))
            fun has(e: Ent) = e.gold >= 0.0005 || e.silver >= 0.0005 || e.cash >= 0.5
            if (has(a)) j.add(a)
            // purity baaki wala maal (abhi balance me nahi) = diya hua, isliye Nama me
            if (has(b) || t.pendingGross > 0) n.add(b) else if (!has(a)) j.add(a) // bina rakam ki entry bhi chhupe nahi
        }
        return Part(j, n, clear)
    }
    private fun sum(l: List<Ent>) = Sum(l.sumOf { it.gold }, l.sumOf { it.silver }, l.sumOf { it.cash })

    fun build(r: MerchantStatement.Report): Out {
        val old = ArrayList<Part>(); var cur = ArrayList<Tx>()
        for (t in r.txs) if (t.isClear) { old.add(part(cur, t.date)); cur = ArrayList() } else cur.add(t)
        val now = part(cur, null)
        val last = cur.lastOrNull()
        return Out(now, old, Sum(r.openG, r.openS, r.openC), sum(now.jama), sum(now.nama),
            if (last == null) Sum(r.openG, r.openS, r.openC) else Sum(last.runGold, last.runSilver, last.runCash),
            r.category != "Silver" || r.txs.any { it.gold != 0.0 }, r.category != "Gold" || r.txs.any { it.silver != 0.0 })
    }
}
