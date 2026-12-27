package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.LocalDate

/**
 * v173 (website cash-hatao.js hubahu): Cashbook me har entry par 🗑, Security PIN ke saath. Rokad aur juda khaata ek saath theek.
 *  - Girvi jama / udhari jama: yahin se hatao, ya "Purani book ka tha" (khaate me rahe, sirf rokad se nikle: OldBook)
 *  - Kharcha, vyapari payment, salary, deposit: CashDelete.cashbookPlan / cashbookRun
 *  - Bill / order / purchase / girvi diya / BC: sirf paisa hatane se maal bigdega, isliye wahi page khulta hai
 */
object CashLink {
    private val db get() = Repo.db
    private fun n(v: Any?) = anyNum(v)
    private fun r2(v: Double) = Math.round(v * 100) / 100.0
    private fun j(v: Double): Any = LoanEngine.jn(v)
    private fun eq(a: Any?, b: Any?) = a != null && a.toString().isNotEmpty() && b != null && QuickDay.js(a) == QuickDay.js(b)
    private fun day(v: Any?): LocalDate? = Fmt.parse(v)?.toLocalDate()
    fun bank(m: Any?): String {
        val s = (m?.toString() ?: "").lowercase(); if (s.isEmpty()) return "cash"
        if (listOf("upi", "bank", "card", "online", "cheque").any { s.contains(it) }) return "bank"
        if (listOf("metal", "system", "wallet", "udhari").any { s.contains(it) }) return "none"
        return "cash"
    }
    fun shows(tx: Doc) = Math.abs(n(tx["amount"])) > 0 && bank(tx["mode"]) != "none"

    private val MON = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    /** note ki tareekh: "Cash Jama (27 Dec 2026) for Loan #4" */
    private fun noteDay(s: String): LocalDate? {
        val m = Regex("\\((\\d{1,2}) ([A-Za-z]{3})[a-z]* (\\d{4})\\)").find(s) ?: return null
        val k = MON.indexOf(m.groupValues[2].lowercase()); if (k < 0) return null
        return try { LocalDate.of(m.groupValues[3].toInt(), k + 1, m.groupValues[1].toInt()) } catch (_: Exception) { null }
    }

    /** kis tarah ki entry: loanpay | due | plan | open */
    fun kindOf(tx: Doc): String {
        val c = tx.str("category").lowercase(); val isIn = tx.str("type") == "IN"
        if (isIn && c.contains("loan") && !c.contains("top")) return "loanpay"
        if (c.contains("loan")) return "open"
        if (isIn && (c.contains("udhari jama") || c.contains("due recovery"))) return if (tx.list("settledUdhari").isNotEmpty() || truthy(tx["advDepId"])) "plan" else "due"
        if (Regex("sale|pos |order|repair|job cancel|purchase|merch|rate cut|scheme|bill (edit|extra)|old gold|refinery").containsMatchIn(c)) return "open"
        return "plan"
    }

    class Open(val label: String, val why: String, val kind: String, val id: String)
    internal class Bill(val s: BDoc, val p: Map<String, Any?>, val a: Double)
    internal class Due(val date: String) { val bills = ArrayList<Bill>(); var dep: BDoc? = null; var sum = 0.0 }
    class Look internal constructor(val tx: Doc, val kind: String) {
        val lines = ArrayList<String>(); val warn = ArrayList<String>()
        var del = true; var old = false; var open: Open? = null; var plan: CashDelete.Plan? = null
        internal var loan: BDoc? = null; internal var due: Due? = null
    }

    private suspend fun all(col: String) = db.collection(col).bGet().documents
    private fun data(d: BDoc): Map<String, Any?> = d.data ?: emptyMap()

    // ---- girvi jama ----
    private suspend fun findLoan(tx: Doc): BDoc? {
        val no = Regex("Loan #([\\w-]+)", RegexOption.IGNORE_CASE).find(tx.str("note"))?.groupValues?.get(1) ?: return null
        val l = all("loans").filter { eq(data(it)["loanNo"], no) || eq(data(it)["id"], no) || it.id == no }
        return l.firstOrNull { eq(data(it)["customerId"], tx["customerId"]) } ?: l.firstOrNull()
    }
    private fun total(p: Doc) = if (n(p["totalAmount"]) != 0.0) n(p["totalAmount"]) else n(p["amount"])
    private fun part(p: Doc, k: String): Double { val c = n(p["cashAmount"]); val b = n(p["bankAmount"]); return if (c <= 0 && b <= 0) total(p) else if (k == "bank") b else c }
    private fun findPay(l: Doc, tx: Doc): Int? {
        val a = n(tx["amount"]); val k = bank(tx["mode"]); val nd = noteDay(tx.str("note")); val td = day(tx["date"])
        val c = l.list("payments").withIndex().filter { !OldBook.isOld(it.value) && Math.abs(part(it.value, k) - a) < 0.01 }
        return (c.firstOrNull { it.value["date"]?.toString() == tx["date"]?.toString() } ?: c.firstOrNull { nd != null && day(it.value["date"]) == nd }
            ?: c.firstOrNull { td != null && day(it.value["date"]) == td } ?: c.singleOrNull())?.index
    }
    /** girvi ki copy jisme ye jama hata (ya purani book ka) */
    private fun loanWithout(l0: Doc, i: Int, tx: Doc, old: Boolean): MutableMap<String, Any?> {
        val l = LoanEngine.copy(l0)
        @Suppress("UNCHECKED_CAST") val ps = l["payments"] as MutableList<MutableMap<String, Any?>>
        val p = ps[i]; val a = n(tx["amount"]); val left = r2(total(p) - a); val was = l["status"]
        val op = if (!old) null else OldBook.loanPay(p["date"].toString(), a).also { if (left <= 0.004 && truthy(p["discountDays"])) it["discountDays"] = p["discountDays"] }
        if (left <= 0.004) { ps.removeAt(i); if (op != null) ps.add(i, op) }
        else { p["totalAmount"] = j(left); p[if (bank(tx["mode"]) == "bank") "bankAmount" else "cashAmount"] = 0L; if (op != null) ps.add(i + 1, op) }
        LoanEngine.recalc(l)
        if (l["status"] != "closed") { l["closeDate"] = null; if (was == "closed") { l["releaseWt"] = null; l["releaseWtAt"] = null } }
        l.remove("_docId")
        return l
    }

    // ---- udhari jama ----
    private val DUE_NOTES = setOf("Khata Auto-Settlement", "Girvi page se due jama", "Due Payment", "Cashbook Udhari Recovery", "Ledger Settlement")
    private suspend fun findDue(tx: Doc): Due? {
        val a = n(tx["amount"]); val k = bank(tx["mode"]); val sales = all("sales")
        val ids = if (truthy(tx["customerId"])) setOf(QuickDay.js(tx["customerId"])) else Regex("payment from (.+)$", RegexOption.IGNORE_CASE).find(tx.str("note"))?.groupValues?.get(1)?.trim()?.lowercase()
            ?.let { nm -> all("customers").filter { data(it).str("name").trim().lowercase() == nm }.map { d -> data(d)["id"]?.let { QuickDay.js(it) } ?: d.id }.toSet() } ?: emptySet()
        fun cid(d: BDoc) = data(d)["customerId"]?.let { QuickDay.js(it) } ?: ""
        val hasSale = truthy(tx["saleId"])
        val pool = if (hasSale) sales.filter { eq(data(it)["id"], tx["saleId"]) || it.id == QuickDay.js(tx["saleId"]) } else sales.filter { cid(it) in ids }
        val ss = tx.list("settledSales").map { "${QuickDay.js(it["saleId"])}|${it["date"]}|${n(it["amount"])}" }.toSet()
        val g = LinkedHashMap<String, Due>()
        pool.filter { data(it)["status"] != "cancelled" }.forEach { s -> data(s).list("payments").forEach { p ->
            if (OldBook.isOld(p) || bank(p["mode"]) != k || p.str("note") !in DUE_NOTES) return@forEach
            if (ss.isNotEmpty() && "${data(s)["id"]?.let { QuickDay.js(it) } ?: s.id}|${p["date"]}|${n(p["amount"])}" !in ss) return@forEach
            val x = g.getOrPut(cid(s) + "|" + p["date"] + "|" + p["note"]) { Due(p["date"].toString()) }; x.bills.add(Bill(s, p, n(p["amount"]))); x.sum += n(p["amount"])
        } }
        if (!hasSale && ss.isEmpty() && ids.isNotEmpty()) all("deposits").filter { val d = data(it); d["type"] == "IN" && d["note"] == "Advance deposit via Khata page" && cid(it) in ids && bank(d["mode"]) == k }.forEach { d ->
            val x = g.getOrPut(cid(d) + "|" + data(d)["date"] + "|Khata Auto-Settlement") { Due(data(d)["date"].toString()) }; if (x.dep == null) { x.dep = d; x.sum += n(data(d)["amount"]) }
        }
        val out = ArrayList<Due>()
        g.values.forEach { x ->
            if (Math.abs(x.sum - a) < 0.01) out.add(x)
            else if (hasSale || x.bills.size > 1) x.bills.firstOrNull { Math.abs(it.a - a) < 0.01 }?.let { b -> out.add(Due(x.date).also { it.bills.add(b); it.sum = a }) } // ek hi pal me do alag jama
        }
        val td = day(tx["date"])
        return out.firstOrNull { it.date == tx["date"]?.toString() } ?: out.firstOrNull { td != null && day(it.date) == td }
            ?: out.singleOrNull()?.takeIf { val d = day(it.date); td != null && d != null && d < td }
    }
    private fun canOld(b: Bill) = truthy(data(b.s)["isOldKhataEntry"]) || day(data(b.s)["date"]) != day(b.p["date"])

    /** kaunsa page kholna hai */
    private suspend fun target(tx: Doc): Open? {
        val c = tx.str("category").lowercase(); val note = tx.str("note").uppercase()
        fun hit(l: List<BDoc>) = l.filter { val i = data(it).str("invoiceNo"); i.isNotBlank() && note.contains(i.uppercase()) }.maxByOrNull { data(it).str("invoiceNo").length }
        if (c.contains("loan")) return findLoan(tx)?.let { Open("Girvi kholo", if (c.contains("top")) "Ye girvi par diya extra paisa hai. Girvi khol kar wahan se theek karo."
            else "Ye girvi me diya paisa hai. Ise hatane ke liye poori girvi hatani padegi: girvi kholo aur neeche 🗑 Delete dabao. Uski cashbook entry bhi hat jayegi.", "loan", it.id) }
        if (Regex("order|repair|job cancel").containsMatchIn(c)) { val os = all("orders"); val o = os.firstOrNull { eq(data(it)["id"], tx["orderId"]) } ?: hit(os)
            return Open("Order kholo", "Ye order / repair ka paisa hai. Sirf paisa hatane se order ka hisaab bigad jayega. Order khol kar wahan se cancel ya delete karo.", if (o != null && data(o).str("jobType") == "Repair" || o == null && c.contains("repair")) "repairs" else "order", o?.id ?: "") }
        if (c.contains("purchase")) return Open("Purchase page kholo", "Ye purchase ka paisa hai. Purchase khol kar wahan se hatao, tabhi maal aur khaata dono theek rahenge.", "purchases", "")
        if (Regex("merch|rate cut").containsMatchIn(c)) return Open("Vyapari kholo", "Ye vyapari ke hisaab ka paisa hai. Vyapari ke khaate se hatao, tabhi khaata aur rokad dono theek rahenge.", "merchant", tx["merchantId"]?.let { QuickDay.js(it) } ?: "")
        if (c.contains("scheme")) return Open("BC page kholo", "Ye BC scheme ka paisa hai. BC page par scheme khol kar wahan se theek karo.", "schemes", "")
        if (Regex("old gold|refinery").containsMatchIn(c)) return Open("Purana sona kholo", "Ye purane sone ka paisa hai. Wahan se hatao, tabhi sona aur paisa dono theek rahenge.", "oldmetal", "")
        val sl = all("sales"); val s = sl.firstOrNull { eq(data(it)["id"], tx["saleId"]) || eq(data(it)["id"], tx["refId"]) } ?: hit(sl)
        return Open("Bill kholo", "Ye bill ka paisa hai. Sirf paisa hatane se maal ka hisaab bigad jayega. Bill khol kar cancel karo, ya bill edit me jama theek karo.", "sale", s?.id ?: "")
    }

    private suspend fun fresh(id: String): Map<String, Any?> {
        val d = db.collection("cashflow").document(id).bGet(); val m = d.data ?: throw IllegalStateException("Entry nahi mili (shayad pehle hi hat chuki)")
        return HashMap(m).also { it["_docId"] = d.id }
    }

    suspend fun look(id: String): Look {
        val tx = fresh(id); val kind = kindOf(tx); val a = Math.abs(n(tx["amount"])); val o = Look(tx, kind)
        o.lines.add("Rokad (${if (bank(tx["mode"]) == "bank") "Bank" else "Cash"}): ${Fmt.rs(a)} ${if (tx.str("type") == "IN") "kam ho jayega" else "wapas badh jayega"}")
        when (kind) {
            "loanpay" -> {
                val d = findLoan(tx); val i = d?.let { findPay(data(it), tx) }
                if (d == null) o.warn.add("Iski girvi ab nahi hai (hat chuki). Sirf rokad theek hogi.")
                else {
                    val l = data(d); val no = l["loanNo"]?.takeIf { truthy(it) }?.let { QuickDay.js(it) } ?: d.id
                    if (i == null) { o.warn.add("Girvi #$no ke khaate me ye jama nahi mila (shayad badal chuka hai). Sirf rokad theek hogi, girvi ka khaata khud dekh lena."); o.open = Open("Girvi kholo", "", "loan", d.id) }
                    else {
                        val now = LoanEngine.copy(l); LoanEngine.recalc(now); val x = loanWithout(l, i, tx, false)
                        o.loan = d; o.old = true
                        o.lines.add("Girvi #$no: baaki ${Fmt.rs(Math.max(0.0, LoanEngine.net(now).net))} se ${Fmt.rs(Math.max(0.0, LoanEngine.net(x).net))}, byaaj dobara ginega")
                        if (l["status"] == "closed" && x["status"] != "closed") o.warn.add("Ye girvi band ho chuki hai. Hatane par wapas chalu ho jayegi.")
                    }
                }
            }
            "due" -> {
                val g = findDue(tx)
                if (g == null) o.warn.add("Is jama ka bill nahi mila. Sirf rokad theek hogi, grahak ki udhari khud dekh lena.")
                else {
                    o.due = g; o.old = g.dep == null && g.bills.isNotEmpty() && g.bills.all { canOld(it) }
                    g.bills.forEach { b -> o.lines.add("Bill ${data(b.s).str("invoiceNo").ifBlank { b.s.id }}: udhari ${Fmt.rs(b.a)} wapas badhegi") }
                    g.dep?.let { o.lines.add("Grahak ka advance ${Fmt.rs(n(data(it)["amount"]))} hatega") }
                }
            }
            "open" -> { val t = target(tx); if (t != null) { o.open = t; o.del = false; o.lines.clear(); o.lines.add(t.why) } else o.warn.add("Iski girvi ab nahi hai (hat chuki). Sirf rokad theek hogi.") }
            else -> { val p = CashDelete.cashbookPlan(id) ?: throw IllegalStateException("Entry nahi mili (shayad pehle hi hat chuki)"); o.plan = p
                if (p.jude.isNotEmpty()) o.lines.add("Saath me hatega / theek hoga: " + p.jude.joinToString(", ")); o.warn.addAll(p.haath.map { it.removePrefix("- ") }) }
        }
        return o
    }

    suspend fun apply(id: String, old: Boolean, pin: String) { UchinaWriter.checkPin(pin); pakka { apply0(id, old) } }
    private suspend fun apply0(id: String, old: Boolean) {
        val o = look(id); val tx = o.tx
        CashDelete.lockOf(tx)?.let { throw IllegalStateException("${it.why}\n\nPehle Quick page par PIN se us din ka Unlock karo, phir hatao.") }
        if (!o.del || (old && !o.old)) throw IllegalStateException("Ye yahan se nahi ho sakta")
        o.plan?.let { CashDelete.cashbookRun(it); return }
        o.loan?.let { d -> val i = findPay(data(d), tx) ?: throw IllegalStateException("Girvi abhi badal gayi, dobara dabao"); d.reference.bSet(loanWithout(data(d), i, tx, old), SetOptions.merge()) }
        o.due?.let { g ->
            for (b in g.bills) {
                val s = b.s.reference.bGet().data ?: throw IllegalStateException("Bill nahi mila")
                val ps = ((s["payments"] as? List<*>) ?: emptyList<Any?>()).toMutableList()
                @Suppress("UNCHECKED_CAST") val i = ps.indexOfFirst { val m = it as? Map<String, Any?>; m != null && !OldBook.isOld(m) && m["date"] == b.p["date"] && m["note"] == b.p["note"] && m["mode"] == b.p["mode"] && n(m["amount"]) == b.a }
                if (i < 0) throw IllegalStateException("Bill abhi badal gaya, dobara dabao")
                if (old) { ps[i] = linkedMapOf("mode" to OldBook.MODE, "amount" to j(b.a), "date" to b.p["date"], "note" to "Purani book ka jama (daybook me nahi)", "oldBook" to true); b.s.reference.bSet(mapOf("payments" to ps), SetOptions.merge()) }
                else { ps.removeAt(i); b.s.reference.bSet(mapOf("payments" to ps, "pendingAmount" to j(r2(n(s["pendingAmount"]) + b.a)), "paidAmount" to j(r2(n(s["paidAmount"]) - b.a))), SetOptions.merge()) }
            }
            g.dep?.let { d -> CashDelete.undoUdhariAdjusts(data(d)["id"] ?: d.id, null); d.reference.bDelete() }
        }
        db.collection("cashflow").document(id).bDelete()
    }
}
