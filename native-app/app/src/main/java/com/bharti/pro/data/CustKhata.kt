package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Grahak khata (deposits.html) hubahu:
 *  calculateKhata (bill ka baaki + advance IN/OUT + corrections), renderLedger (Jama / Nama),
 *  applyCorrectionsToBills, processPayment (purane bill pehle, bacha advance), Refund, saveIndependentAdvance,
 *  saveBulkOldBalance (purana khata), saveCorrection (bina cashbook).
 */
object CustKhata {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun ts(v: Any?): Long = Fmt.parse(v)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: 0L
    private fun r2(v: Double) = Math.round(v * 100) / 100.0

    fun corrLeft(d: Map<String, Any?>) = Math.max(0.0, pf(d["amount"]) - pf(d["appliedToBills"]))
    fun billNo(b: Map<String, Any?>) = b.str("invoiceNo").ifEmpty { "INV-" + b.str("id").takeLast(4).uppercase() }

    class K(val c: Doc, val totalDue: Double, val totalAdvance: Double, val deposits: List<Doc>, val bills: List<Doc>,
            /** v171: purani book ka jama (bill _docId, payment) */ val oldPays: List<Pair<String, Map<String, Any?>>> = emptyList()) {
        val net get() = totalAdvance - totalDue
        val id get() = c.str("id")
    }

    /** calculateKhata */
    fun calc(customers: List<Doc>, sales: List<Doc>, deposits: List<Doc>): List<K> {
        val sByC = sales.filter { it.str("status") != "cancelled" }.groupBy { it.str("customerId") }
        val dByC = deposits.groupBy { it.str("customerId") }
        val out = ArrayList<K>()
        customers.forEach { c ->
            val id = c.str("id")
            var due = 0.0
            val pend = ArrayList<Doc>()
            (sByC[id] ?: emptyList()).forEach { s -> val p = pf(s["pendingAmount"]); if (p > 0) { due += p; pend.add(s) } }
            var adv = 0.0
            val ds = dByC[id] ?: emptyList()
            ds.forEach { d ->
                when (d.str("type")) {
                    "IN" -> adv += pf(d["amount"]); "OUT" -> adv -= pf(d["amount"])
                    "DUE_CORRECTION" -> due += pf(d["amount"]); "ADV_CORRECTION" -> adv += corrLeft(d)
                }
            }
            val net = adv - due
            val old = (sByC[id] ?: emptyList()).flatMap { s -> s.list("payments").filter { OldBook.isOld(it) }.map { s.str("_docId") to it } }.sortedBy { ts(it.second["date"]) }
            if (due > 0 || adv > 0 || net != 0.0 || ds.isNotEmpty() || old.isNotEmpty()) out.add(K(c, due, adv, ds, pend.sortedBy { ts(it["date"]) }, old))
        }
        return out.sortedWith { a, b ->
            when {
                a.net < 0 && b.net < 0 -> a.net.compareTo(b.net)
                a.net < 0 -> -1
                b.net < 0 -> 1
                else -> b.net.compareTo(a.net)
            }
        }
    }

    class Row(val t: Long, val text: String, val note: String, val jama: Double, val nama: Double)

    /** v191 (deposits.html billLedgerRows): poora bill Nama, us bill ka har payment apni tareekh par Jama. Baaki wahi: Nama - Jama = pendingAmount.
     *  Jo paisa payments me nahi likha wo ek alag Jama line; payments zyada nikle to purana tareeka: sirf baaki. */
    fun billRows(b: Doc): List<Row> {
        val pend = pf(b["pendingAmount"]); val tot = pf(b["grandTotal"]); val t = ts(b["date"]); val no = billNo(b)
        val pays = ((b["payments"] as? List<*>) ?: emptyList<Any>()).mapNotNull { it as? Map<*, *> }.filter { pf(it["amount"]) != 0.0 }
        val rest = r2(tot - pend - pays.sumOf { pf(it["amount"]) })
        val old = if (truthy(b["isOldKhataEntry"])) b.str("note") else ""
        if (tot - pend <= 0.5 || rest < -0.5 || pays.any { pf(it["amount"]) < 0 })
            return listOf(Row(t, "Bill $no", if (tot > pend) "Bill ${Fmt.rs(tot)}, baki ${Fmt.rs(pend)}" else old, 0.0, pend))
        val small = Math.abs(rest) <= 0.5 // paise ka farak: khate ka baaki hu-ba-hu rahe
        val out = arrayListOf(Row(t, "Bill $no", (if (old.isNotEmpty()) "$old — " else "") + "baki ${Fmt.rs(pend)}", 0.0, if (small) r2(tot - rest) else tot))
        fun day(x: Long) = Instant.ofEpochMilli(x).atZone(ZoneId.systemDefault()).toLocalDate()
        pays.forEach { p ->
            val pt = ts(p["date"]); val m = p["mode"]?.toString().orEmpty()
            out.add(Row(if (pt == 0L || pt < t && day(pt) == day(t)) t else pt, if (m == "ADV") "Advance se" else "Jama (${m.ifEmpty { "Paisa" }})", "Bill $no", pf(p["amount"]), 0.0))
        }
        if (!small) out.add(Row(t, "Jama / adjust", "Bill $no (tareekh nahi likhi)", rest, 0.0))
        return out
    }

    /** renderLedger: rows (purane pehle) */
    fun ledger(k: K): List<Row> {
        val rows = ArrayList<Row>()
        k.deposits.forEach { d ->
            val amt = pf(d["amount"]); if (amt == 0.0) return@forEach
            val mode = if (d.str("mode").isNotEmpty()) " (${d.str("mode")})" else ""
            val t = ts(d["date"])
            when {
                d.str("type") == "IN" -> rows.add(Row(t, "Advance Jama$mode", d.str("note"), amt, 0.0))
                d.str("type") == "ADV_CORRECTION" -> { val l = corrLeft(d); if (l > 0.5) rows.add(Row(t, "Jama (Correction)", d.str("note") + if (l < amt) " — ${Fmt.rs(amt - l)} bill me adjust" else "", l, 0.0)) }
                d.str("type") == "OUT" && d.str("source") == "udhari_adjust" -> rows.add(Row(t, "Udhari Diya me adjust", d.str("note"), 0.0, amt))
                d.str("type") == "OUT" -> rows.add(Row(t, "Wapas Diya (Refund)$mode", d.str("note"), 0.0, amt))
                d.str("type") == "DUE_CORRECTION" -> rows.add(Row(t, "Baki (Correction)", d.str("note"), 0.0, amt))
            }
        }
        k.bills.forEach { b ->
            rows.addAll(billRows(b))
        }
        return rows.sortedBy { it.t }
    }
    /** Jahan balance ₹0 hua uske upar ki entries (default me chhupi) */
    fun clearedCount(rows: List<Row>): Int { var cut = -1; var chk = 0.0; rows.forEachIndexed { i, r -> chk += r.jama - r.nama; if (Math.abs(chk) < 0.5) cut = i }; return cut + 1 }

    private fun lockIso(t: LocalDate) = t.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString()
    /** JS new Date("YYYY-MM-DD").toISOString() = UTC aadhi raat */
    fun dayIso(d: LocalDate) = d.atStartOfDay().toInstant(ZoneOffset.UTC).toString().let { if (it.length == 20) it.dropLast(1) + ".000Z" else it }
    private fun localDayOf(iso: String) = Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()

    private suspend fun cashflow(date: String, type: String, mode: String, cat: String, amount: Double, note: String) {
        val lk = Writer.checkLock(localDayOf(date))
        val id = newId()
        db.collection("cashflow").document(id).bSet(linkedMapOf("date" to (lk?.let { lockIso(it.target) } ?: date), "type" to type, "mode" to mode, "category" to cat,
            "amount" to j(amount), "note" to note, "id" to id))
    }
    private suspend fun deposit(m: LinkedHashMap<String, Any?>) {
        val d = m["date"]?.toString()
        if (d != null) OfficeWriter.recordLock(localDayOf(d))?.let { m["date"] = lockIso(it.target) }
        val id = newId(); m["id"] = id
        db.collection("deposits").document(id).bSet(m)
    }
    private fun numId(id: String): Any = id.toLongOrNull() ?: id   // JS parseInt(custId)

    /** applyCorrectionsToBills: Correction se jama ho aur bill baaki hon to bill me adjust (purana pehle). Kuch badla to true */
    suspend fun applyCorrections(sales: List<Doc>, deposits: List<Doc>): Boolean = pakka { applyCorrections0(sales, deposits) } // v116
    private suspend fun applyCorrections0(sales: List<Doc>, deposits: List<Doc>): Boolean {
        var changed = false
        val byCust = deposits.filter { it.str("type") == "ADV_CORRECTION" && corrLeft(it) > 0.5 }.groupBy { it.str("customerId") }
        for ((cid, list) in byCust) {
            val bills = sales.filter { it.str("customerId") == cid && it.str("status") != "cancelled" && pf(it["pendingAmount"]) > 0.5 }.sortedBy { ts(it["date"]) }
                .map { LinkedHashMap<String, Any?>(it) }
            if (bills.isEmpty()) continue
            for (corr0 in list.sortedBy { ts(it["date"]) }) {
                val corr = LinkedHashMap<String, Any?>(corr0)
                var left = corrLeft(corr)
                for (bill in bills) {
                    if (left <= 0.5) break
                    val due = pf(bill["pendingAmount"]); if (due <= 0.5) continue
                    val use = r2(Math.min(due, left))
                    bill["pendingAmount"] = j(r2(due - use))
                    bill["paidAmount"] = j(pf(bill["paidAmount"]) + use)
                    val pays = ArrayList<Any?>((bill["payments"] as? List<*>) ?: emptyList<Any>())
                    pays.add(linkedMapOf("mode" to "Correction", "amount" to j(use), "date" to corr["date"], "note" to "Correction se adjust (cashbook me nahi)", "correctionId" to corr["id"]))
                    bill["payments"] = pays
                    db.collection("sales").document(bill.str("_docId")).bSet(mapOf("pendingAmount" to bill["pendingAmount"], "paidAmount" to bill["paidAmount"], "payments" to pays), SetOptions.merge())
                    corr["appliedToBills"] = j(r2(pf(corr["appliedToBills"]) + use))
                    left -= use; changed = true
                }
                if (changed) db.collection("deposits").document(corr.str("_docId")).bSet(mapOf("appliedToBills" to (corr["appliedToBills"] ?: 0L)), SetOptions.merge())
            }
        }
        return changed
    }

    /** processPayment: purane bill pehle, bacha to advance; cashbook me ek entry */
    suspend fun payment(k: K, amount: Double, mode: String, day: LocalDate) = pakka { payment0(k, amount, mode, day) } // v116
    private suspend fun payment0(k: K, amount: Double, mode: String, day: LocalDate) {
        if (amount <= 0) throw IllegalStateException("Sahi raqam likhein")
        val date = dayIso(day)
        var left = amount
        for (b in k.bills) {
            if (left <= 0) break
            val ref = db.collection("sales").document(b.str("_docId"))
            val cur = ref.bGet().data ?: continue
            val due = pf(cur["pendingAmount"])
            val take = Math.min(due, left)
            val pays = ArrayList<Any?>((cur["payments"] as? List<*>) ?: emptyList<Any>())
            pays.add(linkedMapOf("mode" to mode, "amount" to j(take), "date" to date, "note" to "Khata Auto-Settlement"))
            ref.bSet(mapOf("pendingAmount" to j(due - take), "paidAmount" to j(pf(cur["paidAmount"]) + take), "payments" to pays), SetOptions.merge())
            left -= take
        }
        if (left > 0) deposit(linkedMapOf("customerId" to k.c["id"], "date" to date, "type" to "IN", "amount" to j(left), "mode" to mode, "note" to "Advance deposit via Khata page"))
        cashflow(date, "IN", mode, "Customer Due Recovery", amount, "Received payment from ${k.c.str("name")}")
    }

    /** executeTransaction OUT: advance wapas */
    suspend fun refund(k: K, amount: Double, mode: String) = pakka { refund0(k, amount, mode) } // v116
    private suspend fun refund0(k: K, amount: Double, mode: String) {
        if (amount <= 0) throw IllegalStateException("Sahi raqam likhein")
        if (amount > k.net) throw IllegalStateException("Advance se zyada wapas nahi kar sakte (${Fmt.rs(k.net)})")
        val now = Instant.now().toString()
        deposit(linkedMapOf("customerId" to k.c["id"], "date" to now, "type" to "OUT", "amount" to j(amount), "mode" to mode, "note" to "Advance Refunded"))
        cashflow(now, "OUT", mode, "Deposit Return (Nikal)", amount, "Refund to ${k.c.str("name")}")
    }

    /** saveIndependentAdvance: type IN = jama, OUT = wapas */
    suspend fun advance(c: Doc, k: K?, type: String, amount: Double, mode: String, note: String) = pakka { advance0(c, k, type, amount, mode, note) } // v116
    private suspend fun advance0(c: Doc, k: K?, type: String, amount: Double, mode: String, note: String) {
        if (amount <= 0) throw IllegalStateException("Sahi raqam likhein")
        if (type == "OUT") { val cur = if (k != null && k.net > 0) k.net else 0.0; if (amount > cur) throw IllegalStateException("${Fmt.rs(amount)} wapas nahi kar sakte. Is grahak ka sirf ${Fmt.rs(cur)} advance hai.") }
        val now = Instant.now().toString()
        val n = note.trim()
        deposit(linkedMapOf("customerId" to numId(c.str("id")), "date" to now, "type" to type, "amount" to j(amount), "mode" to mode,
            "note" to n.ifEmpty { if (type == "IN") "Direct Advance Jama" else "Advance Refund" }))
        cashflow(now, type, mode, if (type == "IN") "Customer Deposit (Jama)" else "Deposit Return (Nikal)", amount, "${c.str("name")} - ${n.ifEmpty { if (type == "IN") "Advance" else "Refund" }}")
    }

    /** saveBulkOldBalance: DUE = purana baaki (bill), ADV = purana jama */
    suspend fun oldBalance(c: Doc, type: String, amount: Double, day: LocalDate, note: String, jama: List<OldBook.Jama> = emptyList()) = pakka { oldBalance0(c, type, amount, day, note, jama) } // v116
    private suspend fun oldBalance0(c: Doc, type: String, amount: Double, day: LocalDate, note: String, jama: List<OldBook.Jama>) {
        if (amount <= 0) throw IllegalStateException("Sahi raqam likhein")
        if (jama.any { it.amt <= 0 }) throw IllegalStateException("Har purane jama ki raqam daalo")
        if (jama.any { it.day.isAfter(LocalDate.now()) }) throw IllegalStateException("Purane jama ki tareekh aaj ke baad ki nahi ho sakti")
        if (jama.sumOf { it.amt } > amount + 0.005) throw IllegalStateException("Purana jama ${Fmt.rs(jama.sumOf { it.amt })} kul udhari ${Fmt.rs(amount)} se zyada hai. Upar poori udhari likho (jo shuru me thi), baaki app khud nikaalega.")
        val date = dayIso(day)
        if (type == "DUE") {
            val id = newId()
            val m = linkedMapOf<String, Any?>("customerId" to numId(c.str("id")), "date" to date, "invoiceNo" to "OLD-DUE-" + System.currentTimeMillis().toString().takeLast(4),
                "status" to "completed", "grandTotal" to j(amount), "pendingAmount" to j(amount), "paidAmount" to 0L, "items" to emptyList<Any>(), "isOldKhataEntry" to true, "note" to note)
            OfficeWriter.recordLock(localDayOf(date))?.let { m["date"] = lockIso(it.target) }
            m["id"] = id; OldBook.addToBill(m, jama)
            db.collection("sales").document(id).bSet(m)
        } else deposit(linkedMapOf("customerId" to numId(c.str("id")), "date" to date, "type" to "IN", "amount" to j(amount), "mode" to "Old Balance (Manual)", "note" to note, "isOldKhataEntry" to true))
    }

    /** saveCorrection: DUE = lena badhao, ADV = dena badhao (cashbook me kuch nahi) */
    suspend fun correction(c: Doc, type: String, amount: Double, note: String) = pakka { correction0(c, type, amount, note) } // v116
    private suspend fun correction0(c: Doc, type: String, amount: Double, note: String) {
        if (amount <= 0) throw IllegalStateException("Sahi raqam likhein")
        deposit(linkedMapOf("customerId" to numId(c.str("id")), "date" to Instant.now().toString(), "type" to if (type == "DUE") "DUE_CORRECTION" else "ADV_CORRECTION",
            "amount" to j(amount), "note" to note.ifEmpty { "Silent Ledger Correction" }))
    }
}
