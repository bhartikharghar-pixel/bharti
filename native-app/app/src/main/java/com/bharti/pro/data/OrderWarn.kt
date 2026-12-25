package com.bharti.pro.data

/** v159: order item ki galat entry par sawaal (website orders.html orderItemWarn hubahu). Sirf poochta hai, rokta nahi. */
object OrderWarn {
    private val NAAM = Regex("(?:^|[^\\d.])(9|14|18|20|21|22|23|24)\\s*(?:k|kt|carat|karat|caret|कैरेट)(?![a-z])", RegexOption.IGNORE_CASE)
    private val PURITY = Regex("^\\s*(\\d{1,2})\\s*k", RegexOption.IGNORE_CASE)

    /** Making: sona 30% / chandi 60% se zyada. Purity: naam me "18 carat" par chuni 22K. */
    fun check(desc: String, purity: String, silver: Boolean, goldVal: Double, mk: Double, mkType: String, mkVal: Double): List<String> {
        val w = ArrayList<String>()
        val pct = if (goldVal > 0) mk / goldVal * 100 else if (mkType == "pct") mkVal else 0.0
        if (pct > (if (silver) 60 else 30) + 0.001) w.add("Making ${OrderWriter.jsNum(Math.round(pct * 10) / 10.0)}% hai (${Fmt.rs(mk)}). Sahi hai?")
        if (!silver) {
            val d = NAAM.find(desc)?.groupValues?.get(1); val p = PURITY.find(purity)?.groupValues?.get(1)
            if (d != null && p != null && d != p) w.add("Naam me $d carat likha hai, par purity $purity chuni hai. Sahi hai?")
        }
        return w
    }
}
