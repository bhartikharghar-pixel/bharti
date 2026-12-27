package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** purchases.html savePurchase hubahu (nayi purchase; photo / edit ke bina) */
object PurchaseWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun t3(v: Double) = jsFixed(v, 3)
    private fun t2(v: Double) = jsFixed(v, 2)

    val GOLD_CATS = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra")
    val SILVER_CATS = listOf("Payal", "Bracelet", "Ring", "Chain", "Coin", "Idol/Murti", "Utensils")

    @Suppress("UNCHECKED_CAST")
    private fun cps(rates: Map<String, Any?>, k: String) = (rates[k] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

    fun isSilver(purity: String, rates: Map<String, Any?>): Boolean {
        if (purity.isEmpty()) return false
        val p = purity.uppercase()
        if (p.contains("SIL") || p.contains("92.5") || p.contains("99.9")) return true
        return cps(rates, "customSilverPurities").any { it.str("name").uppercase() == p }
    }

    fun defaultTouch(key: String, rates: Map<String, Any?>): Double {
        if (key.isEmpty()) return 100.0
        when (key) { "24K" -> return 100.0; "22K" -> return 91.66; "18K" -> return 75.0; "Silver" -> return 99.9; "Silver 92.5%" -> return 92.5 }
        cps(rates, "customPurities").firstOrNull { it.str("name") == key }?.let { return pf(it["pct"]).takeIf { v -> v != 0.0 } ?: 100.0 }
        cps(rates, "customSilverPurities").firstOrNull { it.str("name") == key }?.let { return pf(it["pct"]).takeIf { v -> v != 0.0 } ?: 100.0 }
        return 100.0
    }

    fun purities(metal: String, rates: Map<String, Any?>): List<String> =
        if (metal == "Gold") listOf("24K", "22K", "18K") + cps(rates, "customPurities").filter { CatSetup.shown(it) }.map { it.str("name") }
        else listOf("Silver", "Silver 92.5%") + cps(rates, "customSilverPurities").filter { CatSetup.shown(it) }.map { it.str("name") }

    /** populateCategoryDropdown: MIX pehle, phir settings ki category, phir Other */
    fun categories(metal: String, goldCats: List<String>?, silverCats: List<String>?): List<String> {
        val g = (goldCats ?: GOLD_CATS).toMutableList()
        if (g.none { it.lowercase() == "fine" }) g.add("Fine")
        val use = if (metal == "Silver") (silverCats ?: SILVER_CATS) else g
        return listOf("MIX") + use.filter { it != "MIX" } + "Other"
    }

    fun categoryMode(cat: String, modes: Map<String, Any?>?, goldCats: List<String>?, silverCats: List<String>?): String {
        if (cat.isEmpty()) return "individual"
        val up = cat.uppercase()
        if (up == "MIX") return "bulk"
        val m: Map<String, Any?> = modes ?: run {
            val d = linkedMapOf<String, Any?>()
            ((goldCats ?: GOLD_CATS).let { if (it.none { c -> c.lowercase() == "fine" }) it + "Fine" else it } + (silverCats ?: SILVER_CATS)).forEach { d[it] = "individual" }
            d["MIX"] = "bulk"; d
        }
        m[cat]?.let { if (truthy(it)) return it.toString() }
        if (up.contains("LOOSE") || up.contains("BULK")) return "bulk"
        return "individual"
    }

    /** autoFillRate: Silver = rateSilver/1000, Gold = rate24k/10 (99.5 par ×0.995), toFixed(2) */
    fun autoRate(purity: String, base995: Boolean, rates: Map<String, Any?>): Double {
        val s = isSilver(purity, rates)
        var r = if (s) pf(rates["rateSilver"]) / 1000 else pf(rates["rate24k"]) / 10
        if (!s && base995) r *= 0.995
        return t2(r)
    }

    class Calc(val net: Double, val pure: Double, val fine: Double, val effFine: Double, val gst: Double, val system: Double, val bill: Double)

    fun calc(gross: Double, stone: Double, touch: Double, wast: Double, wastPct: Boolean, slipFine: Double, unfixed: Boolean,
             rateEntered: Double, base995: Boolean, silver: Boolean, making: Double, other: Double, gstOn: Boolean, gstPct: Double, slipAmt: Double): Calc {
        val net = Math.max(0.0, gross - stone)
        val pure = net * (touch / 100)
        val w = if (wastPct) (net * wast) / 100 else wast
        val fine = pure + w
        val eff = if (slipFine > 0) slipFine else fine
        if (unfixed) return Calc(net, pure, fine, eff, 0.0, 0.0, 0.0)
        val rate = if (!silver && base995) rateEntered / 0.995 else rateEntered
        val sub = eff * rate + making + other
        val g = if (gstOn) Math.round(sub * (if (gstOn) gstPct else 0.0) / 100).toDouble() else 0.0
        val total = Math.round(sub + g).toDouble()
        val slip = Math.round(slipAmt).toDouble()
        return Calc(net, pure, fine, eff, g, total, if (slip > 0) slip else total)
    }

    class In(
        val merchant: Doc, val metal: String, val type: String, val dateYmd: String, val billNo: String, val cat: String, val subCat: String,
        val purity: String, val touchText: String, val mark: String, val pieces: Int, val gross: Double, val stone: Double,
        val pieceGross: List<Double>, val pieceStone: List<Double>, val wast: Double, val wastMode: String, val rateEntered: Double, val base995: Boolean,
        val making: Double, val other: Double, val gstOn: Boolean, val gstPct: Double, val slipFine: Double, val slipAmt: Double,
        val paidCash: Double, val paidBank: Double, val discount: Double, val mode: String,
    )

    class Locks(val rec: OfficeWriter.DayLock?, val cash: Writer.Lock?)
    suspend fun locks(day: LocalDate, withCash: Boolean) = Locks(OfficeWriter.recordLock(day), if (withCash) Writer.checkLock(day) else null)
    private fun lockIso(t: LocalDate) = t.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString()

    private fun parseIntJs(s: String): Int? = Regex("^\\s*([+-]?\\d+)").find(s)?.groupValues?.get(1)?.toIntOrNull()

    /** Lautata hai "PUR-<no>" */
    suspend fun save(x: In, rates: Map<String, Any?>, locks: Locks, edit: Doc? = null): String {
        val prod = LooseKey.takeProduct() // v103: chaandi product (sirf loose maal me lagta hai)
        val ptag = ParchiTag.take() // v112: kai line ki parchi
        val mkOnly = ptag?.makingOnly == true || edit?.get("makingOnly") == true // v124: sirf making ki line
        val noStock = mkOnly || ptag?.noStock == true || edit?.get("sirfParchi") == true // v112: sirf parchi = stock nahi
        val sb = SafeBatch() // v115: pakka save, sab ek saath
        val m = x.merchant
        val mId = m["id"]
        val mcat = m.str("category")
        if ((mcat == "Gold" && x.metal != "Gold") || (mcat == "Silver" && x.metal != "Silver"))
            throw IllegalStateException("${m.str("name")} sirf $mcat ka vyapari hai. ${x.metal} ki purchase iske naam nahi ho sakti.")
        val pieces = if (x.pieces == 0) 1 else x.pieces
        if (x.gross <= 0 && !mkOnly) throw IllegalStateException("Sahi wazan bhariye")
        val unfixed = x.type == "Unfixed"
        val fullDate = x.dateYmd + "T" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        val touch = x.touchText.toDoubleOrNull()?.takeIf { it != 0.0 && !it.isNaN() } ?: defaultTouch(x.purity, rates)
        val factor = touch / 100
        val silv = isSilver(x.purity, rates)
        val rateVal = t2(if (!silv && x.base995) x.rateEntered / 0.995 else x.rateEntered)
        val finalName = x.subCat.ifEmpty { x.cat }
        if (!unfixed && rateVal <= 0 && !mkOnly) throw IllegalStateException("Fixed purchase ke liye sahi bhav bhariye")
        val c = calc(x.gross, x.stone, touch, x.wast, x.wastMode == "pct", x.slipFine, unfixed, x.rateEntered, x.base995, silv, x.making, x.other, x.gstOn, x.gstPct, x.slipAmt)
        val totalBill = if (unfixed) 0.0 else ptag?.bill ?: c.bill // v170: poori parchi me se is item ka hissa
        val gstAmt = if (unfixed) 0.0 else c.gst
        val applyGst = !unfixed && x.gstOn
        val gstPct = if (applyGst) x.gstPct else 0.0
        val paidCash = Math.max(0.0, x.paidCash); val paidBank = Math.max(0.0, x.paidBank); val paid = paidCash + paidBank
        val disc = if (unfixed) 0.0 else Math.max(0.0, Math.round(x.discount).toDouble())
        val slipAmtVal = if (unfixed) 0.0 else Math.round(x.slipAmt).toDouble()
        val systemAmt = if (unfixed) 0.0 else ptag?.system ?: c.system
        var due = if (unfixed) 0.0 else totalBill - paid - disc
        // Edit: baad me vyapari khaate se is purchase par jo paisa diya, wo bhi jama rahe
        var keepPurchaseNo: Any? = null
        var laterKeep = 0.0 // v140: baad me khaate se diya paisa (website jaisa paidAmount me rahe)
        if (edit != null) {
            keepPurchaseNo = edit["purchaseNo"]?.takeIf { truthy(it) }
            var later = 0.0
            if (!unfixed && edit["type"] == "Fixed" && edit.containsKey("paidCash") && edit["paidCash"] != null) {
                later = Math.round((pf(edit["paidAmount"]) - pf(edit["paidCash"]) - pf(edit["paidBank"])) * 100) / 100.0
                if (Math.abs(later) < 0.01) later = 0.0
            }
            due -= later; laterKeep = later
        }
        val recDate = locks.rec?.let { lockIso(it.target) } ?: fullDate
        val payDate = if (locks.rec != null) recDate else fullDate
        val payments = mutableListOf<Map<String, Any?>>()
        if (paidCash > 0) payments += linkedMapOf("mode" to "Cash", "amount" to j(paidCash), "date" to payDate)
        if (paidBank > 0) payments += linkedMapOf("mode" to "Bank Transfer", "amount" to j(paidBank), "date" to payDate)
        val payMode = if (paidCash > 0 && paidBank > 0) "Cash + Bank" else if (paidBank > 0) "Bank Transfer" else "Cash"
        val fineWt = c.effFine
        val totalNet = t3(c.net)   // totalNet input = physicalNet.toFixed(3)
        val catPrefix = if (x.cat == "MIX") "MIX" else if (x.cat.length >= 3) x.cat.substring(0, 3).uppercase() else x.cat.uppercase()
        var invDocs = db.collection("inventory").get().await().documents.mapNotNull { d -> d.data?.toMutableMap()?.also { it["_docId"] = d.id } }
        if (!noStock && (x.mode == "bulk" || x.cat == "MIX")) {
            val hasInd = invDocs.any { i -> i.str("category") == x.cat && i.str("status") == "stock" && i.str("barcode").isNotEmpty() &&
                !i.str("barcode").uppercase().startsWith("LOOSE") && !i.str("barcode").uppercase().startsWith("BL") }
            if (hasInd && x.cat != "MIX") throw IllegalStateException("Is category me pehle se alag barcode wale item hain. Bulk aur alag tag mila nahi sakte!")
        }
        var keepBarcodes = emptyList<String>()
        if (edit != null) {
            val oldInvId = edit.list("itemDetails").firstOrNull()?.str("id") ?: ""
            if (oldInvId.isNotEmpty()) { val it0 = invDocs.firstOrNull { it.str("id") == oldInvId }; if (it0 != null && it0.str("status") != "stock") throw IllegalStateException("Edit nahi ho sakta: item bik chuka hai") }
            keepBarcodes = edit.list("itemDetails").map { it.str("barcode") }.filter { it.isNotEmpty() && !it.uppercase().startsWith("LOOSE") && !it.uppercase().startsWith("BL") }
            delete(edit, rates, keepRecord = true, batch = sb)
            invDocs = sb.overlay("inventory", invDocs) // v115
        }
        val catOut = if (x.cat == "MIX") "MIX" else x.cat
        val details = mutableListOf<Map<String, Any?>>()
        if (noStock) { LooseKey.last = null } else if (x.mode == "bulk") { // v112
            val clean = x.purity.replace(Regex("[^a-zA-Z0-9]"), "").uppercase()
            // v101: category + purity dono milne par hi purana item (LooseKey), naya barcode poori category se
            val ex = LooseKey.find(invDocs, catOut, x.purity, "LOOSE-$catPrefix-$clean", prod)
            val loose = ex?.str("barcode") ?: if (prod.isNotBlank()) SilverBox.barcode(catOut, prod, x.purity) else LooseKey.barcode(catOut, x.purity)
            val logKey = LooseKey.newKey()
            val invId: Any?
            if (ex != null) {
                sb.set(db.collection("inventory").document(ex.str("_docId")), linkedMapOf(
                    "grossWt" to j(t3(pf(ex["grossWt"]) + x.gross)), "stoneWt" to j(t3(pf(ex["stoneWt"]) + x.stone)),
                    "netWt" to j(t3(pf(ex["netWt"]) + totalNet)), "fineWt" to j(t3(pf(ex["fineWt"]) + fineWt)),
                    "pieces" to (pf(ex["pieces"]).toLong() + pieces), "product" to (ex.str("product").ifBlank { prod }),
                    "metal" to ex.str("metal").ifBlank { if (x.metal == "Silver") "Silver" else "Gold" }, // chuna dhatu (website purchases.html jaisa, 22 Dec)
                    "addLog" to com.google.firebase.firestore.FieldValue.arrayUnion(LooseKey.logEntry(logKey, recDate, x.gross, totalNet, fineWt, pieces.toLong()))), merge = true)
                invId = ex["id"] ?: ex.str("_docId")
                LooseKey.last = LooseKey.Where(catOut, loose, ex.str("name"), totalNet, true)
            } else {
                val id = newId()
                sb.set(db.collection("inventory").document(id), linkedMapOf(
                    "barcode" to loose, "merchantId" to mId, "purchaseDate" to x.dateYmd, "metal" to (if (x.metal == "Silver") "Silver" else "Gold"), "category" to catOut, "product" to prod,
                    "name" to (if (pieces > 1) "Loose / Bulk ${prod.ifBlank { finalName }} (${x.purity})" else "Loose ${prod.ifBlank { finalName }} (${x.purity})"),
                    "purity" to x.purity, "touchPct" to j(touch), "mark" to x.mark, "pieces" to pieces.toLong(),
                    "grossWt" to j(x.gross), "stoneWt" to j(x.stone), "netWt" to j(totalNet), "fineWt" to j(fineWt),
                    "wastageVal" to j(x.wast), "wastageMode" to x.wastMode, "rate" to j(if (unfixed) 0.0 else rateVal), "making" to j(x.making), "other" to j(x.other),
                    "status" to "stock", "source" to "purchase", "image" to "", "addedDate" to fullDate, "id" to id))
                invId = id
                LooseKey.last = LooseKey.Where(catOut, loose, if (pieces > 1) "Loose / Bulk $finalName (${x.purity})" else "Loose $finalName (${x.purity})", totalNet, false)
            }
            details += linkedMapOf("id" to invId, "logKey" to (if (ex != null) logKey else null), "barcode" to loose, "category" to catOut, "name" to "Loose $finalName (${x.purity})", "purity" to x.purity,
                "touchPct" to j(touch), "mark" to x.mark, "pieces" to pieces.toLong(), "grossWt" to j(x.gross), "stoneWt" to j(x.stone),
                "netWt" to j(totalNet), "fineWt" to j(fineWt), "rate" to j(if (unfixed) 0.0 else rateVal))
        } else {
            val mkPP = x.making / pieces; val otPP = x.other / pieces
            val wpct = x.wastMode == "pct"
            val wastPP = if (wpct) x.wast else x.wast / pieces
            val prefix = if (silv) "S$catPrefix" else CatCode.of(x.cat, CatCode.read()) // v174
            var mx = 0
            invDocs.forEach { i -> val b = i.str("barcode"); if (b.isNotEmpty() && b.uppercase().startsWith(prefix.uppercase())) parseIntJs(b.substring(prefix.length))?.let { if (it > mx) mx = it } }
            for (i in 0 until pieces) {
                val g = if (pieces == 1) x.gross else x.pieceGross.getOrElse(i) { 0.0 }
                val s = if (pieces == 1) x.stone else x.pieceStone.getOrElse(i) { 0.0 }
                if (g <= 0) continue
                val bc = keepBarcodes.getOrNull(i) ?: run { mx += 1; prefix + mx.toString().padStart(3, '0') }
                val npp = Math.max(0.0, g - s)
                val sw = if (wpct) npp * x.wast / 100 else wastPP
                val sf = npp * factor + sw
                val id = newId()
                val item = linkedMapOf<String, Any?>("barcode" to bc, "merchantId" to mId, "purchaseDate" to x.dateYmd, "category" to catOut,
                    "name" to (if (pieces > 1) "$finalName ${i + 1}" else finalName), "purity" to x.purity, "touchPct" to j(touch), "mark" to x.mark, "pieces" to 1L,
                    "grossWt" to j(g), "stoneWt" to j(s), "netWt" to j(npp), "fineWt" to j(sf), "wastageVal" to j(x.wast), "wastageMode" to x.wastMode,
                    "rate" to j(if (unfixed) 0.0 else rateVal), "making" to j(mkPP), "other" to j(otPP), "status" to "stock", "source" to "purchase", "image" to "",
                    "addedDate" to fullDate, "id" to id)
                sb.set(db.collection("inventory").document(id), item)
                details += item
            }
            LooseKey.last = LooseKey.Where(catOut, details.joinToString { it.str("barcode") }, if (pieces > 1) "$finalName ($pieces)" else finalName, totalNet, false)
        }
        var pno = 0L
        if (edit == null) {
            db.collection("purchases").get().await().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > pno) pno = n }
            pno += 1
        }
        val pid = edit?.str("id")?.ifEmpty { null } ?: edit?.str("_docId") ?: newId()
        val pdoc = edit?.str("_docId")?.ifEmpty { null } ?: pid
        val pRec = (linkedMapOf(
            "merchantId" to mId, "date" to recDate, "type" to x.type, "billNo" to x.billNo, "metal" to if (silv) "Silver" else "Gold",
            "category" to x.cat, "purity" to x.purity, "touchPct" to j(touch), "totalPieces" to pieces.toLong(), "totalWeight" to j(x.gross),
            "totalNetWeight" to j(totalNet), "totalStoneWeight" to j(x.stone), "totalFineWeight" to j(fineWt), "merchantSlipFineWt" to j(x.slipFine),
            "isGstBill" to applyGst, "gstPct" to j(gstPct), "gstAmount" to j(gstAmt), "totalAmount" to j(totalBill), "paidAmount" to j(paid + laterKeep),
            "paidCash" to j(paidCash), "paidBank" to j(paidBank), "paymentMode" to payMode, "payments" to payments, "dueAmount" to j(due),
            "totalMaking" to j(x.making), "totalOther" to j(x.other), "wastageVal" to j(x.wast), "wastageMode" to x.wastMode, "image" to "",
            "itemDetails" to details, "rateBase" to (if (silv) "100" else if (x.base995) "99.5" else "100"), "rateEntered" to j(if (unfixed) 0.0 else x.rateEntered),
            "discountAmount" to j(disc), "merchantSlipAmount" to j(if (slipAmtVal > 0) slipAmtVal else 0.0), "systemAmount" to j(systemAmt),
            "purchaseNo" to pno, "id" to pid))
        if (edit != null) { pRec.remove("purchaseNo"); if (keepPurchaseNo != null) pRec["purchaseNo"] = keepPurchaseNo; pRec["image"] = edit.str("image") }
        ptag?.let { t -> pRec["parchiId"] = t.id; pRec["parchiNo"] = t.no; if (t.noStock && !t.makingOnly) pRec["sirfParchi"] = true; if (t.makingOnly) pRec["makingOnly"] = true; t.gst?.let { g -> pRec["gstAmount"] = j(g) } } // v112
        sb.set(db.collection("purchases").document(pdoc), pRec, merge = true)
        val pnoTxt = pRec["purchaseNo"]?.takeIf { truthy(it) }?.let { if (it is Number) RepairFlow.js(it.toDouble()) else it.toString() } ?: pid
        val mr = db.collection("merchants").document(mId.toString())
        sb.read(mr)?.let { md ->
            val upd = linkedMapOf<String, Any?>()
            if (unfixed) {
                if (silv) upd["silverBalance"] = j(pf(md["silverBalance"]) + fineWt) else upd["goldBalance"] = j(pf(md["goldBalance"]) + fineWt)
                upd["balance"] = j(pf(md["balance"]) - paid)
            } else upd["balance"] = j(pf(md["balance"]) + due)
            sb.set(mr, upd, merge = true)
        }
        val mName = m.str("name")
        val cfCat = if (unfixed) "Merchant Advance" else "Purchase Payment"
        val cfDate = locks.cash?.let { lockIso(it.target) } ?: fullDate
        for ((md, amt) in listOf("Cash" to paidCash, "Bank Transfer" to paidBank)) {
            if (amt <= 0) continue
            val id = newId()
            sb.set(db.collection("cashflow").document(id), linkedMapOf("date" to cfDate, "type" to "OUT", "mode" to md, "category" to cfCat, "amount" to j(amt),
                "merchantId" to mId, "merchantName" to mName, "note" to "Payment for PUR-$pnoTxt to $mName", "purchaseId" to pid, "id" to id))
        }
        sb.commit()
        return "PUR-$pnoTxt"
    }

    // ================= DELETE (deletePurchase + deletePurchaseInternal hubahu) =================
    private fun isBulkBc(bc: String) = bc.isEmpty() || bc.uppercase().startsWith("LOOSE") || bc.uppercase().startsWith("BL")

    /** null = delete ho sakta hai, warna wajah */
    suspend fun deleteBlock(p: Doc, inv: List<Doc>): String? {
        p.list("itemDetails").forEach { i ->
            if (!isBulkBc(i.str("barcode"))) {
                val it = inv.firstOrNull { x -> x.str("id") == i.str("id") }
                if (it != null && it.str("status") != "stock") return "Delete nahi ho sakta: is purchase ka item (${i.str("barcode")}) bik chuka hai."
            }
        }
        if (p.str("type") == "Rate Cut (Settlement)") return "Ye \"Rate Cut (Bhav Kata)\" ki entry hai, khareedi nahi. Ise yahan se hatane se vyapari ka khaata galat ho jayega."
        if (p.str("category").startsWith("Jobwork Liability")) return "Ye Order/Repair ki karigar wali entry hai, khareedi nahi. Ise Orders page se hi badlein."
        try {
            val h = db.collection("settings").document("cash_milan_history").get().await().get("value") as? Map<*, *>
            val locked = h?.filter { (it.value as? Map<*, *>)?.get("isLocked") == true }?.keys?.map { it.toString() }?.sorted().orEmpty()
            if (locked.isNotEmpty()) {
                val day = Fmt.parse(p["date"])?.toLocalDate()?.toString() ?: p.str("date").take(10)
                val last = locked.last()
                if (day <= last) return "🔒 Ye purchase ${day.split("-").reversed().joinToString("/")} ki hai, aur ${last.split("-").reversed().joinToString("/")} tak ka hisab LOCK ho chuka hai. Pehle Quick page par us din ko Unlock karein."
            }
        } catch (_: Exception) {}
        return null
    }

    /** v125: delete se pehle chetawani: is purchase ka loose maal box me poora nahi bacha (kuch bik chuka), to stock 0 tak hi ghatega */
    fun deleteWarn(p: Doc, inv: List<Doc>): String? {
        val lines = ArrayList<String>()
        for (i in p.list("itemDetails")) {
            if (!isBulkBc(i.str("barcode"))) continue
            val it = inv.firstOrNull { x -> x.str("id") == i.str("id") || x.str("_docId") == i.str("id") } ?: continue
            val had = pf(i["netWt"]); val left = pf(it["netWt"])
            if (left + 0.0005 < had) lines += "${i.str("barcode").ifBlank { i.str("name") }}: is purchase ka ${String.format(java.util.Locale.US, "%.3f", had)} g tha, box me abhi sirf ${String.format(java.util.Locale.US, "%.3f", Math.max(0.0, left))} g bacha hai"
        }
        if (lines.isEmpty()) return null
        return "⚠️ Is purchase ka kuch maal bik chuka hai.\n" + lines.joinToString("\n") + "\n\nDelete karoge to box ka stock 0 ho jayega aur stock ka hisaab galat ho sakta hai."
    }

    suspend fun delete(p: Doc, rates: Map<String, Any?>, keepRecord: Boolean = false, batch: SafeBatch? = null) {
        val sb = batch ?: SafeBatch() // v115: pakka save
        val oldDue = pf(p["dueAmount"]); val oldFine = pf(p["totalFineWeight"]); val oldPaid = pf(p["paidAmount"])
        val silv = p["metal"] == "Silver" || isSilver(p.str("purity"), rates)
        val pid = p.str("id")
        db.collection("cashflow").get().await().documents.forEach { d ->
            val f = d.data ?: return@forEach
            val hit = if (truthy(f["purchaseId"])) f.str("purchaseId") == pid else f.str("note").let { it.contains("PUR-$pid") || it.contains("Purchase #$pid") }
            if (hit) sb.delete(d.reference)
        }
        if (!keepRecord) sb.delete(db.collection("purchases").document(p.str("_docId").ifEmpty { pid }))
        for (i in p.list("itemDetails")) {
            val ref = db.collection("inventory").document(i.str("id"))
            val it = sb.read(ref) ?: continue
            if (isBulkBc(i.str("barcode"))) {
                val g = t3(Math.max(0.0, pf(it["grossWt"]) - pf(i["grossWt"])))
                val st = t3(Math.max(0.0, pf(it["stoneWt"]) - pf(i["stoneWt"])))
                val n = t3(Math.max(0.0, pf(it["netWt"]) - pf(i["netWt"])))
                val fw = t3(Math.max(0.0, pf(it["fineWt"]) - pf(i["fineWt"])))
                var pcs = Math.max(0L, anyNum(it["pieces"]).toLong() - (anyNum(i["pieces"]).toLong().let { v -> if (v == 0L) 1L else v }))
                if (g <= 0.001 && n <= 0.001) sb.delete(ref)
                else { if (pcs < 1) pcs = 1; sb.set(ref, mapOf("grossWt" to j(g), "stoneWt" to j(st), "netWt" to j(n), "fineWt" to j(fw), "pieces" to pcs, "addLog" to LooseKey.dropLog(it, i)), merge = true) }
            } else sb.delete(ref)
        }
        if (truthy(p["merchantId"])) {
            val mr = db.collection("merchants").document(p.str("merchantId"))
            sb.read(mr)?.let { m ->
                val u = linkedMapOf<String, Any?>()
                if (p["type"] == "Fixed") u["balance"] = j(pf(m["balance"]) - oldDue)
                else {
                    if (silv) u["silverBalance"] = j(pf(m["silverBalance"]) - oldFine) else u["goldBalance"] = j(pf(m["goldBalance"]) - oldFine)
                    u["balance"] = j(pf(m["balance"]) + oldPaid)
                }
                sb.set(mr, u, merge = true)
            }
        }
        if (batch == null) sb.commit()
    }
}
