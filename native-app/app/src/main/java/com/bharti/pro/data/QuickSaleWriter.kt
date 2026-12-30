package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/** quick.html Quick Sale (executeQuickSaleFromUniversal + recalcQuickSaleForward) hubahu */
object QuickSaleWriter {
    private val db get() = Repo.db
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }

    @Suppress("UNCHECKED_CAST")
    private fun cps(r: Map<String, Any?>, k: String) = (r[k] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

    fun isSilver(p: String?, r: Map<String, Any?>) = OldMetalWriter.isSilver(p, r)

    /** getTodayPerGramRate */
    fun rate(metal: String, purity: String, r: Map<String, Any?>): Double {
        val p = purity.uppercase()
        val sv = metal == "Silver" || isSilver(p, r)
        val cS = cps(r, "customSilverPurities").firstOrNull { it.str("name").uppercase() == p }
        val cG = cps(r, "customPurities").firstOrNull { it.str("name").uppercase() == p }
        if (sv && cS != null && truthy(cS["pct"])) return jsFixed(pf(r["rateSilver"]) / 1000 * (pf(cS["pct"]) / 100), 2)
        if (!sv && cG != null && truthy(cG["pct"])) { val r24 = pf(r["rate24k"]) / 10; val r22 = pf(r["rate22k"]) / 10; return jsFixed((if (r24 > 0) r24 else r22 / 0.9166) * (pf(cG["pct"]) / 100), 2) }
        if (sv) { val b = pf(r["rateSilver"]) / 1000; return if (p.contains("92.5")) jsFixed(b * 0.925, 2) else jsFixed(b, 2) }
        val r24 = pf(r["rate24k"]) / 10; val r22 = pf(r["rate22k"]) / 10; val r18 = pf(r["rate18k"]) / 10
        if (p.contains("24")) return jsFixed(r24, 2)
        if (p.contains("22")) return jsFixed(if (r22 > 0) r22 else r24 * 0.9166, 2)
        if (p.contains("18")) return jsFixed(if (r18 > 0) r18 else if (r22 > 0) r22 * (18.0 / 22) else r24 * 0.75, 2)
        if (p.contains("20")) return jsFixed(if (r24 > 0) r24 * (20.0 / 24) else r22 * (20.0 / 22), 2)
        return jsFixed(if (r22 > 0) r22 else r24, 2)
    }
    fun pure24(r: Map<String, Any?>): Double { val r24 = pf(r["rate24k"]) / 10; if (r24 > 0) return r24; val r22 = pf(r["rate22k"]) / 10; return if (r22 > 0) r22 / 0.9166 else 0.0 }
    fun pureSilver(r: Map<String, Any?>) = pf(r["rateSilver"]) / 1000

    /** getQSPurityFactor */
    fun purityFactor(purity: String, metal: String, r: Map<String, Any?>): Double {
        val p = purity.trim().uppercase()
        if (p.isEmpty()) return 1.0
        val sv = metal == "Silver" || isSilver(purity, r)
        val cs = cps(r, "customSilverPurities"); val cg = cps(r, "customPurities")
        val cx = (if (sv) cs + cg else cg + cs).firstOrNull { it.str("name").uppercase() == p }
        if (cx != null && pf(cx["pct"]) > 0) return pf(cx["pct"]) / 100
        fun num(s: String) = Regex("^\\d*\\.?\\d+").find(s.replace(Regex("[^\\d.]"), ""))?.value?.toDoubleOrNull() ?: Double.NaN
        if (p.endsWith("%")) { val n = num(p); if (n > 0 && n <= 100) return n / 100 }
        if (p.contains("92.5") || p.contains("925")) return 0.925
        if (sv) return 1.0
        if (p.contains("24") || p.contains("999") || p.contains("995")) return 1.0
        if (p.contains("22") || p.contains("916")) return 0.9166
        if (p.contains("18") || p.contains("750")) return 0.75
        Regex("^(\\d{1,2})\\s*K").find(p)?.let { val kk = it.groupValues[1].toInt(); if (kk in 1..24) return kk / 24.0 }
        val n = num(p)
        if (n > 100 && n <= 1000) return n / 1000
        if (n > 0 && n <= 100) return n / 100
        return 1.0
    }

    class Fw(val mk: Double, val gst: Double, val net: Double)
    /** qsForwardTotal */
    fun forward(metalValue: Double, mkPct: Double, gstPct: Double, urdAmt: Double): Fw {
        val mk = Math.round(metalValue * mkPct / 100).toDouble()
        val sub = metalValue + mk
        val g = Math.round(sub * gstPct / 100).toDouble()
        val gross = Math.round(sub + g).toDouble()
        return Fw(mk, g, Math.max(0.0, gross - urdAmt))
    }
    /** reverseAdjustMakingFromFinalTotal: (makingAmt, makingPct) */
    fun reverse(net: Double, metalValue: Double, gstOn: Boolean, gstPct: Double, urdAmt: Double): Pair<Double, Double> {
        val gross = net + urdAmt
        val sub = if (gstOn) gross / (1 + gstPct / 100) else gross
        if (metalValue <= 0) return 0.0 to 0.0
        val mk = Math.round(sub - metalValue).toDouble()
        return mk to jsFixed(mk / metalValue * 100, 2)
    }

    class Urd(val metal: String, val weight: Double, val purityPct: Double, val amount: Double, val name: String) {
        val active get() = weight > 0 || amount > 0
        val fine get() = jsFixed(weight * purityPct / 100, 3)
    }

    class In(
        val day: String, val note: String, val amount: Double, val cash: Double, val bank: Double, val gstOn: Boolean, val gstPct: Double,
        val rate: Double, val mkPct: Double, val mkAmt: Double,
        val inv: Doc?, val sellWt: Double, val metal: String, val purity: String, val manualWt: Double, val itemName: String,
        val cust: Doc?, val newName: String, val newMobile: String, val urd: Urd?,
    )

    /** Lautata hai (saleDocId, invoiceNo) */
    suspend fun save(x: In, rates: Map<String, Any?>, custs: List<Doc>): Pair<String, String> {
        val h = MilanWriter.history()
        if (QuickDay.isLocked(h, x.day)) throw IllegalStateException("🔒 ${x.day} lock hai! Pehle Unlock karein.")
        val later = h.keys.filter { it > x.day && QuickDay.isLocked(h, it) }.sorted()
        if (later.isNotEmpty()) throw IllegalStateException("🔒 ${x.day} ke baad ka din ${later[0]} lock hai. Is purani date par entry se uska hisab galat hoga. Pehle Unlock karein.")
        val urd = x.urd?.takeIf { it.active }
        val net = x.amount
        if (net <= 0 && (urd == null || urd.amount <= 0)) throw IllegalStateException("Rakam 0 hai. Sahi rakam likho.")
        var cash = Math.max(0.0, x.cash); var bank = Math.max(0.0, x.bank)
        if (net > 0 && cash == 0.0 && bank == 0.0) cash = net
        if (Math.abs(cash + bank - net) > 1) throw IllegalStateException("Cash ${Fmt.rs(cash)} + UPI ${Fmt.rs(bank)} = ${Fmt.rs(cash + bank)}, par rakam ${Fmt.rs(net)} hai. Dono barabar karo.")
        val dateIso = MilanWriter.entryIso(x.day)
        val pays = mutableListOf<Map<String, Any?>>()
        if (cash > 0) pays += linkedMapOf("mode" to "Cash", "amount" to j(cash), "date" to dateIso)
        if (bank > 0) pays += linkedMapOf("mode" to "Bank Transfer", "amount" to j(bank), "date" to dateIso)
        val primary = if (cash > 0 && bank > 0) "Cash + Bank" else if (bank > 0) "Bank Transfer" else "Cash"
        val label = x.itemName.ifEmpty { x.note }.ifEmpty { "Quick Retail Sale" }
        val gross = net + (urd?.amount ?: 0.0)
        var base = gross; var gst = 0.0
        if (x.gstOn) { base = Math.round(gross / (1 + x.gstPct / 100)).toDouble(); gst = gross - base }
        val local = (Fmt.parse(dateIso) ?: java.time.LocalDateTime.now())
        val prefix = String.format("%02d", local.monthValue) + (local.year % 100).toString().padStart(2, '0')
        val invoiceNo = "$prefix${BillNo.next(prefix)}-QS" // v115: counter se, double nahi
        // grahak
        var cid: Any?; var cname: String
        if (x.cust != null) { cid = x.cust["id"]; cname = x.cust.str("name").ifEmpty { "Customer" } }
        else if (x.newName.isNotBlank() || x.newMobile.isNotBlank()) {
            val mob = x.newMobile.filter { it.isDigit() }
            val same = if (mob.length >= 10) custs.firstOrNull { it.str("mobile").filter { c -> c.isDigit() }.takeLast(10) == mob.takeLast(10) } else null
            if (same != null) { cid = same["id"]; cname = same.str("name") }
            else { val id = BillWriter.newCustomer(x.newName.ifBlank { "Customer" }, mob, custs); cid = id.toLongOrNull() ?: id; cname = x.newName.trim().ifEmpty { "Customer" } }
        } else {
            val w = custs.firstOrNull { it.str("name").lowercase() == "walk-in" }
            if (w != null) { cid = w["id"]; cname = "Walk-in" }
            else {
                val id = newId()
                db.collection("customers").document(id).set(linkedMapOf("name" to "Walk-in", "mobile" to "0000000000", "city" to "Shop", "bcBalance" to 0L, "id" to id)).await()
                cid = id; cname = "Walk-in"
            }
        }
        // item
        val item: LinkedHashMap<String, Any?>
        var desc: String
        if (x.inv != null) {
            val iv = x.inv
            val avail = pf(iv["netWt"].takeIf { truthy(it) } ?: iv["grossWt"].takeIf { truthy(it) } ?: iv["weight"])
            val pcs = anyNum(iv["pieces"]).toInt().let { if (it == 0) 1 else it }
            val sw = if (x.sellWt <= 0) avail else x.sellWt
            if (sw > avail) throw IllegalStateException("Stock (${avail}g) se zyada nahi bech sakte")
            val sv = isSilver(iv.str("purity"), rates) || iv.str("barcode").uppercase().startsWith("SIL")
            item = linkedMapOf("id" to (iv["id"] ?: "qs_item_${System.currentTimeMillis()}"), "isOldGold" to false, "metal" to if (sv) "Silver" else "Gold",
                "barcode" to iv.str("barcode").ifEmpty { "UNKNOWN" }, "category" to iv.str("category").ifEmpty { label }, "purity" to iv.str("purity").ifEmpty { if (sv) "Silver" else "22K" },
                "huid" to iv.str("huid"), "weight" to j(sw), "grossWt" to j(sw), "stoneWt" to 0L, "netWt" to j(sw),
                "fineWt" to j(jsFixed(sw * purityFactor(iv.str("purity"), if (sv) "Silver" else "Gold", rates), 3)), "sellQty" to 1L,
                "rate" to j(if (x.rate != 0.0) x.rate else base), "makingType" to "pct", "makingRate" to j(x.mkPct), "makingAmount" to j(x.mkAmt),
                "baseAmount" to j(base), "gstPct" to j(if (x.gstOn) x.gstPct else 0.0), "gstAmount" to j(gst), "total" to j(gross))
            desc = "${iv.str("category")} (${iv.str("barcode")})"
            // v188: chaandi product (Payal) ka loose box = bill par product ka naam (Naya Bill SilverSale.tag jaisa)
            iv.str("product").trim().takeIf { it.isNotBlank() && iv.str("barcode").uppercase().startsWith("LOOSE") }?.let { p ->
                item["product"] = p; item["itemName"] = p; desc = "$p (${iv.str("category")})" }
            val cat = iv.str("category").uppercase()
            val bulk = sv || cat.contains("LOOSE") || cat.contains("MIX") || iv.str("barcode").uppercase().startsWith("LOOSE") || pcs > 1
            val upd = linkedMapOf<String, Any?>()
            if (bulk) {
                val sold = if (pcs > 1) Math.min(pcs, Math.max(1, Math.round(pcs * sw / (if (avail != 0.0) avail else sw)).toInt())) else 1
                item["sellQty"] = sold.toLong()
                val g = Math.max(0.0, pf(iv["grossWt"]) - sw); val n = Math.max(0.0, pf(iv["netWt"]) - sw)
                upd["grossWt"] = j(g); upd["netWt"] = j(n); upd["weight"] = j(g)
                if (n <= 0.01) { upd["status"] = "sold"; upd["soldDate"] = dateIso; upd["pieces"] = 0L }
                else { upd["status"] = "stock"; upd["pieces"] = Math.max(1, pcs - sold).toLong() }
            } else { upd["status"] = "sold"; upd["soldDate"] = dateIso }
            db.collection("inventory").document(iv.str("_docId").ifEmpty { iv.str("id") }).set(upd, SetOptions.merge()).await()
        } else {
            val sv = x.metal == "Silver" || isSilver(x.purity, rates)
            val nm = x.itemName.ifEmpty { x.note }.ifEmpty { "Item" }
            item = linkedMapOf("id" to "qs_item_${System.currentTimeMillis()}", "isOldGold" to false, "metal" to if (sv) "Silver" else "Gold",
                "barcode" to if (sv) "QS-SILVER" else "QS-GOLD", "category" to nm, "itemName" to nm, "purity" to x.purity,
                "weight" to j(x.manualWt), "grossWt" to j(x.manualWt), "stoneWt" to 0L, "netWt" to j(x.manualWt),
                "fineWt" to j(jsFixed(x.manualWt * purityFactor(x.purity, if (sv) "Silver" else "Gold", rates), 3)), "sellQty" to 1L,
                "rate" to j(if (x.rate != 0.0) x.rate else base), "makingType" to "pct", "makingRate" to j(x.mkPct), "makingAmount" to j(x.mkAmt),
                "baseAmount" to j(base), "gstPct" to j(if (x.gstOn) x.gstPct else 0.0), "gstAmount" to j(gst), "total" to j(gross))
            desc = "${x.metal} (${x.purity}) - $nm"
        }
        val items = mutableListOf<Map<String, Any?>>(item)
        if (urd != null) {
            val pl = if (urd.metal == "Silver") "Silver ${RepairFlow.js(urd.purityPct)}%" else "${RepairFlow.js(urd.purityPct)}%"
            items += linkedMapOf("id" to "urd_item_${System.currentTimeMillis()}", "isOldGold" to true, "metal" to urd.metal, "barcode" to if (urd.metal == "Silver") "URD-SILVER" else "URD-GOLD",
                "category" to urd.name, "itemName" to "${urd.name} (URD ${RepairFlow.js(urd.purityPct)}%)", "purity" to pl, "weight" to j(urd.weight), "grossWt" to j(urd.weight),
                "stoneWt" to 0L, "netWt" to j(urd.weight), "fineWt" to j(urd.fine), "sellQty" to 1L, "rate" to j(if (urd.weight > 0) Math.round(urd.amount / urd.weight).toDouble() else 0.0),
                "makingType" to "flat", "makingRate" to 0L, "makingAmount" to 0L, "baseAmount" to j(-urd.amount), "gstPct" to 0L, "gstAmount" to 0L, "total" to j(-urd.amount))
        }
        val sid = newId()
        val sale = linkedMapOf<String, Any?>("invoiceNo" to invoiceNo, "date" to dateIso, "customerId" to (cid ?: "Walk-in"), "customerName" to cname, "metalType" to item["metal"],
            "items" to items, "subTotal" to j(base), "gst" to j(gst), "oldGoldDeduction" to j(urd?.amount ?: 0.0), "totalExchWt" to j(urd?.weight ?: 0.0),
            "discountMode" to "flat", "discount" to 0L, "bcWalletDeduction" to 0L, "grandTotal" to j(net), "paidAmount" to j(net), "pendingAmount" to 0L,
            "mode" to primary, "payments" to pays, "isGstBill" to x.gstOn, "status" to "completed", "isQuickSale" to true, "id" to sid)
        if (Repo.isSalesman) sale["salesmanEmail"] = Repo.user.value
        db.collection("sales").document(sid).set(sale).await()
        if (urd != null) {
            val oid = newId()
            db.collection("old_gold").document(oid).set(linkedMapOf("date" to dateIso, "type" to "BUY", "metal" to urd.metal, "customerId" to cid, "customerName" to cname,
                "description" to urd.name, "category" to urd.name, "grossWt" to j(urd.weight), "netWt" to j(urd.weight),
                "purity" to if (urd.metal == "Silver") "Silver ${RepairFlow.js(urd.purityPct)}%" else "${RepairFlow.js(urd.purityPct)}%",
                "fineWt" to j(urd.fine), "amount" to j(urd.amount), "saleId" to sid, "isPos" to true, "id" to oid)).await()
        }
        val suf = if (urd != null && urd.amount > 0) " + URD ₹${RepairFlow.js(urd.amount)}" else ""
        for ((md, a) in listOf("Cash" to cash, "Bank Transfer" to bank)) {
            if (a <= 0) continue
            val id = newId()
            db.collection("cashflow").document(id).set(linkedMapOf("date" to dateIso, "type" to "IN", "mode" to md, "category" to "POS Sale", "amount" to j(a),
                "customerId" to cid, "customerName" to cname, "note" to "$cname - $desc$suf [Inv: $invoiceNo]", "isManual" to false, "refId" to sid, "id" to id)).await()
        }
        return sid to invoiceNo
    }
}
