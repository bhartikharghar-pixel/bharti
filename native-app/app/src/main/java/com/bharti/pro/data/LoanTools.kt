package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * loans.html hubahu: deleteLoan, editInterestRate, saveLateRelWt (+ relWtDiff / diffStr), audit ✓ (7 din),
 * saveBulkOldLoans (purani diary ki girvi, cashbook me asar nahi), ldPayDue (Girvi page se Sale udhari jama).
 */
object LoanTools {
    private val db get() = Repo.db
    private val zone = ZoneId.systemDefault()
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun j(v: Double): Any = LoanEngine.jn(v)
    private fun lid(l: Map<String, Any?>) = (l["_docId"] ?: l["id"])?.toString() ?: ""
    fun no(l: Map<String, Any?>) = if (truthy(l["loanNo"])) QuickDay.js(l["loanNo"]) else (l["id"]?.toString() ?: "")

    // ---------------- audit ✓ (7 din me apne aap hat jaata hai) ----------------
    private const val SEVEN = 7L * 24 * 60 * 60 * 1000
    fun audited(l: Map<String, Any?>): Boolean {
        val t = l["auditCheckedAt"] ?: return false
        if (!truthy(t)) return false
        val d = System.currentTimeMillis() - anyNum(t).toLong()
        return d >= 0 && d < SEVEN
    }
    fun daysLeft(l: Map<String, Any?>): Int {
        val t = anyNum(l["auditCheckedAt"]).toLong(); if (t == 0L) return 0
        return Math.max(1.0, Math.ceil((SEVEN - (System.currentTimeMillis() - t)) / 86_400_000.0)).toInt()
    }
    private suspend fun setAudit(l: Map<String, Any?>, ts: Long?) {
        val ref = db.collection("loans").document(lid(l))
        if (ref.bGet().exists()) ref.bSet(mapOf("auditCheckedAt" to ts), SetOptions.merge())
    }
    suspend fun toggleAudit(l: Map<String, Any?>) = setAudit(l, if (audited(l)) null else System.currentTimeMillis())
    /** toggleCustomerAuditCheck: sab ✓ ho to sab hatao, warna sab par ✓ */
    suspend fun toggleAuditAll(ls: List<Map<String, Any?>>) = pakka { toggleAuditAll0(ls) } // v116
    private suspend fun toggleAuditAll0(ls: List<Map<String, Any?>>) {
        if (ls.isEmpty()) return
        val ts = if (ls.all { audited(it) }) null else System.currentTimeMillis()
        ls.forEach { setAudit(it, ts) }
    }
    suspend fun clearAudit(all: List<Map<String, Any?>>): Int = pakka { clearAudit0(all) } // v116
    private suspend fun clearAudit0(all: List<Map<String, Any?>>): Int {
        val c = all.filter { truthy(it["auditCheckedAt"]) }
        c.forEach { setAudit(it, null) }
        return c.size
    }

    // ---------------- delete ----------------
    class DelOut(val removed: Int, val stoppedAtLocked: Boolean)
    suspend fun delete(l: Map<String, Any?>): DelOut = pakka { delete0(l) } // v116
    private suspend fun delete0(l: Map<String, Any?>): DelOut {
        db.collection("loans").document(lid(l)).bDelete()
        var n = 0; var stopped = false
        try {
            val rxNo = if (truthy(l["loanNo"])) Regex("Loan #" + Regex.escape(QuickDay.js(l["loanNo"])) + "\\b") else null
            val rxId = Regex("Loan #" + Regex.escape(l["id"]?.toString() ?: lid(l)) + "\\b")
            val flows = db.collection("cashflow").bGet().documents.sortedBy { it.id }
            for (f in flows) {
                val note = f.getString("note") ?: continue
                if (note.isEmpty()) continue
                if (!((rxNo != null && rxNo.containsMatchIn(note)) || rxId.containsMatchIn(note))) continue
                // db.js deleteItem: locked din ki cashbook line nahi hatti (website par wahin ruk jaata hai)
                val isAdj = f.get("isCashMilanAdj") == true
                val day = Fmt.parse(f.get("date"))?.toLocalDate()
                if (!isAdj && day != null && Writer.checkLock(day) != null) { stopped = true; break }
                f.reference.bDelete(); n++
            }
        } catch (_: Exception) { stopped = true }
        return DelOut(n, stopped)
    }

    // ---------------- byaaj dar ----------------
    suspend fun setRate(l: Map<String, Any?>, rate: Double) = pakka { setRate0(l, rate) } // v116
    private suspend fun setRate0(l: Map<String, Any?>, rate: Double) {
        val ref = db.collection("loans").document(lid(l))
        val d = LoanEngine.copy(ref.bGet().data ?: throw IllegalStateException("Error: Loan database mein nahi mila."))
        d["ratePercent"] = j(rate)
        LoanEngine.recalc(d)
        d.remove("_docId")
        ref.bSet(d, SetOptions.merge())
    }

    // ---------------- wapas wajan ----------------
    fun wt3(v: Any?): String = QuickDay.js(BigDecimal(pf(v)).setScale(3, RoundingMode.HALF_UP).toDouble())
    fun relDiff(l: Map<String, Any?>) = Math.floor((pf(l["releaseWt"]) - pf(l["weight"])) * 1000 + 0.5) / 1000
    fun diffStr(d: Double) = (if (d > 0) "+" else if (d < 0) "−" else "") + BigDecimal(Math.abs(d)).setScale(3, RoundingMode.HALF_UP).toPlainString() + "g"
    fun canLateRelWt(l: Map<String, Any?>) = !Repo.isSalesman && l["status"] == "closed" && !truthy(l["releaseWt"]) && truthy(l["weight"])

    suspend fun saveRelWt(l: Map<String, Any?>, w: Double): Double = pakka { saveRelWt0(l, w) } // v116
    private suspend fun saveRelWt0(l: Map<String, Any?>, w: Double): Double {
        if (w <= 0) throw IllegalStateException("Wajan daalo.")
        val ref = db.collection("loans").document(lid(l))
        if (!ref.bGet().exists()) throw IllegalStateException("Loan nahi mila")
        val rw = Math.floor(w * 1000 + 0.5) / 1000
        ref.bSet(mapOf("releaseWt" to j(rw), "releaseWtAt" to Instant.now().toString(), "releaseWtKanta" to false), SetOptions.merge())
        return Math.floor((rw - pf(l["weight"])) * 1000 + 0.5) / 1000
    }

    // ---------------- purani diary ki girvi (saveBulkOldLoans) ----------------
    class OldRow(val day: LocalDate, val desc: String, val wt: Double, val amt: Double, val rate: Double, val jama: List<OldBook.Jama> = emptyList())
    private val monFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))
    private fun jsAddMonths(t: LocalDateTime, n: Int): LocalDateTime {
        val base = t.withDayOfMonth(1).plusMonths(n.toLong())
        return base.plusDays((t.dayOfMonth - 1).toLong()) // JS setMonth: din aage khisak jaata hai
    }
    private fun elapsed(start: LocalDateTime, now: LocalDateTime): Int {
        var m = (now.year - start.year) * 12 + (now.monthValue - start.monthValue)
        if (now.dayOfMonth < start.dayOfMonth) m--
        return Math.max(0, m)
    }

    /** v171: purana jama jodkar byaaj / muddal girvi page wale hisaab se */
    private fun withJama(doc: Map<String, Any?>, jama: List<OldBook.Jama>): Map<String, Any?> {
        if (jama.isEmpty()) return doc
        val l = LoanEngine.copy(doc)
        l["payments"] = jama.sortedBy { it.day }.map { OldBook.loanPay(LoanPay.payIso(l, it.day), it.amt) }.toMutableList()
        LoanEngine.recalc(l)
        return l
    }
    private fun checkOld(r: OldRow) {
        if (r.jama.isEmpty()) return
        val nm = "${r.desc.ifBlank { "Girvi" }} (${Fmt.rs(r.amt)})"
        r.jama.forEach { x -> if (x.amt <= 0) throw IllegalStateException("$nm: ${Fmt.date(x.day)} ke purane jama ki raqam daalo")
            if (x.day.isBefore(r.day)) throw IllegalStateException("$nm: purana jama ${Fmt.date(x.day)} ka hai, par girvi uske baad ki hai")
            if (x.day.isAfter(LocalDate.now())) throw IllegalStateException("$nm: purane jama ki tareekh aaj ke baad ki nahi ho sakti") }
        val t = withJama(linkedMapOf("amount" to j(r.amt), "ratePercent" to j(if (r.rate > 0) r.rate else 2.0), "date" to r.day.toString() + "T00:00:00.000Z", "status" to "active", "topUps" to emptyList<Any>()), r.jama)
        t.list("payments").firstOrNull { pf(it["totalAmount"]) - pf(it["interestPaid"]) - pf(it["principalPaid"]) >= 1 }?.let {
            throw IllegalStateException("$nm: ${Fmt.date(it["date"])} ka jama ${Fmt.rs(pf(it["totalAmount"]))} us din ke kul baaki se zyada hai. Raqam ya tareekh dekho.") }
    }

    /** Lautata hai banaye gaye loan no. (cashbook me koi entry nahi) */
    suspend fun saveOld(custId: String, rows: List<OldRow>): List<Long> = pakka { saveOld0(custId, rows) } // v116
    private suspend fun saveOld0(custId: String, rows: List<OldRow>): List<Long> {
        if (custId.isEmpty()) throw IllegalStateException("Pehle ek Customer select karein!")
        if (rows.isEmpty()) throw IllegalStateException("Kam se kam ek loan detail daalein!")
        if (rows.any { it.amt <= 0 }) throw IllegalStateException("Sabhi loans mein valid Amount daalna zaroori hai!")
        var maxNo = db.collection("loans").bGet().documents.maxOfOrNull { anyNum(it.get("loanNo")).toLong() } ?: 0L
        val now = LocalDateTime.now()
        for (r in rows) checkOld(r) // v171: pehle sab dekho, phir likho
        val out = ArrayList<Long>()
        for (r in rows) {
            // new Date("YYYY-MM-DD") = UTC aadhi raat; yahan ka samay us pal ka
            var start = r.day.atStartOfDay(ZoneId.of("UTC")).withZoneSameInstant(zone).toLocalDateTime()
            var startIso = r.day.toString() + "T00:00:00.000Z"
            // db.js _applyDayLockGuard: girvi ki date bilkul locked din ho to agle khule din 00:05
            OfficeWriter.recordLock(start.toLocalDate())?.let { lk ->
                start = lk.target.atTime(0, 5); startIso = LoanEngine.iso(start)
            }
            val due = jsAddMonths(start, 6)
            val rate = if (r.rate > 0) r.rate else 2.0
            val ledger = ArrayList<MutableMap<String, Any?>>()
            ledger.add(linkedMapOf("month" to start.format(monFmt), "openPrincipal" to j(r.amt), "interestCharged" to j(Math.floor(r.amt * rate / 100 + 0.5)),
                "paidInterest" to 0L, "paidPrincipal" to 0L, "closingPrincipal" to j(r.amt), "status" to "active"))
            // syncLoanLedger: aaj tak ke mahine
            val exp = elapsed(start, now) + 1
            for (i in ledger.size until exp) {
                val open = pf(ledger[i - 1]["closingPrincipal"]); if (open <= 0) break
                ledger.add(linkedMapOf("month" to jsAddMonths(start, i).format(monFmt), "openPrincipal" to j(open), "interestCharged" to j(Math.floor(open * rate / 100 + 0.5)),
                    "paidInterest" to 0L, "paidPrincipal" to 0L, "closingPrincipal" to j(open), "status" to "active"))
            }
            maxNo++
            val id = newId()
            val doc = linkedMapOf<String, Any?>(
                "customerId" to custId, "description" to r.desc.ifBlank { "Purana Gold Loan" }, "weight" to j(r.wt), "purity" to "22",
                "itemPhoto" to "", "photo" to "", "amount" to j(r.amt), "ratePercent" to j(rate), "durationVal" to 6L, "durationUnit" to "Months",
                "date" to startIso, "dueDate" to LoanEngine.iso(due), "status" to "active", "ledger" to ledger, "topUps" to emptyList<Any>(), "payments" to emptyList<Any>(),
                "loanNo" to maxNo, "id" to id, "oldBook" to true)
            db.collection("loans").document(id).bSet(withJama(doc, r.jama))
            out.add(maxNo)
        }
        return out
    }

    // ---------------- Girvi page se Sale udhari jama (ldPayDue) ----------------
    fun dueBills(custId: String, sales: List<Doc>) = sales.filter { it.str("customerId") == custId && custId.isNotEmpty() && it.str("status") != "cancelled" && pf(it["pendingAmount"]) > 0 }
        .sortedBy { (Fmt.parse(it["date"] ?: it["createdAt"]) ?: LocalDateTime.MIN) }

    suspend fun payDue(custId: String, name: String, bills: List<Doc>, cash: Double, upi: Double, lock: Writer.Lock?) = pakka { payDue0(custId, name, bills, cash, upi, lock) } // v116
    private suspend fun payDue0(custId: String, name: String, bills: List<Doc>, cash: Double, upi: Double, lock: Writer.Lock?) {
        val total = cash + upi
        val due = bills.sumOf { pf(it["pendingAmount"]) }
        if (total <= 0) throw IllegalStateException("Cash ya UPI rakam likho")
        if (total > due + 0.5) throw IllegalStateException("Udhari sirf ${Fmt.rs(Math.round(due).toDouble())} hai. Isse zyada nahi le sakte.")
        val nowIso = Instant.now().toString()
        var left = total
        val parts = mutableListOf("Cash" to cash, "UPI" to upi).filter { it.second > 0 }.map { arrayOf<Any>(it.first, it.second) }
        for (b0 in bills) {
            if (left <= 0) break
            val ref = db.collection("sales").document(b0.str("_docId").ifEmpty { b0.str("id") })
            val b = ref.bGet().data ?: throw IllegalStateException("Bill nahi mila") // v116: taaza baaki
            val bDue = pf(b["pendingAmount"])
            val take = Math.min(bDue, left)
            @Suppress("UNCHECKED_CAST")
            val ps = ((b["payments"] as? List<Any?>) ?: emptyList()).toMutableList()
            var need = take
            for (pt in parts) {
                if (need <= 0) break
                val u = Math.min(pt[1] as Double, need)
                if (u > 0) { ps.add(linkedMapOf("mode" to pt[0], "amount" to j(u), "date" to nowIso, "note" to "Girvi page se due jama")); pt[1] = (pt[1] as Double) - u; need -= u }
            }
            ref.bSet(mapOf("pendingAmount" to j(jsFixed(bDue - take, 2)), "paidAmount" to j(pf(b["paidAmount"]) + take), "payments" to ps), SetOptions.merge())
            left -= take
        }
        if (left > 0.5) throw IllegalStateException("Bill ka baaki abhi badal gaya (${Fmt.rs(left)} zyada hai). Dobara khol kar dekhein.")
        val d = lock?.let { LoanEngine.iso(it.target.atTime(0, 5)) } ?: nowIso
        for ((m, a) in listOf("Cash" to cash, "UPI" to upi)) if (a > 0) {
            val id = newId()
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to d, "type" to "IN", "mode" to m, "category" to "Customer Due Recovery", "amount" to j(a),
                "customerId" to custId, "note" to "Udhari jama (Girvi page) - $name", "id" to id))
        }
    }
}
