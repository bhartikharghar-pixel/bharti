package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant

/** orders.html "Stock se badlo" (saveSwap hubahu): banwane wale item ki jagah ready stock ka item (barcode) ya custom item (loose maal se / bahar ka) */
object SwapWriter {
    private val db get() = Repo.db
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun r3(v: Double) = jsFixed(v, 3)

    fun customIdx(o: Doc) = o.list("orderItems").mapIndexedNotNull { k, it -> if (it["fromStock"] != true && !truthy(it["stockId"])) k else null }
    fun isSilvInv(i: Doc) = OrderWriter.isSilverPurity(i.str("purity")) || i.str("metal").lowercase() == "silver"
    fun oldIsSilver(old: Map<String, Any?>) = OrderWriter.isSilverPurity(old.str("purity")) || old["metal"] == "Silver"
    data class W(val g: Double, val st: Double, val n: Double)
    fun invWt(i: Doc): W { val g = pf(i["grossWt"].takeIf { truthy(it) } ?: i["weight"]); val st = pf(i["stoneWt"]); val n = pf(i["netWt"]).takeIf { it != 0.0 } ?: Math.max(0.0, g - st); return W(g, st, n) }
    fun isLoose(i: Doc): Boolean { val b = i.str("barcode").uppercase(); val c = i.str("category").uppercase()
        return anyNum(i["pieces"]).toInt().let { if (it == 0) 1 else it } > 1 || b.startsWith("LOOSE") || c == "MIX" || c.contains("LOOSE") || c.contains("BULK") }

    /** swRateFor */
    fun rateFor(o: Doc, old: Map<String, Any?>, purity: String, rates: Map<String, Any?>): Double {
        if (o["rateLock"] == "delivery") return OrderWriter.ratePerGram(purity, rates)
        val r0 = pf(old["rate"])
        if (purity == old.str("purity") || r0 == 0.0) return if (r0 != 0.0) r0 else OrderWriter.ratePerGram(purity, rates)
        val f0 = OrderWriter.purityFactor(old.str("purity"), rates); val f1 = OrderWriter.purityFactor(purity, rates)
        return if (f0 > 0) Math.round(r0 / f0 * f1).toDouble() else OrderWriter.ratePerGram(purity, rates)
    }
    /** swOldMk */
    fun oldMk(old: Map<String, Any?>): Pair<String, Double> {
        val t = old.str("makingType").ifEmpty { "pct" }
        val raw = old["makingVal"]
        val v = if (raw != null && raw.toString().isNotEmpty() && raw.toString().toDoubleOrNull() != null) raw.toString().toDouble() else {
            val on = pf(old["netWt"]); if (on > 0) jsFixed(pf(old["makingTotal"]) / on, 2) else 0.0 }
        return t to v
    }

    /** swLooseLots: usi dhatu ka loose / bulk maal jisme se wajan ghat sake */
    fun looseLots(inv: List<Doc>, silv: Boolean) = inv.filter { it.str("status") == "stock" && !truthy(it["isDeleted"]) && isLoose(it) && isSilvInv(it) == silv && invWt(it).g > 0 }
    /** swTakeFrom: maal me stone ka hisaab na ho to sirf net ghatta hai */
    fun takeFrom(lot: Doc, w: W): W { val lw = invWt(lot); return if (w.st > 0 && lw.st + 0.0005 < w.st) W(w.n, 0.0, w.n) else w }
    fun lotShort(lot: Doc, w: W): Boolean { val lw = invWt(lot); val tk = takeFrom(lot, w); return w.n > 0 && (tk.g > lw.g + 0.0005 || tk.n > lw.n + 0.0005) }
    fun lotLabel(l: Doc) = l.str("barcode").ifEmpty { l.str("category").ifEmpty { "Loose" } } + if (l.str("barcode").isNotEmpty() && l.str("category").isNotEmpty()) " · " + l.str("category") else ""
    /** swCWt */
    fun cWt(g: Double, st: Double) = W(g, st, Math.max(0.0, jsFixed(g - st, 3)))

    class Calc(val w: W, val purity: String, val rate: Double, val mkType: String, val mkVal: Double, val mk: Double, val newBase: Double, val oldBase: Double) { val diff get() = newBase - oldBase }
    fun calc(o: Doc, oldIdx: Int, inv: Doc, rates: Map<String, Any?>): Calc {
        val old = o.list("orderItems")[oldIdx]
        val purity = inv.str("purity"); val (t, v) = oldMk(old)
        return calcWith(o, oldIdx, invWt(inv), purity, rateFor(o, old, purity, rates), t, v)
    }
    /** swCalc (custom wala bhi) */
    fun calcWith(o: Doc, oldIdx: Int, w: W, purity: String, rate: Double, t: String, v: Double): Calc {
        val old = o.list("orderItems")[oldIdx]
        val gv = w.n * rate
        val mk = Math.round(if (v > 0) (if (t == "per_gram") w.n * v else gv * v / 100) else 0.0).toDouble()
        val nb = Math.round(gv + mk).toDouble()
        val ob = Math.round((pf(old["baseTotal"]).takeIf { truthy(old["baseTotal"]) } ?: (pf(old["netWt"]) * pf(old["rate"]) + pf(old["makingTotal"]))) + pf(old["stoneAmt"])).toDouble()
        return Calc(w, purity, rate, if (v > 0) t else "pct", v, mk, nb, ob)
    }

    /** reserveStockForOrder: lautata hai nayi stockId (loose se hissa alag) */
    private suspend fun reserve(stockId: String, take: W, r: Map<String, Any?>): String {
        val ref = db.collection("inventory").document(stockId)
        val inv = ref.bGet().data ?: return stockId
        val invGross = pf(inv["grossWt"].takeIf { truthy(it) } ?: inv["weight"]); val invNet = pf(inv["netWt"]).takeIf { it != 0.0 } ?: invGross
        val takeNet = if (take.n != 0.0) take.n else Math.max(0.0, take.g - take.st)
        if (isLoose(inv) && take.g > 0 && take.g < invGross - 0.005) {
            val pcs = anyNum(inv["pieces"]).toInt().let { if (it == 0) 1 else it }
            val takePcs = if (pcs > 1) Math.min(pcs - 1, Math.max(1, Math.round(pcs * take.g / invGross).toInt())) else 1
            val invFine = pf(inv["fineWt"])
            val takeFine = if (invNet > 0) r3(invFine * takeNet / invNet) else 0.0
            val pid = "osplit_${System.currentTimeMillis()}_${(Math.random() * 1000).toInt()}"
            val part = LinkedHashMap<String, Any?>(inv); part.putAll(r)
            part["id"] = pid; part["splitFromId"] = inv.str("id").ifEmpty { stockId }
            part["pieces"] = takePcs.toLong(); part["grossWt"] = j(r3(take.g)); part["weight"] = j(r3(take.g)); part["stoneWt"] = j(r3(take.st)); part["netWt"] = j(r3(takeNet)); part["fineWt"] = j(takeFine)
            listOf("image", "imageUrl", "imageLink").forEach { k -> if (part[k]?.toString()?.startsWith("data:") == true) part.remove(k) }
            part.remove("_docId")
            db.collection("inventory").document(pid).bSet(part, SetOptions.merge())
            ref.bSet(mapOf("pieces" to Math.max(1, pcs - takePcs).toLong(), "grossWt" to j(r3(invGross - take.g)), "weight" to j(r3(invGross - take.g)),
                "stoneWt" to j(r3(Math.max(0.0, pf(inv["stoneWt"]) - take.st))), "netWt" to j(r3(Math.max(0.0, invNet - takeNet))), "fineWt" to j(r3(Math.max(0.0, invFine - takeFine)))), SetOptions.merge())
            return pid
        }
        ref.bSet(r, SetOptions.merge())
        return stockId
    }

    /** Lautata hai: (naya order status, karigar ka aaya maal jin naye tag se stock gaya) */
    private suspend fun freshOf(id: String): MutableMap<String, Any?>? = db.collection("inventory").document(id).bGet().data?.let { LinkedHashMap<String, Any?>(it) }?.also { it["_docId"] = id }
    private fun f3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)

    /** Custom item: lotId = loose maal ki doc id, ya null = bahar ka (computer me nahi chadha) */
    suspend fun swapCustom(o: Doc, oldIdx: Int, name: String, c: Calc, lotId: String?, custName: String, rates: Map<String, Any?>): List<String> = pakka { swapCustom0(o, oldIdx, name, c, lotId, custName, rates) } // v116
    private suspend fun swapCustom0(o: Doc, oldIdx: Int, name: String, c: Calc, lotId: String?, custName: String, rates: Map<String, Any?>): List<String> {
        orderStillIn(o, o.str("status"))
        val cuName = name.trim()
        if (cuName.isEmpty()) throw IllegalStateException("Item ka naam likho")
        var fresh: MutableMap<String, Any?>? = null
        if (lotId != null) {
            fresh = freshOf(lotId)
            if (fresh == null || fresh.str("status") != "stock") throw IllegalStateException("Ye loose maal ab stock me nahi hai")
            if (lotShort(fresh, c.w)) throw IllegalStateException("${lotLabel(fresh)} me itna wajan nahi bacha (${f3(invWt(fresh).n)}g hai)")
            if (fresh.str("purity").isNotEmpty() && fresh.str("purity") != c.purity) throw IllegalStateException("Purity loose maal se alag hai, dobara chuno")
        }
        val old = o.list("orderItems").getOrNull(oldIdx) ?: throw IllegalStateException("Item nahi mila")
        val w = c.w
        val now = Instant.now().toString()
        val silv = if (fresh != null) isSilvInv(fresh) else (oldIsSilver(old) || OrderWriter.isSilverPurity(c.purity))
        val fid = fresh?.let { it.str("id").ifEmpty { lotId!! } } ?: ""
        val ni = linkedMapOf<String, Any?>("id" to "oi_${System.currentTimeMillis()}${Math.random()}", "category" to cuName, "description" to "",
            "purity" to c.purity, "metal" to if (silv) "Silver" else "Gold", "size" to old.str("size"),
            "grossWt" to j(w.g), "stoneWt" to j(w.st), "netWt" to j(w.n), "rate" to j(c.rate), "makingType" to c.mkType, "makingVal" to j(c.mkVal), "makingTotal" to j(c.mk), "baseTotal" to j(c.newBase),
            "stockId" to fid, "barcode" to (fresh?.let { it["barcode"]?.takeIf { b -> truthy(b) } ?: "LOOSE" } ?: "CUSTOM"), "fromStock" to true,
            "customItem" to true, "customStock" to (fresh == null), "looseFromId" to fid,
            "finalGross" to j(w.g), "finalStone" to j(w.st), "finalNet" to j(w.n), "finalMaking" to j(c.mk))
        val lbl = "$cuName ${f3(w.n)}g (custom" + (if (fresh != null) ", loose " + fresh.str("barcode").ifEmpty { fresh.str("category") } else ", bahar ka") + ")"
        return finish(o, oldIdx, c, ni, now, lbl, "$cuName custom", if (fresh != null) takeFrom(fresh, w) else null, custName, rates)
    }

    suspend fun swap(o: Doc, oldIdx: Int, picked: Doc, custName: String, rates: Map<String, Any?>): List<String> = pakka { swap0(o, oldIdx, picked, custName, rates) } // v116
    private suspend fun swap0(o: Doc, oldIdx: Int, picked: Doc, custName: String, rates: Map<String, Any?>): List<String> {
        orderStillIn(o, o.str("status"))
        val items0 = o.list("orderItems")
        val old = items0.getOrNull(oldIdx) ?: throw IllegalStateException("Item nahi mila")
        val fresh = freshOf(picked.str("_docId").ifEmpty { picked.str("id") })
        if (fresh == null || fresh.str("status") != "stock") throw IllegalStateException("${picked.str("barcode")} ab stock me nahi hai (bik gaya / kisi order me hai)")
        if (items0.any { it.str("stockId") == fresh.str("id") }) throw IllegalStateException("Ye item pehle se is order me hai")
        val c = calc(o, oldIdx, fresh, rates)
        val now = Instant.now().toString()
        val w = c.w
        val silv = isSilvInv(fresh)
        val newLbl = "${fresh.str("barcode")} ${f3(w.n)}g"
        val ni = linkedMapOf<String, Any?>("id" to "oi_${System.currentTimeMillis()}${Math.random()}", "category" to fresh.str("category").ifEmpty { old.str("category") },
            "description" to fresh.str("name").ifEmpty { fresh.str("category") }.replace(Regex("^Custom:\\s*"), ""), "purity" to fresh["purity"], "metal" to if (silv) "Silver" else "Gold",
            "size" to old.str("size"), "grossWt" to j(w.g), "stoneWt" to j(w.st), "netWt" to j(w.n), "rate" to j(c.rate), "makingType" to c.mkType, "makingVal" to j(c.mkVal),
            "makingTotal" to j(c.mk), "baseTotal" to j(c.newBase), "stockId" to fresh.str("id").ifEmpty { fresh.str("_docId") }, "barcode" to fresh["barcode"], "fromStock" to true,
            "finalGross" to j(w.g), "finalStone" to j(w.st), "finalNet" to j(w.n), "finalMaking" to j(c.mk))
        return finish(o, oldIdx, c, ni, now, newLbl, fresh.str("barcode"), w, custName, rates)
    }

    /** saveSwap ka baaki (dono mode): take = stock se kitna (null = kuch nahi ghatega) */
    private suspend fun finish(o: Doc, oldIdx: Int, c: Calc, ni: LinkedHashMap<String, Any?>, now: String, newLbl: String, noteSrc: String, take: W?, custName: String, rates: Map<String, Any?>): List<String> {
        val items0 = o.list("orderItems")
        val old = items0[oldIdx]
        ni["swappedFrom"] = linkedMapOf("category" to old["category"], "description" to old.str("description"), "purity" to old["purity"], "netWt" to old["netWt"], "rate" to old["rate"],
            "baseTotal" to j(c.oldBase), "barcode" to old.str("barcode"))
        ni["swappedAt"] = now
        var moved = emptyList<String>()
        if (old.str("barcode").isNotEmpty()) {
            val inv = db.collection("inventory").bGet().documents.mapNotNull { d -> d.data?.toMutableMap()?.also { it["_docId"] = d.id } }
            val recv = CancelWriter.recvItems(o, inv).filter { it.str("barcode") == old.str("barcode") }
            val one = recv.firstOrNull { Math.abs(pf(it["netWt"]) - pf(old["finalNet"])) < 0.002 } ?: recv.singleOrNull()
            if (one != null) moved = CancelWriter.moveRecv(listOf(one), o)
        }
        if (take != null && truthy(ni["stockId"])) ni["stockId"] = reserve(ni["stockId"].toString(), take, linkedMapOf("status" to "order_reserved", "reservedOrderId" to o["id"], "reservedInvoiceNo" to o.str("invoiceNo"),
            "reservedCustName" to custName, "reservedDate" to now))
        val items = items0.map { LinkedHashMap(it) as Map<String, Any?> }.toMutableList(); items[oldIdx] = ni
        fun sum(k: String) = items.sumOf { pf(it[k]) }
        val diff = c.diff
        val gstRate = if (pf(o["baseAmount"]) > 0) pf(o["gstAmount"]) / pf(o["baseAmount"]) else 0.0
        val gstDiff = Math.round(diff * gstRate).toDouble()
        val allStock = items.all { it["fromStock"] == true && (truthy(it["stockId"]) || truthy(it["customStock"])) }
        val upd = linkedMapOf<String, Any?>("orderItems" to items, "category" to items.joinToString(", ") { it.str("category") },
            "description" to items.joinToString(" | ") { it.str("description") }, "purity" to if (items.size == 1) items[0]["purity"] else "Mixed",
            "grossWt" to j(r3(sum("grossWt"))), "stoneWt" to j(r3(sum("stoneWt"))), "netWt" to j(r3(sum("netWt"))),
            "fineWt" to j(r3(items.sumOf { pf(it["netWt"]) * OrderWriter.purityFactor(it.str("purity"), rates) })), "makingCharge" to j(Math.round(sum("makingTotal")).toDouble()),
            "baseAmount" to j(Math.round(pf(o["baseAmount"]) + diff).toDouble()), "gstAmount" to j(Math.round(pf(o["gstAmount"]) + gstDiff).toDouble()),
            "estAmount" to j(Math.round(pf(o["estAmount"].takeIf { truthy(it) } ?: o["grandTotal"]) + diff + gstDiff).toDouble()),
            "grandTotal" to j(Math.round(pf(o["grandTotal"]) + diff + gstDiff).toDouble()),
            "barcode" to items.map { it.str("barcode") }.filter { it.isNotEmpty() && it != "CUSTOM" }.distinct().joinToString(", "),
            "swapLog" to ((o["swapLog"] as? List<*>) ?: emptyList<Any>()) + listOf(linkedMapOf("date" to now,
                "from" to "${old.str("category")} ${String.format(java.util.Locale.US, "%.3f", pf(old["netWt"]))}g (banwana)" + if (old.str("barcode").isNotEmpty()) " " + old.str("barcode") else "",
                "to" to newLbl, "diff" to j(diff), "movedTo" to moved.joinToString(", "))))
        if (o.str("status") in setOf("completed", "ready") || allStock) {
            fun fv(i: Map<String, Any?>, f: String, b: String) = if (i.containsKey(f) && i[f] != null) pf(i[f]) else pf(i[b])
            upd["finalGross"] = j(r3(items.sumOf { fv(it, "finalGross", "grossWt") }))
            upd["finalNet"] = j(r3(items.sumOf { fv(it, "finalNet", "netWt") }))
            upd["finalFineWt"] = j(r3(items.sumOf { fv(it, "finalNet", "netWt") * OrderWriter.purityFactor(it.str("purity"), rates) }))
        }
        if (allStock && o.str("status") == "pending") { upd["status"] = "completed"; upd["readyDate"] = now }
        if (o.str("status") == "in_progress" || o.str("status") == "with_karigar") {
            val d = java.time.LocalDate.now().let { "${it.dayOfMonth}/${it.monthValue}/${it.year}" }
            upd["karigarNote"] = ((if (o.str("karigarNote").isNotEmpty()) o.str("karigarNote") + " | " else "") + "$d: ${old.str("category")} ab stock ($noteSrc) se diya, karigar ko ye banana nahi hai").take(500)
        }
        db.collection("orders").document(o.str("_docId").ifEmpty { o.str("id") }).bSet(upd, SetOptions.merge())
        return moved
    }
}
