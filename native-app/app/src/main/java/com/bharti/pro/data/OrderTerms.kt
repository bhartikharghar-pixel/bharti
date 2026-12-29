package com.bharti.pro.data

/**
 * v185 (malik ki haan 30 Dec): order receipt ke doosre panne ke niyam + cancel charge %. Website order-terms.js hubahu (dono saath badlo).
 * settings/bill_print_format ke common me orderTcList, orderCancelPct, orderTcPage. {pct} ki jagah charge % aata hai.
 */
object OrderTerms {
    val LIST = listOf(
        "The gold/silver rate is fixed only if this receipt says \"Fix\". Otherwise, the rate on the day of delivery will apply.",
        "Jewellery is handmade, so the final weight may vary slightly. The final bill will be based on the actual weight.",
        "Making charges, stone charges and GST are extra.",
        "The delivery date is approximate. The customer will be informed of any delay.",
        "Old gold/silver may be melted for testing. Once melted, the original item cannot be returned; only its value will be given.",
        "Old gold/silver is valued on its tested purity and net weight, after deducting stones, wax and dirt.",
        "If the customer cancels the order, a cancellation charge of {pct}% of the total order value will apply.",
        "On cancellation, old gold/silver will be valued at the rate on the order date or the cancellation date, whichever is lower.",
        "Changes in design or size after booking may cost extra and take more time.",
        "Customer's own stones are set with full care, but may break or chip during the work.",
        "Please check the weight, design and hallmark (HUID) at delivery, and bring this receipt.",
        "Ready items must be collected within 15 days of being informed, with full payment. After 15 days, the fixed rate and the order will both stand cancelled, and clauses 7 and 8 will apply.",
    )

    class T(val list: List<String>, val pct: Double, val page: Boolean) {
        val show get() = page && list.isNotEmpty()
        val pctText get() = if (pct % 1.0 == 0.0) pct.toLong().toString() else pct.toString()
        /** Order ki poori rakam par cancel charge */
        fun charge(o: Doc): Double = Math.round(value(o) * pct / 100).toDouble()
    }
    fun value(o: Doc): Double = Math.round(QuickDay.pf(o["grandTotal"]).takeIf { it != 0.0 } ?: QuickDay.pf(o["estAmount"])).toDouble()

    fun of(common: Map<*, *>?): T {
        val l = (common?.get("orderTcList") as? List<*>)?.map { it?.toString() ?: "" }?.filter { it.isNotBlank() } ?: LIST
        val raw = common?.get("orderCancelPct")
        val p = if (raw == null || raw.toString().isBlank()) 10.0 else QuickDay.pf(raw)
        return T(l, if (p in 0.0..100.0) p else 10.0, common?.get("orderTcPage") != false)
    }
    suspend fun load(): T = of(BillFormat.load()["common"] as? Map<*, *>)

    private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun pageHtml(t: T, no: String): String {
        if (!t.show) return ""
        val m = "#6c1122"
        return "<div style=\"page-break-before:always; break-before:page; max-width:720px; margin:0 auto; border:2px solid $m; padding:18px 22px; box-sizing:border-box; font-family:Arial, sans-serif; color:#000;\">" +
            "<div style=\"text-align:center; color:$m; font-weight:800; font-size:17px; letter-spacing:1px; border-bottom:2px solid $m; padding-bottom:8px;\">ORDER TERMS &amp; CONDITIONS</div>" +
            "<div style=\"font-size:11.5px; margin:8px 0; text-align:right;\"><b>Order No:</b> ${esc(no)}</div><ol style=\"margin:0; padding-left:22px; font-size:13px; line-height:1.55;\">" +
            t.list.joinToString("") { "<li style=\"margin-bottom:9px; padding-left:4px;\">${esc(it.replace("{pct}", t.pctText))}</li>" } + "</ol></div>"
    }
}
