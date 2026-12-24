package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.ZoneId

/** oldgold.html hubahu: Box ka hisaab (loadOldGoldLedger), seedhi kharid (saveDirectPurchase), refinery melt (send / receive bar / tounch), record delete */
object OldMetalWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)

    @Suppress("UNCHECKED_CAST")
    fun isSilver(p: String?, rates: Map<String, Any?>): Boolean {
        if (p.isNullOrEmpty()) return false
        val u = p.uppercase()
        if (u.contains("SIL") || u.contains("92.5") || u.contains("99.9")) return true
        return (rates["customSilverPurities"] as? List<*>)?.any { (it as? Map<String, Any?>)?.str("name")?.uppercase() == u } == true
    }

    data class Box(val gold: Double, val silver: Double)

    /** Box me kitna purana sona / chaandi bacha (website ka globalOldGoldAvailable / Silver) */
    fun box(sales: List<Doc>, orders: List<Doc>, og: List<Doc>, custs: List<Doc>, rates: Map<String, Any?>): Box {
        data class T(val src: String, val date: String, val cust: String, val net: Double, val amt: Double, val silv: Boolean)
        val name = custs.associate { it.str("id") to it.str("name") }
        val L = mutableListOf<T>()
        sales.forEach { s ->
            if (s.str("status") == "cancelled") return@forEach
            s.list("items").forEach { i ->
                if (i["isOldGold"] == true) L += T("POS", s.str("date"), name[s.str("customerId")] ?: "Unknown", pf(i["weight"]), Math.abs(pf(i["total"])), isSilver(i.str("purity"), rates))
            }
        }
        orders.forEach { o ->
            if (o.str("status") == "cancelled" && truthy(o["oldGoldReturned"])) return@forEach
            if (pf(o["oldGoldValue"]) > 0) {
                val sNet = pf(o["oldSilverNet"]); val gNet = pf(o["oldGoldNet"])
                val gp = o.str("oldGoldPurity")
                if (gNet > 0 || sNet == 0.0) L += T("ORDER", o.str("orderDate"), "", gNet, 0.0, if (Regex("^[0-9.]+%$").matches(gp)) false else isSilver(gp, rates))
                if (sNet > 0) L += T("ORDER", o.str("orderDate"), "", sNet, 0.0, true)
            }
        }
        og.forEach { d ->
            val silv = if (truthy(d["metal"])) d["metal"] == "Silver" else isSilver(d.str("purity"), rates)
            when (d.str("type")) {
                "MELT" -> L += T("MELT", d.str("date"), "", -pf(d["sentWt"]), 0.0, silv)
                "KARIGAR_ISSUE" -> L += T("KARIGAR", d.str("date"), "", -pf(d["sentWt"]), 0.0, silv)
                "BUY" -> {
                    val cn = name[d.str("customerId")] ?: "Unknown"
                    val day = d.str("date").substringBefore("T")
                    val dup = L.any { it.src == "POS" && it.date.startsWith(day) && it.net == pf(d["netWt"]) && it.amt == pf(d["amount"]) && it.cust == cn }
                    if (dup || truthy(d["saleId"]) || truthy(d["isPos"])) return@forEach
                    L += T("DIRECT", d.str("date"), cn, pf(d["netWt"]), pf(d["amount"]), silv)
                }
            }
        }
        var g = 0.0; var s = 0.0
        L.forEach { if (it.silv) s += it.net else g += it.net }
        ShopOpening.now()?.let { g += it.gold; s += it.silver } // v152 dukaan ka opening (shuru me box me tha)
        return Box(g, s)
    }

    // ---------- Seedhi kharid ----------
    fun purities(metal: String, rates: Map<String, Any?>): List<Pair<String, Double?>> {
        @Suppress("UNCHECKED_CAST") val cps = ((rates[if (metal == "Gold") "customPurities" else "customSilverPurities"] as? List<*>) ?: emptyList<Any>()).mapNotNull { it as? Map<String, Any?> }
        val base: List<Pair<String, Double?>> = if (metal == "Gold") listOf("22K" to null, "18K" to null, "24K" to null) else listOf("Silver" to null, "Silver 92.5%" to null)
        return base + cps.filter { CatSetup.shown(it) }.map { it.str("name") to pf(it["pct"]).takeIf { v -> v != 0.0 } }
    }
    /** autoFillBuyRate: 5% kam, toFixed(2) */
    fun buyRate(metal: String, purity: String, pct: Double?, touch: Double, rates: Map<String, Any?>): Double {
        var r = if (metal == "Gold") {
            when (purity) {
                "22K" -> pf(rates["rate22k"]); "24K" -> pf(rates["rate24k"])
                "18K" -> pf(rates["rate18k"]).takeIf { truthy(rates["rate18k"]) && it != 0.0 } ?: pf(rates["rate22k"]) * 0.82
                else -> if (pct != null) pf(rates["rate24k"]) * (pct / 100) else 0.0
            } / 10
        } else (pf(rates["rateSilver"]) / 1000) * (touch / 100)
        if (r > 0) r *= 0.95
        return jsFixed(r, 2)
    }

    suspend fun buy(metal: String, custId: Any, custName: String, desc: String, purity: String, touch: Double, gross: Double, stone: Double, rate: Double, amount: Double, mode: String, cash: Writer.Lock?, rec: OfficeWriter.DayLock?): String = pakka { buy0(metal, custId, custName, desc, purity, touch, gross, stone, rate, amount, mode, cash, rec) } // v116
    private suspend fun buy0(metal: String, custId: Any, custName: String, desc: String, purity: String, touch: Double, gross: Double, stone: Double, rate: Double, amount: Double, mode: String, cash: Writer.Lock?, rec: OfficeWriter.DayLock?): String {
        val net = Math.max(0.0, gross - stone)
        val netStored = jsFixed(net, 3)   // bNetWt input = toFixed(3)
        if (desc.isBlank() || netStored <= 0 || amount <= 0) throw IllegalStateException("Saaman ka naam, wazan aur rakam bhariye")
        val now = Instant.now().toString()
        val id = newId()
        val rec0 = linkedMapOf<String, Any?>("type" to "BUY", "metal" to metal, "customerId" to custId,
            "date" to (rec?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: now),
            "description" to desc, "purity" to purity)
        if (touch > 0) rec0["purityPct"] = j(touch)
        rec0.putAll(linkedMapOf("grossWt" to j(gross), "stoneWt" to j(stone), "netWt" to j(netStored), "rate" to j(rate), "amount" to j(amount), "mode" to mode, "id" to id))
        db.collection("old_gold").document(id).bSet(rec0)
        val cid = newId()
        db.collection("cashflow").document(cid).bSet(linkedMapOf("date" to (cash?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: now),
            "type" to "OUT", "mode" to mode, "category" to "Old $metal Direct Purchase", "amount" to j(amount),
            "note" to "Bought ${RepairFlow.js(netStored)}g from $custName (Ref #$id)", "oldGoldId" to id, "id" to cid))
        return id
    }

    // ---------- Refinery ----------
    suspend fun meltSend(metal: String, wt: Double, avail: Double, rec: OfficeWriter.DayLock?) {
        if (wt <= 0) throw IllegalStateException("Sahi wazan bhariye")
        if (wt > avail) throw IllegalStateException("Box me itna maal nahi hai")
        val id = newId()
        db.collection("old_gold").document(id).bSet(linkedMapOf("type" to "MELT", "status" to "SENT", "metal" to metal,
            "date" to (rec?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: Instant.now().toString()),
            "sentWt" to j(wt), "returnWt" to 0L, "cutWt" to 0L, "lossWt" to 0L, "purity" to "", "charges" to 0L, "id" to id))
    }

    /** Lautata hai bar ka barcode */
    suspend fun meltReceive(job: Doc, gross: Double, cut: Double, charges: Double, purity: Double?, cash: Writer.Lock?): String = pakka { meltReceive0(job, gross, cut, charges, purity, cash) } // v116
    private suspend fun meltReceive0(job: Doc, gross: Double, cut: Double, charges: Double, purity: Double?, cash: Writer.Lock?): String {
        val sent = pf(job["sentWt"])
        if (gross <= 0) throw IllegalStateException("Kul aaya wazan bhariye")
        if (cut >= gross) throw IllegalStateException("Kata tukda aaye wazan ke barabar ya zyada nahi ho sakta")
        if (gross > sent) throw IllegalStateException("Aaya wazan bheje se zyada nahi ho sakta")
        if (purity != null && (purity <= 0 || purity > 100)) throw IllegalStateException("Sahi purity % bhariye")
        val metal = job.str("metal").ifEmpty { "Gold" }
        val inv = gross - cut; val loss = sent - gross
        val now = Instant.now().toString()
        val status = if (purity != null) "COMPLETED" else "RECEIVED"
        val pStr = if (purity != null) "${RepairFlow.js(purity)}%" else "Pending"
        val fine = if (purity != null) inv * (purity / 100) else 0.0
        val prefix = if (metal == "Silver") "BARSLV" else "BARGLD"
        var mx = 0
        db.collection("inventory").bGet().documents.forEach { d ->
            val b = d.getString("barcode") ?: return@forEach
            if (b.startsWith(prefix)) Regex("^\\s*([+-]?\\d+)").find(b.replace(prefix, ""))?.groupValues?.get(1)?.toIntOrNull()?.let { if (it > mx) mx = it }
        }
        val bc = prefix + (mx + 1).toString().padStart(3, '0')
        val jid = job.str("id")
        val batch = job.str("batchNo").ifEmpty { jid }
        db.collection("old_gold").document(job.str("_docId").ifEmpty { jid }).bSet(mapOf("status" to status, "returnWt" to j(gross), "cutWt" to j(cut),
            "lossWt" to j(loss), "purity" to pStr, "charges" to j(charges), "barcode" to bc), SetOptions.merge())
        val iid = newId()
        db.collection("inventory").document(iid).bSet(linkedMapOf("barcode" to bc, "category" to "Mixed $metal", "name" to "Refined Bar Batch #$batch ($pStr)",
            "purity" to pStr, "grossWt" to j(inv), "netWt" to j(inv), "weight" to j(inv), "fineWt" to j(fine), "pieces" to 1L, "status" to "stock",
            "source" to "melt_${metal.lowercase()}_$jid", "date" to now, "addedDate" to now, "metal" to metal, "id" to iid))
        if (charges > 0) {
            val cid = newId()
            db.collection("cashflow").document(cid).bSet(linkedMapOf("date" to (cash?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: now),
                "type" to "OUT", "mode" to "Cash", "category" to "Refinery Charges (Tighal)", "amount" to j(charges), "note" to "Melting cost for batch #$batch", "id" to cid))
        }
        return bc
    }

    suspend fun tounch(job: Doc, purity: Double, inv: List<Doc>) = pakka { tounch0(job, purity, inv) } // v116
    private suspend fun tounch0(job: Doc, purity: Double, inv: List<Doc>) {
        if (purity <= 0 || purity > 100) throw IllegalStateException("Sahi purity % bhariye")
        val bar = pf(job["returnWt"]) - pf(job["cutWt"])
        val fine = bar * (purity / 100)
        val pStr = "${RepairFlow.js(purity)}%"
        val jid = job.str("id")
        db.collection("old_gold").document(job.str("_docId").ifEmpty { jid }).bSet(mapOf("status" to "COMPLETED", "purity" to pStr), SetOptions.merge())
        val metal = job.str("metal").ifEmpty { "Gold" }
        val t = inv.firstOrNull { it.str("barcode") == job.str("barcode") || it.str("source") == "melt_${metal.lowercase()}_$jid" }
        if (t != null) db.collection("inventory").document(t.str("_docId").ifEmpty { t.str("id") }).bSet(mapOf("purity" to pStr,
            "name" to "Refined Bar Batch #${job.str("batchNo").ifEmpty { jid }} ($pStr)", "fineWt" to j(fine)), SetOptions.merge())
    }

    /** deleteRecord: kharid + uski cashbook entry */
    suspend fun deleteBuy(rec: Doc) = pakka { deleteBuy0(rec) } // v116
    private suspend fun deleteBuy0(rec: Doc) {
        val id = rec.str("id")
        db.collection("cashflow").bGet().documents.forEach { d ->
            val f = d.data ?: return@forEach
            if (f.str("oldGoldId") == id || (f.str("category").contains("Direct Purchase") && f.str("note").contains("(Ref #$id)"))) d.reference.bDelete()
        }
        db.collection("old_gold").document(rec.str("_docId").ifEmpty { id }).bDelete()
    }
}
