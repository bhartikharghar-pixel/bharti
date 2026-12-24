package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Day-End Cash Milan (quick.html confirmAndLockCashMilan / autoLockPastDays / unlock_day) — hubahu.
 *  - Farak ho to cashflow me "Cash Milan Shortage / Excess" adjust entry (isCashMilanAdj), farak 0 to purani adjust entry hatao
 *  - settings/cash_milan_history.value[din] = { isLocked, snapshot (paisa + uchina + sona), denoms ... }
 * Hisaab hamesha net se taaza data par (screen ye pakka karti hai).
 */
object MilanWriter {
    const val CAT_SHORT = "Cash Milan Shortage (रोकड़ कम पड़ी)"
    const val CAT_EXCESS = "Cash Milan Excess (रोकड़ ज़्यादा मिली)"
    fun noteShort(a: Double) = "आज के दिन गल्ले में ₹" + QuickDay.fmtNum(a) + " कम पड़ा [CASH-MILAN-ADJ]"
    fun noteExcess(a: Double) = "आज के दिन गल्ले में ₹" + QuickDay.fmtNum(a) + " ज़्यादा मिला [CASH-MILAN-ADJ]"

    private val db get() = Repo.db
    private val histRef get() = db.collection("settings").document("cash_milan_history")

    private var lastId = 0L
    @Synchronized private fun newId(): String {
        var n = System.currentTimeMillis()
        if (n <= lastId) n = lastId + 1
        lastId = n
        return n.toString()
    }

    /** getEntryIsoForSelectedDate */
    fun entryIso(day: String): String =
        if (day == LocalDate.now().toString()) Instant.now().toString()
        else day + "T" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))

    @Suppress("UNCHECKED_CAST")
    suspend fun history(): Map<String, Any?> =
        (histRef.get().await().get("value") as? Map<String, Any?>) ?: emptyMap()

    private suspend fun setting(k: String): Any? = try { db.collection("settings").document(k).get().await().get("value") } catch (_: Exception) { null }

    class Lists(
        val cashflow: List<Doc>, val sales: List<Doc>, val purchases: List<Doc>, val oldGold: List<Doc>,
        val mPayments: List<Doc>, val orders: List<Doc>, val inventory: List<Doc>, val customers: List<Doc>,
    )

    /** Taaza settings (bhav, category, uchina, milan history) ke saath poora din */
    suspend fun freshData(l: Lists, hist: Map<String, Any?>? = null): QuickDay.Data {
        val h = hist ?: history()
        val ctx = QuickDay.ctx(setting("gold_rates"), setting("gold_categories"), setting("silver_categories"))
        return QuickDay.Data(l.cashflow, l.sales, l.purchases, l.oldGold, l.mPayments, l.orders, l.inventory, l.customers, h, setting("rokad_uchina_list"), ctx, ShopOpening.read())
    }

    private fun prevLock(h: Map<String, Any?>, day: String) =
        h.keys.filter { it < day && QuickDay.isLocked(h, it) && (h[it] as? Map<*, *>)?.get("snapshot") != null }.maxOrNull()

    /** History me ek din likho: transaction me, taaki beech me kisi aur ne lock kiya ho to pata chale */
    @Suppress("UNCHECKED_CAST")
    private suspend fun putDay(day: String, expectPrev: String?, entry: Map<String, Any?>, extra: (com.google.firebase.firestore.Transaction) -> Unit = {}) {
        db.runTransaction { tr ->
            val snap = tr.get(histRef)
            val cur = HashMap((snap.get("value") as? Map<String, Any?>) ?: emptyMap())
            if (QuickDay.isLocked(cur, day)) throw IllegalStateException("$day pehle se LOCK ho chuka hai (kisi aur ne abhi kiya).")
            if (prevLock(cur, day) != expectPrev) throw IllegalStateException("Beech me kisi aur ne lock badla. Screen taaza karke dobara karein.")
            cur[day] = entry
            tr.set(histRef, hashMapOf("id" to "cash_milan_history", "key" to "cash_milan_history", "value" to cur))
            extra(tr) // v116: kam / zyada ki entry aur lock ek saath
            null
        }.await()
    }

    data class Counted(val d500: Int, val d200: Int, val d100: Int, val d50: Int, val d20: Int, val d10: Int, val coins: Double, val direct: Double?) {
        val total get() = direct ?: (d500 * 500.0 + d200 * 200 + d100 * 100 + d50 * 50 + d20 * 20 + d10 * 10 + coins)
    }

    /** History me jaane wala record (confirmAndLockCashMilan) */
    fun lockEntry(o: QuickDay.Out, cnt: Counted, iso: String): LinkedHashMap<String, Any?> {
        val actual = cnt.total
        val diff = actual - o.expectedGalla
        return linkedMapOf(
            "date" to o.day, "isLocked" to true, "lockedAt" to iso, "expectedGalla" to o.expectedGalla, "actualGalla" to actual, "diff" to diff,
            "snapshot" to QuickDay.snapshot(o, actual, diff),
            "denoms" to linkedMapOf("d500" to cnt.d500.toLong(), "d200" to cnt.d200.toLong(), "d100" to cnt.d100.toLong(), "d50" to cnt.d50.toLong(),
                "d20" to cnt.d20.toLong(), "d10" to cnt.d10.toLong(), "dCoins" to jsNum(cnt.coins), "directTotal" to cnt.direct?.let { jsNum(it) }),
        )
    }

    /** Auto-lock ke record (autoLockPastDays) — har din pichhle din ke naye lock par bana */
    fun autoEntries(base: QuickDay.Data, now: String): List<Pair<String, LinkedHashMap<String, Any?>>> {
        var h = base.history
        val out = ArrayList<Pair<String, LinkedHashMap<String, Any?>>>()
        for (d in QuickDay.autoLockDays(base.cashflow, h)) {
            if (QuickDay.isLocked(h, d)) continue
            val o = QuickDay.compute(QuickDay.Data(base.cashflow, base.sales, base.purchases, base.oldGold, base.mPayments, base.orders, base.inventory, base.customers, h, base.uchina, base.ctx, base.opening), d)
            if (o.adjEntry != null) continue
            val entry = linkedMapOf<String, Any?>(
                "date" to d, "isLocked" to true, "autoLocked" to true, "lockedAt" to now,
                "expectedGalla" to o.expectedGalla, "actualGalla" to o.expectedGalla, "diff" to 0L,
                "snapshot" to QuickDay.snapshot(o, o.closeGalla, 0.0).also { it["diff"] = 0L }, "denoms" to emptyMap<String, Any?>(),
            )
            out.add(d to entry)
            h = HashMap(h).also { it[d] = entry }
        }
        return out
    }

    /** Save & Permanent Lock (confirmAndLockCashMilan). Lautata hai farak (gina − hona chahiye). */
    suspend fun lock(l: Lists, day: String, cnt: Counted): Double {
        val h = history()
        if (QuickDay.isLocked(h, day)) throw IllegalStateException("Ye din pehle se LOCK hai.")
        val later = h.keys.filter { it > day && QuickDay.isLocked(h, it) }
        if (later.isNotEmpty()) throw IllegalStateException("Iske baad ka din (${later.min()}) lock hai. Purane din ka milan website ke Quick page se karein.")
        val o = QuickDay.compute(freshData(l, h), day)
        val actual = cnt.total
        val diff = actual - o.expectedGalla
        val iso = entryIso(day)
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { putDay(day, o.prevLock, lockEntry(o, cnt, iso)) { tr ->
            val adj = o.adjEntry
            if (diff == 0.0) {
                if (adj != null) tr.delete(db.collection("cashflow").document(adj.str("_docId").ifEmpty { adj.str("id") }))
            } else {
                val a = Math.abs(diff)
                val fields = hashMapOf<String, Any?>(
                    "date" to iso, "type" to if (diff < 0) "OUT" else "IN", "mode" to "Cash",
                    "category" to if (diff < 0) CAT_SHORT else CAT_EXCESS, "amount" to jsNum(a),
                    "note" to if (diff < 0) noteShort(a) else noteExcess(a), "isManual" to true, "isCashMilanAdj" to true,
                )
                if (adj != null) tr.set(db.collection("cashflow").document(adj.str("_docId").ifEmpty { adj.str("id") }), fields, SetOptions.merge())
                else { val id = newId(); fields["id"] = id; tr.set(db.collection("cashflow").document(id), fields) }
            }
        } }
        return diff
    }

    /** autoLockPastDays: pichhle bina-lock din (jinme paise ki entry hai) farak 0 maan kar lock. Adjust entry wala din chhod do. */
    suspend fun autoLock(l: Lists): List<String> {
        val base = freshData(l)
        val done = ArrayList<String>()
        for ((d, entry) in autoEntries(base, Instant.now().toString())) {
            putDayAuto(d, entry)
            done.add(d)
        }
        return done
    }

    /** Auto-lock: sirf tab likho jab din abhi bhi khula ho */
    @Suppress("UNCHECKED_CAST")
    private suspend fun putDayAuto(day: String, entry: Map<String, Any?>) {
        db.runTransaction { tr ->
            val snap = tr.get(histRef)
            val cur = HashMap((snap.get("value") as? Map<String, Any?>) ?: emptyMap())
            if (QuickDay.isLocked(cur, day)) throw IllegalStateException("$day pehle se lock")
            cur[day] = entry
            tr.set(histRef, hashMapOf("id" to "cash_milan_history", "key" to "cash_milan_history", "value" to cur))
            null
        }.await()
    }

    /** PIN se din kholna (unlock_day) */
    @Suppress("UNCHECKED_CAST")
    suspend fun unlock(day: String, pin: String) {
        val cur = setting("security_pin") as? Map<String, Any?>
        val hash = cur?.get("hash")?.toString()
        val ok = if (!hash.isNullOrEmpty()) OfficeWriter.pinHash(pin) == hash else pin == "1234"
        if (!ok) throw IllegalStateException("❌ Galat Code! Sahi Security PIN dalein.")
        db.runTransaction { tr ->
            val s = tr.get(histRef)
            val m = HashMap((s.get("value") as? Map<String, Any?>) ?: emptyMap())
            val e = (m[day] as? Map<String, Any?>) ?: throw IllegalStateException("Is din ka lock nahi mila")
            m[day] = HashMap(e).also { it["isLocked"] = false }
            tr.set(histRef, hashMapOf("id" to "cash_milan_history", "key" to "cash_milan_history", "value" to m))
            null
        }.await()
    }

    private fun jsNum(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v
}
