package com.bharti.pro.data

import java.time.Instant

/**
 * Dukaan Stock (Net / Langadi) ka milan = website metal-milan.js hubahu (dono saath badlo):
 *  - bill cancel / edit: jis din gaya us din OUT, jis din wapas aaya us din IN (sale.cancelledAt, sale.stockEdits, sale.stockReturned)
 *  - hataya maal wapas: item.backLog [{out, back, wt}];  wazan badla: item.wtLog [{date, before, after}]
 *  - order ke liye rakha maal closing me (snapshot.reservedIn); clues() = "Farak kahan se?"
 */
object MetalMilan {
    private fun js(v: Any?) = QuickDay.js(v)
    private fun day(v: Any?) = QuickDay.day(v)
    private fun net(i: Doc) = QuickDay.safeNet(i)
    private fun f3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
    private fun r3(v: Double) = OrderWriter.jsNum(jsFixed(v, 3))
    internal val FIELDS = listOf("id", "barcode", "stockId", "inventoryId", "itemId", "fromInventory", "category", "itemName", "name", "purity", "metal", "netWt", "grossWt", "stoneWt", "weight")

    // ---------- likhne wale ----------
    private fun slim(items: List<Doc>): List<Doc> = items.filter { !truthy(it["isOldGold"]) }.map { i ->
        LinkedHashMap<String, Any?>().also { o -> FIELDS.forEach { k -> i[k]?.let { v -> if (v is String || v is Number || v is Boolean) o[k] = v } } } }
    private fun idOf(i: Doc) = js(i.or("id", "stockId", "barcode"))
    private fun editKey(l: List<Doc>) = slim(l).map { idOf(it) + "|" + f3(anyNum(it.or("netWt", "weight"))) }.sorted().joinToString(",")
    fun stockEdits(oldSale: Doc, newItems: List<Doc>, day: String? = null): List<Doc> {
        val prev = oldSale.list("stockEdits")
        if (editKey(oldSale.list("items")) == editKey(newItems)) return prev
        return prev + (mapOf("at" to Instant.now().toString(), "before" to slim(oldSale.list("items"))) + if (day != null) mapOf("day" to day) else emptyMap())
    }
    fun backLog(item: Doc): List<Doc> = if (!truthy(item["removeDate"])) item.list("backLog") else
        item.list("backLog") + mapOf("out" to item["removeDate"], "back" to Instant.now().toString(), "wt" to r3(anyNum(item.or("netWt", "grossWt", "weight"))))
    fun wtLog(item: Doc, after: Double): List<Doc> {
        val b = anyNum(item.or("netWt", "weight"))
        return if (Math.abs(b - after) < 0.0005) item.list("wtLog") else item.list("wtLog") + mapOf("date" to Instant.now().toString(), "before" to r3(b), "after" to r3(after))
    }

    // ---------- padhne wale ----------
    class Flow(val d: String, val item: Doc, val isIn: Boolean, val y: String)
    class Moves(val base: List<Doc>, val flows: List<Flow>)
    private class St(val d: String, var l: List<Doc>, var y: String)
    private fun key(i: Doc) = idOf(i) + "|" + f3(net(i))
    private fun minus(a: List<Doc>, b: List<Doc>): List<Doc> {
        val c = HashMap<String, Int>(); b.forEach { val k = key(it); c[k] = (c[k] ?: 0) + 1 }
        return a.filter { val k = key(it); val n = c[k] ?: 0; if (n > 0) { c[k] = n - 1; false } else true }
    }

    fun saleMoves(s: Doc, inv: Map<String, Doc>, active: Set<String>): Moves {
        val cancelled = js(s["status"]) == "cancelled"
        val items = s.list("items").filter { !truthy(it["isOldGold"]) }
        val ed = s.list("stockEdits").filter { truthy(it["at"]) && it["before"] is List<*> }
        if (!cancelled && ed.isEmpty()) return Moves(items, emptyList())
        val d0 = day(s["date"])
        val st = ArrayList<St>()
        st.add(St(d0, if (ed.isNotEmpty()) ed[0].list("before") else items, ""))
        ed.forEachIndexed { k, e -> st.add(St(maxOf(day(e.or("day", "at")), d0), if (k + 1 < ed.size) ed[k + 1].list("before") else items, "edit")) }
        if (cancelled) {
            val stuck = if (s["stockReturned"] == false) items else items.filter { i -> inv[js(i.or("id", "stockId"))]?.let { js(it["status"]) == "sold" && js(it["id"]) !in active } == true }
            st.add(St(maxOf(day(s.or("cancelDay", "cancelledAt", "date")), d0), stuck, "cancel"))
        }
        val days = ArrayList<St>()
        st.forEach { x -> val p = days.lastOrNull(); if (p != null && p.d == x.d) { p.l = x.l; p.y = x.y } else days.add(St(x.d, x.l, x.y)) }
        val flows = ArrayList<Flow>()
        for (k in 1 until days.size) {
            minus(days[k - 1].l, days[k].l).forEach { flows.add(Flow(days[k].d, it, true, days[k].y)) }
            minus(days[k].l, days[k - 1].l).forEach { flows.add(Flow(days[k].d, it, false, days[k].y)) }
        }
        return Moves(days[0].l, flows)
    }

    class ItemMove(val d: String, val wt: Double, val isIn: Boolean, val y: String)
    fun itemMoves(i: Doc, start: String): List<ItemMove> {
        if (js(i["status"]) == "cancelled" || (i["backLog"] == null && i["wtLog"] == null)) return emptyList()
        val out = ArrayList<ItemMove>()
        i.list("backLog").forEach { b ->
            val o = day(b["out"]); val k = day(b["back"]); val w = QuickDay.pn(b["wt"])
            if (o.isEmpty() || k.isEmpty() || o == k || !(w > 0)) return@forEach
            out.add(ItemMove(o, w, false, "nikala")); out.add(ItemMove(k, w, true, "wapas"))
        }
        val ad = day(i.or("addedDate", "date") ?: "")
        i.list("wtLog").forEach { l ->
            val d = day(l["date"]); if (d.isEmpty()) return@forEach
            if (js(i["source"]) != "purchase" && ad > start) return@forEach // aaya wali line me naya wazan pehle se hai
            val v = QuickDay.pn(l["after"]) - QuickDay.pn(l["before"])
            if (Math.abs(v) >= 0.0005) out.add(ItemMove(d, Math.abs(v), v > 0, "wazan"))
        }
        return out
    }

    /** Purane lock ke din order ke liye rakha maal (net, langadi) */
    fun reservedAt(list: List<Doc>, c: QuickDay.Ctx, ds: String): Pair<Double, Double> {
        var n = 0.0; var m = 0.0
        list.forEach { i ->
            val st = js(i["status"])
            if (!truthy(i["reservedDate"]) && st != "order_reserved") return@forEach
            if (!QuickDay.isGold(c, i)) return@forEach
            val rd = day(i.or("reservedDate", "addedDate", "date") ?: "")
            if (rd.isEmpty() || rd > ds) return@forEach
            if (st != "order_reserved" && !(st == "sold" && day(i["soldDate"]) > ds)) return@forEach
            if (QuickDay.isMixInv(i)) m += net(i) else n += net(i)
        }
        return n to m
    }

    class Clue(val t: String, val w: Double, val y: String)
    fun clues(farak: Double, start: String, today: String, lock: Doc?, D: QuickDay.Data): List<Clue> {
        val out = ArrayList<Clue>(); val f = Math.abs(farak); val c = D.ctx
        fun nm(i: Doc) = listOf(js(i["barcode"]), js(i.or("category", "itemName", "name"))).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Item" }
        D.inventory.filter { i -> val st = js(i["status"])
            QuickDay.isGold(c, i) && Math.abs(net(i) - f) < 0.0005 && (if (farak > 0) st == "stock" || st == "order_reserved" else (st == "sold" || st == "removed") && day(i.or("removeDate", "soldDate")) > start)
        }.take(6).forEach { out.add(Clue(nm(it), net(it), "Iska wazan bilkul farak jitna hai" + if (truthy(it["removeCancelled"])) " (pehle hataya tha, phir wapas aaya)" else "")) }
        if (farak > 0) {
            val by = D.inventory.associateBy { js(it["id"]) }; var n = 0
            D.sales.forEach { s ->
                if (js(s["status"]) == "cancelled") return@forEach
                s.list("items").forEach { i ->
                    if (truthy(i["isOldGold"]) || n >= 6) return@forEach
                    val v = by[js(i.or("id", "stockId"))] ?: return@forEach
                    if (js(v["status"]) == "stock" && QuickDay.isGold(c, v) && net(v) > 0 && Math.abs(net(v) - net(i)) < 0.0005) { n++; out.add(Clue(nm(v), net(v), "Bill ${js(s["invoiceNo"])} me bika hua hai, par stock me bhi hai")) }
                }
            }
        }
        val lk = try { Instant.parse(js(lock?.get("lockedAt"))).toEpochMilli() } catch (_: Exception) { null }
        fun late(x: Doc): Boolean { val id = js(x["id"]); val d = day(x["date"]); return lk != null && Regex("\\d{13}").matches(id) && id.toLong() > lk && d.isNotEmpty() && d <= start }
        D.purchases.filter { late(it) }.take(5).forEach { out.add(Clue("Purchase " + js(it["category"]), QuickDay.pn(it.or("totalWeight", "totalNetWeight", "totalNetWt")), "Lock ke baad ${day(it["date"])} ki tareekh me daali")) }
        D.sales.filter { late(it) && js(it["status"]) != "cancelled" }.take(5).forEach { out.add(Clue("Bill " + js(it["invoiceNo"]), 0.0, "Lock ke baad ${day(it["date"])} ki tareekh me bana")) }
        D.orders.filter { js(it["status"]) == "cancelled" && js(it["jobType"]) != "Repair" && day(it["cancelledAt"]) > start && day(it["cancelledAt"]) <= today }.take(5)
            .forEach { out.add(Clue("Order " + js(it.or("invoiceNo", "id")), 0.0, "Cancel hua: iska maal / karigar ka sona stock me wapas aaya ho sakta hai")) }
        if (lock?.get("autoLocked") == true) out.add(Clue("$start apne aap lock hua tha", 0.0, "Us din ka closing hisaab se bana, inventory se nahi. Us din ka farak bhi aaj isi me dikhta hai"))
        return out
    }
}
