package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant

/** merchants.html: Hisab Clear (clearMerchantAccount), Mismatch (saveMismatch), Purani entry (saveOldEntry / deleteOldEntry) hubahu */
object KhataWriter {
    private val db get() = Repo.db
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun ref(m: Doc) = db.collection("merchants").document(m.str("_docId").ifEmpty { m.str("id") })

    /** null = clear ho sakta hai, warna wajah */
    fun clearBlock(m: Doc, orders: List<Doc>): String? {
        val n = orders.count { it.str("merchantId") == m.str("id") && it.str("status") == "in_progress" }
        return if (n > 0) "⚠️ Is party ke $n Custom Orders (Jobwork) abhi chalu (in_progress) hain! Pehle unhe complete karein, uske baad hisab Neel (Zero) hoga." else null
    }

    suspend fun clear(m: Doc) = pakka { clear0(m) } // v116
    private suspend fun clear0(m: Doc) {
        val now = Instant.now().toString()
        var t = System.currentTimeMillis()
        val id = t.toString()
        db.collection("merchant_payments").document(id).bSet(linkedMapOf("merchantId" to m.str("id"), "amount" to 0L, "gold" to 0L, "metal" to "Gold", "goldType" to "unfixed", "rate" to 0L,
            "paymentType" to "OUT", "date" to now, "mode" to "Hisab Clear (Neel)", "isClearEntry" to true, "id" to id))
        ref(m).bSet(linkedMapOf("balance" to 0L, "goldBalance" to 0L, "silverBalance" to 0L, "openingBalance" to 0L, "openingGold" to 0L, "openingSilver" to 0L,
            "openingUpdatedAt" to now, "lastClearDate" to now), SetOptions.merge())
    }

    suspend fun mismatch(m: Doc, day: String, cash: Double, gold0: Double, silver0: Double) = pakka { mismatch0(m, day, cash, gold0, silver0) } // v116
    private suspend fun mismatch0(m: Doc, day: String, cash: Double, gold0: Double, silver0: Double) {
        val cat = m.str("category").ifEmpty { "Both" }
        val gold = if (cat == "Silver") 0.0 else gold0; val silver = if (cat == "Gold") 0.0 else silver0
        if (cash == 0.0 && gold == 0.0 && silver == 0.0) throw IllegalStateException("Cash, Gold ya Silver me koi value dalein")
        val cur = ref(m).bGet().data ?: m
        val logs = ((cur["mismatchLogs"] as? List<*>) ?: emptyList<Any>()) + listOf(linkedMapOf("date" to day, "cash" to j(cash), "gold" to j(gold), "silver" to j(silver), "createdAt" to Instant.now().toString()))
        ref(m).bSet(linkedMapOf(
            "openingBalance" to j(Math.round(pf(cur["openingBalance"]) + cash).toDouble()),
            "openingGold" to j(jsFixed(pf(cur["openingGold"]) + gold, 3)), "openingSilver" to j(jsFixed(pf(cur["openingSilver"]) + silver, 3)),
            "openingUpdatedAt" to Instant.now().toString(),
            "balance" to j(Math.round(pf(cur["balance"]) + cash).toDouble()),
            "goldBalance" to j(jsFixed(pf(cur["goldBalance"]) + gold, 3)), "silverBalance" to j(jsFixed(pf(cur["silverBalance"]) + silver, 3)),
            "lastMismatchDate" to day, "mismatchLogs" to logs), SetOptions.merge())
    }

    // ---------- Purani entry ----------
    class Old(val side: String, val date: String, val metal: String, val item: String, val wt: Double, val purity: Double, val wastage: Double,
              val fine: Double, val rate: Double, val basis: String, val cash: Double) {
        val rateCut get() = rate > 0 && fine > 0
        val cutAmount get() = if (rateCut) Math.round(fine * (if (basis == "99.5") rate / 0.995 else rate)).toDouble() else 0.0
    }
    /** oeRead ka fine: wt × (purity + wastage) / 100, toFixed(3) */
    fun autoFine(wt: Double, pur: Double, wst: Double) = if (wt > 0 && (pur + wst) > 0) jsFixed(wt * (pur + wst) / 100, 3) else 0.0

    suspend fun addOld(m: Doc, list: List<Old>) = pakka { addOld0(m, list) } // v116
    private suspend fun addOld0(m: Doc, list: List<Old>) {
        if (list.isEmpty()) throw IllegalStateException("Koi entry nahi judi")
        val stamp = System.currentTimeMillis()
        val now = Instant.now().toString()
        val cur = ref(m).bGet().data ?: m
        val old = ((cur["oldEntries"] as? List<*>) ?: emptyList<Any>()).toMutableList<Any?>()
        list.forEachIndexed { i, r ->
            old += linkedMapOf("id" to "oe${stamp}_$i", "note" to "", "date" to r.date, "metal" to r.metal, "item" to r.item, "wt" to j(r.wt), "purity" to j(r.purity),
                "wastage" to j(r.wastage), "fine" to j(r.fine), "rateCut" to r.rateCut, "rate" to j(if (r.rateCut) r.rate else 0.0), "basis" to r.basis,
                "cutAmount" to j(r.cutAmount), "cash" to j(r.cash), "side" to r.side, "createdAt" to now)
        }
        ref(m).bSet(mapOf("oldEntries" to old), SetOptions.merge())
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun deleteOld(m: Doc, entryId: String) = pakka { deleteOld0(m, entryId) } // v116
    private suspend fun deleteOld0(m: Doc, entryId: String) {
        val cur = ref(m).bGet().data ?: m
        val list = ((cur["oldEntries"] as? List<*>) ?: emptyList<Any>()).filter { (it as? Map<String, Any?>)?.get("id")?.toString() != entryId }
        ref(m).bSet(mapOf("oldEntries" to list), SetOptions.merge())
    }
}
