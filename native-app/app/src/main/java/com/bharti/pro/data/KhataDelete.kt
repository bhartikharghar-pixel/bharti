package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.ZoneId

/**
 * Vyapari khaate ki galat entry delete — merchants.html khDelAsk / khCheckPin / khDelConfirm hubahu:
 *  purani entry = sirf merchant.oldEntries se hatao;
 *  payment = judi cashflow line (refId, warna 3 minute ke andar wahi raqam), locked din ho to mana, diya maal stock me wapas,
 *  Fixed purchase ka paid / due wapas, party ka balance ulta, cashflow line + entry delete.
 */
object KhataDelete {
    private val db get() = Repo.db
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun S(v: Any?) = if (v == null) "undefined" else QuickDay.js(v)
    private fun j(v: Double): Any = OrderWriter.jsNum(v)

    /** Order / Repair page se bani entry yahan se nahi hategi */
    fun blockedWhy(t: MerchantStatement.Tx): String? =
        if (t.fromOrder) "Ye entry Orders / Repair page se bani hai. Ise wahi se badlo/hatao, warna wahan ka hisaab bigad jayega." else null

    class NeedConfirm(msg: String) : Exception(msg)

    suspend fun delete(merchantId: String, t: MerchantStatement.Tx, pin: String, okWithoutCashflow: Boolean = false) = pakka { delete0(merchantId, t, pin, okWithoutCashflow) } // v116
    private suspend fun delete0(merchantId: String, t: MerchantStatement.Tx, pin: String, okWithoutCashflow: Boolean) {
        blockedWhy(t)?.let { throw IllegalStateException(it) }
        UchinaWriter.checkPin(pin.trim().ifEmpty { throw IllegalStateException("PIN daalo") })
        if (t.oldId != null) {
            val ref = merchRef(merchantId) ?: throw IllegalStateException("Vyapari nahi mila")
            val mo = ref.bGet().data ?: emptyMap()
            val list = ((mo["oldEntries"] as? List<*>) ?: emptyList<Any>()).filter { e -> S((e as? Map<*, *>)?.get("id")) != S(t.oldId) }
            ref.bSet(mapOf("oldEntries" to list), SetOptions.merge())
            return
        }
        val pid = S(t.payId)
        val pRef = db.collection("merchant_payments").document(pid)
        val p = pRef.bGet().data ?: throw IllegalStateException("Entry pehle hi hat chuki hai")
        if (truthy(p["isClearEntry"]) || truthy(p["orderId"])) throw IllegalStateException("Ye entry yahan se delete nahi hogi")
        val dir = if (p["paymentType"] == "IN") "IN" else "OUT"
        val amt = if (p.containsKey("amount") && p["amount"] != null) pf(p["amount"]) else pf(p["cash"])
        val gold = pf(p["gold"])
        val fixed = p["goldType"] == "fixed" && gold > 0
        val cashImpact = amt + (if (fixed) Math.round(gold * pf(p["rate"])).toDouble() else 0.0)
        val metalImpact = if (fixed) 0.0 else gold

        // 1) judi cashflow line
        val cfs = db.collection("cashflow").bGet().documents.mapNotNull { d -> d.data?.let { LinkedHashMap<String, Any?>(it).also { m -> m["_docId"] = d.id } } }
        val pT = MerchantStatement.jsDate(p["date"])
        var linked = cfs.filter { truthy(it["refId"]) && S(it["refId"]) == pid }
        if (linked.isEmpty() && amt > 0) {
            val cand = cfs.filter { c -> S(c["merchantId"]) == S(p["merchantId"]) && c["category"] in listOf("Merchant Settlement", "Vyapari Payment") && c["type"] == dir &&
                Math.abs(pf(c["amount"]) - amt) < 0.5 && !truthy(c["refId"]) && Math.abs(MerchantStatement.jsDate(c["date"]) - pT) < 3 * 60 * 1000 }
                .sortedBy { Math.abs(MerchantStatement.jsDate(it["date"]) - pT) }
            if (cand.isNotEmpty()) linked = listOf(cand[0])
        }
        // locked din ki cash entry nahi hategi
        for (c in linked) {
            val day = Fmt.parse(c["date"])?.toLocalDate() ?: continue
            if (Writer.checkLock(day) != null) throw IllegalStateException("🔒 Is entry ka din Day-End Cash Milan me LOCK ho chuka hai, isliye delete nahi hogi. Sudharne ke liye ulti entry karo: galti se \"Gaya\" hua tha to utna hi \"Aaya\" daalo (ya ulta).")
        }
        if (linked.isEmpty() && amt > 0 && !okWithoutCashflow) throw NeedConfirm("Is entry ki Cashflow/Rojmel wali line nahi mili (shayad pehle hi hat chuki). Sirf khate se delete karein?")

        // 2) stock ka maal wapas
        if (truthy(p["inventoryId"]) && dir == "OUT" && gold > 0) try {
            val iRef = db.collection("inventory").document(S(p["inventoryId"]))
            val item = iRef.bGet().data
            if (item != null) {
                val upd = LinkedHashMap<String, Any?>()
                val back = pf(p["originalGrossWt"])
                val note = S(item["note"]?.takeIf { truthy(it) } ?: "")
                if (item["status"] == "sold" && note.contains("Transferred to Merchant")) {
                    upd["status"] = "stock"   // website ka updateItem merge hai, soldDate field rehta hai
                    upd["note"] = note.replace(Regex("\\s*\\|?\\s*Transferred to Merchant[^|]*"), "").trim()
                } else if (back > 0) {
                    val g0 = pf(item.or("grossWt", "netWt", "weight"))
                    if (g0 > 0) {
                        val r = (g0 + back) / g0
                        upd["grossWt"] = j(jsFixed(pf(item["grossWt"]) * r, 3)); upd["netWt"] = j(jsFixed(pf(item["netWt"]) * r, 3)); upd["fineWt"] = j(jsFixed(pf(item["fineWt"]) * r, 3))
                    }
                    upd["note"] = note.replace(" | Partial Transfer", "").replace("Partial Transfer", "").trim()
                }
                if (upd.isNotEmpty()) iRef.bSet(upd, SetOptions.merge())
            }
        } catch (_: Exception) {}

        // 3) purchase bill ka paid wapas
        if (truthy(p["purchaseId"]) && cashImpact > 0) try {
            val prRef = db.collection("purchases").document(S(p["purchaseId"]))
            val pr = prRef.bGet().data
            if (pr != null && pr["type"] == "Fixed") {
                val paid = pf(pr["paidAmount"])
                val np = if (dir == "OUT") Math.max(0.0, paid - cashImpact) else paid + cashImpact
                prRef.bSet(mapOf("paidAmount" to j(np), "dueAmount" to j(Math.max(0.0, pf(pr["totalAmount"]) - np))), SetOptions.merge())
            }
        } catch (_: Exception) {}

        // 4) party ka balance ulta
        val mult = if (dir == "OUT") -1 else 1
        merchRef(S(p["merchantId"]))?.let { mRef ->
            val m = mRef.bGet().data
            if (m != null) {
                val upd = LinkedHashMap<String, Any?>()
                val bal = pf(m["balance"]) - cashImpact * mult
                upd["balance"] = j(bal)
                if (m.containsKey("cashBalance")) upd["cashBalance"] = j(bal)
                if (metalImpact != 0.0) {
                    if (p["metal"] == "Silver") upd["silverBalance"] = j(pf(m["silverBalance"]) - metalImpact * mult)
                    else upd["goldBalance"] = j(pf(m["goldBalance"]) - metalImpact * mult)
                }
                mRef.bSet(upd, SetOptions.merge())
            }
        }

        // 5) cashflow line aur entry
        PayCut.undo(p) // v172: payment ke saath kata bhav bhi ulta
        for (c in linked) try { db.collection("cashflow").document(c.str("_docId")).bDelete() } catch (_: Exception) {}
        pRef.bDelete()
    }

    private suspend fun merchRef(id: String) = db.collection("merchants").document(id).let { r -> if (r.bGet().exists()) r else null }
        ?: db.collection("merchants").whereEqualTo("id", id).bGet().documents.firstOrNull()?.reference

    @Suppress("unused") private val zone: ZoneId = ZoneId.systemDefault()
}
