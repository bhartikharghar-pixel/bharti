package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** sales.html openCancelModal / confirmCancelSale / revertOrderBill / oldGoldBoxRaw hubahu: bill cancel */
object SaleCancel {
    private val db get() = Repo.db

    fun ordIds(s: Doc): List<String> =
        (listOf(s["orderId"]) + ((s["orderIds"] as? List<*>) ?: emptyList<Any?>()))
            .filter { it != null && it.toString() != "" }.map { QuickDay.js(it) }.distinct()

    fun isOrdBill(s: Doc) = ordIds(s).isNotEmpty()

    /** openCancelModal: refund pehle se mila hua paisa, order bill me 0 */
    fun defaultRefund(s: Doc): Double = if (isOrdBill(s)) 0.0 else Math.max(0.0, s.num("paidAmount"))

    /** checkIsSilver(purity, metal) */
    fun silver(purity: Any?, metal: Any?, rates: Map<*, *>?): Boolean {
        val m = (metal?.toString() ?: "").lowercase()
        if (m == "silver") return true
        if (m == "gold") return false
        val p = (purity?.toString() ?: "").uppercase()
        if (p.isEmpty()) return false
        if (p.contains("SIL") || p.contains("92.5") || p.contains("99.9")) return true
        val cs = (rates?.get("customSilverPurities") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
        val cg = (rates?.get("customPurities") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
        if (cs.any { (it["name"]?.toString() ?: "").uppercase() == p }) return true
        if (p.endsWith("%")) {
            val pct = p.removeSuffix("%").trim().toDoubleOrNull() ?: return false
            val inS = cs.any { anyNum(it["pct"]) == pct }; val inG = cg.any { anyNum(it["pct"]) == pct }
            if (inS && !inG) return true
        }
        return false
    }

    /** Purana sona galaane ja chuka ho to chetawani (null = theek) */
    suspend fun meltWarning(s: Doc, rates: Map<*, *>?): String? {
        if (isOrdBill(s)) return null
        val exch = s.list("items").filter { it["isOldGold"] == true && !silver(it["purity"], it["metal"], rates) }
            .sumOf { pf(it["weight"]).let { v -> if (v != 0.0) v else pf(it["netWt"]) } }
        if (exch <= 0.0005) return null
        return try {
            val box = oldGoldBox()
            if (box - exch < -0.005) "⚠️ Is bill me ${jsFixed(exch, 3)} g purana sona aaya tha, par Old Gold Box me abhi sirf ${jsFixed(Math.max(0.0, box), 3)} g bacha hai (baaki galaane / karigar ko ja chuka). Cancel karne par box minus me jayega. Phir bhi cancel karein?" else null
        } catch (_: Exception) { null }
    }

    /** oldGoldBoxRaw */
    private suspend fun oldGoldBox(): Double {
        fun sv(p: Any?) = (p?.toString() ?: "").uppercase().let { it.contains("SIL") || it.contains("92.5") || it.contains("99.9") }
        val sales = db.collection("sales").get().await().documents.mapNotNull { it.data }
        val orders = try { db.collection("orders").get().await().documents.mapNotNull { it.data } } catch (_: Exception) { emptyList() }
        val og = try { db.collection("old_gold").get().await().documents.mapNotNull { it.data } } catch (_: Exception) { emptyList() }
        var tot = 0.0
        sales.forEach { sl -> if (sl.str("status") == "cancelled") return@forEach
            sl.list("items").forEach { if (it["isOldGold"] == true && !sv(it["purity"])) tot += pf(it["weight"]) } }
        orders.forEach { od -> if (od.str("status") == "cancelled" && truthy(od["oldGoldReturned"])) return@forEach
            if (od.num("oldGoldValue") > 0 && !sv(od["oldGoldPurity"])) tot += pf(od["oldGoldNet"]) }
        og.forEach { d ->
            val isS = if (truthy(d["metal"])) d.str("metal") == "Silver" else sv(d["purity"])
            if (isS) return@forEach
            val t = d.str("type")
            if (t == "MELT" || t == "KARIGAR_ISSUE") tot -= pf(d["sentWt"])
            else if (t == "BUY" && !truthy(d["saleId"]) && !truthy(d["isPos"])) tot += pf(d["netWt"])
        }
        return tot
    }

    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v

    class Done(val msg: String, val tagIds: List<String>)

    /** confirmCancelSale. lock = aaj ka din lock ho to agle khule din par (db.js _applyDayLockGuard) */
    suspend fun cancel(docId: String, refund: Double, refundMode: String, lock: Writer.Lock?, modes: Map<*, *>?, rates: Map<*, *>?): Done {
        if (Repo.isSalesman) throw IllegalStateException("Ye kaam sirf malik kar sakte hain.")
        val ref = db.collection("sales").document(docId)
        val sale = ref.get().await().data ?: throw IllegalStateException("Bill nahi mila")
        if (sale.str("status") == "cancelled") throw IllegalStateException("Ye bill pehle hi cancel ho chuka hai.")
        val id = sale.str("id").ifEmpty { docId }
        val ids = ordIds(sale)
        val isOrd = ids.isNotEmpty()
        val nowIso = Instant.now().toString()
        val cfIso = lock?.target?.atTime(LocalTime.of(0, 5))?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: nowIso
        val inv = sale.str("invoiceNo").ifBlank { id }

        ref.set(mapOf("status" to "cancelled", "cancelledAt" to nowIso, "refundedAmount" to j(refund)), SetOptions.merge()).await()

        val bc = sale.num("bcWalletDeduction")
        if (bc > 0 && sale.str("customerId").isNotBlank()) {
            val cid = sale.str("customerId")
            val cref = db.collection("customers").document(cid).let { r ->
                if (r.get().await().exists()) r else db.collection("customers").whereEqualTo("id", sale["customerId"]).get().await().documents.firstOrNull()?.reference
            }
            if (cref != null) cref.get().await().data?.let { c -> cref.update("bcBalance", j(pf(c["bcBalance"]) + bc)).await() }
        }

        val printIds = ArrayList<String>()
        if (isOrd) printIds.addAll(revertOrderBill(sale, ids, modes, rates))
        else {
            BillEdit.restore(sale.list("items"), modes, rates)
            sale.list("items").filter { it["isOldGold"] != true && it.str("id").isNotBlank() && !Regex("^(manual_|qs_item_)").containsMatchIn(it.str("id")) }.forEach { printIds.add(it.str("id")) }
        }

        db.collection("old_gold").get().await().documents.filter { d ->
            val g = d.data ?: return@filter false
            QuickDay.js(g["saleId"]) == id || (isOrd && QuickDay.js(g["orderId"]) in ids && g.str("status") == "received_in_bill")
        }.forEach { it.reference.delete().await() }

        var n = System.currentTimeMillis()
        suspend fun cash(type: String, mode: String, cat: String, amt: Double, note: String) {
            val cfId = (n++).toString()
            db.collection("cashflow").document(cfId).set(hashMapOf<String, Any?>(
                "date" to cfIso, "type" to type, "mode" to mode, "category" to cat, "amount" to j(amt), "note" to note, "id" to cfId,
            )).await()
        }
        if (refund > 0) cash("OUT", refundMode, "Bill Cancellation Refund", refund, "Refund for Cancelled Bill #$inv")
        val og = sale.num("oldGoldDeduction")
        if (og > 0 && !isOrd) cash("OUT", "Metal Exchange", "Bill Cancellation Reversal", og, "Reversing Exchange for Cancelled Bill #$inv")

        // Wapas aaye tag wale maal ka barcode
        val tags = ArrayList<String>()
        for (pid in printIds.distinct()) {
            val it = db.collection("inventory").document(pid).get().await().data ?: continue
            val b = it.str("barcode").uppercase()
            if (b.startsWith("LOOSE") || b.contains("MIX") || it.str("category") == "MIX" || silver(it["purity"], it["metal"], rates) || (it.num("pieces").toInt().let { p -> if (p == 0) 1 else p }) > 1) continue
            tags.add(it.str("id").ifEmpty { pid })
        }
        val msg = if (isOrd) "Bill cancel ho gaya. Order wapas Ready hai aur maal Order tab me aa gaya." else "Bill cancel ho gaya aur maal stock me wapas aa gaya."
        return Done(msg, tags)
    }

    /** revertOrderBill: order wapas Ready, maal wapas Order tab me, diya paisa order me jama */
    private suspend fun revertOrderBill(sale: Doc, ids: List<String>, modes: Map<*, *>?, rates: Map<*, *>?): List<String> {
        val handled = HashSet<String>(); val back = ArrayList<String>()
        for (d in db.collection("inventory").get().await().documents) {
            val inv = d.data ?: continue
            if (inv.str("status") != "sold") continue
            val src = inv.str("source"); val rid = QuickDay.js(inv["reservedOrderId"])
            if (!ids.any { oid -> src == "order_$oid" || rid == oid }) continue
            val up = hashMapOf<String, Any?>("status" to if (truthy(inv["reservedOrderId"])) "order_reserved" else "stock", "soldDate" to null)
            if (inv.num("pieces").toInt() < 1) up["pieces"] = 1L
            d.reference.update(up).await()
            val iid = inv.str("id").ifEmpty { d.id }
            handled.add(iid); back.add(iid)
        }
        val extra = sale.list("items").filter { it["isOldGold"] != true && it.str("id").isNotBlank() && it.str("id") !in handled && !Regex("^(oi_|manual_|qs_item_)").containsMatchIn(it.str("id")) }
        if (extra.isNotEmpty()) { BillEdit.restore(extra, modes, rates); extra.forEach { back.add(it.str("id")) } }
        val main = QuickDay.js(sale["orderId"]).ifEmpty { ids[0] }
        for (oid in ids) {
            val oref = db.collection("orders").document(oid)
            val o = oref.get().await().data ?: continue
            val up = hashMapOf<String, Any?>("status" to "completed", "billedDate" to null, "billedSaleId" to null, "billedWithParts" to null,
                "billedWithOrderId" to null, "billedInvoiceNo" to null, "billCancelledSaleId" to sale.str("id"))
            if (oid == main) up["advancePaid"] = j(Math.max(pf(o["advancePaid"]), pf(sale["paidAmount"])))
            oref.set(up, SetOptions.merge()).await()
        }
        return back
    }
}
