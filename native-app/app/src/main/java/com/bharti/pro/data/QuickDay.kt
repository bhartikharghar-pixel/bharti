package com.bharti.pro.data

import java.time.LocalDate

/**
 * quick.html _qbRenderNow ka poora "snapshot" hissa — Cash Milan lock isi ko save karta hai:
 *  rokad (cash / bank, adjust entry alag), uchina (open / close), sona Net / Old / Mix (open / close).
 * Har line website ke code se hubahu; random data par website ka asli code chala kar milaya gaya hai.
 */
object QuickDay {
    // ---------------- JS jaise chhote helper ----------------
    /** JS parseFloat */
    fun pf(v: Any?): Double = when (v) {
        null -> 0.0
        is Number -> v.toDouble().let { if (it.isNaN()) 0.0 else it }
        is Boolean -> 0.0
        else -> Regex("^\\s*[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?").find(v.toString())?.value?.trim()?.toDoubleOrNull() ?: 0.0
    }

    /** quick.html parseNum */
    fun pn(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        null -> 0.0
        else -> if (!truthy(v)) 0.0 else pf(v.toString().replace(",", "").replace(Regex("[^\\d.-]"), ""))
    }

    /** JS String(v) (Firestore number -> "22", "22.5") */
    fun js(v: Any?): String = when (v) {
        null -> ""
        is Double -> if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()
        else -> v.toString()
    }
    private fun jsOr(d: Doc, vararg k: String): String = js(d.or(*k))

    /** toLocalDateStr */
    fun day(v: Any?): String {
        if (!truthy(v)) return ""
        val s = js(v).trim()
        if (s.contains("T")) Fmt.parse(v)?.let { return it.toLocalDate().toString() }
        return s.split("T")[0].split(" ")[0].trim()
    }

    class Ctx(val customSilver: List<String>, val goldCats: List<String>, val silverCats: List<String>)

    @Suppress("UNCHECKED_CAST")
    fun ctx(rates: Any?, goldCats: Any?, silverCats: Any?): Ctx {
        val cs = ((rates as? Map<String, Any?>)?.get("customSilverPurities") as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.get("name")?.let { n -> js(n) } } ?: emptyList()
        fun l(v: Any?) = (v as? List<*>)?.mapNotNull { it?.let { x -> js(x) } } ?: emptyList()
        return Ctx(cs, l(goldCats), l(silverCats))
    }

    fun checkIsSilver(c: Ctx, purity: Any?): Boolean {
        if (!truthy(purity)) return false
        val p = js(purity).uppercase()
        if (p.contains("SIL") || p.contains("92.5") || p.contains("99.9")) return true
        return c.customSilver.any { it.uppercase() == p }
    }

    fun isGold(c: Ctx, i: Doc?): Boolean {
        if (i == null) return true
        if ((i["repairMeta"] as? Map<*, *>)?.get("metal") == "Silver") return false // v118: chandi ki repair
        val bc = js(i["barcode"])
        if (truthy(i["barcode"]) && (bc.uppercase().startsWith("SIL") || bc.uppercase().startsWith("BARSLV"))) return false
        if (truthy(i["metal"]) && js(i["metal"]).lowercase() == "silver") return false
        if (checkIsSilver(c, i["purity"])) return false
        val text = listOf("metal", "metalType", "category", "itemName", "name", "purity", "type", "oldGoldType", "description")
            .joinToString(" ") { k -> if (truthy(i[k])) js(i[k]) else "" }.lowercase()
        if (listOf("silver", "chandi", "payal", "sterling", "imitation").any { text.contains(it) }) return false
        val cat = jsOr(i, "category", "itemName", "name")
        if (cat.isNotEmpty()) {
            val onlySil = c.silverCats.any { it.lowercase() == cat.lowercase() } && c.goldCats.none { it.lowercase() == cat.lowercase() }
            if (onlySil) return false
        }
        return true
    }

    fun isLangadi(bc: Any?): Boolean { val b = js(bc).uppercase(); return b.startsWith("BARGLD") || b.startsWith("LOOSE-FIN") }
    fun isMixInv(i: Doc): Boolean {
        val cat = js(i["category"]).uppercase(); val src = js(i["source"]).lowercase()
        return cat == "LANGADI" || cat == "REFINERY" || cat == "MIXED GOLD" || cat == "FINE" || src.startsWith("melt_") || isLangadi(i["barcode"])
    }

    fun safeNet(i: Doc?): Double {
        if (i == null) return 0.0
        val n = pn(i.or("netWt", "netWeight", "totalNetWeight", "net_wt"))
        if (n > 0) return n
        val g = pn(i.or("grossWt", "totalGrossWeight", "grossWeight", "weight", "totalWeight"))
        val s = pn(i.or("stoneWt", "totalStoneWeight", "stoneWeight"))
        if (g > 0) return Math.max(0.0, g - s)
        return 0.0
    }

    private fun addDays(d: String, n: Long) = LocalDate.parse(d).plusDays(n).toString()

    // ---------------- Uchina ----------------
    @Suppress("UNCHECKED_CAST")
    fun uchinaActive(list: Any?, target: String, opening: Boolean): List<Map<String, Any?>> {
        val recs = (list as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
        val f = recs.filter { u ->
            val g = if (truthy(u["givenDate"])) js(u["givenDate"]) else "2000-01-01"
            val r = if (truthy(u["returnedDate"])) js(u["returnedDate"]) else null
            if (opening) g < target && (r == null || r >= target) else g <= target && (r == null || r > target)
        }
        val m = LinkedHashMap<String, LinkedHashMap<String, Any?>>()
        f.forEach { u ->
            val key = js(u["name"]).trim().lowercase()
            val x = m.getOrPut(key) { linkedMapOf("id" to u["id"], "name" to js(u["name"]).trim(), "amount" to 0.0, "givenDate" to u["givenDate"]) }
            x["amount"] = (x["amount"] as Double) + pn(u["amount"])
        }
        return m.values.map { it.toMap() }
    }

    // ---------------- Pura din ----------------
    class Data(
        val cashflow: List<Doc>, val sales: List<Doc>, val purchases: List<Doc>, val oldGold: List<Doc>,
        val mPayments: List<Doc>, val orders: List<Doc>, val inventory: List<Doc>, val customers: List<Doc>,
        val history: Map<String, Any?>, val uchina: Any?, val ctx: Ctx,
        /** v152: dukaan ka shuruaati hisaab (sirf offline app) */
        val opening: ShopOpening.O? = ShopOpening.cur,
    )

    /** Metal Daybook ki ek line (pushMetalLog). who khaali ho to merchId se vyapari ka naam; suffix = " (Karigar)" */
    class MetalLine(val cat: String, val wt: Double, val isIn: Boolean, val who: String, val desc: String, val merchId: String = "", val suffix: String = "")

    private fun badge(cat: Any?, bc: Any?): String {
        val c = js(cat).uppercase(); val b = js(bc).uppercase()
        return if (c == "MIX" || b.startsWith("LOOSE-MIX")) "MIX maal · " else if (c == "FINE" || b.startsWith("LOOSE-FIN")) "FINE · " else ""
    }
    private fun g3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)

    class Out(
        val day: String, val locked: Boolean, val prevLock: String?,
        val openCash: Double, val openBank: Double,
        val baseIn: Double, val baseOut: Double, val cashIn: Double, val cashOut: Double, val bankIn: Double, val bankOut: Double,
        val closingCash: Double, val closingBank: Double,
        val openUchina: List<Map<String, Any?>>, val closeUchina: List<Map<String, Any?>>,
        val closeUchinaSum: Double, val closeGalla: Double, val expectedGalla: Double,
        val adjEntry: Doc?, val adjSigned: Double,
        val openNet: Double, val openOld: Double, val openMix: Double, val closingNet: Double, val closingOld: Double, val closingMix: Double,
        /** v114: aaj ka sona aaya / gaya (Net, Old, Mix) aur uski lines — quick.html Metal Daybook */
        val metalIn: Triple<Double, Double, Double>, val metalOut: Triple<Double, Double, Double>, val metal: List<MetalLine>, val custom: List<MetalLine>,
        /** "Farak kahan se?" */
        val clues: List<MetalMilan.Clue> = emptyList(),
    ) {
        val openingTotal get() = openCash + openBank
    }

    @Suppress("UNCHECKED_CAST")
    private fun rec(h: Map<String, Any?>, d: String) = h[d] as? Map<String, Any?>
    fun isLocked(h: Map<String, Any?>, d: String) = rec(h, d)?.get("isLocked") == true

    @Suppress("UNCHECKED_CAST")
    fun compute(D: Data, today: String, realToday: String = LocalDate.now().toString()): Out {
        val c = D.ctx; val h = D.history
        val locked = isLocked(h, today)
        val lockedSnap = if (locked) rec(h, today)?.get("snapshot") as? Map<String, Any?> else null
        val prevDate = h.keys.filter { it < today && isLocked(h, it) && rec(h, it)?.get("snapshot") != null }.sorted().lastOrNull()
        val prevSnap = prevDate?.let { rec(h, it)?.get("snapshot") as? Map<String, Any?> }
        var openCash = prevSnap?.let { pn(it["closingCash"]) } ?: 0.0
        var openBank = prevSnap?.let { pn(it["closingBank"]) } ?: 0.0
        val start = prevDate ?: "0000-00-00"

        // ---------- sona ----------
        var todayNetIn = 0.0; var todayNetOut = 0.0; var gapNet = 0.0; var gapMix = 0.0
        var todayMixIn = 0.0; var todayMixOut = 0.0
        var openOld = prevSnap?.let { pn(it["closingOld"]) } ?: 0.0
        // v152: dukaan ka opening (pichhla lock shuruaat se pehle ka ho tabhi; warna us snapshot me pehle se hai)
        val shopOp = ShopOpening.forDay(today, prevDate, D.opening)
        if (shopOp != null) { openCash += shopOp.cash; openBank += shopOp.bank; openOld += shopOp.gold }
        var todayOldIn = 0.0; var todayOldOut = 0.0
        var liveNet = 0.0; var liveMix = 0.0
        D.inventory.forEach { inv ->
            if ((js(inv["status"]) == "stock" || js(inv["status"]) == "order_reserved") && isGold(c, inv)) { if (isMixInv(inv)) liveMix += safeNet(inv) else liveNet += safeNet(inv) }
        }
        fun logMetal(dateV: Any?, amt: Double, pos: Boolean, cat: String) {
            if (amt <= 0 || !truthy(dateV)) return
            val d = day(dateV)
            if (d.isEmpty() || d == "null" || d == "undefined") return
            val s = if (pos) amt else -amt
            if (d > start && d < today) {
                when (cat) { "OLD" -> openOld += s; "MIX" -> gapMix += s; else -> gapNet += s }
            } else if (d == today) {
                when (cat) {
                    "OLD" -> if (pos) todayOldIn += amt else todayOldOut += amt
                    "MIX" -> if (pos) todayMixIn += amt else todayMixOut += amt
                    else -> if (pos) todayNetIn += amt else todayNetOut += amt
                }
            }
        }
        val metal = ArrayList<MetalLine>(); val custom = ArrayList<MetalLine>()
        fun ml(dateV: Any?, cat: String, wt: Double, pos: Boolean, who: String, desc: String, merchId: String = "", suffix: String = "") {
            if (wt > 0 && truthy(dateV) && day(dateV) == today) metal.add(MetalLine(cat, wt, pos, who, desc, merchId, suffix))
        }
        fun invNo(o: Doc) = jsOr(o, "invoiceNo").ifEmpty { "ORD-INV" + js(o["id"]).padStart(3, '0') }
        data class PosOg(val dateStr: String, val netWt: Double, val amount: Double, val cust: String?)
        val posOg = ArrayList<PosOg>()
        val custById = D.customers.associateBy { js(it["id"]) }
        fun custName(id: Any?): String? { val x = custById[js(id)]; return if (x != null) x["name"]?.let { js(it) } else null }

        // Bill cancel / edit: jis din gaya us din OUT, jis din wapas aaya us din IN (MetalMilan = metal-milan.js)
        val mmInv = D.inventory.associateBy { js(it["id"]) }
        val mmActive = HashSet<String>(); D.sales.forEach { s -> if (js(s["status"]) != "cancelled") s.list("items").forEach { i -> if (!truthy(i["isOldGold"])) mmActive.add(js(i.or("id", "stockId"))) } }
        for (s in D.sales) {
            val isCancelled = js(s["status"]) == "cancelled"
            val mv = MetalMilan.saleMoves(s, mmInv, mmActive)
            val bv = BillHist.view(s); val kept = bv !== s // lock din ka bill baad me badla / cancel: apne din par jaisa tha waisa hi
            if (isCancelled && !kept && mv.flows.isEmpty() && mv.base.isEmpty()) continue
            val jt = jsOr(s, "jobType", "orderType").lowercase()
            val isOrderBill = jt.contains("repair") || js(s["jobType"]).lowercase().contains("order")
            val cx = custById[js(s["customerId"])]
            var out = 0.0; var outLang = 0.0
            val who = cx?.get("name")?.let { js(it) } ?: jsOr(s, "customerName").ifEmpty { "Unknown" }
            val invTag = if (truthy(s["invoiceNo"])) " [${js(s["invoiceNo"])}]" else ""
            val sold = ArrayList<Triple<Doc, Double, Boolean>>()
            for (item in (if (isCancelled && !kept) emptyList() else bv.list("items").filter { truthy(it["isOldGold"]) }) + mv.base) {
                if (truthy(item["isOldGold"])) {
                    val sil = checkIsSilver(c, item["purity"])
                    val wt = pf(item["weight"]); val amt = Math.abs(pf(item["total"]))
                    posOg.add(PosOg(js(s["date"]).split("T")[0], wt, amt, if (cx != null) cx["name"]?.let { js(it) } else "Unknown"))
                    if (!sil && wt > 0) {
                        logMetal(s["date"], wt, true, "OLD")
                        ml(s["date"], "OLD", wt, true, who, "${jsOr(item, "itemName", "category").ifEmpty { "Old Gold" }} (${js(item["purity"])}) • POS Exch$invTag")
                    }
                } else if (isGold(c, item)) {
                    if (js(item["barcode"]).uppercase() == "CUSTOM" && !truthy(item["stockId"]) && !truthy(item["inventoryId"])) {
                        val w = safeNet(item)
                        if ((!isCancelled || kept) && w > 0 && day(s["date"]) == today) custom.add(MetalLine("", w, false, who + invTag, jsOr(item, "category", "itemName").ifEmpty { "Item" } + (if (truthy(item["purity"])) " (${js(item["purity"])})" else "")))
                        continue
                    }
                    val fromInv = truthy(item["stockId"]) || truthy(item["inventoryId"]) || truthy(item["barcode"]) || truthy(item["fromInventory"]) ||
                        truthy(item["itemId"]) || (truthy(item["id"]) && !js(item["id"]).startsWith("qs_item_"))
                    if (fromInv) {
                        val w = safeNet(item)
                        if (isLangadi(item["barcode"]) || js(item["category"]).uppercase() == "FINE") { outLang += w; sold.add(Triple(item, w, true)); continue }
                        out += w; sold.add(Triple(item, w, false))
                    }
                }
            }
            val notRepair = !isOrderBill || js(s["jobType"]) != "Repair"
            if (outLang > 0 && notRepair) logMetal(s["date"], outLang, false, "MIX")
            if ((out > 0 || outLang > 0) && notRepair) {
                if (out > 0) logMetal(s["date"], out, false, "NET")
                sold.forEach { (i, w, lang) ->
                    ml(s["date"], if (lang) "MIX" else "NET", w, false, who, badge(i["category"], i["barcode"]) + (if (truthy(i["barcode"])) js(i["barcode"]) + " " else "") +
                        jsOr(i, "category", "itemName").ifEmpty { "Item" } + (if (truthy(i["purity"])) " (${js(i["purity"])})" else "") + "\nSale$invTag")
                }
            }
            BillHist.ogMoves(s).forEach { f ->
                val w = pf(f.item["weight"]); if (!(w > 0) || checkIsSilver(c, f.item["purity"])) return@forEach
                logMetal(f.d, w, f.isIn, "OLD")
                ml(f.d, "OLD", w, f.isIn, who, "${jsOr(f.item, "category").ifEmpty { "Old Gold" }} (${js(f.item["purity"])}) • ${if (f.isIn) "Bill badla, purana sona aaya" else "Bill badla / cancel, purana sona wapas"}$invTag")
            }
            if (notRepair) mv.flows.forEach { f ->
                val i = f.item
                if (!isGold(c, i) || (js(i["barcode"]).uppercase() == "CUSTOM" && !truthy(i["stockId"]) && !truthy(i["inventoryId"]))) return@forEach
                if (!(truthy(i["stockId"]) || truthy(i["inventoryId"]) || truthy(i["barcode"]) || truthy(i["fromInventory"]) || truthy(i["itemId"]) || (truthy(i["id"]) && !js(i["id"]).startsWith("qs_item_")))) return@forEach
                val cat = if (isLangadi(i["barcode"]) || js(i["category"]).uppercase() == "FINE") "MIX" else "NET"; val w = safeNet(i)
                logMetal(f.d, w, f.isIn, cat)
                ml(f.d, cat, w, f.isIn, who, badge(i["category"], i["barcode"]) + (if (truthy(i["barcode"])) js(i["barcode"]) + " " else "") + jsOr(i, "category", "itemName").ifEmpty { "Item" } +
                    (if (truthy(i["purity"])) " (${js(i["purity"])})" else "") + "\n" + (if (f.y == "cancel") "Bill cancel, maal wapas" else if (f.isIn) "Bill badla, maal wapas" else "Bill badla, naya maal gaya") + invTag)
            }
        }

        fun ogN(v: Any?) = Math.abs(pf(v))
        for (o in D.orders) {
            if (!(js(o["status"]) == "cancelled" && truthy(o["oldGoldReturned"]))) {
                val curNet = ogN(o["oldGoldNet"]); val curVal = ogN(o.or("oldGoldValue", "oldGoldAmount", "oldGoldAmt"))
                val curPur = jsOr(o, "oldGoldPurity")
                val od = o.or("orderDate", "date")
                val snap = o.map("oldGoldAtOrder")
                val parts = ArrayList<Triple<Double, String, Any?>>() // net, purity, date
                if (snap == null) parts.add(Triple(curNet, curPur, od))
                else {
                    parts.add(Triple(ogN(snap["net"]), jsOr(snap, "purity").ifEmpty { curPur }, od))
                    val dv = curVal - ogN(snap["value"]); val dn = curNet - ogN(snap["net"])
                    if ((Math.abs(dv) >= 1 || Math.abs(dn) >= 0.0005) && truthy(o["billedDate"])) parts.add(Triple(dn, curPur, o["billedDate"]))
                }
                parts.forEachIndexed { pi, (net, pur, d) ->
                    val p = pur.uppercase()
                    val sil = if (Regex("^[0-9.]+%$").matches(p)) c.customSilver.any { it.uppercase() == p } else checkIsSilver(c, pur)
                    if (sil || net == 0.0) return@forEachIndexed
                    if (net > 0) logMetal(d, net, true, "OLD") else logMetal(d, -net, false, "OLD")
                    ml(d, "OLD", Math.abs(net), net > 0, custName(o["customerId"]) ?: "Walk-in", "${if (pi > 0) "Order Bill me OG" else "Order Adv OG"} (${invNo(o)})")
                }
            }
            if (js(o["status"]) == "cancelled") continue
            if (!isGold(c, o)) continue
            val kNm = jsOr(o, "karigarName", "karigar"); val kId = if (kNm.isEmpty()) jsOr(o, "karigarId", "merchantId") else ""
            fun kl(d: Any?, w: Double, pos: Boolean, desc: String, cat: String = "NET") = ml(d, cat, w, pos, kNm.ifEmpty { if (kId.isEmpty()) "Karigar" else "" }, desc, kId, " (Karigar)")
            if (js(o["jobType"]) == "Repair") {
                val rm = o.map("repairMeta") ?: emptyMap()
                val shop = pn(rm.or("shopIssuedWt", "shopGoldIssued")); val ret = pn(rm.or("rawReturned", "rawMetalReturned"))
                // v118: jis stock se diya usi khaane se ghatao (FINE / langadi = MIX)
                val sid = js(rm["sourceStockId"]); val ict = if (sid.isNotEmpty() && D.inventory.any { js(it["id"]) == sid && isMixInv(it) }) "MIX" else "NET"
                if (shop > 0) { logMetal(rm.or("issuedDate") ?: o["orderDate"], shop, false, ict); kl(rm.or("issuedDate") ?: o["orderDate"], shop, false, "Repair Issue", ict) }
                // v117: wapas aaya kachcha sona RAW-RET banke stock me judta hai (wahi IN hai): dobara mat gino
                val rawInStock = ret > 0 && D.inventory.any { js(it["category"]) == "Raw Metal Returned" && js(it["source"]) == "order_" + js(o["id"]) }
                if (ret > 0 && !rawInStock) { logMetal(rm.or("auditDate") ?: o["orderDate"], ret, true, "NET"); kl(rm.or("auditDate") ?: o["orderDate"], ret, true, "Repair Recv") }
            } else if (truthy(o["assignedDate"]) || o.list("metalIssues").isNotEmpty() || D.inventory.any { js(it["source"]) == "order_" + js(o["id"]) }) {
                val mi = o.list("metalIssues")
                val issues: List<Triple<Any?, Double, String>> = if (mi.isNotEmpty())
                    mi.filter { js(it["source"]).startsWith("Stock") }.map { Triple(it["date"], pn(it["gross"]), js(it["source"]).replaceFirst("Stock", "").trim()) }
                else if (!truthy(o["issuedFromOldGold"]) && (truthy(o["sourceStockId"]) || truthy(o["sourceStockBarcode"])) && pn(o["issuedGrossWt"]) > 0)
                    listOf(Triple(o.or("assignedDate", "orderDate"), pn(o["issuedGrossWt"]), js(o["sourceStockBarcode"])))
                else emptyList()
                issues.forEach { (d, w, bc) -> if (w > 0) { val ct = if (isLangadi(bc)) "MIX" else "NET"; logMetal(d, w, false, ct); kl(d, w, false, "Order ke liye stock se diya $bc (${jsOr(o, "invoiceNo", "barcode")})", ct) } }
            } else {
                val iss = pn(o.or("issuedGrossWt", "assignedWt", "karigarWt", "mixMetalWt"))
                if (iss > 0) { logMetal(o["orderDate"], iss, false, "NET"); kl(o["orderDate"], iss, false, "Order Metal Issue") }
                val rcv = pn(o["finalNet"])
                if (rcv > 0 && js(o["status"]) in setOf("completed", "ready", "billed", "delivered")) { logMetal(o["orderDate"], rcv, true, "NET"); kl(o["orderDate"], rcv, true, "Order Metal Recv") }
            }
        }

        for (d in D.oldGold) {
            val sil = if (truthy(d["metal"])) js(d["metal"]) == "Silver" else checkIsSilver(c, d["purity"])
            if (sil) continue
            when (js(d["type"])) {
                "KARIGAR_ISSUE" -> { val sent = pf(d["sentWt"]); if (sent > 0) {
                    logMetal(d["date"], sent, false, "OLD")
                    val ko = if (day(d["date"]) == today) D.orders.firstOrNull { js(it["id"]) == js(d["orderId"]) } else null
                    ml(d["date"], "OLD", sent, false, "", (if (ko != null) "${invNo(ko)} ${custName(ko["customerId"]) ?: "Walk-in"}" else "Order") + " ke liye purana sona" + (if (truthy(d["purity"])) " @ ${js(d["purity"])}" else " (purity baaki)"), js(d["merchantId"]), " (Karigar)")
                } }
                "MELT" -> { val sent = pf(d["sentWt"]); if (sent > 0) {
                    logMetal(d["date"], sent, false, "OLD")
                    val loss = pf(d["lossWt"]); val no = "Melt Sent (#${jsOr(d, "batchNo", "id")})"
                    if (loss > 0) { ml(d["date"], "OLD", Math.max(0.0, sent - loss), false, "Refinery", no); ml(d["date"], "OLD", loss, false, "Refinery", "Melting Loss") }
                    else ml(d["date"], "OLD", sent, false, "Refinery", no)
                } }
                "BUY" -> {
                    val cn = if (custById[js(d["customerId"])] != null) custName(d["customerId"]) else "Unknown"
                    val ds = js(d["date"]).split("T")[0]
                    val wt = pf(d["netWt"]); val amt = pf(d["amount"])
                    val dup = posOg.any { it.dateStr == ds && it.netWt == wt && it.amount == amt && it.cust == cn }
                    if (dup || truthy(d["saleId"]) || truthy(d["isPos"])) continue
                    if (wt > 0) { logMetal(d["date"], wt, true, "OLD"); ml(d["date"], "OLD", wt, true, cn ?: "Unknown", "Direct Cash Buy") }
                }
            }
        }

        val mix3 = setOf("FINE", "LANGADI", "REFINERY")
        for (p in D.purchases) {
            if (js(p["category"]).contains("Jobwork")) continue
            val det = p.list("itemDetails")
            val pPur = js(p.or("purity", "averagePurity") ?: det.firstOrNull()?.get("purity"))
            if (js(p["metal"]) == "Silver" || checkIsSilver(c, pPur)) continue
            val isMix = js(p["category"]).uppercase() in mix3 || det.any { js(it["category"]).uppercase() in setOf("FINE", "LANGADI") || isLangadi(it["barcode"]) }
            var mIn = 0.0
            val explicit = pn(p.or("totalWeight", "totalNetWeight", "totalNetWt"))
            if (explicit > 0) mIn = explicit
            else if (det.isNotEmpty()) det.forEach { if (isGold(c, it)) mIn += safeNet(it) }
            else if (isGold(c, p)) {
                val g = pn(p.or("totalGrossWeight", "totalGrossWt", "grossWt", "grossWeight")); val st = pn(p.or("totalStoneWeight", "totalStoneWt", "stoneWt", "stoneWeight"))
                mIn = if (g > 0) g - st else pn(p.or("weight", "netWt", "netWeight"))
            }
            val pd = day(p["date"])
            val dbl = D.mPayments.any { mp ->
                js(mp["goldType"]) != "fixed" && (truthy(mp["inventoryId"]) || truthy(mp["inventoryBarcode"])) && day(mp["date"]) == pd &&
                    pn(mp["gold"]) == mIn && js(mp["merchantId"]) == js(p["merchantId"])
            }
            if (mIn > 0 && !dbl) {
                logMetal(p["date"], mIn, true, if (isMix) "MIX" else "NET")
                val aw = pn(p.or("totalNetWeight", "totalWeight", "totalGrossWeight", "grossWt")).let { if (it == 0.0) mIn else it }
                ml(p["date"], if (isMix) "MIX" else "NET", mIn, true, "", "${badge(p["category"], det.firstOrNull()?.get("barcode"))}Purchase Stock\nWt: ${g3(aw)}g | Tounch: ${pPur.ifEmpty { "24K / Fine" }}", js(p["merchantId"]))
            }
        }

        for (mp in D.mPayments) {
            if (!isGold(c, mp)) continue
            if (js(mp["goldType"]) == "fixed") continue
            var fine = pn(mp["gold"])
            if (!truthy(mp["inventoryId"]) && !truthy(mp["inventoryBarcode"])) {
                if (fine > 0 && day(mp["date"]) == today) custom.add(MetalLine("", fine, js(mp["paymentType"]) != "OUT", "",
                    (if (js(mp["paymentType"]) == "OUT") "Vyapari/Karigar ko diya" else "Vyapari/Karigar se aaya") + (if (truthy(mp["purity"])) " (${js(mp["purity"])})" else ""), js(mp["merchantId"])))
                continue
            }
            val fine0 = fine
            val cat = if (isLangadi(mp["inventoryBarcode"])) "MIX" else "NET"
            if (pn(mp["originalGrossWt"]) > 0) fine = pn(mp["originalGrossWt"])
            logMetal(mp["date"], fine, js(mp["paymentType"]) != "OUT", cat)
            val tch = if (truthy(mp["purity"])) js(mp["purity"]) else if (fine > fine0 && fine > 0) String.format(java.util.Locale.US, "%.1f%%", fine0 / fine * 100) else "Fine"
            ml(mp["date"], cat, fine, js(mp["paymentType"]) != "OUT", jsOr(mp, "merchantName"), "${badge("", mp["inventoryBarcode"])}${if (truthy(mp["inventoryBarcode"])) js(mp["inventoryBarcode"]) + " " else ""}${if (js(mp["paymentType"]) == "OUT") "Unfixed Paid" else "Unfixed Recv"}\nWt: ${g3(fine)}g | Tounch: $tch", js(mp["merchantId"]))
        }

        // buildInvMetalDetail
        fun invDesc(i: Doc, act: String, net: Double): String {
            val g = pn(i.or("grossWt", "grossWeight", "weight")); val st = pn(i.or("stoneWt", "stoneWeight")); val pcs = pn(i["pieces"]).toInt()
            val wi = if (st > 0 && g > 0) "\nGr: ${g3(g)}g | St: ${g3(st)}g" else if (g > 0 && Math.abs(g - net) > 0.001) "\nGr: ${g3(g)}g" else ""
            val note = jsOr(i, "removeReason", "reason", "note", "remark", "description")
            return badge(i["category"], i["barcode"]) + listOf(js(i["barcode"]), js(i["purity"]), if (pcs > 1) "$pcs pcs" else "").filter { it.isNotEmpty() }.joinToString(" • ") + "\n$act$wi" + (if (note.isNotEmpty()) "\nNote: $note" else "")
        }
        for (inv in D.inventory) {
            if (!isGold(c, inv)) continue
            val w = safeNet(inv); val cat = if (isMixInv(inv)) "MIX" else "NET"
            if (js(inv["source"]) != "purchase" && js(inv["status"]) != "cancelled") {
                val ad = inv.or("addedDate", "date") ?: ""
                logMetal(ad, w, true, cat)
                val bar = js(inv["source"]).lowercase().startsWith("melt_") || js(inv["barcode"]).uppercase().startsWith("BARGLD")
                if (day(ad) == today) ml(ad, if (bar) "MIX" else cat, w, true, (if (bar) "Refinery - " else "") + jsOr(inv, "category", "itemName", "name").ifEmpty { "Inventory" },
                    invDesc(inv, if (bar) "Refined Bar" else if (truthy(inv["source"]) && js(inv["source"]) != "manual") "Add (${js(inv["source"])})" else "Custom Add", w))
            }
            MetalMilan.itemMoves(inv, start).forEach { m ->
                logMetal(m.d, m.wt, m.isIn, cat)
                ml(m.d, cat, m.wt, m.isIn, jsOr(inv, "category", "itemName", "name").ifEmpty { "Inventory" }, invDesc(inv, if (m.y == "wapas") "Hataya maal wapas stock me" else if (m.y == "nikala") "Manual Remove" else "Wazan badla", w))
            }
            val st = js(inv["status"])
            if ((st == "removed" || st == "extracted") && truthy(inv["removeDate"])) {
                logMetal(inv["removeDate"], w, false, cat)
                if (day(inv["removeDate"]) == today) ml(inv["removeDate"], cat, w, false, jsOr(inv, "category", "itemName", "name").ifEmpty { "Inventory" }, invDesc(inv, if (st == "extracted") "Converted / Extracted" else "Manual Remove", w))
            }
        }

        val closingOld = lockedSnap?.let { pn(it["closingOld"]) } ?: (openOld + todayOldIn - todayOldOut)
        val isRealToday = today == realToday
        fun langadiAt(ds: String): Double {
            var t = 0.0
            D.inventory.forEach { iv ->
                if (!isGold(c, iv) || !isMixInv(iv)) return@forEach
                val ad = day(iv.or("addedDate", "date") ?: "")
                if (ad.isEmpty() || ad > ds) return@forEach
                val gone = day(iv.or("removeDate", "soldDate") ?: "")
                val inStock = js(iv["status"]) == "stock" || js(iv["status"]) == "order_reserved"
                if (inStock || (gone.isNotEmpty() && gone > ds)) t += safeNet(iv)
            }
            return t
        }
        fun snapMetal(sn: Map<String, Any?>, ds: String, open: Boolean): Pair<Double, Double> {
            val n = pn(if (open) sn["openNet"] else sn["closingNet"]); val m = pn(if (open) sn["openMix"] else sn["closingMix"])
            val rule = sn["metalRule"]
            if (rule is Number && rule.toDouble() == 2.0) return n to m
            val lg = langadiAt(if (open) addDays(ds, -1) else ds)
            return (n + m - lg) to lg
        }
        val openNet: Double; val openMix: Double
        if (prevSnap != null && prevSnap["closingNet"] != null) {
            // reservedIn = us lock ke closing me order ke liye rakha maal bhi hai; purane lock me nahi tha
            val pm = snapMetal(prevSnap, prevDate, false); val want = lockedSnap == null || lockedSnap["reservedIn"] == true; val has = prevSnap["reservedIn"] == true
            val rs = if (want == has) 0.0 to 0.0 else MetalMilan.reservedAt(D.inventory, c, prevDate); val sg = if (want) 1 else -1
            openNet = pm.first + gapNet + sg * rs.first; openMix = pm.second + gapMix + sg * rs.second
        }
        else if (lockedSnap != null) { val pm = snapMetal(lockedSnap, today, true); openNet = pm.first; openMix = pm.second }
        else { openNet = liveNet - todayNetIn + todayNetOut; openMix = liveMix - todayMixIn + todayMixOut }
        val closingNet: Double; val closingMix: Double
        if (lockedSnap != null) { val cm = snapMetal(lockedSnap, today, false); closingNet = cm.first; closingMix = cm.second }
        else if (isRealToday) { closingNet = liveNet; closingMix = liveMix }
        else { closingNet = openNet + todayNetIn - todayNetOut; closingMix = openMix + todayMixIn - todayMixOut }

        // ---------- paisa ----------
        var cIn = 0.0; var bIn = 0.0; var cOut = 0.0; var bOut = 0.0; var baseIn = 0.0; var baseOut = 0.0
        var adj: Doc? = null; var adjSigned = 0.0
        for (f in D.cashflow) {
            val raw = pn(f["amount"]); val amt = Math.abs(raw)
            val d = day(f["date"])
            val mt = QuickCash.moneyType(js(f["mode"])); if (mt == "none") continue
            var t = jsOr(f, "type").ifEmpty { "OUT" }
            if (raw < 0 && js(f["type"]) == "IN") t = "OUT"
            if (d > start && d < today) {
                if (t == "IN") { if (mt == "bank") openBank += amt else openCash += amt } else { if (mt == "bank") openBank -= amt else openCash -= amt }
            } else if (d == today) {
                val isAdj = QuickCash.isMilanAdj(f) && amt > 0
                if (isAdj) { adj = f; adjSigned += if (t == "IN") amt else -amt }
                if (t == "IN") { if (mt == "bank") bIn += amt else { cIn += amt; if (!isAdj) baseIn += amt } }
                else { if (mt == "bank") bOut += amt else { cOut += amt; if (!isAdj) baseOut += amt } }
            }
        }
        if (lockedSnap != null) {
            openCash = pn(lockedSnap["openCash"]); openBank = pn(lockedSnap["openBank"])
            cIn = pn(lockedSnap["todayCashIn"]); bIn = pn(lockedSnap["todayBankIn"]); cOut = pn(lockedSnap["todayCashOut"]); bOut = pn(lockedSnap["todayBankOut"])
        }
        val closingCash = lockedSnap?.let { pn(it["closingCash"]) } ?: (openCash + cIn - cOut)
        val closingBank = lockedSnap?.let { pn(it["closingBank"]) } ?: (openBank + bIn - bOut)

        val lsOpenU = (lockedSnap?.get("openUchinaList") as? List<*>)?.mapNotNull { it as? Map<String, Any?> }
        val lsCloseU = (lockedSnap?.get("closeUchinaList") as? List<*>)?.mapNotNull { it as? Map<String, Any?> }
        val openU = lsOpenU ?: uchinaActive(D.uchina, today, true)
        val closeU = lsCloseU ?: uchinaActive(D.uchina, today, false)
        val closeUSum = closeU.sumOf { pn(it["amount"]) }
        val closeGalla = lockedSnap?.let { pn(it["closeGallaCash"]) } ?: (closingCash - closeUSum)
        val expected = if (lockedSnap != null) {
            val e = rec(h, today)?.get("expectedGalla")
            if (e != null) pn(e) else closeGalla - adjSigned
        } else closeGalla - adjSigned

        return Out(today, locked, prevDate, openCash, openBank, baseIn, baseOut, cIn, cOut, bIn, bOut, closingCash, closingBank,
            openU, closeU, closeUSum, closeGalla, expected, adj, adjSigned, openNet, openOld, openMix, closingNet, closingOld, closingMix,
            Triple(todayNetIn, todayOldIn, todayMixIn), Triple(todayNetOut, todayOldOut, todayMixOut), metal, custom,
            if (!isRealToday || lockedSnap != null) emptyList() else listOf(todayNetOut + closingNet - openNet - todayNetIn, todayMixOut + closingMix - openMix - todayMixIn).firstOrNull { Math.abs(it) >= 0.0005 }
                ?.let { MetalMilan.clues(it, start, today, prevDate?.let { p -> rec(h, p) }, D) } ?: emptyList())
    }

    /** Lock ke waqt save hone wala snapshot (confirmAndLockCashMilan / autoLockPastDays) */
    fun snapshot(o: Out, actual: Double, diff: Double): LinkedHashMap<String, Any?> {
        val closingCash = actual + o.closeUchinaSum
        return linkedMapOf(
            "date" to o.day, "openCash" to o.openCash, "openBank" to o.openBank, "openingTotal" to o.openingTotal,
            "todayCashIn" to o.baseIn + (if (diff > 0) Math.abs(diff) else 0.0), "todayBankIn" to o.bankIn,
            "todayCashOut" to o.baseOut + (if (diff < 0) Math.abs(diff) else 0.0), "todayBankOut" to o.bankOut,
            "closingCash" to closingCash, "closingBank" to o.closingBank, "closingTotal" to closingCash + o.closingBank,
            "closeGallaCash" to actual, "closeUchinaSum" to o.closeUchinaSum,
            "openUchinaList" to o.openUchina, "closeUchinaList" to o.closeUchina,
            "openNet" to o.openNet, "openOld" to o.openOld, "openMix" to o.openMix,
            "closingNet" to o.closingNet, "closingOld" to o.closingOld, "closingMix" to o.closingMix,
            "metalRule" to 2L, "reservedIn" to true, "diff" to diff,
        )
    }

    /** JS Number.toLocaleString('en-IN', { maximumFractionDigits: 2 }) */
    fun fmtNum(v: Double): String {
        val neg = v < 0; val a = Math.abs(v)
        val r = Math.round(a * 100) / 100.0
        val whole = r.toLong(); val frac = Math.round((r - whole) * 100).toInt()
        val f = if (frac == 0) "" else "." + frac.toString().padStart(2, '0').trimEnd('0')
        return (if (neg) "-" else "") + Fmt.indian(whole) + f
    }

    /** Pichhle din jinme paise ki entry hai par lock nahi (autoLockPastDays) */
    fun autoLockDays(cashflow: List<Doc>, h: Map<String, Any?>, today: String = LocalDate.now().toString()): List<String> {
        val locked = h.keys.filter { isLocked(h, it) }.sorted()
        if (locked.isEmpty()) return emptyList()
        val active = cashflow.map { day(it["date"]) }.toSet()
        val out = ArrayList<String>()
        var d = addDays(locked.last(), 1)
        while (d < today && out.size < 60) { if (d in active) out.add(d); d = addDays(d, 1) }
        return out
    }
}
