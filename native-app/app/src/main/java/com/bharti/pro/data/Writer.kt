package com.bharti.pro.data

import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Paisa likhne ka kaam - website (db.js addItem + index.html saveUniversalEntry) ke hi niyam:
 *  - id = Date.now()
 *  - Day-End Cash Milan se LOCK hua din: cashflow ki entry aakhri locked din tak nahi jaati,
 *    poochh kar agle khule din (00:05) par darj hoti hai.
 */
object Writer {
    data class Lock(val why: String, val target: LocalDate)

    private suspend fun lockedDays(): List<String> = try {
        val d = Repo.db.collection("settings").document("cash_milan_history").get().await()
        @Suppress("UNCHECKED_CAST")
        val h = (d.get("value") as? Map<String, Any?>) ?: emptyMap()
        h.filter { (_, v) -> (v as? Map<*, *>)?.get("isLocked") == true }.keys.sorted()
    } catch (_: Exception) { emptyList() }

    /** Aaj ki entry kisi locked din me padti hai? */
    suspend fun checkLock(day: LocalDate = LocalDate.now()): Lock? {
        val locked = lockedDays()
        if (locked.isEmpty()) return null
        val last = locked.last()
        val k = day.toString()
        if (k > last) return null
        var t = LocalDate.parse(if (last > k) last else k).plusDays(1)
        while (locked.contains(t.toString())) t = t.plusDays(1)
        val fmt = { s: String -> s.split("-").let { "${it[2]}/${it[1]}/${it[0]}" } }
        val why = if (locked.contains(k)) "🔒 ${fmt(k)} ka din LOCK ho chuka hai (Day-End Cash Milan ho gaya)."
        else "🔒 ${fmt(k)} ke baad ${fmt(last)} tak ka hisab LOCK ho chuka hai."
        return Lock(why, t)
    }

    private var lastId = 0L
    @Synchronized private fun newId(): String {
        var n = System.currentTimeMillis()
        if (n <= lastId) n = lastId + 1
        lastId = n
        return n.toString()
    }

    private fun iso(at: LocalDateTime): String = at.atZone(ZoneId.systemDefault()).toInstant().toString()

    private fun dateFor(lock: Lock?): String =
        if (lock == null) Instant.now().toString() else iso(lock.target.atTime(0, 5))

    private suspend fun put(data: MutableMap<String, Any?>) {
        val id = newId()
        data["id"] = id
        Repo.db.collection("cashflow").document(id).set(data).await()
    }

    /** Kharcha / Others / Customer-free seedhi entry */
    suspend fun simple(dirIn: Boolean, amount: Double, cash: Boolean, category: String, note: String, lock: Lock?) {
        put(hashMapOf(
            "date" to dateFor(lock), "type" to if (dirIn) "IN" else "OUT",
            "mode" to if (cash) "Cash" else "Bank Transfer", "category" to category,
            "amount" to amount, "note" to note.ifBlank { category }, "isManual" to true,
        ))
    }

    /** Galla -> Bank (deposit) ya Bank -> Galla (withdraw): do entry, ek hi Ref */
    suspend fun contra(deposit: Boolean, amount: Double, note: String, lock: Lock?) {
        val ref = "CONTRA-T" + System.currentTimeMillis() + "-" + (100..999).random()
        val base = note.ifBlank { if (deposit) "Cash Deposit to Bank" else "Cash Withdrawal from Bank" }
        val n = "$base [Ref: $ref]"
        val d = dateFor(lock)
        fun row(type: String, mode: String) = hashMapOf<String, Any?>(
            "date" to d, "type" to type, "mode" to mode, "category" to "Contra (Transfer)",
            "amount" to amount, "note" to n, "contraRef" to ref, "isManual" to true,
        )
        if (deposit) { put(row("OUT", "Cash")); put(row("IN", "Bank Transfer")) }
        else { put(row("OUT", "Bank Transfer")); put(row("IN", "Cash")) }
    }

    data class DuePlan(val totalOpen: Double, val advance: Double)

    private fun num(v: Any?) = anyNum(v)

    /** Kul baaki (bill + "udhari diya") - zyada paisa ho to advance poochhne ke liye */
    suspend fun duePlan(custId: String, amount: Double): DuePlan {
        val db = Repo.db
        val sales = db.collection("sales").get().await().documents.mapNotNull { it.data }.filter { it.str("customerId") == custId }
            .filter { num(it["pendingAmount"]) > 0 && it["status"] != "cancelled" }
        val udh = db.collection("deposits").get().await().documents.mapNotNull { it.data }.filter { it.str("customerId") == custId }
            .filter { it["type"] == "DUE_CORRECTION" && it["source"] == "udhari_given" && num(it["amount"]) > 0 }
        val open = sales.sumOf { num(it["pendingAmount"]) } + udh.sumOf { num(it["amount"]) }
        val adv = Math.round((amount - open) * 100) / 100.0
        return DuePlan(open, if (adv > 0) adv else 0.0)
    }

    /**
     * Customer se paisa (index.html customer_in): "Purani Udhari Jama" (purane bill pehle, phir udhari diya, bacha advance)
     * ya "Customer Deposit". Pehle cashflow row, phir bill/udhar/advance.
     */
    suspend fun customerIn(
        custId: String, custName: String, amount: Double, cash: Boolean, deposit: Boolean,
        note: String, specificSaleId: String?, lock: Lock?, keepAdvance: Boolean,
    ): List<String> {
        val db = Repo.db
        val mode = if (cash) "Cash" else "Bank Transfer"
        val dateIso = dateFor(lock)
        val subType = if (deposit) "Customer Deposit" else "Purani Udhari Jama"
        val salePlan = ArrayList<Pair<com.google.firebase.firestore.DocumentSnapshot, Double>>()
        val udhPlan = ArrayList<Pair<com.google.firebase.firestore.DocumentSnapshot, Double>>()
        val billNos = ArrayList<String>()
        val salesMeta = ArrayList<Map<String, Any?>>(); val udhMeta = ArrayList<Map<String, Any?>>()
        var advAmt = 0.0; var advDepId = ""; var depRefId = ""
        if (!deposit) {
            var rem = amount
            val sales = db.collection("sales").get().await().documents.filter { (it.data ?: emptyMap()).str("customerId") == custId }
                .filter { num(it.get("pendingAmount")) > 0 && it.get("status") != "cancelled" }
                .sortedWith(compareBy<com.google.firebase.firestore.DocumentSnapshot>({ if (specificSaleId != null && it.id == specificSaleId) 0 else 1 }, { Fmt.parse(it.get("date"))?.k() ?: 0L }))
            val udh = db.collection("deposits").get().await().documents.filter { (it.data ?: emptyMap()).str("customerId") == custId }
                .filter { it.get("type") == "DUE_CORRECTION" && it.get("source") == "udhari_given" && num(it.get("amount")) > 0 }
                .sortedBy { Fmt.parse(it.get("date"))?.k() ?: 0L }
            val open = sales.sumOf { num(it.get("pendingAmount")) } + udh.sumOf { num(it.get("amount")) }
            advAmt = Math.round((amount - open) * 100) / 100.0
            if (advAmt > 0 && !keepAdvance) throw IllegalStateException("cancel")
            if (advAmt <= 0) advAmt = 0.0
            for (sd in sales) {
                if (rem <= 0) break
                val d = minOf(num(sd.get("pendingAmount")), rem)
                salePlan.add(sd to d)
                billNos.add((sd.get("invoiceNo") as? String)?.ifBlank { null } ?: sd.id)
                salesMeta.add(mapOf("saleId" to (sd.get("id") ?: sd.id), "amount" to d, "date" to dateIso))
                rem -= d
            }
            if (rem > 0) for (ud in udh) {
                if (rem <= 0) break
                val d = minOf(num(ud.get("amount")), rem)
                udhPlan.add(ud to d)
                udhMeta.add(mapOf("depId" to (ud.get("id") ?: ud.id), "amount" to d, "date" to dateIso))
                rem -= d
            }
            if (advAmt > 0) advDepId = newId()
        } else depRefId = newId()

        val refText = (if (billNos.isNotEmpty()) " (Bill #${billNos.joinToString(", ")})" else "") +
            (if (udhMeta.isNotEmpty()) " (Udhari Diya)" else "") + (if (advDepId.isNotEmpty()) " (Advance ₹${trim(advAmt)})" else "")
        val finalNote = if (note.isNotBlank()) "$custName - $note$refText" else "$subType from $custName$refText"
        put(hashMapOf(
            "date" to dateIso, "type" to "IN", "mode" to mode, "category" to subType, "amount" to amount,
            "customerId" to custId, "customerName" to custName, "partyName" to custName,
            "settledSales" to salesMeta, "settledUdhari" to udhMeta, "refId" to depRefId, "advDepId" to advDepId,
            "note" to finalNote, "isManual" to true,
        ))
        val failed = ArrayList<String>()
        val pay = { d: Double -> mapOf("mode" to mode, "amount" to d, "date" to dateIso, "note" to "Cashbook Udhari Recovery") }
        for ((sd, d) in salePlan) try {
            val fresh = sd.reference.get().await()
            @Suppress("UNCHECKED_CAST") val ps = ((fresh.get("payments") as? List<Any?>) ?: emptyList()) + pay(d)
            sd.reference.update(mapOf("pendingAmount" to num(fresh.get("pendingAmount")) - d, "paidAmount" to num(fresh.get("paidAmount")) + d, "payments" to ps)).await()
        } catch (_: Exception) { failed.add("Bill #" + ((sd.get("invoiceNo") as? String) ?: sd.id)) }
        for ((ud, d) in udhPlan) try {
            val fresh = ud.reference.get().await()
            @Suppress("UNCHECKED_CAST") val ps = ((fresh.get("payments") as? List<Any?>) ?: emptyList()) + pay(d)
            ud.reference.update(mapOf("amount" to Math.round((num(fresh.get("amount")) - d) * 100) / 100.0, "payments" to ps)).await()
        } catch (_: Exception) { failed.add("Udhari Diya ₹${trim(d)}") }
        if (advDepId.isNotEmpty()) try {
            db.collection("deposits").document(advDepId).set(hashMapOf("id" to advDepId, "date" to dateIso, "customerId" to custId, "custName" to custName,
                "type" to "IN", "amount" to advAmt, "mode" to mode, "note" to "Udhari se zyada jama (advance)")).await()
        } catch (_: Exception) { failed.add("Advance ₹${trim(advAmt)}") }
        if (depRefId.isNotEmpty()) try {
            db.collection("deposits").document(depRefId).set(hashMapOf("id" to depRefId, "date" to dateIso, "customerId" to custId, "custName" to custName,
                "type" to "IN", "amount" to amount, "mode" to mode, "note" to note.ifBlank { "Customer Deposit" })).await()
        } catch (_: Exception) { failed.add("Deposit ₹${trim(amount)}") }
        return failed
    }

    private fun trim(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    /**
     * Girvi jama / chhudana (index.html saveGirviJama): payment jodo, loan-engine se dobara hisaab,
     * pehle cashbook (din-lock wahin), phir loan. Returns true = loan band ho gaya.
     */
    suspend fun girviJama(loanDocId: String, amount: Double, cash: Boolean, lock: Lock?): Boolean {
        val ref = Repo.db.collection("loans").document(loanDocId)
        val snap = ref.get().await()
        val l = LoanEngine.copy(snap.data ?: throw IllegalStateException("Loan nahi mila"))
        val nowIso = LoanEngine.isoNow()
        @Suppress("UNCHECKED_CAST")
        val pays = ((l["payments"] as? List<Any?>) ?: emptyList()).toMutableList()
        pays.add(linkedMapOf("date" to nowIso, "totalAmount" to LoanEngine.jn(amount), "cashAmount" to LoanEngine.jn(if (cash) amount else 0.0),
            "bankAmount" to LoanEngine.jn(if (cash) 0.0 else amount), "interestPaid" to 0L, "principalPaid" to 0L))
        l["payments"] = pays
        LoanEngine.recalc(l)
        val no = l.str("loanNo").ifBlank { loanDocId }
        val fDate = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale("en", "IN")))
        put(hashMapOf(
            "date" to dateFor(lock), "type" to "IN", "mode" to if (cash) "Cash" else "Bank", "category" to "Loan Payment",
            "amount" to amount, "note" to "${if (cash) "Cash" else "Bank"} Jama ($fDate) for Loan #$no", "customerId" to l["customerId"],
        ))
        l.remove("_docId")
        ref.set(l).await()
        return l["status"] == "closed"
    }
}
