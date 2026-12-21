package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * customers.html (Grahak 360) hubahu:
 *  saveCustDue (bill ka baaki, "Cashbook Udhari Recovery" + settledSales), saveHiName, saveDupMobile / saveNoMobile,
 *  CRM pipeline: saveLead / logFollowUp / sendOffer / markInqDone, loyalty coins (making ka 10%) + redeemCoinsPrompt,
 *  applyDepToUdhari (jama ko Udhari Diya me lagao, cashbook me kuch nahi).
 */
object Cust360 {
    private val db get() = Repo.db
    private val zone = ZoneId.systemDefault()
    private var lastId = 0L
    @Synchronized private fun newId(): Long { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n }
    private fun n(v: Any?) = anyNum(v)
    private fun r2(v: Double) = Math.floor(v * 100 + 0.5) / 100
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun did(d: Map<String, Any?>) = (d["_docId"] ?: d["id"])?.toString() ?: ""
    private fun same(a: Any?, b: Any?) = a != null && a.toString() == b?.toString()
    @Suppress("UNCHECKED_CAST")
    private fun lst(v: Any?): MutableList<MutableMap<String, Any?>> = ((v as? List<*>) ?: emptyList<Any>()).mapNotNull { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) as MutableMap<String, Any?> } }.toMutableList()
    private val tsFmt = DateTimeFormatter.ofPattern("d MMM, hh:mm a", Locale("en", "IN"))
    fun stamp(): String = LocalDateTime.now().format(tsFmt).replace("AM", "am").replace("PM", "pm")

    // ---------------- mobile ----------------
    fun norm(v: Any?) = (v?.toString() ?: "").filter { it.isDigit() }.takeLast(10)
    fun dupGroups(custs: List<Doc>): List<Pair<String, List<Doc>>> {
        val g = LinkedHashMap<String, MutableList<Doc>>()
        custs.forEach { c -> val m = norm(c["mobile"]); if (m.isNotEmpty() && !Regex("^0+$").matches(m)) g.getOrPut(m) { ArrayList() }.add(c) }
        return g.entries.filter { it.value.size > 1 }.sortedByDescending { it.value.size }.map { it.key to it.value }
    }
    fun noMobile(custs: List<Doc>) = custs.filter { c ->
        val nm = c.str("name"); val m = norm(c["mobile"])
        nm.isNotBlank() && nm.trim().lowercase() != "walk-in" && (m.isEmpty() || Regex("^(\\d)\\1+$").matches(m) || m.length != 10)
    }.sortedBy { it.str("name") }

    private fun takenBy(id: String, nm: String, custs: List<Doc>) = custs.filter { it.str("id") != id && norm(it["mobile"]) == nm }

    suspend fun saveDupMobile(c: Doc, newMob: String, custs: List<Doc>) {
        val nm = norm(newMob)
        if (nm.isEmpty()) throw IllegalStateException("Mobile number daalein.")
        if (nm == norm(c["mobile"])) throw IllegalStateException("Ye wahi purana number hai. Naya number daalein.")
        val o = takenBy(c.str("id"), nm, custs)
        if (o.isNotEmpty()) throw IllegalStateException("Ye number bhi pehle se ${o.take(3).joinToString(", ") { it.str("name") }} ka hai. Doosra number daalein.")
        db.collection("customers").document(did(c)).bSet(mapOf("mobile" to newMob.trim()), SetOptions.merge())
    }
    suspend fun saveNoMobile(c: Doc, v: String, custs: List<Doc>) {
        val nm = norm(v)
        if (nm.length != 10 || Regex("^(\\d)\\1+$").matches(nm)) throw IllegalStateException("Sahi 10 ank ka mobile number daalo.")
        val o = takenBy(c.str("id"), nm, custs)
        if (o.isNotEmpty()) throw IllegalStateException("Ye number pehle se ${o.take(3).joinToString(", ") { it.str("name") }} ka hai. Doosra number daalo.")
        db.collection("customers").document(did(c)).bSet(mapOf("mobile" to nm), SetOptions.merge())
    }

    // ---------------- Hindi naam ----------------
    fun hiPending(custs: List<Doc>, sales: List<Doc>, loans: List<Doc>, orders: List<Doc>, deps: List<Doc>): List<Doc> {
        val last = HashMap<String, Long>()
        fun mark(id: Any?, d: Any?) { if (id == null) return; val t = Fmt.parse(d)?.atZone(zone)?.toInstant()?.toEpochMilli() ?: 0L; val k = id.toString(); if ((last[k] ?: -1L) < t) last[k] = t }
        sales.forEach { mark(it["customerId"], it["date"]) }; loans.forEach { mark(it["customerId"], it["date"]) }
        orders.forEach { mark(it["customerId"], it["orderDate"] ?: it["date"]) }; deps.forEach { mark(it["customerId"], it["date"]) }
        return custs.filter { it.str("name").isNotBlank() && !truthy(it["nameHi"]) }
            .sortedWith(compareByDescending<Doc> { last[it.str("id")] ?: 0L }.thenBy { it.str("name") })
    }
    suspend fun saveHi(c: Doc, v: String) {
        if (v.isBlank()) throw IllegalStateException("Hindi naam khaali hai")
        db.collection("customers").document(did(c)).bSet(mapOf("nameHi" to v.trim()), SetOptions.merge())
    }

    // ---------------- loyalty coins ----------------
    fun coins(c: Doc, sales: List<Doc>): Long {
        var mk = 0.0
        sales.filter { same(it["customerId"], c["id"]) && it["status"] != "cancelled" }.forEach { s ->
            s.list("items").forEach { i -> if (!truthy(i["isOldGold"]) && truthy(i["makingAmount"])) mk += n(i["makingAmount"]) }
        }
        return Math.floor(mk * 0.10).toLong() - n(c["redeemedCoins"]).toLong()
    }
    suspend fun redeem(c: Doc, amt: Int, avail: Long) = pakka { redeem0(c, amt, avail) } // v116
    private suspend fun redeem0(c: Doc, amt: Int, avail: Long) {
        if (amt <= 0) throw IllegalStateException("Sahi number daalo.")
        if (amt > avail) throw IllegalStateException("Jitne coins hain usse zyada nahi kaat sakte!")
        val ref = db.collection("customers").document(did(c))
        val cur = n(ref.bGet().get("redeemedCoins"))
        ref.bSet(mapOf("redeemedCoins" to j(cur + amt)), SetOptions.merge())
    }

    // ---------------- bill ka baaki (saveCustDue) ----------------
    suspend fun custDue(saleDocId: String, amt: Double, mode: String, day: LocalDate, lock: Writer.Lock?): Double = pakka { custDue0(saleDocId, amt, mode, day, lock) } // v116
    private suspend fun custDue0(saleDocId: String, amt: Double, mode: String, day: LocalDate, lock: Writer.Lock?): Double {
        val ref = db.collection("sales").document(saleDocId)
        val sale = ref.bGet().data ?: throw IllegalStateException("Bill nahi mila.")
        val due = n(sale["pendingAmount"])
        if (amt <= 0) throw IllegalStateException("Raqam daalein.")
        if (amt > due + 0.5) throw IllegalStateException("Baki sirf ${Fmt.rs(due)} hai. Isse zyada nahi le sakte.")
        val now = LocalTime.now()
        val iso = if (day == LocalDate.now()) Instant.now().toString() else LocalDateTime.of(day, LocalTime.of(now.hour, now.minute)).atZone(zone).toInstant().toString()
        val cfIso = lock?.let { it.target.atTime(0, 5).atZone(zone).toInstant().toString() } ?: iso
        val cust = sale["customerId"]?.let { try { db.collection("customers").document(it.toString()).bGet().data } catch (_: Exception) { null } }
        val cName = cust?.str("name")?.ifBlank { null } ?: sale.str("customerName").ifBlank { "Customer" }
        val inv = sale.str("invoiceNo").ifBlank { sale.str("id") }
        val id = newId().toString()
        // pehle cashbook, phir bill (db.js: settledSales ki tareekh bhi lock ke baad wali)
        db.collection("cashflow").document(id).bSet(linkedMapOf<String, Any?>("date" to cfIso, "type" to "IN", "mode" to mode, "category" to "Purani Udhari Jama", "amount" to j(amt),
            "customerId" to sale["customerId"], "customerName" to cName, "partyName" to cName, "saleId" to sale["id"],
            "settledSales" to listOf(linkedMapOf("saleId" to sale["id"], "amount" to j(amt), "date" to iso)),
            "note" to "Purani Udhari Jama from $cName (Bill #$inv)", "isManual" to true, "id" to id))
        val left = Math.max(0.0, r2(due - amt))
        val ps = lst(sale["payments"]); ps.add(linkedMapOf("mode" to mode, "amount" to j(amt), "date" to iso, "note" to "Cashbook Udhari Recovery"))
        ref.bSet(mapOf("pendingAmount" to j(left), "paidAmount" to j(n(sale["paidAmount"]) + amt), "payments" to ps), SetOptions.merge())
        return left
    }

    // ---------------- CRM pipeline ----------------
    val REASONS = listOf("Item Not in Stock", "Kaam (Yaad)", "Waiting for Rate Drop", "Out of Budget", "Didn't Like Design", "Just Browsing")
    val OCCASIONS = listOf("None", "Marriage", "Anniversary", "Engagement")
    class Lead(val c: Doc, val idx: Int, val q: Doc)
    fun pipeline(custs: List<Doc>) = custs.flatMap { c -> c.list("inquiries").mapIndexedNotNull { i, q -> if (q["status"] == "Done") null else Lead(c, i, q) } }
    /** website ka action button: (label, WhatsApp message) ya null = "Ho gaya" */
    fun offerFor(q: Doc): Pair<String, String>? {
        val reason = q.str("reason"); val occ = q.str("occasion")
        if (reason == "Kaam (Yaad)") return null
        return when {
            reason == "Waiting for Rate Drop" -> "📉 Rate Alert bhejo" to "Rate Dropped! Come to store."
            reason == "Item Not in Stock" -> "🖼 Item Photos bhejo" to "Aapke pasand ka item market se aa gaya hai, Photos check karein."
            occ.isNotEmpty() && occ != "None" -> "🎁 Event Offer bhejo" to "Special $occ Discount inside!"
            else -> "🏷 General Offer bhejo" to "Special Discount on ${q["item"]}"
        }
    }

    suspend fun saveLead(name: String, mobile: String, item: String, task: String, reason: String, price: String, occasion: String, date: String, custs: List<Doc>) {
        if (name.isBlank() || mobile.isBlank() || item.isBlank()) throw IllegalStateException("Naam, mobile aur dekha hua item zaroori hai.")
        var ref = custs.firstOrNull { it.str("mobile") == mobile }?.let { db.collection("customers").document(did(it)) }
        if (ref == null) {
            val nm = norm(mobile)
            if (nm.isNotEmpty() && !Regex("^0+$").matches(nm)) {
                val same = custs.filter { norm(it["mobile"]) == nm }
                if (same.isNotEmpty()) throw IllegalStateException("Mobile $mobile pehle se in customer ka hai: ${same.take(5).joinToString { it.str("name") }}.")
            }
            val id = newId().toString()
            db.collection("customers").document(id).bSet(linkedMapOf("name" to name, "mobile" to mobile, "tags" to emptyList<Any>(), "redeemedCoins" to 0L,
                "joined" to Instant.now().toString(), "inquiries" to emptyList<Any>(), "id" to id))
            ref = db.collection("customers").document(id)
        }
        val cur = ref.bGet().data ?: throw IllegalStateException("Customer nahi mila")
        val inq = lst(cur["inquiries"])
        inq.add(linkedMapOf("id" to newId(), "item" to item, "task" to task, "reason" to reason, "price" to price, "occasion" to occasion, "date" to date,
            "status" to "Active", "history" to listOf("[${stamp()}] Store visit recorded. Added to CRM.")))
        ref.bSet(mapOf("inquiries" to inq), SetOptions.merge())
    }

    private suspend fun withInq(c: Doc, idx: Int, f: (MutableMap<String, Any?>) -> Unit) {
        val ref = db.collection("customers").document(did(c))
        val cur = ref.bGet().data ?: throw IllegalStateException("Customer nahi mila")
        val inq = lst(cur["inquiries"])
        if (idx !in inq.indices) throw IllegalStateException("Ye entry nahi mili")
        f(inq[idx])
        ref.bSet(mapOf("inquiries" to inq), SetOptions.merge())
    }
    @Suppress("UNCHECKED_CAST")
    private fun pushHist(q: MutableMap<String, Any?>, line: String) { q["history"] = listOf(line) + ((q["history"] as? List<Any?>) ?: emptyList()) }
    suspend fun followUp(c: Doc, idx: Int, text: String) { if (text.isBlank()) return; withInq(c, idx) { pushHist(it, "[${stamp()}] $text") } }
    suspend fun offerSent(c: Doc, idx: Int, msg: String) = withInq(c, idx) { pushHist(it, "[${stamp()}] WhatsApp Sent: $msg") }
    suspend fun markDone(c: Doc, idx: Int) = withInq(c, idx) { it["status"] = "Done"; it["doneAt"] = Instant.now().toString(); pushHist(it, "[${stamp()}] ✓ Kaam ho gaya") }
    fun waText(name: String, msg: String) = "Hello $name,\n$msg\n\nGreetings from *Bharti Jewellers*!"
    fun waPhone(mobile: String): String {
        var p = mobile.filter { it.isDigit() }
        if (p.length == 10) p = "91$p"
        return p
    }

    // ---------------- jama ko Udhari Diya me lagao ----------------
    fun openUdhari(custId: String, deps: List<Doc>) = deps.filter { same(it["customerId"], custId) && it["type"] == "DUE_CORRECTION" && it["source"] == "udhari_given" && n(it["amount"]) > 0.005 }
        .sortedBy { Fmt.parse(it["date"]) ?: LocalDateTime.MIN }
    fun usedFromDep(depId: Any?, deps: List<Doc>) = r2(deps.filter { it["type"] == "OUT" && it["source"] == "udhari_adjust" && same(it["adjFromDepId"], depId) }.sumOf { n(it["amount"]) })
    /** aggregateData ka depBalance */
    fun depBalance(custId: String, deps: List<Doc>): Double {
        var b = 0.0
        deps.filter { same(it["customerId"], custId) }.forEach { d ->
            when (d["type"]) { "IN" -> b += n(d["amount"]); "OUT" -> b -= n(d["amount"]); "ADV_CORRECTION" -> b += Math.max(0.0, n(d["amount"]) - n(d["appliedToBills"])) }
        }
        return b
    }
    class DepRow(val dep: Doc, val left: Double)
    /** "Udhari me lagao" wali jama entry (tabhi jab udhari bhi baaki aur jama bhi) */
    fun adjustable(custId: String, deps: List<Doc>): List<DepRow> {
        val udh = r2(openUdhari(custId, deps).sumOf { n(it["amount"]) }); val bal = r2(depBalance(custId, deps))
        if (udh <= 0.5 || bal <= 0.5) return emptyList()
        return deps.filter { same(it["customerId"], custId) && it["type"] == "IN" }.map { DepRow(it, r2(n(it["amount"]) - usedFromDep(it["id"], deps))) }.filter { it.left > 0.5 }
    }
    fun maxAdjust(custId: String, r: DepRow, deps: List<Doc>) = r2(minOf(r.left, r2(depBalance(custId, deps)), r2(openUdhari(custId, deps).sumOf { n(it["amount"]) })))
    fun plan(custId: String, amt: Double, deps: List<Doc>): List<Pair<Doc, Double>> {
        val out = ArrayList<Pair<Doc, Double>>(); var rem = amt
        for (u in openUdhari(custId, deps)) { if (rem <= 0.005) break; val x = r2(Math.min(n(u["amount"]), rem)); out.add(u to x); rem = r2(rem - x) }
        return out
    }
    /** Lautata hai jo Udhari Diya update nahi hue */
    suspend fun applyDep(c: Doc, dep: Doc, amt: Double, deps: List<Doc>): List<String> = pakka { applyDep0(c, dep, amt, deps) } // v116
    private suspend fun applyDep0(c: Doc, dep: Doc, amt: Double, deps: List<Doc>): List<String> {
        val p = plan(c.str("id"), amt, deps)
        val nowIso = Instant.now().toString()
        val adjId = newId().toString()
        db.collection("deposits").document(adjId).bSet(linkedMapOf("id" to adjId, "date" to nowIso, "customerId" to c["id"], "custName" to c["name"], "type" to "OUT", "amount" to j(amt),
            "mode" to "Adjust", "source" to "udhari_adjust", "adjFromDepId" to dep["id"], "adjTo" to p.map { (u, x) -> linkedMapOf("depId" to u["id"], "amount" to j(x)) },
            "note" to "Jama se Udhari Diya me adjust (cashbook me nahi)"))
        val failed = ArrayList<String>()
        for ((u, x) in p) try {
            val ps = lst(u["payments"]); ps.add(linkedMapOf("mode" to "Jama se adjust", "amount" to j(x), "date" to nowIso, "note" to "Deposit (jama) se adjust, cashbook me nahi", "fromDepId" to dep["id"], "adjId" to adjId))
            db.collection("deposits").document(did(u)).bSet(mapOf("amount" to j(r2(n(u["amount"]) - x)), "payments" to ps), SetOptions.merge())
        } catch (_: Exception) { failed.add("Udhari Diya ${Fmt.date(u["date"])}: ${Fmt.rs(x)}") }
        return failed
    }
}
