package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Chhote website kaam hubahu:
 *  - merchants.html deleteMerchant (chalu jobwork order ho to mana)
 *  - index.html maybeAskTodayRate / rateAskAuto / saveRateAsk (roj subah bhav)
 *  - repairs.html openKarigarDiaryModal / renderKarigarDiaryTable / getRepairDiyaWapasFarak (karigar diary, sirf dekhna)
 */
object SmallTools {
    private val db get() = Repo.db
    private fun n(v: Any?) = anyNum(v)

    // ---------------- vyapari delete ----------------
    fun merchantBlock(m: Doc, orders: List<Doc>): String? =
        if (orders.any { it["merchantId"]?.toString() == m["id"]?.toString() && it["status"] == "in_progress" }) "Cannot delete! Is vyapari ke paas chalu Custom Order (Jobwork) hai." else null
    suspend fun deleteMerchant(m: Doc) { db.collection("merchants").document((m["_docId"] ?: m["id"]).toString()).delete().await() }

    // ---------------- roj subah bhav ----------------
    fun needRate(r: Map<String, Any?>): Boolean {
        val u = Fmt.parse(r["updatedAt"])?.toLocalDate()
        return u != LocalDate.now()
    }
    private fun ratio(part: Any?, whole: Any?, def: Double): Double { val p = n(part); val w = n(whole); val x = if (p > 0 && w > 0) p / w else 0.0; return if (x > 0.5 && x < 1) x else def }
    fun auto22(r24: Double, o: Map<String, Any?>) = Math.floor(r24 * ratio(o["rate22k"], o["rate24k"], 0.9166) + 0.5)
    fun auto18(r24: Double, o: Map<String, Any?>) = Math.floor(r24 * ratio(o["rate18k"], o["rate24k"], 0.75) + 0.5)
    /** bahut alag ho to sawal (null = theek) */
    fun bigJump(r24: Double, sil: Double, o: Map<String, Any?>): String? {
        val o24 = n(o["rate24k"]); val oS = n(o["rateSilver"])
        return if ((o24 != 0.0 && Math.abs(r24 - o24) / o24 > 0.1) || (oS != 0.0 && Math.abs(sil - oS) / oS > 0.15))
            "Bhav kal se bahut alag hai:\n24K: ${Fmt.rs(o24)} → ${Fmt.rs(r24)}\nChaandi: ${Fmt.rs(oS)} → ${Fmt.rs(sil)}\n\nSahi hai?" else null
    }
    private fun s(v: Double) = QuickDay.js(v)
    suspend fun saveRate(old: Map<String, Any?>, r24: Double, r22: Double, r18: Double, sil: Double) {
        if (r24 <= 0 || sil <= 0) throw IllegalStateException("24K aur Chaandi dono ka bhav bharein.")
        val v = LinkedHashMap(old)
        v["rate24k"] = s(r24)
        v["rate22k"] = s(if (r22 > 0) r22 else Math.floor(r24 * 0.9166 + 0.5))
        v["rate18k"] = s(if (r18 > 0) r18 else Math.floor(r24 * 0.75 + 0.5))
        v["rateSilver"] = s(sil)
        v["rateSilver925"] = s(Math.floor(sil * ratio(old["rateSilver925"], old["rateSilver"], 0.925) + 0.5))
        v["updatedAt"] = Instant.now().toString()
        CatSetup.with20(v) // v148
        db.collection("settings").document("gold_rates").set(mapOf("key" to "gold_rates", "value" to v), SetOptions.merge()).await()
        try { OfficeWriter.pushCatalogInfo() } catch (_: Exception) {}
    }

    // ---------------- repair karigar diary ----------------
    class Farak(val diya: Double, val wapas: Double?, val farak: Double?, val excess: Double, val excessFine: Double, val returned: Boolean)
    private val RET = setOf("ready", "completed", "delivered", "billed")
    @Suppress("UNCHECKED_CAST")
    fun farak(o: Doc): Farak {
        val meta = (o["repairMeta"] as? Map<String, Any?>) ?: emptyMap()
        val silver = meta["metal"] == "Silver"
        val fineBase = if (silver) 99.0 else 24.0
        val workBase = n(meta["custOldPurity"]).takeIf { it != 0.0 } ?: (if (silver) 92.5 else 22.0)
        val custK = n(meta["custOldPurity"]).takeIf { it != 0.0 } ?: workBase
        val diya = n(meta["custOldWt"]) * (custK / workBase) + n(meta["shopGoldIssued"]) * (fineBase / workBase)
        val ret = o["status"] in RET
        if (!ret) return Farak(diya, null, null, 0.0, 0.0, false)
        val wapas = n(meta["finishedWt"]) + n(meta["rawReturned"])
        val f = diya - wapas
        val allowed = if (meta["allowedLoss"] != null) n(meta["allowedLoss"]) else diya * 0.001
        val excess = if (meta["excessLoss"] != null) n(meta["excessLoss"]) else Math.max(0.0, Math.max(0.0, f) - allowed)
        return Farak(diya, wapas, f, excess, excess * (workBase / fineBase), true)
    }
    @Suppress("UNCHECKED_CAST")
    fun karigarOf(o: Doc) = ((o["repairMeta"] as? Map<String, Any?>)?.get("merchantId"))?.toString()
    fun jobs(all: List<Doc>, kId: String) = all.filter { it["status"] != "cancelled" && karigarOf(it) == kId }
}
