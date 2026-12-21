package com.bharti.pro.data

import kotlinx.coroutines.tasks.await
import java.time.Instant
import kotlin.math.max
import kotlin.math.min

/**
 * Naya Bill me BC wallet (sales.html selectCust + calcBillSummary + saveBill ka BC hissa hubahu):
 * wallet = customer.bcBalance + poori hui (status completed) BC scheme ka amount x 12.
 * Bill save par poori hui scheme redeemed, uska 1 mahine ka bonus cashbook OUT, aur bcBalance = purana + matured - kata.
 */
object BcWallet {
    class Info(val custId: String, val balance: Double, val matured: List<Map<String, Any?>>, val maturedTotal: Double) {
        val available get() = balance + maturedTotal
    }

    suspend fun load(custId: String): Info {
        val db = Repo.db
        val c = db.collection("customers").document(custId).get().await().data ?: emptyMap()
        val sch = db.collection("schemes").get().await().documents.mapNotNull { d -> d.data?.let { m -> if (m["id"] == null) m + ("id" to d.id) else m } }
            .filter { it.str("customerId") == custId && it.str("status") == "completed" }
        return Info(custId, QuickDay.pf(c["bcBalance"]), sch, sch.sumOf { QuickDay.pf(it["amount"]) * 12 })
    }

    /** calcBillSummary: kitna katega (bill ke total se zyada nahi) */
    fun applied(info: Info?, use: Boolean, totalBeforeBc: Double, locked: Double = 0.0): Double = when {
        !use -> 0.0
        locked > 0 -> min(locked, max(0.0, totalBeforeBc)) // bill edit: pehle jitna kata tha (lockedEditBcAmount)
        info == null || info.available <= 0 -> 0.0
        else -> min(info.available, max(0.0, totalBeforeBc))
    }

    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v

    /** saveBill: bill banne ke baad wallet aur scheme ka hisaab */
    suspend fun settle(info: Info, applied: Double, returned: Double = 0.0, batch: SafeBatch? = null) {
        if (applied <= 0 && info.maturedTotal <= 0 && returned <= 0) return
        val db = Repo.db
        val sb = batch ?: SafeBatch() // v115: pakka save
        var t = System.currentTimeMillis() + 50
        for (s in info.matured) {
            val sid = s.str("id")
            val now = Instant.now().toString()
            sb.update(db.collection("schemes").document(sid), mapOf("status" to "redeemed", "redeemDate" to now))
            val id = (t++).toString()
            val no = s.str("schemeNo").let { if (it.isNotBlank()) "BC-$it" else sid }
            sb.set(db.collection("cashflow").document(id), linkedMapOf(
                "date" to now, "type" to "OUT", "mode" to "System", "category" to "Scheme Bonus Expense", "amount" to s["amount"],
                "note" to "1 Month Bonus for Matured Scheme #$no (Auto-Redeemed at POS)", "schemeId" to s["id"], "id" to id,
            ))
        }
        val ref = db.collection("customers").document(info.custId)
        val cur = QuickDay.pf(sb.read(ref)?.get("bcBalance"))
        sb.update(ref, mapOf("bcBalance" to j(cur + info.maturedTotal + returned - applied)))
        if (batch == null) sb.commit()
    }
}
