package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * orders.html hubahu:
 *  - Order badlo: njEditBlockReason / njCanEditOldGold / editOrderItemRow / njOrderSummary / njDiff / njMetalChanged / saveOrderEdit
 *  - Order notes: voSaveNote / voDelNote (shopNotes, sirf dukaan ke liye)
 *  - Order delete: deleteOrderDirectly (karigar ka sona khaate me naam, purana maal Box se, stock wapas, aaya maal naye tag se)
 */
object OrderEdit {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun oid(o: Map<String, Any?>) = (o["_docId"] ?: o["id"])?.toString() ?: ""

    fun blockReason(o: Map<String, Any?>?): String? {
        if (o == null) return "Order nahi mila"
        val st = o["status"]?.toString() ?: ""
        if (o["isDeleted"] == true || st == "deleted") return "Delete hua order edit nahi hota."
        if (st == "cancelled") return "Cancel hua order edit nahi hota."
        if (st == "billed" || st == "delivered") return "Is order ka bill ban chuka hai, ab edit nahi hoga."
        if (st == "completed" || st == "ready") return "Maal aa chuka hai (Ready). Ab item / rakam ka badlav \"Bill banao aur do\" karte waqt hoga."
        return null
    }

    /** Purana sona sirf usi din badle jis din order bana, aur din lock na ho */
    suspend fun canEditOldGold(o: Map<String, Any?>): Boolean {
        val today = LocalDate.now()
        val od = Fmt.parse(o["orderDate"])?.atZone(ZoneId.systemDefault())?.toLocalDate()
        if (od != today) return false
        return try { OfficeWriter.recordLock(today) == null } catch (_: Exception) { true }
    }

    fun withKarigar(o: Map<String, Any?>) = o["status"] in setOf("in_progress", "with_karigar") || pf(o["issuedGrossWt"]) > 0

    /** Purane order ke item jinme gstOn nahi: order ka GST tha to on */
    fun loadItems(o: Map<String, Any?>): List<LinkedHashMap<String, Any?>> {
        val oldOn = pf(o["gstAmount"]) > 0
        return o.list("orderItems").map { LinkedHashMap(it).also { m -> if (m["gstOn"] == null) m["gstOn"] = oldOn } }
    }

    /** editOrderItemRow: making ka pehle ka Final Amount badla tha to ₹/g me (rakam wahi rahe) */
    fun makingOf(i: Map<String, Any?>): Pair<String, Double> {
        var t = i["makingType"]?.toString()?.ifEmpty { null } ?: "pct"; var v = pf(i["makingVal"])
        val net = pf(i["netWt"]); val rate = pf(i["rate"])
        val calc = if (t == "pct") net * rate * v / 100 else net * v
        if (net > 0 && Math.abs(calc - pf(i["makingTotal"])) >= 1) { t = "per_gram"; v = jsFixed(pf(i["makingTotal"]) / net, 2) }
        return t to v
    }

    // ---------------- history ke liye saar (njOrderSummary) ----------------
    private fun f3(v: Any?) = BigDecimal(pf(v)).setScale(3, RoundingMode.HALF_UP).toPlainString()
    private fun grp(n: Long): String {
        val s = Math.abs(n).toString()
        val out = if (s.length <= 3) s else { val head = s.dropLast(3); head.reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3) }
        return (if (n < 0) "-" else "") + out
    }
    private fun rs(v: Any?) = "₹" + grp(Math.floor(pf(v) + 0.5).toLong())
    private fun S(v: Any?): String = when (v) { null -> "undefined"; is Number -> QuickDay.js(v.toDouble()); else -> v.toString() }
    private fun tr(v: Any?) = v != null && v != "" && v != false && !(v is Number && v.toDouble() == 0.0)
    private fun dIN(v: Any?): String = Fmt.parse(v)?.atZone(ZoneId.systemDefault())?.toLocalDate()?.let { "${it.dayOfMonth}/${it.monthValue}/${it.year}" } ?: ""

    fun summary(o: Map<String, Any?>, custs: List<Doc>): LinkedHashMap<String, Any> {
        val c = custs.firstOrNull { it.str("id") == (o["customerId"]?.toString() ?: "") }
        return linkedMapOf(
            "Customer" to (c?.str("name") ?: (o["customerId"]?.toString() ?: "")),
            "Delivery date" to (if (tr(o["dueDate"])) dIN(o["dueDate"]) else ""),
            "Item" to o.list("orderItems").map { i ->
                "${S(i["category"])}${if (tr(i["description"])) " (" + S(i["description"]) + ")" else ""} ${if (tr(i["purity"])) S(i["purity"]) else ""} ${f3(i["netWt"])}g @₹${S(i["rate"])}/g, making ${rs(i["makingTotal"])}" +
                    (if (tr(i["size"])) ", size " + S(i["size"]) else "") + (if (pf(i["stoneWt"]) > 0) ", stone " + f3(i["stoneWt"]) + "g" else "") + (if (tr(i["stoneAmt"])) " " + rs(i["stoneAmt"]) else "")
            },
            "Purana maal" to o.list("oldGoldItems").map { i -> "${if (tr(i["description"])) S(i["description"]) else "Old Gold"} ${f3(i["netWt"])}g @${S(i["purity"])} = ${rs(i["value"])}" },
            "GST" to rs(o["gstAmount"]),
            "Round off" to rs(o["roundOff"]),
            "Final Amount" to rs(pf(o["grandTotal"]) - pf(o["oldGoldValue"])),
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun diff(a: Map<String, Any>, b: Map<String, Any>): List<String> {
        val out = ArrayList<String>()
        a.keys.forEach { k ->
            val x = a[k]; val y = b[k]
            if (x is List<*>) {
                val left = (x as List<String>).toMutableList(); val right = (y as List<String>).toMutableList()
                y.forEach { e -> val jx = left.indexOf(e); if (jx >= 0) { left.removeAt(jx); right.removeAt(right.indexOf(e)) } }
                left.forEach { out.add("$k hataya/badla: $it") }
                right.forEach { out.add("$k joda/naya: $it") }
            } else if (x.toString() != y.toString()) out.add("$k: ${x.toString().ifEmpty { "-" }} → ${y.toString().ifEmpty { "-" }}")
        }
        return out
    }

    fun metalChanged(a: List<Map<String, Any?>>, b: List<Map<String, Any?>>): Boolean {
        fun key(arr: List<Map<String, Any?>>) = arr.filter { it["fromStock"] != true && !tr(it["stockId"]) }.map { "${S(it["purity"])}|${f3(it["netWt"])}" }.sorted().joinToString(";")
        return key(a) != key(b)
    }

    /** saveOrderEdit. Lautata hai badlav ki list (khaali = kuch nahi badla, kuch save nahi hua) */
    suspend fun save(docId: String, custId: String, dueDay: LocalDate, itemsIn: List<Map<String, Any?>>, ogsIn: List<Map<String, Any?>>,
                     mkAdj: Double, roundOff: Double, ogEditable: Boolean, rates: Map<String, Any?>, custs: List<Doc>,
                     photos: Map<String, String> = emptyMap()): List<String> = pakka { save0(docId, custId, dueDay, itemsIn, ogsIn, mkAdj, roundOff, ogEditable, rates, custs, photos) } // v116
    private suspend fun save0(docId: String, custId: String, dueDay: LocalDate, itemsIn: List<Map<String, Any?>>, ogsIn: List<Map<String, Any?>>,
                     mkAdj: Double, roundOff: Double, ogEditable: Boolean, rates: Map<String, Any?>, custs: List<Doc>,
                     photos: Map<String, String>): List<String> {
        if (itemsIn.isEmpty()) throw IllegalStateException("Kam se kam ek item rakhein")
        val ref = db.collection("orders").document(docId)
        val o = LinkedHashMap(ref.bGet().data ?: throw IllegalStateException("Order nahi mila"))
        if (!truthy(o["id"])) o["id"] = docId
        blockReason(o)?.let { throw IllegalStateException("🔒 $it") }
        val items = itemsIn.map { LinkedHashMap(it) }
        // v154: item ki photo badli / hati (summary me nahi aati, isliye alag ginti)
        val phBefore = o.list("orderItems").map { S(it["photoId"]) + "|" + S(it["photoThumb"]).length }.sorted()
        val newPh = OrderItemPhoto.attach(S(o["id"]), items, photos, dueDay.toString())
        val phChanged = phBefore != items.map { S(it["photoId"]) + "|" + S(it["photoThumb"]).length }.sorted()
        if (mkAdj != 0.0) {
            items[0]["makingTotal"] = j(pf(items[0]["makingTotal"]) + mkAdj)
            items[0]["baseTotal"] = j(anyNum(items[0]["baseTotal"]) + mkAdj)
            if (items[0]["fromStock"] == true) items[0]["finalMaking"] = items[0]["makingTotal"]
        }
        // orderTotalsFromItems(items, false, roundOff)
        var tG = 0.0; var tS = 0.0; var tN = 0.0; var tF = 0.0; var tMk = 0.0; var tB = 0.0
        items.forEach { i -> tG += pf(i["grossWt"]); tS += pf(i["stoneWt"]); tN += pf(i["netWt"]); tF += pf(i["netWt"]) * OrderWriter.purityFactor(i["purity"]?.toString() ?: "", rates); tMk += pf(i["makingTotal"]); tB += pf(i["baseTotal"]) }
        val stoneSum = items.sumOf { pf(it["stoneAmt"]) }
        tB += stoneSum
        val gstBase = items.sumOf { if (OrderWriter.itemGstOn(it, false)) pf(it["baseTotal"]) + pf(it["stoneAmt"]) else 0.0 }
        val gst = Math.floor(gstBase * 0.03 + 0.5)
        val grand = tB + gst + roundOff

        val before = summary(o, custs)
        o["customerId"] = custId
        o["dueDate"] = dueDay.toString() + "T00:00:00.000Z"
        o["orderItems"] = items
        o["category"] = items.joinToString(", ") { S(it["category"]) }
        o["description"] = items.joinToString(" | ") { S(it["description"]) }
        o["purity"] = if (items.size == 1) items[0]["purity"] else "Mixed"
        o["grossWt"] = j(tG); o["stoneWt"] = j(tS); o["netWt"] = j(tN); o["fineWt"] = j(tF); o["makingCharge"] = j(tMk); o["baseAmount"] = j(tB); o["otherCharge"] = j(stoneSum)
        o["gstAmount"] = j(gst); o["estAmount"] = j(grand); o["grandTotal"] = j(grand)
        o["roundOff"] = j(roundOff)
        val sv = items.count { if (truthy(it["metal"])) it["metal"] == "Silver" else OrderWriter.isSilverPurity(it["purity"]?.toString() ?: "") }
        o["metal"] = if (sv == items.size) "Silver" else if (sv > 0) "Mix" else "Gold"
        if (ogEditable) {
            val ogs = ogsIn.map { LinkedHashMap(it) }
            o["oldGoldItems"] = ogs
            val f = OrderWriter.ogFields(ogs)
            o.putAll(f)
            o["oldGoldAtOrder"] = linkedMapOf("value" to j(ogs.sumOf { pf(it["value"]) }), "net" to f["oldGoldNet"], "gross" to f["oldGoldGross"], "stone" to f["oldGoldStone"],
                "purity" to if (ogs.any { it["metal"] != "Silver" }) f["oldGoldPurity"] else "", "silverNet" to f["oldSilverNet"])
        }
        val changes = diff(before, summary(o, custs)).let { if (phChanged) it + "Item ki photo badli" else it }
        if (changes.isEmpty()) return changes
        val needDesign = newPh != null && OrderItemPhoto.needsDesign(o)
        val now = Instant.now().toString()
        o["editHistory"] = o.list("editHistory") + listOf(linkedMapOf("date" to now, "by" to "Owner", "changes" to changes))
        o["lastEditedAt"] = now
        o.remove("_docId")
        ref.bSet(o, SetOptions.merge())
        if (needDesign) OrderItemPhoto.designFrom(S(o["id"]), newPh!!)
        return changes
    }

    // ---------------- Notes ----------------
    fun notesOf(o: Map<String, Any?>) = o.list("shopNotes")

    suspend fun addNote(o: Map<String, Any?>, text: String) = pakka { addNote0(o, text) } // v116
    private suspend fun addNote0(o: Map<String, Any?>, text: String) {
        val t = text.trim()
        if (t.isEmpty()) throw IllegalStateException("Pehle note likho")
        val ref = db.collection("orders").document(oid(o))
        val fresh = ref.bGet().data ?: o
        val notes = notesOf(fresh) + listOf(linkedMapOf<String, Any?>("id" to "n" + System.currentTimeMillis(), "at" to Instant.now().toString(), "text" to t.take(500)))
        ref.bSet(mapOf("id" to (o["id"] ?: oid(o)), "shopNotes" to notes), SetOptions.merge())
    }

    suspend fun delNote(o: Map<String, Any?>, id: String) = pakka { delNote0(o, id) } // v116
    private suspend fun delNote0(o: Map<String, Any?>, id: String) {
        val ref = db.collection("orders").document(oid(o))
        val fresh = ref.bGet().data ?: o
        ref.bSet(mapOf("id" to (o["id"] ?: oid(o)), "shopNotes" to notesOf(fresh).filter { it["id"]?.toString() != id }), SetOptions.merge())
    }

    // ---------------- Delete (deleteOrderDirectly) ----------------
    class DelPlan(val withK: Boolean, val kName: String, val issuedG: Double, val needPurity: Boolean, val estPurity: String,
                  val ogRemove: Boolean, val message: String, val recv: List<Doc>)

    fun canDelete(o: Map<String, Any?>) = !(o["status"] in setOf("cancelled", "deleted", "billed", "delivered") || o["isDeleted"] == true)

    suspend fun plan(o: Map<String, Any?>, rates: Map<String, Any?>): DelPlan {
        val withK = o["status"] in setOf("in_progress", "with_karigar") && truthy(o["merchantId"]) && pf(o["issuedGrossWt"]) > 0 && !truthy(o["karigarCancelSettle"])
        var kName = "Karigar"; var kMsg = ""
        if (withK) {
            kName = try { db.collection("merchants").document(o["merchantId"].toString()).bGet().getString("name") ?: "Karigar" } catch (_: Exception) { "Karigar" }
            kMsg = "\n\n⚠️ CHETAWANI: Is order me $kName (karigar) ko ${f3(o["issuedGrossWt"])} g sona diya hua hai.\n- Ye sona stock / Old Gold Box me WAPAS NAHI aayega.\n- Karigar ke khaate me NAAM (karigar se lena) likha rahega.\n- Sona wapas lena ho to Delete ki jagah \"Cancel\" use karo."
        }
        val ogG = pf(o["oldGoldNet"]); val ogS = pf(o["oldSilverNet"])
        var ogMsg = ""; var ogRemove = false
        if (pf(o["oldGoldValue"]) > 0 || ogG > 0 || ogS > 0) {
            val ogTxt = listOf(if (ogG > 0 || ogS == 0.0) "${f3(ogG)} g sona" else "", if (ogS > 0) "${f3(ogS)} g chandi" else "").filter { it.isNotEmpty() }.joinToString(", ")
            var sentOn = ""
            try {
                if (truthy(o["issuedFromOldGold"])) {
                    val recs = db.collection("old_gold").bGet().documents.mapNotNull { it.data }
                    if (recs.any { it["type"] == "KARIGAR_ISSUE" && it["orderId"]?.toString() == o["id"]?.toString() && pf(it["sentWt"]) > 0.0005 }) sentOn = "is order ke liye Box ka sona karigar ko ja chuka hai"
                }
                if (sentOn.isEmpty() && ogG > 0.0005 && !KarigarWriter.ogIsSilver(o["oldGoldPurity"], rates)) {
                    val sales = db.collection("sales").bGet().documents.mapNotNull { it.data }
                    val ords = db.collection("orders").bGet().documents.mapNotNull { it.data }
                    val og = db.collection("old_gold").bGet().documents.mapNotNull { it.data }
                    val avail = KarigarWriter.oldGoldBox(sales, ords, og, rates)
                    if (ogG > avail + 0.0005) sentOn = "Box me abhi sirf ${f3(avail)} g bacha hai (pighal gaya / aage ja chuka)"
                }
            } catch (_: Exception) { sentOn = "Box ka hisaab nahi padh paaye" }
            if (sentOn.isNotEmpty()) ogMsg = "\n\n⚠️ Purana maal ($ogTxt) Old Gold Box se NAHI hatega: $sentOn. Customer ko wapas diya to hisaab haath se theek kar lena."
            else { ogRemove = true; ogMsg = "\n- Purana maal ($ogTxt) Old Gold Box se hat jayega (customer ko wapas)." }
        }
        val recv = try {
            val inv = db.collection("inventory").whereEqualTo("source", "order_${o["id"]}").bGet().documents.map { d -> HashMap<String, Any?>(d.data ?: emptyMap()).also { it["_docId"] = d.id } }
            inv.filter { it["status"] == "stock" }
        } catch (_: Exception) { emptyList() }
        val msg = "Ye order DELETE karna hai?\n\n- Judi stock item Main Stock me wapas jayegi.\n- Order 'Deleted' tab me chala jayega." + ogMsg + kMsg
        return DelPlan(withK, kName, pf(o["issuedGrossWt"]), withK && truthy(o["issuedPurityPending"]), o["issuedEstPurity"]?.toString() ?: "", ogRemove, msg, recv)
    }

    /** Lautata hai chetawani (jaise purity na likhne par khaate me entry nahi gayi), ya null */
    suspend fun delete(o0: Map<String, Any?>, p: DelPlan, kPct: Double): String? = pakka { delete0(o0, p, kPct) } // v116
    private suspend fun delete0(o0: Map<String, Any?>, p: DelPlan, kPct: Double): String? {
        val o = LinkedHashMap(o0)
        val id = oid(o)
        var warn: String? = null
        val silver = KarigarWriter.isSilverOrder(o)
        val now = Instant.now().toString()
        if (p.withK) {
            if (p.needPurity && kPct > 0 && kPct <= 100) {
                o["issuedPurity"] = RepairFlow.js(kPct) + "%"; o["issuedPurityPending"] = false
                o["issuedFineWt"] = j(jsFixed(pf(o["issuedGrossWt"]) * kPct / 100, 3))
            }
            val fine = pf(o["issuedFineWt"])
            if (fine > 0.0005) {
                val rec = try { OfficeWriter.recordLock(LocalDate.now()) } catch (_: Exception) { null }
                val pid = newId()
                var pno = 0L
                db.collection("purchases").bGet().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > pno) pno = n }
                db.collection("purchases").document(pid).bSet(linkedMapOf("merchantId" to o["merchantId"],
                    "date" to (rec?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: now), "type" to "Unfixed",
                    "category" to "Jobwork Liability (Ord #${S(o["id"])}) - Order Delete, ${if (silver) "chandi" else "sona"} karigar ke paas", "metal" to if (silver) "Silver" else "Gold",
                    "totalFineWeight" to j(-fine), "totalNetWeight" to j(pf(o["issuedGrossWt"])), "purity" to (o["issuedPurity"] ?: ""), "paidAmount" to 0L, "dueAmount" to 0L,
                    "totalAmount" to 0L, "orderId" to o["id"], "jobworkSide" to "delete", "purchaseNo" to pno + 1, "id" to pid))
                val mr = db.collection("merchants").document(o["merchantId"].toString())
                mr.bGet().data?.let { m -> val fk = if (silver) "silverBalance" else "goldBalance"; mr.bSet(mapOf(fk to j(jsFixed(pf(m[fk]) - fine, 3))), SetOptions.merge()) }
                o["karigarCancelSettle"] = linkedMapOf("mode" to "delete-keep", "returnedWt" to 0L, "keptWt" to j(pf(o["issuedGrossWt"])), "keptFine" to j(fine), "date" to now)
            } else warn = "Purity nahi likhi, isliye ${p.kName} ke khaate me is sone ki entry NAHI gayi. Khaate me haath se entry kar dena."
        }
        o["status"] = "deleted"; o["isDeleted"] = true; o["deletedAt"] = now
        if (p.ogRemove) {
            val keep = linkedMapOf<String, Any?>("items" to (o["oldGoldItems"] ?: emptyList<Any>()), "atOrder" to o["oldGoldAtOrder"], "date" to now)
            val empty = OrderWriter.ogFields(emptyList())
            empty.keys.forEach { k -> keep[k] = o[k] }
            o["deletedOldGold"] = keep
            o.putAll(empty)
            o["oldGoldItems"] = emptyList<Any>(); o["oldGoldAtOrder"] = null
        }
        o.remove("_docId")
        db.collection("orders").document(id).bSet(o, SetOptions.merge())
        CancelWriter.releaseReserved(o0 as Doc)
        return warn
    }
}
