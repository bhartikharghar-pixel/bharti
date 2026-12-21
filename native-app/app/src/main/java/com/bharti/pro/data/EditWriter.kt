package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import java.time.Instant

/**
 * Jaankari badlo:
 *  - Vyapari: merchants.html saveMerchant (edit wala) hubahu — opening badla to balance me utna hi farak, openingUpdatedAt
 *  - Grahak: customers.html saveCustomer (edit wala) hubahu — naam+mobile / Aadhar / PAN dobara mana (khud ko chhod kar)
 */
object EditWriter {
    private val db get() = Repo.db
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)

    suspend fun merchant(m: Doc, name0: String, nameHi: String, mobile: String, gstin0: String, category: String, opBal: Double, opGold0: Double, opSilver0: Double) = pakka { merchant0(m, name0, nameHi, mobile, gstin0, category, opBal, opGold0, opSilver0) } // v116
    private suspend fun merchant0(m: Doc, name0: String, nameHi: String, mobile: String, gstin0: String, category: String, opBal: Double, opGold0: Double, opSilver0: Double) {
        val name = name0.trim()
        if (name.isEmpty()) throw IllegalStateException("Naam zaroori hai")
        val gstin = gstin0.trim().uppercase().replace(Regex("\\s+"), "")
        if (gstin.isNotEmpty() && !Regex("^[0-9]{2}[A-Z0-9]{13}$").matches(gstin)) throw IllegalStateException("GSTIN 15 akshar ka hota hai (jaise 27ABCDE1234F1Z5)")
        val opGold = if (category == "Silver") 0.0 else opGold0
        val opSilver = if (category == "Gold") 0.0 else opSilver0
        val ref = db.collection("merchants").document(m.str("_docId").ifEmpty { m.str("id") })
        val cur = ref.bGet().data ?: throw IllegalStateException("Vyapari nahi mila")
        val oldBal = if (cur.containsKey("openingBalance")) pf(cur["openingBalance"]) else 0.0
        val oldGold = if (cur.containsKey("openingGold")) pf(cur["openingGold"]) else 0.0
        val oldSilver = if (cur.containsKey("openingSilver")) pf(cur["openingSilver"]) else 0.0
        val dB = opBal - oldBal; val dG = opGold - oldGold; val dS = opSilver - oldSilver
        val patch = linkedMapOf<String, Any?>("name" to name, "nameHi" to nameHi.trim(), "mobile" to mobile, "gstin" to gstin, "category" to category,
            "openingBalance" to j(opBal), "openingGold" to j(opGold), "openingSilver" to j(opSilver),
            "balance" to j(pf(cur["balance"]) + dB), "goldBalance" to j(pf(cur["goldBalance"]) + dG), "silverBalance" to j(pf(cur["silverBalance"]) + dS))
        if (dB != 0.0 || dG != 0.0 || dS != 0.0) patch["openingUpdatedAt"] = Instant.now().toString()
        ref.bSet(patch, SetOptions.merge())
    }

    suspend fun customer(c: Doc, name0: String, nameHi: String, mobile0: String, aadhar0: String, pan0: String, gstin0: String, city: String, tags: List<String>? = null) = pakka { customer0(c, name0, nameHi, mobile0, aadhar0, pan0, gstin0, city, tags) } // v116
    private suspend fun customer0(c: Doc, name0: String, nameHi: String, mobile0: String, aadhar0: String, pan0: String, gstin0: String, city: String, tags: List<String>?) {
        val name = name0.trim(); val mobile = mobile0.trim(); val aadhar = aadhar0.trim(); val pan = pan0.trim().uppercase()
        val gstin = gstin0.trim().uppercase().replace(Regex("\\s+"), "")
        if (name.isEmpty() || mobile.isEmpty()) throw IllegalStateException("Naam aur mobile zaroori hai")
        if (aadhar.isNotEmpty() && (aadhar.length != 12 || aadhar.toLongOrNull() == null)) throw IllegalStateException("Aadhar 12 ank ka ho, ya khaali chhodo")
        if (gstin.isNotEmpty() && !Regex("^[0-9]{2}[A-Z0-9]{13}$").matches(gstin)) throw IllegalStateException("GSTIN 15 akshar ka hota hai (jaise 27ABCDE1234F1Z5). Theek se bharo ya khaali chhodo.")
        val myId = c.str("id")
        val all = db.collection("customers").bGet().documents.mapNotNull { it.data }
        for (x in all) {
            if (myId.isNotEmpty() && x.str("id") == myId) continue
            if (x.str("name").lowercase() == name.lowercase() && x.str("mobile") == mobile) throw IllegalStateException("Ye naam aur mobile wala grahak pehle se hai")
            if (aadhar.isNotEmpty() && x.str("aadhar") == aadhar) throw IllegalStateException("Ye Aadhar pehle se kisi aur grahak ka hai")
            if (pan.isNotEmpty() && x.str("pan") == pan) throw IllegalStateException("Ye PAN pehle se kisi aur grahak ka hai")
        }
        db.collection("customers").document(c.str("_docId").ifEmpty { myId }).bSet(linkedMapOf<String, Any?>("name" to name, "nameHi" to nameHi.trim(), "mobile" to mobile,
            "aadhar" to aadhar, "pan" to pan, "gstin" to gstin, "city" to city).also { m -> if (tags != null) m["tags"] = tags }, SetOptions.merge())
    }

    /** customers.html PRESET_TAGS */
    val PRESET_TAGS = listOf("Good Customer", "Credit Allowed", "No Credit", "Bargainer", "Clear Accounts", "Low Making", "High Making")

    /** deleteCustomer: koi len-den ho to mana (bikri, chalu girvi ka mool, deposit, order, BC) */
    fun deleteBlock(c: Doc, sales: List<Doc>, loans: List<Doc>, deposits: List<Doc>, orders: List<Doc>, schemes: List<Doc>): String? {
        val id = c.str("id")
        val totalSales = sales.filter { it.str("customerId") == id && it["status"] != "cancelled" }.sumOf { pf(it["grandTotal"]) }
        var loanPrin = 0.0
        loans.filter { it.str("customerId") == id && it["status"] == "active" }.forEach { l ->
            val led = (l["ledger"] as? List<*>)
            loanPrin += if (led != null && led.isNotEmpty()) pf((led.last() as? Map<*, *>)?.get("closingPrincipal")) else pf(l["amount"])
            loanPrin += ((l["topUps"] as? List<*>) ?: emptyList<Any>()).sumOf { t -> val m = t as? Map<*, *>; Math.max(0.0, pf(m?.get("amount")) - pf(m?.get("paidPrincipal"))) }
        }
        var dep = 0.0
        deposits.filter { it.str("customerId") == id }.forEach { d ->
            when (d["type"]) { "IN" -> dep += pf(d["amount"]); "OUT" -> dep -= pf(d["amount"]); "ADV_CORRECTION" -> dep += Math.max(0.0, pf(d["amount"]) - pf(d["appliedToBills"])) }
        }
        val hasOrders = orders.any { it.str("customerId") == id }
        val hasSch = schemes.any { it.str("customerId") == id }
        return if (totalSales > 0 || loanPrin > 0 || dep != 0.0 || hasOrders || hasSch)
            "⚠️ Ye grahak delete nahi hoga. Iske naam par len-den hai (bikri, girvi, order, BC ya deposit)." else null
    }
    suspend fun deleteCustomer(c: Doc) { db.collection("customers").document(c.str("_docId").ifEmpty { c.str("id") }).bDelete() }
}
