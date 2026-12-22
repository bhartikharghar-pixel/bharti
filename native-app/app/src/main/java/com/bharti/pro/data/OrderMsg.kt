package com.bharti.pro.data

import java.util.Locale

/** Order ke WhatsApp sandesh: orders.html sendKarigarWhatsApp aur sendWhatsApp ka hi text (v126). Sirf text banta hai, kuch save nahi hota. */
object OrderMsg {
    private fun inv(o: Doc) = o.str("invoiceNo").ifBlank { "ORD-INV" + o.str("id").padStart(3, '0') }
    private fun g3(v: Any?) = String.format(Locale.US, "%.3f", QuickDay.pf(v))
    private fun num(v: Any?) = OrderWriter.jsNum(QuickDay.pf(v)).toString()

    /** stoneGivenText */
    fun stones(st: Map<*, *>?): String {
        if (st == null || st["given"] != true) return ""
        val t = ArrayList<String>()
        st["desc"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { t += it }
        if (QuickDay.pf(st["pcs"]) > 0) t += num(st["pcs"]) + " pcs"
        if (QuickDay.pf(st["wt"]) > 0) t += num(st["wt"]) + if (st["unit"] == "ct") " ct (${g3(st["wtG"])} g)" else " g"
        return t.joinToString(" | ")
    }

    /** Karigar ka number: mobile / phone / contact; 10 ank se kam = khaali */
    fun phone(m: Doc?): String {
        val d = listOf("mobile", "phone", "contact").firstNotNullOfOrNull { k -> m?.str(k)?.takeIf { it.isNotBlank() } }.orEmpty().filter { it.isDigit() }
        return if (d.length >= 10) d else ""
    }

    /** Karigar ke liye: grahak ka naam, number aur rakam NAHI jaati */
    fun karigar(o: Doc, karigarName: String, date: (Any?) -> String): String {
        val silver = KarigarWriter.isSilverOrder(o)
        val items = o.list("orderItems").filter { KarigarWriter.isCustom(it) }.mapIndexed { k, i ->
            "${k + 1}. *${i.str("category")}* - ${i.str("description")}\n   Purity: ${i.str("purity")} | Est. Wt: *${num(i["grossWt"])}g*" + (if (i.str("size").isNotBlank()) " | Size: *${i.str("size")}*" else "") + "\n"
        }.joinToString("").ifEmpty { "No custom items to build.\n" }
        var metal = if (QuickDay.pf(o["issuedGrossWt"]) > 0) {
            if (o["issuedPurityPending"] == true) "Issued Old ${if (silver) "Silver" else "Gold"}: *${g3(o["issuedGrossWt"])}g* | Purity: *Pending" +
                (if (QuickDay.pf(o["issuedEstPurity"]) > 0) " (~${num(o["issuedEstPurity"])}%)" else "") + "* — melt karke report bhejein"
            else "Issued ${if (silver) "Silver" else "Gold"}: *${g3(o["issuedGrossWt"])}g* (${o.str("issuedPurity")}) | Fine: *${g3(o["issuedFineWt"])}g*"
        } else "Metal: *Pure Labor / No ${if (silver) "Silver" else "Gold"} Issued*"
        stones(o.map("issuedStones")).takeIf { it.isNotEmpty() }?.let { metal += "\nStones Issued: *$it*" }
        if (o.str("karigarNote").isNotBlank()) metal += "\nNote: ${o.str("karigarNote")}"
        return "*BHARTI JEWELLERS - KARIGAR ORDER${if (silver) " (CHANDI)" else ""}*\nOrder Ref: *${inv(o)}*\nKarigar: $karigarName\n" +
            "Delivery Due: *${date(o["dueDate"]).ifBlank { "N/A" }}*\n\n*Items to Make:*\n$items\n$metal\n\nPlease confirm receipt."
    }

    /** Naya order save hote hi (autoWhatsApp 'intake') */
    fun intake(name: String, inv: String, cats: List<String>, total: Double, adv: Double): String {
        fun rs(v: Double) = "Rs. " + java.text.NumberFormat.getIntegerInstance(Locale("en", "IN")).format(Math.round(v))
        val desc = if (cats.size > 1) "Multiple Items (${cats.size})" else cats.firstOrNull().orEmpty().ifBlank { "Jewelry" }
        return "*Bharti Jewellers - Order Confirmation*\n\nHello $name ji,\nWe have received your custom order for *$desc* (Ref: $inv).\n\nEstimated Total: ${rs(total)}\nAdvance Paid: ${rs(adv)}\n\nYour order is now moving into processing. Thank you for choosing us."
    }

    /** Grahak ke liye: ban raha hai / taiyar hai / de diya */
    fun customer(o: Doc, name: String, date: (Any?) -> String): String {
        fun rs(v: Double) = "Rs. " + java.text.NumberFormat.getIntegerInstance(Locale("en", "IN")).format(Math.round(v))
        val total = QuickDay.pf(o["grandTotal"]).takeIf { it != 0.0 } ?: QuickDay.pf(o["estAmount"])
        val old = QuickDay.pf(o["oldGoldValue"]); val adv = QuickDay.pf(o["advancePaid"])
        val st = o.str("status"); val ready = st == "completed" || st == "ready"; val done = st == "billed" || st == "delivered"
        val its = o.list("orderItems")
        val desc = when { its.size > 1 -> its.joinToString(", ") { it.str("category") }; its.size == 1 -> its[0].str("category") + if (its[0].str("description").isNotBlank()) " (${its[0].str("description")})" else ""; else -> "Jewellery" }
        val b = StringBuilder("Namaste $name ji,\n\n")
        when {
            ready -> b.append("Aapka order *$desc* (${inv(o)}) *taiyar hai* ✅\nKripya dukan aakar le jaayein.\n\n")
            done -> b.append("Aapka order *$desc* (${inv(o)}) aapko de diya gaya hai. Dhanyavaad!\n\n")
            else -> { val d = date(o["dueDate"])
                b.append("Aapka order *$desc* (${inv(o)}) ban raha hai." + (if (d.isNotBlank()) "\nDelivery date: *$d*" else "") + "\n" + (if (o.str("rateLock") == "delivery") "Bhav: delivery ke din ka lagega" else "Bhav: fix (lock)") + "\n\n") }
        }
        if (!done) {
            val net = total - old - adv
            b.append("Order Total: ${rs(total)}\n")
            if (old > 0) b.append("Purana sona: -${rs(old)}\n")
            if (adv > 0) b.append("Advance jama: -${rs(adv)}\n")
            b.append("---------------------\n")
            if (net < 0) b.append("*Aapko wapas: ${rs(-net)}*\n\n") else b.append("*Baaki: ${rs(net)}*\n" + (if (ready) "(Final bill asli wazan ke hisab se)\n" else "") + "\n")
        }
        return b.append("Dhanyavaad,\n*Bharti Jewellers*, Kharghar").toString()
    }
}
