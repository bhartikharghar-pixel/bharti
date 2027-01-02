package com.bharti.pro.data

import java.time.Instant
import java.time.LocalDate

/**
 * LOCK ho chuke din ka bill (website metal-milan.js bjLockDay / bjBillHist / billView / billLines / ogMoves hubahu — dono saath badlo).
 * Edit / cancel se pehle ka bill sale.billHist me rehta hai: [{ at, day, kind, before, val, og, pend, back, more }].
 * Purane din ka page jaisa tha waisa hi, wapasi usi din ke page par jis din hui. Jama = Nama hamesha; cash / UPI ki line alag se cashbook se.
 */
object BillHist {
    private val BKEYS = listOf("invoiceNo", "customerId", "customerName", "salesmanName", "mode", "jobType", "orderType", "type", "orderId", "advanceAmount", "grandTotal", "paidAmount", "pendingAmount", "oldGoldDeduction")
    private val IKEYS = MetalMilan.FIELDS + listOf("isOldGold", "total", "finalNet")
    private fun js(v: Any?) = QuickDay.js(v)
    private fun num(v: Any?) = QuickDay.pf(v)
    private fun r2(v: Double) = Math.round(v * 100) / 100.0
    private fun f3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v

    /** day = aaj ki entry kis din jayegi (lock ho to agla khula din), last = aakhri lock din */
    class LockDay(val day: String, val last: String)
    suspend fun lockDay(): LockDay = lockDay(Writer.lockedDays(), LocalDate.now())
    fun lockDay(locked: List<String>, today: LocalDate): LockDay {
        val last = locked.maxOrNull() ?: ""
        var d = today.toString()
        if (last.isNotEmpty() && d <= last) { var t = LocalDate.parse(last).plusDays(1); while (t.toString() in locked) t = t.plusDays(1); d = t.toString() }
        return LockDay(d, last)
    }

    private fun snap(s: Doc): Doc {
        val o = LinkedHashMap<String, Any?>()
        BKEYS.forEach { k -> if (s[k] != null) o[k] = s[k] }
        o["items"] = s.list("items").map { i -> LinkedHashMap<String, Any?>().also { x -> IKEYS.forEach { k -> val v = i[k]; if (v is String || v is Number || v is Boolean) x[k] = v } } }
        if (s["payments"] is List<*>) o["payments"] = s.list("payments").map { q -> LinkedHashMap<String, Any?>().also { x -> listOf("mode", "amount", "date", "note").forEach { k -> if (q[k] != null) x[k] = q[k] } } }
        return o
    }
    private fun isOrder(s: Doc) = num(s["advanceAmount"]) != 0.0 || js(s.or("jobType", "orderType")).lowercase().contains("order")
    private fun isRepair(s: Doc) = js(s.or("jobType", "type")).lowercase().contains("repair")
    private fun netOf(i: Doc) = if (i["netWt"] != null) num(i["netWt"]) else num(i.or("weight", "grossWt"))
    private fun nameOf(i: Doc) = js(i.or("category", "itemName", "name"))
    private class D(val n: String) { var w = 0.0; var c = 0 }
    private fun itemDiff(a: List<Doc>, b: List<Doc>): Pair<String, String> {
        val m = LinkedHashMap<String, D>()
        fun add(l: List<Doc>, g: Int) = l.forEach { i -> if (truthy(i["isOldGold"])) return@forEach
            val k = js(i.or("id", "stockId", "barcode")).ifEmpty { nameOf(i) }
            val x = m.getOrPut(k) { D(nameOf(i).ifEmpty { "Item" }) }; x.w += g * netOf(i); x.c += g }
        add(a, 1); add(b, -1)
        fun txt(s: Int) = m.values.filter { x -> s * x.w > 0.0005 || (Math.abs(x.w) <= 0.0005 && s * x.c > 0) }.joinToString(", ") { x -> x.n + if (Math.abs(x.w) > 0.0005) " " + f3(Math.abs(x.w)) + "g" else "" }
        return txt(1) to txt(-1)
    }
    private fun value(s: Doc) = num(s["paidAmount"]) + num(s["pendingAmount"]) + Math.abs(num(s["oldGoldDeduction"]))

    /** new = null -> cancel. Lock din ka bill nahi to purani list hi */
    fun add(old: Doc, new: Doc?, lk: LockDay): List<Doc> {
        val prev = old.list("billHist")
        val d0 = QuickDay.day(old["date"])
        if (js(old["status"]) == "cancelled" || truthy(old["isOldKhataEntry"]) || isRepair(old) || lk.last.isEmpty() || d0 > lk.last) return prev
        val e = linkedMapOf<String, Any?>("at" to Instant.now().toString(), "day" to lk.day, "kind" to if (new != null) "edit" else "cancel", "before" to snap(old), "pend" to j(num(old["pendingAmount"])))
        if (isOrder(old)) {
            e["val"] = j(r2(Math.max(0.0, num(old["pendingAmount"])) - Math.max(0.0, num(new?.get("pendingAmount"))))); e["og"] = 0L; e["order"] = true
        } else {
            e["val"] = j(r2(value(old) - (new?.let { value(it) } ?: 0.0)))
            e["og"] = j(r2(Math.abs(num(old["oldGoldDeduction"])) - Math.abs(num(new?.get("oldGoldDeduction")))))
        }
        val (back, more) = itemDiff(old.list("items"), new?.list("items") ?: emptyList())
        e["back"] = back; e["more"] = more
        return prev + e
    }

    private fun before(e: Doc): Doc {
        @Suppress("UNCHECKED_CAST") return e["before"] as Map<String, Any?>
    }
    private fun hist(s: Doc) = if (s["billHist"] == null) emptyList() else s.list("billHist").filter { truthy(it["day"]) && it["before"] is Map<*, *> }

    /** Bill ke apne din ka roop: lock ke waqt jaisa tha (badla na ho to wahi object) */
    fun view(s: Doc): Doc {
        val h = hist(s); if (h.isEmpty()) return s
        val b = before(h[0])
        return HashMap<String, Any?>(s).also { v ->
            v["status"] = "completed"; v["items"] = b["items"]
            (BKEYS + "payments").forEach { k -> if (b[k] != null) v[k] = b[k] else v.remove(k) }
        }
    }

    class L(val key: String, val amt: Double, val isIn: Boolean, val mid: String, val right: String, val rec: Doc)
    fun lines(s: Doc, day: String, custName: (Any?) -> String?): List<L> {
        val out = ArrayList<L>()
        hist(s).forEach { e ->
            if (js(e["day"]) != day) return@forEach
            val b = before(e)
            val no = js(b["invoiceNo"]).ifEmpty { js(s.or("invoiceNo", "id")) }
            val who = custName(b["customerId"])?.ifEmpty { null } ?: js(b["customerName"]).ifEmpty { "Customer" }
            val canc = js(e["kind"]) == "cancel"; val what = if (canc) "Bill cancel" else "Bill badla"; val mid = "$who - Bill #$no"
            val rec = linkedMapOf<String, Any?>("id" to s["id"], "items" to emptyList<Any?>(), "grandTotal" to 0L, "date" to if (QuickDay.day(e["at"]) == day) e["at"] else "")
            if (truthy(s["orderId"])) rec["orderId"] = s["orderId"]
            val v = num(e["val"]); val o = num(e["og"]); val c = r2(v - o)
            fun put(key: String, amt: Double, isIn: Boolean, right: String) { if (amt > 0.004) out.add(L(key, amt, isIn, mid, right, rec)) }
            val backT = js(e["back"]); val moreT = js(e["more"])
            val back = if (canc && s["stockReturned"] == false) "maal stock me nahi liya" else if (backT.isNotEmpty()) "Maal wapas: $backT" else "Rakam kam hui"
            put("SaleReturn", v, false, "$what. $back")
            put("Sale", -v, true, "$what. " + if (moreT.isNotEmpty()) "Naya maal: $moreT" else "Rakam badhi")
            put("Other In", o, true, "$what. Purana maal (exchange) wapas diya")
            put("OldGold", -o, false, "$what. Purana maal aur aaya")
            put("SaleDueRecv", c, true, if (num(e["pend"]) > 0.5) "Maal wapas, udhari kam (paisa nahi)" else "Maal wapas, grahak ke naam jama (paisa nahi)")
            put("SaleDueGiven", -c, false, "Bill badla, grahak ke naam")
        }
        return out
    }

    /** Purana sona: bill badalne / cancel par us din kitna wapas gaya / aaya */
    fun ogMoves(s: Doc): List<MetalMilan.Flow> {
        val h = hist(s); if (h.isEmpty() || truthy(s["orderId"])) return emptyList()
        fun og(l: List<Doc>) = l.filter { truthy(it["isOldGold"]) }
        fun k(i: Doc) = js(i["purity"]) + "|" + f3(anyNum(i["weight"]))
        fun less(a: List<Doc>, b: List<Doc>): List<Doc> { val c = HashMap<String, Int>(); b.forEach { c[k(it)] = (c[k(it)] ?: 0) + 1 }
            return a.filter { val n = c[k(it)] ?: 0; if (n > 0) { c[k(it)] = n - 1; false } else true } }
        val out = ArrayList<MetalMilan.Flow>()
        h.forEachIndexed { n, e ->
            val canc = js(e["kind"]) == "cancel"
            val a = og(before(e).list("items")); val b = if (n + 1 < h.size) og(before(h[n + 1]).list("items")) else if (canc) emptyList() else og(s.list("items"))
            less(a, b).forEach { out.add(MetalMilan.Flow(js(e["day"]), it, false, "og")) }; less(b, a).forEach { out.add(MetalMilan.Flow(js(e["day"]), it, true, "og")) }
        }
        return out
    }
}
