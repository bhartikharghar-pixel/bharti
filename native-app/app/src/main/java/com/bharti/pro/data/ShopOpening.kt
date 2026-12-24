package com.bharti.pro.data

import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate

/**
 * v152 (sirf offline app / SunarSaathi): dukaan ka shuruaati hisaab (opening) — settings/shop_opening.value
 *  { date (YYYY-MM-DD), cash (galla), bank, gold + goldTunch (purana sona), silver + silverTunch (purani chaandi), savedAt, log[] }
 * Ye Jama / Naame ki entry NAHI hai: cashflow / old_gold me kuch nahi likha jata. Hisaab wale code me sirf "shuru me itna tha" judta hai:
 *  - Quick Book (QuickDay, QuickCash): us din ka opening, jab pichhla lock shuruaat se pehle ka ho (warna lock ke snapshot me pehle se hai)
 *  - Cashbook / Home (Calc.cashbook), Daybook (DayCash, DayBahi): shuruaat ke din se aage ke opening me
 *  - Old Gold box (OldMetalWriter.box, KarigarWriter.oldGoldBox, SaleCancel): purana sona / chaandi box me
 * Badalna: shuruaat ya uske baad ka koi din lock hone tak Security PIN se; uske baad kabhi nahi (lock wale din ka hisaab isi par bana hai).
 */
object ShopOpening {
    const val KEY = "shop_opening"

    data class O(
        val date: String, val cash: Double, val bank: Double,
        val gold: Double, val goldTunch: Double, val silver: Double, val silverTunch: Double,
        val savedAt: String,
    ) {
        val goldFine get() = gold * goldTunch / 100
        val silverFine get() = silver * silverTunch / 100
    }

    /** Abhi ka opening (offline app me settings se, live app me hamesha null) */
    @Volatile var cur: O? = null; private set

    private fun num(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }.let { if (it.isNaN() || it.isInfinite()) 0.0 else it }

    fun of(v: Any?): O? {
        val m = v as? Map<*, *> ?: return null
        val d = m["date"]?.toString()?.take(10) ?: return null
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d)) return null
        return O(d, num(m["cash"]), num(m["bank"]), num(m["gold"]), num(m["goldTunch"]), num(m["silver"]), num(m["silverTunch"]), m["savedAt"]?.toString() ?: "")
    }

    fun watch() {
        if (!Cloud.OFFLINE) return
        Repo.db.collection("settings").document(KEY).addSnapshotListener { s, _ ->
            cur = if (s != null && s.exists()) of(s.get("value")) else null
        }
    }

    /** Taaza padho (lock ke waqt: snapshot me sahi opening jaye) */
    suspend fun read(): O? {
        if (!Cloud.OFFLINE) return null
        return try { of(Repo.db.collection("settings").document(KEY).get().await().get("value")).also { cur = it } } catch (_: Exception) { cur }
    }

    /** Quick Book: is din ke opening me jodo? prevLock = jis locked din ke snapshot se opening aaya (us snapshot me pehle se ho to nahi) */
    fun forDay(day: String, prevLock: String?, o: O? = cur): O? =
        o?.takeIf { day >= it.date && (prevLock == null || prevLock < it.date) }

    /** Saare purane hisaab se bana opening (lock ka snapshot nahi): shuruaat ke din aur uske baad */
    fun upTo(day: String, o: O? = cur): O? = o?.takeIf { day >= it.date }

    /** Aaj tak (box / balance abhi ka) */
    fun now(o: O? = cur): O? = upTo(LocalDate.now().toString(), o)

    private fun everLocked(e: Any?): Boolean = (e as? Map<*, *>)?.let { it["isLocked"] == true || it["snapshot"] != null } == true

    /** Aakhri din jo kabhi lock hua (unlock ke baad bhi history me rehta hai) */
    fun lastLock(h: Map<String, Any?>): String? = h.keys.filter { everLocked(h[it]) }.maxOrNull()

    /** Pakka: shuruaat ya uske baad ka koi din kabhi lock hua */
    fun fixed(o: O, h: Map<String, Any?>): Boolean = h.keys.any { it >= o.date && everLocked(h[it]) }

    /** Sabse pehli tareekh jo chun sakte hain (aakhri lock ke agle din) */
    fun minDate(h: Map<String, Any?>): String? = lastLock(h)?.let { LocalDate.parse(it).plusDays(1).toString() }

    class In(val date: String, val cash: Double, val bank: Double, val gold: Double, val goldTunch: Double, val silver: Double, val silverTunch: Double)

    private fun jn(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v

    /** Save. Pehli baar bina PIN; badalna = Security PIN, aur shuruaat / baad ka koi din lock ho chuka ho to mana. */
    @Suppress("UNCHECKED_CAST")
    suspend fun save(n: In, pin: String) {
        if (!Cloud.OFFLINE) throw IllegalStateException("Ye sirf offline app ke liye hai.")
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(n.date)) throw IllegalStateException("Shuruaat ki tareekh chuno.")
        val today = LocalDate.now().toString()
        if (n.date > today) throw IllegalStateException("Shuruaat ki tareekh aage ki nahi ho sakti.")
        listOf(n.cash, n.bank, n.gold, n.silver).forEach { if (it < 0) throw IllegalStateException("Rakam ya wajan minus me nahi ho sakta.") }
        if (n.gold > 0 && (n.goldTunch <= 0 || n.goldTunch > 100)) throw IllegalStateException("Purane sone ka tunch 1 se 100 ke beech likho (jaise 75).")
        if (n.silver > 0 && (n.silverTunch <= 0 || n.silverTunch > 100)) throw IllegalStateException("Purani chaandi ka tunch 1 se 100 ke beech likho (jaise 70).")
        val db = Repo.db
        val ref = db.collection("settings").document(KEY)
        val histRef = db.collection("settings").document("cash_milan_history")
        val pinRef = db.collection("settings").document("security_pin")
        db.runTransaction { tr ->
            val h = (tr.get(histRef).get("value") as? Map<String, Any?>) ?: emptyMap()
            val curDoc = tr.get(ref)
            val old = if (curDoc.exists()) of(curDoc.get("value")) else null
            if (old != null) {
                if (fixed(old, h)) throw IllegalStateException("Opening pakka ho chuka hai, kyunki ${Fmt.date(LocalDate.parse(lastLock(h)!!))} ka din lock ho gaya. Ab ye kabhi nahi badlega, taaki aage ka hisaab na bigde.")
                val hash = (tr.get(pinRef).get("value") as? Map<String, Any?>)?.get("hash")?.toString()
                val ok = if (!hash.isNullOrEmpty()) OfficeWriter.pinHash(pin) == hash else pin == "1234"
                if (!ok) throw IllegalStateException("❌ Galat Security PIN.")
            }
            minDate(h)?.let { m ->
                if (n.date < m) throw IllegalStateException("${Fmt.date(LocalDate.parse(lastLock(h)!!))} tak ke din lock ho chuke hain, isliye shuruaat ${Fmt.date(LocalDate.parse(m))} ya uske baad ki chuno.")
            }
            val now = Instant.now().toString()
            val oldMap = (curDoc.get("value") as? Map<String, Any?>) ?: emptyMap()
            val log = ArrayList((oldMap["log"] as? List<Any?>) ?: emptyList())
            if (old != null) log.add(linkedMapOf<String, Any?>("changedAt" to now, "date" to old.date, "cash" to jn(old.cash), "bank" to jn(old.bank),
                "gold" to jn(old.gold), "goldTunch" to jn(old.goldTunch), "silver" to jn(old.silver), "silverTunch" to jn(old.silverTunch)))
            val v = linkedMapOf<String, Any?>(
                "date" to n.date, "cash" to jn(n.cash), "bank" to jn(n.bank),
                "gold" to jn(n.gold), "goldTunch" to jn(if (n.gold > 0) n.goldTunch else 0.0),
                "silver" to jn(n.silver), "silverTunch" to jn(if (n.silver > 0) n.silverTunch else 0.0),
                "createdAt" to (oldMap["createdAt"] ?: now), "savedAt" to now, "log" to log,
            )
            tr.set(ref, hashMapOf("id" to KEY, "key" to KEY, "value" to v))
            null
        }.await()
        read()
    }
}
