package com.bharti.pro.data

import java.time.LocalDate
import kotlin.math.max

/**
 * v150: Stock page ka From / To. inventory.html ke renderList (24 Dec 2026) jaisa hisaab:
 *  - Shuru + Aaya − Gaya = Abhi (us range ke aakhri din ka), piece aur net wazan dono.
 *  - Loose / MIX / chaandi ka wazan bikri par ghatta hai, isliye unka Gaya bill se.
 *  - Tag wala bika maal apne BILL ke din Gaya hota hai, soldDate se nahi (purana bill edit karne par soldDate aaj ki ho jati hai).
 */
object StockRange {
    /** "i<id>" / "b<barcode>" -> bill ka din (radd bill nahi; kai ho to aakhri) */
    fun billDays(sales: List<Doc>): Map<String, LocalDate> {
        val m = HashMap<String, LocalDate>()
        for (s in sales) {
            if (dead(s)) continue
            val d = Fmt.day(s.or("date", "timestamp", "soldDate")) ?: continue
            for (si in s.list("items")) {
                if (si["isOldGold"] == true) continue
                val id = si.str("id"); val bc = si.str("barcode")
                if (id.isNotEmpty()) m.merge("i$id", d) { a, b -> maxOf(a, b) }
                if (bc.isNotEmpty() && !bc.uppercase().startsWith("LOOSE")) m.merge("b$bc", d) { a, b -> maxOf(a, b) }
            }
        }
        return m
    }
    private fun dead(s: Doc) = s.str("status") == "cancelled" || s.str("status") == "deleted" || s["isDeleted"] == true

    /** maal kis din gaya */
    fun outDay(i: Doc, bills: Map<String, LocalDate>): LocalDate? {
        val back = i.str("status") == "sold" && i["removeCancelled"] == true && bills.isNotEmpty() // v156: hataya tha, wapas aaya, phir bika
        val raw = Fmt.day(if (back) i.or("soldDate", "date", "addedDate") else i.or("removeDate", "soldDate", "date", "addedDate"))
        if (i.str("status") != "sold" || (i.str("removeDate").isNotEmpty() && !back) || wt(i) <= 0.01) return raw
        val bc = i.str("barcode")
        val b = bills["i" + i.str("id")] ?: bills["i" + i.str("_docId")] ?: (if (bc.isNotEmpty()) bills["b$bc"] else null) ?: return raw
        val a = Fmt.day(i["addedDate"])
        return if (a != null && a > b) a else b // aane se pehle nahi nikal sakta
    }

    /** v156 (website bjTagDup): poora loose maal tag hua to asli maal "removed" + ek "extracted" record, wazan ek hi hai: extracted dobara mat gino */
    fun tagDup(all: List<Doc>): (Doc) -> Boolean {
        val src = all.filter { it.str("status") == "removed" && it.str("removeDocNo").startsWith("EXT-") }.mapTo(HashSet()) { it.str("removeDocNo") + "|" + it.str("barcode") }
        return { i -> src.isNotEmpty() && i.str("status") == "extracted" && (i.str("removeDocNo") + "|" + i.str("barcode").replace(EXT, "")) in src }
    }
    private val EXT = Regex("-EXT-\\d+$")

    private fun wt(i: Doc) = anyNum(i.or("netWt", "grossWt", "weight"))
    private fun gone(i: Doc) = i.str("status").let { it == "sold" || it == "removed" || it == "extracted" }
    private class Line(val sale: Doc, val si: Doc, val q: Int, val w: Double)
    private class Sold { var inQ = 0; var inW = 0.0; var afQ = 0; var afW = 0.0; val lines = ArrayList<Line>() }
    private class G(val cat: String) {
        var oQ = 0; var oW = 0.0; var aQ = 0; var aW = 0.0; var gQ = 0; var gW = 0.0; var cQ = 0; var cW = 0.0; var cG = 0.0; var cF = 0.0
        val op = ArrayList<Doc>(); val ad = ArrayList<Doc>(); val ou = ArrayList<Doc>(); val cl = ArrayList<Doc>()
    }

    fun rows(all: List<Doc>, sales: List<Doc>, tab: String, from: LocalDate, to: LocalDate): List<Calc.CatRow> {
        fun inR(d: LocalDate?) = d != null && d >= from && d <= to
        val bills = billDays(sales)
        val dup = tagDup(all)
        val items = all.filter { i ->
            if (i.str("status") == "cancelled" || dup(i) || !Calc.stockTab(i, tab)) return@filter false
            val a = Fmt.day(i["addedDate"])
            if (a != null && a > to) return@filter false
            if (!gone(i)) Calc.inStock(i) else outDay(i, bills)?.let { it >= from } == true
        }
        val byId = HashMap<String, Doc>()
        items.forEach { i -> listOf(i.str("id"), i.str("_docId")).forEach { if (it.isNotEmpty()) byId[it] = i } }
        fun key(i: Doc) = i.str("_docId").ifEmpty { i.str("id") }
        val sold = HashMap<String, Sold>()
        val noId = ArrayList<Line>() // purane bill jinme item id nahi (sirf LOOSE barcode)
        for (s in sales) {
            if (dead(s)) continue
            val d = Fmt.day(s.or("date", "timestamp", "soldDate")) ?: continue
            if (d < from) continue
            for (si in s.list("items")) {
                if (si["isOldGold"] == true) continue
                val q = anyNum(si.or("sellQty", "sellPieces", "qty")).toInt().let { if (it > 0) it else 1 }
                var w = anyNum(si.or("sellWt", "saleWt", "soldWt")); if (w <= 0) w = anyNum(si.or("netWt", "weight", "grossWt"))
                val it = byId[si.str("id")]
                if (it != null) {
                    val r = sold.getOrPut(key(it)) { Sold() }
                    if (d <= to) { r.inQ += q; r.inW += w; r.lines.add(Line(s, si, q, w)) } else { r.afQ += q; r.afW += w }
                } else if (d <= to && si.str("barcode").startsWith("LOOSE") && si.str("id").isEmpty()) noId.add(Line(s, si, q, w))
            }
        }
        val g = LinkedHashMap<String, G>()
        for (i in items) {
            val st = i.str("status").ifEmpty { "stock" }; val here = st == "stock" || st == "order_reserved"
            val s = sold[key(i)]
            val lot = s != null && (here || st == "removed" || (st == "sold" && wt(i) <= 0.01)) // v156: kuch bika, baaki tag hua / nikala: bikri bhi
            val p0 = anyNum(i["pieces"]).toInt(); val pcs = if (lot && st != "removed") p0 else if (p0 == 0) 1 else p0
            val net = wt(i); val gross = anyNum(i.or("grossWt", "weight")); val pf = Calc.purityPct(i.str("purity")) / 100
            val r = g.getOrPut(i.str("category").ifBlank { "Other" }) { G(i.str("category").ifBlank { "Other" }) }
            val added = inR(Fmt.day(i["addedDate"]))
            val out = if (gone(i)) outDay(i, bills) else null
            val bq = if (lot) s!!.inQ + s.afQ else 0; val bw = if (lot) s!!.inW + s.afW else 0.0
            if (added) { r.aQ += pcs + bq; r.aW += net + bw; r.ad.add(i) } else { r.oQ += pcs + bq; r.oW += net + bw; r.op.add(i) }
            // purane loose item me is range me juda maal = aaya, shuru me nahi
            if (!added) for (e in i.list("addLog")) {
                if (!inR(Fmt.day(e["date"]))) continue
                val q = anyNum(e["pieces"]).toInt(); val w = anyNum(e["netWt"])
                r.aQ += q; r.aW += w; r.oQ = max(0, r.oQ - q); r.oW = max(0.0, r.oW - w)
                if (r.ad.none { it === i }) r.ad.add(i)
            }
            if (lot && s!!.inW > 0) { r.gQ += s.inQ; r.gW += s.inW; s.lines.forEach { r.ou.add(outLine(it, i)) } }
            if (st == "sold" && lot) { /* loose poora bika: gaya bill se gina */ }
            else if (gone(i) && inR(out) && !(st == "sold" && i.str("barcode").startsWith("LOOSE"))) { r.gQ += pcs; r.gW += net; r.ou.add(note(i, out, sales)) }
            if (lot) {
                val still = here || (out != null && out > to)
                val q = (if (still) pcs else 0) + s!!.afQ; val w = (if (still) net else 0.0) + s.afW
                if (q > 0 || w > 0) { r.cQ += q; r.cW += w; r.cG += (if (still) gross else 0.0) + s.afW; r.cF += w * pf; r.cl.add(i) }
            } else if (here || (out != null && out > to)) { r.cQ += pcs; r.cW += net; r.cG += gross; r.cF += net * pf; r.cl.add(i) }
        }
        for (l in noId) {
            if (!Calc.stockTab(l.si, tab)) continue
            val r = g[l.si.str("category").ifBlank { "Other" }] ?: continue
            r.gQ += l.q; r.gW += l.w; r.oQ += l.q; r.oW += l.w; r.ou.add(outLine(l, l.si))
        }
        return g.values.filter { it.oQ != 0 || it.aQ != 0 || it.gQ != 0 || it.cQ != 0 }
            .map { Calc.CatRow(it.cat, it.oQ, it.aQ, it.gQ, it.cQ, it.cG, it.cW, it.cF, it.cl, it.oW, it.aW, it.gW, it.op, it.ad, it.ou) }
            .sortedWith(compareByDescending<Calc.CatRow> { it.net }.thenBy { it.cat })
    }

    private fun bill(s: Doc) = listOf(s.str("invoiceNo").takeIf { it.isNotBlank() }?.let { "Bill $it" }, s.str("customerName").ifBlank { null }).filterNotNull().joinToString(" • ")
    private fun outLine(l: Line, i: Doc): Doc = i + mapOf("_out" to true, "netWt" to l.w, "grossWt" to l.w, "pieces" to l.q,
        "_note" to listOf("Bika " + Fmt.date(l.sale.or("date", "timestamp", "soldDate")), bill(l.sale)).filter { it.isNotBlank() }.joinToString(" • "))
    private fun note(i: Doc, d: LocalDate?, sales: List<Doc>): Doc {
        val s = if (i.str("status") == "sold") sales.firstOrNull { x -> !dead(x) && x.list("items").any { it.str("id").let { a -> a.isNotEmpty() && (a == i.str("id") || a == i.str("_docId")) } } } else null
        val t = when { i.str("status") == "sold" -> "Bika "; i.str("status") == "extracted" || i.str("removeDocNo").startsWith("EXT-") -> "Tag bana "; else -> "Nikala " } + (d?.let { Fmt.date(it) } ?: "")
        return i + mapOf("_note" to listOf(t, s?.let { bill(it) } ?: i.str("removeDocNo")).filter { it.isNotBlank() }.joinToString(" • "))
    }
}
