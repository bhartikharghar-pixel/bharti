package com.bharti.pro.data

import kotlin.math.abs
import kotlin.math.max

/**
 * Mahine ki GST report — reports.html gstData + gstSheets hubahu (sirf padhta hai, kuch save nahi karta).
 * Taxable = wahi rakam jis par GST laga (bill me discount GST ke baad katta hai, isliye discount alag column me).
 */
object GstReport {
    val STATES = mapOf("01" to "Jammu and Kashmir", "02" to "Himachal Pradesh", "03" to "Punjab", "04" to "Chandigarh", "05" to "Uttarakhand", "06" to "Haryana",
        "07" to "Delhi", "08" to "Rajasthan", "09" to "Uttar Pradesh", "10" to "Bihar", "11" to "Sikkim", "12" to "Arunachal Pradesh", "13" to "Nagaland", "14" to "Manipur",
        "15" to "Mizoram", "16" to "Tripura", "17" to "Meghalaya", "18" to "Assam", "19" to "West Bengal", "20" to "Jharkhand", "21" to "Odisha", "22" to "Chhattisgarh",
        "23" to "Madhya Pradesh", "24" to "Gujarat", "25" to "Daman and Diu", "26" to "Dadra and Nagar Haveli and Daman and Diu", "27" to "Maharashtra", "29" to "Karnataka",
        "30" to "Goa", "31" to "Lakshadweep", "32" to "Kerala", "33" to "Tamil Nadu", "34" to "Puducherry", "35" to "Andaman and Nicobar Islands", "36" to "Telangana",
        "37" to "Andhra Pradesh", "38" to "Ladakh", "97" to "Other Territory")
    private val MON3 = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private fun n(v: Any?) = anyNum(v).let { if (it.isNaN() || it.isInfinite()) 0.0 else it }
    fun gstDate(k: String): String { if (k.isEmpty()) return ""; val p = k.split("-"); if (p.size < 3) return k; return "${p[2]}-${MON3[(p[1].toIntOrNull() ?: 1) - 1]}-${p[0]}" }
    fun mName(m: String): String { val p = m.split("-"); return MON3[(p.getOrNull(1)?.toIntOrNull() ?: 1) - 1] + " " + p[0] }
    private fun cleanGstin(v: Any?) = (v?.toString() ?: "").uppercase().replace(Regex("\\s+"), "")
    private val gRx = Regex("^[0-9]{2}[A-Z0-9]{13}$")
    private fun okGstin(v: String) = gRx.matches(v)
    fun posName(code: String) = if (code.isEmpty()) "" else "$code-${STATES[code] ?: ""}"
    private fun r2(v: Double) = Math.round(v * 100) / 100.0
    private fun r3(v: Double) = Math.round(v * 1000) / 1000.0
    private fun dmy(k: String) = if (k.isEmpty()) "" else k.split("-").reversed().joinToString("-")

    class Shop(val gstin: String, val state: String)

    /** loadGstShop: Settings > bill_print_format.common */
    @Suppress("UNCHECKED_CAST")
    fun shop(fmt: Any?): Shop {
        val c = ((fmt as? Map<String, Any?>)?.get("common") as? Map<String, Any?>) ?: emptyMap()
        val gstin = cleanGstin(c["gstin"]?.toString()?.ifBlank { null } ?: com.bharti.pro.data.Shop.p.gstin)
        val st = Regex("\\d{2}").find(c["state"]?.toString() ?: "")?.value ?: gstin.take(2).ifEmpty { "27" }
        return Shop(gstin, st)
    }

    class Inv(val s: Doc, val k: String, val no: String, val name: String, val mobile: String, val pan: String, val gstin: String, val b2b: Boolean,
              val taxable: Double, val gst: Double, val rate: Double, val pos: String, val value: Double, val disc: Double, val round: Double, val og: Double,
              val gw: Double, val sw: Double, val ord: Boolean) { val cgst get() = gst / 2; val sgst get() = gst / 2 }
    class B2cs(val pos: String, val rate: Double, var taxable: Double = 0.0, var gst: Double = 0.0, var cnt: Int = 0)
    class Hsn(val hsn: String, val rate: Double, var qty: Double = 0.0, var taxable: Double = 0.0, var gst: Double = 0.0)
    class Series(val key: String, var from: String? = null, var to: String? = null, var fromN: Long = Long.MAX_VALUE, var toN: Long = Long.MIN_VALUE, var total: Int = 0, var cancelled: Int = 0)
    class Cn(val no: String, val k: String, val ck: String, val name: String, val gstin: String, val taxable: Double, val gst: Double)
    class Pur(val k: String, val billNo: String, val name: String, val gstin: String, val type: String, val metal: String, val netWt: Double, val fine: Double,
              val unfixed: Boolean, val taxable: Double, val gst: Double, val igst: Double, val cgst: Double, val sgst: Double, val total: Double)
    class Urd(val k: String, val src: String, val ref: String, val name: String, val metal: String, val purity: String, val wt: Double, val amt: Double)
    class G(
        val m: String, val sh: Shop, val inv: List<Inv>, val b2b: List<Inv>, val b2c: List<Inv>, val b2cs: List<B2cs>, val hsnB2b: List<Hsn>, val hsnB2c: List<Hsn>,
        val series: List<Series>, val cn: List<Cn>, val purch: List<Pur>, val itc: List<Pur>, val urd: List<Urd>,
        val outTaxable: Double, val outGst: Double, val cnTaxable: Double, val cnGst: Double,
        val itcTaxable: Double, val itcIgst: Double, val itcCgst: Double, val itcSgst: Double,
        val netTaxable: Double, val netCgst: Double, val netSgst: Double, val payCgst: Double, val paySgst: Double, val payIgst: Double,
        val estCnt: Int, val estAmt: Double, val repCnt: Int, val repAmt: Double, val warn: List<String>,
    )

    /** numeric localeCompare jaisa (bill number 9 < 10) */
    private fun natCmp(a: String, b: String): Int {
        val rx = Regex("\\d+|\\D+")
        val x = rx.findAll(a).map { it.value }.toList(); val y = rx.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(x.size, y.size)) {
            val p = x[i]; val q = y[i]
            val c = if (p[0].isDigit() && q[0].isDigit()) (p.toBigInteger().compareTo(q.toBigInteger())) else p.lowercase().compareTo(q.lowercase())
            if (c != 0) return c
        }
        return x.size - y.size
    }

    private fun custName(d: Rep.Data, s: Doc) = Rep.custName(d, s)

    fun data(d: Rep.Data, m: String, sh: Shop): G {
        val inM = { k: String -> k.isNotEmpty() && k.take(7) == m }
        val merchMap = d.merchants.associateBy { it.str("id") }
        val all = d.sales.filter { !truthy(it["isOldKhataEntry"]) && inM(dk(it["date"])) }
        val live = all.filter { it.str("status") != "cancelled" }
        val tax = ArrayList<Doc>(); val est = ArrayList<Doc>(); val rep = ArrayList<Doc>(); val warn = ArrayList<String>()
        live.forEach { s -> if (n(s.or("gst", "gstAmount")) > 0) tax.add(s) else if (s.str("jobType") == "Repair") rep.add(s) else est.add(s) }
        tax.sortWith { a, b -> dk(a["date"]).compareTo(dk(b["date"])).takeIf { it != 0 } ?: natCmp(a.str("invoiceNo"), b.str("invoiceNo")) }

        val inv = tax.map { s ->
            val c = d.custMap[s.str("customerId")] ?: emptyMap()
            val gstin = cleanGstin(c["gstin"])
            val taxable = n(s["subTotal"]); val gst = n(s.or("gst", "gstAmount"))
            val rate = if (taxable > 0) Math.round(gst / taxable * 1000) / 10.0 else 3.0
            val pos = if (gstin.isNotEmpty() && okGstin(gstin)) gstin.take(2) else sh.state
            val value = taxable + gst - n(s["discount"]) + n(s["roundOff"])
            var gw = 0.0; var sw = 0.0
            s.list("items").forEach { i -> if (truthy(i["isOldGold"])) return@forEach; val w = n(i.or("netWt", "weight")) * (n(i["sellQty"]).let { if (it == 0.0) 1.0 else it }); if (Rep.isSilvItem(i)) sw += w else gw += w }
            val r = Inv(s, dk(s["date"]), s.str("invoiceNo").ifEmpty { s.str("id") }, custName(d, s), c.str("mobile"), c.str("pan"), gstin, gstin.isNotEmpty() && okGstin(gstin),
                taxable, gst, rate, pos, value, n(s["discount"]), n(s["roundOff"]), n(s["oldGoldDeduction"]), gw, sw, Rep.isOrderBill(s))
            if (gstin.isNotEmpty() && !okGstin(gstin)) warn.add("Bill ${r.no} (${r.name}): customer ka GSTIN galat lag raha hai ($gstin), isliye B2C me rakha.")
            if (r.b2b && pos != sh.state) warn.add("Bill ${r.no} (${r.name}): customer dusre rajya (${posName(pos)}) ka hai. Is bill par IGST lagna chahiye tha, bill me CGST + SGST hai. CA ko dikhana.")
            if (abs(rate - 3) > 0.15) warn.add("Bill ${r.no} (${r.name}): GST ${fmtNum(rate)}% bana hai, 3% nahi. Bill ek baar dekh lo.")
            r
        }
        val b2b = inv.filter { it.b2b }; val b2c = inv.filter { !it.b2b }
        val b2cs = LinkedHashMap<String, B2cs>()
        b2c.forEach { r -> val x = b2cs.getOrPut(r.pos + "|" + r.rate) { B2cs(r.pos, r.rate) }; x.taxable += r.taxable; x.gst += r.gst; x.cnt++ }

        val hsnB2b = LinkedHashMap<String, Hsn>(); val hsnB2c = LinkedHashMap<String, Hsn>()
        inv.forEach { r ->
            val bk = if (r.b2b) hsnB2b else hsnB2c
            val items = r.s.list("items").filter { !truthy(it["isOldGold"]) }
            val amt = { i: Doc -> max(0.0, n(if (i["baseAmount"] != null) i["baseAmount"] else i["total"])) }
            val base = items.sumOf { amt(it) }
            items.forEach { i ->
                val share = if (base > 0) amt(i) / base else 1.0 / items.size
                val code = (i["hsn"]?.toString()?.ifEmpty { null } ?: "7113").filter { it.isDigit() }.ifEmpty { "7113" }
                val x = bk.getOrPut(code + "|" + r.rate) { Hsn(code, r.rate) }
                x.qty += n(i.or("netWt", "weight")) * (n(i["sellQty"]).let { if (it == 0.0) 1.0 else it })
                x.taxable += r.taxable * share; x.gst += r.gst * share
            }
            if (items.isEmpty()) { val x = bk.getOrPut("7113|" + r.rate) { Hsn("7113", r.rate) }; x.taxable += r.taxable; x.gst += r.gst }
        }

        val series = LinkedHashMap<String, Series>()
        all.forEach { s ->
            val no = s.str("invoiceNo").trim(); if (no.isEmpty()) return@forEach
            val key: String; val num: Long
            val mm = Regex("^(.*?)(\\d+)$").find(no)
            if (Regex("^\\d{5,}$").matches(no)) { key = no.take(4) + " wali series"; num = no.substring(4).toLongOrNull() ?: 0 }
            else if (mm != null) { key = mm.groupValues[1].ifEmpty { "(number)" }; num = mm.groupValues[2].toLongOrNull() ?: 0 }
            else { key = no; num = 0 }
            val x = series.getOrPut(key) { Series(key) }
            x.total++; if (s.str("status") == "cancelled") x.cancelled++
            if (num < x.fromN) { x.fromN = num; x.from = no }
            if (num > x.toN) { x.toN = num; x.to = no }
        }

        val cn = d.sales.filter { s -> s.str("status") == "cancelled" && truthy(s["cancelledAt"]) && inM(dk(s["cancelledAt"])) && dk(s["date"]).take(7) < m && n(s.or("gst", "gstAmount")) > 0 }.map { s ->
            val c = d.custMap[s.str("customerId")] ?: emptyMap()
            Cn(s.str("invoiceNo").ifEmpty { s.str("id") }, dk(s["date"]), dk(s["cancelledAt"]), custName(d, s), cleanGstin(c["gstin"]), n(s["subTotal"]), n(s.or("gst", "gstAmount")))
        }

        val purch = d.purchases.filter { p -> !p.str("category").startsWith("Jobwork") && p.str("status") != "cancelled" && inM(dk(p["date"])) }.sortedBy { dk(it["date"]) }.map { p ->
            val mr = merchMap[p.str("merchantId")] ?: emptyMap()
            val gstin = cleanGstin(mr["gstin"])
            val gst = n(p["gstAmount"]); val total = n(p["totalAmount"])
            val inter = gstin.isNotEmpty() && okGstin(gstin) && gstin.take(2) != sh.state
            val r = Pur(dk(p["date"]), p.str("billNo"), mr.str("name").ifEmpty { "Direct" }, gstin, p.str("type"),
                p.str("metal").ifEmpty { if (Rep.silv(null, p["purity"])) "Silver" else "Gold" },
                n(p.or("totalNetWeight", "totalWeight")), n(p["totalFineWeight"]), p.str("type") == "Unfixed", total - gst, gst,
                if (inter) gst else 0.0, if (inter) 0.0 else gst / 2, if (inter) 0.0 else gst / 2, total)
            if (gst > 0 && !okGstin(gstin)) warn.add("Khareedi ${r.billNo.ifEmpty { dmy(r.k) }} (${r.name}): GST diya hai par vyapari ka GSTIN nahi bhara. ITC ke liye Merchants page par GSTIN bharo.")
            r
        }
        val itc = purch.filter { it.gst > 0 }

        val urd = ArrayList<Urd>()
        live.forEach { s -> s.list("items").forEach { i ->
            if (!truthy(i["isOldGold"])) return@forEach
            urd.add(Urd(dk(s["date"]), "Bill me exchange", s.str("invoiceNo"), custName(d, s), if (Rep.silv(i["metal"], i["purity"], i["barcode"])) "Silver" else "Gold",
                i.str("purity"), n(i.or("netWt", "weight")), abs(n(i.or("total", "baseAmount")))))
        } }
        d.orders.forEach { o ->
            if (truthy(o["isDeleted"]) || o.str("status") == "deleted" || (truthy(o["jobType"]) && o.str("jobType") != "Order")) return@forEach
            if (!inM(dk(o.or("orderDate", "date"))) || n(o["oldGoldValue"]) <= 0 || (o.str("status") == "cancelled" && truthy(o["oldGoldReturned"]))) return@forEach
            val snap = o.map("oldGoldAtOrder"); val c = d.custMap[o.str("customerId")] ?: emptyMap()
            urd.add(Urd(dk(o.or("orderDate", "date")), "Order me liya", o.str("invoiceNo"), c.str("name").ifEmpty { o.str("customerName") }, "Gold/Silver",
                snap?.str("purity")?.ifEmpty { null } ?: o.str("oldGoldPurity"), n(if (snap != null) snap["net"] else o["oldGoldNet"]), n(if (snap != null) snap["value"] else o["oldGoldValue"])))
        }
        d.oldGold.forEach { g ->
            if (g.str("type") != "BUY" || !inM(dk(g["date"]))) return@forEach
            val c = d.custMap[g.str("customerId")] ?: emptyMap()
            urd.add(Urd(dk(g["date"]), "Seedha kharida", "", c.str("name"), g.str("metal").ifEmpty { "Gold" }, g.str("purity"), n(g["netWt"]), n(g["amount"])))
        }
        urd.sortBy { it.k }

        val outT = inv.sumOf { it.taxable }; val outG = inv.sumOf { it.gst }
        val cnT = cn.sumOf { it.taxable }; val cnG = cn.sumOf { it.gst }
        val iT = itc.sumOf { it.taxable }; val iI = itc.sumOf { it.igst }; val iC = itc.sumOf { it.cgst }; val iS = itc.sumOf { it.sgst }
        val netT = outT - cnT; val netC = (outG - cnG) / 2; val netS = (outG - cnG) / 2
        return G(m, sh, inv, b2b, b2c, b2cs.values.toList(), hsnB2b.values.toList(), hsnB2c.values.toList(), series.values.toList(), cn, purch, itc, urd,
            outT, outG, cnT, cnG, iT, iI, iC, iS, netT, netC, netS, netC - iC, netS - iS, -iI,
            est.size, est.sumOf { n(it["subTotal"]) - n(it["discount"]) }, rep.size, rep.sumOf { n(it["grandTotal"]) }, warn)
    }

    private fun fmtNum(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    /** gstSheets: sheet naam -> rows (String / Number / null) */
    fun sheets(g: G): LinkedHashMap<String, List<List<Any?>>> {
        val R = { v: Double -> r2(v) }
        val S = LinkedHashMap<String, List<List<Any?>>>()
        val b2bT = g.b2b.sumOf { it.taxable }; val b2bG = g.b2b.sumOf { it.gst }
        val b2cT = g.b2c.sumOf { it.taxable }; val b2cG = g.b2c.sumOf { it.gst }
        val saar = mutableListOf<List<Any?>>(
            listOf("${com.bharti.pro.data.Shop.upper} - GST report"), listOf("GSTIN", g.sh.gstin), listOf("Mahina", mName(g.m)), listOf("Place of supply", posName(g.sh.state)), listOf(),
            listOf("GSTR-1", "Bill", "Taxable", "CGST", "SGST", "IGST"),
            listOf("B2B (4A)", g.b2b.size, R(b2bT), R(b2bG / 2), R(b2bG / 2), 0),
            listOf("B2C Others (7)", g.b2c.size, R(b2cT), R(b2cG / 2), R(b2cG / 2), 0),
            listOf("Kul", g.inv.size, R(g.outTaxable), R(g.outGst / 2), R(g.outGst / 2), 0),
            listOf("Credit note (9B) - banana hai", g.cn.size, R(-g.cnTaxable), R(-g.cnGst / 2), R(-g.cnGst / 2), 0), listOf(),
            listOf("GSTR-3B", "Taxable", "IGST", "CGST", "SGST"),
            listOf("3.1(a) Outward taxable supplies", R(g.netTaxable), 0, R(g.netCgst), R(g.netSgst)),
            listOf("4(A)(5) All other ITC", R(g.itcTaxable), R(g.itcIgst), R(g.itcCgst), R(g.itcSgst)),
            listOf("Net bharna (andaaz, cash ledger se pehle)", "", R(g.payIgst), R(g.payCgst), R(g.paySgst)), listOf(),
            listOf("GST report me nahi", "Ginti", "Rakam"),
            listOf("Estimate (bina GST) bill", g.estCnt, R(g.estAmt)),
            listOf("Repair bill", g.repCnt, R(g.repAmt)),
            listOf("Purana sona liya (URD)", g.urd.size, R(g.urd.sumOf { it.amt })), listOf<Any?>(),
            listOf("Note: taxable = wahi rakam jis par 3% GST laga. Bill me discount GST ke baad katta hai, wo Bill list sheet me alag column me hai."),
            listOf("Note: saare bill Maharashtra (27) ke maane hain, jab tak customer ka GSTIN dusre rajya ka na ho."),
        )
        if (g.warn.isNotEmpty()) { saar.add(listOf()); saar.add(listOf("Dhyan do")); g.warn.forEach { saar.add(listOf(it)) } }
        S["Saar"] = saar
        S["b2b"] = listOf(listOf<Any?>("GSTIN/UIN of Recipient", "Receiver Name", "Invoice Number", "Invoice date", "Invoice Value", "Place Of Supply", "Reverse Charge", "Applicable % of Tax Rate", "Invoice Type", "E-Commerce GSTIN", "Rate", "Taxable Value", "Cess Amount", "CGST", "SGST")) +
            g.b2b.map { r -> listOf(r.gstin, r.name, r.no, gstDate(r.k), R(r.value), posName(r.pos), "N", "", "Regular B2B", "", r.rate, R(r.taxable), 0, R(r.cgst), R(r.sgst)) }
        S["b2cs"] = listOf(listOf<Any?>("Type", "Place Of Supply", "Applicable % of Tax Rate", "Rate", "Taxable Value", "Cess Amount", "E-Commerce GSTIN", "CGST", "SGST", "Bill")) +
            g.b2cs.map { x -> listOf("OE", posName(x.pos), "", x.rate, R(x.taxable), 0, "", R(x.gst / 2), R(x.gst / 2), x.cnt) }
        val hsnHead = listOf<Any?>("HSN", "Description", "UQC", "Total Quantity", "Total Value", "Rate", "Taxable Value", "Integrated Tax Amount", "Central Tax Amount", "State/UT Tax Amount", "Cess Amount")
        val hsnRows = { l: List<Hsn> -> l.map { x -> listOf<Any?>(x.hsn, "Articles of jewellery", "GMS-GRAMMES", r3(x.qty), R(x.taxable + x.gst), x.rate, R(x.taxable), 0, R(x.gst / 2), R(x.gst / 2), 0) } }
        S["hsn(b2b)"] = listOf(hsnHead) + hsnRows(g.hsnB2b)
        S["hsn(b2c)"] = listOf(hsnHead) + hsnRows(g.hsnB2c)
        S["docs"] = listOf(listOf<Any?>("Nature of Document", "Sr. No. From", "Sr. No. To", "Total Number", "Cancelled", "Series")) +
            g.series.map { x -> listOf("Invoices for outward supply", x.from ?: "", x.to ?: "", x.total, x.cancelled, x.key) } +
            listOf(listOf<Any?>(), listOf<Any?>("Note: is series me estimate aur repair bill bhi gine hain, kyunki unka number bhi isi series se aata hai."))
        S["cdnr-cdnur"] = listOf(listOf<Any?>("Original Invoice", "Invoice date", "Cancel date", "Customer", "GSTIN", "Taxable Value", "CGST", "SGST")) +
            g.cn.map { r -> listOf(r.no, gstDate(r.k), gstDate(r.ck), r.name, r.gstin, R(r.taxable), R(r.gst / 2), R(r.gst / 2)) }
        S["Bill list"] = listOf(listOf<Any?>("Date", "Invoice No", "Customer", "Mobile", "PAN", "GSTIN", "B2B/B2C", "Order bill", "Gold Wt (g)", "Silver Wt (g)", "Taxable Value", "Rate %", "CGST", "SGST", "Discount (GST ke baad)", "Round Off", "Invoice Value", "Old Gold Adjusted")) +
            g.inv.map { r -> listOf(gstDate(r.k), r.no, r.name, r.mobile, r.pan, r.gstin, if (r.b2b) "B2B" else "B2C", if (r.ord) "Haan" else "", r3(r.gw), r3(r.sw), R(r.taxable), r.rate, R(r.cgst), R(r.sgst), R(r.disc), R(r.round), R(r.value), R(r.og)) }
        S["Khareedi (ITC)"] = listOf(listOf<Any?>("Date", "Bill No", "Vyapari", "GSTIN", "Type", "Metal", "Net Wt (g)", "Fine Wt (g)", "Taxable Value", "IGST", "CGST", "SGST", "Total GST", "Bill Total")) +
            g.purch.map { r -> listOf(gstDate(r.k), r.billNo, r.name, r.gstin, if (r.unfixed) "Unfixed (fine khaata)" else r.type, r.metal, r3(r.netWt), r3(r.fine),
                if (r.unfixed && r.total == 0.0) 0 else R(r.taxable), R(r.igst), R(r.cgst), R(r.sgst), R(r.gst), R(r.total)) }
        S["Purana sona (URD)"] = listOf(listOf<Any?>("Date", "Kahan se", "Bill/Order", "Customer", "Metal", "Purity", "Net Wt (g)", "Amount")) +
            g.urd.map { r -> listOf(gstDate(r.k), r.src, r.ref, r.name, r.metal, r.purity, r3(r.wt), R(r.amt)) }
        return S
    }
}
