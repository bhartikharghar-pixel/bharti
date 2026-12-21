package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Rate Cut, HUID aur Settings ka likhna — website ke hisaab hubahu:
 *  - ratecut.html saveRateCut / saveCashToGoldCut
 *  - huid-box.js save (sirf HUID; photo website se)
 *  - settings.html saveRates / saveDefaults / changeSecurityPin / smToggle + db.js bjCatalogPushInfo
 *  - db.js addItem: id = Date.now(), purchases ko purchaseNo (max + 1), day-lock (non-cashflow = sirf locked din)
 */
object OfficeWriter {
    private val db get() = Repo.db

    private var lastId = 0L
    @Synchronized private fun newId(): String {
        var n = System.currentTimeMillis()
        if (n <= lastId) n = lastId + 1
        lastId = n
        return n.toString()
    }

    // ---------------- Day-lock (db.js _applyDayLockGuard, cashflow ke alawa) ----------------
    data class DayLock(val why: String, val target: LocalDate)

    private suspend fun lockedDays(): List<String> = try {
        val d = db.collection("settings").document("cash_milan_history").bGet()
        @Suppress("UNCHECKED_CAST")
        val h = (d.get("value") as? Map<String, Any?>) ?: emptyMap()
        h.filter { (_, v) -> (v as? Map<*, *>)?.get("isLocked") == true }.keys.sorted()
    } catch (_: Exception) { // v116: net atke to phone me pehle se aayi lock list, khaali maan kar locked din me entry nahi
        ((Repo.setting("cash_milan_history").value as? Map<*, *>) ?: emptyMap<Any, Any>()).filter { (_, v) -> (v as? Map<*, *>)?.get("isLocked") == true }.keys.map { it.toString() }.sorted()
    }

    /** Purchase / rate cut jaise record: sirf tab rukta hai jab AAJ ka din khud lock ho */
    suspend fun recordLock(day: LocalDate = LocalDate.now()): DayLock? {
        val locked = lockedDays()
        val k = day.toString()
        if (!locked.contains(k)) return null
        val last = locked.last()
        var t = LocalDate.parse(if (last > k) last else k).plusDays(1)
        while (locked.contains(t.toString())) t = t.plusDays(1)
        val f = k.split("-").let { "${it[2]}/${it[1]}/${it[0]}" }
        return DayLock("🔒 $f ka din LOCK ho chuka hai (Day-End Cash Milan ho gaya).", t)
    }

    private fun dateIso(lock: DayLock?): String =
        if (lock == null) Instant.now().toString() else lock.target.atTime(0, 5).atZone(ZoneId.systemDefault()).toInstant().toString()

    private suspend fun nextPurchaseNo(): Long {
        val snap = db.collection("purchases").bGet()
        var mx = 0L
        snap.documents.forEach { d -> val n = anyNum(d.get("purchaseNo")).toLong(); if (n > mx) mx = n }
        return mx + 1
    }

    private fun num(v: Double): Any = if (v % 1.0 == 0.0 && abs(v) < 1e15) v.toLong() else v
    private fun r3(v: Double) = Math.round(v * 1000.0) / 1000.0
    private fun r2(v: Double) = Math.round(v * 100.0) / 100.0

    // ---------------- RATE CUT ----------------
    /**
     * Sona -> Paisa (gold mode). wt = kitna gram kaatna, entered = daala hua bhav/g, basis995 = 99.5 par bhav.
     * Merchant: goldBalance -= wt*mult, balance += totalAmt*mult  (mult = goldBalance >= 0 ? 1 : -1)
     */
    suspend fun rateCutGold(mId: String, wt: Double, entered: Double, basis995: Boolean, purity: String, lock: DayLock?): Long = pakka { rateCutGold0(mId, wt, entered, basis995, purity, lock) } // v116
    private suspend fun rateCutGold0(mId: String, wt: Double, entered: Double, basis995: Boolean, purity: String, lock: DayLock?): Long {
        val ref = db.collection("merchants").document(mId)
        val m = ref.bGet()
        if (!m.exists()) throw IllegalStateException("Vyapari nahi mila")
        val mIdVal: Any = m.get("id") ?: mId // website jaisa: vyapari ka apna id jaisa hai waisa
        val curGold = anyNum(m.get("goldBalance"))
        if (wt > r3(abs(curGold))) throw IllegalStateException("Khaate me sirf ${String.format(java.util.Locale.US, "%.3f", abs(curGold))} g kaatne layak sona hai")
        val pure = RateCutCalc.pureRate(entered, basis995)
        val locked = r2(pure)
        val total = (wt * pure).roundToLong().toDouble()
        val mult = if (curGold >= 0) 1 else -1
        var newGold = curGold - wt * mult
        if (abs(newGold) < 0.001) newGold = 0.0
        val newBal = anyNum(m.get("balance")) + total * mult
        ref.bSet(mapOf("goldBalance" to num(newGold), "balance" to num(newBal)), SetOptions.merge())

        val now = dateIso(lock)
        val suffix = if (basis995) " [99.5 @ ₹${fmtJs(entered)}]" else ""
        val pId = newId()
        db.collection("purchases").document(pId).bSet(hashMapOf(
            "id" to pId, "purchaseNo" to nextPurchaseNo(), "merchantId" to mIdVal, "date" to now,
            "type" to "Rate Cut (Settlement)", "category" to "Rate Cut ($purity)$suffix",
            "totalFineWeight" to num(-(wt * mult)), "dueAmount" to num(total * mult), "paidAmount" to 0L,
            "totalAmount" to num(total * mult), "itemDetails" to emptyList<Any>(),
        ))
        val cId = newId()
        db.collection("rate_cuts").document(cId).bSet(hashMapOf(
            "id" to cId, "merchantId" to mIdVal, "weight" to num(wt * mult), "purity" to purity,
            "rate" to num(locked), "enteredRate" to num(entered), "rateBasis" to if (basis995) "99.5" else "pure",
            "amount" to num(total * mult), "date" to now, "status" to "active",
        ))
        return total.toLong()
    }

    /** Paisa -> Sona (cash mode). amt rupaye ka bhav kata, utna fine (99.9) sona khaate me */
    suspend fun rateCutCash(mId: String, amtIn: Double, entered: Double, basis995: Boolean, purity: String, lock: DayLock?): Double = pakka { rateCutCash0(mId, amtIn, entered, basis995, purity, lock) } // v116
    private suspend fun rateCutCash0(mId: String, amtIn: Double, entered: Double, basis995: Boolean, purity: String, lock: DayLock?): Double {
        val ref = db.collection("merchants").document(mId)
        val m = ref.bGet()
        if (!m.exists()) throw IllegalStateException("Vyapari nahi mila")
        val mIdVal: Any = m.get("id") ?: mId // website jaisa: vyapari ka apna id jaisa hai waisa
        val amt = amtIn.roundToLong().toDouble()
        val pure = RateCutCalc.pureRate(entered, basis995)
        val locked = r2(pure)
        val fine = r3(amt / pure)
        val cashBal = anyNum(m.get("balance"))
        if (amt > abs(cashBal).roundToLong()) throw IllegalStateException("Is vyapari ka paise ka balance sirf ${Fmt.rs(abs(cashBal))} hai")
        val s = if (cashBal < 0) 1 else -1
        var newGold = anyNum(m.get("goldBalance")) - s * fine
        if (abs(newGold) < 0.001) newGold = 0.0
        var newCash = cashBal + s * amt
        if (abs(newCash) < 0.5) newCash = 0.0
        ref.bSet(mapOf("goldBalance" to num(r3(newGold)), "balance" to num(newCash)), SetOptions.merge())

        val now = dateIso(lock)
        val suffix = if (basis995) " [99.5 @ ₹${fmtJs(entered)}]" else ""
        val pId = newId()
        db.collection("purchases").document(pId).bSet(hashMapOf(
            "id" to pId, "purchaseNo" to nextPurchaseNo(), "merchantId" to mIdVal, "date" to now,
            "type" to "Rate Cut (Settlement)", "cutMode" to "cash_to_gold", "category" to "Rate Cut Amount→Gold ($purity)$suffix",
            "totalFineWeight" to num(-s * fine), "dueAmount" to num(s * amt), "paidAmount" to 0L, "totalAmount" to num(s * amt),
            "itemDetails" to emptyList<Any>(),
        ))
        val cId = newId()
        db.collection("rate_cuts").document(cId).bSet(hashMapOf(
            "id" to cId, "merchantId" to mIdVal, "weight" to num(s * fine), "purity" to purity,
            "rate" to num(locked), "enteredRate" to num(entered), "rateBasis" to if (basis995) "99.5" else "pure",
            "amount" to num(s * amt), "date" to now, "status" to "active", "cutMode" to "cash_to_gold",
        ))
        return fine
    }

    private fun fmtJs(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    // ---------------- HUID ----------------
    private suspend fun myName(): String {
        if (!Repo.isSalesman) return "Malik"
        val me = (Repo.user.value ?: "").lowercase()
        return try {
            val d = db.collection("settings").document("salesmen").bGet()
            @Suppress("UNCHECKED_CAST")
            ((d.get("value") as? List<Map<String, Any?>>) ?: emptyList()).firstOrNull { (it["email"] as? String)?.lowercase() == me }
                ?.get("name")?.toString()?.ifBlank { null } ?: "Salesman"
        } catch (_: Exception) { "Salesman" }
    }

    /** Sirf inventory ka huid (+ huidBy, huidAt, huidOld) badalta hai. Salesman sirf khaali HUID bhar sakta hai. */
    suspend fun saveHuid(docId: String, raw: String): String {
        val v = raw.uppercase().trim()
        if (!Regex("^[A-Z0-9]{6}$").matches(v)) throw IllegalStateException("HUID 6 akshar/ank ka hota hai (jaise A1B2C3)")
        val ref = db.collection("inventory").document(docId)
        val snap = ref.bGet()
        if (!snap.exists()) throw IllegalStateException("Ye item stock me nahi mila")
        val fresh: Doc = HashMap<String, Any?>(snap.data ?: emptyMap()).also { if (it["id"] == null) it["id"] = docId }
        val owner = !Repo.isSalesman
        if (fresh.str("huid").uppercase() == v) throw IllegalStateException("Yahi HUID pehle se bhara hai")
        if (!owner && Huid.hasHuid(fresh)) throw IllegalStateException("Ye item kisi ne abhi bhar diya hai. Badalna ho to malik se kaho.")
        val myBc = Huid.cleanBc(fresh.str("barcode")).uppercase()
        for (hv in listOf(v, v.lowercase()).distinct()) {
            val q = db.collection("inventory").whereEqualTo("huid", hv).bGet()
            val dup = q.documents.mapNotNull { it.data }.firstOrNull {
                it.str("id") != fresh.str("id") && it.str("huid").trim().uppercase() == v && Huid.cleanBc(it.str("barcode")).uppercase() != myBc
            }
            if (dup != null) throw IllegalStateException("Ye HUID pehle se tag ${Huid.cleanBc(dup.str("barcode"))} par laga hai (${if (dup.str("status") == "sold") "bik chuka" else "stock"}). Dobara check karo.")
        }
        val patch = hashMapOf<String, Any?>("huid" to v, "huidBy" to myName(), "huidAt" to Instant.now().toString())
        if (Huid.hasHuid(fresh)) patch["huidOld"] = fresh["huid"]
        ref.bSet(patch, SetOptions.merge())
        return v
    }

    // ---------------- SETTINGS ----------------
    private suspend fun setting(key: String): Any? = try {
        db.collection("settings").document(key).bGet().get("value")
    } catch (_: Exception) { null }

    private suspend fun putSetting(key: String, value: Any?, withId: Boolean = false) {
        val data = hashMapOf<String, Any?>("key" to key, "value" to value)
        if (withId) data["id"] = key
        db.collection("settings").document(key).bSet(data, SetOptions.merge())
    }

    /** saveRates: purana object padh kar usme jodo (autoSkipFeed jaise field na mite). Website input ki tarah text me. */
    @Suppress("UNCHECKED_CAST")
    suspend fun saveRates(r24: String, r22: String, r18: String, rSil: String, rSil925: String, gold: List<Map<String, Any?>>, silver: List<Map<String, Any?>>) {
        val old = (setting("gold_rates") as? Map<String, Any?>) ?: emptyMap()
        val v = HashMap<String, Any?>(old)
        v["rate24k"] = r24; v["rate22k"] = r22; v["rate18k"] = r18; v["rateSilver"] = rSil; v["rateSilver925"] = rSil925
        v["customPurities"] = gold; v["customSilverPurities"] = silver
        v["updatedAt"] = Instant.now().toString()
        putSetting("gold_rates", v)
        try { pushCatalogInfo() } catch (_: Exception) {}
    }

    suspend fun saveDefaults(gst: String, makingPct: String) = putSetting("billing_defaults", mapOf("gst" to gst, "makingPct" to makingPct))

    /** db.js bjCatalogPushInfo: grahak ke shopping page par naya bhav */
    @Suppress("UNCHECKED_CAST")
    suspend fun pushCatalogInfo() {
        if (Repo.isSalesman) return
        val r = (setting("gold_rates") as? Map<String, Any?>) ?: emptyMap()
        val s = (setting("shop_catalog") as? Map<String, Any?>) ?: emptyMap()
        val f = { x: Any? -> anyNum(x) }
        val r24 = f(r["rate24k"]); val rs = f(r["rateSilver"])
        fun fx(v: Double, d: Int) = Math.round(v * Math.pow(10.0, d.toDouble())) / Math.pow(10.0, d.toDouble())
        val info = hashMapOf<String, Any?>(
            "shopName" to (s["shopName"]?.toString()?.ifEmpty { null } ?: "Bharti Jewellers"),
            "city" to (s["city"]?.toString()?.ifEmpty { null } ?: "Kharghar"),
            "whatsapp" to (s["whatsapp"]?.toString() ?: "").filter { it.isDigit() },
            "makingPct" to (if (s["makingPct"] == null || s["makingPct"] == "") 10L else num(f(s["makingPct"]))),
            "gstPct" to 3L,
            "rates" to mapOf(
                "g24" to fx(r24 / 10, 2), "g22" to fx((f(r["rate22k"]).takeIf { it != 0.0 } ?: r24 * 0.9166) / 10, 2),
                "g18" to fx((f(r["rate18k"]).takeIf { it != 0.0 } ?: r24 * 0.75) / 10, 2),
                "s999" to fx(rs / 1000, 3), "s925" to fx((f(r["rateSilver925"]).takeIf { it != 0.0 } ?: rs * 0.925) / 1000, 3),
            ),
            "ratesAt" to (r["updatedAt"]?.toString() ?: ""), "updatedAt" to Instant.now().toString(),
        )
        db.collection("shop_public").document("info").bSet(info)
    }

    fun pinHash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("bharti-pin:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

    @Suppress("UNCHECKED_CAST")
    suspend fun changePin(old: String, n1: String, n2: String) {
        if (!Regex("^\\d{4,8}$").matches(n1)) throw IllegalStateException("Naya PIN 4 se 8 ank ka hona chahiye (sirf number).")
        if (n1 != n2) throw IllegalStateException("Naya PIN dono jagah ek jaisa nahi hai.")
        if (n1 == "1234") throw IllegalStateException("1234 sabko pata hai, koi aur PIN rakhein.")
        val cur = setting("security_pin") as? Map<String, Any?>
        val hash = cur?.get("hash")?.toString()
        val ok = if (!hash.isNullOrEmpty()) pinHash(old) == hash else old == "1234"
        if (!ok) throw IllegalStateException("Purana PIN galat hai.")
        putSetting("security_pin", mapOf("hash" to pinHash(n1), "changedAt" to Instant.now().toString()), withId = true)
    }

    /** smToggle: salesman chalu / band */
    @Suppress("UNCHECKED_CAST")
    suspend fun toggleSalesman(email: String): Boolean {
        val list = ((setting("salesmen") as? List<Map<String, Any?>>) ?: emptyList()).map { HashMap(it) }
        val x = list.firstOrNull { it["email"]?.toString() == email } ?: throw IllegalStateException("Salesman nahi mila")
        val band = x["active"] != false
        x["active"] = !band
        putSetting("salesmen", list, withId = true)
        putSetting("salesmen_active", list.filter { it["active"] != false }.map { it["email"] }, withId = true)
        return !band
    }
}
