package com.bharti.pro.data

import java.time.Instant
import java.time.ZoneId

/**
 * Quick Book ke Jama / Naame khaane — quick.html _qbRenderNow ka "5. CASH FLOW UI" hissa hubahu:
 * pushLog (ek order / bill / split ki kai payment = ek line), getSplitStr (₹x* cash, ₹y# bank), sone-chaandi ke tag,
 * orders / sales / purchases / vyapari / girvi / jangad / karigar / purana sona / BC / bachi cashbook entry, sumJama / sumNama.
 * Jo shuru ke aankde chahiye (openingTotal, closingTotal) wo QuickDay se aate hain.
 */
object QuickKhaane {
    private fun pn(v: Any?) = QuickDay.pn(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun js(v: Any?) = QuickDay.js(v)
    /** JS String(v): undefined -> "undefined" */
    private fun S(v: Any?) = if (v == null) "undefined" else js(v)
    private fun day(v: Any?) = QuickDay.day(v)
    private fun same(v: Any?, t: String) = day(v) == t
    private fun fmt(v: Double) = QuickDay.fmtNum(v)
    private fun f3(v: Double) = jsFixed3(v)
    private fun jsFixed3(v: Double): String = java.math.BigDecimal(v).setScale(3, java.math.RoundingMode.HALF_UP).toPlainString()
    private fun rsRound(v: Double) = "₹" + Fmt.indian(Math.floor(v + 0.5).toLong())
    /** v165: refund kis order ka, kyun (quick.html refundWhy) */
    private fun refundWhy(cat: String, note: Any?): String {
        val n = Regex("ORD-[A-Za-z0-9-]+", RegexOption.IGNORE_CASE).find(js(note))?.value ?: ""
        val w = if (cat.contains("cancel")) "cancel hua" else if (cat.contains("excess")) "zyada paisa wapas" else ""
        return listOf(n, w).filter { it.isNotEmpty() }.joinToString(", ").let { if (it.isEmpty()) "" else ": $it" }
    }
    private fun lower(v: Any?) = (if (truthy(v)) js(v) else "").lowercase()

    data class Metal(val v: Double, val label: String) { val text get() = (if (v > 0) "+" else "") + f3(v) + "g " + label }
    class Line(val key: String, var amt: Double, var amtText: String, val mid: String, val right: String, var split: String, val metal: List<Metal>, val isIn: Boolean, val time: String, val open: String = "")
    class Out(val logs: LinkedHashMap<String, ArrayList<Line>>, val totals: Map<String, Double>, val sumJama: Double, val sumNama: Double, val namaBeforeClosing: Double) {
        val diff get() = Math.round((sumJama - sumNama) * 100) / 100.0
    }

    val JAMA = listOf(
        "Sale" to "बिक्री (Sale)", "Girvi Chhudaya" to "गिरवी जमा (Byaaj + Muddal)", "Order In" to "ऑर्डर एडवांस / जमा (Order)",
        "SaleDueRecv" to "पुरानी उधारी जमा (Udhari Aayi)", "Repair In" to "रिपेयरिंग जमा (Repair)", "BC In" to "BC स्कीम जमा (BC)",
        "Vyapari Aaya" to "व्यापारी / कारीगर जमा (Vyapari)", "Other In" to "अन्य जमा (Other)", "PurchaseDue" to "व्यापारी उधारी (Merchant Credit)",
        "MeltIn" to "रिफाइनरी से आया (Refinery)", "KarigarIn" to "कारीगर से माल आया (Order Jama)", "JangadIn" to "जांगड़ आया (माल)",
    )
    val NAMA = listOf(
        "Purchase" to "खरीदी (Purchase)", "SaleDueGiven" to "ग्राहक उधारी बाक़ी (Udhari Diya)", "SaleReturn" to "बिक्री वापसी (Maal Wapas)", "Girvi Diya" to "गिरवी दिया / नया लोन (Girvi Diya)",
        "Vyapari Diya" to "व्यापारी / कारीगर नामे (Vyapari)", "Repair Out" to "रिपेयरिंग नामे (Repair)", "BC Out" to "BC स्कीम नामे (BC)",
        "Other Out" to "दुकान खर्च / अन्य नामे (Kharcha)", "OldGold" to "पुराना सोना (Bill Exch / Buy)", "KarigarOut" to "कारीगर को सोना (Order)",
        "JangadOut" to "जांगड़ गया (माल)", "MeltOut" to "रिफाइनरी गया (Sent + Loss)",
    )
    /** Khaali ho to website ye khaane chhupa deti hai */
    val AUTO = setOf("PurchaseDue", "SaleReturn", "OldGold", "MeltOut", "MeltIn", "KarigarOut", "KarigarIn", "JangadIn", "JangadOut")
    private val KEYS = listOf("Sale", "Byaaj Jama", "Girvi Chhudaya", "Order In", "Repair In", "BC In", "Vyapari Aaya", "Other In", "SaleDueRecv", "PurchaseDue", "MeltIn",
        "Purchase", "Girvi Diya", "Vyapari Diya", "Repair Out", "BC Out", "Other Out", "Expense", "SaleDueGiven", "SaleReturn", "OldGold", "MeltOut", "KarigarOut", "KarigarIn", "JangadIn", "JangadOut")
    private val PRINT = setOf("Sale", "Byaaj Jama", "Girvi Chhudaya", "Order In", "SaleDueRecv", "Repair In", "BC In", "Vyapari Aaya", "Other In", "PurchaseDue",
        "Purchase", "SaleDueGiven", "SaleReturn", "Girvi Diya", "Vyapari Diya", "Repair Out", "BC Out", "Other Out", "OldGold", "KarigarIn", "JangadIn", "JangadOut")

    /** quick.html getMoneyType */
    fun moneyType(mode: Any?): String {
        if (!truthy(mode)) return "cash"
        val m = js(mode).lowercase()
        if (listOf("upi", "bank", "card", "online", "cheque", "gpay").any { m.contains(it) }) return "bank"
        if (listOf("metal", "system", "-").any { m.contains(it) }) return "none"
        return "cash"
    }
    private fun isBankWord(m: String) = m.contains("upi") || m.contains("bank") || m.contains("card") || m.contains("gpay")

    /** getSplitStr */
    fun splitStr(payments: List<Map<String, Any?>>?, defaultMode: Any?, paid0: Any?, gross0: Any?): String {
        var c = 0.0; var b = 0.0
        val paid = Math.abs(pn(paid0)); val gross = Math.abs(pn(gross0))
        if (paid > 0) {
            if (payments != null && payments.isNotEmpty()) payments.forEach { p -> val m = S(p["mode"]).lowercase(); val a = Math.abs(pn(p["amount"])); if (isBankWord(m)) b += a else c += a }
            else { val m = S(defaultMode).lowercase(); if (isBankWord(m)) b = paid else c = paid }
        }
        if (c == 0.0 && b == 0.0) return ""
        if (c == gross && b == 0.0) return "(₹${fmt(gross)}*)"
        if (b == gross && c == 0.0) return "(₹${fmt(gross)}#)"
        val parts = ArrayList<String>(); if (c > 0) parts.add("${fmt(c)}*"); if (b > 0) parts.add("${fmt(b)}#")
        return "(${parts.joinToString(" + ")})"
    }

    private fun strip(h: String): String = h.replace(Regex("(?i)<br\\s*/?>"), "\n").replace(Regex("<[^>]*>"), "").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .lines().joinToString(" · ") { it.trim() }.replace(Regex("( · )+"), " · ").trim().trim('·').trim()

    private fun clock(epochMs: Long): String = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalTime()
        .format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)).lowercase()
    /** getEntryTimeStr */
    fun timeOf(rec: Map<String, Any?>?): String {
        try {
            if (rec == null) return ""
            val raw = rec.or("date", "orderDate", "startDate") ?: ""
            val s = js(raw)
            if (s.contains("T") && !Regex("T00:00:00(\\.000)?Z$").containsMatchIn(s) && !Regex("T00:00:00$").containsMatchIn(s)) {
                Fmt.parse(raw)?.let { return it.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)).lowercase() }
            }
            val idStr = js(rec["id"])
            if (truthy(raw) && Regex("^\\d{13}$").matches(idStr)) {
                val ms = idStr.toLong(); val y = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).year
                if (y in 2020..2040 && day(Instant.ofEpochMilli(ms).toString()) == day(raw)) return clock(ms)
            }
        } catch (_: Exception) {}
        return ""
    }

    class In(
        val cashflow: List<Doc>, sales: List<Doc>, val purchases: List<Doc>, val oldGold: List<Doc>, val mPayments: List<Doc>,
        val orders: List<Doc>, loans: List<Doc>, val schemes: List<Doc>, val jangads: List<Doc>, val customers: List<Doc>, val merchants: List<Doc>,
        val ctx: QuickDay.Ctx, val customSilverPurities: List<Map<String, Any?>>,
    ) { val sales = OldBook.sales(sales); val loans = OldBook.loans(loans) } // v171: purani book alag

    @Suppress("UNCHECKED_CAST")
    private fun L(v: Any?): List<Map<String, Any?>> = (v as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

    /** v114: line par tap = asli bill / order / girvi / grahak ("sale:ID", "order:ID", "loan:ID", "customer:ID") — quick.html pushLog ka href */
    private fun openOf(r: Map<String, Any?>, isCF: Boolean): String = when {
        isCF -> if (truthy(r["orderId"])) "order:" + js(r["orderId"]) else if (truthy(r["saleId"])) "sale:" + js(r["saleId"]) else if (truthy(r["customerId"])) "customer:" + js(r["customerId"]) else ""
        truthy(r["orderItems"]) || r["orderItems"] is List<*> -> if (truthy(r["id"])) "order:" + js(r["id"]) else ""
        r.containsKey("loanNo") || (r.containsKey("ledger") && r.containsKey("weight")) -> if (truthy(r["id"])) "loan:" + js(r["id"]) else ""
        truthy(r["orderId"]) -> "order:" + js(r["orderId"])
        r["items"] is List<*> && r.containsKey("grandTotal") && truthy(r["id"]) -> "sale:" + js(r["id"])
        else -> ""
    }

    fun compute(D: In, today: String, openingTotal: Double, closingTotal: Double): Out {
        val c0 = D.ctx
        val logs = LinkedHashMap<String, ArrayList<Line>>().also { m -> KEYS.forEach { m[it] = ArrayList() } }
        val printSum = HashMap<String, Double>()
        var sumJama = openingTotal; var sumNama = 0.0
        val cFlows = D.cashflow.map { HashMap<String, Any?>(it) }   // website in par alreadyHandled / _sameDayBillPart likhti hai
        val custById = D.customers.associateBy { S(it["id"]) }
        val merchById = D.merchants.associateBy { S(it["id"]) }
        fun custName(id: Any?) = custById[S(id)]?.let { js(it["name"]) } ?: "Walk-in"
        fun merchName(id: Any?) = merchById[S(id)]?.let { js(it["name"]) } ?: "Merchant"
        fun isSilver(p: Any?) = QuickDay.checkIsSilver(c0, p)
        fun isGold(i: Map<String, Any?>?) = QuickDay.isGold(c0, i)
        fun safeNet(i: Map<String, Any?>?) = QuickDay.safeNet(i)
        fun safeFine(i: Map<String, Any?>?): Double = if (i == null) 0.0 else pn(i.or("finalFineWt", "issuedFineWt", "fineWt", "fineWeight", "totalFineWeight", "fine", "fineGold", "fine_wt", "pureWt", "pureWeight"))

        var logTimeRec: Map<String, Any?>? = null
        class Mg(val idx: Int, var amt: Double, var cash: Double, var bank: Double)
        val logMerge = HashMap<String, Mg>()

        fun push(key: String, amt: Double, mid: String, right: String, split: String, isIn: Boolean, metal: List<Metal> = emptyList(), amtOverride: String? = null) {
            if (amt == 0.0 && metal.isEmpty() && amtOverride == null) return
            val rec = logTimeRec ?: emptyMap()
            val isCF = rec.containsKey("category") && (rec["type"] == "IN" || rec["type"] == "OUT") && rec.containsKey("mode")
            val mergeId = if ((isCF || truthy(rec["splitId"])) && amtOverride == null && metal.isEmpty() && (truthy(rec["orderId"]) || truthy(rec["saleId"]) || truthy(rec["splitId"])))
                key + "|" + (if (truthy(rec["orderId"])) "o" + js(rec["orderId"]) else if (truthy(rec["saleId"])) "s" + js(rec["saleId"]) else "p" + js(rec["splitId"])) else ""
            val list = logs[key]
            if (mergeId.isNotEmpty() && logMerge[mergeId] != null && list != null) {
                val mg = logMerge.getValue(mergeId)
                if (moneyType(rec["mode"]) == "bank") mg.bank += amt else mg.cash += amt
                mg.amt += amt
                val parts = ArrayList<String>(); if (mg.cash > 0) parts.add("₹${fmt(mg.cash)}*"); if (mg.bank > 0) parts.add("₹${fmt(mg.bank)}#")
                val ln = list[mg.idx]
                ln.amt = mg.amt; ln.amtText = "₹${fmt(mg.amt)}"; ln.split = if (parts.isNotEmpty()) "(${parts.joinToString(" + ")})" else ""
                if (key in PRINT) printSum[key] = (printSum[key] ?: 0.0) + amt
                if (isIn) sumJama += amt else sumNama += amt
                return
            }
            if (list != null) {
                if (mergeId.isNotEmpty()) { val mt = moneyType(rec["mode"]); logMerge[mergeId] = Mg(list.size, amt, if (mt == "bank") 0.0 else amt, if (mt == "bank") amt else 0.0) }
                list.add(Line(key, amt, amtOverride?.let { strip(it) } ?: "₹${fmt(amt)}", strip(mid), strip(right), split, metal.filter { it.v != 0.0 }, isIn, timeOf(logTimeRec), openOf(rec, isCF)))
            }
            if (key in PRINT && (amt > 0 || amtOverride != null)) printSum[key] = (printSum[key] ?: 0.0) + amt
            if (isIn) sumJama += amt else sumNama += amt
        }

        // ---------- orders ----------
        fun ogParts(o: Map<String, Any?>): List<Map<String, Any?>> {
            fun n(v: Any?) = Math.abs(pf(v))
            val cur = linkedMapOf<String, Any?>("value" to n(o.or("oldGoldValue", "oldGoldAmount", "oldGoldAmt")), "net" to n(o["oldGoldNet"]), "gross" to n(o["oldGoldGross"]), "stone" to n(o["oldGoldStone"]),
                "purity" to (o["oldGoldPurity"]?.takeIf { truthy(it) } ?: ""))
            val snap = o["oldGoldAtOrder"] as? Map<String, Any?>
            if (snap == null || !truthy(snap)) return listOf(LinkedHashMap(cur).also { it["date"] = o.or("orderDate", "date"); it["part"] = "order" })
            val parts = arrayListOf<Map<String, Any?>>(linkedMapOf("value" to n(snap["value"]), "net" to n(snap["net"]), "gross" to n(snap["gross"]), "stone" to n(snap["stone"]),
                "purity" to (snap["purity"]?.takeIf { truthy(it) } ?: cur["purity"]), "date" to o.or("orderDate", "date"), "part" to "order"))
            val dv = (cur["value"] as Double) - n(snap["value"]); val dn = (cur["net"] as Double) - n(snap["net"])
            if ((Math.abs(dv) >= 1 || Math.abs(dn) >= 0.0005) && truthy(o["billedDate"])) parts.add(linkedMapOf("value" to dv, "net" to dn, "gross" to (cur["gross"] as Double) - n(snap["gross"]),
                "stone" to (cur["stone"] as Double) - n(snap["stone"]), "purity" to cur["purity"], "date" to o["billedDate"], "part" to "bill"))
            return parts
        }
        fun ogIsSilver(purity: Any?): Boolean {
            val p = js(purity ?: "").uppercase()
            if (Regex("^[0-9.]+%$").matches(p)) return D.customSilverPurities.any { S(it["name"]).uppercase() == p }
            return isSilver(purity)
        }
        fun ogDetail(x: Map<String, Any?>): String {
            fun w(v: Any?) = f3(pf(v))
            var t = if (pf(x["gross"]) > 0 && pf(x["stone"]) > 0) "${w(x["gross"])} − ${w(x["stone"])} = ${w(x["net"])} g" else "${w(x["net"])} g"
            if (truthy(x["purity"])) t += " @ ${js(x["purity"])}"
            return t
        }
        fun invOf(o: Map<String, Any?>) = o["invoiceNo"]?.takeIf { truthy(it) }?.let { js(it) } ?: ("ORD-INV" + S(o["id"]).padStart(3, '0'))
        val gF = { v: Double -> "${f3(if (v > 0) v else 0.0)}gF" }

        for (o in D.orders) {
            if (S(o["status"]) == "cancelled" && truthy(o["oldGoldReturned"])) continue
            logTimeRec = o
            val oDate = day(o.or("orderDate", "date"))
            val cName = custName(o["customerId"])
            if (oDate == today && S(o["status"]) != "cancelled") {
                val itemN = o.or("itemName", "item", "description", "jobType")?.let { js(it) } ?: "Order"
                val ogPart = ogParts(o)[0]
                val ogAmt = ogPart["value"] as Double
                val ogWt = if (ogIsSilver(ogPart["purity"])) 0.0 else (ogPart["net"] as Double)
                val pays = L(o["payments"]); val paysIsArr = o["payments"] is List<*>
                val linked = cFlows.filter { c -> S(c["type"]?.takeIf { truthy(it) } ?: "OUT") == "IN" && same(c["date"], today) && (S(c["orderId"]) == S(o["id"]) || js(c["note"] ?: "").contains(S(o["id"]))) }
                val dated = if (paysIsArr) pays.filter { p -> truthy(p["date"]) && same(p["date"], oDate) } else emptyList()
                val advCash = when {
                    linked.isNotEmpty() -> linked.sumOf { Math.abs(pn(it["amount"])) }
                    dated.isNotEmpty() -> dated.sumOf { Math.abs(pn(it["amount"])) }
                    paysIsArr && pays.isNotEmpty() -> 0.0
                    else -> Math.abs(pn(o.or("advancePaid", "advanceAmount", "paidAmount") ?: 0))
                }
                val totalIn = advCash + ogAmt
                var matchedMode: Any? = "Cash"
                cFlows.forEach { c ->
                    if (!truthy(c["alreadyHandled"]) && same(c["date"], today)) {
                        val cat = lower(c["category"]); val note = lower(c["note"])
                        if (cat.contains("order") || note.contains("ord-")) {
                            val cAmt = Math.abs(pn(c["amount"]))
                            if (note.contains(S(o["id"])) || S(c["orderId"]) == S(o["id"]) || (cAmt == advCash && !truthy(c["orderId"]))) { c["alreadyHandled"] = true; matchedMode = c["mode"]?.takeIf { truthy(it) } ?: matchedMode }
                        }
                    }
                }
                if (totalIn > 0) {
                    val dayPays: List<Map<String, Any?>>? = if (paysIsArr) pays.filter { p -> truthy(p["date"]) && same(p["date"], oDate) } else null
                    val spl = splitStr(dayPays, matchedMode, advCash, totalIn)
                    val lbl = if (ogAmt > 0) (if (advCash > 0) "Adv ${rsRound(advCash)} + Purana sona ${rsRound(ogAmt)}" else "Purana sona ${rsRound(ogAmt)} (paisa nahi)") else "Advance"
                    push("Order In", totalIn, "$cName - $itemN", lbl, spl, true)
                }
                if (ogAmt > 0) push("OldGold", ogAmt, "$cName (${invOf(o)})", "Order OG: ${ogDetail(ogPart)}", "", false, if (ogWt > 0) listOf(Metal(ogWt, "Old")) else emptyList())
            }
            ogParts(o).filter { it["part"] == "bill" && same(it["date"], today) }.forEach { x ->
                val inv = invOf(o)
                val wt = if (ogIsSilver(x["purity"])) 0.0 else (x["net"] as Double)
                val v = x["value"] as Double
                if (v > 0) {
                    push("Order In", v, "$cName - $inv", "Bill me Purana sona ${rsRound(v)}", "", true)
                    push("OldGold", v, "$cName ($inv)", "Bill me OG: ${ogDetail(x)}", "", false, if (wt > 0) listOf(Metal(wt, "Old")) else if (wt < 0) listOf(Metal(wt, "Old")) else emptyList())
                } else if (v < 0) {
                    push("Order In", v, "$cName - $inv", "Bill me Purana sona kam", "", true)
                    push("OldGold", v, "$cName ($inv)", "Bill me OG kam", "", false, if (wt != 0.0) listOf(Metal(wt, "Old")) else emptyList())
                }
            }
            if (S(o["status"]) == "cancelled") continue
            var kRaw = o.or("karigarName", "karigar")?.let { js(it) } ?: (if (truthy(o["karigarId"])) merchName(o["karigarId"]) else null) ?: (if (truthy(o["merchantId"])) merchName(o["merchantId"]) else "Karigar")
            if (kRaw == "Walk-in" || kRaw == "Merchant") kRaw = "Karigar"
            val kName = "$kRaw (Karigar)"
            if (isGold(o)) {
                if (S(o["jobType"]) == "Repair") {
                    val rm = o["repairMeta"] as? Map<String, Any?>
                    val shopIssued = pn(rm?.or("shopIssuedWt", "shopGoldIssued")); val returnedRaw = pn(rm?.or("rawReturned", "rawMetalReturned"))
                    val fIssue = safeFine(rm).takeIf { it != 0.0 } ?: pn(rm?.or("fineIssued", "issuedFineWt"))
                    val iDate = rm?.get("issuedDate")?.takeIf { truthy(it) } ?: o["orderDate"]
                    if (same(iDate, today) && shopIssued > 0) push("Vyapari Diya", 0.0, kName, "Repair Metal Issued", "", false, listOf(Metal(shopIssued, "NET")), gF(fIssue))
                    val aDate = rm?.get("auditDate")?.takeIf { truthy(it) } ?: o["orderDate"]
                    if (same(aDate, today) && returnedRaw > 0) { val fRet = pn(rm?.or("fineReturned", "returnedFineWt")); push("Vyapari Aaya", 0.0, kName, "Repair Metal Recv", "", true, listOf(Metal(returnedRaw, "NET")), gF(fRet)) }
                } else {
                    val kiw = pn(o.or("issuedGrossWt", "assignedWt", "karigarWt", "mixMetalWt"))
                    val fIssue = pn(o.or("issuedFineWt", "fineWt", "fineWeight", "expectedFine"))
                    if (same(o["orderDate"], today) && kiw > 0) {
                        val wtDesc = "${o["issuedGrossWt"]?.takeIf { truthy(it) }?.let { js(it) } ?: js(kiw)}g + Wst"
                        push("Vyapari Diya", 0.0, kName, "Metal Issue ($wtDesc)", "", false, listOf(Metal(kiw, "NET")), gF(fIssue))
                    }
                    val recv = pn(o["finalNet"])
                    val fRecv = safeFine(o).takeIf { it != 0.0 } ?: pn(o.or("finalFine", "fineNet", "totalFineWeight", "receivedFine"))
                    if (same(o["orderDate"], today) && recv > 0 && S(o["status"]) in setOf("completed", "ready", "billed", "delivered"))
                        push("Vyapari Aaya", 0.0, kName, "Order Metal Recv", "", true, listOf(Metal(recv, "NET")), gF(fRecv))
                }
            }
        }

        // ---------- sales ----------
        // Lock din ka bill aaj badla / cancel hua: wapasi aaj ke page par (Jama = Nama, galla nahi badalta)
        D.sales.forEach { s -> BillHist.lines(s, today) { id -> custById[S(id)]?.let { js(it["name"]) } }.forEach { l ->
            logTimeRec = l.rec
            push(l.key, l.amt, l.mid, l.right, "", l.isIn)
        } }
        for (s in D.sales.map { BillHist.view(it) }.filter { S(it["status"]) != "cancelled" && same(it["date"], today) }) {
            logTimeRec = s
            if (js(s.or("jobType", "type") ?: "").lowercase().contains("repair")) continue
            val advance = Math.abs(pn(s["advanceAmount"] ?: 0))
            val isOrderBill = advance > 0 || js(s.or("jobType", "orderType") ?: "").lowercase().contains("order")
            val cName = s["customerName"]?.takeIf { truthy(it) }?.let { js(it) } ?: custName(s["customerId"])
            var curUdh = Math.max(0.0, pn(s["pendingAmount"]))
            val pays = L(s["payments"])
            // v182: minus baaki = grahak ko DENA (udhari nahi). "Khaate me jama" wala hissa bhi yahin (website quick.html hubahu)
            val denaBaaki = Math.max(0.0, -pn(s["pendingAmount"]))
            val khaateJama = denaBaaki + pays.filter { p -> S(p["mode"]) == "Advance" && pn(p["amount"]) < 0 && same(p["date"]?.takeIf { truthy(it) } ?: s["date"], today) }.sumOf { -pn(it["amount"]) }
            val laterPaid = pays.filter { p -> truthy(p["date"]) && day(p["date"]) > today }.sumOf { Math.abs(pn(it["amount"])) }
            curUdh += laterPaid
            if (isOrderBill) {
                var paidToday = 0.0
                cFlows.forEach { c ->
                    if (same(c["date"], today) && c["type"] != "OUT") {
                        val cat = lower(c["category"]); val note = lower(c["note"])
                        val isU = cat.contains("udhari") || note.contains("udhari") || cat.contains("due") || note.contains("due") || cat.contains("outstanding")
                        var m = false
                        if (truthy(c["saleId"]) && S(c["saleId"]) == S(s["id"])) m = true
                        else if (truthy(s["invoiceNo"]) && note.contains(S(s["invoiceNo"]).lowercase())) m = true
                        else if (truthy(c["orderId"]) && S(c["orderId"]) == S(s["orderId"]?.takeIf { truthy(it) } ?: s["id"])) m = true
                        if (isU && m) paidToday += Math.abs(pn(c["amount"]))
                    }
                }
                val orig = curUdh + paidToday
                if (orig > 0) { push("Order In", orig, cName, "Order Bill (Udhari)", "", true); push("SaleDueGiven", orig, cName, "Order Udhari", "", false) }
                continue
            }
            val udhari = curUdh
            val rawPaid = pn(s["paidAmount"]) // v108: bill par wapas diya paisa (minus) minus hi gino, website quick.html jaisa
            val paid = if (rawPaid < 0) rawPaid else Math.max(0.0, rawPaid - laterPaid)
            val og = Math.abs(pn(s["oldGoldDeduction"]))
            cFlows.forEach { c ->
                if (!truthy(c["alreadyHandled"]) && same(c["date"], today)) {
                    val cat = lower(c["category"]); val note = lower(c["note"])
                    var m = false
                    if (truthy(c["saleId"]) && S(c["saleId"]) == S(s["id"])) m = true
                    else if (truthy(c["refId"]) && S(c["refId"]) == S(s["id"])) m = true
                    else if (truthy(s["invoiceNo"]) && note.contains(S(s["invoiceNo"]).lowercase())) m = true
                    else if (note.contains(S(s["id"]).lowercase())) m = true
                    if (m) {
                        val rec = cat.contains("udhari") || note.contains("due payment")
                        if (!rec && (cat.contains("sale") || note.contains("bill") || note.contains("inv:") || note.contains("inv-") || cat.contains("bikri") || cat.contains("reversal"))) c["alreadyHandled"] = true
                    }
                }
            }
            cFlows.forEach { c ->
                if (!same(c["date"], today) || S(c["type"]?.takeIf { truthy(it) } ?: "OUT") != "IN") return@forEach
                var part = 0.0
                val ss = c["settledSales"] as? List<*>
                if (ss != null && ss.isNotEmpty()) ss.forEach { x -> val xm = x as? Map<*, *>; if (xm != null && S(xm["saleId"]) == S(s["id"])) part += Math.abs(pn(xm["amount"])) }
                else if (truthy(c["saleId"]) && S(c["saleId"]) == S(s["id"])) part = Math.abs(pn(c["amount"]))
                if (part > 0) c["_sameDayBillPart"] = pf(c["_sameDayBillPart"]) + part
            }
            val items = L(s["items"])
            val itemNameOnly = if (items.isNotEmpty()) (items[0].or("category", "name", "barcode")?.let { js(it) } ?: "undefined") else "Item"
            var netSold = 0.0; var oldWt = 0.0
            items.forEach { i -> if (truthy(i["isOldGold"])) { if (!isSilver(i["purity"])) oldWt += pf(i["weight"]) } else netSold += safeNet(i) }
            val jamaAmt = paid + udhari + og - denaBaaki
            val asliPay = pays.filter { S(it["mode"]) != "Advance" }
            val sm = if (truthy(s["salesmanName"])) js(s["salesmanName"]) else null
            if (jamaAmt > 0) push("Sale", jamaAmt, "$cName - $itemNameOnly", sm?.let { "Salesman: $it" } ?: "", splitStr(if (s["payments"] is List<*>) asliPay else null, s["mode"], if (pays.isNotEmpty() && asliPay.isEmpty()) 0.0 else paid, jamaAmt), true, listOf(Metal(-netSold, "Net")))
            else if (netSold > 0) push("Sale", 0.0, "$cName - $itemNameOnly", sm?.let { "Delivered · Salesman: $it" } ?: "Delivered", "", true, listOf(Metal(-netSold, "Net")), "₹0")
            if (udhari > 0) push("SaleDueGiven", udhari, cName, "Udhari", "", false)
            if (khaateJama > 0) push("Other In", khaateJama, cName, "Khaate me jama (dena hai)", "", true)
            if (og > 0) push("OldGold", og, cName, "Bill Exch", "", false, if (oldWt > 0) listOf(Metal(oldWt, "Old")) else emptyList())
        }

        // ---------- purchases ----------
        for (p in ParchiGroup.merge(D.purchases.filter { same(it["date"], today) })) { // v113: ek parchi ek line
            logTimeRec = p
            val mName = merchName(p["merchantId"])
            if (js(p["category"] ?: "").contains("Jobwork")) continue
            if (S(p["type"]) == "Rate Cut (Settlement)") continue   // bhav kata: Jama/Nama me nahi
            val gross = Math.abs(pn(p.or("totalAmount", "grandTotal"))); val due = Math.abs(pn(p.or("pendingAmount", "dueAmount"))); val paid = Math.abs(pn(p.or("paidAmount", "advanceAmount")))
            val its = L(p["items"])
            var itemStr = if (its.isNotEmpty()) S(its[0]["category"]) else "Stock"
            var netB = 0.0
            val expl = pn(p.or("totalWeight", "totalNetWeight", "totalNetWt"))
            val det = L(p["itemDetails"])
            if (expl > 0) netB = expl
            else if (det.isNotEmpty()) det.forEach { i -> if (isGold(i)) netB += safeNet(i) }
            else {
                val rg = pn(p.or("totalGrossWeight", "totalGrossWt", "grossWt", "grossWeight")); val rs = pn(p.or("totalStoneWeight", "totalStoneWt", "stoneWt", "stoneWeight"))
                netB = if (rg > 0) rg - rs else pn(p.or("weight", "netWt", "netWeight"))
            }
            var actual = pn(p.or("totalNetWeight", "totalWeight", "totalGrossWeight", "grossWt"))
            if (actual == 0.0) actual = netB
            val dispPur = p.or("purity", "averagePurity")?.let { js(it) } ?: (if (det.isNotEmpty()) S(det[0]["purity"]) else "24K / Fine")
            val mathDesc = "<br>Act Wt: ${f3(actual)}g × Purity: $dispPur"
            itemStr += mathDesc
            if (paid > 0) cFlows.forEach { c ->
                if (!truthy(c["alreadyHandled"]) && same(c["date"], today)) {
                    val cat = lower(c["category"]); val note = lower(c["note"])
                    val pRef = "pur-" + S(p["purchaseNo"]?.takeIf { truthy(it) } ?: p["id"]).lowercase()
                    val isThis = ParchiGroup.owns(p, c) || S(c["purchaseId"] ?: "") == S(p["id"]) || Regex("\\b" + Regex.escape(pRef) + "\\b").containsMatchIn(note) // v113
                    val other = (truthy(c["purchaseId"]) && S(c["purchaseId"]) !in ParchiGroup.ids(p)) || truthy(c["orderId"]) || truthy(c["saleId"])
                    if (isThis || (!other && Math.abs(pn(c["amount"])) == paid && (cat.contains("purchase") || note.contains("pur-") || cat.contains("khareedi") || cat.contains("vyapari")))) c["alreadyHandled"] = true
                }
            }
            val pPays = if (p["payments"] is List<*>) L(p["payments"]) else null
            val pMode = p.or("paymentMode", "mode")
            if (gross > 0) push("Purchase", gross, mName, itemStr, splitStr(pPays, pMode, paid, gross), false, listOf(Metal(netB, "Net")))
            else if (paid > 0) push("Vyapari Diya", paid, mName, "Unfixed Adv$mathDesc", splitStr(pPays, pMode, paid, paid), false, listOf(Metal(netB, "Net")))
            else {
                val dbl = D.mPayments.any { mp -> S(mp["goldType"]) != "fixed" && same(mp["date"], today) && pn(mp["gold"]) == netB && S(mp["merchantId"]) == S(p["merchantId"]) }
                if (!dbl && netB > 0) push("Vyapari Aaya", 0.0, mName, "Unfixed Metal Recv$mathDesc", "", true, listOf(Metal(netB, "Net")), gF(safeFine(p)))
            }
            if (due > 0) push("PurchaseDue", due, mName, "Credit", "", true)
        }

        // ---------- vyapari payments ----------
        for (mp in D.mPayments) {
            if (!same(mp["date"], today)) continue
            logTimeRec = mp
            val mName = mp["merchantName"]?.takeIf { truthy(it) }?.let { js(it) } ?: merchName(mp["merchantId"])
            if (isGold(mp)) {
                val net = pn(mp["gold"])
                if (S(mp["goldType"]) != "fixed" && net > 0) {
                    val actual = pn(mp["originalGrossWt"]).takeIf { it != 0.0 } ?: net
                    var dp = mp["purity"]?.takeIf { truthy(it) }?.let { js(it) } ?: "Fine"
                    if (!truthy(mp["purity"]) && actual > net) dp = java.math.BigDecimal(net / actual * 100).setScale(1, java.math.RoundingMode.HALF_UP).toPlainString() + "%"
                    val mathDesc = "<br>Act Wt: ${f3(actual)}g × Purity: $dp"
                    val bc = if (truthy(mp["inventoryBarcode"])) js(mp["inventoryBarcode"]) + " " else ""
                    val action = if (S(mp["paymentType"]) == "OUT") "Unfixed Paid" else "Unfixed Recv"
                    val mpDesc = "$bc$action <br>Wt: ${f3(actual)}g | Tounch: $dp"
                    if (S(mp["paymentType"]) == "OUT") push("Vyapari Diya", 0.0, mName, "Paid Unfixed$mathDesc<br>$mpDesc", "", false, listOf(Metal(net, "NET")), "${f3(net)}gF")
                    else push("Vyapari Aaya", 0.0, mName, "Recv Unfixed$mathDesc<br>$mpDesc", "", true, listOf(Metal(net, "NET")), "${f3(net)}gF")
                }
            }
            val cashAmt = Math.abs(pn(mp.or("cash", "amount", "cashAmount", "paidAmount")))
            if (cashAmt > 0) {
                var mm: Any? = mp.or("mode", "paymentMode") ?: "Cash"
                cFlows.forEach { c ->
                    if (!truthy(c["alreadyHandled"]) && same(c["date"], today)) {
                        val cAmt = Math.abs(pn(c["amount"])); val cat = lower(c["category"]); val note = lower(c["note"])
                        if (cAmt == cashAmt && (S(c["refId"]) == S(mp["id"]) || cat.contains("merchant") || cat.contains("vyapari") || note.contains("settlement") || note.contains("merchant") ||
                                note.contains("vyapari") || S(c["merchantId"]) == S(mp["merchantId"]) || note.contains(S(mp["id"])))) { c["alreadyHandled"] = true; if (truthy(c["mode"])) mm = c["mode"] }
                    }
                }
                val spl = splitStr(if (mp["payments"] is List<*>) L(mp["payments"]) else null, mm, cashAmt, cashAmt)
                if (S(mp["paymentType"]) == "IN") push("Vyapari Aaya", cashAmt, mName, mp["note"]?.takeIf { truthy(it) }?.let { js(it) } ?: "Recv", spl, true)
                else push("Vyapari Diya", cashAmt, mName, mp["note"]?.takeIf { truthy(it) }?.let { js(it) } ?: "Paid", spl, false)
            }
        }

        // ---------- girvi ----------
        val loanRx = Regex("\\b(?:loan|girvi)\\s*#\\s*([\\w-]+)", RegexOption.IGNORE_CASE)
        fun loanRef(c: Map<String, Any?>): String? = (loanRx.find(js(c["note"] ?: "")) ?: loanRx.find(js(c["category"] ?: "")))?.groupValues?.get(1)?.lowercase()
        fun isThisLoan(c: Map<String, Any?>, l: Map<String, Any?>): Boolean { val r = loanRef(c); return r != null && (r == S(l["id"]).lowercase() || (l["loanNo"] != null && r == S(l["loanNo"]).lowercase())) }
        fun otherLinked(c: Map<String, Any?>, l: Map<String, Any?>) = truthy(c["orderId"]) || truthy(c["saleId"]) || truthy(c["merchantId"]) || ((c["settledSales"] as? List<*>)?.isNotEmpty() == true) || (loanRef(c) != null && !isThisLoan(c, l))
        for (l in D.loans) {
            logTimeRec = l
            val cN = "${custName(l["customerId"])} [L-${S(l["id"])}]"
            val itemN = l.or("description", "itemName", "item")?.let { js(it) } ?: "Item"
            if (same(l["date"], today)) {
                val amt = Math.abs(pn(l["amount"]))
                if (amt > 0) {
                    var gC = 0.0; var gB = 0.0
                    cFlows.forEach { c ->
                        if (!truthy(c["alreadyHandled"]) && same(c["date"], today)) {
                            val cAmt = Math.abs(pn(c["amount"])); val cat = lower(c["category"]); val note = lower(c["note"])
                            var t = S(c["type"]?.takeIf { truthy(it) } ?: "OUT"); if (pn(c["amount"]) < 0 && c["type"] == "IN") t = "OUT"
                            val topUp = cat.contains("top-up") || cat.contains("top up") || note.contains("extra money")
                            if (t == "OUT" && !topUp && !otherLinked(c, l)) {
                                if (isThisLoan(c, l) || (cAmt == amt && (cat.contains("loan") || cat.contains("girvi") || note.contains("loan") || note.contains("girvi") || note.contains(S(l["id"]))))) {
                                    c["alreadyHandled"] = true; if (moneyType(c["mode"]) == "bank") gB += cAmt else gC += cAmt
                                }
                            }
                        }
                    }
                    val gp = ArrayList<String>(); if (gC > 0) gp.add("₹${fmt(gC)}*"); if (gB > 0) gp.add("₹${fmt(gB)}#")
                    push("Girvi Diya", amt, cN, "$itemN ${f3(Math.abs(pn(l["weight"])))}g", if (gp.isNotEmpty()) "(${gp.joinToString(" + ")})" else "(₹${fmt(amt)}*)", false)
                }
            }
            val lp = L(l["payments"])
            if (lp.isNotEmpty()) lp.filter { same(it["date"], today) }.forEach { p ->
                logTimeRec = p
                val intA = Math.abs(pn(p["interestPaid"])); val prin = Math.abs(pn(p["principalPaid"])); val tot = Math.abs(pn(p.or("totalAmount", "amount")))
                val cA = Math.abs(pn(p["cashAmount"])); val bA = Math.abs(pn(p["bankAmount"]))
                if (tot == 0.0) return@forEach
                val sp = ArrayList<String>(); if (cA > 0) sp.add("${fmt(cA)}*"); if (bA > 0) sp.add("${fmt(bA)}#")
                val splT = if (sp.isNotEmpty()) "(${sp.joinToString(" + ")})" else "(₹${fmt(tot)}*)"
                val last = p === lp[lp.size - 1]
                val prinLabel = if (S(l["status"]) == "closed" && last) "Chhudaya" else "Jama Pete"
                val byS = if (truthy(p["by"])) " · Salesman: ${js(p["by"])}" else ""
                if (intA > 0 || prin > 0) {
                    val gl = if (prin > 0) prinLabel else "Byaaj"
                    val gp = ArrayList<String>(); if (intA > 0) gp.add("${fmt(intA)}i"); if (prin > 0) gp.add("${fmt(prin)}p")
                    push("Girvi Chhudaya", intA + prin, cN, "<b>$gl</b>$byS <br>${gp.joinToString(" + ")}", splT, true)
                } else if (tot > 0) push("Girvi Chhudaya", tot, cN, "Byaaj / Jama$byS", splT, true)
                cFlows.forEach { c ->
                    if (!truthy(c["alreadyHandled"]) && same(c["date"], today)) {
                        val fa = Math.abs(pn(c["amount"])); val cat = lower(c["category"]); val note = lower(c["note"])
                        var t = S(c["type"]?.takeIf { truthy(it) } ?: "OUT"); if (pn(c["amount"]) < 0 && c["type"] == "IN") t = "OUT"
                        val am = fa == tot || (cA > 0 && fa == cA) || (bA > 0 && fa == bA)
                        if (t == "IN" && am && !otherLinked(c, l)) {
                            if (isThisLoan(c, l) || cat.contains("loan") || cat.contains("girvi") || cat.contains("byaaj") || note.contains("loan") || note.contains("girvi") || note.contains(S(l["id"]))) c["alreadyHandled"] = true
                        }
                    }
                }
            }
        }

        // ---------- jangad ----------
        try {
            val jSil = { i: Map<String, Any?> -> if (truthy(i["metal"])) js(i["metal"]).lowercase() == "silver" else (Regex("SIL|CHANDI|92\\.5|99\\.9", RegexOption.IGNORE_CASE).containsMatchIn(js(i["purity"] ?: "")) || js(i["barcode"] ?: "").uppercase().startsWith("SIL")) }
            val jw = { a: List<Map<String, Any?>> -> a.sumOf { pf(it["wt"]) } }
            val jtags = { a: List<Map<String, Any?>>, sign: Int -> val g = jw(a.filter { !jSil(it) }); val s = jw(a.filter(jSil)); val t = ArrayList<Metal>(); if (g != 0.0) t.add(Metal(sign * g, "Jangad Sona")); if (s != 0.0) t.add(Metal(sign * s, "Jangad Chaandi")); t }
            val jamt = { a: List<Map<String, Any?>> -> val g = jw(a.filter { !jSil(it) }); val s = jw(a.filter(jSil)); listOf(if (g != 0.0) f3(g) + "g" else "", if (s != 0.0) f3(s) + "g Ch" else "").filter { it.isNotEmpty() }.joinToString(" + ") }
            val jtxt = { a: List<Map<String, Any?>> -> a.joinToString(", ") { i -> S(i["name"]) + (if (truthy(i["barcode"])) " " + js(i["barcode"]) else "") + (if (truthy(i["purity"])) " " + js(i["purity"]) else "") } }
            for (j in D.jangads) {
                val isL = S(j["dir"]) == "liya"
                val items = L(j["items"])
                val nm = "${S(j["party"])} (${S(j["no"])})"
                logTimeRec = if (S(j["date"]) == today) mapOf("date" to j["createdAt"]) else null
                if (S(j["date"]) == today && items.isNotEmpty()) push(if (isL) "JangadIn" else "JangadOut", 0.0, nm, "${if (isL) "Jangad liya" else "Jangad diya"}: ${jtxt(items)}", "", isL, jtags(items, if (isL) 1 else -1), jamt(items))
                logTimeRec = null
                val back = items.filter { S(it["status"]) == "returned" && S(it["closedDate"]) == today }
                if (back.isNotEmpty()) push(if (isL) "JangadOut" else "JangadIn", 0.0, nm, "${if (isL) "Jangad wapas diya" else "Jangad wapas aaya"}: ${jtxt(back)}", "", !isL, jtags(back, if (isL) -1 else 1), jamt(back))
                val kept = items.filter { S(it["status"]) == "kept" && S(it["closedDate"]) == today }
                if (kept.isNotEmpty()) push(if (isL) "JangadIn" else "JangadOut", 0.0, nm, "${if (isL) "Jangad ka maal humne rakh liya (Purchase)" else "Jangad ka maal unhone rakh liya (Sale)"}: ${jtxt(kept)}", "", isL, emptyList(), jamt(kept))
            }
        } catch (_: Exception) {}

        // ---------- karigar ko sona / karigar se maal ----------
        try { karigarIssues(D, today, ::custName).forEach { x ->
            push("KarigarOut", 0.0, "${x["karigar"]} • ${x["inv"]} ${x["cust"]}", "${x["purity"]?.takeIf { truthy(it) } ?: ""} • ${S(x["source"])}", "", false,
                listOf(Metal(-(x["gross"] as Double), if (x["silver"] == true) "Chandi" else if (x["fromOld"] == true) "Old" else "")), if (x["silver"] == true) "KARIGAR (CHANDI)" else "KARIGAR")
        } } catch (_: Exception) {}
        try { karigarReceipts(D, today, ::custName).forEach { x ->
            logTimeRec = x["rec"] as? Map<String, Any?>
            val sv = x["silver"] == true
            push("KarigarIn", 0.0, "${x["karigar"]} • ${x["inv"]} ${x["cust"]}", "${x["desc"]}" + (if (truthy(x["note"])) "<br>${x["note"]}" else ""), "", true,
                listOf(Metal(x["net"] as Double, if (sv) "Chandi Maal" else "Maal")), "JAMA ${f3(x["fine"] as Double)}g${if (sv) " Chandi F" else "F"}")
        } } catch (_: Exception) {}

        // ---------- purana sona / refinery ----------
        val posOg = ArrayList<Triple<String, Double, Pair<Double, String>>>()
        D.sales.forEach { s -> if (S(s["status"]) == "cancelled") return@forEach
            val cu = custById[S(s["customerId"])]
            L(s["items"]).forEach { i -> if (truthy(i["isOldGold"])) posOg.add(Triple(js(s["date"] ?: "").split("T")[0], pf(i["weight"]), Math.abs(pf(i["total"])) to (cu?.let { js(it["name"]) } ?: "Unknown"))) } }
        for (d in D.oldGold.filter { same(it["date"], today) }) {
            logTimeRec = d
            val isSilv = if (truthy(d["metal"])) S(d["metal"]) == "Silver" else isSilver(d["purity"])
            val type = S(d["type"])
            if (type == "KARIGAR_ISSUE") continue
            if (type == "MELT") {
                if (isSilv) continue
                val sent = pf(d["sentWt"]); val ret = pf(d.or("returnWt", "receivedWt")); val cut = pf(d["cutWt"]); val loss = pf(d["lossWt"])
                val bar = Math.max(0.0, ret - cut)
                val ref = "Refinery #${S(d["batchNo"]?.takeIf { truthy(it) } ?: d["id"])}"
                if (sent > 0) {
                    if (loss > 0) {
                        val conv = Math.max(0.0, sent - loss)
                        if (conv > 0) push("MeltOut", 0.0, ref, "Melt Sent", "", false, listOf(Metal(-conv, "Old")), "SENT")
                        push("MeltOut", 0.0, ref, "Melting Loss", "", false, listOf(Metal(-loss, "Old")), "LOSS")
                    } else push("MeltOut", 0.0, ref, "Melt Sent", "", false, listOf(Metal(-sent, "Old")), "SENT")
                }
                if (bar > 0) push("MeltIn", 0.0, "Refinery (${d["barcode"]?.takeIf { truthy(it) }?.let { js(it) } ?: ("#" + S(d["id"]))})", "Bar Recv (${d["purity"]?.takeIf { truthy(it) }?.let { js(it) } ?: "Pending"})", "", true, listOf(Metal(bar, "Mix")), "BAR")
            } else if (type == "BUY") {
                val cu = custById[S(d["customerId"])]; val cn = cu?.let { js(it["name"]) } ?: "Unknown"
                val ds = js(d["date"] ?: "").split("T")[0]
                val wt = pf(d["netWt"]); val amt = Math.abs(pf(d["amount"]))
                val dup = posOg.any { it.first == ds && it.second == wt && it.third.first == amt && it.third.second == cn }
                if (dup || truthy(d["saleId"]) || truthy(d["isPos"])) continue
                if (amt > 0) {
                    // v180: website ki split kharid (Cash + UPI) - har mode ki cashflow isi kharid ki, do baar na dikhe
                    val ogPays = L(d["payments"]).takeIf { it.size > 1 }
                    cFlows.forEach { cf ->
                        if (!truthy(cf["alreadyHandled"]) && same(cf["date"], today)) {
                            val cat = lower(cf["category"]); val note = lower(cf["note"])
                            if (ogPays != null && S(cf["oldGoldId"]) == S(d["id"])) { cf["alreadyHandled"] = true }
                            else if (Math.abs(pn(cf["amount"])) == amt && (cat.contains("old") || note.contains("ref #${S(d["id"])}"))) { cf["alreadyHandled"] = true }
                        }
                    }
                    push("OldGold", amt, cn, d["description"]?.takeIf { truthy(it) }?.let { js(it) } ?: "Direct Buy", splitStr(ogPays, d["mode"], amt, amt), false, if (!isSilv && wt > 0) listOf(Metal(wt, "Old")) else emptyList())
                }
            }
        }

        // ---------- BC ----------
        for (sch in D.schemes) {
            logTimeRec = sch
            val title = "${custName(sch["customerId"])} [BC-${S(sch["id"])}]"
            val pays = (sch["payments"]?.takeIf { truthy(it) } ?: sch["installments"]).let { L(it) }
            pays.filter { same(it["date"], today) }.forEach { p ->
                logTimeRec = p
                val a = Math.abs(pn(p.or("amount", "paidAmount", "totalAmount")))
                if (a > 0) {
                    push("BC In", a, title, "Inst.", splitStr(listOf(p), p.or("mode", "paymentMode") ?: "Cash", a, a), true)
                    cFlows.forEach { c ->
                        if (!truthy(c["alreadyHandled"]) && same(c["date"], today)) {
                            val cat = lower(c["category"]); val note = lower(c["note"])
                            if ((cat.contains("scheme") || note.contains("sch-") || cat.contains("bc ")) && Math.abs(pn(c["amount"])) == a) c["alreadyHandled"] = true
                        }
                    }
                }
            }
        }

        // ---------- bachi cashbook entry ----------
        fun generic(v: Any?): Boolean { if (!truthy(v)) return true; val s = js(v).trim().lowercase(); return s == "cash buy" || s == "walk-in" || s == "customer" || s == "udhari" || s == "due payment" || s.startsWith("payment for") }
        fun savedCust(c: Map<String, Any?>): String {
            if (truthy(c["customerId"])) { val cu = custById[S(c["customerId"])]; if (cu != null && truthy(cu["name"]) && !generic(cu["name"])) return js(cu["name"]).trim() }
            if (truthy(c["customerName"]) && !generic(c["customerName"])) return js(c["customerName"]).trim()
            if (truthy(c["partyName"]) && !generic(c["partyName"])) return js(c["partyName"]).trim()
            val ids = listOf(c["saleId"], c["refId"], c["billId"], c["orderId"]).filter { truthy(it) }.map { js(it).lowercase() }
            for (lid in ids) {
                val sale = D.sales.firstOrNull { S(it["id"]).lowercase() == lid || (truthy(it["invoiceNo"]) && js(it["invoiceNo"]).lowercase() == lid) }
                if (sale != null) {
                    val sc = if (truthy(sale["customerId"])) custById[S(sale["customerId"])] else null
                    val nm = if (sc != null && truthy(sc["name"])) sc["name"] else sale["customerName"]
                    if (truthy(nm) && !generic(nm)) return js(nm).trim()
                }
                val ord = D.orders.firstOrNull { S(it["id"]).lowercase() == lid || (truthy(it["invoiceNo"]) && js(it["invoiceNo"]).lowercase() == lid) }
                if (ord != null) { val oc = if (truthy(ord["customerId"])) custById[S(ord["customerId"])] else null; if (oc != null && truthy(oc["name"]) && !generic(oc["name"])) return js(oc["name"]).trim() }
            }
            return ""
        }
        fun savedMerch(c: Map<String, Any?>): String {
            val mId = c.or("merchantId", "merchant_id", "partyId", "party_id", "ledgerId", "ledger_id", "accountId", "userId")
            if (mId != null) { val m = merchById[S(mId)]; if (m != null && truthy(m["name"])) return js(m["name"]).trim() }
            val saved = c.or("merchantName", "merchant_name", "partyName", "party_name", "party", "ledgerName", "name") ?: ""
            if (truthy(saved) && !generic(saved) && js(saved).trim().lowercase() != "merchant") return js(saved).trim()
            val ids = ArrayList<String>()
            if (truthy(c["refId"])) ids.add(js(c["refId"]))
            if (truthy(c["note"])) Regex("(?:#|\\bid\\b)\\s*[:\\-]?\\s*([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE).find(js(c["note"]))?.groupValues?.get(1)?.let { ids.add(it) }
            for (pid in ids) {
                val mp = D.mPayments.firstOrNull { S(it["id"]) == pid } ?: continue
                val m2 = if (truthy(mp["merchantId"])) merchById[S(mp["merchantId"])] else null
                val n2 = mp["merchantName"]?.takeIf { truthy(it) }?.let { js(it) } ?: m2?.get("name")?.takeIf { truthy(it) }?.let { js(it) } ?: ""
                if (n2.isNotEmpty() && n2.trim().lowercase() != "merchant") return n2.trim()
            }
            return ""
        }
        val isAdj = { c: Map<String, Any?> -> truthy(c["isCashMilanAdj"]) || lower(c["category"]).contains("cash milan") || lower(c["note"]).contains("[cash-milan-adj]") }
        for (c in cFlows.filter { same(it["date"], today) && !truthy(it["alreadyHandled"]) }) {
            logTimeRec = c
            var amt = Math.abs(pn(c["amount"]))
            if (amt == 0.0 || moneyType(c["mode"]) == "none") continue
            val cat = lower(c["category"]); val note = lower(c["note"])
            var type = S(c["type"]?.takeIf { truthy(it) } ?: "OUT"); if (pn(c["amount"]) < 0 && c["type"] == "IN") type = "OUT"
            var spl = splitStr(null, c["mode"], amt, amt)
            val noteRaw = if (truthy(c["note"])) js(c["note"]) else null
            if (isAdj(c)) {
                val t = noteRaw?.replace("[CASH-MILAN-ADJ]", "")?.trim() ?: S(c["category"])
                if (type == "IN") push("Other In", amt, t, "रोकड़ मिलान (Excess)", spl, true) else push("Other Out", amt, t, "रोकड़ मिलान (Shortage)", spl, false)
                continue
            }
            if (cat.contains("contra") || note.contains("contra-")) {
                val t = noteRaw?.split("[Ref:")?.get(0)?.trim() ?: "Bank Contra"
                if (type == "IN") push("Other In", amt, t, "Contra In", spl, true) else push("Other Out", amt, t, "Contra Out", spl, false)
                continue
            }
            val isVy = cat.contains("vyapari") || cat.contains("merchant") || note.contains("settlement") || note.contains("vyapari") || note.contains("merchant") || truthy(c["merchantId"]) || truthy(c["merchant_id"]) || truthy(c["merchantName"])
            val isTopUp = cat.contains("top-up") || cat.contains("top up") || note.contains("extra money")
            val lm = if (!isVy) (Regex("\\b(?:loan|girvi)\\s*(?:#|-)?\\s*(\\d+)", RegexOption.IGNORE_CASE).let { r -> r.find(note) ?: r.find(cat) }
                ?: Regex("\\bL\\s*[-#]\\s*(\\d+)", RegexOption.IGNORE_CASE).let { r -> r.find(note) ?: r.find(cat) }) else null
            if (type == "OUT" && !isVy && (lm != null || isTopUp)) {
                val lId = lm?.groupValues?.get(1) ?: ""
                var cn = ""
                if (truthy(c["customerId"]) && custName(c["customerId"]) != "Walk-in") cn = custName(c["customerId"])
                else c.or("customerName", "partyName", "name")?.let { cn = js(it) }
                if (cn.isEmpty() && lId.isNotEmpty()) D.loans.firstOrNull { S(it["id"]).trim() == lId.trim() || S(it["loanNo"]) == lId }?.let { ml -> if (truthy(ml["customerId"])) cn = custName(ml["customerId"]) }
                if (cn.isEmpty()) cn = "Customer"
                push("Girvi Diya", amt, if (lId.isNotEmpty()) "$cn [L-$lId]" else cn, "Extra Amt", spl, false)
                continue
            }
            val vyName = if (isVy) savedMerch(c) else ""
            val cnFlow = if (isVy) "" else savedCust(c)
            val entity = if (isVy && vyName.isNotEmpty()) vyName else if (cnFlow.isNotEmpty()) cnFlow else (c.or("note", "category")?.let { js(it) } ?: if (isVy) "Vyapari" else "Customer")
            val isOrd = cat.contains("order") || note.contains("ord-")
            val isRep = cat.contains("repair") || note.contains("repair") || note.contains("rep-")
            val isDep = cat.contains("deposit")
            if (isOrd) { if (type == "IN") push("Order In", amt, entity, if (cat.contains("final")) "Order Bill" else "Order Adv", spl, true) else push("Other Out", amt, entity, "Order Refund" + refundWhy(cat, c["note"]), spl, false); continue }
            if (isRep) { if (type == "IN") push("Repair In", amt, entity, "Repair Jama", spl, true) else push("Repair Out", amt, entity, "Repair Refund", spl, false); continue }
            if (isDep) { if (type == "IN") push("Other In", amt, entity, "Cust Deposit", spl, true) else push("Other Out", amt, entity, "Deposit Return", spl, false); continue }
            val udWord = cat.contains("udhari") || note.contains("udhari") || cat.contains("outstanding") || note.contains("outstanding") || cat.contains("due") || note.contains("due")
            val udIn = type == "IN" && !isVy && !cat.contains("purchase") && udWord
            val udOut = type == "OUT" && !isVy && !cat.contains("purchase") && udWord
            val billRx = Regex("bill\\s*(?:#|-)?\\s*([\\w-]+)", RegexOption.IGNORE_CASE)
            if (udIn) {
                val part = pf(c["_sameDayBillPart"])
                if (part > 0) { amt = Math.max(0.0, amt - part); if (amt < 0.5) continue; spl = splitStr(null, c["mode"], amt, amt) }
                val t = if (cnFlow.isNotEmpty() && !generic(cnFlow)) cnFlow else if (noteRaw != null && !generic(noteRaw)) noteRaw else "Customer"
                val bm = noteRaw?.let { billRx.find(it) }
                push("SaleDueRecv", amt, t, if (bm != null) "Bill #${bm.groupValues[1]} Jama" else "Purani Jama", spl, true)
                continue
            }
            if (udOut) {
                val t = if (cnFlow.isNotEmpty() && !generic(cnFlow)) cnFlow else if (noteRaw != null && !generic(noteRaw)) noteRaw else "Customer"
                val bm = noteRaw?.let { billRx.find(it) }
                push("SaleDueGiven", amt, t, if (bm != null) "Bill #${bm.groupValues[1]} Nama" else "Udhari Diya", spl, false)
                continue
            }
            if (cat.contains("scheme") || note.contains("sch-") || cat.contains("bc ")) {
                var t = noteRaw ?: "BC Scheme"
                if (truthy(c["customerId"]) && custName(c["customerId"]) != "Walk-in") t = "${custName(c["customerId"])} - $t"
                if (type == "IN") push("BC In", amt, t, "Inst.", spl, true)
                else push("BC Out", amt, t, if (cat.contains("return")) "Paisa wapas" else if (cat.contains("bonus")) "Bonus" else "Matured", spl, false)
            } else if (isVy || cat.contains("vyapari") || cat.contains("merchant")) {
                if (type == "IN") push("Vyapari Aaya", amt, entity, "Recv", spl, true) else push("Vyapari Diya", amt, entity, "Paid", spl, false)
            } else {
                if (type == "IN") push("Other In", amt, entity.ifEmpty { "Income" }, c["category"]?.takeIf { truthy(it) }?.let { js(it) } ?: "", spl, true)
                else push("Other Out", amt, entity.ifEmpty { "Kharcha" }, if (cat.contains("salary") || note.contains("staff")) "Staff/Salary" else (c["category"]?.takeIf { truthy(it) }?.let { js(it) } ?: "Kharcha"), spl, false)
            }
        }

        val before = sumNama
        sumNama += closingTotal
        return Out(logs, printSum, sumJama, sumNama, before)
    }

    /** karigarIssuesForDay */
    private fun karigarIssues(D: In, day: String, custName: (Any?) -> String): List<Map<String, Any?>> {
        val out = ArrayList<Map<String, Any?>>(); val counted = HashSet<String>()
        val merch = { id: Any? -> D.merchants.firstOrNull { S(it["id"]) == S(id) } }
        for (o in D.orders) {
            val km = merch(o["merchantId"])
            val base = linkedMapOf<String, Any?>("silver" to (S(o["metal"]) == "Silver"), "karigar" to (km?.let { js(it["name"]) } ?: "Karigar"),
                "inv" to (o["invoiceNo"]?.takeIf { truthy(it) }?.let { js(it) } ?: ("ORD-INV" + S(o["id"]).padStart(3, '0'))), "cust" to custName(o["customerId"]))
            val mi = L(o["metalIssues"])
            if (mi.isNotEmpty()) mi.forEach { x ->
                if (same(x["date"], day) && pf(x["gross"]) > 0) {
                    counted.add(S(o["id"]))
                    out.add(LinkedHashMap(base).also { m ->
                        m["karigar"] = issueKarigar(D, o, x, base["karigar"] as String); m["gross"] = pf(x["gross"])
                        m["purity"] = if (S(x["purity"]) == "Pending") "Purity baaki" + (if (truthy(x["est"])) " (~${js(x["est"])}%)" else "") else x["purity"]
                        m["source"] = x["source"]; m["fromOld"] = js(x["source"] ?: "").startsWith("Purana")
                    })
                }
            } else if (truthy(o["assignedDate"]) && same(o["assignedDate"], day) && pf(o["issuedGrossWt"]) > 0) {
                counted.add(S(o["id"]))
                out.add(LinkedHashMap(base).also { m ->
                    m["gross"] = pf(o["issuedGrossWt"])
                    m["purity"] = if (truthy(o["issuedPurityPending"])) "Purity baaki" + (if (truthy(o["issuedEstPurity"])) " (~${js(o["issuedEstPurity"])}%)" else "") else o["issuedPurity"]
                    m["source"] = if (truthy(o["issuedFromOldGold"])) "Purana sona (Old Gold Box)" else if (truthy(o["sourceStockBarcode"])) "Stock " + js(o["sourceStockBarcode"]) else "Bahar se"
                    m["fromOld"] = truthy(o["issuedFromOldGold"])
                })
            }
        }
        for (d in D.oldGold) {
            if (S(d["type"]) != "KARIGAR_ISSUE" || !same(d["date"], day) || counted.contains(S(d["orderId"]))) continue
            val o = D.orders.firstOrNull { S(it["id"]) == S(d["orderId"]) } ?: emptyMap()
            val km = merch(d["merchantId"]?.takeIf { truthy(it) } ?: o["merchantId"])
            out.add(linkedMapOf("silver" to false, "karigar" to (km?.let { js(it["name"]) } ?: "Karigar"),
                "inv" to (if (truthy(o["id"])) (o["invoiceNo"]?.takeIf { truthy(it) }?.let { js(it) } ?: ("ORD-INV" + S(o["id"]).padStart(3, '0'))) else "Order #" + (d["orderId"]?.takeIf { truthy(it) }?.let { js(it) } ?: "")),
                "cust" to (if (truthy(o["customerId"])) custName(o["customerId"]) else ""), "gross" to (pf(d["sentWt"]) + pf(d["returnedWt"])),
                "purity" to (d["purity"]?.takeIf { truthy(it) } ?: ("Purity baaki" + if (truthy(d["estPurity"])) " (~${js(d["estPurity"])}%)" else "")), "source" to "Purana sona (Old Gold Box)", "fromOld" to true))
        }
        return out
    }

    private fun issueKarigar(D: In, o: Map<String, Any?>, x: Map<String, Any?>, cur: String): String {
        var mid = x["merchantId"]
        if (!truthy(mid)) {
            val xd = Fmt.parse(x["date"])
            val h = L(o["karigarHistory"]).filter { k -> truthy(k["merchantId"]) && truthy(k["changedDate"]) && (Fmt.parse(k["changedDate"])?.let { cd -> xd != null && cd > xd } ?: false) }
                .sortedBy { Fmt.parse(it["changedDate"]) }.firstOrNull() ?: return cur
            mid = h["merchantId"]
        }
        return D.merchants.firstOrNull { S(it["id"]) == S(mid) }?.let { js(it["name"]) } ?: "Karigar"
    }

    /** karigarReceiptsForDay */
    private fun karigarReceipts(D: In, day: String, custName: (Any?) -> String): List<Map<String, Any?>> {
        val out = ArrayList<Map<String, Any?>>()
        fun kt(v: Any?): Double { val t = js(v ?: "").uppercase(); if (t.contains("SIL")) return pf(t.replace(Regex("[^0-9.]"), ""))
            return if (t.contains("24")) 99.9 else if (t.contains("22")) 91.6 else if (t.contains("20")) 83.3 else if (t.contains("18")) 75.0 else if (t.contains("14")) 58.5 else pf(t) }
        fun numStr(v: Double) = OrderWriter.jsNum(v).toString()
        for (p in D.purchases) {
            if (S(p["jobworkSide"]) != "receive" || !same(p["date"], day)) continue
            val o = D.orders.firstOrNull { S(it["id"]) == S(p["orderId"]) } ?: emptyMap()
            val km = D.merchants.firstOrNull { S(it["id"]) == S(p["merchantId"]?.takeIf { truthy(it) } ?: o["merchantId"]) }
            val its = L(o["orderItems"]).filter { !truthy(it["fromStock"]) && !truthy(it["stockId"]) }
            val desc = its.joinToString(", ") { i ->
                val net = pf(i["finalNet"])
                val gp = if (S(i["ghatMode"]) == "pct") pf(i["ghatVal"]) else if (net > 0) pf(i["ghatWt"]) / net * 100 else 0.0
                val st = pf(i["finalStone"]) + pf(i["stoneNotLessWt"])
                val kT = pf(i["karigarTouch"])
                val tShow = if (kT > 0 && Math.abs(kT - kt(i["purity"])) > 0.2) numStr(jsFixed(kT, 2)) else if (Regex("SIL", RegexOption.IGNORE_CASE).containsMatchIn(js(i["purity"] ?: ""))) numStr(jsFixed(kt(i["purity"]), 1)) else numStr(Math.floor(kt(i["purity"]) + 0.5))
                "${i["category"]?.takeIf { truthy(it) }?.let { js(it) } ?: "Item"} ${f3(net)}g" + (if (st != 0.0) " (stone ${f3(st)} alag)" else "") + " @ $tShow+${numStr(jsFixed(gp, 2))}"
            }
            var note = ""
            val iss = D.purchases.firstOrNull { S(it["jobworkSide"]) == "issue" && S(it["orderId"]) == S(p["orderId"]) }
            if (truthy(o["issuedEstPurity"]) && iss != null) {
                val og = D.oldGold.firstOrNull { S(it["type"]) == "KARIGAR_ISSUE" && S(it["orderId"]) == S(p["orderId"]) }
                val mi = L(o["metalIssues"])
                val ad = mi.firstOrNull()?.get("date")?.takeIf { truthy(it) } ?: og?.get("date")?.takeIf { truthy(it) } ?: o["assignedDate"]
                val dd = if (truthy(ad)) Fmt.parse(ad)?.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH)) ?: "pehle" else "pehle"
                note = "Diya tha $dd: ${f3(pf(o["issuedGrossWt"]))}g @ ${S(o["issuedPurity"])} = ${f3(Math.abs(pf(iss["totalFineWeight"])))}g fine (purity aaj bhari)"
            }
            out.add(linkedMapOf("silver" to (S(o["metal"]) == "Silver" || S(p["metal"]) == "Silver"), "karigar" to (km?.let { js(it["name"]) } ?: "Karigar"),
                "inv" to (o.or("barcode", "invoiceNo")?.let { js(it) } ?: ("Order #" + S(p["orderId"]))), "cust" to (if (truthy(o["customerId"])) custName(o["customerId"]) else (o["custName"]?.takeIf { truthy(it) }?.let { js(it) } ?: "")),
                "desc" to desc.ifEmpty { f3(pf(p["totalNetWeight"])) + "g" }, "net" to pf(p["totalNetWeight"]), "fine" to pf(p["totalFineWeight"]), "note" to note, "rec" to p))
        }
        return out
    }
}
