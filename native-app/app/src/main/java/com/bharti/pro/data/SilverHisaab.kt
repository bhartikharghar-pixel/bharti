package com.bharti.pro.data

import java.time.LocalDate

/**
 * v109: Chaandi loose maal ka product ke hisaab se Opening + Aaya − Bika ± Badlav = Closing (sirf wazan).
 * Aaj ka wazan (stock) pakka hai; usse peeche ki taraf ginte hain:
 *  - Bika: sales ke items (inventory id se), cancel hua to cancel ke din wapas
 *  - Aaya: purchase ke itemDetails, addLog (purchase ke bina), aur naya item bana tab ka wazan
 *  - Badlav: adjustLog (asli maal / plastic), aur mix box ka batwara (box_split)
 * Koi data nahi likhta.
 */
object SilverHisaab {
    data class Row(val product: String, val open: Double, val aaya: Double, val bika: Double, val bikaPcs: Int, val badlav: Double, val close: Double)
    private class Ev(val day: LocalDate, val d: Double, val kind: Char, val pcs: Int = 0)

    private val OLD: LocalDate = LocalDate.of(2000, 1, 1)
    private fun dayOf(v: Any?): LocalDate = Fmt.day(v) ?: OLD
    private fun nw(m: Map<*, *>): Double { val n = anyNum(m["netWt"]); return if (n > 0) n else anyNum(m["weight"]).let { if (it > 0) it else anyNum(m["grossWt"]) } }

    fun isLoose(i: Doc) = Calc.isSilver(i) && i.str("barcode").uppercase().startsWith("LOOSE")

    fun compute(inv: List<Doc>, sales: List<Doc>, purchases: List<Doc>, from: LocalDate, to: LocalDate): List<Row> {
        val items = inv.filter { isLoose(it) }
        val byId = HashMap<String, Doc>()
        items.forEach { i -> listOf(i.str("_docId"), i.str("id")).filter { it.isNotBlank() }.forEach { byId[it] = i } }
        val evs = HashMap<String, MutableList<Ev>>()
        fun key(i: Doc) = i.str("_docId").ifBlank { i.str("id") }
        fun add(i: Doc, e: Ev) { evs.getOrPut(key(i)) { ArrayList() }.add(e) }

        // Bika
        sales.forEach { s ->
            if (s["isDeleted"] == true || s.str("status") == "deleted") return@forEach
            val day = dayOf(s["date"])
            val cancelled = s.str("status") == "cancelled"
            (s["items"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.forEach { x ->
                if (x["isOldGold"] == true) return@forEach
                val it0 = byId[x["id"]?.toString().orEmpty()] ?: return@forEach
                val w = nw(x); val pcs = anyNum(x["sellQty"]).toInt().let { if (it <= 0) 1 else it }
                add(it0, Ev(day, -w, 'S', pcs))
                if (cancelled) add(it0, Ev(dayOf(s["cancelledAt"] ?: s["date"]), w, 'S', -pcs))
            }
        }
        // Aaya: purchase
        val purKeys = HashSet<String>()
        purchases.forEach { p ->
            if (p["isDeleted"] == true || p.str("status") in setOf("cancelled", "deleted")) return@forEach
            val day = dayOf(p["date"])
            (p["itemDetails"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.forEach { d ->
                d["logKey"]?.toString()?.takeIf { it.isNotBlank() }?.let { purKeys += it }
                val it0 = byId[d["id"]?.toString().orEmpty()] ?: return@forEach
                add(it0, Ev(day, nw(d), 'A'))
            }
        }
        items.forEach { i ->
            (i["addLog"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.forEach { l ->
                if (l["k"]?.toString().orEmpty() in purKeys) return@forEach
                add(i, Ev(dayOf(l["date"]), nw(l), 'A'))
            }
            (i["adjustLog"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.forEach { l ->
                add(i, Ev(dayOf(l["date"]), anyNum(l["after"]) - anyNum(l["before"]), 'B'))
            }
        }
        fun cur(i: Doc) = if (i.str("status") == "stock") Calc.itemWt(i) else 0.0
        fun rem(i: Doc) = cur(i) - (evs[key(i)]?.sumOf { it.d } ?: 0.0)
        // Batwara: naya item ka shuru wazan = badlav, aur utna hi purane item se kam (wahi box, wahi purity)
        val splits = items.filter { it.str("source") == "box_split" }
        val splitRem = splits.associateWith { rem(it) }
        splits.forEach { t ->
            val r = splitRem[t] ?: 0.0; val day = dayOf(t["addedDate"])
            add(t, Ev(day, r, 'B'))
            items.filter { it !== t && it.str("source") != "box_split" && it.str("category") == t.str("category") && it["purity"] == t["purity"] }
                .minByOrNull { dayOf(it["addedDate"]) }?.let { add(it, Ev(day, -r, 'B')) }
        }
        // Naya item bana tab ka wazan
        items.filter { it.str("source") != "box_split" }.forEach { i ->
            val r = rem(i); if (Math.abs(r) > 0.0005) add(i, Ev(dayOf(i["addedDate"]), r, 'A'))
        }

        return items.groupBy { it.str("product").ifBlank { "" } }.map { (p, list) ->
            var open = 0.0; var close = 0.0; var aaya = 0.0; var bika = 0.0; var pcs = 0; var bad = 0.0
            list.forEach { i ->
                val e = evs[key(i)].orEmpty(); val c = cur(i)
                open += c - e.filter { !it.day.isBefore(from) }.sumOf { it.d }
                close += c - e.filter { it.day.isAfter(to) }.sumOf { it.d }
                e.filter { !it.day.isBefore(from) && !it.day.isAfter(to) }.forEach { x ->
                    when (x.kind) { 'A' -> aaya += x.d; 'S' -> { bika -= x.d; pcs += x.pcs }; else -> bad += x.d }
                }
            }
            Row(p, open, aaya, bika, pcs, bad, close)
        }.filter { Math.abs(it.open) > 0.0005 || Math.abs(it.close) > 0.0005 || Math.abs(it.aaya) > 0.0005 || Math.abs(it.bika) > 0.0005 }
            .sortedWith(compareBy({ it.product.isEmpty() }, { -it.close }))
    }
}
