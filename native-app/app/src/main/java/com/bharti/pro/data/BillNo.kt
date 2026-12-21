package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlin.math.max

/**
 * v115: Bill number kabhi double nahi. settings/bill_counter me har mahine (MMYY) ka aakhri number,
 * jo Firestore transaction se badhta hai (do phone ek saath bill banayein to bhi alag number).
 * Website (sales.html) bhi yahi counter use karti hai. Net na ho to purana tarika (is mahine ke bill gin kar).
 */
object BillNo {
    private val ref get() = Repo.db.collection("settings").document("bill_counter")

    private fun seqOf(inv: String, prefix: String): Int =
        if (!inv.startsWith(prefix)) 0 else Regex("^(\\d+)").find(inv.substring(prefix.length))?.value?.toIntOrNull() ?: 0

    /** Is mahine ke bill me sabse bada number (sirf is mahine ke bill padhta hai) */
    suspend fun scanMax(prefix: String): Int {
        val docs = try {
            Repo.db.collection("sales").whereGreaterThanOrEqualTo("invoiceNo", prefix)
                .whereLessThan("invoiceNo", prefix + "\uf8ff").get().await().documents
        } catch (_: Exception) { Repo.db.collection("sales").get().await().documents }
        var mx = 0
        docs.forEach { d -> mx = max(mx, seqOf(d.getString("invoiceNo") ?: "", prefix)) }
        return mx
    }

    /** Agla number (sirf seq). Counter aur asli bill dono me jo bada ho, usse +1 */
    suspend fun next(prefix: String): Int {
        val scan = try { scanMax(prefix) } catch (_: Exception) { 0 }
        return try {
            withTimeout(7000) {
                Repo.db.runTransaction { tr ->
                    val s = tr.get(ref)
                    val cur = anyNum((s.get("value") as? Map<*, *>)?.get(prefix)).toInt()
                    val n = max(cur, scan) + 1
                    tr.set(ref, mapOf("value" to mapOf(prefix to n.toLong())), SetOptions.merge())
                    n
                }.await()
            }
        } catch (_: Exception) { scan + 1 }
    }
}
