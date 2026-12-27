package com.bharti.pro.data

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

// =====================================================================================
//  Reports / Daybook / Quick Book / Stock Ledger ka hisaab — website ke code se hubahu.
//  Har function ke upar likha hai ki kis page ke kis function ki nakal hai.
// =====================================================================================

/** JS jaisa "truthy" */
fun truthy(v: Any?): Boolean = when (v) {
    null -> false
    is Boolean -> v
    is Number -> v.toDouble().let { it != 0.0 && !it.isNaN() }
    is String -> v.isNotEmpty()
    else -> true
}

/** JS `a || b || c` — pehla truthy value */
fun Doc.or(vararg keys: String): Any? {
    for (k in keys) { val v = this[k]; if (truthy(v)) return v }
    return null
}

/** Firestore date -> "YYYY-MM-DD" (local), jaise website ka dk() / slLocalDay() */
fun dk(v: Any?): String {
    Fmt.day(v)?.let { return it.toString() }
    val s = v?.toString() ?: return ""
    return s.split("T")[0].split(" ")[0]
}

private fun pInt(v: Any?): Int = anyNum(v).let { if (it.isNaN()) 0 else it.toLong().toInt() }

// ============================ STOCK (stockledger.html slComputeDay) ============================
object StockDay {
    data class Row(
        val cat: String, val isSilver: Boolean,
        var oQ: Int = 0, var oW: Double = 0.0, var aQ: Int = 0, var aW: Double = 0.0,
        var gQ: Int = 0, var gW: Double = 0.0, var cQ: Int = 0, var cW: Double = 0.0,
    ) {
        val moved get() = aQ != 0 || gQ != 0 || abs(aW) > 0.0005 || abs(gW) > 0.0005
        val any get() = oQ != 0 || aQ != 0 || gQ != 0 || cQ != 0
    }

    data class Tot(val oQ: Int, val oW: Double, val aQ: Int, val aW: Double, val gQ: Int, val gW: Double, val cQ: Int, val cW: Double)

    fun total(rows: Collection<Row>) = Tot(
        rows.sumOf { it.oQ }, rows.sumOf { it.oW }, rows.sumOf { it.aQ }, rows.sumOf { it.aW },
        rows.sumOf { it.gQ }, rows.sumOf { it.gW }, rows.sumOf { it.cQ }, rows.sumOf { it.cW },
    )

    /** slIsSilver */
    fun isSilver(it: Doc): Boolean {
        val m = (it.or("metal", "metalType")?.toString() ?: "").uppercase()
        if (m == "SILVER") return true
        if (m == "GOLD") return false
        val p = it.str("purity").uppercase(); val b = it.str("barcode").uppercase(); val c = it.str("category").uppercase()
        val n = (it.str("name") + " " + it.str("subFolder") + " " + it.str("description")).uppercase()
        if (b.contains("SIL") || b.contains("CHANDI")) return true
        if (listOf("SILVER", "CHANDI", "SIL ", "PAYAL", "BICHHIYA", "BARTAN").any { n.contains(it) }) return true
        if (c.contains("SILVER") || c.contains("CHANDI") || c.contains("PAYAL") || c.startsWith("S BOX") || c.startsWith("SBOX")) return true
        if (p.contains("SIL") || p.contains("92.5") || p.contains("99.9") || p.contains("CHANDI")) return true
        return false
    }

    /** metal: "ALL" / "GOLD" / "SILVER"; cat: "ALL" ya category */
    fun compute(inventory: List<Doc>, sales: List<Doc>, day: String, metal: String = "ALL", cat: String = "ALL", bills: Map<String, LocalDate>? = null, dup: ((Doc) -> Boolean)? = StockRange.tagDup(inventory)): Map<String, Row> {
        val g = LinkedHashMap<String, Row>()
        val bd = bills ?: StockRange.billDays(sales) // v150: bika tag wala maal apne bill ke din gaya
        fun row(k: String, sil: Boolean) = g.getOrPut(k) { Row(k, sil) }
        fun pass(it: Doc): Boolean {
            val sil = isSilver(it)
            if (metal == "GOLD" && sil) return false
            if (metal == "SILVER" && !sil) return false
            if (cat != "ALL" && it.str("category").ifEmpty { "Other" } != cat) return false
            return true
        }
        for (item in inventory) {
            if (item.str("status") == "cancelled" || !pass(item) || dup?.invoke(item) == true) continue // v156
            val added = dk(item["addedDate"])
            if (added.isNotEmpty() && added > day) continue
            val act = StockRange.outDay(item, bd)?.toString().orEmpty()
            val st = item.str("status")
            val gone = st == "sold" || st == "removed" || st == "extracted"
            if (gone && act.isNotEmpty() && act < day) continue
            val pcs = pInt(item["pieces"]).let { if (it == 0) 1 else it }
            val wt = anyNum(item.or("netWt", "grossWt", "weight"))
            val r = row(item.str("category").ifEmpty { "Other" }, isSilver(item))
            if (added == day) { r.aQ += pcs; r.aW += wt } else { r.oQ += pcs; r.oW += wt }
            if (gone && act == day && !(st == "sold" && item.str("barcode").startsWith("LOOSE"))) { r.gQ += pcs; r.gW += wt }
            if (st == "stock" || st == "order_reserved" || (gone && act > day)) { r.cQ += pcs; r.cW += wt }
        }
        // Loose maal jo bik gaya
        val addOf = if (bills != null && bills.isEmpty()) emptyMap() else inventory.associate { it.str("id").ifEmpty { it.str("_docId") } to dk(it["addedDate"]) } // v150
        for (sale in sales) {
            if (sale.str("status") == "cancelled") continue
            val sd = dk(sale["date"])
            if (sd.isEmpty() || sd < day) continue
            for (si in sale.list("items")) {
                if (!si.str("barcode").startsWith("LOOSE") || !pass(si)) continue
                val k = si.str("category").ifEmpty { "Other" }
                val r = g[k] ?: continue
                val q = pInt(si.or("sellQty", "sellPieces", "qty") ?: 1)
                var w = anyNum(si.or("sellWt", "saleWt", "soldWt"))
                if (w <= 0) w = anyNum(si.or("netWt", "weight", "grossWt"))
                val ad = addOf[si.str("id")].orEmpty()
                if (ad.isNotEmpty() && ad > day) continue // tab tak yeh maal aaya hi nahi tha
                if (ad.isNotEmpty() && ad == day) { r.aQ += q; r.aW += w } else { r.oQ += q; r.oW += w }
                if (sd == day) { r.gQ += q; r.gW += w } else { r.cQ += q; r.cW += w }
            }
        }
        return g
    }

    data class DayOut(val day: String, val rows: List<Row>, val tot: Tot)

    /** processAndRenderLedger: din-ba-din, bina aane-jaane wale din chhod kar (pehla aur aakhri din rehta hai) */
    fun range(inventory: List<Doc>, sales: List<Doc>, from: LocalDate, to: LocalDate, metal: String, cat: String): Pair<List<DayOut>, Tot?> {
        val out = ArrayList<DayOut>()
        var first: Tot? = null; var last: Tot? = null
        var aQ = 0; var aW = 0.0; var gQ = 0; var gW = 0.0
        var d = from; var n = 0
        val bd = StockRange.billDays(sales); val dup = StockRange.tagDup(inventory)
        while (!d.isAfter(to) && n < 400) {
            val k = d.toString()
            val rows = compute(inventory, sales, k, metal, cat, bd, dup).values.filter { it.any }.sortedBy { it.cat }
            val t = total(rows)
            if (first == null) first = t
            last = t
            aQ += t.aQ; aW += t.aW; gQ += t.gQ; gW += t.gW
            val moved = rows.filter { it.moved }
            if (moved.isNotEmpty() || d == from || d == to) out.add(DayOut(k, moved, t))
            d = d.plusDays(1); n++
        }
        val sum = if (first != null && last != null) Tot(first.oQ, first.oW, aQ, aW, gQ, gW, last.cQ, last.cW) else null
        return out to sum
    }
}

// ============================ REPORTS (reports.html calc) ============================
object Rep {
    class R {
        var sale = 0.0; var net = 0.0; var bills = 0; var gstBills = 0; var goldWt = 0.0; var silWt = 0.0
        var making = 0.0; var gst = 0.0; var taxable = 0.0; var paid = 0.0; var ogDed = 0.0; var udhariBaaki = 0.0
        var ogWt = 0.0; var ogVal = 0.0; var purGold = 0.0; var purGoldFine = 0.0; var purSil = 0.0; var purAmt = 0.0
        var ordNew = 0; var ordVal = 0.0; var ordAdv = 0.0; var ordDone = 0; var udhariAayi = 0.0
        var loanGiven = 0.0; var loanBack = 0.0; var byaaj = 0.0; var exp = 0.0
        val expCat = LinkedHashMap<String, Double>()
        val byDay = HashMap<String, Double>()
        val cat = LinkedHashMap<String, CatSum>()
        val profit get() = making + byaaj - exp
    }
    class CatSum(var wt: Double = 0.0, var amt: Double = 0.0, var pcs: Double = 0.0, val silver: Boolean)

    class Data(
        val sales: List<Doc>, val orders: List<Doc>, val purchases: List<Doc>, val cashflow: List<Doc>,
        val loans: List<Doc>, val oldGold: List<Doc>, val customers: List<Doc>, val merchants: List<Doc>,
        val deposits: List<Doc>, val schemes: List<Doc>, val milan: Any?,
    ) {
        val custMap: Map<String, Doc> = customers.associateBy { it.str("id") }
    }

    private fun n(v: Any?) = anyNum(v)
    private val silRx = Regex("SIL|92\\.5|99\\.9|CHANDI", RegexOption.IGNORE_CASE)

    fun silv(metal: Any?, purity: Any?, barcode: Any? = null): Boolean =
        if (truthy(metal)) metal.toString().lowercase() == "silver"
        else silRx.containsMatchIn(purity?.toString() ?: "") || (barcode?.toString() ?: "").uppercase().startsWith("SIL")

    private val sBox = Regex("^\\s*s\\s*box|silver|chandi|chaandi", RegexOption.IGNORE_CASE)
    private val sName = Regex("silver|chandi|chaandi", RegexOption.IGNORE_CASE)
    fun isSilvItem(i: Doc): Boolean {
        if (sBox.containsMatchIn(i.str("category")) || sName.containsMatchIn(i.str("name"))) return true
        if (silv(null, i["purity"], i["barcode"])) return true
        val w = n(i.or("netWt", "weight")) * (n(i["sellQty"]).let { if (it == 0.0) 1.0 else it }); val t = abs(n(i["total"]))
        if (w > 0 && t > 0 && t / w < 1500) return true
        return i.str("metal").lowercase() == "silver"
    }

    fun isOrderBill(s: Doc) = truthy(s["orderId"]) || s.str("jobType") == "Order"
    fun billGross(s: Doc) = if (isOrderBill(s)) n(s["grandTotal"]) else n(s["grandTotal"]) + n(s["oldGoldDeduction"])
    fun validSale(s: Doc) = s.str("status") != "cancelled" && !truthy(s["isOldKhataEntry"])
    fun custName(d: Data, s: Doc): String =
        d.custMap[s.str("customerId")]?.str("name")?.ifEmpty { null } ?: (s.or("custName", "customerName")?.toString() ?: "Walk-in")

    private val expNot = listOf("vyapari", "merchant", "contra", "transfer", "loan", "girvi", "deposit", "purchase", "khareed", "refund", "reversal", "cancel", "settlement", "cash milan", "old gold", "bank me", "scheme", "bc ", "udhari", "order", "repair", "others", "other income", "owner", "withdrawal")
    fun isExp(c: Doc): Boolean {
        if (c.str("type").ifEmpty { "OUT" }.uppercase() != "OUT") return false
        val cat = c.str("category").lowercase()
        if (cat.contains("ghar")) return false
        if (cat.contains("expense") || cat.contains("kharcha") || cat == "salary") return true
        if (!truthy(c["isManual"])) return false
        return expNot.none { cat.contains(it) }
    }

    fun calc(d: Data, test: (String) -> Boolean): R {
        val r = R()
        for (sl in d.sales) {
            if (!validSale(sl)) continue
            val k = dk(sl["date"]); if (!test(k)) continue
            val gross = billGross(sl)
            r.sale += gross; r.net += gross - n(sl["oldGoldDeduction"]); r.bills++
            val g = n(sl.or("gst", "gstAmount"))
            r.gst += g; if (g > 0) r.gstBills++
            r.taxable += n(sl["subTotal"]) - n(sl["discount"])
            r.paid += n(sl["paidAmount"]); r.ogDed += n(sl["oldGoldDeduction"]); r.udhariBaaki += max(0.0, n(sl["pendingAmount"]))
            r.byDay[k] = (r.byDay[k] ?: 0.0) + gross
            for (i in sl.list("items")) {
                val sq = n(i["sellQty"]).let { if (it == 0.0) 1.0 else it }
                val w = n(i.or("netWt", "weight")) * sq
                val old = truthy(i["isOldGold"])
                val isS = if (old) silv(i["metal"], i["purity"], i["barcode"]) else isSilvItem(i)
                if (old) { if (!isS) { r.ogWt += n(i.or("netWt", "weight")); r.ogVal += abs(n(i.or("total", "baseAmount"))) }; continue }
                if (isS) r.silWt += w else r.goldWt += w
                r.making += n(if (i["makingAmount"] != null) i["makingAmount"] else i["finalMaking"])
                val ck = i.str("category").ifEmpty { "Other" } + if (isS) " (Chaandi)" else ""
                val c = r.cat.getOrPut(ck) { CatSum(silver = isS) }
                c.wt += w; c.amt += n(i["total"]); c.pcs += (n(i["sellQty"]).takeIf { it != 0.0 } ?: n(i["pieces"]).takeIf { it != 0.0 } ?: 1.0)
            }
        }
        for (o in d.orders) {
            if (truthy(o["isDeleted"]) || o.str("status") == "deleted" || (truthy(o["jobType"]) && o.str("jobType") != "Order")) continue
            if (test(dk(o.or("orderDate", "date")))) {
                r.ordNew++
                if (o.str("status") != "cancelled") r.ordVal += n(o.or("grandTotal", "estAmount"))
                if (!(o.str("status") == "cancelled" && truthy(o["oldGoldReturned"])) && n(o["oldGoldValue"]) > 0) {
                    val snap = o.map("oldGoldAtOrder")
                    r.ogWt += n(if (snap != null) snap["net"] else o["oldGoldNet"]); r.ogVal += n(if (snap != null) snap["value"] else o["oldGoldValue"])
                }
            }
            if (truthy(o["billedDate"]) && test(dk(o["billedDate"]))) {
                r.ordDone++
                o.map("oldGoldAtOrder")?.let { s -> r.ogWt += n(o["oldGoldNet"]) - n(s["net"]); r.ogVal += n(o["oldGoldValue"]) - n(s["value"]) }
            }
        }
        for (x in d.oldGold) {
            if (x.str("type") != "BUY" || truthy(x["saleId"]) || truthy(x["isPos"]) || !test(dk(x["date"]))) continue
            if (silv(x["metal"], x["purity"])) continue
            r.ogWt += n(x["netWt"]); r.ogVal += abs(n(x["amount"]))
        }
        for (p in d.purchases) {
            if (p.str("category").startsWith("Jobwork") || p.str("status") == "cancelled" || !test(dk(p["date"]))) continue
            val w = n(p.or("totalNetWeight", "totalWeight"))
            if (silv(p["metal"], p["purity"])) r.purSil += w else { r.purGold += w; r.purGoldFine += n(p["totalFineWeight"]) }
            r.purAmt += n(p["totalAmount"])
        }
        for (c in d.cashflow) {
            if (!test(dk(c["date"]))) continue
            val cat = c.str("category")
            val t = c.str("type").ifEmpty { "OUT" }.uppercase()
            if (t == "IN" && (cat == "Order Advance" || cat == "Order Payment")) r.ordAdv += abs(n(c["amount"]))
            if (t == "IN" && cat in listOf("Purani Udhari Jama", "Customer Due Recovery", "POS Due Payment")) r.udhariAayi += abs(n(c["amount"]))
            if (isExp(c)) { val a = abs(n(c["amount"])); r.exp += a; val kk = cat.ifEmpty { "Other" }; r.expCat[kk] = (r.expCat[kk] ?: 0.0) + a }
        }
        for (l in d.loans) {
            if (l["oldBook"] != true && test(dk(l["date"]))) r.loanGiven += n(l["amount"]) // v171: purani book alag
            l.list("topUps").forEach { t -> if (test(dk(t["date"]))) r.loanGiven += n(t["amount"]) }
            l.list("payments").forEach { p -> if (!OldBook.isOld(p) && test(dk(p["date"]))) { r.byaaj += abs(n(p["interestPaid"])); r.loanBack += abs(n(p["principalPaid"])) } }
        }
        return r
    }

    data class BillRow(val s: Doc, val k: String, val inv: String, val name: String, val mobile: String, val gw: Double, val sw: Double,
                       val gross: Double, val og: Double, val paid: Double, val due: Double, val gst: Double, val ord: Boolean)

    fun bills(d: Data, test: (String) -> Boolean): List<BillRow> = d.sales.filter { validSale(it) && test(dk(it["date"])) }.map { s ->
        val c = d.custMap[s.str("customerId")]
        var gw = 0.0; var sw = 0.0
        s.list("items").forEach { i ->
            if (truthy(i["isOldGold"])) return@forEach
            val w = n(i.or("netWt", "weight")) * (n(i["sellQty"]).let { if (it == 0.0) 1.0 else it })
            if (isSilvItem(i)) sw += w else gw += w
        }
        BillRow(s, dk(s["date"]), s.str("invoiceNo").ifEmpty { "#" + s.str("id") }, custName(d, s),
            c?.str("mobile")?.ifEmpty { null } ?: s.str("custMobile"), gw, sw, billGross(s), n(s["oldGoldDeduction"]),
            n(s["paidAmount"]), max(0.0, n(s["pendingAmount"])), n(s.or("gst", "gstAmount")), isOrderBill(s))
    }.sortedByDescending { it.k + it.s.str("date") }

    // ---------- Paisa Kahan Hai (renderPaisa) ----------
    class Paisa(
        val milanDay: String?, val cash: Double?, val bank: Double?,
        val loanPrin: Double, val loanCnt: Int, val udhari: Double, val dueList: List<Triple<String, String, Pair<Double, Int>>>,
        val kGold: Double, val kSil: Double, val kPend: Double, val kCnt: Int,
        val dep: Double, val sch: Double, val schCnt: Int, val ordAdv: Double, val ordOg: Double, val ordCnt: Int,
        val vDena: Double, val vLena: Double, val gDena: Double, val gLena: Double,
    )

    private val sil925 = Regex("SIL|92\\.5", RegexOption.IGNORE_CASE)

    @Suppress("UNCHECKED_CAST")
    fun paisa(d: Data): Paisa {
        val hist = (d.milan as? Map<String, Any?>) ?: emptyMap()
        val days = hist.keys.filter { (hist[it] as? Map<String, Any?>)?.get("snapshot") != null }.sorted()
        val locked = days.filter { (hist[it] as? Map<String, Any?>)?.get("isLocked") == true }
        val lastK = (if (locked.isNotEmpty()) locked else days).lastOrNull()
        val snap = lastK?.let { (hist[it] as? Map<String, Any?>)?.get("snapshot") as? Map<String, Any?> }

        var loanPrin = 0.0; var loanCnt = 0
        d.loans.filter { it.str("status") == "active" }.forEach { l ->
            loanCnt++
            val led = l.list("ledger")
            loanPrin += if (led.isNotEmpty()) n(led.last()["closingPrincipal"]) else n(l["amount"])
            loanPrin += l.list("topUps").sumOf { t -> max(0.0, n(t["amount"]) - n(t["paidPrincipal"])) }
        }
        val dueBy = LinkedHashMap<String, Triple<String, String, Pair<Double, Int>>>()
        d.sales.forEach { s ->
            if (s.str("status") == "cancelled") return@forEach
            val due = n(s["pendingAmount"]); if (due <= 0) return@forEach
            val key = s.str("customerId").ifEmpty { custName(d, s) }
            val old = dueBy[key]
            dueBy[key] = Triple(old?.first ?: custName(d, s), old?.second ?: (d.custMap[s.str("customerId")]?.str("mobile") ?: ""),
                ((old?.third?.first ?: 0.0) + due) to ((old?.third?.second ?: 0) + 1))
        }
        val dueList = dueBy.values.sortedByDescending { it.third.first }

        var kGold = 0.0; var kSil = 0.0; var kPend = 0.0; var kCnt = 0
        d.orders.forEach { o ->
            if (truthy(o["isDeleted"]) || o.str("status") != "in_progress") return@forEach
            val isS = sil925.containsMatchIn(o.str("issuedPurity")) || o.str("metal") == "Silver"
            val fw = n(o["issuedFineWt"]); val gw = n(o.or("issuedGrossWt", "issuedNetWt"))
            if (fw > 0) { kCnt++; if (isS) kSil += fw else kGold += fw } else if (gw > 0) { kCnt++; kPend += gw }
        }
        var dep = 0.0
        d.deposits.forEach { x -> val a = n(x["amount"]); if (x.str("type") == "IN") dep += a else if (x.str("type") == "OUT") dep -= a }
        var sch = 0.0; var schCnt = 0
        d.schemes.filter { it.str("status") == "active" }.forEach { s -> schCnt++; s.list("ledger").forEach { m -> if (m.str("status") == "paid") sch += n(m.or("amount") ?: s["amount"]) } }
        val openSt = setOf("pending", "in_progress", "with_karigar", "completed", "ready")
        var ordAdv = 0.0; var ordOg = 0.0; var ordCnt = 0
        d.orders.filter { o -> !truthy(o["isDeleted"]) && o.str("status") in openSt && (!truthy(o["jobType"]) || o.str("jobType") == "Order") }
            .forEach { o -> ordCnt++; ordAdv += n(o["advancePaid"]); ordOg += n(o["oldGoldValue"]) }
        val pendG = HashMap<String, Double>()
        d.orders.forEach { o -> if (o.str("status") == "in_progress" && n(o["issuedFineWt"]) > 0 && !sil925.containsMatchIn(o.str("issuedPurity"))) pendG[o.str("merchantId")] = (pendG[o.str("merchantId")] ?: 0.0) + n(o["issuedFineWt"]) }
        var vDena = 0.0; var vLena = 0.0; var gDena = 0.0; var gLena = 0.0
        d.merchants.forEach { m ->
            val c = n(m["balance"]); if (c > 0) vDena += c else vLena += -c
            val g = n(m["goldBalance"]) - (pendG[m.str("id")] ?: 0.0)
            if (g > 0.0005) gDena += g else if (g < -0.0005) gLena += -g
        }
        return Paisa(lastK, snap?.let { n(it["closingCash"]) }, snap?.let { n(it["closingBank"]) }, loanPrin, loanCnt,
            dueList.sumOf { it.third.first }, dueList, kGold, kSil, kPend, kCnt, dep, sch, schCnt, ordAdv, ordOg, ordCnt, vDena, vLena, gDena, gLena)
    }
}

// ============================ DAYBOOK (daybook.html cashflow hissa) ============================
object DayCash {
    /** daybook.html getMoneyType */
    fun moneyType(mode: String): String {
        if (mode.isEmpty()) return "cash"
        val m = mode.lowercase()
        if (listOf("upi", "bank", "card", "online", "cheque", "transfer").any { m.contains(it) }) return "bank"
        if (listOf("metal", "system", "wallet", "-").any { m.contains(it) }) return "none"
        return "cash"
    }

    data class Entry(val doc: Doc, val isIn: Boolean, val amount: Double, val bank: Double, val cash: Double, val bucket: String, val party: String, val desc: String)
    data class Bucket(val title: String, val isIn: Boolean, val total: Double, val items: List<Entry>)
    data class Out(
        val openCash: Double, val openBank: Double,
        val inCash: Double, val inBank: Double, val outCash: Double, val outBank: Double,
        val jama: List<Bucket>, val nama: List<Bucket>,
    ) {
        val closeCash get() = openCash + inCash - outCash
        val closeBank get() = openBank + inBank - outBank
    }

    fun compute(cf: List<Doc>, sales: List<Doc>, purchases: List<Doc>, oldGold: List<Doc>, loans: List<Doc>, day: String, opening: ShopOpening.O? = ShopOpening.cur): Out {
        var openCash = 0.0; var openBank = 0.0
        ShopOpening.upTo(day, opening)?.let { openCash += it.cash; openBank += it.bank } // v152 dukaan ka opening
        var inC = 0.0; var inB = 0.0; var outC = 0.0; var outB = 0.0
        val entries = ArrayList<Entry>()
        for (f in cf) {
            val raw = anyNum(f["amount"]); val amt = abs(raw)
            if (amt == 0.0) continue
            val mt = moneyType(f.str("mode")); if (mt == "none") continue
            var t = f.str("type").ifEmpty { "OUT" }
            if (raw < 0 && t == "IN") t = "OUT"
            val isIn = t == "IN"
            val fd = dk(f["date"])
            if (fd < day) {
                val s = if (isIn) amt else -amt
                if (mt == "bank") openBank += s else openCash += s
                continue
            }
            if (fd != day) continue
            val cat = f.str("category").lowercase(); val note = f.str("note").lowercase()
            // Bill ka split payment: us din ki payments se cash/bank alag (addPhysicalFlow)
            var c = 0.0; var b = 0.0
            val linkedSale = sales.firstOrNull { s -> s.str("invoiceNo").isNotEmpty() && note.contains(s.str("invoiceNo").lowercase()) }
            val pays = linkedSale?.list("payments")?.filter { dk(it["date"]) == day } ?: emptyList()
            if (linkedSale != null && f.str("mode").contains(",") && linkedSale.list("payments").isNotEmpty()) {
                pays.forEach { p -> val a = abs(anyNum(p["amount"])); val m2 = moneyType(p.str("mode")); if (a > 0 && m2 != "none") { if (m2 == "bank") b += a else c += a } }
            } else { if (mt == "bank") b = amt else c = amt }
            if (isIn) { inC += c; inB += b } else { outC += c; outB += b }

            val isOrder = cat.contains("order") || cat.contains("repair") || note.contains("ord-") || truthy(f["orderId"])
            val isSale = cat.contains("sale") || cat.contains("pos") || note.contains("inv-") || note.contains("bill")
            val isPur = cat.contains("purchase") || note.contains("pur-")
            val isCancel = cat.contains("cancellation") || note.contains("reversal")
            val isOld = cat.contains("old") || cat.contains("ur-") || note.contains("ur-")
            val linkedPur = purchases.any { p -> note.contains("pur-${p.str("id")}") }
            val linkedOld = oldGold.any { o -> note.contains("ur-${o.str("id")}") || note.contains("melt-${o.str("id")}") }
            val linkedLoan = loans.any { l -> val id = l.str("id"); note.contains("ln-$id") || ((cat.contains("loan") || note.contains("loan")) && Regex("\\b${Regex.escape(id)}\\b").containsMatchIn(note)) }
            val bucket = when {
                isCancel -> "Cancel / Wapsi"
                linkedLoan -> if (isIn) "Girvi jama / byaaj" else "Girvi diya"
                linkedSale != null || (isSale && !isOrder) -> if (isIn) "Bikri (Bill)" else "Bill wapsi"
                linkedPur || (isPur && !isOrder) -> if (isIn) "Kharidi wapsi" else "Kharidi (Purchase)"
                linkedOld || isOld -> if (isIn) "Purana sona becha" else "Purana sona khareeda"
                isOrder -> if (isIn) "Order / Repair advance" else {
                    val nd = (f.str("category") + " " + f.str("note")).lowercase()
                    if (nd.contains("karigar") || nd.contains("merchant") || nd.contains("pay")) "Vyapari / Karigar payment" else "Order cancel refund"
                }
                cat.contains("merch") || cat.contains("rate cut") || note.contains("set-") -> if (isIn) "Vyapari se wapas" else "Vyapari / Karigar payment"
                cat.contains("scheme") || note.contains("sch-") -> if (isIn) "BC kist" else "BC payout"
                cat.contains("deposit") || note.contains("dep-") -> if (isIn) "Customer deposit (amanat)" else "Deposit wapas"
                isIn -> "Doosri aavak"
                cat.contains("expense") || cat.contains("salary") || cat.contains("rent") -> "Dukaan kharch"
                else -> "Doosri javak"
            }
            entries.add(Entry(f, isIn, c + b, b, c, bucket, f.str("partyName").ifBlank { f.str("merchantName") }, f.str("note").ifBlank { f.str("category") }))
        }
        fun group(isIn: Boolean) = entries.filter { it.isIn == isIn }.groupBy { it.bucket }
            .map { (k, v) -> Bucket(k, isIn, v.sumOf { it.amount }, v.sortedBy { Fmt.parse(it.doc["date"])?.k() ?: 0L }) }
            .sortedByDescending { it.total }
        return Out(openCash, openBank, inC, inB, outC, outB, group(true), group(false))
    }
}

// ============================ QUICK BOOK (quick.html _qbRenderNow, paisa hissa) ============================
object QuickCash {
    /** quick.html getMoneyType (daybook se thoda alag: gpay = bank, wallet/transfer alag nahi) */
    fun moneyType(mode: String): String {
        if (mode.isEmpty()) return "cash"
        val m = mode.lowercase()
        if (listOf("upi", "bank", "card", "online", "cheque", "gpay").any { m.contains(it) }) return "bank"
        if (listOf("metal", "system", "-").any { m.contains(it) }) return "none"
        return "cash"
    }

    fun isMilanAdj(c: Doc): Boolean =
        truthy(c["isCashMilanAdj"]) || c.str("category").lowercase().contains("cash milan") || c.str("note").lowercase().contains("[cash-milan-adj]")

    data class Line(val doc: Doc, val isIn: Boolean, val amount: Double, val bank: Boolean)
    data class Out(
        val locked: Boolean, val prevLock: String?,
        val openCash: Double, val openBank: Double,
        val inCash: Double, val inBank: Double, val outCash: Double, val outBank: Double,
        val closeCash: Double, val closeBank: Double,
        val lines: List<Line>, val counted: Double?, val missedDays: List<String>,
    )

    @Suppress("UNCHECKED_CAST")
    fun compute(cf: List<Doc>, milan: Any?, day: String, today: String = LocalDate.now().toString(), opening: ShopOpening.O? = ShopOpening.cur): Out {
        val hist = (milan as? Map<String, Any?>) ?: emptyMap()
        fun rec(d: String) = hist[d] as? Map<String, Any?>
        val locked = rec(day)?.get("isLocked") == true
        val lockedSnap = if (locked) rec(day)?.get("snapshot") as? Map<String, Any?> else null
        val prev = hist.keys.filter { it < day && rec(it)?.get("isLocked") == true && rec(it)?.get("snapshot") != null }.maxOrNull()
        val prevSnap = prev?.let { rec(it)?.get("snapshot") as? Map<String, Any?> }
        var openCash = prevSnap?.let { anyNum(it["closingCash"]) } ?: 0.0
        var openBank = prevSnap?.let { anyNum(it["closingBank"]) } ?: 0.0
        ShopOpening.forDay(day, prev, opening)?.let { openCash += it.cash; openBank += it.bank } // v152 dukaan ka opening
        val start = prev ?: "0000-00-00"
        var inC = 0.0; var inB = 0.0; var outC = 0.0; var outB = 0.0
        val lines = ArrayList<Line>()
        for (c in cf) {
            val raw = anyNum(c["amount"]); val amt = abs(raw)
            val d = dk(c["date"])
            val mt = moneyType(c.str("mode")); if (mt == "none") continue
            var t = c.str("type").ifEmpty { "OUT" }
            if (raw < 0 && t == "IN") t = "OUT"
            val isIn = t == "IN"
            if (d > start && d < day) {
                val s = if (isIn) amt else -amt
                if (mt == "bank") openBank += s else openCash += s
            } else if (d == day) {
                if (isIn) { if (mt == "bank") inB += amt else inC += amt } else { if (mt == "bank") outB += amt else outC += amt }
                if (amt > 0) lines.add(Line(c, isIn, amt, mt == "bank"))
            }
        }
        if (lockedSnap != null) {
            openCash = anyNum(lockedSnap["openCash"]); openBank = anyNum(lockedSnap["openBank"])
            inC = anyNum(lockedSnap["todayCashIn"]); inB = anyNum(lockedSnap["todayBankIn"])
            outC = anyNum(lockedSnap["todayCashOut"]); outB = anyNum(lockedSnap["todayBankOut"])
        }
        val closeC = lockedSnap?.let { anyNum(it["closingCash"]) } ?: (openCash + inC - outC)
        val closeB = lockedSnap?.let { anyNum(it["closingBank"]) } ?: (openBank + inB - outB)
        val counted = (rec(day)?.get("denoms") as? Map<String, Any?>)?.let { dn ->
            if (truthy(dn["directTotal"])) anyNum(dn["directTotal"])
            else (anyNum(dn["d500"]) * 500 + anyNum(dn["d200"]) * 200 + anyNum(dn["d100"]) * 100 + anyNum(dn["d50"]) * 50 +
                anyNum(dn["d20"]) * 20 + anyNum(dn["d10"]) * 10 + anyNum(dn["dCoins"])).takeIf { it > 0 }
        }
        // Pichhle din jinki entry hai par milan (lock) nahi hua
        val lastLocked = hist.keys.filter { rec(it)?.get("isLocked") == true }.maxOrNull() ?: "0000-00-00"
        val missed = cf.asSequence().map { dk(it["date"]) }.filter { it.length == 10 && it > lastLocked && it < today }.distinct().sorted().toList()
        return Out(locked, prev, openCash, openBank, inC, inB, outC, outB, closeC, closeB,
            lines.sortedBy { Fmt.parse(it.doc["date"])?.k() ?: 0L }, counted, missed)
    }
}

// ============================ HUID (huid.html huidSummary + huid-box.js niyam) ============================
object Huid {
    fun isSilver(i: Doc): Boolean {
        if (i.str("metal") == "Silver") return true
        if (i.str("metal") == "Gold") return false
        val p = i.str("purity").uppercase()
        return p.contains("SIL") || p.contains("92.5") || p.contains("S BOX")
    }
    fun cleanBc(b: String) = b.trim().replace(Regex("-REM-[A-Za-z0-9]+$", RegexOption.IGNORE_CASE), "").replace(Regex("-EXT-[A-Za-z0-9]+$", RegexOption.IGNORE_CASE), "")
    fun wtOf(i: Doc): Double = if (i["netWt"] != null && i["netWt"] != "") anyNum(i["netWt"]) else anyNum(i.or("grossWt", "weight"))
    fun inStock(i: Doc) = (i.str("status") == "stock" || i.str("status") == "order_reserved") && !i.str("barcode").uppercase().startsWith("LOOSE")
    fun hasHuid(i: Doc) = i.str("huid").trim().isNotEmpty()
    fun needsHuid(i: Doc) = !isSilver(i) && wtOf(i) >= 2 && !hasHuid(i)
    fun hasPhoto(i: Doc) = (i.or("image", "imageUrl", "imageLink", "photo", "photoThumb")?.toString() ?: "").isNotBlank() || truthy(i["photoRef"])

    fun karat(p: String): String {
        val s = p.uppercase().replace(Regex("\\s+"), "")
        return when {
            Regex("24|999|995").containsMatchIn(s) -> "24K"
            Regex("22|916|91\\.6").containsMatchIn(s) -> "22K"
            Regex("20|833").containsMatchIn(s) -> "20K"
            Regex("18|750").containsMatchIn(s) -> "18K"
            Regex("14|585").containsMatchIn(s) -> "14K"
            else -> s.ifEmpty { "Bina karat" }
        }
    }

    data class K(val k: String, var dn: Int = 0, var dw: Double = 0.0, var bn: Int = 0, var bw: Double = 0.0)
    fun summary(all: List<Doc>): Pair<List<K>, Pair<Int, Double>> {
        val g = LinkedHashMap<String, K>(); var sN = 0; var sW = 0.0
        all.filter { inStock(it) && !isSilver(it) }.forEach { i ->
            val w = wtOf(i)
            if (w < 2) { sN++; sW += w; return@forEach }
            val x = g.getOrPut(karat(i.str("purity"))) { K(karat(i.str("purity"))) }
            if (hasHuid(i)) { x.dn++; x.dw += w } else { x.bn++; x.bw += w }
        }
        val order = listOf("24K", "22K", "20K", "18K", "14K")
        val keys = g.values.sortedWith(compareBy<K>({ order.indexOf(it.k).let { i -> if (i < 0) 99 else i } }, { it.k }))
        return keys to (sN to sW)
    }
}

// ============================ RATE CUT (ratecut.html) ============================
object RateCutCalc {
    @Suppress("UNCHECKED_CAST")
    fun purityFactor(key: String, rates: Map<String, Any?>): Double = when (key) {
        "24K" -> 1.0; "22K" -> 0.9166; "18K" -> 0.75
        else -> ((rates["customPurities"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }
            ?.firstOrNull { it["name"]?.toString() == key }?.let { anyNum(it["pct"]) / 100 }) ?: 1.0
    }

    /** autoFillRate: per gram, basis 99.5 par ×0.995 */
    fun autoRate(purity: String, basis995: Boolean, rates: Map<String, Any?>): Long {
        val r24 = anyNum(rates["rate24k"]); val r22 = anyNum(rates["rate22k"])
        val rate = when (purity) {
            "22K" -> r22; "24K" -> r24
            "18K" -> anyNum(rates["rate18k"]).let { if (it > 0) it else r22 * 0.82 }
            else -> r24 * purityFactor(purity, rates)
        }
        var pg = rate / 10
        if (basis995 && pg > 0) pg *= 0.995
        return pg.roundToLong()
    }

    fun pureRate(entered: Double, basis995: Boolean): Double = if (entered <= 0) 0.0 else if (basis995) entered / 0.995 else entered
}

/** JS parseFloat(v.toFixed(d)) — asli binary value par half-up (21.6135 → 21.613, jaisa browser karta hai) */
fun jsFixed(v: Double, d: Int): Double =
    if (v.isNaN() || v.isInfinite()) v else java.math.BigDecimal(v).setScale(d, java.math.RoundingMode.HALF_UP).toDouble()
