package com.bharti.pro.data

import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Paisa likhne ka kaam - website (db.js addItem + index.html saveUniversalEntry) ke hi niyam:
 *  - id = Date.now()
 *  - Day-End Cash Milan se LOCK hua din: cashflow ki entry aakhri locked din tak nahi jaati,
 *    poochh kar agle khule din (00:05) par darj hoti hai.
 */
object Writer {
    data class Lock(val why: String, val target: LocalDate)

    private suspend fun lockedDays(): List<String> = try {
        val d = Repo.db.collection("settings").document("cash_milan_history").get().await()
        @Suppress("UNCHECKED_CAST")
        val h = (d.get("value") as? Map<String, Any?>) ?: emptyMap()
        h.filter { (_, v) -> (v as? Map<*, *>)?.get("isLocked") == true }.keys.sorted()
    } catch (_: Exception) { emptyList() }

    /** Aaj ki entry kisi locked din me padti hai? */
    suspend fun checkLock(day: LocalDate = LocalDate.now()): Lock? {
        val locked = lockedDays()
        if (locked.isEmpty()) return null
        val last = locked.last()
        val k = day.toString()
        if (k > last) return null
        var t = LocalDate.parse(if (last > k) last else k).plusDays(1)
        while (locked.contains(t.toString())) t = t.plusDays(1)
        val fmt = { s: String -> s.split("-").let { "${it[2]}/${it[1]}/${it[0]}" } }
        val why = if (locked.contains(k)) "🔒 ${fmt(k)} ka din LOCK ho chuka hai (Day-End Cash Milan ho gaya)."
        else "🔒 ${fmt(k)} ke baad ${fmt(last)} tak ka hisab LOCK ho chuka hai."
        return Lock(why, t)
    }

    private var lastId = 0L
    @Synchronized private fun newId(): String {
        var n = System.currentTimeMillis()
        if (n <= lastId) n = lastId + 1
        lastId = n
        return n.toString()
    }

    private fun iso(at: LocalDateTime): String = at.atZone(ZoneId.systemDefault()).toInstant().toString()

    private fun dateFor(lock: Lock?): String =
        if (lock == null) Instant.now().toString() else iso(lock.target.atTime(0, 5))

    private suspend fun put(data: MutableMap<String, Any?>) {
        val id = newId()
        data["id"] = id
        Repo.db.collection("cashflow").document(id).set(data).await()
    }

    /** Kharcha / Others / Customer-free seedhi entry */
    suspend fun simple(dirIn: Boolean, amount: Double, cash: Boolean, category: String, note: String, lock: Lock?) {
        put(hashMapOf(
            "date" to dateFor(lock), "type" to if (dirIn) "IN" else "OUT",
            "mode" to if (cash) "Cash" else "Bank Transfer", "category" to category,
            "amount" to amount, "note" to note.ifBlank { category }, "isManual" to true,
        ))
    }

    /** Galla -> Bank (deposit) ya Bank -> Galla (withdraw): do entry, ek hi Ref */
    suspend fun contra(deposit: Boolean, amount: Double, note: String, lock: Lock?) {
        val ref = "CONTRA-T" + System.currentTimeMillis() + "-" + (100..999).random()
        val base = note.ifBlank { if (deposit) "Cash Deposit to Bank" else "Cash Withdrawal from Bank" }
        val n = "$base [Ref: $ref]"
        val d = dateFor(lock)
        fun row(type: String, mode: String) = hashMapOf<String, Any?>(
            "date" to d, "type" to type, "mode" to mode, "category" to "Contra (Transfer)",
            "amount" to amount, "note" to n, "contraRef" to ref, "isManual" to true,
        )
        if (deposit) { put(row("OUT", "Cash")); put(row("IN", "Bank Transfer")) }
        else { put(row("OUT", "Bank Transfer")); put(row("IN", "Cash")) }
    }
}
