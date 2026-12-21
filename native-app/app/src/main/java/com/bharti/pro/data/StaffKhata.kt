package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.LocalDate
import java.time.ZoneId

/**
 * Staff ka T-khaata — esalary.html cashEmpId / getEmpLedgerSummary / openLedger / saveTransaction hubahu.
 * JAMA: Salary Accrued (bina cash, ledgerEntries), Staff Deposit (cash IN). NAMA: Salary / Staff Expense (cash OUT), Leave Deduction (bina cash).
 */
object StaffKhata {
    private val db get() = Repo.db
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun S(v: Any?) = if (v == null) "undefined" else QuickDay.js(v)
    private fun j(v: Double): Any = OrderWriter.jsNum(v)

    class Row(val id: String, val date: Any?, val desc: String, val cat: String, val jama: Double, val nama: Double, val isCash: Boolean, val mode: String)
    class Out(val rows: List<Row>, val jama: Double, val nama: Double) { val net get() = jama - nama }

    /** cashEmpId */
    fun cashEmpId(c: Map<String, Any?>, employees: List<Doc>, salPay: Map<String, Doc>): String {
        if (truthy(c["employeeId"])) return S(c["employeeId"])
        if (c["category"] != "Salary") return ""
        val sp = if (truthy(c["refId"])) salPay[S(c["refId"])] else null
        if (sp != null && employees.any { S(it["id"]) == S(sp["employeeId"]) }) return S(sp["employeeId"])
        val nm = S((sp?.get("employeeName")?.takeIf { truthy(it) }) ?: c["partyName"]?.takeIf { truthy(it) } ?: "").trim().lowercase()
        if (nm.isEmpty()) return ""
        val same = employees.filter { S(it["name"]?.takeIf { n -> truthy(n) } ?: "").trim().lowercase() == nm }
        return if (same.size == 1) S(same[0]["id"]) else ""
    }

    fun ledger(emp: Doc, employees: List<Doc>, cashflow: List<Doc>, salaryPayments: List<Doc>): Out {
        val salPay = salaryPayments.filter { it["id"] != null }.associateBy { S(it["id"]) }
        val rows = ArrayList<Row>()
        ((emp["ledgerEntries"] as? List<*>) ?: emptyList<Any>()).forEach { x ->
            val e = x as? Map<String, Any?> ?: return@forEach
            rows.add(Row(S(e["id"]), e["date"], S(e["note"]?.takeIf { truthy(it) } ?: e["category"]), S(e["category"]),
                if (e["type"] == "JAMA") pf(e["amount"]) else 0.0, if (e["type"] == "NAMA") pf(e["amount"]) else 0.0, false, ""))
        }
        cashflow.filter { cashEmpId(it, employees, salPay) == S(emp["id"]) }.forEach { c ->
            rows.add(Row(S(c["id"]), c["date"], S(c.or("remark", "note", "category")), S(c["category"]),
                if (c["type"] == "IN") pf(c["amount"]) else 0.0, if (c["type"] == "OUT") pf(c["amount"]) else 0.0, true, S(c["mode"])))
        }
        val sorted = rows.sortedBy { MerchantStatement.jsDate(it.date) }
        return Out(sorted, sorted.filter { it.jama > 0 }.sumOf { it.jama }, sorted.filter { it.jama <= 0 && it.nama > 0 }.sumOf { it.nama })
    }

    data class Cat(val id: String, val name: String, val isCash: Boolean)
    val JAMA = listOf(Cat("Salary Accrued", "Mahine ki salary chadhao (cash nahi)", false), Cat("Staff Deposit", "Staff ne paisa jama kiya (cash IN)", true))
    val NAMA = listOf(Cat("Salary", "Salary / advance diya (cash OUT)", true), Cat("Staff Expense", "Staff ka kharcha diya (cash OUT)", true), Cat("Leave Deduction", "Chhutti / penalty katauti (cash nahi)", false))

    /** updateSalaryNote */
    fun salaryNote(month: java.time.YearMonth, days: Double?): String {
        val m = month.atDay(1).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.ENGLISH))
        return if (days != null && days > 0) "Salary for $m (${OrderWriter.jsNum(days)} Days)" else "Salary for $m (Full Month)"
    }

    /** saveTransaction */
    suspend fun save(emp: Doc, dir: String, cat: Cat, amount: Double, date: LocalDate, note: String, mode: String) = pakka { save0(emp, dir, cat, amount, date, note, mode) } // v116
    private suspend fun save0(emp: Doc, dir: String, cat: Cat, amount: Double, date: LocalDate, note: String, mode: String) {
        if (amount <= 0) throw IllegalStateException("Sahi rakam likho")
        val iso = date.toString() + "T00:00:00.000Z"   // JS new Date("YYYY-MM-DD").toISOString()
        if (cat.isCash) {
            val lk = Writer.checkLock(java.time.Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate())
            val id = System.currentTimeMillis().toString()
            db.collection("cashflow").document(id).bSet(linkedMapOf("type" to (if (dir == "JAMA") "IN" else "OUT"), "amount" to j(amount), "mode" to mode,
                "date" to (lk?.let { it.target.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString() } ?: iso),
                "category" to cat.id, "remark" to note.ifEmpty { "${cat.id} - ${S(emp["name"])}" }, "employeeId" to emp["id"], "employeeName" to emp["name"], "id" to id))
        } else {
            val ref = db.collection("employees").document(emp.str("_docId").ifEmpty { S(emp["id"]) })
            val cur = ref.bGet().data ?: throw IllegalStateException("Staff nahi mila")
            val list = ((cur["ledgerEntries"] as? List<*>) ?: emptyList<Any>()).toMutableList<Any?>()
            list.add(linkedMapOf("id" to "ledg_" + System.currentTimeMillis(), "date" to iso, "type" to dir, "category" to cat.id, "amount" to j(amount), "note" to note.ifEmpty { cat.id }))
            ref.bSet(mapOf("ledgerEntries" to list), SetOptions.merge())
        }
    }
}
