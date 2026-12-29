package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant

/**
 * v165: order bill me galti se likhi "Zyada advance wapas" theek karo (website orders.html bjOrdRefFix, dono saath badlo).
 * Paisa grahak ko wapas diya hi nahi tha: cashbook ka OUT hatao, aur wo rakam bill me jodo (round off) ya grahak ke khaate me jama. Bill 7 din ke andar ka ho.
 */
object OrderRefundFix {
    private val db get() = Repo.db
    private fun js(v: Any?) = QuickDay.js(v)
    private fun j(v: Double) = OrderWriter.jsNum(Math.round(v * 100) / 100.0)
    class Info(val inv: String, val amount: Double, val mode: String, val bill: Double, val inId: String?, val inAmt: Double, val inMode: String)

    private fun mine(c: Doc, oid: String) = js(c["orderId"]) == oid
    suspend fun find(o: Doc): Info? {
        if (Repo.isSalesman || o.str("jobType") == "Repair" || o.str("status") !in setOf("billed", "delivered")) return null
        val ex = o.map("excessRefund") ?: return null
        val amt = anyNum(ex["amount"]); val md = ex.str("mode")
        if (amt <= 0 || md == "ADV" || md == "Mix" || o.str("billedSaleId").isEmpty()) return null
        val oid = js(o["id"])
        val cf = db.collection("cashflow").whereEqualTo("category", "Order Excess Refund").bGet().documents.mapNotNull { it.data }
        val out = cf.filter { mine(it, oid) && it.str("type") == "OUT" }
        if (out.size != 1 || Math.abs(anyNum(out[0]["amount"]) - amt) > 0.5) return null
        val at = Fmt.parse(out[0]["date"]) ?: return null
        if (at.isBefore(java.time.LocalDateTime.now().minusDays(7))) return null
        val ins = db.collection("cashflow").whereEqualTo("category", "Order Final Payment").bGet().documents.filter { d -> d.data?.let { mine(it, oid) && it.str("type") == "IN" } == true }
        val one = ins.singleOrNull()
        return Info(o.str("invoiceNo").ifEmpty { "ORD-INV" + oid.padStart(3, '0') }, amt, md, anyNum(o["grandTotal"]), one?.reference?.id, anyNum(one?.get("amount")), js(one?.get("mode")))
    }

    @Suppress("UNCHECKED_CAST")
    private fun pays(l: Any?) = ((l as? List<*>) ?: emptyList<Any>()).mapNotNull { it as? Map<String, Any?> }

    /** toBill = bill me jodo, warna khaate me jama. mode = paisa asal me kaise aaya tha */
    suspend fun fix(o: Doc, x: Info, toBill: Boolean, mode: String) = pakka {
        val oid = js(o["id"]); val oref = db.collection("orders").document(o.str("_docId").ifEmpty { oid })
        val now = oref.bGet().data ?: throw IllegalStateException("Order nahi mila")
        if (now.map("excessRefund") == null || now.str("billedSaleId") != o.str("billedSaleId")) throw IllegalStateException("Ye pehle hi theek ho chuka hai.")
        val sref = db.collection("sales").document(now.str("billedSaleId"))
        val sale = sref.bGet().data ?: throw IllegalStateException("Is order ka bill nahi mila")
        if (sale.str("status") == "cancelled") throw IllegalStateException("Ye bill cancel ho chuka hai.")
        val outs = db.collection("cashflow").whereEqualTo("category", "Order Excess Refund").bGet().documents.filter { d -> d.data?.let { mine(it, oid) && it.str("type") == "OUT" } == true }
        if (outs.size != 1) throw IllegalStateException("Wapsi ki entry nahi mili")
        CashDelete.lockOf(outs[0].data!!)?.let { throw IllegalStateException("${it.why}\n\nPehle Quick Book me us din ka lock kholo.") }
        outs[0].reference.bDelete()

        val chg = x.inId != null && mode.isNotEmpty() && mode != x.inMode
        if (chg) {
            val r = db.collection("cashflow").document(x.inId!!); val d = r.bGet().data ?: throw IllegalStateException("Paisa aane ki entry nahi mili")
            CashDelete.lockOf(d)?.let { throw IllegalStateException(it.why) }
            r.bSet(mapOf("mode" to mode), SetOptions.merge())
        }
        fun fixPays(l: Any?): List<Map<String, Any?>> {
            var done = !chg; var cut = false
            return pays(l).mapNotNull { p ->
                val a = anyNum(p["amount"])
                if (!cut && p.str("stage") == "billing" && Math.abs(a + x.amount) < 0.5) { cut = true; if (toBill) null else p + mapOf("mode" to "Advance", "note" to "Zyada advance: khaate me jama") }
                else if (!done && p.str("stage") == "billing" && Math.abs(a - x.inAmt) < 0.5) { done = true; p + mapOf("mode" to mode) }
                else p
            }
        }
        val iso = Instant.now().toString()
        val ou = linkedMapOf<String, Any?>("payments" to fixPays(now["payments"]), "refundFixedAt" to iso,
            "refundFixNote" to "Galat wapsi ${x.amount} (${x.mode}) hatayi: ${if (toBill) "bill me joda" else "khaate me jama"}" + if (chg) ", paisa ${x.inMode} se $mode" else "")
        val su = linkedMapOf<String, Any?>("orderPayments" to fixPays(sale["orderPayments"]))
        if (toBill) {
            ou["grandTotal"] = j(anyNum(now["grandTotal"]) + x.amount); ou["roundOff"] = j(anyNum(now["roundOff"]) + x.amount); ou["excessRefund"] = null
            su["grandTotal"] = j(anyNum(sale["grandTotal"]) + x.amount); su["roundOff"] = j(anyNum(sale["roundOff"]) + x.amount); su["paidAmount"] = j(anyNum(sale["paidAmount"]) + x.amount)
        } else {
            ou["excessRefund"] = linkedMapOf("amount" to j(x.amount), "mode" to "ADV", "date" to iso)
            val did = System.currentTimeMillis().toString(); val cid = js(sale["customerId"])
            val cn = if (cid.isEmpty()) "" else db.collection("customers").document(cid).bGet().getString("name") ?: ""
            db.collection("deposits").document(did).bSet(linkedMapOf("id" to did, "date" to iso, "customerId" to sale["customerId"], "custName" to cn,
                "type" to "IN", "amount" to j(x.amount), "mode" to "Order Advance", "note" to "Order ${x.inv} ka zyada advance", "orderId" to o["id"]))
        }
        oref.bSet(ou, SetOptions.merge()); sref.bSet(su, SetOptions.merge())
    }
}
