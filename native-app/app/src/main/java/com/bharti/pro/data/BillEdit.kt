package com.bharti.pro.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

/**
 * Bill edit (sales.html editSale + saveBill ka edit wala hissa hubahu).
 * Sales ke bill se Naya Bill purane bill ke saath khulta hai; save par bill number aur tareekh wahi,
 * purane item stock me wapas phir naye bike, purana sona dobara, BC wapas phir naya, payment ki entry / ulti entry.
 */
object BillEdit {
    @Volatile var pending: Doc? = null

    /** editSale ki roak: null = edit ho sakta hai, warna wajah */
    fun blockReason(s: Doc): String? {
        if (s.str("status") == "cancelled") return "Cancel hua bill edit nahi hota."
        val ordIds = s["orderIds"] as? List<*>
        if (truthy(s["orderId"]) || (ordIds != null && ordIds.isNotEmpty()) || s.str("jobType") == "Order")
            return "Ye Order ka bill hai, ise Sales me edit nahi kar sakte. Badlav ke liye bill Cancel karo, order wapas Ready ho jayega, phir Order page se dobara bill banao."
        val odd = s.list("items").any { it["isOldGold"] != true && (it["baseAmount"] == null || anyNum(it["baseAmount"]).isNaN() || it.str("baseAmount").isBlank()) }
        if (odd) return "Ye bill Sales page se nahi bana, isliye yahan edit nahi hoga. Badlav ke liye bill Cancel karke dobara banao."
        return null
    }

    private fun lineOf(m: Doc) = CartLine(
        m.str("id"), m.str("barcode"), m.str("category"), m.str("purity"), m.str("metal"), m.str("huid"),
        m.num("grossWt").takeIf { it != 0.0 } ?: m.num("weight"), m.num("stoneWt"), if (m["netWt"] != null) m.num("netWt") else m.num("grossWt"),
        m.num("sellQty").toInt().let { if (it <= 0) 1 else it }, m.num("rate"), m.num("goldValue"), m.str("makingType").ifEmpty { "flat" },
        m.num("makingRate"), m.num("makingAmount"), m.num("baseAmount"), m.num("gstPct"), m.num("gstAmount"), m.num("total"), m,
    )
    private fun oldOf(m: Doc): OldLine {
        val pct = m.num("purityPct").takeIf { it != 0.0 } ?: m.str("purity").removeSuffix("%").trim().toDoubleOrNull() ?: 0.0
        val title = m.str("category").replace(Regex("\\s*\\([0-9.]+%\\)\\s*$"), "").ifBlank { if (m.str("metal") == "Silver") "Old Silver" else "Old Gold" }
        return OldLine(m.str("id"), m.str("metal").ifEmpty { "Gold" }, title, pct, m.num("grossWt").takeIf { it != 0.0 } ?: m.num("weight"), m.num("stoneWt"),
            m.num("netWt").takeIf { it != 0.0 } ?: m.num("weight"), m.num("fineWt"), m.num("rate"), abs(m.num("total")))
    }

    class Session(sale: Doc) {
        val docId = sale.str("_docId").ifEmpty { sale.str("id") }
        val invNo = sale.str("invoiceNo")
        val custId = sale.str("customerId")
        val origItems: List<Doc> = sale.list("items")
        val lines = origItems.filter { it["isOldGold"] != true }.map { lineOf(it) }
        val olds = origItems.filter { it["isOldGold"] == true }.map { oldOf(it) }
        val discount = sale.num("discount")
        val roundOff = sale.num("roundOff") // v131
        val applyGst = sale["isGstBill"] != false
        val oldBc = sale.num("bcWalletDeduction")
        val oldPays = mutableStateListOf<Doc>().apply { addAll(sale.list("payments")) }
        val deleted = mutableListOf<Doc>()
        var bcLocked by mutableStateOf(oldBc)
        var overAdv = false
        var loaded = false

        fun oldPaid() = oldPays.sumOf { it.num("amount") }
        fun remove(i: Int) { deleted.add(oldPays.removeAt(i)) }
        /** editSale: purane bill me BC se jitna kata tha wo is grahak ke wallet me dikhe */
        fun bcFor(i: BcWallet.Info) = if (i.custId == custId && oldBc > 0) BcWallet.Info(i.custId, i.balance + oldBc, i.matured, i.maturedTotal) else i
        fun bcOnFor(id: String) = id == custId && oldBc > 0
        fun lockedFor(id: String?) = if (id == custId) bcLocked else 0.0
    }

    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && abs(v) < 1e15) v.toLong() else v

    /** updateStockStatusInternal(items, 'stock') */
    internal suspend fun restore(items: List<Doc>, modes: Map<*, *>?, rates: Map<*, *>?, batch: SafeBatch? = null) {
        val db = Repo.db
        val sb = batch ?: SafeBatch() // v115
        for (m in items) {
            if (m["isOldGold"] == true) continue
            val id = m.str("id"); if (id.isBlank() || id.startsWith("manual_")) continue
            val ref = db.collection("inventory").document(id)
            val item = sb.read(ref) ?: continue
            val sellQty = m.num("sellQty").toInt().let { if (it <= 0) 1 else it }
            val sellGross = if (m["grossWt"] != null) m.num("grossWt") else m.num("weight")
            val sellStone = m.num("stoneWt")
            val sellNet = if (m["netWt"] != null) m.num("netWt") else sellGross
            val loose = BillWriter.isLot(item, modes, rates)
            val wtNotCut = item.str("status") == "sold" && item.num("netWt") > 0.01
            val up = hashMapOf<String, Any?>("status" to "stock", "soldDate" to null)
            if (!loose || wtNotCut) {
                if (item.num("pieces").toInt() < 1) up["pieces"] = 1L
                sb.update(ref, up); continue
            }
            val g = item.num("grossWt") + sellGross; val n = item.num("netWt") + sellNet
            up["pieces"] = (item.num("pieces").toInt() + sellQty).toLong()
            up["grossWt"] = g; up["stoneWt"] = item.num("stoneWt") + sellStone; up["netWt"] = n; up["weight"] = g
            up["fineWt"] = n * BillWriter.purityFactor(item.str("purity"), rates)
            sb.update(ref, up)
        }
        if (batch == null) sb.commit()
    }

    /** updateStockStatusInternal(cart, 'sold') (BillWriter jaisa) */
    private suspend fun sell(cart: List<CartLine>, modes: Map<*, *>?, rates: Map<*, *>?, sb: SafeBatch, origIds: Set<String> = emptySet()) {
        val db = Repo.db
        val now = Instant.now().toString()
        for (l in cart) {
            if (l.invId.isBlank() || l.invId.startsWith("manual_") || l.invId.startsWith("qs_item_")) continue
            val ref = db.collection("inventory").document(l.invId)
            val item = sb.read(ref) ?: if (l.invId in origIds) continue else throw IllegalStateException(StockCheck.missing(l.barcode)) // v125: stock check (purana bill ka item hat gaya ho to pehle jaisa chhod do)
            StockCheck.check(item, l, BillWriter.isLot(item, modes, rates))?.let { throw IllegalStateException(it) }
            val up = HashMap<String, Any?>()
            if (BillWriter.isLot(item, modes, rates)) {
                val pcs = max(0, (item.num("pieces").toInt().let { if (it == 0) 1 else it }) - l.sellQty)
                val g = max(0.0, item.num("grossWt") - l.grossWt)
                val st = max(0.0, item.num("stoneWt") - l.stoneWt)
                val n = max(0.0, item.num("netWt") - l.netWt)
                up["grossWt"] = g; up["stoneWt"] = st; up["netWt"] = n; up["weight"] = g
                up["fineWt"] = n * BillWriter.purityFactor(item.str("purity"), rates)
                if (n <= 0.01) { up["status"] = "sold"; up["soldDate"] = now; up["pieces"] = 0L }
                else { up["status"] = "stock"; up["pieces"] = (if (pcs <= 0) 1 else pcs).toLong() }
            } else { up["status"] = "sold"; up["soldDate"] = now }
            sb.update(ref, up)
        }
    }

    suspend fun save(
        e: Session, cid: String, cart: List<CartLine>, applyGst: Boolean, discount: Double, newPays: List<Payment>,
        modes: Map<*, *>?, rates: Map<*, *>?, lockTarget: LocalDate?, olds: List<OldLine>, bcInfo: BcWallet.Info?, bcApplied: Double,
        roundOff: Double = 0.0, // v131: editSale billRoundOff = sale.roundOff
    ): BillWriter.Result {
        val db = Repo.db
        val ref = db.collection("sales").document(e.docId)
        val old = ref.get().await().data ?: throw IllegalStateException("Bill nahi mila")
        blockReason(old)?.let { throw IllegalStateException(it) }
        val sid = old.str("id").ifEmpty { e.docId }
        val invNo = old.str("invoiceNo").ifEmpty { e.invNo }
        val originalDate = old.str("date").ifEmpty { Instant.now().toString() }
        val nowIso = Instant.now().toString()
        val payIso = lockTarget?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: nowIso

        val sub = cart.sumOf { it.baseAmount }
        val gst = if (applyGst) cart.sumOf { it.gstAmount } else 0.0
        val oldTot = olds.sumOf { it.value }
        val grand = SaleRules.grand(sub + gst - oldTot - discount - bcApplied, roundOff)
        val kept = e.oldPays.toList()
        val paid = kept.sumOf { it.num("amount") } + newPays.sumOf { it.amount }
        val pendingDue = grand - paid
        val adv = e.overAdv
        val overPaid = if ((grand >= 0 || adv) && pendingDue < -0.5) Math.round((paid - grand) * 100) / 100.0 else 0.0 // v182: minus bill ka dena bhi khaate me
        val payments = ArrayList<Any?>(kept)
        newPays.forEach { payments.add(linkedMapOf("mode" to it.mode, "amount" to j(it.amount), "date" to payIso)) }
        if (overPaid > 0) payments.add(linkedMapOf("mode" to if (adv) "Advance" else "Cash", "amount" to j(-overPaid), "date" to payIso, // v125: lock din
            "note" to if (adv) "Bill Edit: Advance me" else "Bill Edit Refund"))

        val sb = SafeBatch() // v115: pakka save
        // 1) BC: purane bill ka kata wapas (grahak badla to purane grahak ko), phir naya
        var oldBc = old.num("bcWalletDeduction")
        val oldBcCust = old.str("customerId").ifEmpty { cid }
        if (oldBc > 0 && oldBcCust != cid) {
            val oc = db.collection("customers").document(oldBcCust)
            sb.read(oc)?.let { c -> sb.update(oc, mapOf("bcBalance" to j(anyNum(c["bcBalance"]) + oldBc))) }
            oldBc = 0.0
        }
        BcWallet.settle(bcInfo?.takeIf { it.custId == cid } ?: BcWallet.Info(cid, 0.0, emptyList(), 0.0), bcApplied, oldBc, batch = sb)

        // 2) is bill ke purane sone ke record hatao
        db.collection("old_gold").get().await().documents.filter { QuickDay.js(it.data?.get("saleId")) == sid }.forEach { sb.delete(it.reference) }

        // 3) purana maal stock me wapas, phir naya cart bika
        restore(e.origItems, modes, rates, sb)
        sell(cart, modes, rates, sb, e.origItems.map { it.str("id") }.toSet())

        // 4) bill (number aur tareekh wahi)
        val sale = linkedMapOf<String, Any?>(
            "invoiceNo" to invNo, "date" to originalDate, "customerId" to cid, "items" to cart.map { it.toMap() } + olds.map { it.toMap() },
            "subTotal" to sub, "gst" to gst, "oldGoldDeduction" to oldTot, "totalExchWt" to olds.sumOf { it.netWt },
            "discountMode" to "flat", "discount" to discount, "bcWalletDeduction" to bcApplied, "roundOff" to roundOff,
            "grandTotal" to grand, "paidAmount" to if (overPaid > 0) grand else paid, "pendingAmount" to if (overPaid > 0) 0.0 else pendingDue,
            "payments" to payments, "isGstBill" to applyGst, "status" to "completed", "id" to sid,
        )
        old["madeIn"]?.let { sale["madeIn"] = it }
        old["salesmanEmail"]?.let { sale["salesmanEmail"] = it }
        val lk = BillHist.lockDay()
        sale["billHist"] = BillHist.add(old, sale, lk) // lock din ka page jaisa tha waisa hi, wapasi aaj ke page par
        sale["stockEdits"] = MetalMilan.stockEdits(old, cart.map { it.toMap() }, lk.day) // Quick Book: wapas aaya / naya gaya maal usi din dikhe
        sb.set(ref, sale)

        // 5) purana sona dobara (POS Exchange)
        var ot = System.currentTimeMillis() + 500
        for (o in olds) {
            val id = (ot++).toString(); val m = o.toMap()
            sb.set(db.collection("old_gold").document(id), linkedMapOf(
                "saleId" to sid, "type" to "BUY", "metal" to o.metal, "customerId" to cid, "date" to originalDate,
                "description" to m["category"], "purity" to m["purity"], "grossWt" to m["grossWt"], "stoneWt" to m["stoneWt"],
                "netWt" to m["netWt"], "fineWt" to m["fineWt"], "rate" to m["rate"], "exchPct" to 100L, "amount" to j(o.value), "mode" to "POS Exchange", "id" to id,
            ))
        }

        var t = System.currentTimeMillis() + 1
        // 6) zyada paisa: advance (grahak ke khaate me) ya cash wapas
        if (overPaid > 0) {
            val id = (t++).toString()
            if (adv) {
                val cn = sb.read(db.collection("customers").document(cid))?.str("name") ?: ""
                sb.set(db.collection("deposits").document(id), linkedMapOf("date" to payIso, "customerId" to cid, "custName" to cn, "type" to "IN", "amount" to j(overPaid),
                    "mode" to "Bill Edit", "saleId" to sid, "note" to if (grand < 0) "Bill #$invNo: purana maal zyada, dena baaki khaate me" else "Bill #$invNo edit: zyada diya paisa advance me", "id" to id))
            } else {
                sb.set(db.collection("cashflow").document(id), linkedMapOf("date" to payIso, "type" to "OUT", "mode" to "Cash", "category" to "Bill Edit Refund", "amount" to j(overPaid),
                    "customerId" to cid, "refId" to sid, "note" to "Bill #$invNo edit: zyada diya paisa wapas", "id" to id))
            }
        }
        // 7) hatayi payment ki ulti entry
        for (p in e.deleted) {
            val id = (t++).toString(); val a = p.num("amount")
            sb.set(db.collection("cashflow").document(id), linkedMapOf("date" to payIso, "type" to if (a < 0) "IN" else "OUT", "mode" to p.str("mode").ifEmpty { "Cash" },
                "category" to "POS Payment Reversal", "amount" to j(abs(a)), "note" to "Reversed payment for Bill #$invNo (Edit)", "id" to id))
        }
        // 8) nayi payment
        for (p in newPays) {
            val id = (t++).toString()
            sb.set(db.collection("cashflow").document(id), linkedMapOf("date" to payIso, "type" to if (p.amount < 0) "OUT" else "IN", "mode" to p.mode,
                "category" to if (p.amount < 0) "POS Refund (Payout)" else "POS Due Payment", "amount" to j(abs(p.amount)),
                "note" to "Payment for Bill #$invNo (Edited)", "id" to id))
        }
        sb.commit()
        return BillWriter.Result(e.docId, invNo)
    }
}
