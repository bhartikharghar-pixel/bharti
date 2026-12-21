package com.bharti.pro.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * BC Scheme ke baaki kaam (schemes.html hubahu): nayi scheme (purani diary wali bhi), aakhri kist undo,
 * redeem (wallet me), paisa wapas (bonus ke saath / bina), wallet se paisa wapas, delete.
 */
object SchemeOps {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v
    private fun cfDate(lock: Writer.Lock?, now: String) = lock?.target?.atTime(0, 5)?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: now
    fun bcNo(s: Doc) = if (s.str("schemeNo").isNotEmpty()) "BC-" + s.str("schemeNo") else s.str("id")
    fun paidReq(s: Doc) = s.num("paidMonthsRequired").toInt().let { if (it <= 0) 11 else it }
    fun bonusReq(s: Doc) = s.num("bonusMonthsRequired").toInt().let { if (it <= 0) 1 else it }

    /** JS: new Date('YYYY-MM-DD') + setMonth(i-1) (mahine ke aakhri din ka overflow bhi JS jaisa) */
    fun monthDate(start: LocalDate, k: Int): LocalDate = LocalDate.of(start.year, start.monthValue, 1).plusMonths(k.toLong()).plusDays((start.dayOfMonth - 1).toLong())
    private fun iso(d: LocalDate) = d.toString() + "T00:00:00.000Z"

    /** saveScheme */
    suspend fun create(custId: String, amt: Double, start: LocalDate, paidReq: Int, bonusReq: Int, legacyPaid: Set<Int>?): String = pakka { create0(custId, amt, start, paidReq, bonusReq, legacyPaid) } // v116
    private suspend fun create0(custId: String, amt: Double, start: LocalDate, paidReq: Int, bonusReq: Int, legacyPaid: Set<Int>?): String {
        if (custId.isBlank()) throw IllegalStateException("Grahak chuniye")
        if (amt <= 0) throw IllegalStateException("Sahi mahine ki kist likhiye")
        if (paidReq < 1) throw IllegalStateException("Kam se kam 1 mahina")
        val legacy = legacyPaid != null
        if (legacy && start.isAfter(LocalDate.now())) throw IllegalStateException("Purani BC ki shuru hone ki tarikh aaj se pehle ki honi chahiye")
        val total = paidReq + bonusReq
        val ledger = (1..total).map { i ->
            linkedMapOf<String, Any?>("monthNumber" to i.toLong(), "expectedDate" to iso(monthDate(start, i - 1)), "paidDate" to null, "amount" to j(amt), "mode" to "-",
                "status" to if (i > paidReq) "pending_bonus" else "pending")
        }
        val scheme = linkedMapOf<String, Any?>("customerId" to custId, "amount" to j(amt), "startDate" to iso(start), "status" to "active",
            "paidMonthsRequired" to paidReq.toLong(), "bonusMonthsRequired" to bonusReq.toLong(), "ledger" to ledger)
        if (legacy) {
            ledger.forEach { m -> if ((m["monthNumber"] as Long).toInt() in legacyPaid!!) { m["status"] = "paid"; m["mode"] = "Purana (Diary)"; m["paidDate"] = m["expectedDate"]; m["legacy"] = true } }
            val paid = ledger.filter { it["status"] == "paid" }
            if (paid.size >= paidReq) {
                val last = paid.map { it["paidDate"].toString() }.sorted().last()
                ledger.forEach { m -> if ((m["monthNumber"] as Long) > paidReq) { m["status"] = "bonus_applied"; m["mode"] = "System"; m["paidDate"] = last; m["legacy"] = true } }
                scheme["status"] = "completed"
            }
            scheme["isLegacyImport"] = true; scheme["importedOn"] = Instant.now().toString()
        }
        val all = db.collection("schemes").bGet().documents
        scheme["schemeNo"] = ((all.maxOfOrNull { (it.data?.get("schemeNo")?.toString()?.toIntOrNull()) ?: 0 } ?: 0) + 1).toLong()
        val id = newId(); scheme["id"] = id
        db.collection("schemes").document(id).bSet(scheme)
        return id
    }

    @Suppress("UNCHECKED_CAST")
    private fun ledgerOf(s: Doc) = ((s["ledger"] as? List<*>) ?: emptyList<Any>()).map { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } ?: LinkedHashMap() }

    /** undoLastPayment: lautata hai sandesh */
    suspend fun undoLast(docId: String, lock: Writer.Lock?): String = pakka { undoLast0(docId, lock) } // v116
    private suspend fun undoLast0(docId: String, lock: Writer.Lock?): String {
        val ref = db.collection("schemes").document(docId)
        val s = ref.bGet().data ?: throw IllegalStateException("Scheme nahi mili")
        val ledger = ledgerOf(s)
        var last = -1; var revBonus = false
        for (i in ledger.indices.reversed()) {
            val st = ledger[i]["status"]
            if (st == "bonus_applied") { ledger[i]["status"] = "pending_bonus"; ledger[i]["paidDate"] = null; ledger[i]["mode"] = "-"; revBonus = true; continue }
            if (st == "paid") { last = i; break }
        }
        if (last == -1) throw IllegalStateException("Undo karne ko koi kist nahi mili")
        ledger.forEachIndexed { i, m -> if (m["status"] == "paid" && QuickDay.js(m["paidDate"]) > QuickDay.js(ledger[last]["paidDate"])) last = i }
        val m = ledger[last]
        val amt = QuickDay.pf(m["amount"]); val mode = QuickDay.js(m["mode"]).ifEmpty { "Cash" }; val legacy = truthy(m["legacy"])
        val mn = QuickDay.js(m["monthNumber"])
        m["status"] = "pending"; m["paidDate"] = null; m["mode"] = "-"
        if (!legacy) {
            val id = newId()
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to cfDate(lock, Instant.now().toString()), "type" to "OUT", "mode" to mode,
                "category" to "Scheme Installment Reversal", "amount" to j(amt), "note" to "Reverted Month $mn payment for Scheme #${bcNo(s.plus("id" to (s["id"] ?: docId)))}",
                "schemeId" to (s["id"] ?: docId), "id" to id))
        }
        ref.bUpdate(mapOf("ledger" to ledger, "status" to "active"))
        var msg = if (legacy) "Mahina $mn (${Fmt.rs(amt)}) ka diary wala tick hata diya. Cash book me kuch nahi badla." else "Mahina $mn ki kist (${Fmt.rs(amt)}) hat gayi, cash book me ulti entry ban gayi."
        if (revBonus) msg += " Bonus mahina bhi hat gaya, kyunki BC ab poori nahi hai."
        return msg
    }

    /** redeemScheme: poori raqam grahak ke BC wallet me */
    suspend fun redeem(docId: String, refVal: String, lock: Writer.Lock?): Double = pakka { redeem0(docId, refVal, lock) } // v116
    private suspend fun redeem0(docId: String, refVal: String, lock: Writer.Lock?): Double {
        val ref = db.collection("schemes").document(docId)
        val s = ref.bGet().data ?: throw IllegalStateException("Scheme nahi mili")
        if (s.str("status") == "redeemed") throw IllegalStateException("Ye scheme pehle hi redeem ho chuki hai")
        val amt = QuickDay.pf(s["amount"])
        val maturity = amt * (paidReq(s) + bonusReq(s)); val bonus = amt * bonusReq(s)
        val cref = db.collection("customers").document(s.str("customerId"))
        val c = cref.bGet().data ?: throw IllegalStateException("Is scheme ka grahak nahi mila, redeem nahi kiya")
        cref.bUpdate("bcBalance", j(QuickDay.pf(c["bcBalance"]) + maturity))
        val now = Instant.now().toString()
        ref.bUpdate(mapOf("status" to "redeemed", "redeemDate" to now, "redeemRef" to refVal.ifBlank { "Wallet Transfer" }))
        if (bonus > 0) {
            val id = newId(); val sid = s["id"] ?: docId
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to cfDate(lock, now), "type" to "OUT", "mode" to "System", "category" to "Scheme Bonus Expense",
                "amount" to j(bonus), "customerId" to s["customerId"], "note" to "Bonus given for Matured Scheme #${bcNo(s.plus("id" to sid))} (Added to Wallet)", "schemeId" to sid, "id" to id))
        }
        return maturity
    }

    class RetInfo(val paidTotal: Double, val bonus: Double, val matured: Boolean, val jamaM: Int)
    fun retInfo(s: Doc): RetInfo {
        val amt = s.num("amount"); val jama = s.list("ledger").count { it.str("status") == "paid" }
        return RetInfo(jama * amt, amt * bonusReq(s), s.str("status") == "completed" || jama >= paidReq(s), jama)
    }

    /** saveReturn (scheme): BC band, jama ka paisa (aur bonus) wapas */
    suspend fun returnScheme(docId: String, a: Double, withBonusIn: Boolean, mode: String, note: String, custName: String, lock: Writer.Lock?) = pakka { returnScheme0(docId, a, withBonusIn, mode, note, custName, lock) } // v116
    private suspend fun returnScheme0(docId: String, a: Double, withBonusIn: Boolean, mode: String, note: String, custName: String, lock: Writer.Lock?) {
        val ref = db.collection("schemes").document(docId)
        val s = ref.bGet().data ?: throw IllegalStateException("Scheme nahi mili")
        if (s.str("status") == "redeemed") throw IllegalStateException("Ye BC pehle hi band ho chuki hai") // v116
        val r = retInfo(s); val withB = withBonusIn && r.matured
        if (a <= 0) throw IllegalStateException("Wapas rakam likho")
        if (!withB && a > r.paidTotal) throw IllegalStateException("Bina bonus jama (${Fmt.rs(r.paidTotal)}) se zyada wapas nahi kar sakte")
        val prin = Math.min(a, r.paidTotal); val bon = if (withB) Math.max(0.0, a - r.paidTotal) else 0.0
        val now = Instant.now().toString(); val sid = s["id"] ?: docId; val no = bcNo(s.plus("id" to sid)); val d = cfDate(lock, now)
        if (prin > 0) { val id = newId(); db.collection("cashflow").document(id).bSet(linkedMapOf("date" to d, "type" to "OUT", "mode" to mode, "category" to "Scheme Cash Return",
            "amount" to j(prin), "customerId" to s["customerId"], "schemeId" to sid, "note" to "BC $no ka jama paisa wapas - $custName" + (if (note.isNotBlank()) " - $note" else ""), "id" to id)) }
        if (bon > 0) { val id = newId(); db.collection("cashflow").document(id).bSet(linkedMapOf("date" to d, "type" to "OUT", "mode" to mode, "category" to "Scheme Bonus Expense",
            "amount" to j(bon), "customerId" to s["customerId"], "schemeId" to sid, "note" to "BC $no ka bonus (paisa wapas ke saath) - $custName", "id" to id)) }
        ref.bUpdate(mapOf("status" to "redeemed", "redeemDate" to now, "redeemType" to "cash", "redeemRef" to "Paisa wapas ($mode)",
            "cashReturn" to linkedMapOf("date" to now, "amount" to j(a), "principal" to j(prin), "bonus" to j(bon), "withBonus" to withB, "mode" to mode, "note" to note,
                "kaat" to j(Math.max(0.0, r.paidTotal - prin)))))
    }

    /** saveReturn (wallet): wallet se paisa wapas */
    @Suppress("UNCHECKED_CAST")
    suspend fun returnWallet(docId: String, a: Double, mode: String, note: String, custName: String, lock: Writer.Lock?) = pakka { returnWallet0(docId, a, mode, note, custName, lock) } // v116
    private suspend fun returnWallet0(docId: String, a: Double, mode: String, note: String, custName: String, lock: Writer.Lock?) {
        if (a <= 0) throw IllegalStateException("Wapas rakam likho")
        val ref = db.collection("schemes").document(docId)
        val s = ref.bGet().data ?: throw IllegalStateException("Scheme nahi mili")
        val cref = db.collection("customers").document(s.str("customerId"))
        val c = cref.bGet().data ?: throw IllegalStateException("Grahak nahi mila")
        val bal = QuickDay.pf(c["bcBalance"])
        if (a > bal) throw IllegalStateException("Wallet me itna paisa nahi hai")
        val now = Instant.now().toString(); val sid = s["id"] ?: docId
        val id = newId()
        db.collection("cashflow").document(id).bSet(linkedMapOf("date" to cfDate(lock, now), "type" to "OUT", "mode" to mode, "category" to "Scheme Wallet Cash Return",
            "amount" to j(a), "customerId" to s["customerId"], "schemeId" to sid,
            "note" to "BC Wallet se paisa wapas - $custName (${bcNo(s.plus("id" to sid))})" + (if (note.isNotBlank()) " - $note" else ""), "id" to id))
        cref.bUpdate("bcBalance", j(Math.round((bal - a) * 100) / 100.0))
        val wr = ((s["walletReturns"] as? List<*>) ?: emptyList<Any>()).toMutableList<Any?>()
        wr.add(linkedMapOf("date" to now, "amount" to j(a), "mode" to mode, "note" to note))
        ref.bUpdate("walletReturns", wr)
    }

    /** deleteScheme (cash book ki purani entry nahi hatti) */
    suspend fun delete(docId: String) { db.collection("schemes").document(docId).bDelete() }
}
