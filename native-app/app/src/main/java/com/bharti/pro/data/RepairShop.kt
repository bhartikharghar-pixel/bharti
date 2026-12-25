package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.ZoneId

/**
 * v160: Repair "Dukaan me repair" (karigar ke bina) + dukaan se laga sona.
 * Dukaan ka sona usi tarah ghatta hai jaise "Karigar ko do" me (RepairFlow.assign): stock ka netWt kam,
 * repairMeta.shopGoldIssued + sourceStockId + issuedDate. Isi se app (QuickDay / QuickKhaane) aur website
 * (quick.html, quick2.html, rojmail.html) ki Metal Daybook me dukaan ke maal se Gaya hota hai, bikri nahi.
 * Repair seedha Ready, finishedWt = grahak ka wazan + laga sona (repair ki purity me), taaki bill / receipt /
 * website ka bill wahi hisaab (finishedWt - custOldWt) se bane.
 * Naye khaane: atShop, shopRepairDate, shopLabour, shopRepairNote, shopLagaTunch, shopLagaEq, shopLagaBarcode.
 */
object RepairShop {
    private val db get() = Repo.db
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun t3(v: Double) = jsFixed(v, 3)
    private fun oid(o: Doc) = o.str("_docId").ifEmpty { o.str("id") }

    fun atShop(o: Doc) = RepairFlow.meta(o)["atShop"] == true
    /** dukaan ka kitna maal laga (stock se ghata, gram) */
    fun lagaWt(o: Doc) = pf(RepairFlow.meta(o)["shopGoldIssued"])
    fun lagaTunch(o: Doc) = pf(RepairFlow.meta(o)["shopLagaTunch"])

    /** repair ki purity (gold K / chaandi %) ko 0..1 me */
    fun workPct(o: Doc): Double { val wb = RepairFlow.workBase(o); return if (RepairFlow.isSilver(o)) wb / 100 else wb / 24 }
    /** laga maal repair ki purity me kitna (bill isi se) */
    fun eq(o: Doc, wt: Double, tunch: Double): Double { val w = workPct(o); return if (w <= 0 || tunch <= 0) wt else wt * (tunch / 100) / w }

    /** stock ki purity se tunch % (24K = 100, 22K = 91.67, 99.5 = 99.5, 995 = 99.5) */
    fun tunchOf(purity: String): Double {
        val p = purity.trim().uppercase().replace("%", "")
        Regex("^([0-9.]+)\\s*K$").find(p)?.let { return (it.groupValues[1].toDoubleOrNull() ?: 0.0) / 24 * 100 }
        val n = Regex("[0-9.]+").find(p)?.value?.toDoubleOrNull() ?: return 0.0
        return when { n <= 24 -> n / 24 * 100; n > 100 -> n / 10; else -> n }
    }

    /** dukaan ka maal kis stock se: pehle RepairFlow.sources (fine / MIX / chaandi), phir loose / kachcha / bar */
    fun stockList(inv: List<Doc>, silver: Boolean): List<Doc> {
        val first = RepairFlow.sources(inv, silver)
        val ids = first.map { it.str("id") }.toSet()
        val more = inv.filter { i ->
            if (i.str("id") in ids || i.str("status") != "stock" || pf(i["netWt"]) <= 0) return@filter false
            val nm = i.str("name").uppercase(); val cat = i.str("category").uppercase(); val bc = i.str("barcode").uppercase(); val p = i["purity"]
            val sv = cat.contains("SILVER") || nm.contains("SILVER") || p == "99" || p == "999" || i.str("metal") == "Silver" || i.str("purity").endsWith("%")
            if (sv != silver) return@filter false
            bc.startsWith("LOOSE") || bc.startsWith("RAW-RET") || bc.startsWith("BAR") || cat == "RAW METAL RETURNED"
        }
        return first + more
    }

    private fun issueIso(lock: OfficeWriter.DayLock?) = lock?.let { it.target.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString() } ?: Instant.now().toString()

    /** stock se ghatao (RepairFlow.assign0 jaisa) aur repairMeta me likho; laut kar repair ki purity me laga */
    private suspend fun take(o: Doc, m0: MutableMap<String, Any?>, wt: Double, tunch: Double, stockId: String, lock: OfficeWriter.DayLock?): Double {
        if (wt <= 0) return 0.0
        if (stockId.isEmpty()) throw IllegalStateException("Dukaan ka ${if (RepairFlow.isSilver(o)) "chaandi" else "sona"} kis stock se ghatana hai, chuniye")
        if (tunch <= 0 || tunch > 100) throw IllegalStateException("Tunch 1 se 100 ke beech likho")
        val ir = db.collection("inventory").document(stockId)
        val it = ir.bGet().data
        val have = if (it != null && it.str("status") == "stock") pf(it["netWt"]) else 0.0
        if (wt > have + 0.0005) throw IllegalStateException("Is stock me sirf ${Fmt.wt(have)} hai, ${RepairFlow.js(wt)}g nahi laga sakte")
        var net = pf(it!!["netWt"]) - wt
        val upd = linkedMapOf<String, Any?>("grossWt" to j(pf(it["grossWt"]) - wt))
        if (net <= 0.05) { upd["status"] = "sold"; net = 0.0 }
        upd["netWt"] = j(net); upd["weight"] = j(net)
        ir.bSet(upd, SetOptions.merge())
        val e = t3(eq(o, wt, tunch))
        m0["shopGoldIssued"] = j(wt); m0["sourceStockId"] = stockId; m0["issuedDate"] = issueIso(lock)
        m0["shopLagaTunch"] = j(tunch); m0["shopLagaEq"] = j(e); m0["shopLagaBarcode"] = it.str("barcode")
        m0["finishedWt"] = j(t3(pf(m0["custOldWt"]) + e))
        return e
    }

    /** "Dukaan me repair": Pending se seedha Ready */
    suspend fun repairHere(o: Doc, wt: Double, tunch: Double, stockId: String, labour: Double, note: String, lock: OfficeWriter.DayLock?) = pakka { repairHere0(o, wt, tunch, stockId, labour, note, lock) }
    private suspend fun repairHere0(o: Doc, wt: Double, tunch: Double, stockId: String, labour: Double, note: String, lock: OfficeWriter.DayLock?) {
        orderStillIn(o, "pending")
        if (wt < 0 || labour < 0) throw IllegalStateException("Minus me nahi likh sakte")
        val m0 = LinkedHashMap(RepairFlow.meta(o))
        val now = Instant.now().toString()
        m0["finishedWt"] = j(t3(pf(m0["custOldWt"])))
        take(o, m0, wt, tunch, stockId, lock)
        m0["atShop"] = true; m0["shopRepairDate"] = now; m0["shopLabour"] = j(labour); m0["shopRepairNote"] = note.trim()
        m0["rawReturned"] = 0L; m0["karigarLabour"] = 0L; m0["karigarPaid"] = 0L; m0["auditDate"] = now
        db.collection("orders").document(oid(o)).bSet(mapOf("status" to "ready", "karigarName" to "Dukaan", "repairMeta" to m0), SetOptions.merge())
    }

    /** Dukaan wale repair me pehle laga sona nahi bhara tha to delivery par (RepairFlow.bill ke andar) */
    suspend fun lateLaga(o: Doc, m0: MutableMap<String, Any?>, wt: Double, tunch: Double, stockId: String, lock: OfficeWriter.DayLock?) {
        if (wt <= 0) return
        if (!atShop(o) || lagaWt(o) > 0) throw IllegalStateException("Is repair me dukaan ka maal pehle hi likha hai")
        take(o, m0, wt, tunch, stockId, lock)
    }
}
