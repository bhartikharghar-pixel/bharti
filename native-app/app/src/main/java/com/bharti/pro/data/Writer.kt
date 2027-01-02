package com.bharti.pro.data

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

    internal suspend fun lockedDays(): List<String> = try {
        val d = Repo.db.collection("settings").document("cash_milan_history").bGet()
        @Suppress("UNCHECKED_CAST")
        val h = (d.get("value") as? Map<String, Any?>) ?: emptyMap()
        h.filter { (_, v) -> (v as? Map<*, *>)?.get("isLocked") == true }.keys.sorted()
    } catch (_: Exception) { // v116: net atke to phone me pehle se aayi lock list, khaali maan kar locked din me entry nahi
        ((Repo.setting("cash_milan_history").value as? Map<*, *>) ?: emptyMap<Any, Any>()).filter { (_, v) -> (v as? Map<*, *>)?.get("isLocked") == true }.keys.map { it.toString() }.sorted()
    }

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
        Repo.db.collection("cashflow").document(id).bSet(data)
    }

    /** Kharcha / Others / Customer-free seedhi entry */
    suspend fun simple(dirIn: Boolean, amount: Double, cash: Boolean, category: String, note: String, lock: Lock?) = pakka { simple0(dirIn, amount, cash, category, note, lock) } // v116
    private suspend fun simple0(dirIn: Boolean, amount: Double, cash: Boolean, category: String, note: String, lock: Lock?) {
        put(hashMapOf(
            "date" to dateFor(lock), "type" to if (dirIn) "IN" else "OUT",
            "mode" to if (cash) "Cash" else "Bank Transfer", "category" to category,
            "amount" to amount, "note" to note.ifBlank { category }, "isManual" to true,
        ))
    }

    /** Galla -> Bank (deposit) ya Bank -> Galla (withdraw): do entry, ek hi Ref */
    suspend fun contra(deposit: Boolean, amount: Double, note: String, lock: Lock?) = pakka { contra0(deposit, amount, note, lock) } // v116
    private suspend fun contra0(deposit: Boolean, amount: Double, note: String, lock: Lock?) {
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
        val sales = db.collection("sales").bGet().documents.mapNotNull { it.data }.filter { it.str("customerId") == custId }
            .filter { num(it["pendingAmount"]) > 0 && it["status"] != "cancelled" }
        val udh = db.collection("deposits").bGet().documents.mapNotNull { it.data }.filter { it.str("customerId") == custId }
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
    ): List<String> = pakka { customerIn0(custId, custName, amount, cash, deposit, note, specificSaleId, lock, keepAdvance) } // v116
    private suspend fun customerIn0(
        custId: String, custName: String, amount: Double, cash: Boolean, deposit: Boolean,
        note: String, specificSaleId: String?, lock: Lock?, keepAdvance: Boolean,
    ): List<String> {
        val db = Repo.db
        val mode = if (cash) "Cash" else "Bank Transfer"
        val dateIso = dateFor(lock)
        val subType = if (deposit) "Customer Deposit" else "Purani Udhari Jama"
        val salePlan = ArrayList<Pair<BDoc, Double>>()
        val udhPlan = ArrayList<Pair<BDoc, Double>>()
        val billNos = ArrayList<String>()
        val salesMeta = ArrayList<Map<String, Any?>>(); val udhMeta = ArrayList<Map<String, Any?>>()
        var advAmt = 0.0; var advDepId = ""; var depRefId = ""
        if (!deposit) {
            var rem = amount
            val sales = db.collection("sales").bGet().documents.filter { (it.data ?: emptyMap()).str("customerId") == custId }
                .filter { num(it.get("pendingAmount")) > 0 && it.get("status") != "cancelled" }
                .sortedWith(compareBy<BDoc>({ if (specificSaleId != null && it.id == specificSaleId) 0 else 1 }, { Fmt.parse(it.get("date"))?.k() ?: 0L }))
            val udh = db.collection("deposits").bGet().documents.filter { (it.data ?: emptyMap()).str("customerId") == custId }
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
            val fresh = sd.reference.bGet()
            @Suppress("UNCHECKED_CAST") val ps = ((fresh.get("payments") as? List<Any?>) ?: emptyList()) + pay(d)
            sd.reference.bUpdate(mapOf("pendingAmount" to num(fresh.get("pendingAmount")) - d, "paidAmount" to num(fresh.get("paidAmount")) + d, "payments" to ps))
        } catch (_: Exception) { failed.add("Bill #" + ((sd.get("invoiceNo") as? String) ?: sd.id)) }
        for ((ud, d) in udhPlan) try {
            val fresh = ud.reference.bGet()
            @Suppress("UNCHECKED_CAST") val ps = ((fresh.get("payments") as? List<Any?>) ?: emptyList()) + pay(d)
            ud.reference.bUpdate(mapOf("amount" to Math.round((num(fresh.get("amount")) - d) * 100) / 100.0, "payments" to ps))
        } catch (_: Exception) { failed.add("Udhari Diya ₹${trim(d)}") }
        if (advDepId.isNotEmpty()) try {
            db.collection("deposits").document(advDepId).bSet(hashMapOf("id" to advDepId, "date" to dateIso, "customerId" to custId, "custName" to custName,
                "type" to "IN", "amount" to advAmt, "mode" to mode, "note" to "Udhari se zyada jama (advance)"))
        } catch (_: Exception) { failed.add("Advance ₹${trim(advAmt)}") }
        if (depRefId.isNotEmpty()) try {
            db.collection("deposits").document(depRefId).bSet(hashMapOf("id" to depRefId, "date" to dateIso, "customerId" to custId, "custName" to custName,
                "type" to "IN", "amount" to amount, "mode" to mode, "note" to note.ifBlank { "Customer Deposit" }))
        } catch (_: Exception) { failed.add("Deposit ₹${trim(amount)}") }
        return failed
    }

    private fun trim(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    /**
     * Girvi jama / chhudana (index.html saveGirviJama): payment jodo, loan-engine se dobara hisaab,
     * pehle cashbook (din-lock wahin), phir loan. Returns true = loan band ho gaya.
     */
    suspend fun girviJama(loanDocId: String, amount: Double, cash: Boolean, lock: Lock?): Boolean = pakka { girviJama0(loanDocId, amount, cash, lock) } // v116
    private suspend fun girviJama0(loanDocId: String, amount: Double, cash: Boolean, lock: Lock?): Boolean {
        val ref = Repo.db.collection("loans").document(loanDocId)
        val snap = ref.bGet()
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
        ref.bSet(l)
        return l["status"] == "closed"
    }

    /** Naya girvi (index.html saveGirviFromQuick 'girvi_new') - loan + cashbook OUT */
    suspend fun girviNew(
        custId: String, custName: String, custMobile: String, amount: Double, cash: Boolean,
        desc: String, weight: Double, purity: String, rate: Double, months: Int, note: String, lock: Lock?,
    ): Long = pakka { girviNew0(custId, custName, custMobile, amount, cash, desc, weight, purity, rate, months, note, lock) } // v116
    private suspend fun girviNew0(
        custId: String, custName: String, custMobile: String, amount: Double, cash: Boolean,
        desc: String, weight: Double, purity: String, rate: Double, months: Int, note: String, lock: Lock?,
    ): Long {
        val db = Repo.db
        val loans = db.collection("loans").bGet().documents.mapNotNull { it.data }
        val nextNo = (loans.maxOfOrNull { anyNum(it["loanNo"]).toLong() } ?: 0L) + 1
        val startIso = dateFor(lock)
        val start = Fmt.parse(startIso) ?: LocalDateTime.now()
        val due = start.toLocalDate().withDayOfMonth(1).plusMonths(months.toLong()).plusDays((start.dayOfMonth - 1).toLong()).atTime(start.toLocalTime())
        val mStr = start.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale("en", "IN")))
        val id = newId()
        val loan = linkedMapOf<String, Any?>(
            "loanNo" to nextNo, "customerId" to custId, "custName" to custName, "custMobile" to custMobile,
            "description" to desc, "weight" to LoanEngine.jn(weight), "purity" to purity, "itemPhoto" to "", "photo" to "",
            "amount" to LoanEngine.jn(amount), "ratePercent" to LoanEngine.jn(rate), "durationVal" to months.toLong(), "durationUnit" to "Months",
            "date" to LoanPay.dayIso(start.toLocalDate()), "dueDate" to LoanEngine.iso(due), "status" to "active", // v135: Girvi page jaisa, bina samay
            "ledger" to listOf(linkedMapOf("month" to mStr, "openPrincipal" to LoanEngine.jn(amount), "interestCharged" to LoanEngine.jn(Math.round(amount * rate / 100).toDouble()),
                "paidInterest" to 0L, "paidPrincipal" to 0L, "closingPrincipal" to LoanEngine.jn(amount), "status" to "active")),
            "topUps" to emptyList<Any>(), "payments" to emptyList<Any>(), "createdFrom" to "quick", "id" to id,
        )
        db.collection("loans").document(id).bSet(loan)
        val m = if (cash) "Cash" else "Bank"
        put(hashMapOf("date" to startIso, "type" to "OUT", "mode" to m, "category" to "New Gold Loan", "amount" to amount,
            "note" to "Principal disbursed ($m) for Loan #$nextNo ($custName)" + (if (note.isNotBlank()) " - $note" else ""), "customerId" to custId))
        return nextNo
    }

    /** Girvi top-up (index.html 'girvi_topup') - pehle cashbook, phir loan */
    suspend fun girviTopUp(loanDocId: String, amount: Double, cash: Boolean, note: String, lock: Lock?) = pakka { girviTopUp0(loanDocId, amount, cash, note, lock) } // v116
    private suspend fun girviTopUp0(loanDocId: String, amount: Double, cash: Boolean, note: String, lock: Lock?) {
        val ref = Repo.db.collection("loans").document(loanDocId)
        val l = LoanEngine.copy(ref.bGet().data ?: throw IllegalStateException("Loan nahi mila"))
        val now = LocalDateTime.now()
        val mode = if (cash) "Cash" else "Bank Transfer"
        @Suppress("UNCHECKED_CAST")
        val tops = ((l["topUps"] as? List<Any?>) ?: emptyList()).toMutableList()
        tops.add(linkedMapOf("date" to LoanEngine.iso(now), "amount" to LoanEngine.jn(amount), "paidPrincipal" to 0L, "mode" to mode,
            "ledger" to listOf(linkedMapOf("month" to now.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale("en", "IN"))),
                "interestCharged" to LoanEngine.jn(Math.round(amount * anyNum(l["ratePercent"]) / 100).toDouble()), "paidInterest" to 0L))))
        l["topUps"] = tops
        val no = l.str("loanNo").ifBlank { loanDocId }
        put(hashMapOf("date" to dateFor(lock), "type" to "OUT", "mode" to mode, "category" to "Loan Top-Up", "amount" to amount,
            "note" to "Extra money given for Loan #$no" + (if (note.isNotBlank()) " - $note" else ""), "customerId" to l["customerId"]))
        ref.bSet(l)
    }

    /** Vyapari ko diya / se mila (index.html merchant_in / merchant_out) */
    suspend fun vyapari(mId: String, mName: String, dirIn: Boolean, amount: Double, cash: Boolean, note: String, lock: Lock?) = pakka { vyapari0(mId, mName, dirIn, amount, cash, note, lock) } // v116
    private suspend fun vyapari0(mId: String, mName: String, dirIn: Boolean, amount: Double, cash: Boolean, note: String, lock: Lock?): String { // v172: payment id (bhav kata ke liye)
        val db = Repo.db
        val d = dateFor(lock); val mode = if (cash) "Cash" else "Bank Transfer"; val t = if (dirIn) "IN" else "OUT"
        val mpId = newId()
        db.collection("merchant_payments").document(mpId).bSet(hashMapOf(
            "id" to mpId, "date" to d, "merchantId" to mId, "merchantName" to mName, "paymentType" to t,
            "cash" to amount, "amount" to amount, "gold" to 0L, "goldType" to "fixed", "mode" to mode,
            "note" to note.ifBlank { if (dirIn) "Cash Received" else "Cash Paid" }))
        // v116: balance na badle to poori entry hi save na ho (pehle chupchaap chhoot jaata tha)
        val m = db.collection("merchants").document(mId).bGet().takeIf { it.exists() } ?: db.collection("merchants").whereEqualTo("id", mId).bGet().documents.firstOrNull()?.reference?.bGet()
            ?: throw IllegalStateException("$mName ka khaata nahi mila, entry save nahi hui")
        val bal = anyNum(m.get("balance")).let { if (dirIn) it + amount else it - amount }
        m.reference.bUpdate(mapOf("balance" to bal, "cashBalance" to bal))
        put(hashMapOf("date" to d, "type" to t, "mode" to mode, "category" to "Vyapari Payment", "amount" to amount,
            "merchantId" to mId, "merchantName" to mName, "partyName" to mName, "refId" to mpId,
            "note" to if (note.isNotBlank()) "$mName - $note" else "Vyapari ${if (dirIn) "Received from" else "Paid to"} $mName", "isManual" to true))
        return mpId
    }

    /** Customer ko udhari diya (index.html customer_out) */
    suspend fun customerOut(cId: String, cName: String, amount: Double, cash: Boolean, note: String, lock: Lock?) = pakka { customerOut0(cId, cName, amount, cash, note, lock) } // v116
    private suspend fun customerOut0(cId: String, cName: String, amount: Double, cash: Boolean, note: String, lock: Lock?) {
        val d = dateFor(lock); val mode = if (cash) "Cash" else "Bank Transfer"
        val fn = if (note.isNotBlank()) "$cName - $note" else "Udhari Given to $cName"
        val depId = newId()
        Repo.db.collection("deposits").document(depId).bSet(hashMapOf(
            "id" to depId, "date" to d, "customerId" to cId, "custName" to cName, "type" to "DUE_CORRECTION", "source" to "udhari_given",
            "amount" to amount, "origAmount" to amount, "mode" to mode, "note" to fn, "payments" to emptyList<Any>()))
        put(hashMapOf("date" to d, "type" to "OUT", "mode" to mode, "category" to "Customer Udhari Given", "amount" to amount,
            "customerId" to cId, "customerName" to cName, "partyName" to cName, "refId" to depId, "note" to fn, "isManual" to true))
    }

    /** Staff ko salary / advance (index.html employee_out) */
    suspend fun staff(empId: String, empName: String, amount: Double, cash: Boolean, note: String, lock: Lock?) = pakka { staff0(empId, empName, amount, cash, note, lock) } // v116
    private suspend fun staff0(empId: String, empName: String, amount: Double, cash: Boolean, note: String, lock: Lock?) {
        val d = dateFor(lock); val mode = if (cash) "Cash" else "Bank Transfer"
        var ref = ""
        try {
            ref = newId()
            Repo.db.collection("salary_payments").document(ref).bSet(hashMapOf("id" to ref, "date" to d, "employeeId" to empId.ifBlank { empName },
                "employeeName" to empName, "amount" to amount, "mode" to mode, "note" to note.ifBlank { "Salary/Advance" }))
        } catch (_: Exception) { ref = "" }
        put(hashMapOf("date" to d, "type" to "OUT", "mode" to mode, "category" to "Salary", "amount" to amount, "partyName" to empName,
            "refId" to ref, "employeeId" to empId, "employeeName" to empName,
            "note" to if (note.isNotBlank()) "$empName (Staff) - $note" else "Salary / Advance to $empName", "isManual" to true))
    }
}
