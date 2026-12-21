package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions

/** jangad.html closeItem hubahu: ek item wapas / rakh liya, sab band to jangad band, inventory ka onJangad saaf */
object JangadWriter {
    private val db get() = Repo.db

    fun isSilv(i: Doc): Boolean {
        val m = i["metal"]; if (m != null && m != "" && m != false) return m.toString().lowercase() == "silver"
        return Regex("SIL|CHANDI|92\\.5|99\\.9", RegexOption.IGNORE_CASE).containsMatchIn(i.str("purity")) || i.str("barcode").uppercase().startsWith("SIL")
    }

    fun wtTxt(items: List<Doc>): String {
        var g = 0.0; var s = 0.0
        items.forEach { val w = QuickDay.pf(it["wt"]); if (isSilv(it)) s += w else g += w }
        val p = mutableListOf<String>()
        if (g > 0 || s == 0.0) p += "Sona ${f3(g)} g"
        if (s > 0) p += "Chaandi ${f3(s)} g"
        return p.joinToString(" + ")
    }
    fun f3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)

    /** how = "returned" | "kept"; d = YYYY-MM-DD */
    @Suppress("UNCHECKED_CAST")
    suspend fun closeItem(docId: String, k: Int, how: String, d: String) = pakka { closeItem0(docId, k, how, d) } // v116
    private suspend fun closeItem0(docId: String, k: Int, how: String, d: String) {
        val ref = db.collection("jangads").document(docId)
        val j = ref.bGet().data ?: throw IllegalStateException("Jangad nahi mila")
        if (d < j.str("date")) throw IllegalStateException("Jangad ki tareekh se pehle ki tareekh nahi ho sakti")
        val items = ((j["items"] as? List<*>) ?: emptyList<Any>()).map { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } ?: LinkedHashMap() }
        val it = items.getOrNull(k) ?: throw IllegalStateException("Item nahi mila")
        if (it["status"] != "out") throw IllegalStateException("Ye item pehle hi band ho chuka hai")
        it["status"] = how; it["closedDate"] = d
        val upd = linkedMapOf<String, Any?>("items" to items)
        if (items.all { x -> x["status"] != "out" }) { upd["status"] = "closed"; upd["closedDate"] = d }
        ref.bSet(upd, SetOptions.merge())
        val isL = j["dir"] == "liya"
        val inv = it["invId"]
        if (!isL && inv != null && inv.toString().isNotEmpty()) {
            val ir = db.collection("inventory").document(inv.toString())
            val snap = ir.bGet()
            val on = snap.data?.get("onJangad")
            if (snap.exists() && on != null && on != false && on != "" && on != 0L) ir.bSet(mapOf("onJangad" to null), SetOptions.merge())
        }
    }

    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }

    /** Stock item → jangad row (pickInv) */
    fun rowFromInv(i: Doc): LinkedHashMap<String, Any?> = linkedMapOf(
        "invId" to i["id"], "barcode" to i.str("barcode"), "name" to (i.str("category").ifEmpty { i.str("name") }.ifEmpty { "Item" }),
        "purity" to i.str("purity"), "wt" to OrderWriter.jsNum(if (truthy(i["netWt"])) QuickDay.pf(i["netWt"]) else QuickDay.pf(i["grossWt"])),
        "grossWt" to OrderWriter.jsNum(QuickDay.pf(i["grossWt"])), "huid" to i.str("huid"), "pcs" to 1L, "metal" to if (isSilv(i)) "Silver" else "Gold")

    /** Haath se row (addLiyaRow) */
    fun manualRow(name: String, wt: Double, pcs: Int, purity: String, metal: String): LinkedHashMap<String, Any?> =
        linkedMapOf("name" to name, "wt" to OrderWriter.jsNum(wt), "pcs" to pcs.toLong(), "purity" to purity, "metal" to metal)

    /** saveNew hubahu. Lautata hai jangad no. */
    suspend fun saveNew(dir: String, party: String, mobile: String, date: String, note: String, rows: List<LinkedHashMap<String, Any?>>, allJ: List<Doc>, merchants: List<Doc>, lock: OfficeWriter.DayLock?): String = pakka { saveNew0(dir, party, mobile, date, note, rows, allJ, merchants, lock) } // v116
    private suspend fun saveNew0(dir: String, party: String, mobile: String, date: String, note: String, rows: List<LinkedHashMap<String, Any?>>, allJ: List<Doc>, merchants: List<Doc>, lock: OfficeWriter.DayLock?): String {
        if (party.isBlank()) throw IllegalStateException("Party ka naam bharein")
        if (rows.isEmpty()) throw IllegalStateException("Kam se kam ek maal jodein")
        val prefix = if (dir == "liya") "JNL-" else "JNG-"
        val n = allJ.count { it.str("dir") == dir } + 1
        val m = merchants.firstOrNull { it.str("name").trim().lowercase() == party.trim().lowercase() }
        val no = prefix + n.toString().padStart(3, '0')
        val id = newId()
        val rec = linkedMapOf<String, Any?>("dir" to dir, "no" to no, "party" to party.trim(), "merchantId" to m?.get("id"),
            "mobile" to (mobile.trim().ifEmpty { m?.str("mobile") ?: "" }), "date" to (lock?.target?.toString() ?: date), "note" to note.trim(),
            "status" to "open", "createdAt" to java.time.Instant.now().toString(),
            "items" to rows.map { r -> LinkedHashMap(r).also { it["status"] = "out"; it["closedDate"] = null } }, "id" to id)
        db.collection("jangads").document(id).bSet(rec)
        if (dir == "diya") for (r in rows) {
            val inv = r["invId"]?.toString() ?: continue
            val ir = db.collection("inventory").document(inv)
            if (ir.bGet().exists()) ir.bSet(mapOf("onJangad" to linkedMapOf("id" to id, "no" to no, "party" to party.trim(), "date" to date)), SetOptions.merge())
        }
        return no
    }

    // ================= Unhone rakh liya: vyapari ke khaate me (saveSell hubahu) =================
    /** purPct */
    fun purPct(p: String, silver: Boolean): Double {
        val t = p.uppercase(); val n = Regex("^\\d*\\.?\\d+").find(t.replace(Regex("[^\\d.]"), ""))?.value?.toDoubleOrNull() ?: Double.NaN
        if (Regex("\\dK").containsMatchIn(t) && n > 0 && n <= 24) return if (n >= 24) 99.9 else if (n == 22.0) 91.6 else jsFixed(n / 24 * 100, 2)
        if (n > 0 && n <= 100) return n
        return if (silver) 92.5 else 91.6
    }

    class Sell(val merchant: Doc, val day: String, val touch: Double, val bhav: Boolean, val rate: Double, val amount: Double, val cash: Double, val upi: Double)

    @Suppress("UNCHECKED_CAST")
    suspend fun sell(j: Doc, k: Int, x: Sell, rec: OfficeWriter.DayLock?, cashL: Writer.Lock?) = pakka { sell0(j, k, x, rec, cashL) } // v116
    private suspend fun sell0(j: Doc, k: Int, x: Sell, rec: OfficeWriter.DayLock?, cashL: Writer.Lock?) {
        if (db.collection("jangads").document(j.str("_docId").ifEmpty { j.str("id") }).bGet().data?.list("items")?.getOrNull(k)?.str("status") != "out") throw IllegalStateException("Ye item pehle hi band ho chuka hai")
        val it0 = j.list("items").getOrNull(k) ?: throw IllegalStateException("Item nahi mila")
        if (it0.str("status") != "out") throw IllegalStateException("Ye item pehle hi band ho chuka hai")
        val silver = isSilv(it0)
        val wt = QuickDay.pf(it0["wt"]); val fine = jsFixed(wt * x.touch / 100, 3)
        val amount = Math.round(x.amount).toDouble(); val cash = Math.round(x.cash).toDouble(); val upi = Math.round(x.upi).toDouble()
        if (!(x.touch > 0 && x.touch <= 100.5)) throw IllegalStateException("Touch % sahi daalo (jaise 92)")
        if (fine <= 0) throw IllegalStateException("Fine wazan 0 hai")
        if (x.bhav && amount <= 0) throw IllegalStateException("Bhav aur kul rakam daalo")
        if (x.day < j.str("date")) throw IllegalStateException("Jangad ki tareekh se pehle ki tareekh nahi ho sakti")
        val m0 = x.merchant
        val now = java.time.LocalDateTime.now()
        val base = if (x.day == java.time.LocalDate.now().toString()) java.time.Instant.now()
            else java.time.LocalDate.parse(x.day).atTime(now.hour, now.minute, now.second).atZone(java.time.ZoneId.systemDefault()).toInstant()
        val lk = rec?.target?.atTime(0, 5)?.atZone(java.time.ZoneId.systemDefault())?.toInstant()?.toString()
        fun later(sec: Long) = base.plusSeconds(sec).toString()
        val metal = if (silver) "Silver" else "Gold"
        val mTag = "ID #${if (truthy(m0["merchantNo"])) "V-" + m0.str("merchantNo") else m0.str("id")}"
        val jNote = "Jangad ${j.str("no")}: ${it0.str("name")}${if (it0.str("barcode").isNotEmpty()) " " + it0.str("barcode") else ""}"
        val refs = linkedMapOf<String, Any?>()
        val mr = db.collection("merchants").document(m0.str("_docId").ifEmpty { m0.str("id") })
        val m = mr.bGet().data ?: m0
        var bal = QuickDay.pf(m["balance"]); var gBal = QuickDay.pf(m["goldBalance"]); var sBal = QuickDay.pf(m["silverBalance"])
        val outId = newId()
        db.collection("merchant_payments").document(outId).bSet(linkedMapOf("merchantId" to m0["id"], "merchantName" to m0.str("name"), "purchaseId" to "", "amount" to 0L, "cash" to 0L,
            "gold" to OrderWriter.jsNum(fine), "metal" to metal, "goldType" to "unfixed", "rate" to 0L, "paymentType" to "OUT", "inventoryId" to it0["invId"], "inventoryBarcode" to it0["barcode"]?.takeIf { truthy(it) },
            "purity" to "${RepairFlow.js(x.touch)}%", "purityPercent" to OrderWriter.jsNum(x.touch), "wasPending" to false, "originalGrossWt" to OrderWriter.jsNum(wt),
            "date" to (lk ?: base.toString()), "mode" to "Jangad", "note" to jNote, "jangadId" to j["id"], "jangadNo" to j["no"], "id" to outId))
        refs["out"] = outId
        if (silver) sBal -= fine else gBal -= fine
        if (x.bhav) {
            var pno = 0L
            db.collection("purchases").bGet().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > pno) pno = n }
            val pid = newId()
            db.collection("purchases").document(pid).bSet(linkedMapOf("merchantId" to m0["id"], "date" to (lk ?: later(1)), "type" to "Rate Cut (Settlement)", "metal" to metal,
                "category" to "Rate Cut (${if (silver) "Silver 999" else "24K"}) · $jNote", "totalFineWeight" to OrderWriter.jsNum(fine), "dueAmount" to OrderWriter.jsNum(-amount),
                "paidAmount" to 0L, "totalAmount" to OrderWriter.jsNum(-amount), "itemDetails" to emptyList<Any>(), "jangadId" to j["id"], "purchaseNo" to pno + 1, "id" to pid))
            refs["rcPurchase"] = pid
            val rid = newId()
            db.collection("rate_cuts").document(rid).bSet(linkedMapOf("merchantId" to m0["id"], "weight" to OrderWriter.jsNum(-fine), "purity" to if (silver) "Silver 999" else "24K",
                "rate" to OrderWriter.jsNum(if (fine > 0) jsFixed(amount / fine, 2) else x.rate), "enteredRate" to OrderWriter.jsNum(x.rate), "rateBasis" to "pure",
                "amount" to OrderWriter.jsNum(-amount), "date" to (lk ?: later(1)), "status" to "active", "note" to jNote, "jangadId" to j["id"], "id" to rid))
            refs["rc"] = rid
            if (silver) sBal += fine else gBal += fine
            bal -= amount
        }
        val parts = listOf("Cash" to cash, "UPI" to upi).filter { it.second > 0 }
        val splitId = if (parts.size > 1) "sp" + System.currentTimeMillis() else null
        val inn = mutableListOf<Map<String, Any?>>()
        val cfLk = cashL?.target?.atTime(0, 5)?.atZone(java.time.ZoneId.systemDefault())?.toInstant()?.toString()
        for ((pm, a) in parts) {
            val pid = newId()
            val mp = linkedMapOf<String, Any?>("merchantId" to m0["id"], "merchantName" to m0.str("name"), "purchaseId" to "", "amount" to OrderWriter.jsNum(a), "cash" to OrderWriter.jsNum(a), "gold" to 0L,
                "metal" to metal, "goldType" to "unfixed", "rate" to 0L, "paymentType" to "IN", "inventoryId" to null, "inventoryBarcode" to null, "purity" to "", "purityPercent" to 0L,
                "wasPending" to false, "originalGrossWt" to 0L, "date" to (lk ?: later(2)), "mode" to pm, "note" to jNote, "jangadId" to j["id"])
            if (splitId != null) mp["splitId"] = splitId
            mp["id"] = pid
            db.collection("merchant_payments").document(pid).bSet(mp)
            val cid = newId()
            val cf = linkedMapOf<String, Any?>("date" to (cfLk ?: later(2)), "type" to "IN", "mode" to pm, "merchantId" to m0["id"], "merchantName" to m0.str("name"), "partyName" to m0.str("name"),
                "category" to "Merchant Settlement", "amount" to OrderWriter.jsNum(a), "refId" to pid, "note" to "Ledger Settlement - ${m0.str("name")} ($mTag) · $jNote")
            if (splitId != null) cf["splitId"] = splitId
            cf["id"] = cid
            db.collection("cashflow").document(cid).bSet(cf)
            inn += linkedMapOf("mp" to pid, "cf" to cid)
            bal += a
        }
        refs["inn"] = inn
        mr.bSet(mapOf("balance" to OrderWriter.jsNum(if (Math.abs(bal) < 0.5) 0.0 else bal), "goldBalance" to OrderWriter.jsNum(if (Math.abs(gBal) < 0.0005) 0.0 else jsFixed(gBal, 3)),
            "silverBalance" to OrderWriter.jsNum(if (Math.abs(sBal) < 0.0005) 0.0 else jsFixed(sBal, 3))), SetOptions.merge())
        if (truthy(it0["invId"])) {
            val ir = db.collection("inventory").document(it0.str("invId"))
            ir.bGet().data?.let { inv ->
                val u = linkedMapOf<String, Any?>("onJangad" to null)
                if (inv["status"] == "stock") { u["status"] = "sold"; u["soldDate"] = base.toString(); u["note"] = "Transferred to Merchant ($mTag) · Jangad ${j.str("no")}" }
                ir.bSet(u, SetOptions.merge())
            }
        }
        val items = j.list("items").map { LinkedHashMap(it) }
        val sale = linkedMapOf<String, Any?>("merchantId" to m0["id"], "merchantName" to m0.str("name"), "mode" to if (x.bhav) "bhav" else "fine", "touch" to OrderWriter.jsNum(x.touch),
            "fine" to OrderWriter.jsNum(fine), "rate" to OrderWriter.jsNum(if (x.bhav) x.rate else 0.0), "amount" to OrderWriter.jsNum(if (x.bhav) amount else 0.0),
            "cash" to OrderWriter.jsNum(cash), "upi" to OrderWriter.jsNum(upi), "date" to x.day, "refs" to refs)
        items[k]["status"] = "kept"; items[k]["closedDate"] = x.day; items[k]["sale"] = sale
        val upd = linkedMapOf<String, Any?>("items" to items)
        if (items.all { it["status"] != "out" }) { upd["status"] = "closed"; upd["closedDate"] = x.day }
        db.collection("jangads").document(j.str("_docId").ifEmpty { j.str("id") }).bSet(upd, SetOptions.merge())
    }
}
