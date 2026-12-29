package com.bharti.pro.data

import java.util.Locale

/**
 * Order page ke dikhane wale hisaab + customer ki receipt (orders.html renderOrders / openViewModal / printReceiptEngine).
 * Sirf padhta hai, kuch save nahi karta.
 */
object OrderView {
    private fun pf(v: Any?) = QuickDay.pf(v)
    fun f3(v: Any?): String = String.format(Locale.US, "%.3f", pf(v))
    private fun nz(vararg v: Any?): Double = v.firstOrNull { pf(it) != 0.0 }?.let { pf(it) } ?: 0.0
    fun rs(v: Any?): String = java.text.NumberFormat.getIntegerInstance(Locale("en", "IN")).format(Math.floor(pf(v) + 0.5).toLong()).let { if (it.startsWith("-")) "₹-" + it.drop(1) else "₹$it" }

    fun isRepair(o: Doc) = o.str("jobType") == "Repair"
    fun done(o: Doc) = o.str("status") == "billed" || o.str("status") == "delivered"
    fun ready(o: Doc) = o.str("status") == "completed" || o.str("status") == "ready"
    fun gone(o: Doc) = o.str("status") == "cancelled" || o.str("status") == "deleted" || o["isDeleted"] == true

    /** orderMetalOf: Gold / Silver / Mix */
    fun metal(o: Doc): String {
        if (isRepair(o)) return if (o.map("repairMeta")?.str("metal") == "Silver") "Silver" else "Gold"
        val its = o.list("orderItems")
        if (its.isNotEmpty() && its.any { it.str("metal").isNotEmpty() }) {
            val s = its.count { KarigarWriter.itemIsSilver(it) }
            return if (s == its.size) "Silver" else if (s > 0) "Mix" else "Gold"
        }
        return if (KarigarWriter.isSilverOrder(o)) "Silver" else "Gold"
    }

    fun total(o: Doc) = nz(o["grandTotal"], o["estAmount"])
    /** Baaki; minus = customer ko wapas. null = dikhana nahi (bill ho gaya / cancel / rakam nahi likhi) */
    fun due(o: Doc): Double? = if (done(o) || gone(o) || total(o) <= 0) null else total(o) - pf(o["oldGoldValue"]) - pf(o["advancePaid"])
    fun weight(o: Doc): Double = if (ready(o) || done(o)) nz(o["finalGross"], o["grossWt"]) else pf(o["grossWt"])
    fun lastNote(o: Doc): String = o.list("shopNotes").maxByOrNull { it.str("at") }?.str("text")?.trim()?.replace("\n", " ")?.take(70) ?: ""

    /** orderGroup: main order + uske hisse (khud ko chhod kar, cancel hue nahi) */
    fun parts(o: Doc, all: List<Doc>): List<Doc> {
        val r = o.str("parentOrderId").ifBlank { o.str("id") }
        if (r.isBlank()) return emptyList()
        return all.filter { (it.str("id") == r || it.str("parentOrderId") == r) && it.str("id") != o.str("id") && !gone(it) }.sortedBy { nz(it["partNo"], 1) }
    }

    class Item(val gross: Double, val stone: Double, val net: Double, val making: Double, val amount: Double)
    fun item(i: Map<String, Any?>, final: Boolean): Item {
        val w = if (final) nz(i["finalNet"], i["netWt"]) else pf(i["netWt"])
        val mk = if (final && i["finalMaking"] != null) pf(i["finalMaking"]) else pf(i["makingTotal"])
        return Item(if (final) nz(i["finalGross"], i["grossWt"]) else pf(i["grossWt"]), if (final && i["finalStone"] != null) pf(i["finalStone"]) else pf(i["stoneWt"]),
            w, mk, if (final) w * pf(i["rate"]) + mk else pf(i["baseTotal"]))
    }

    fun source(o: Doc): String = when {
        o["issuedFromOldGold"] == true -> "Purana sona (Old Gold Box)"
        o.str("sourceStockBarcode").isNotBlank() -> "Stock: " + o.str("sourceStockBarcode")
        else -> "Bahar se / bina stock"
    }
    fun pct(factor: Double): String = java.math.BigDecimal(factor * 100).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    // ---------------- Customer ki receipt (A4) ----------------
    private fun esc(t: Any?) = (t ?: "").toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun receipt(o: Doc, all: List<Doc>, name: String, mobile: String, design: String, factor: (String) -> Double, day: (Any?) -> String, dayTime: (Any?) -> String, today: String, terms: OrderTerms.T = OrderTerms.of(null)): String {
        val final = o.str("status") == "completed" || done(o)
        val inv = o.str("invoiceNo").ifBlank { "ORD-INV" + o.str("id").padStart(3, '0') }
        val m = "#6c1122"; val met = metal(o)
        val th = "style=\"border:1px solid $m; padding:5px 3px; background:$m; color:#fff; font-size:10.5px;\""
        val td = "style=\"border:1px solid $m; padding:5px 4px; font-size:11px; text-align:center;\""
        val tdl = "style=\"border:1px solid $m; padding:5px 4px; font-size:11px; text-align:left;\""
        fun heads(vararg h: String) = "<tr>" + h.joinToString("") { "<th $th>$it</th>" } + "</tr>"
        fun row(l: String, v: String, x: String = "") = "<div style=\"display:flex; justify-content:space-between; padding:3px 8px; font-size:12px; $x\"><span>$l</span><span>$v</span></div>"
        val notes = ArrayList<String>()
        val b = StringBuilder("""<!DOCTYPE html><html><head><meta charset="utf-8"><style>@page{size:A4;margin:12mm}body{margin:0;-webkit-print-color-adjust:exact;print-color-adjust:exact}</style></head><body>
<div style="max-width:720px; margin:0 auto; border:2px solid $m; padding:14px; font-family:Arial, sans-serif; color:#000;">
<div style="display:flex; justify-content:space-between; align-items:flex-start; border-bottom:2px solid $m; padding-bottom:8px;">
<div style="font-size:12px; font-weight:bold; color:$m; padding-top:6px;">${Shop.addressHtml()}</div>
<div style="text-align:right; color:$m;">${Shop.logoHtml()}<div style="font-size:32px; font-weight:900; line-height:1;">${esc(Shop.logoTop)}</div><div style="font-size:16px; font-weight:bold; letter-spacing:2px;">${esc(Shop.logoSub)}</div></div></div>
<div style="text-align:center; margin:8px 0; color:$m; font-weight:800; font-size:15px; letter-spacing:1px;">${if (final) "ORDER RECEIPT (READY)" else "ORDER BOOKING RECEIPT"}${if (met == "Silver") " — CHANDI" else if (met == "Mix") " — SONA + CHANDI" else ""}</div>
<div style="display:grid; grid-template-columns:1fr 1fr; gap:4px 16px; font-size:12px; border:1px solid $m; padding:8px; margin-bottom:10px;">
<div><b>Order No:</b> <span style="color:#d32f2f; font-weight:bold;">${esc(inv)}</span></div><div style="text-align:right;"><b>Order Date:</b> ${day(o["orderDate"])}</div>
<div><b>Name:</b> ${esc(name)}</div><div style="text-align:right;"><b>Delivery Date:</b> <span style="font-weight:bold;">${day(o["dueDate"])}</span></div>
<div><b>Mobile:</b> ${esc(mobile)}</div><div style="text-align:right;"><b>Print:</b> $today</div>
<div style="grid-column:span 2;"><b>Bhav:</b> ${if (o.str("rateLock") == "delivery" && !final) "Delivery ke din ka bhav lagega (niche likha bhav andaaz hai)" else "Fix (lock) — niche likhe bhav pe hi bill banega"}</div></div>
<table style="width:100%; border-collapse:collapse;">""")
        b.append(heads("#", "Item", "Purity", "Size", "Gross (g)", "Stone (g)", "Net (g)", "Rate/g", "Making", "Amount"))
        o.list("orderItems").forEachIndexed { k, i ->
            val x = item(i, final)
            val bc = (if (i.str("barcode").isNotBlank()) "<br><small>${esc(i["barcode"])}</small>" else "") + (if (met == "Mix") "<br><small><b>${if (KarigarWriter.itemIsSilver(i)) "CHANDI" else "SONA"}</b></small>" else "")
            if (i.str("stoneOwner") == "customer" && pf(i["stoneWt"]) > 0) notes += "${esc(i["category"])}: Customer ka stone liya — ${f3(i["stoneWt"])} g" +
                (if (pf(i["custStonePcs"]) > 0) ", ${OrderWriter.jsNum(pf(i["custStonePcs"]))} pcs" else "") + (if (i.str("custStoneDesc").isNotBlank()) " (${esc(i["custStoneDesc"])})" else "")
            if (pf(i["stoneAmt"]) != 0.0) notes += "${esc(i["category"])}: Stone ka daam ${rs(i["stoneAmt"])} (Other Charges me)"
            b.append("<tr><td $td>${k + 1}</td><td $tdl><b>${esc(i["category"])}</b><br><small>${esc(i["description"])}</small>$bc</td><td $td>${esc(i["purity"])}</td><td $td>${esc(i.str("size").ifBlank { "-" })}</td>" +
                "<td $td>${f3(x.gross)}</td><td $td>${f3(x.stone)}</td><td $td><b>${f3(x.net)}</b></td><td $td>${rs(i["rate"])}</td><td $td>${rs(x.making)}</td><td $td><b>${rs(x.amount)}</b></td></tr>")
        }
        b.append("</table>")
        parts(o, all).takeIf { it.isNotEmpty() }?.let { l -> notes += "Isi order ke aur hisse: " + l.joinToString(", ") { p -> "${esc(p["invoiceNo"])} (${esc(p.list("orderItems").joinToString(", ") { it.str("category") })})" } }
        if (notes.isNotEmpty()) b.append("<div style=\"font-size:11px; margin-top:6px; padding:6px 8px; border:1px dashed $m;\">${notes.joinToString("<br>")}</div>")
        val og = o.list("oldGoldItems"); val oldV = pf(o["oldGoldValue"])
        if (og.isNotEmpty() && oldV > 0) {
            val sv = og.count { it.str("metal") == "Silver" }
            b.append("<div style=\"margin-top:10px; font-weight:bold; color:$m; font-size:12px;\">${if (sv == 0) "OLD GOLD (PURANA SONA) LIYA" else if (sv == og.size) "PURANI CHANDI LIYA" else "PURANA SONA / CHANDI LIYA"}</div><table style=\"width:100%; border-collapse:collapse;\">")
            b.append(heads("Description", "Wazan (g)", "Kam (g)", "Net (g)", "Purity", "Pure (g)", "Bhav/g", "Amount"))
            og.forEach { x -> val z = old(x, factor)
                b.append("<tr><td $tdl>${esc(x.str("description").ifBlank { "Old Gold" })}</td><td $td>${f3(z.gross)}</td><td $td>${f3(z.less)}</td><td $td>${f3(z.net)}</td><td $td>${z.pct}%</td><td $td><b>${f3(z.fine)}</b></td><td $td>${rs(x["rate"])}</td><td $td><b>${rs(x["value"])}</b></td></tr>") }
            b.append("</table>")
        }
        val pays = o.list("payments")
        val payHtml = if (pays.isEmpty()) "<div style=\"font-size:11px; color:#666;\">Abhi koi advance nahi</div>" else pays.mapIndexed { k, p ->
            "<div style=\"display:flex; justify-content:space-between; font-size:11px; padding:2px 0;\"><span>${k + 1}. ${dayTime(p["date"] ?: o["billedDate"]).ifBlank { "Date not recorded" }} (${esc(p["mode"])})</span><b>${rs(p["amount"])}</b></div>" }.joinToString("")
        val gross = total(o); val adv = pf(o["advancePaid"]) + pf(o["partsAdvancePaid"]); val due = gross - oldV - adv
        val gst = pf(o["gstAmount"]); val ro = pf(o["roundOff"]); val disc = pf(o["discount"]); val oth = pf(o["otherCharge"])
        b.append("<div style=\"display:grid; grid-template-columns:1fr 1fr; border:1px solid $m; margin-top:10px;\"><div style=\"border-right:1px solid $m; padding:8px;\"><div style=\"font-weight:bold; color:$m; font-size:12px; margin-bottom:4px;\">ADVANCE JAMA</div>$payHtml")
        if (design.startsWith("data:image")) b.append("<div style=\"margin-top:8px; text-align:center;\"><img src=\"$design\" style=\"max-width:140px; max-height:110px; border:1px solid #999;\"><div style=\"font-size:10px;\">Design</div></div>")
        b.append("</div><div style=\"padding:4px 0;\">" + row("Items Total", rs(gross - gst - ro + disc - oth)))
        if (oth > 0) b.append(row("Other Charges", "+" + rs(oth)))
        if (disc > 0) b.append(row("Discount", "-" + rs(disc)))
        if (gst > 0) b.append(row("GST (3%)", "+" + rs(gst)))
        if (ro != 0.0) b.append(row("Round Off", (if (ro > 0) "+" else "") + rs(ro)))
        b.append(row("<b>Order Total</b>", "<b>${rs(gross)}</b>", "border-top:1px solid $m;"))
        if (oldV > 0) b.append(row("Less Old Gold", "-" + rs(oldV)))
        b.append(row("Less Advance", "-" + rs(adv)))
        b.append(row(if (due < 0) "<b>Customer ko wapas</b>" else "<b>BAAKI (Balance)</b>", "<b>${rs(Math.abs(due))}</b>", "border-top:2px solid $m; font-size:15px; color:${if (due < 0) "#2e7d32" else "#d32f2f"}; padding-top:6px;"))
        b.append("</div></div><div style=\"font-size:10.5px; margin-top:8px; color:#333;\">* Final bill taiyar maal ke asli wazan ke hisab se banega.<br>* Maal lene aate waqt ye receipt saath laayein.<br>* " +
            (if (terms.pct > 0) "Order cancel hone par order ki rakam ka ${terms.pctText}% cancel charge lagega." else "") +
            (if (o.num("oldGoldValue") > 0) " Cancel par purane sone / chandi ka daam order ya cancel ke din ke bhav me se jo kam ho, wahi milega." else "") + (if (terms.show) " Baaki niyam peeche." else "") + "</div>" +
            (if (terms.show) "<div style=\"font-size:11px; font-weight:bold; margin-top:12px;\">I have read and accept the terms overleaf.</div>" else "") +
            "<div style=\"display:flex; justify-content:space-between; margin-top:28px; font-size:11px; font-weight:bold;\"><span>Customer Signature</span><span style=\"color:$m;\">For ${esc(Shop.name)}</span></div></div>" + OrderTerms.pageHtml(terms, inv) + "</body></html>")
        return b.toString()
    }

    class Old(val gross: Double, val less: Double, val net: Double, val pct: String, val fine: Double)
    fun old(x: Map<String, Any?>, factor: (String) -> Double): Old {
        val g = nz(x["grossWt"], x["netWt"]); val st = pf(x["stoneWt"]); val n = nz(x["netWt"], Math.max(0.0, g - st)); val p = pct(factor(x.str("purity")))
        return Old(g, st, n, p, nz(x["fineWt"], n * p.toDouble() / 100))
    }
}
