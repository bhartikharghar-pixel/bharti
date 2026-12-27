package com.bharti.pro.data

import java.time.ZoneId
import kotlin.math.abs

/**
 * daybook.html renderDaybook ka bahi-khata (aamne-samne) hubahu: addRojmel (cash + sona wazan har khaane me),
 * bikri / kharidi / cashbook / purana sona / girvi, Old Gold box (opening + aaya − gaya), bazaar udhari, vyapari dena,
 * opening / closing cash + bank (asli cashbook se). Stock (tagged / loose) wala hissa yahan nahi.
 */
object DayBahi {
    private fun n(v: Any?) = QuickDay.pf(v)
    private fun sd(v: Any?) = dk(v)

    class Tx(val side: String, val bucketId: String, val bucketTitle: String, var time: String, val ref: String, val party: String,
             var desc: String, var cash: Double, var metal: Double, var mode: String, val dataType: String)
    class Group(val title: String, var cash: Double = 0.0, var metal: Double = 0.0, val txs: ArrayList<Tx> = ArrayList())
    class Out(
        val jama: List<Tx>, val nama: List<Tx>, val totIn: Double, val totOut: Double,
        val openCash: Double, val openBank: Double, val closeCash: Double, val closeBank: Double,
        val openOld: Double, val oldIn: Double, val oldOut: Double, val marketUdhari: Double, val merchantDues: Double,
        val groupsIn: Map<String, Group>, val groupsOut: Map<String, Group>,
    ) { val closeOld get() = openOld + oldIn - oldOut }

    /** daybook.html checkIsSilver (settings ki category + custom chaandi purity) */
    fun isSilver(x: Any?, rates: Map<String, Any?>, goldCats: List<String>, silvCats: List<String>): Boolean {
        if (x == null) return false
        var purity = ""; var cat = ""; var metal = ""; var barcode = ""; var name = ""
        if (x is String || x is Number) purity = x.toString()
        else if (x is Map<*, *>) {
            @Suppress("UNCHECKED_CAST") val d = x as Doc
            purity = d["purity"]?.takeIf { truthy(it) }?.toString() ?: ""
            cat = d["category"]?.takeIf { truthy(it) }?.toString() ?: ""
            metal = d.or("metal", "metalType")?.toString() ?: ""
            barcode = d["barcode"]?.takeIf { truthy(it) }?.toString() ?: ""
            name = (d["name"]?.takeIf { truthy(it) }?.toString() ?: "") + " " + (d["subFolder"]?.takeIf { truthy(it) }?.toString() ?: "") + " " + (d["description"]?.takeIf { truthy(it) }?.toString() ?: "")
        } else return false
        val m = metal.uppercase()
        if (m == "SILVER") return true
        if (m == "GOLD") return false
        val p = purity.uppercase(); val b = barcode.uppercase(); val nn = name.uppercase(); val c = cat.uppercase()
        if (b.contains("SIL") || b.contains("CHANDI")) return true
        if (listOf("SILVER", "CHANDI", "SIL ", "PAYAL", "BICHHIYA", "BARTAN").any { nn.contains(it) }) return true
        if (c.contains("SILVER") || c.contains("CHANDI") || c.contains("PAYAL") || c.startsWith("S BOX") || c.startsWith("SBOX")) return true
        if (p.contains("SIL") || p.contains("92.5") || p.contains("99.9") || p.contains("CHANDI")) return true
        if (cat.isNotEmpty() && silvCats.contains(cat) && !goldCats.contains(cat)) return true
        val cs = rates["customSilverPurities"] as? List<*>
        if (cs != null && cs.any { cp -> val mm = cp as? Map<*, *> ?: return@any false; (jsStr(mm["pct"]) + "%") == purity || mm["name"].toString().uppercase() == p }) return true
        return false
    }
    private fun jsStr(v: Any?): String = when (v) { null -> "undefined"; is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString(); else -> v.toString() }

    /** getSafeNet */
    fun net(i: Doc?): Double {
        if (i == null) return 0.0
        val nv = n(i.or("netWt", "netWeight", "net_wt", "net")); if (nv > 0) return nv
        val g = n(i.or("grossWt", "grossWeight", "gross_wt", "gross")); val s = n(i.or("stoneWt", "stoneWeight", "stone_wt", "stone"))
        if (g > 0) return g - s
        val w = n(i.or("weight", "totalWeight", "wt", "itemWeight")); if (w > 0) return w
        val o = n(i.or("oldGoldWeight", "oldGoldWt", "oldGoldNet", "oldGoldWtGrams")); if (o > 0) return o
        return 0.0
    }

    /** getTime: toLocaleTimeString('en-IN', 2-digit) — "02:30 pm" (website isi string se tx sort karti hai) */
    fun time(v: Any?): String {
        if (v == null || !truthy(v)) return "-"
        val sv = v.toString()
        // JS new Date("YYYY-MM-DD") = UTC aadhi raat (India me 05:30 am)
        val t = (if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(sv)) try { java.time.LocalDate.parse(sv).atStartOfDay(java.time.ZoneOffset.UTC).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime() } catch (_: Exception) { null } else null)
            ?: Fmt.parse(v) ?: return "Invalid Date"
        return t.format(java.time.format.DateTimeFormatter.ofPattern("hh:mm a", java.util.Locale.ENGLISH)).lowercase()
    }

    private fun summary(raw: Doc, sil: (Any?) -> Boolean): String {
        val items = raw.list("items")
        if (items.isNotEmpty()) return items.joinToString(", ") { i ->
            val nm = i.or("name", "category", "itemName")?.toString() ?: "Item"; val w = net(i)
            nm + (if (sil(i)) " [Silver]" else " [Gold]") + (if (truthy(i["purity"])) " (${i["purity"]})" else "") + if (w > 0) " - ${String.format(java.util.Locale.US, "%.3f", w)}g" else ""
        }
        val det = raw.list("itemDetails")
        if (det.isNotEmpty()) return det.joinToString(", ") { i -> val nm = i.or("name", "category")?.toString() ?: "Stock"; val w = net(i)
            nm + (if (sil(i)) " [Silver]" else " [Gold]") + if (w > 0) " - ${String.format(java.util.Locale.US, "%.3f", w)}g" else "" }
        if (truthy(raw["category"]) && truthy(raw["description"]) && truthy(raw["jobType"])) { val w = n(raw.or("finalNet", "netWt", "grossWt")); return "${raw["category"]} (${raw["description"]})" + if (w > 0) " - ${String.format(java.util.Locale.US, "%.3f", w)}g" else "" }
        raw.or("itemName", "description")?.let { return it.toString() }
        return ""
    }

    /** getMoneyType (daybook) */
    fun moneyType(mode: Any?) = DayCash.moneyType(mode?.toString() ?: "")

    fun compute(
        cFlows: List<Doc>, salesAll: List<Doc>, purchases: List<Doc>, oldGold: List<Doc>, loansAll: List<Doc>, mPayments: List<Doc>,
        customers: List<Doc>, merchants: List<Doc>, schemes: List<Doc>, deposits: List<Doc>, orders: List<Doc>,
        day: String, rates: Map<String, Any?>, goldCats: List<String>, silvCats: List<String>,
        opening: ShopOpening.O? = ShopOpening.cur,
    ): Out {
        val sales = OldBook.sales(salesAll); val loans = OldBook.loans(loansAll) // v171: purani book ka hisaab daybook me nahi
        val sil: (Any?) -> Boolean = { isSilver(it, rates, goldCats, silvCats) }
        val rIn = LinkedHashMap<String, Group>(); val rOut = LinkedHashMap<String, Group>()
        fun add(side: String, id: String, title: String, cash: Double, metal: Double, tx: Tx?, merge: Boolean = false) {
            val target = if (side == "IN") rIn else rOut
            val g = target.getOrPut(id) { Group(title) }
            g.cash += cash; g.metal += metal
            if (tx != null) {
                if (merge && tx.ref.isNotEmpty()) {
                    val ex = g.txs.firstOrNull { it.ref == tx.ref }
                    if (ex != null) {
                        ex.cash += tx.cash; ex.metal += tx.metal
                        if (tx.desc.isNotEmpty() && !ex.desc.contains(tx.desc)) {
                            val metalToSale = tx.dataType == "metal" && (ex.dataType == "sale_full" || ex.dataType == "purchase_full")
                            if (!metalToSale) ex.desc = if (ex.desc == "Physical metal movement tracking.") tx.desc else ex.desc + "\n+ " + tx.desc
                        }
                        if (tx.mode.isNotEmpty() && tx.mode != "-" && !ex.mode.contains(tx.mode)) ex.mode = if (ex.mode == "-") tx.mode else "${ex.mode}, ${tx.mode}"
                        return
                    }
                }
                g.txs.add(tx)
            }
        }
        fun tx(side: String, id: String, title: String, time: String, ref: String, party: String, desc: String, cash: Double, metal: Double, mode: Any?, dt: String) =
            Tx(side, id, title, time, ref, party, desc, cash, metal, mode?.toString() ?: "undefined", dt)

        var inC = 0.0; var inB = 0.0; var outC = 0.0; var outB = 0.0
        fun phys(amount: Any?, mode: Any?, type: String) {
            val a = abs(n(amount)); if (a == 0.0) return
            val mt = moneyType(mode); if (mt == "none") return
            if (type == "IN") { if (mt == "bank") inB += a else inC += a } else { if (mt == "bank") outB += a else outC += a }
        }
        var openCash = 0.0; var openBank = 0.0
        var openOld = 0.0; var oldIn = 0.0; var oldOut = 0.0
        ShopOpening.upTo(day, opening)?.let { openCash += it.cash; openBank += it.bank; openOld += it.gold } // v152 dukaan ka opening
        val custName = { id: Any? -> customers.firstOrNull { it.str("id") == (id?.toString() ?: "undefined") }?.str("name") ?: "Walk-in Customer" }
        val merchName = { id: Any? -> merchants.firstOrNull { it.str("id") == (id?.toString() ?: "undefined") }?.str("name") ?: "Merchant / Supplier" }
        fun logOld(date: Any?, amt: Double, pos: Boolean) {
            if (amt <= 0) return
            val d = sd(date); val s = if (pos) abs(amt) else -abs(amt)
            if (d < day) openOld += s else if (d == day) { if (s > 0) oldIn += abs(s) else oldOut += abs(s) }
        }
        val idOf = { d: Doc -> d["id"]?.let { jsStr(it) } ?: "undefined" }

        // ---------- sales ----------
        for (s in sales) {
            val created = sd(s["date"]) == day
            val cancelled = s.str("status") == "cancelled"
            var cancelDate: String? = null
            if (cancelled) {
                val cf = cFlows.firstOrNull { truthy(it["category"]) && it.str("category").contains("Cancellation") && (it["note"]?.toString() ?: "undefined").contains(idOf(s)) }
                cancelDate = if (cf != null) sd(cf["date"]) else sd(s["date"])
            }
            if (cancelDate != null && cancelDate.isNotEmpty() && cancelDate < day) continue
            val ref = s["invoiceNo"]?.takeIf { truthy(it) }?.toString() ?: "INV-${idOf(s)}"
            val party = custName(s["customerId"])
            val isOrderBill = s.str("jobType") == "Repair" || s.str("jobType") == "Order" || s.list("items").any { jsStr(it["id"]).startsWith("rep_") || jsStr(it["source"]).startsWith("order_") }
            var pastAdv = 0.0
            val todayPays = ArrayList<Doc>(); val todayRefunds = ArrayList<Doc>()
            val pays = s.list("payments")
            if (pays.isNotEmpty()) pays.forEach { p ->
                val pd = sd(p["date"])
                if (pd < day && created) pastAdv += n(p["amount"])
                else if (pd == day && n(p["amount"]) > 0) todayPays.add(p)
                else if (pd == day && n(p["amount"]) < 0) todayRefunds.add(p)
            } else if (created && n(s["paidAmount"]) > 0) todayPays.add(mapOf("amount" to n(s["paidAmount"]), "mode" to (s["mode"]?.takeIf { truthy(it) } ?: "Cash")))
            val gTotal = n(s["grandTotal"]); val udhari = n(s["pendingAmount"])
            var itemOld = 0.0; var metalIn = 0.0; var metalOut = 0.0
            s.list("items").forEach { i ->
                val nt = net(i)
                val isOld = truthy(i["isOldGold"]) || i.str("category").lowercase().contains("old") || i.str("type").lowercase() == "old"
                val sv = sil(i)
                if (isOld) { itemOld += n(i.or("amount", "total", "price", "value", "netAmount", "cash")); if (!sv) metalIn += nt } else { if (!sv) metalOut += nt }
            }
            if (metalIn == 0.0 && !sil(s.or("oldGoldPurity", "purity", "category"))) metalIn = n(s.or("oldGoldWeight", "oldGoldWt", "oldGoldNet", "oldGoldWtGrams"))
            var oldVal = n(s.or("oldGoldDeduction", "oldGoldValue", "oldGoldAmount", "oldGoldAmt", "exchangeValue"))
            if (oldVal == 0.0 && itemOld > 0) oldVal = itemOld
            val netPaid = n(s["paidAmount"])
            val disp = gTotal + oldVal
            if (!cancelled && metalIn > 0) logOld(s["date"], metalIn, true)
            val items = summary(s, sil)
            if (cancelled) {
                todayPays.forEach { p -> add("IN", "sales_receipts", "Cancelled Bill Receipts", n(p["amount"]), 0.0,
                    tx("IN", "sales_receipts", "Cancelled Bill Receipts", time(s["date"]), ref, party, "Initial Receipt (Bill Cancelled Later) " + if (items.isNotEmpty()) "| $items" else "", n(p["amount"]), 0.0, p["mode"], "receipt"), true) }
                if (cancelDate == day) {
                    var refund = 0.0; val modes = ArrayList<String>()
                    val flows = cFlows.filter { sd(it["date"]) == day && truthy(it["category"]) && it.str("category").contains("Cancellation") && (it["note"]?.toString() ?: "undefined").contains(idOf(s)) }
                    flows.forEach { f -> if ((f.str("type") == "OUT" || n(f["amount"]) < 0) && !f.str("category").contains("Reversal")) { refund += abs(n(f["amount"])); modes.add(f["mode"]?.toString() ?: "") } }
                    if (refund > 0 || metalOut > 0) {
                        val mStr = modes.distinct().joinToString(", ").ifEmpty { "Cash" }
                        add("OUT", "sales_refund", "Cancelled Bill Refund (Items Returned)", refund, metalOut,
                            tx("OUT", "sales_refund", "Cancelled Bill Refund (Items Returned)", time(if (flows.isNotEmpty()) flows[0]["date"] else s["date"]), ref, party, "Bill Cancelled. " + if (items.isNotEmpty()) "Items: $items" else "", refund, metalOut, mStr, "refund"), true)
                    }
                }
            } else if (created) {
                val parts = ArrayList<String>()
                if (items.isNotEmpty()) parts.add("Item: $items")
                parts.add("Gross Bill: ${Fmt.rs(disp)}")
                if (oldVal > 0) parts.add("Old Gold Less: -${Fmt.rs(oldVal)}")
                if (udhari > 0) parts.add("Udhari (Baki): -${Fmt.rs(udhari)}")
                parts.add("Jamaro (Paid): ${Fmt.rs(netPaid)}")
                val sdesc = parts.joinToString(" • ")
                if (disp > 0) {
                    val mStr = todayPays.map { it["mode"]?.toString() ?: "undefined" }.distinct().joinToString(", ").ifEmpty { s["mode"]?.takeIf { truthy(it) }?.toString() ?: "Cash" }
                    val title = if (isOrderBill) "Order / Repair Delivery Bill" else "Jewellery Sales (Bikri)"
                    add("IN", "sales", title, disp, -metalOut, tx("IN", "sales", title, time(s["date"]), ref, party, sdesc, disp, -metalOut, mStr, "sale_full"), true)
                }
                if (oldVal > 0 || metalIn > 0) add("OUT", "sales_oldgold", "Old Gold Deducted (Bill Exchange)", oldVal, metalIn,
                    tx("OUT", "sales_oldgold", "Old Gold Deducted (Bill Exchange)", time(s["date"]), ref, party, "Bill #$ref me Old Gold Jama hua", oldVal, metalIn, "Exchange", "oldgold_adj"), true)
                if (udhari > 0) add("OUT", "sales_due", "Customer Udhaari (Baki Khata)", udhari, 0.0,
                    tx("OUT", "sales_due", "Customer Udhaari (Baki Khata)", time(s["date"]), ref, party, "Bill #$ref ki Udhari (${items.ifEmpty { "Jewellery" }})", udhari, 0.0, "Udhari", "udhari"), true)
                if (pastAdv > 0) add("OUT", "sales_adv_used", "Purana Advance Adjust Hua", pastAdv, 0.0,
                    tx("OUT", "sales_adv_used", "Purana Advance Adjust Hua", time(s["date"]), ref, party, "Bill #$ref me purana advance adjust kiya", pastAdv, 0.0, "Advance Adj", "offset"), true)
                todayRefunds.forEach { p -> val r = abs(n(p["amount"]))
                    add("OUT", "sales_refund", "Sales Refunds / Change", r, 0.0, tx("OUT", "sales_refund", "Sales Refunds / Change", time(p["date"]), ref, party, "Return/Change given for $ref", r, 0.0, p["mode"], "refund"), true) }
            } else {
                todayPays.forEach { p -> add("IN", "sales_receipts", "Purani Udhari Jama (Due Received)", n(p["amount"]), 0.0,
                    tx("IN", "sales_receipts", "Purani Udhari Jama (Due Received)", time(p["date"]), ref, party, "Purane Bill #$ref ki Udhari Jama (${items.ifEmpty { "Sale" }})", n(p["amount"]), 0.0, p["mode"], "receipt"), true) }
                todayRefunds.forEach { p -> val r = abs(n(p["amount"]))
                    add("OUT", "sales_refund", "Sales Refunds / Change", r, 0.0, tx("OUT", "sales_refund", "Sales Refunds / Change", time(p["date"]), ref, party, "Refund given for #$ref", r, 0.0, p["mode"], "refund"), true) }
            }
        }

        // ---------- purchases ----------
        for (p in ParchiGroup.mergeWhere(purchases) { sd(it["date"]) == day }) { // v113: aaj ki parchi ek line
            if (p.str("category").contains("Jobwork Liability")) continue
            val created = sd(p["date"]) == day
            val ref = "PUR-" + (p["purchaseNo"]?.takeIf { truthy(it) }?.let { jsStr(it) } ?: idOf(p))
            val party = merchName(p["merchantId"])
            val pTotal = n(p.or("totalAmount", "grandTotal", "total")); val due = n(p.or("dueAmount", "pendingAmount"))
            val paid = n(p.or("paidAmount", "advanceAmount", "paid", "advance", "cashAmount", "amountPaid"))
            val pType = (p["type"]?.toString() ?: "").lowercase()
            val fixed = pType == "fixed" || pType == "" || pType == "undefined"
            var mIn = 0.0
            val det = p.list("itemDetails")
            if (det.isNotEmpty()) det.forEach { i -> if (!sil(i)) mIn += net(i) }
            else {
                val rn = n(p.or("totalNetWeight", "totalNetWt", "netWt", "netWeight")); val rg = n(p.or("totalGrossWeight", "totalGrossWt", "grossWt", "grossWeight", "totalWeight", "weight"))
                val rs = n(p.or("totalStoneWeight", "stoneWt", "stoneWeight"))
                val w = if (rn > 0) rn else if (rg > 0) rg - rs else n(p.or("totalWeight", "weight"))
                if (!sil(p)) mIn += w
            }
            val pItems = summary(p, sil).ifEmpty { p["category"]?.takeIf { truthy(it) }?.toString() ?: "Stock Purchase" }
            if (created) {
                val mStr = p.or("paymentMode", "mode")?.toString() ?: "Cash"
                if (fixed) {
                    if (pTotal > 0 || mIn > 0) {
                        add("OUT", "merchant_out", "Vyapari / Merchant Stock Purchase", pTotal, mIn,
                            tx("OUT", "merchant_out", "Vyapari / Merchant Stock Purchase", time(p["date"]), ref, party, "Item: $pItems (Paid: ${Fmt.rs(paid)}, Due: ${Fmt.rs(due)})", pTotal, mIn, mStr, "purchase_full"), true)
                        if (due > 0) add("IN", "merchant_in", "Vyapari Baki (Merchant Credit)", due, 0.0,
                            tx("IN", "merchant_in", "Vyapari Baki (Merchant Credit)", time(p["date"]), ref, party, "Purchase Bill #$ref ka Dena Baki ($pItems)", due, 0.0, "Credit", "merch_due"))
                    }
                } else if (paid > 0 || mIn > 0) add("OUT", "merchant_out", "Vyapari / Merchant Stock Purchase", paid, mIn,
                    tx("OUT", "merchant_out", "Vyapari / Merchant Stock Purchase", time(p["date"]), ref, party, "Unfixed Metal Received: $pItems", paid, mIn, mStr, "purchase_unfixed"), true)
            } else {
                val pid = idOf(p); val pno = p["purchaseNo"]?.takeIf { truthy(it) }?.let { jsStr(it) }
                val rx = pno?.let { Regex("PUR-" + it + "(?!\\d)", RegexOption.IGNORE_CASE) }
                cFlows.filter { f -> sd(f["date"]) == day && (if (truthy(f["purchaseId"])) jsStr(f["purchaseId"]) == pid else (truthy(f["note"]) && (f.str("note").uppercase().contains("PUR-$pid") || (rx != null && rx.containsMatchIn(f.str("note")))))) }
                    .forEach { f ->
                        val a = abs(n(f["amount"])); var t = f["type"]?.takeIf { truthy(it) }?.toString() ?: "OUT"
                        if (a == 0.0) return@forEach
                        if (n(f["amount"]) < 0 && t == "IN") t = "OUT"
                        if (t == "OUT") add("OUT", "merchant_out", "Vyapari / Merchant Payments", a, 0.0, tx("OUT", "merchant_out", "Vyapari / Merchant Payments", time(f["date"]), ref, party, "Purane Bill #$ref ka Payment Diya ($pItems)", a, 0.0, f["mode"], "purchase_due"))
                        else add("IN", "merchant_in", "Merchant Refunds & Credit", a, 0.0, tx("IN", "merchant_in", "Merchant Refunds & Credit", time(f["date"]), ref, party, "Refund Received for #$ref", a, 0.0, f["mode"], "purchase_full"))
                    }
            }
        }

        // ---------- cashflow ----------
        for (f in cFlows) {
            val amt = abs(n(f["amount"])); if (amt == 0.0) continue
            val mt = moneyType(f["mode"]); if (mt == "none") continue
            var t = f["type"]?.takeIf { truthy(it) }?.toString() ?: "OUT"
            if (n(f["amount"]) < 0 && f["type"] == "IN") t = "OUT"
            val fd = sd(f["date"])
            if (fd < day) { if (t == "IN") { if (mt == "bank") openBank += amt else openCash += amt } else { if (mt == "bank") openBank -= amt else openCash -= amt }; continue }
            if (fd != day) continue
            val cat = (f["category"]?.takeIf { truthy(it) }?.toString() ?: "").lowercase(); val note = (f["note"]?.takeIf { truthy(it) }?.toString() ?: "").lowercase()
            val tm = time(f["date"])
            val isOrder = cat.contains("order") || cat.contains("repair") || note.contains("ord-") || truthy(f["orderId"])
            val isSale = cat.contains("sale") || cat.contains("pos") || note.contains("inv-") || note.contains("bill")
            val isPur = cat.contains("purchase") || note.contains("pur-")
            val isCancel = cat.contains("cancellation") || note.contains("reversal")
            val isOld = cat.contains("old gold") || cat.contains("old") || cat.contains("ur-") || note.contains("ur-")
            val linkedSale = sales.firstOrNull { truthy(it["invoiceNo"]) && note.contains(it.str("invoiceNo").lowercase()) }
            val linkedPur = purchases.firstOrNull { note.contains("pur-${idOf(it)}") }
            val linkedOld = oldGold.firstOrNull { note.contains("ur-${idOf(it)}") || note.contains("melt-${idOf(it)}") }
            val linkedLoan = loans.firstOrNull { l -> note.contains("ln-${idOf(l)}") || ((cat.contains("loan") || note.contains("loan")) && Regex("\\b${Regex.escape(idOf(l))}\\b").containsMatchIn(note)) }
            if (linkedSale != null || linkedPur != null || linkedOld != null || linkedLoan != null || isCancel || (isSale && !isOrder) || (isPur && !isOrder) || isOld) {
                if (linkedSale != null && f.str("mode").contains(",") && linkedSale.list("payments").isNotEmpty()) {
                    linkedSale.list("payments").forEach { p -> if (sd(p["date"]) == day) phys(p["amount"], p["mode"], t) }
                    continue
                }
                phys(amt, f["mode"], t); continue
            }
            phys(amt, f["mode"], t)
            var bid: String; var btitle: String
            var party = "Cashbook Entry"; var ref = "CF-${idOf(f)}"
            var desc = if (truthy(f["note"])) "${f["category"]?.takeIf { truthy(it) } ?: ""} - ${f["note"]}" else (f["category"]?.takeIf { truthy(it) }?.toString() ?: "Entry")
            if (isOrder) {
                val m = Regex("(ord-invr?\\d+)", RegexOption.IGNORE_CASE).find(note) ?: Regex("#(\\d+)", RegexOption.IGNORE_CASE).find(note)
                var o: Doc? = null
                if (truthy(f["orderId"])) o = orders.firstOrNull { idOf(it) == jsStr(f["orderId"]) }
                if (o == null && m != null) o = orders.firstOrNull { idOf(it) == m.groupValues[1] || it["invoiceNo"] == m.groupValues[1].uppercase() }
                if (o != null) {
                    party = custName(o["customerId"])
                    ref = o["invoiceNo"]?.takeIf { truthy(it) }?.toString() ?: ((if (o.str("jobType") == "Repair") "ORD-INVR" else "ORD-INV") + idOf(o).padStart(3, '0'))
                    desc = "${f["category"]?.takeIf { truthy(it) } ?: "Order Advance"} | Item: ${o.str("category")} - ${o.str("description")} (${o["grossWt"]?.takeIf { truthy(it) }?.let { jsStr(it) } ?: "0"}g)"
                } else if (m != null) ref = if (m.groupValues[1].uppercase().contains("ORD")) m.groupValues[1].uppercase() else "ORD-${m.groupValues[1]}"
                if (t == "IN") { bid = "order_in"; btitle = "Custom Order / Repair Advance" }
                else {
                    val nd = ("${f["category"]} ${f["note"]}").lowercase()
                    if (nd.contains("karigar") || nd.contains("merchant") || nd.contains("pay")) { bid = "merchant_out"; btitle = "Merchant & Karigar Payments" }
                    else { bid = "order_out"; btitle = "Order/Repair Cancel Refund" }
                }
            } else if (cat.contains("merch") || cat.contains("rate cut") || note.contains("set-")) {
                val m = Regex("set-(\\d+)", RegexOption.IGNORE_CASE).find(note) ?: Regex("#(\\d+)", RegexOption.IGNORE_CASE).find(note)
                if (m != null) { mPayments.firstOrNull { idOf(it) == m.groupValues[1] }?.let { party = merchName(it["merchantId"]) }; ref = "SET-${m.groupValues[1]}" }
                if (t == "IN") { bid = "merchant_in"; btitle = "Merchant Refunds & Credit" } else { bid = "merchant_out"; btitle = "Vyapari / Merchant Payments" }
            } else if (cat.contains("scheme") || note.contains("sch-")) {
                val mm = Regex("sch-(\\d+)", RegexOption.IGNORE_CASE).find(note)?.groupValues?.get(1) ?: Regex("#(\\d+)", RegexOption.IGNORE_CASE).find(note)?.groupValues?.get(1)
                    ?: if (truthy(f["schemeId"])) jsStr(f["schemeId"]) else null
                if (mm != null) {
                    val sc = (if (truthy(f["schemeId"])) schemes.firstOrNull { idOf(it) == jsStr(f["schemeId"]) } else null) ?: schemes.firstOrNull { idOf(it) == mm }
                    if (sc != null) { party = custName(sc["customerId"]); desc = "BC Scheme Installment (${sc["schemeName"]?.takeIf { truthy(it) } ?: "11+1"})" }
                    ref = if (sc != null && truthy(sc["schemeNo"])) "BC-" + jsStr(sc["schemeNo"]) else "SCH-$mm"
                }
                if (t == "IN") { bid = "scheme_in"; btitle = "BC Scheme Installments" } else { bid = "scheme_out"; btitle = "BC Scheme Payouts" }
            } else if (cat.contains("deposit") || note.contains("dep-")) {
                val m = Regex("dep-(\\d+)", RegexOption.IGNORE_CASE).find(note) ?: Regex("#(\\d+)", RegexOption.IGNORE_CASE).find(note)
                if (m != null) { deposits.firstOrNull { idOf(it) == m.groupValues[1] }?.let { party = custName(it["customerId"]) }; ref = "DEP-${m.groupValues[1]}" }
                if (t == "IN") { bid = "deposit_in"; btitle = "Customer Deposits (Amanat)" } else { bid = "deposit_out"; btitle = "Customer Deposit Returns" }
            } else {
                if (t == "IN") { bid = "manual_in"; btitle = "Other Receipts (Aavak)" }
                else if (cat.contains("expense") || cat.contains("salary") || cat.contains("rent")) { bid = "expense_out"; btitle = "Dukaan Kharch (Shop Expenses)" }
                else { bid = "manual_out"; btitle = "Other Withdrawals (Javak)" }
            }
            add(t, bid, btitle, amt, 0.0, tx(t, bid, btitle, tm, ref, party, desc, amt, 0.0, f["mode"], "cashflow"))
        }

        // ---------- old gold ----------
        for (o in oldGold) {
            if (o.str("type") == "KARIGAR_ISSUE") { if (!sil(o)) logOld(o["date"], n(o["sentWt"]), false); continue }
            if (o.str("mode") != "POS Exchange" && o.str("status") != "received_in_bill") {
                val melt = o.str("type").uppercase().contains("MELT") || o.str("category").uppercase().contains("MELT") || o.str("description").uppercase().contains("MELT")
                val party = o["refineryName"]?.takeIf { truthy(it) }?.toString() ?: merchName(o["merchantId"])
                val ref = if (melt) "MELT-${idOf(o)}" else "UR-${idOf(o)}"
                val sv = sil(o)
                if (melt) { if (!sv) { val sent = n(o.or("sentWt", "issuedWt", "grossWt", "weight")).takeIf { it != 0.0 } ?: net(o); logOld(o["date"], sent, false) } }
                else {
                    val nt = net(o)
                    val ogAmt = n(o.or("amount", "paidAmount", "totalAmount", "payableAmount", "value", "netAmount", "cashAmount", "cash"))
                    val mStr = o.or("paymentMode", "mode")?.toString() ?: "Cash"
                    val today = sd(o["date"]) == day
                    val itemDesc = o.or("description", "category")?.toString() ?: "Old Metal"
                    val logged = if (sv) 0.0 else nt
                    if (!sv) logOld(o["date"], nt, true)
                    if (today) {
                        if (ogAmt > 0 || logged > 0) add("OUT", "oldgold_out", "Old Gold / Metal Kharid (Purchase)", ogAmt, logged,
                            tx("OUT", "oldgold_out", "Old Gold / Metal Kharid (Purchase)", time(o["date"]), ref, party, "Item: $itemDesc${if (sv) " [Silver]" else " [Gold]"} (${o["purity"]?.takeIf { truthy(it) } ?: ""}) - Wt: ${String.format(java.util.Locale.US, "%.3f", nt)}g", ogAmt, logged, mStr, "oldgold_buy"), true)
                    } else {
                        cFlows.filter { sd(it["date"]) == day && truthy(it["note"]) && it.str("note").uppercase().contains(ref) }.forEach { f ->
                            val a = abs(n(f["amount"])); val t = f["type"]?.takeIf { truthy(it) }?.toString() ?: "OUT"
                            if (a > 0 && t == "OUT") add("OUT", "oldgold_out_pay", "Old Metal Purchases (Due Paid)", a, 0.0,
                                tx("OUT", "oldgold_out_pay", "Old Metal Purchases (Due Paid)", time(f["date"]), ref, party, "Past Due Payment for Old Metal ($itemDesc)", a, 0.0, f["mode"], "oldgold_pay"), true)
                        }
                    }
                }
            }
        }

        // ---------- loans ----------
        for (l in loans) {
            val mWt = n(l.or("weight", "grossWt", "netWt")); val loanAmt = n(l.or("amount", "loanAmount", "principal", "principalAmount"))
            val party = custName(l["customerId"]); val ref = "LN-${idOf(l)}"
            val mStr = l.or("paymentMode", "mode")?.toString() ?: "Cash"
            val created = sd(l["date"]) == day
            val closed = l.str("status") == "closed" && sd(l["closeDate"]) == day
            val item = l.or("itemName", "item", "description")?.toString() ?: "Gold Item"
            val idRx = Regex("\\b${Regex.escape(idOf(l))}\\b")
            val isThis = { f: Doc -> sd(f["date"]) == day && (f.str("note").uppercase().let { nn -> nn.contains(ref) || ((nn.contains("LOAN") || f.str("category").uppercase().contains("LOAN")) && idRx.containsMatchIn(nn)) }) }
            val w3 = String.format(java.util.Locale.US, "%.3f", mWt)
            if (created && loanAmt > 0) add("OUT", "loan_out", "Gold Loans Disbursed (Girvi Diya)", loanAmt, 0.0,
                tx("OUT", "loan_out", "Gold Loans Disbursed (Girvi Diya)", time(l["date"]), ref, party, "Girvi Item: $item (${w3}g)", loanAmt, 0.0, mStr, "loan_out"), true)
            if (closed) {
                val repay = n(l.or("paidAmount", "repaymentAmount", "amount", "loanAmount", "principal")); val intr = n(l.or("interestPaid", "interestAmount", "interest"))
                var fp = 0.0; var fi = 0.0; val modes = ArrayList<String>()
                cFlows.filter(isThis).forEach { f ->
                    val a = abs(n(f["amount"])); var t = f["type"]?.takeIf { truthy(it) }?.toString() ?: "IN"
                    if (n(f["amount"]) < 0 && f["type"] == "IN") t = "OUT"
                    if (t == "IN") { if (f.str("category").lowercase().contains("interest") || f.str("note").lowercase().contains("interest")) fi += a else fp += a; modes.add(f["mode"]?.toString() ?: "undefined") }
                }
                val fpc = if (fp > 0) fp else repay; val fic = if (fi > 0) fi else intr
                val fm = if (modes.isNotEmpty()) modes.distinct().joinToString(", ") else mStr
                if (fpc > 0) add("IN", "loan_in", "Gold Loan Repayments (Girvi Chhudaya)", fpc, 0.0,
                    tx("IN", "loan_in", "Gold Loan Repayments (Girvi Chhudaya)", time(l["closeDate"]), ref, party, "Loan Principal Jama | Item Released: $item (${w3}g)", fpc, 0.0, fm, "loan_in"), true)
                if (fic > 0) add("IN", "loan_interest", "Gold Loan Vyaaj (Interest)", fic, 0.0,
                    tx("IN", "loan_interest", "Gold Loan Vyaaj (Interest)", time(l["closeDate"]), ref, party, "Vyaaj (Interest) for Loan #$ref ($item)", fic, 0.0, fm, "loan_interest"), true)
            }
            cFlows.filter(isThis).forEach { f ->
                val a = abs(n(f["amount"])); var t = f["type"]?.takeIf { truthy(it) }?.toString() ?: "IN"
                if (n(f["amount"]) < 0 && f["type"] == "IN") t = "OUT"
                if (a > 0) {
                    if (t == "IN" && !closed) {
                        val isI = f.str("category").lowercase().contains("interest") || f.str("note").lowercase().contains("interest")
                        val bid = if (isI) "loan_interest" else "loan_in_partial"; val bt = if (isI) "Gold Loan Vyaaj (Interest)" else "Gold Loan Repayments (Partial)"
                        add("IN", bid, bt, a, 0.0, tx("IN", bid, bt, time(f["date"]), ref, party, "${f["category"]?.takeIf { truthy(it) } ?: "Loan Payment"} ($item)", a, 0.0, f["mode"], bid), true)
                    } else if (t == "OUT" && !created) add("OUT", "loan_out_extra", "Gold Loans Disbursed (Extra)", a, 0.0,
                        tx("OUT", "loan_out_extra", "Gold Loans Disbursed (Extra)", time(f["date"]), ref, party, "${f["category"]?.takeIf { truthy(it) } ?: "Additional Loan Cash"} ($item)", a, 0.0, f["mode"], "loan_out_extra"), true)
                }
            }
        }

        var udh = 0.0; var md = 0.0
        sales.forEach { s -> if (sd(s["date"]) <= day && s.str("status") != "cancelled") udh += n(s["pendingAmount"]) }
        purchases.forEach { p -> if (sd(p["date"]) <= day && p["type"] == "Fixed") md += n(p["dueAmount"]) }

        fun flat(m: Map<String, Group>): Pair<List<Tx>, Double> {
            var tot = 0.0; val out = ArrayList<Tx>()
            m.keys.sorted().forEach { k -> val g = m.getValue(k); if (g.cash == 0.0 && g.metal == 0.0) return@forEach; tot += g.cash; out.addAll(g.txs.sortedBy { it.time }) }
            return out to tot
        }
        val (fi, ti) = flat(rIn); val (fo, to) = flat(rOut)
        return Out(fi, fo, ti, to, openCash, openBank, openCash + inC - outC, openBank + inB - outB, openOld, oldIn, oldOut, udh, md, rIn, rOut)
    }

    @Suppress("unused") private val zone: ZoneId = ZoneId.systemDefault()
}
