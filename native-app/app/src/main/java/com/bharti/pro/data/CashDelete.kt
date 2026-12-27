package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant

/**
 * Cashbook / Passbook ki entry hatana, website hubahu:
 *  - Cashbook (cashflow.html): deleteManualTx — sirf haath wali entry (sale / order / girvi / vyapari / BC / purana sona wali nahi),
 *    pehle jaanch: jo saath hatega (jude) aur jo haath se theek karna hoga (haath); locked din par mana.
 *  - Passbook (index.html): deletePassbookEntry (isManual ya Quick Sale "[Inv: "), deleteDuplicateEntry (usi din bilkul aisi system entry).
 *  - undoUdhariAdjusts, saveContraEntry (Cash ↔ Bank).
 */
object CashDelete {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun num(v: Any?) = anyNum(v)
    private fun r2(v: Double) = Math.floor(v * 100 + 0.5) / 100
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun did(d: Map<String, Any?>) = (d["_docId"] ?: d["id"])?.toString() ?: ""
    private fun sameId(a: Any?, b: Any?) = a != null && a != "" && a.toString() == b?.toString()
    private suspend fun get(col: String, id: Any?): MutableMap<String, Any?>? {
        if (id == null || id.toString().isEmpty()) return null
        val d = db.collection(col).document(id.toString()).bGet()
        return d.data?.let { HashMap<String, Any?>(it).also { m -> m["_docId"] = d.id } }
    }
    private suspend fun del(col: String, id: String) = db.collection(col).document(id).bDelete()
    private suspend fun put(col: String, m: Map<String, Any?>) {
        val x = HashMap(m); val id = did(x); x.remove("_docId")
        db.collection(col).document(id).bSet(x, SetOptions.merge())
    }
    @Suppress("UNCHECKED_CAST")
    private fun lst(v: Any?): MutableList<MutableMap<String, Any?>> = ((v as? List<*>) ?: emptyList<Any>()).mapNotNull { (it as? Map<String, Any?>)?.let { m -> HashMap(m) as MutableMap<String, Any?> } }.toMutableList()

    /** cashbook entry locked din ki hai? (db.js _cashflowLockBlock delete) */
    suspend fun lockOf(tx: Map<String, Any?>): Writer.Lock? {
        if (tx["isCashMilanAdj"] == true) return null
        val d = Fmt.parse(tx["date"])?.toLocalDate() ?: return null
        return Writer.checkLock(d)
    }

    // ---------------- undoUdhariAdjusts ----------------
    suspend fun undoUdhariAdjusts(fromDepId: Any?, toUdhariId: Any?): Int = pakka { undoUdhariAdjusts0(fromDepId, toUdhariId) } // v116
    private suspend fun undoUdhariAdjusts0(fromDepId: Any?, toUdhariId: Any?): Int {
        val all = try { db.collection("deposits").bGet().documents.map { d -> HashMap<String, Any?>(d.data ?: emptyMap()).also { it["_docId"] = d.id } } } catch (_: Exception) { emptyList() }
        val outs = all.filter { o -> o["type"] == "OUT" && o["source"] == "udhari_adjust" && (
            (fromDepId != null && o["adjFromDepId"]?.toString() == fromDepId.toString()) ||
            (toUdhariId != null && lst(o["adjTo"]).any { t -> t["depId"]?.toString() == toUdhariId.toString() })) }
        for (o in outs) {
            for (t in lst(o["adjTo"])) {
                if (toUdhariId != null && t["depId"]?.toString() == toUdhariId.toString()) continue
                val u = all.firstOrNull { it["id"]?.toString() == t["depId"]?.toString() } ?: continue
                u["amount"] = j(r2(num(u["amount"]) + num(t["amount"])))
                if (u["payments"] is List<*>) u["payments"] = lst(u["payments"]).filter { p -> p["adjId"]?.toString() != o["id"]?.toString() }
                put("deposits", u)
            }
            del("deposits", did(o))
        }
        return outs.size
    }

    // ---------------- Cashbook (cashflow.html) ----------------
    fun contraRef(row: Map<String, Any?>): String {
        if (truthy(row["contraRef"])) return row["contraRef"].toString()
        return Regex("\\[Ref:\\s*(CONTRA-[A-Z]?\\d+(?:-\\d+)?)\\]").find(row["note"]?.toString() ?: "")?.groupValues?.get(1) ?: ""
    }

    private fun moneyType(m: Any?): String {
        val s = (m?.toString() ?: "").lowercase(); if (s.isEmpty()) return "cash"
        if (listOf("upi", "bank", "card", "online", "cheque").any { s.contains(it) }) return "bank"
        if (listOf("metal", "system", "wallet", "udhari").any { s.contains(it) }) return "none"
        return "cash"
    }

    /** loadMasterLedger: kaun si cashflow line "haath wali" hai (🗑 dikhta hai) */
    fun cashbookDeletable(f: Map<String, Any?>): Boolean {
        if (Math.abs(num(f["amount"])) == 0.0 || moneyType(f["mode"]) == "none") return false
        val cat = (f["category"]?.toString() ?: "").lowercase(); val note = (f["note"]?.toString() ?: "").lowercase()
        if (cat.contains("sale") || cat.contains("pos") || note.contains("inv-") || note.contains("bill")) return false
        if (cat.contains("order") || cat.contains("repair") || note.contains("ord-") || note.contains("job")) return false
        if (cat.contains("loan")) return false
        if (cat.contains("purchase") || cat.contains("merch") || cat.contains("rate cut") || note.contains("pur-") || note.contains("set-")) return false
        if (cat.contains("scheme") || note.contains("sch-")) return false
        if (cat.contains("old") || note.contains("ur-")) return false
        return true
    }

    class Plan(val tx: Map<String, Any?>, val jude: List<String>, val haath: List<String>) {
        internal var contraLeg: Map<String, Any?>? = null; internal var mpRow: Map<String, Any?>? = null
        internal var depRow: Map<String, Any?>? = null; internal var salRow: Map<String, Any?>? = null; internal var advRow: Map<String, Any?>? = null
        internal val salesFix = ArrayList<Triple<MutableMap<String, Any?>, Double, Int>>()
        internal val udhFix = ArrayList<Triple<MutableMap<String, Any?>, Map<String, Any?>, Double>>()
        val message: String get() = (if (jude.isNotEmpty()) "Ye entry aur iska jude hue hisaab (${jude.joinToString(" / ")}) bhi hat jayega." else "Ye entry delete karein?") +
            (if (haath.isNotEmpty()) "\n\nDhyan dein:\n" + haath.joinToString("\n") else "")
    }

    /** deleteManualTx ki jaanch. null = entry nahi mili. Locked din ho to IllegalStateException. */
    suspend fun cashbookPlan(id: String): Plan? {
        val tx = get("cashflow", id) ?: return null
        lockOf(tx)?.let { throw IllegalStateException("${it.why}\n\nIs din ki entry delete nahi ho sakti.\nZaroori ho to pehle Quick page par PIN se us din ka Unlock karein.") }
        val cat = tx["category"]?.toString() ?: ""; val amt = num(tx["amount"])
        val jude = ArrayList<String>(); val haath = ArrayList<String>()
        val p = Plan(tx, jude, haath)
        var handled = false
        if (cat == "Contra (Transfer)") {
            handled = true
            val ref = contraRef(tx)
            val legs = if (ref.isEmpty()) emptyList() else db.collection("cashflow").bGet().documents.map { d -> HashMap<String, Any?>(d.data ?: emptyMap()).also { it["_docId"] = d.id } }
                .filter { c -> !sameId(c["id"], tx["id"]) && c["category"] == "Contra (Transfer)" && contraRef(c) == ref && c["date"] == tx["date"] && num(c["amount"]) == amt && c["type"] != tx["type"] }
            if (legs.size == 1) { p.contraLeg = legs[0]; jude.add("Contra dusra hissa") } else haath.add("- Contra ka dusra hissa (Cash/Bank) nahi mila, use alag se hatayein.")
        }
        if (cat == "Vyapari Payment") {
            handled = true
            val mp = if (truthy(tx["refId"])) get("merchant_payments", tx["refId"]) else null
            val mpAmt = if (mp == null) 0.0 else num(if (mp.containsKey("amount") && mp["amount"] != null) mp["amount"] else mp["cash"])
            if (mp != null && sameId(mp["id"], tx["refId"]) && sameId(mp["merchantId"], tx["merchantId"]) && mpAmt == amt &&
                (if (mp["paymentType"] == "IN") "IN" else "OUT") == tx["type"] && num(mp["gold"]) <= 0 &&
                !truthy(mp["purchaseId"]) && !truthy(mp["inventoryId"]) && !truthy(mp["orderId"]) && !truthy(mp["isClearEntry"])) { p.mpRow = mp; jude.add("vyapari khata") }
            else haath.add("- Vyapari khata ki entry Merchants page par haath se hatayein.")
        }
        val ss = lst(tx["settledSales"])
        if (ss.isNotEmpty()) {
            handled = true
            var ok = true; val seen = HashSet<String>()
            for (it in ss) {
                val a = num(it["amount"]); val sid = it["saleId"]
                if (sid == null || !seen.add(sid.toString()) || a <= 0) { ok = false; break }
                val s = get("sales", sid)
                val pi = if (s != null) lst(s["payments"]).indexOfFirst { x -> x["date"] == it["date"] && num(x["amount"]) == a && x["note"] == "Cashbook Udhari Recovery" } else -1
                if (s == null || !sameId(s["id"], sid) || pi < 0 || num(s["paidAmount"]) < a) { ok = false; break }
                p.salesFix.add(Triple(s, a, pi))
            }
            if (ok) jude.add("udhari bill ka jama") else { p.salesFix.clear(); haath.add("- Udhari bill ka baaki Sales page par haath se theek karein.") }
        } else if (cat == "Purani Udhari Jama" && (truthy(tx["saleId"]) || Regex("bill", RegexOption.IGNORE_CASE).containsMatchIn(tx["note"]?.toString() ?: ""))) {
            handled = true; haath.add("- Udhari bill ka baaki Sales page par haath se theek karein.")
        }
        val su = lst(tx["settledUdhari"])
        if (su.isNotEmpty()) {
            handled = true; var ok = true
            for (it in su) {
                val a = num(it["amount"])
                val d = if (truthy(it["depId"])) get("deposits", it["depId"]) else null
                if (d == null || !sameId(d["id"], it["depId"]) || a <= 0) { ok = false; break }
                p.udhFix.add(Triple(d, it, a))
            }
            if (ok) jude.add("udhari diya ka jama") else { p.udhFix.clear(); haath.add("- Udhari Diya ka baaki Dues & Deposit page par haath se theek karein.") }
        }
        if (truthy(tx["advDepId"])) {
            handled = true
            val ad = get("deposits", tx["advDepId"])
            if (ad != null && sameId(ad["id"], tx["advDepId"])) { p.advRow = ad; jude.add("customer advance") } else haath.add("- Customer ka advance Dues & Deposit page par haath se hatayein.")
        }
        if (cat == "Customer Deposit") {
            handled = true
            val dep = if (truthy(tx["refId"])) get("deposits", tx["refId"]) else null
            if (dep != null && sameId(dep["id"], tx["refId"]) && sameId(dep["customerId"], tx["customerId"]) && num(dep["amount"]) == amt) { p.depRow = dep; jude.add("customer deposit") }
            else haath.add("- Customer ka deposit Deposits page par haath se hatayein.")
        }
        if (cat == "Customer Deposit (Jama)" || cat == "Deposit Return (Nikal)") { // v173: Grahak khata ka advance / wapas (deposits me wahi pal, wahi raqam)
            handled = true
            val t0 = Fmt.parse(tx["date"])
            val dep = db.collection("deposits").bGet().documents.map { d -> HashMap<String, Any?>(d.data ?: emptyMap()).also { it["_docId"] = d.id } }.firstOrNull { d ->
                val t1 = Fmt.parse(d["date"]); d["type"] == tx["type"] && num(d["amount"]) == amt && t0 != null && t1 != null && Math.abs(java.time.Duration.between(t0, t1).toMillis()) < 5000 }
            if (dep != null) { p.depRow = dep; jude.add(if (tx["type"] == "IN") "customer ka advance" else "advance wapas ki entry") } else haath.add("- Customer ka advance Dues & Deposit page par haath se theek karein.")
        }
        if (cat == "Customer Udhari Given" && truthy(tx["refId"])) {
            handled = true
            val ud = get("deposits", tx["refId"])
            if (ud != null && sameId(ud["id"], tx["refId"]) && ud["source"] == "udhari_given") {
                if (num(ud["amount"]) < num(if (truthy(ud["origAmount"])) ud["origAmount"] else ud["amount"])) haath.add("- Is udhari ka kuch jama ho chuka hai; wo jama entries Cashbook me rahengi.")
                p.depRow = ud; jude.add("customer ka udhari baaki")
            } else haath.add("- Customer ka udhari baaki Dues & Deposit page par haath se theek karein.")
        }
        if (cat == "Salary") {
            handled = true
            val sal = if (truthy(tx["refId"])) get("salary_payments", tx["refId"]) else null
            if (sal != null && sameId(sal["id"], tx["refId"]) && num(sal["amount"]) == amt) { p.salRow = sal; jude.add("staff salary record") }
            else haath.add("- Staff salary ka record Salary page par haath se hatayein.")
        }
        if (!handled && (truthy(tx["refId"]) || truthy(tx["saleId"]) || truthy(tx["employeeId"]) || Regex("due recovery|deposit", RegexOption.IGNORE_CASE).containsMatchIn(cat)))
            haath.add("- Is entry se juda hisaab (bill / deposit / staff) haath se theek karein.")
        return p
    }

    /** Pehle judi cheezein, aakhir me ye entry */
    suspend fun cashbookRun(p: Plan) = pakka { cashbookRun0(p) } // v116
    private suspend fun cashbookRun0(p: Plan) {
        val tx = p.tx; val amt = num(tx["amount"])
        for ((s, a, pi) in p.salesFix) {
            val ps = lst(s["payments"]); if (pi in ps.indices) ps.removeAt(pi)
            put("sales", HashMap(s).also { it["pendingAmount"] = j(r2(num(s["pendingAmount"]) + a)); it["paidAmount"] = j(r2(num(s["paidAmount"]) - a)); it["payments"] = ps })
        }
        p.mpRow?.let { mp ->
            del("merchant_payments", did(mp))
            try {
                get("merchants", mp["merchantId"])?.let { m ->
                    val b = num(m["balance"]) + (if (tx["type"] == "OUT") amt else -amt)
                    db.collection("merchants").document(did(m)).bSet(mapOf("balance" to j(b), "cashBalance" to j(b)), SetOptions.merge())
                }
            } catch (_: Exception) {}
        }
        for ((d, it, a) in p.udhFix) {
            val x = HashMap(d); x["amount"] = j(r2(num(d["amount"]) + a))
            if (d["payments"] is List<*>) { val ps = lst(d["payments"]); val k = ps.indexOfFirst { q -> q["date"] == it["date"] && num(q["amount"]) == a }; if (k >= 0) ps.removeAt(k); x["payments"] = ps }
            put("deposits", x)
        }
        p.advRow?.let { undoUdhariAdjusts(it["id"], null); del("deposits", did(it)) }
        p.depRow?.let { d ->
            if (d["type"] == "IN") undoUdhariAdjusts(d["id"], null) else if (d["source"] == "udhari_given") undoUdhariAdjusts(null, d["id"])
            del("deposits", did(d))
        }
        p.salRow?.let { del("salary_payments", did(it)) }
        p.contraLeg?.let { del("cashflow", did(it)) }
        del("cashflow", did(tx))
    }

    // ---------------- Passbook (index.html) ----------------
    fun passbookDeletable(t: Map<String, Any?>) = t["isManual"] == true || (t["note"]?.toString() ?: "").contains("[Inv: ")

    /** Usi din bilkul ek jaisi system entry: baad wali "dohrayi" */
    fun dupIds(dayTxs: List<Map<String, Any?>>): Set<String> {
        val seen = HashSet<String>(); val out = HashSet<String>()
        dayTxs.sortedBy { it["date"]?.toString() ?: "" }.forEach { t ->
            if (t["isManual"] == true) return@forEach
            var amt = num(t["amount"]); var type = t["type"]?.toString()?.ifEmpty { null } ?: "OUT"
            if (amt < 0 && type == "IN") { type = "OUT"; amt = Math.abs(amt) }
            val k = listOf(type, QuickDay.js(t["mode"]), t["category"]?.toString() ?: "Other", QuickDay.js(amt), (t["note"]?.toString() ?: "").trim(), t["orderId"]?.toString() ?: "", t["refId"]?.toString() ?: "").joinToString("|")
            if (!seen.add(k)) out.add(did(t))
        }
        return out
    }

    suspend fun deleteDuplicate(t: Map<String, Any?>) = pakka { deleteDuplicate0(t) } // v116
    private suspend fun deleteDuplicate0(t: Map<String, Any?>) {
        lockOf(t)?.let { throw IllegalStateException("${it.why}\n\nIs din ki entry delete nahi ho sakti.") }
        del("cashflow", did(t))
    }

    private fun isSilverP(p: Any?, rates: Map<String, Any?>): Boolean {
        val s = (p?.toString() ?: "").uppercase(); if (s.isEmpty()) return false
        if (s.contains("SIL") || s.contains("92.5") || s.contains("99.9")) return true
        return ((rates["customSilverPurities"] as? List<*>) ?: emptyList<Any>()).any { (it as? Map<*, *>)?.get("name")?.toString()?.uppercase() == s }
    }

    /** deletePassbookEntry. Lautata hai chhota sandesh. */
    suspend fun passbookDelete(t: Map<String, Any?>, all: List<Map<String, Any?>>, rates: Map<String, Any?>): String = pakka { passbookDelete0(t, all, rates) } // v116
    private suspend fun passbookDelete0(t: Map<String, Any?>, all: List<Map<String, Any?>>, rates: Map<String, Any?>): String {
        lockOf(t)?.let { throw IllegalStateException("${it.why}\n\nIs din ki entry delete nahi ho sakti.\nZaroori ho to pehle Quick page par PIN se us din ka Unlock karein.") }
        val cat = t["category"]?.toString() ?: ""
        val contra = if (truthy(t["contraRef"])) t["contraRef"].toString() else Regex("\\[Ref:\\s*(CONTRA-[A-Z]?\\d+(?:-\\d+)?)\\]").find(t["note"]?.toString() ?: "")?.groupValues?.get(1) ?: ""
        if (contra.isNotEmpty()) {
            all.filter { x -> x["contraRef"] == contra || (x["note"]?.toString() ?: "").contains(contra) }.forEach { del("cashflow", did(it)) }
            return "Contra Transfer (dono taraf) hat gaya"
        }
        if (cat == "Vyapari Payment") {
            if (truthy(t["refId"])) try { del("merchant_payments", t["refId"].toString()) } catch (_: Exception) {}
            if (truthy(t["merchantId"])) try {
                get("merchants", t["merchantId"])?.let { m ->
                    val a = num(t["amount"]); val b = if (t["type"] == "OUT") num(m["balance"]) + a else num(m["balance"]) - a
                    db.collection("merchants").document(did(m)).bSet(mapOf("balance" to j(b), "cashBalance" to j(b)), SetOptions.merge())
                }
            } catch (_: Exception) {}
        }
        val ss = lst(t["settledSales"])
        if (cat == "Purani Udhari Jama" && ss.isNotEmpty()) {
            for (it in ss) try {
                get("sales", it["saleId"])?.let { s ->
                    val a = num(it["amount"])
                    val x = HashMap(s); x["pendingAmount"] = j(num(s["pendingAmount"]) + a); x["paidAmount"] = j(Math.max(0.0, num(s["paidAmount"]) - a))
                    if (s["payments"] is List<*>) x["payments"] = lst(s["payments"]).filter { q -> !(q["date"] == it["date"] && num(q["amount"]) == a) }
                    put("sales", x)
                }
            } catch (_: Exception) {}
        } else if (cat == "Purani Udhari Jama" && truthy(t["saleId"])) try {
            get("sales", t["saleId"])?.let { s ->
                val a = num(t["amount"]); val ps = lst(s["payments"])
                val k = ps.indexOfFirst { q -> q["date"] == t["date"] && num(q["amount"]) == a }
                if (k >= 0) { ps.removeAt(k); put("sales", HashMap(s).also { x -> x["pendingAmount"] = j(num(s["pendingAmount"]) + a); x["paidAmount"] = j(Math.max(0.0, num(s["paidAmount"]) - a)); x["payments"] = ps }) }
            }
        } catch (_: Exception) {}
        val su = lst(t["settledUdhari"])
        if (cat == "Purani Udhari Jama" && su.isNotEmpty()) for (it in su) try {
            get("deposits", it["depId"])?.let { d ->
                val a = num(it["amount"]); val x = HashMap(d); x["amount"] = j(r2(num(d["amount"]) + a))
                if (d["payments"] is List<*>) x["payments"] = lst(d["payments"]).filter { q -> !(q["date"] == it["date"] && num(q["amount"]) == a) }
                put("deposits", x)
            }
        } catch (_: Exception) {}
        if (cat == "Purani Udhari Jama" && truthy(t["advDepId"])) try { undoUdhariAdjusts(t["advDepId"], null); del("deposits", t["advDepId"].toString()) } catch (_: Exception) {}
        if (cat == "Customer Udhari Given" && truthy(t["refId"])) try { undoUdhariAdjusts(null, t["refId"]); del("deposits", t["refId"].toString()) } catch (_: Exception) {}
        if (cat == "Customer Deposit" && truthy(t["refId"])) try { undoUdhariAdjusts(t["refId"], null); del("deposits", t["refId"].toString()) } catch (_: Exception) {}
        if (cat == "Salary" && truthy(t["refId"])) try { del("salary_payments", t["refId"].toString()) } catch (_: Exception) {}

        // Quick Sale: maal stock me wapas, URD hatao, dono Cash/Bank line + bill hatao
        if (t["isManual"] != true && truthy(t["refId"])) {
            val sale = get("sales", t["refId"])
            if (sale != null && truthy(sale["isQuickSale"])) {
                for (it in if (sale["status"] == "cancelled") emptyList() else lst(sale["items"])) {
                    if (truthy(it["isOldGold"]) || !truthy(it["id"]) || Regex("^qs_item_").containsMatchIn(it["id"].toString())) continue
                    val bc = it["barcode"]?.toString() ?: ""
                    if (bc.isEmpty() || bc.startsWith("QS-")) continue
                    val st = get("inventory", it["id"]) ?: continue
                    val bU = (st["barcode"]?.toString() ?: "").uppercase(); val cU = (st["category"]?.toString() ?: "").uppercase()
                    val bulk = isSilverP(st["purity"], rates) || bU.startsWith("LOOSE") || cU.contains("LOOSE") || cU.contains("MIX") || cU.contains("BULK") ||
                        num(st["pieces"]).toInt() > 1 || st["status"] == "stock" || num(st["netWt"]) < 0.01
                    val upd = linkedMapOf<String, Any?>()
                    if (bulk) {
                        val w = num(if (it.containsKey("netWt") && it["netWt"] != null) it["netWt"] else it["weight"])
                        val gw = num(if (it.containsKey("grossWt") && it["grossWt"] != null) it["grossWt"] else it["weight"])
                        val g = jsFixed(num(st["grossWt"]) + gw, 3)
                        upd["grossWt"] = j(g); upd["netWt"] = j(jsFixed(num(st["netWt"]) + w, 3)); upd["weight"] = j(g)
                        upd["pieces"] = num(st["pieces"]).toLong() + (num(it["sellQty"]).toLong().takeIf { q -> q != 0L } ?: 1L)
                    } else if (num(st["pieces"]).toInt() < 1) upd["pieces"] = 1L
                    upd["status"] = "stock"; upd["soldDate"] = null
                    db.collection("inventory").document(did(st)).bSet(upd, SetOptions.merge())
                }
                try { db.collection("old_gold").bGet().documents.filter { it.get("saleId")?.toString() == t["refId"].toString() }.forEach { it.reference.bDelete() } } catch (_: Exception) {}
                all.filter { x -> x["refId"]?.toString() == t["refId"].toString() && x["isManual"] != true }.forEach { del("cashflow", did(it)) }
                del("sales", t["refId"].toString())
                return "Quick Sale aur juda hisaab ulta ho gaya"
            }
        }
        del("cashflow", did(t))
        return "Entry hat gayi, juda hisaab bhi ulta"
    }

    // ---------------- Contra ----------------
    suspend fun contra(deposit: Boolean, amt: Double, note: String, lock: Writer.Lock?) = pakka { contra0(deposit, amt, note, lock) } // v116
    private suspend fun contra0(deposit: Boolean, amt: Double, note: String, lock: Writer.Lock?) {
        if (amt <= 0) throw IllegalStateException("Sahi rakam daalo")
        val iso = lock?.let { it.target.atTime(0, 5).atZone(java.time.ZoneId.systemDefault()).toInstant().toString() } ?: Instant.now().toString()
        val ref = "CONTRA-T" + System.currentTimeMillis() + "-" + (Math.random() * 1000).toInt().toString().padStart(3, '0')
        val base = note.trim().ifEmpty { if (deposit) "Cash Deposit to Bank" else "Cash Withdrawal from Bank" }
        val fin = "$base [Ref: $ref]"
        val legs = if (deposit) listOf("OUT" to "Cash", "IN" to "Bank Transfer") else listOf("OUT" to "Bank Transfer", "IN" to "Cash")
        for ((type, mode) in legs) {
            val id = newId()
            db.collection("cashflow").document(id).bSet(linkedMapOf("date" to iso, "type" to type, "mode" to mode, "category" to "Contra (Transfer)", "amount" to j(amt),
                "note" to fin, "contraRef" to ref, "isManual" to true, "id" to id))
        }
    }
}
