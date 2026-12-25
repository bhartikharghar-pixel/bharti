package com.bharti.pro.data

import java.time.Instant

/**
 * Stock ke baaki kaam (inventory.html hubahu): Quick Remove (loose me se wajan/pcs, tag wale item),
 * Restore (hataya / extracted maal wapas Active Stock), Barcode Tracking (aaya, order, bika, hataya, abhi kahan).
 */
object StockOps {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): Long { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n }
    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v
    private fun clean(d: Doc) = d.filterKeys { !it.startsWith("_") }

    fun isLoose(d: Doc) = d.str("barcode").startsWith("LOOSE")
    fun cleanBarcode(raw: String) = raw.trim().replace(Regex("-REM-[A-Za-z0-9]+$", RegexOption.IGNORE_CASE), "").replace(Regex("-EXT-[A-Za-z0-9]+$", RegexOption.IGNORE_CASE), "")

    /** quickRemoveLooseItem */
    suspend fun removeLoose(item: Doc, removeWt: Double, removePcs: Int, rates: Map<*, *>?) = pakka { removeLoose0(item, removeWt, removePcs, rates) } // v116
    private suspend fun removeLoose0(item: Doc, removeWt: Double, removePcs: Int, rates: Map<*, *>?) {
        if (removeWt <= 0 && removePcs <= 0) throw IllegalStateException("Pehle wajan ya pieces likho")
        val docId = item.str("_docId").ifEmpty { item.str("id") }
        val curWt = item.num("grossWt").takeIf { it != 0.0 } ?: item.num("weight")
        val curPcs = item.num("pieces").toInt()
        if (removeWt > curWt + 0.005) throw IllegalStateException("Utna wajan nahi hai jitna nikal rahe ho")
        if (removePcs > curPcs) throw IllegalStateException("Sirf $curPcs pieces hain")
        val now = newId(); val doc = "REM-$now"; val date = Instant.now().toString()
        val pf = BillWriter.purityFactor(item.str("purity"), rates)
        val ref = db.collection("inventory").document(docId)
        if (removeWt < curWt - 0.005) {
            val part = LinkedHashMap(clean(item)); part.remove("id")
            val nid = newId().toString()
            part["barcode"] = item.str("barcode") + "-REM-" + now.toString().takeLast(4)
            part["grossWt"] = j(removeWt); part["netWt"] = j(removeWt); part["fineWt"] = removeWt * pf; part["pieces"] = removePcs.toLong()
            part["status"] = "removed"; part["removeDocNo"] = doc; part["removeDate"] = date; part["source"] = "partial_remove"; part["id"] = nid
            db.collection("inventory").document(nid).bSet(part)
            val net = Math.max(0.0, jsFixed((item.num("netWt").takeIf { item["netWt"] != null } ?: curWt) - removeWt, 3))
            ref.bUpdate(mapOf("grossWt" to j(jsFixed(curWt - removeWt, 3)), "netWt" to j(net), "fineWt" to j(jsFixed(net * pf, 3)), "pieces" to Math.max(0, curPcs - removePcs).toLong()))
        } else {
            ref.bUpdate(mapOf("status" to "removed", "removeDocNo" to doc, "removeDate" to date))
        }
    }

    /** confirmTaggedRemove */
    suspend fun removeTagged(items: List<Doc>) {
        if (items.isEmpty()) throw IllegalStateException("Koi item nahi chuna")
        val doc = "REM-" + newId(); val date = Instant.now().toString()
        for (i in items) db.collection("inventory").document(i.str("_docId").ifEmpty { i.str("id") }).bUpdate(mapOf("status" to "removed", "removeDocNo" to doc, "removeDate" to date))
    }

    /** confirmBatchRestore / restoreItem */
    suspend fun restore(items: List<Doc>) {
        if (items.isEmpty()) throw IllegalStateException("Kam se kam ek item chuno")
        for (i in items) db.collection("inventory").document(i.str("_docId").ifEmpty { i.str("id") })
            .bUpdate(mapOf("status" to "stock", "removeCancelled" to true, "removeDate" to "", "removeDocNo" to "", "backLog" to MetalMilan.backLog(i)))
    }

    class Step(val title: String, val lines: List<String>, val out: Boolean)
    class Track(val code: String, val head: String, val status: String, val steps: List<Step>)

    private fun f3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
    private fun dt(v: Any?) = Fmt.date(v) + " " + Fmt.time(v)

    /** executeBarcodeTrack */
    fun track(termIn: String, inv: List<Doc>, sales: List<Doc>, merchants: List<Doc>): Track? {
        val term = termIn.uppercase().trim()
        if (term.isEmpty()) return null
        val items = inv.filter { val r = it.str("barcode").uppercase(); val c = cleanBarcode(r).uppercase(); r == term || c == term || r.contains(term) || c.contains(term) }
        fun hit(si: Doc): Boolean { val sb = si.str("barcode").uppercase(); return sb == term || cleanBarcode(sb).uppercase() == term || sb.contains(term) }
        val sold = sales.filter { it.str("status") != "cancelled" && it.list("items").any { si -> hit(si) } }
        if (items.isEmpty() && sold.isEmpty()) return null
        val p = items.firstOrNull { !it.str("barcode").contains("-REM-") && !it.str("barcode").contains("-EXT-") } ?: items.firstOrNull()
        val steps = arrayListOf<Step>()
        if (p != null) {
            val src = p.str("source").lowercase()
            val label = when {
                src == "purchase" -> merchants.firstOrNull { it.str("id") == p.str("merchantId") }?.let { "Purchase (${it.str("name")})" } ?: "Purchase (vyapari)"
                src == "extraction" || p.str("docNo").startsWith("EXT-") -> "Loose se tag nikala"
                src.startsWith("melt_") -> "Refinery ka bar"
                src.startsWith("order_") -> "Order ka maal"
                src == "cancel_order" -> "Cancel order ka maal" + (if (p.str("cancelledOrderNo").isNotBlank()) " (${p.str("cancelledOrderNo")})" else "")
                else -> "Haath se joda (custom)"
            }
            val added = p["addedDate"] ?: p["purchaseDate"] ?: p["date"]
            steps.add(Step("Stock me aaya", listOfNotNull("Kab: ${dt(added)}", "Kahan se: $label", p.str("docNo").takeIf { it.isNotBlank() }?.let { "Doc: $it" },
                "Wajan: Gross ${f3(p.num("grossWt").takeIf { it != 0.0 } ?: p.num("weight"))} g • Net ${f3(Calc.itemWt(p))} g • ${p.str("purity")}"), false))
            if (p.str("status") == "order_reserved" || p.str("reservedInvoiceNo").isNotBlank() || p.str("reservedCustName").isNotBlank())
                steps.add(Step("Order ke liye rakha", listOf("Grahak: ${p.str("reservedCustName").ifBlank { "Grahak" }}", "Order: ${p.str("reservedInvoiceNo").ifBlank { "—" }}",
                    "Kab: ${Fmt.date(p["reservedDate"] ?: p["addedDate"])}"), false))
        }
        sold.forEach { s ->
            val si = s.list("items").firstOrNull { hit(it) }
            val w = si?.let { it.num("netWt").takeIf { x -> x != 0.0 } ?: it.num("weight").takeIf { x -> x != 0.0 } ?: it.num("grossWt") } ?: 0.0
            steps.add(Step("Grahak ko bika", listOf("Bill: ${s.str("invoiceNo").ifBlank { s.str("id").takeLast(4) }}", "Kab: ${dt(s["date"])}",
                "Bika wajan ${f3(w)} g • Bill ${Fmt.rs(s.num("grandTotal"))}"), true))
        }
        items.forEach { m ->
            val st = m.str("status")
            if (st == "removed" || st == "extracted" || m.str("barcode").contains("-REM-") || m.str("barcode").contains("-EXT-")) {
                val title = when { st == "extracted" -> "Loose se naya tag banaya"; m.str("removeDocNo").startsWith("EXT-") -> "Poora loose tag hua"; else -> "Stock se hataya (Quick Remove)" }
                steps.add(Step(title, listOfNotNull("Kab: ${dt(m["removeDate"])}", m.str("removeDocNo").takeIf { it.isNotBlank() }?.let { "Doc: $it" },
                    "Wajan ${f3(m.num("grossWt").takeIf { it != 0.0 } ?: m.num("weight"))} g • ${st.uppercase()}"), true))
            }
        }
        val status = p?.str("status")?.ifBlank { "stock" }?.uppercase() ?: if (sold.isNotEmpty()) "SOLD" else "UNKNOWN"
        return Track(p?.let { cleanBarcode(it.str("barcode")) } ?: term, p?.let { "${it.str("category")} • ${it.str("purity")} • Net ${f3(Calc.itemWt(it))} g" } ?: "", status, steps)
    }
}
