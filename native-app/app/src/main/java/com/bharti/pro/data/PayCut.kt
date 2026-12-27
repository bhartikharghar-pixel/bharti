package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant

/**
 * v172: Vyapari ko paisa dete / lete waqt hi bhav kata (website merchants.html payMerchant "Isi waqt bhav kaato", dono saath badlo).
 * Record ratecut.html "Paisa → Sona" jaisa: purchases (Rate Cut (Settlement), cutMode cash_to_gold, metal, payId) + rate_cuts (payId),
 * payment par bhavCut {purchaseId, rateCutId, fine, amount, rate, pureRate, basis, metal, s}.
 * s = 1: paisa diya (OUT), ab vyapari aapko itna sona dega. s = -1: paisa liya (IN), ab aapko itna sona dena hai.
 * Khaate me paise ka baaki wahi rehta hai, sona / chaandi badalta hai. Payment delete = bhav kata bhi ulta (undo).
 */
object PayCut {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)

    class Cut(val rate: Double, val basis995: Boolean)
    class Calc(val amt: Double, val rate: Double, val basis: String, val pure: Double, val fine: Double, val at995: Double)

    /** payCutCalc: 99.5 ka bhav ÷ 0.995 = pure bhav, fine = paisa ÷ pure bhav (chaandi hamesha pure) */
    fun calc(amtIn: Double, rate: Double, basis995: Boolean, silver: Boolean): Calc {
        val amt = Math.round(amtIn).toDouble()
        val b995 = basis995 && !silver
        val pure = if (rate > 0) (if (b995) rate / 0.995 else rate) else 0.0
        val fine = if (pure > 0) jsFixed(amt / pure, 3) else 0.0
        return Calc(amt, rate, if (b995) "99.5" else "pure", pure, fine, if (b995 && rate > 0) amt / rate else 0.0)
    }

    /** payCutAutoRate: sona rate24k / 10 (99.5 par × 0.995), chaandi rateSilver / 1000 */
    fun autoRate(silver: Boolean, basis995: Boolean, rates: Map<String, Any?>): String {
        if (silver) { val g = anyNum(rates["rateSilver"]) / 1000; return if (g > 0) js(Math.round(g * 100) / 100.0) else "" }
        val g = anyNum(rates["rate24k"]) / 10
        return if (g > 0) Math.round(if (basis995) g * 0.995 else g).toString() else ""
    }

    fun js(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    /** Sona / Chaandi hisaab (SettleSheet): payment + bhav kata ek hi pakka save */
    suspend fun settle(m: Doc, x: SettleWriter.In, rl: OfficeWriter.DayLock?, cl: Writer.Lock?, cut: Cut?) = pakka {
        val pid = SettleWriter.save(m, x, rl, cl)
        if (cut != null) apply(m.str("_docId").ifEmpty { m.str("id") }, m.str("id"), x.metal, x.dir, x.amt, cut, pid)
    }

    /** Paisa Diya / Mila (MoneySheet, Vyapari se / ko): payment + bhav kata ek hi pakka save */
    suspend fun vyapari(m: Doc, dirIn: Boolean, amount: Double, cash: Boolean, note: String, lock: Writer.Lock?, metal: String, cut: Cut?) = pakka {
        val pid = Writer.vyapari(m.str("id"), m.str("name"), dirIn, amount, cash, note, lock)
        if (cut != null) apply(m.str("_docId").ifEmpty { m.str("id") }, m.str("id"), metal, if (dirIn) "IN" else "OUT", amount, cut, pid)
    }

    private suspend fun merchRef(key: String, id: String) = db.collection("merchants").document(key).let { r -> if (r.bGet().exists()) r else null }
        ?: db.collection("merchants").whereEqualTo("id", id).bGet().documents.firstOrNull()?.reference
        ?: throw IllegalStateException("Vyapari ka khaata nahi mila, entry save nahi hui")

    private suspend fun apply(key: String, mId: String, metal: String, dir: String, amtIn: Double, cut: Cut, payId: String) {
        val silver = metal == "Silver"
        val c = calc(amtIn, cut.rate, cut.basis995, silver)
        if (c.amt <= 0 || c.rate <= 0 || c.fine <= 0) throw IllegalStateException("Bhav kaatne ke liye paisa aur bhav dono daalo")
        val s = if (dir == "OUT") 1 else -1
        val payRef = db.collection("merchant_payments").document(payId)
        val pay = payRef.bGet().data ?: throw IllegalStateException("Payment nahi mila")
        val base = try { Instant.parse(pay.str("date")) } catch (_: Exception) { Instant.now() }
        val cutDate = base.plusSeconds(1).toString() // payment ke turant baad (khaate me pehle paisa, phir bhav kata)
        val purity = if (silver) "Silver 999" else "24K"
        val sfx = " [${if (c.basis == "99.5") "99.5" else "Pure"} @ ₹${js(c.rate)}]"
        var pno = 0L
        db.collection("purchases").bGet().documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > pno) pno = n }
        val purId = newId()
        db.collection("purchases").document(purId).bSet(linkedMapOf(
            "merchantId" to mId, "date" to cutDate, "type" to "Rate Cut (Settlement)", "cutMode" to "cash_to_gold", "metal" to metal,
            "category" to "Rate Cut Amount→${if (silver) "Silver" else "Gold"} ($purity)$sfx · Payment ke saath",
            "totalFineWeight" to j(-s * c.fine), "dueAmount" to j(s * c.amt), "paidAmount" to 0L, "totalAmount" to j(s * c.amt),
            "itemDetails" to emptyList<Any>(), "payId" to payId, "purchaseNo" to pno + 1, "id" to purId))
        val rcId = newId()
        val pureR = jsFixed(c.pure, 2)
        db.collection("rate_cuts").document(rcId).bSet(linkedMapOf(
            "merchantId" to mId, "metal" to metal, "weight" to j(s * c.fine), "purity" to purity,
            "rate" to j(pureR), "enteredRate" to j(c.rate), "rateBasis" to c.basis,
            "amount" to j(s * c.amt), "date" to cutDate, "status" to "active", "cutMode" to "cash_to_gold", "payId" to payId, "id" to rcId))
        payRef.bSet(mapOf("bhavCut" to linkedMapOf("purchaseId" to purId, "rateCutId" to rcId, "fine" to j(c.fine), "amount" to j(c.amt),
            "rate" to j(c.rate), "pureRate" to j(pureR), "basis" to c.basis, "metal" to metal, "s" to s.toLong())), SetOptions.merge())
        val mr = merchRef(key, mId)
        val md = mr.bGet().data ?: throw IllegalStateException("Vyapari ka khaata nahi mila, entry save nahi hui")
        var bal = pf(md["balance"]) + s * c.amt
        if (Math.abs(bal) < 0.5) bal = 0.0
        val mk = if (silver) "silverBalance" else "goldBalance"
        var nm = pf(md[mk]) - s * c.fine
        if (Math.abs(nm) < 0.001) nm = 0.0
        val upd = linkedMapOf<String, Any?>("balance" to j(bal), mk to j(jsFixed(nm, 3)))
        if (md.containsKey("cashBalance")) upd["cashBalance"] = j(bal)
        mr.bSet(upd, SetOptions.merge())
    }

    /** Khaate se payment delete (KhataDelete): uske saath kata bhav bhi ulta (merchants.html khDelConfirm jaisa) */
    suspend fun undo(p: Map<String, Any?>) {
        val bc = p["bhavCut"] as? Map<*, *> ?: return
        val s = pf(bc["s"]); if (s == 0.0) return
        val mId = p.str("merchantId")
        val mr = merchRef(mId, mId)
        mr.bGet().data?.let { m ->
            val bal = pf(m["balance"]) - s * pf(bc["amount"])
            val mk = if (bc["metal"] == "Silver") "silverBalance" else "goldBalance"
            val upd = linkedMapOf<String, Any?>("balance" to j(bal), mk to j(jsFixed(pf(m[mk]) + s * pf(bc["fine"]), 3)))
            if (m.containsKey("cashBalance")) upd["cashBalance"] = j(bal)
            mr.bSet(upd, SetOptions.merge())
        }
        bc["purchaseId"]?.toString()?.takeIf { it.isNotEmpty() }?.let { db.collection("purchases").document(it).bDelete() }
        bc["rateCutId"]?.toString()?.takeIf { it.isNotEmpty() }?.let { db.collection("rate_cuts").document(it).bDelete() }
    }
}
