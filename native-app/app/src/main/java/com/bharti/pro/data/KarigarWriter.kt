package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Order: Karigar ko dena (confirmAssignOrder, naya assign) aur Maal aaya (confirmReceiveOrder + rKgSave) — orders.html hubahu.
 * Karigar badalna / order ka hissa (split) / karigar ko stock se sona dena (rKg gold) → website.
 */
object KarigarWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String {
        var n = System.currentTimeMillis()
        if (n <= lastId) n = lastId + 1
        lastId = n
        return n.toString()
    }
    private fun jsNum(v: Double): Any = OrderWriter.jsNum(v)
    private fun r3(v: Double) = Math.round(v * 1000.0) / 1000.0
    private fun r2(v: Double) = Math.round(v * 100.0) / 100.0
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun jsStr(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    fun isCustom(i: Map<String, Any?>) = !truthy(i["fromStock"]) && !truthy(i["stockId"])
    fun itemIsSilver(i: Map<String, Any?>) = if (truthy(i["metal"])) i["metal"] == "Silver" else OrderWriter.isSilverPurity(i["purity"]?.toString() ?: "")
    fun isSilverOrder(o: Doc): Boolean {
        val its = o.list("orderItems")
        return o["metal"] == "Silver" || (!truthy(o["metal"]) && its.isNotEmpty() && its.all { it["metal"] == "Silver" || OrderWriter.isSilverPurity(it.str("purity")) })
    }

    // ---------------- Assign: sone ka source ----------------
    fun ogIsSilver(purity: Any?, rates: Map<String, Any?>): Boolean {
        if (!truthy(purity)) return false
        val p = purity.toString().uppercase()
        @Suppress("UNCHECKED_CAST")
        val custom = ((rates["customSilverPurities"] as? List<*>) ?: emptyList<Any>()).any { (it as? Map<String, Any?>)?.get("name")?.toString()?.uppercase() == p }
        if (Regex("^[0-9.]+%$").matches(p)) return custom
        if (p.contains("SIL") || p.contains("92.5") || p.contains("99.9")) return true
        return custom
    }

    /** calcOldGoldBoxAvail: aaya − melt − karigar ko diya */
    fun oldGoldBox(sales: List<Doc>, orders: List<Doc>, oldGold: List<Doc>, rates: Map<String, Any?>): Double {
        var t = 0.0
        sales.forEach { s -> if (s.str("status") == "cancelled") return@forEach; s.list("items").forEach { i -> if (truthy(i["isOldGold"]) && !ogIsSilver(i["purity"], rates)) t += pf(i["weight"]) } }
        orders.forEach { o -> if (o.str("status") == "cancelled" && truthy(o["oldGoldReturned"])) return@forEach; if (anyNum(o["oldGoldValue"]) > 0 && !ogIsSilver(o["oldGoldPurity"], rates)) t += pf(o["oldGoldNet"]) }
        oldGold.forEach { d ->
            val s = if (truthy(d["metal"])) d["metal"] == "Silver" else ogIsSilver(d["purity"], rates)
            if (s) return@forEach
            when (d.str("type")) {
                "MELT", "KARIGAR_ISSUE" -> t -= pf(d["sentWt"])
                "BUY" -> if (!truthy(d["saleId"]) && !truthy(d["isPos"])) t += pf(d["netWt"])
            }
        }
        ShopOpening.now()?.let { t += it.gold } // v152 dukaan ka opening
        return Math.max(0.0, t)
    }

    /** isFineOrMeltSource (sona) / chandi ka stock */
    fun sources(inv: List<Doc>, silver: Boolean, rates: Map<String, Any?>): List<Doc> = inv.filter { i ->
        if (i.str("status") != "stock" || pf(i["netWt"]) <= 0) return@filter false
        val bc = i.str("barcode").uppercase()
        if (silver) return@filter bc.startsWith("SIL") || bc.startsWith("BARSLV") || i.str("metal").lowercase() == "silver" || OrderWriter.isSilverPurity(i.str("purity"))
        val txt = "${i.str("category")} ${i.str("name")} ${i.str("metal")} ${i.str("purity")}".uppercase()
        if (txt.contains("SILVER") || bc.startsWith("BARSLV")) return@filter false
        val p = i.str("purity")
        val f = OrderWriter.purityFactor(if (Regex("^[0-9.]+$").matches(p)) "$p%" else p, rates)
        bc.startsWith("BARGLD") || txt.contains("MIXED GOLD") || txt.contains("REFINED") || txt.contains("FINE") || p == "24K" || f >= 0.99
    }

    /** website orderStonesOf (v125): order me likha stone (customer ka ya dukan ka) apne aap; picked = sirf chune hue item */
    fun defaultStones(o: Doc, picked: List<Int>? = null): Map<String, Any?>? {
        val isNew = !(o.str("status") == "in_progress" || o.str("status") == "with_karigar")
        o.map("issuedStones")?.let { if (it["given"] == true || !isNew) return it }
        val its = o.list("orderItems")
        // Purana, pehle se karigar ke paas gaya order: dukan ka stone apne aap "diya" mat maano
        val cs = (picked ?: customIdx(o)).mapNotNull { its.getOrNull(it) }.filter { pf(it["stoneWt"]) > 0 && (isNew || it["stoneOwner"] == "customer") }
        if (cs.isEmpty()) return null
        fun part(l: List<Map<String, Any?>>, label: String): String {
            if (l.isEmpty()) return ""
            val d = l.mapNotNull { it["custStoneDesc"]?.toString()?.trim()?.takeIf { t -> t.isNotEmpty() } }
            return label + if (d.isNotEmpty()) ": " + d.joinToString(", ") else ""
        }
        val pcs = cs.sumOf { anyNum(it["custStonePcs"]).toLong() }
        return mapOf("given" to true, "unit" to "g", "wt" to r3(cs.sumOf { pf(it["stoneWt"]) }), "pcs" to if (pcs > 0) pcs else "",
            "desc" to listOf(part(cs.filter { it["stoneOwner"] == "customer" }, "Customer ka stone"), part(cs.filter { it["stoneOwner"] != "customer" }, "Dukan ka stone")).filter { it.isNotEmpty() }.joinToString(" + "))
    }

    /** Naye order ke saare custom item ek hi dhatu ke? (warna website: hissa banta hai) */
    fun canAssignHere(o: Doc): String? {
        val st = o.str("status")
        if (st == "in_progress" || st == "with_karigar") return "Karigar badalna / aur sona dena website ke Order page se."
        if (st != "pending") return "Is order ko ab karigar ko nahi de sakte."
        val idx = o.list("orderItems").filter { isCustom(it) }
        if (idx.isEmpty()) return "Is order me banwane wala koi item nahi (sab stock se)."
        return null
    }

    /** Naye order ke custom item ke index (assignCustomIdx) */
    fun customIdx(o: Doc): List<Int> = o.list("orderItems").mapIndexedNotNull { k, it -> if (isCustom(it)) k else null }

    /** orderTotalsFromItems hubahu */
    fun totalsFromItems(items: List<Map<String, Any?>>, gstOn: Boolean, roundOff: Double, rates: Map<String, Any?>): LinkedHashMap<String, Any?> {
        var tG = 0.0; var tS = 0.0; var tN = 0.0; var tF = 0.0; var tMk = 0.0; var tB = 0.0
        items.forEach { i -> tG += pf(i["grossWt"]); tS += pf(i["stoneWt"]); tN += pf(i["netWt"]); tF += pf(i["netWt"]) * OrderWriter.purityFactor(i.str("purity"), rates); tMk += pf(i["makingTotal"]); tB += pf(i["baseTotal"]) }
        val stoneSum = items.sumOf { pf(it["stoneAmt"]) }
        tB += stoneSum
        val gstBase = items.sumOf { i -> if (if (i.containsKey("gstOn")) truthy(i["gstOn"]) else gstOn) pf(i["baseTotal"]) + pf(i["stoneAmt"]) else 0.0 }
        val gst = Math.floor(gstBase * 0.03 + 0.5)
        val grand = tB + gst + roundOff
        return linkedMapOf("category" to items.joinToString(", ") { it["category"]?.toString() ?: "" },
            "description" to items.joinToString(" | ") { it["description"]?.toString() ?: "" },
            "purity" to if (items.size == 1) items[0]["purity"] else "Mixed",
            "grossWt" to jsNum(tG), "stoneWt" to jsNum(tS), "netWt" to jsNum(tN), "fineWt" to jsNum(tF), "makingCharge" to jsNum(tMk), "baseAmount" to jsNum(tB),
            "otherCharge" to jsNum(stoneSum), "gstAmount" to jsNum(gst), "estAmount" to jsNum(grand), "grandTotal" to jsNum(grand))
    }

    /** metalOfItems */
    fun metalOfItems(items: List<Map<String, Any?>>): String {
        if (items.isEmpty()) return "Gold"
        val sv = items.count { itemIsSilver(it) }
        return if (sv == items.size) "Silver" else if (sv > 0) "Mix" else "Gold"
    }

    private fun localDay(v: Any?): LocalDate? {
        val s = v?.toString() ?: return null
        return try { if (s.contains('T')) Instant.parse(s).atZone(ZoneId.systemDefault()).toLocalDate() else LocalDate.parse(s.take(10)) } catch (_: Exception) { null }
    }

    /** splitOffOrderPart hubahu: chune item ka naya hissa (ORD-INV012-2); advance / purana sona main order pe hi */
    suspend fun splitOff(parent: Doc, idxList: List<Int>, orders: List<Doc>, rates: Map<String, Any?>): Doc = pakka { splitOff0(parent, idxList, orders, rates) } // v116
    private suspend fun splitOff0(parent: Doc, idxList: List<Int>, orders: List<Doc>, rates: Map<String, Any?>): Doc {
        val pick = idxList.toSet()
        val all = parent.list("orderItems")
        val moved = all.filterIndexed { k, _ -> k in pick }
        val kept = all.filterIndexed { k, _ -> k !in pick }
        val pDocId = parent.str("_docId"); val pid = (parent["id"] ?: pDocId).toString()
        val rootId = parent.str("parentOrderId").ifEmpty { pid }
        val root = orders.firstOrNull { (it["id"] ?: it.str("_docId")).toString() == rootId } ?: parent
        val rootInv = root.str("invoiceNo").ifEmpty { "ORD-INV" + rootId.padStart(3, '0') }
        val partNo = (listOf(1L) + orders.filter { it.str("parentOrderId") == rootId }.map { it.str("partNo").toLongOrNull() ?: it.str("partNo").toDoubleOrNull()?.toLong() ?: 1L }).max() + 1
        val gstOn = pf(parent["gstAmount"]) > 0
        var orderDate = parent["orderDate"]
        localDay(orderDate)?.let { d -> OfficeWriter.recordLock(d)?.let { l -> orderDate = lockIso(l.target) } }
        val childId = newId()
        val child = linkedMapOf<String, Any?>(
            "jobType" to "Order", "parentOrderId" to rootId, "partNo" to partNo, "invoiceNo" to "$rootInv-$partNo",
            "metal" to metalOfItems(moved), "customerId" to parent["customerId"],
            "orderDate" to orderDate, "dueDate" to parent["dueDate"], "rateLock" to (parent["rateLock"]?.takeIf { truthy(it) } ?: "locked"),
            "designPhoto" to "", "designThumb" to (parent["designThumb"]?.takeIf { truthy(it) } ?: ""), "designFromOrderId" to (parent["id"] ?: pDocId),
            "orderItems" to moved, "oldGoldItems" to emptyList<Any>(), "oldGoldGross" to 0L, "oldGoldStone" to 0L, "oldGoldNet" to 0L, "oldGoldFine" to 0L, "oldGoldValue" to 0L,
            "finalGross" to 0L, "finalNet" to 0L, "finalFineWt" to 0L, "barcode" to "", "roundOff" to 0L,
            "status" to "pending", "advancePaid" to 0L, "payments" to emptyList<Any>(), "splitDate" to Instant.now().toString(),
        )
        child.putAll(totalsFromItems(moved, gstOn, 0.0, rates))
        child["id"] = childId
        db.collection("orders").document(childId).bSet(child)
        val pu = linkedMapOf<String, Any?>("orderItems" to kept)
        pu.putAll(totalsFromItems(kept, gstOn, pf(parent["roundOff"]), rates))
        pu["metal"] = metalOfItems(kept)
        if (!truthy(parent["parentOrderId"])) pu["partNo"] = 1L
        db.collection("orders").document(pDocId).bSet(pu, SetOptions.merge())
        return LinkedHashMap<String, Any?>(child).also { it["_docId"] = childId }
    }

    class Stones(val given: Boolean, val desc: String, val pcs: Int, val wt: Double, val unit: String)

    data class Locks(val rec: OfficeWriter.DayLock?, val cash: Writer.Lock?)
    suspend fun locks(withCash: Boolean) = Locks(OfficeWriter.recordLock(), if (withCash) Writer.checkLock() else null)
    private fun lockIso(t: LocalDate) = t.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString()

    /**
     * confirmAssignOrder (naya). give = sona/chandi do; src = "" (bahar se) / "__oldgold" / inventory doc id.
     * purity = "" sirf Old Gold Box par (purity baaki).
     */
    suspend fun assign(
        o: Doc, rates: Map<String, Any?>, mId: Any, stones: Stones, note: String,
        give: Boolean, gross: Double, purity: String, src: String, est: Double?, locks: Locks,
        picked: List<Int>? = null, orders: List<Doc> = emptyList(),
    ): Doc? = pakka { assign0(o, rates, mId, stones, note, give, gross, purity, src, est, locks, picked, orders) } // v116
    private suspend fun assign0(
        o: Doc, rates: Map<String, Any?>, mId: Any, stones: Stones, note: String,
        give: Boolean, gross: Double, purity: String, src: String, est: Double?, locks: Locks,
        picked: List<Int>?, orders: List<Doc>,
    ): Doc? {
        orderStillIn(o, "pending")
        val o0 = o
        canAssignHere(o0)?.let { throw IllegalStateException(it) }
        val cIdx = customIdx(o0)
        val pickIdx = picked ?: cIdx
        if (pickIdx.isEmpty()) throw IllegalStateException("Kam se kam ek item tick karo")
        val its0 = o0.list("orderItems")
        if (pickIdx.any { itemIsSilver(its0[it]) } && pickIdx.any { !itemIsSilver(its0[it]) }) throw IllegalStateException("Ek karigar ko ek baar me ek hi dhatu ke item. Sona aur chandi alag-alag do.")
        val metal = if (itemIsSilver(its0[pickIdx[0]])) "Silver" else "Gold"
        val fromOld = src == "__oldgold"
        if (give && gross <= 0) throw IllegalStateException("Dene ka wazan 0 se zyada ho")
        if (give && purity.isEmpty() && !fromOld) throw IllegalStateException("Purity % bharein")
        val fine = if (give && purity.isNotEmpty()) r3(gross * OrderWriter.purityFactor(purity, rates)) else 0.0
        var srcItem: Doc? = null; var srcRef: com.google.firebase.firestore.DocumentReference? = null
        if (give && src.isNotEmpty() && !fromOld) {
            srcRef = db.collection("inventory").document(src)
            srcItem = srcRef.bGet().data
            if (srcItem == null || srcItem.str("status") != "stock") throw IllegalStateException("Ye stock item ab available nahi hai")
            if (gross > pf(srcItem["netWt"]) + 0.0005) throw IllegalStateException("Stock me sirf ${gram(pf(srcItem["netWt"]))} hai")
        }
        // Kuch hi item is karigar ko: unka alag hissa banao, baaki main order me
        val o = if (picked != null && picked.size < cIdx.size) splitOff(o0, picked, orders, rates) else o0
        val split = o !== o0
        val docId = o.str("_docId"); val oid = o["id"] ?: docId
        val now = Instant.now().toString()
        val upd = linkedMapOf<String, Any?>(
            "metal" to metal, "status" to "in_progress", "assignedDate" to now,
            "issuedGrossWt" to 0L, "issuedFineWt" to 0L, "issuedPurity" to "N/A", "sourceStockId" to null, "sourceStockBarcode" to "",
            "issuedFromOldGold" to false, "issuedPurityPending" to false, "issuedEstPurity" to null,
            "merchantId" to mId,
            "issuedStones" to if (!stones.given) mapOf("given" to false) else linkedMapOf("given" to true, "desc" to stones.desc.trim(), "pcs" to stones.pcs.toLong(),
                "wt" to jsNum(stones.wt), "unit" to stones.unit, "wtG" to jsNum(r3(if (stones.unit == "ct") stones.wt * 0.2 else stones.wt)), "date" to now),
            "karigarNote" to note.trim(),
        )
        if (give) {
            val pending = fromOld && purity.isEmpty()
            upd["issuedFineWt"] = jsNum(fine)
            upd["issuedPurity"] = if (pending) "Pending" else purity
            upd["issuedPurityPending"] = pending
            upd["issuedEstPurity"] = if (fromOld) est?.let { jsNum(it) } else null
            upd["issuedFromOldGold"] = fromOld
            upd["sourceStockId"] = srcItem?.get("id") ?: srcItem?.let { src }
            upd["sourceStockBarcode"] = srcItem?.str("barcode") ?: ""
            upd["issuedGrossWt"] = jsNum(r3(gross))
            val prevIssues = (o["metalIssues"] as? List<*>) ?: emptyList<Any>()
            upd["metalIssues"] = prevIssues + listOf(linkedMapOf("date" to now, "gross" to jsNum(gross), "purity" to if (pending) "Pending" else purity, "fine" to jsNum(fine),
                "est" to est?.let { jsNum(it) }, "merchantId" to mId,
                "source" to if (fromOld) "Purana sona (Old Gold Box)" else if (srcItem != null) "Stock " + srcItem.str("barcode") else "Bahar se"))
            if (srcItem != null && srcRef != null) {
                val left = r3(pf(srcItem["netWt"]) - gross)
                val pfr = if (pf(srcItem["fineWt"]) > 0 && pf(srcItem["netWt"]) > 0) pf(srcItem["fineWt"]) / pf(srcItem["netWt"]) else null
                var net = Math.max(0.0, left)
                val iu = linkedMapOf<String, Any?>("grossWt" to jsNum(Math.max(0.0, r3(pf(srcItem["grossWt"]) - gross))))
                if (pfr != null) iu["fineWt"] = jsNum(r3(net * pfr))
                val log = ((srcItem["issueLog"] as? List<*>) ?: emptyList<Any>()) + listOf(linkedMapOf("date" to now, "wt" to jsNum(gross), "orderId" to oid, "merchantId" to mId, "note" to "Karigar ko order ke liye diya"))
                iu["issueLog"] = log
                if (net <= 0.005) { iu["status"] = "issued_to_karigar"; net = 0.0 }
                iu["netWt"] = jsNum(net); iu["weight"] = jsNum(Math.max(0.0, left))
                srcRef.bSet(iu, SetOptions.merge())
            }
            if (fromOld) {
                val id = newId()
                db.collection("old_gold").document(id).bSet(hashMapOf("id" to id, "type" to "KARIGAR_ISSUE", "metal" to "Gold", "status" to if (pending) "PENDING" else "DONE",
                    "date" to (locks.rec?.let { lockIso(it.target) } ?: now), "sentWt" to jsNum(gross), "purity" to if (pending) "" else purity, "estPurity" to est?.let { jsNum(it) },
                    "orderId" to oid, "merchantId" to mId, "charges" to 0L))
            }
        }
        db.collection("orders").document(docId).bSet(upd, SetOptions.merge())
        return if (split) o else null
    }

    /** Karigar ke paas wale order par: karigar badlo aur/ya aur sona do (confirmAssignOrder ka isChange hissa hubahu) */
    fun canChangeHere(o: Doc): String? {
        val st = o.str("status")
        if (st != "in_progress" && st != "with_karigar") return "Ye order karigar ke paas nahi hai"
        return null
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun change(
        o: Doc, rates: Map<String, Any?>, mId: Any, stones: Stones, note: String,
        give: Boolean, gross: Double, purity: String, src: String, est: Double?, locks: Locks,
    ) = pakka { change0(o, rates, mId, stones, note, give, gross, purity, src, est, locks) } // v116
    private suspend fun change0(
        o: Doc, rates: Map<String, Any?>, mId: Any, stones: Stones, note: String,
        give: Boolean, gross: Double, purity: String, src: String, est: Double?, locks: Locks,
    ) {
        orderStillIn(o, "in_progress", "with_karigar")
        canChangeHere(o)?.let { throw IllegalStateException(it) }
        val docId = o.str("_docId"); val oid = o["id"] ?: docId
        val kChange = truthy(o["merchantId"]) && mId.toString() != o.str("merchantId")
        val outGross = if (kChange) pf(o["issuedGrossWt"]) else 0.0
        if (kChange && outGross > 0 && truthy(o["issuedPurityPending"])) throw IllegalStateException("Purane karigar ko diye sone ki purity baaki hai. Pehle wo bharo (order kholke), phir karigar badlo.")
        val prevGross = if (!kChange) pf(o["issuedGrossWt"]) else 0.0
        val fromOld = src == "__oldgold"
        if (give && gross <= 0) throw IllegalStateException("Dene ka wazan 0 se zyada ho")
        if (give && purity.isEmpty() && !fromOld) throw IllegalStateException("Purity % bharein")
        if (give && prevGross > 0 && truthy(o["issuedPurityPending"])) throw IllegalStateException("Pehle diye sone ki purity abhi baaki hai. Pehle wo bharo (order kholke), phir aur sona do.")
        if (give && prevGross > 0 && purity.isEmpty()) throw IllegalStateException("Aur sona dete waqt purity bharni zaroori hai")
        val fine = if (give && purity.isNotEmpty()) r3(gross * OrderWriter.purityFactor(purity, rates)) else 0.0
        var srcItem: Doc? = null; var srcRef: com.google.firebase.firestore.DocumentReference? = null
        if (give && src.isNotEmpty() && !fromOld) {
            srcRef = db.collection("inventory").document(src)
            srcItem = srcRef.bGet().data
            if (srcItem == null || srcItem.str("status") != "stock") throw IllegalStateException("Ye stock item ab available nahi hai")
            if (gross > pf(srcItem["netWt"]) + 0.0005) throw IllegalStateException("Stock me sirf ${gram(pf(srcItem["netWt"]))} hai")
        }
        val now = Instant.now().toString()
        val upd = linkedMapOf<String, Any?>()
        var curFine = pf(o["issuedFineWt"])
        var metalIssues = ((o["metalIssues"] as? List<*>) ?: emptyList<Any>()).map { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } ?: LinkedHashMap() }
        if (kChange) {
            val oldMid = o["merchantId"]; val oldFine = pf(o["issuedFineWt"]); val silvK = isSilverOrder(o)
            if (outGross > 0 && oldFine > 0.0005) {
                val id = newId()
                var pno = 0L
                db.collection("purchases").bGet().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > pno) pno = n }
                db.collection("purchases").document(id).bSet(linkedMapOf("merchantId" to oldMid, "date" to (locks.rec?.let { lockIso(it.target) } ?: now), "type" to "Unfixed",
                    "category" to "Jobwork Liability (Ord #${o.str("id")}) - Karigar badla, ${if (silvK) "chandi" else "sona"} karigar ke paas", "metal" to if (silvK) "Silver" else "Gold",
                    "totalFineWeight" to jsNum(-oldFine), "totalNetWeight" to jsNum(outGross), "purity" to o.str("issuedPurity"), "paidAmount" to 0L, "dueAmount" to 0L, "totalAmount" to 0L,
                    "orderId" to oid, "jobworkSide" to "karigar_change", "purchaseNo" to pno + 1, "id" to id))
                val mr = db.collection("merchants").document(o.str("merchantId"))
                mr.bGet().data?.let { m -> val fk = if (silvK) "silverBalance" else "goldBalance"; mr.bSet(mapOf(fk to jsNum(r3(pf(m[fk]) - oldFine))), SetOptions.merge()) }
            }
            upd["karigarHistory"] = ((o["karigarHistory"] as? List<*>) ?: emptyList<Any>()) + listOf(linkedMapOf("merchantId" to oldMid, "assignedDate" to o["assignedDate"], "changedDate" to now,
                "newMerchantId" to mId, "issuedGrossWt" to jsNum(outGross), "issuedFineWt" to jsNum(oldFine), "issuedPurity" to o.str("issuedPurity"),
                "issuedFromOldGold" to truthy(o["issuedFromOldGold"]), "sourceStockId" to o["sourceStockId"]?.takeIf { truthy(it) }, "sourceStockBarcode" to o.str("sourceStockBarcode")))
            metalIssues = metalIssues.map { x -> if (truthy(x["merchantId"])) x else LinkedHashMap(x).also { it["merchantId"] = oldMid } }
            upd["assignedDate"] = now
            upd["issuedGrossWt"] = 0L; upd["issuedFineWt"] = 0L; upd["issuedPurity"] = "N/A"; upd["sourceStockId"] = null; upd["sourceStockBarcode"] = ""
            upd["issuedFromOldGold"] = false; upd["issuedPurityPending"] = false; upd["issuedEstPurity"] = null
            curFine = 0.0
        }
        upd["merchantId"] = mId
        upd["issuedStones"] = if (!stones.given) mapOf("given" to false) else linkedMapOf("given" to true, "desc" to stones.desc.trim(), "pcs" to stones.pcs.toLong(),
            "wt" to jsNum(stones.wt), "unit" to stones.unit, "wtG" to jsNum(r3(if (stones.unit == "ct") stones.wt * 0.2 else stones.wt)), "date" to now)
        upd["karigarNote"] = note.trim()
        if (give) {
            val pending = fromOld && purity.isEmpty()
            val newGross = r3(prevGross + gross)
            if (prevGross > 0) {
                val nf = r3(curFine + fine)
                upd["issuedFineWt"] = jsNum(nf)
                upd["issuedPurity"] = "${RepairFlow.js(jsFixed(nf / newGross * 100, 2))}%"
            } else {
                upd["issuedFineWt"] = jsNum(fine)
                upd["issuedPurity"] = if (pending) "Pending" else purity
                upd["issuedPurityPending"] = pending
                upd["issuedEstPurity"] = if (fromOld) est?.let { jsNum(it) } else null
                upd["issuedFromOldGold"] = fromOld
                upd["sourceStockId"] = srcItem?.get("id") ?: srcItem?.let { src }
                upd["sourceStockBarcode"] = srcItem?.str("barcode") ?: ""
            }
            upd["issuedGrossWt"] = jsNum(newGross)
            metalIssues = metalIssues + listOf(linkedMapOf("date" to now, "gross" to jsNum(gross), "purity" to if (pending) "Pending" else purity, "fine" to jsNum(fine),
                "est" to est?.let { jsNum(it) }, "merchantId" to mId,
                "source" to if (fromOld) "Purana sona (Old Gold Box)" else if (srcItem != null) "Stock " + srcItem.str("barcode") else "Bahar se"))
            if (srcItem != null && srcRef != null) {
                val left = r3(pf(srcItem["netWt"]) - gross)
                val pfr = if (pf(srcItem["fineWt"]) > 0 && pf(srcItem["netWt"]) > 0) pf(srcItem["fineWt"]) / pf(srcItem["netWt"]) else null
                var net = Math.max(0.0, left)
                val iu = linkedMapOf<String, Any?>("grossWt" to jsNum(Math.max(0.0, r3(pf(srcItem["grossWt"]) - gross))))
                if (pfr != null) iu["fineWt"] = jsNum(r3(net * pfr))
                iu["issueLog"] = ((srcItem["issueLog"] as? List<*>) ?: emptyList<Any>()) + listOf(linkedMapOf("date" to now, "wt" to jsNum(gross), "orderId" to oid, "merchantId" to mId, "note" to "Karigar ko order ke liye diya"))
                if (net <= 0.005) { iu["status"] = "issued_to_karigar"; net = 0.0 }
                iu["netWt"] = jsNum(net); iu["weight"] = jsNum(net)
                srcRef.bSet(iu, SetOptions.merge())
            }
            if (fromOld) {
                val id = newId()
                db.collection("old_gold").document(id).bSet(hashMapOf("id" to id, "type" to "KARIGAR_ISSUE", "metal" to "Gold", "status" to if (pending) "PENDING" else "DONE",
                    "date" to (locks.rec?.let { lockIso(it.target) } ?: now), "sentWt" to jsNum(gross), "purity" to if (pending) "" else purity, "estPurity" to est?.let { jsNum(it) },
                    "orderId" to oid, "merchantId" to mId, "charges" to 0L))
            }
        }
        if (kChange || give) upd["metalIssues"] = metalIssues
        db.collection("orders").document(docId).bSet(upd, SetOptions.merge())
    }

    private fun gram(v: Double) = String.format(java.util.Locale.US, "%.3f g", v)

    // ---------------- Receive ----------------
    fun stdTouch(p: String, rates: Map<String, Any?>) = r2(OrderWriter.purityFactor(p, rates) * 100)
    fun touchOf(i: Map<String, Any?>, rates: Map<String, Any?>): Double = pf(i["karigarTouch"]).takeIf { it > 0 } ?: stdTouch(i.str("purity"), rates)

    /** orderItemMaking */
    fun making(i: Map<String, Any?>, fNet: Double, goldVal: Double): Double {
        val v = pf(i["makingVal"])
        if (v > 0) return if (i["makingType"] == "per_gram") fNet * v else goldVal * v / 100
        val tot = pf(i["makingTotal"])
        val estNet = pf(i["netWt"]).takeIf { it != 0.0 } ?: Math.max(0.0, pf(i["grossWt"]) - pf(i["stoneWt"]))
        if (tot > 0 && estNet > 0) return tot / estNet * fNet
        return if (tot > 0) tot else 0.0
    }

    class Line(val gross: Double, val stone: Double, val touchRaw: String, val ghatVal: Double, val ghatMode: String) {
        val touch get() = touchRaw.trim().toDoubleOrNull() ?: 0.0
    }
    class Settle(val fix: Boolean, val bhav: Double, val cash: Double, val upi: Double)

    class Calc(val base: Double, val gst: Double, val grand: Double, val customNet: Double, val fineForDiff: Double, val ghat: Double, val issuedFine: Double, val usedStone: Double) {
        val diff get() = fineForDiff - issuedFine
    }

    /** calcReceiveTotals */
    fun calc(o: Doc, lines: List<Line>, lessStone: Boolean, other: Double, gstOn: Boolean, pendPurity: Double, rates: Map<String, Any?>): Calc {
        val items = o.list("orderItems")
        var base = 0.0; var cNet = 0.0; var fine = 0.0; var used = 0.0; var ghat = 0.0
        items.forEachIndexed { idx, it ->
            val l = lines[idx]; val cust = isCustom(it)
            if (cust) used += l.stone
            val fNet = if (lessStone || !cust) Math.max(0.0, l.gross - l.stone) else l.gross
            var touch = 0.0
            if (cust) { touch = if (l.touch > 0) l.touch else stdTouch(it.str("purity"), rates); cNet += fNet; fine += fNet * touch / 100 }
            val gv = fNet * pf(it["rate"])
            val mk = making(it, fNet, gv)
            if (cust) ghat += if (l.ghatMode == "gm") l.ghatVal else Math.max(0.0, l.gross - l.stone) * l.ghatVal / 100
            base += gv + mk
        }
        fine += ghat
        val issued = if (truthy(o["issuedPurityPending"])) pf(o["issuedGrossWt"]) * pendPurity / 100 else anyNum(o["issuedFineWt"])
        base += other
        val gst = if (gstOn) Math.round(base * OrderWriter.orderGstFrac(o, true) * 0.03).toDouble() else 0.0
        return Calc(base, gst, base + gst, cNet, fine, ghat, issued, used)
    }

    private suspend fun nextBarcode(prefix: String): String {
        var mx = 0
        db.collection("inventory").bGet().documents.forEach { d ->
            val bc = d.getString("barcode") ?: (d.get("barcode")?.toString() ?: return@forEach)
            if (!bc.startsWith(prefix)) return@forEach
            Regex("^\\d+").find(bc.substring(prefix.length))?.let { m -> val n = m.value.toIntOrNull() ?: 0; if (n > mx) mx = n }
        }
        return prefix + (mx + 1).toString().padStart(3, '0')
    }

    /** confirmReceiveOrder + rKgSave (bina "sona diya") */
    suspend fun receive(
        o: Doc, lines: List<Line>, lessStone: Boolean, pcsUsed: Int?, other: Double, gstOn: Boolean,
        pendPurity: Double, settle: Settle, rates: Map<String, Any?>, locks: Locks,
    ) = pakka { receive0(o, lines, lessStone, pcsUsed, other, gstOn, pendPurity, settle, rates, locks) } // v116
    private suspend fun receive0(
        o: Doc, lines: List<Line>, lessStone: Boolean, pcsUsed: Int?, other: Double, gstOn: Boolean,
        pendPurity: Double, settle: Settle, rates: Map<String, Any?>, locks: Locks,
    ) {
        orderStillIn(o, o.str("status")); if (o.str("status") in setOf("completed", "ready", "billed", "delivered", "cancelled")) throw IllegalStateException("Is order ka maal pehle hi aa chuka hai")
        val docId = o.str("_docId"); val oid = o["id"] ?: docId
        val ordRef = db.collection("orders").document(docId)
        val items0 = o.list("orderItems")
        items0.forEachIndexed { i, it -> if (isCustom(it)) { val t = lines[i].touch; if (lines[i].touchRaw.isNotBlank() && !(t > 0 && t <= 100)) throw IllegalStateException("${it.str("category")}: Touch % 0 se 100 ke beech likho") } }
        items0.forEachIndexed { i, it -> if (lines[i].gross <= 0) throw IllegalStateException("${it.str("category")} ka sahi Gross wazan bharein") }
        if (settle.fix && settle.bhav <= 0 && o["merchantId"] != null) throw IllegalStateException("Fix chuna hai - bhav likho")
        var issuedFine = anyNum(o["issuedFineWt"])
        // fillIssuedPurity
        if (truthy(o["issuedPurityPending"])) {
            if (!(pendPurity > 0 && pendPurity <= 100)) throw IllegalStateException("Purity % sahi bharein (jaise 75)")
            issuedFine = r3(pf(o["issuedGrossWt"]) * pendPurity / 100)
            ordRef.bSet(mapOf("issuedPurity" to jsStr(pendPurity) + "%", "issuedFineWt" to jsNum(issuedFine), "issuedPurityPending" to false), SetOptions.merge())
            try {
                db.collection("old_gold").bGet().documents.firstOrNull { d -> d.getString("type") == "KARIGAR_ISSUE" && d.get("orderId")?.toString() == oid.toString() }
                    ?.reference?.bSet(mapOf("purity" to jsStr(pendPurity) + "%", "status" to "DONE"), SetOptions.merge())
            } catch (_: Exception) {}
        }
        val items = items0.map { LinkedHashMap(it) }
        val silv = isSilverOrder(o)
        val hasNew = items.any { isCustom(it) }
        val bc = if (hasNew) nextBarcode(if (silv) "SIL-ORD" else "ORD-MTM") else ""
        val now = Instant.now().toString()
        var tG = 0.0; var tN = 0.0; var tF = 0.0; var base = 0.0; var kNet = 0.0; var kFine = 0.0
        val allBc = ArrayList<String>()
        for ((idx, item) in items.withIndex()) {
            val l = lines[idx]; val cust = isCustom(item)
            var fStone = l.stone
            val touch = if (cust) (if (l.touch > 0) l.touch else stdTouch(item.str("purity"), rates)) else 0.0
            val ghatBase = Math.max(0.0, l.gross - l.stone)
            item["stoneNotLessWt"] = 0L
            if (cust && !lessStone && fStone > 0) { item["stoneNotLessWt"] = jsNum(fStone); fStone = 0.0 }
            val fNet = Math.max(0.0, l.gross - fStone)
            val gv = fNet * pf(item["rate"])
            val mk = making(item, fNet, gv)
            item["finalGross"] = jsNum(l.gross); item["finalStone"] = jsNum(fStone); item["finalNet"] = jsNum(fNet); item["finalMaking"] = jsNum(mk)
            if (cust) {
                item["ghatVal"] = jsNum(l.ghatVal); item["ghatMode"] = l.ghatMode
                item["ghatWt"] = jsNum(r3(if (l.ghatMode == "gm") l.ghatVal else ghatBase * l.ghatVal / 100))
                item["karigarTouch"] = jsNum(r2(touch))
            }
            tG += l.gross; tN += fNet; tF += fNet * OrderWriter.purityFactor(item.str("purity"), rates); base += gv + mk
            if (cust) {
                kNet += fNet; kFine += fNet * touch / 100
                item["barcode"] = bc; allBc.add(bc)
                val iid = newId()
                db.collection("inventory").document(iid).bSet(hashMapOf("id" to iid, "barcode" to bc, "category" to item["category"], "name" to "Custom: ${item.str("description")}",
                    "purity" to item["purity"], "metal" to if (silv) "Silver" else "Gold", "grossWt" to jsNum(l.gross), "stoneWt" to jsNum(fStone), "netWt" to jsNum(fNet),
                    "weight" to jsNum(l.gross), "pieces" to 1L, "status" to "stock", "source" to "order_$oid", "addedDate" to Instant.now().toString()))
            } else if (truthy(item["barcode"])) allBc.add(item.str("barcode"))
        }
        val wastage = items.sumOf { if (isCustom(it)) pf(it["ghatWt"]) else 0.0 }
        val metalDiff = (kFine + wastage) - issuedFine
        base += other
        val gst = if (gstOn) Math.round(base * OrderWriter.orderGstFrac(o, true) * 0.03).toDouble() else 0.0
        val grand = base + gst
        val upd = linkedMapOf<String, Any?>(
            "status" to "completed", "readyDate" to now, "barcode" to allBc.distinct().joinToString(", "),
            "finalGross" to jsNum(tG), "finalNet" to jsNum(tN), "finalFineWt" to jsNum(tF), "wastageVal" to jsNum(r3(wastage)), "wastageMode" to "gm",
            "gstAmount" to jsNum(gst), "otherCharge" to jsNum(other), "baseAmount" to jsNum(base), "grandTotal" to jsNum(grand),
            "orderItems" to items, "stoneLess" to lessStone,
        )
        if (o.map("issuedStones")?.get("given") == true) upd["stonePcsUsed"] = pcsUsed?.toLong()
        ordRef.bSet(upd, SetOptions.merge())

        val mId = o["merchantId"]
        if (mId != null && truthy(mId) && hasNew) {
            val mRef = db.collection("merchants").document(mId.toString())
            val recvFine = r3(kFine + wastage)
            val issueFine = issuedFine
            val ms = mRef.bGet()
            if (ms.exists()) {
                val m = HashMap<String, Any?>(ms.data ?: emptyMap())
                val fk = if (silv) "silverBalance" else "goldBalance"
                if (metalDiff != 0.0) m[fk] = jsNum(pf(m[fk]) + metalDiff)
                // rKgSave
                val mName = m.str("name").ifEmpty { "Karigar" }
                val metal = if (silv) "Silver" else "Gold"
                val ref = "Ord #${o.str("invoiceNo").ifEmpty { oid.toString() }}"
                val recDate = locks.rec?.let { lockIso(it.target) } ?: now
                val cfDate = locks.cash?.let { lockIso(it.target) } ?: now
                var fixInfo: Map<String, Any?>? = null
                if (settle.fix && settle.bhav > 0 && Math.abs(metalDiff) > 0.0005) {
                    val amt = Math.round(metalDiff * settle.bhav).toDouble()
                    val pid = newId()
                    db.collection("purchases").document(pid).bSet(hashMapOf("id" to pid, "purchaseNo" to nextPurchaseNo(), "merchantId" to mId, "date" to recDate, "type" to "Rate Cut (Settlement)",
                        "category" to "Jobwork Fix ($ref) @₹${jsStr(settle.bhav)}", "metal" to metal, "totalFineWeight" to jsNum(-r3(metalDiff)), "totalNetWeight" to 0L, "purity" to "",
                        "paidAmount" to 0L, "dueAmount" to 0L, "totalAmount" to jsNum(amt), "rate" to jsNum(settle.bhav), "orderId" to oid, "jobworkSide" to "fix"))
                    m[fk] = jsNum(pf(m[fk]) - metalDiff)
                    m["balance"] = jsNum(pf(m["balance"]) + amt)
                    fixInfo = mapOf("bhav" to jsNum(settle.bhav), "fine" to jsNum(r3(metalDiff)), "amount" to jsNum(amt))
                }
                for ((amt, mode) in listOf(settle.cash to "Cash", settle.upi to "UPI")) {
                    if (amt <= 0) continue
                    val mp = newId()
                    db.collection("merchant_payments").document(mp).bSet(hashMapOf("id" to mp, "merchantId" to mId, "merchantName" to mName, "purchaseId" to "", "amount" to jsNum(amt), "cash" to jsNum(amt),
                        "gold" to 0L, "metal" to metal, "goldType" to "unfixed", "rate" to 0L, "paymentType" to "OUT", "date" to recDate, "mode" to mode, "orderId" to oid, "note" to "Karigar payment ($ref)"))
                    val cf = newId()
                    db.collection("cashflow").document(cf).bSet(hashMapOf("id" to cf, "date" to cfDate, "type" to "OUT", "mode" to mode, "merchantId" to mId, "merchantName" to mName, "partyName" to mName,
                        "category" to "Merchant Settlement", "amount" to jsNum(amt), "note" to "Karigar payment - $mName ($ref)"))
                    m["balance"] = jsNum(pf(m["balance"]) - amt)
                }
                mRef.bSet(m, SetOptions.merge())
                val d = r3(metalDiff)
                val fixAmt = if (settle.fix) Math.round(d * settle.bhav).toDouble() else 0.0
                val goldAfter = r3(if (!settle.fix) d else 0.0)
                val rsAfter = Math.round(fixAmt - (settle.cash + settle.upi)).toDouble()
                val oUpd = linkedMapOf<String, Any?>("karigarSettle" to linkedMapOf("mode" to if (settle.fix) "fix" else "unfix", "cash" to jsNum(settle.cash), "upi" to jsNum(settle.upi),
                    "goldFine" to 0L, "goldType" to "unfixed", "goldRate" to 0L, "goldAfter" to jsNum(goldAfter), "rsAfter" to jsNum(rsAfter), "date" to now))
                if (fixInfo != null) oUpd["karigarFix"] = fixInfo
                try { ordRef.bSet(oUpd, SetOptions.merge()) } catch (_: Exception) {}
            }
            val ad = o["assignedDate"]?.let { Fmt.parse(it) }?.toLocalDate()?.let { " ${it.dayOfMonth}/${it.monthValue}/${it.year}" } ?: ""
            if (issueFine > 0) {
                val pid = newId()
                db.collection("purchases").document(pid).bSet(hashMapOf("id" to pid, "purchaseNo" to nextPurchaseNo(), "merchantId" to mId, "date" to (locks.rec?.let { lockIso(it.target) } ?: now), "type" to "Unfixed",
                    "category" to "Jobwork Liability (Ord #$oid) - ${if (silv) "Chandi" else "Sona"} Diya$ad", "metal" to if (silv) "Silver" else "Gold",
                    "totalFineWeight" to jsNum(-issueFine), "totalNetWeight" to jsNum(pf(o["issuedGrossWt"])), "purity" to (if (truthy(o["issuedPurityPending"])) jsStr(pendPurity) + "%" else o.str("issuedPurity")),
                    "paidAmount" to 0L, "dueAmount" to 0L, "totalAmount" to 0L, "orderId" to oid, "jobworkSide" to "issue"))
            }
            if (recvFine > 0) {
                val pid = newId()
                db.collection("purchases").document(pid).bSet(hashMapOf("id" to pid, "purchaseNo" to nextPurchaseNo(), "merchantId" to mId, "date" to (locks.rec?.let { lockIso(it.target) } ?: now), "type" to "Unfixed",
                    "category" to "Jobwork Liability (Ord #$oid) - Maal Aaya", "metal" to if (silv) "Silver" else "Gold",
                    "totalFineWeight" to jsNum(recvFine), "totalNetWeight" to jsNum(r3(kNet)), "purity" to ledgerPurity(items, wastage, rates),
                    "paidAmount" to 0L, "dueAmount" to 0L, "totalAmount" to 0L, "orderId" to oid, "jobworkSide" to "receive"))
            }
        }
    }


    /** rcvLedgerPurityTxt */
    fun ledgerPurity(items: List<Map<String, Any?>>, wastage: Double, rates: Map<String, Any?>): String {
        val ts = items.filter { isCustom(it) && pf(it["karigarTouch"]) > 0 && Math.abs(pf(it["karigarTouch"]) - stdTouch(it.str("purity"), rates)) > 0.001 }
            .map { pf(it["karigarTouch"]) }.distinct()
        val g = if (wastage != 0.0) "Ghaat ${jsStr(r3(wastage))}g" else ""
        if (ts.isNotEmpty()) return "Touch ${ts.joinToString("/") { jsStr(it) }}%" + if (g.isNotEmpty()) " + $g" else ""
        return if (g.isNotEmpty()) "Fine + $g" else ""
    }

    private suspend fun nextPurchaseNo(): Long {
        var mx = 0L
        db.collection("purchases").bGet().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > mx) mx = n }
        return mx + 1
    }
}
