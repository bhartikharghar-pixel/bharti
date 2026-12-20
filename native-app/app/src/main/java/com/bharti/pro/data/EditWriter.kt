package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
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

    suspend fun merchant(m: Doc, name0: String, nameHi: String, mobile: String, gstin0: String, category: String, opBal: Double, opGold0: Double, opSilver0: Double) {
        val name = name0.trim()
        if (name.isEmpty()) throw IllegalStateException("Naam zaroori hai")
        val gstin = gstin0.trim().uppercase().replace(Regex("\\s+"), "")
        if (gstin.isNotEmpty() && !Regex("^[0-9]{2}[A-Z0-9]{13}$").matches(gstin)) throw IllegalStateException("GSTIN 15 akshar ka hota hai (jaise 27ABCDE1234F1Z5)")
        val opGold = if (category == "Silver") 0.0 else opGold0
        val opSilver = if (category == "Gold") 0.0 else opSilver0
        val ref = db.collection("merchants").document(m.str("_docId").ifEmpty { m.str("id") })
        val cur = ref.get().await().data ?: throw IllegalStateException("Vyapari nahi mila")
        val oldBal = if (cur.containsKey("openingBalance")) pf(cur["openingBalance"]) else 0.0
        val oldGold = if (cur.containsKey("openingGold")) pf(cur["openingGold"]) else 0.0
        val oldSilver = if (cur.containsKey("openingSilver")) pf(cur["openingSilver"]) else 0.0
        val dB = opBal - oldBal; val dG = opGold - oldGold; val dS = opSilver - oldSilver
        val patch = linkedMapOf<String, Any?>("name" to name, "nameHi" to nameHi.trim(), "mobile" to mobile, "gstin" to gstin, "category" to category,
            "openingBalance" to j(opBal), "openingGold" to j(opGold), "openingSilver" to j(opSilver),
            "balance" to j(pf(cur["balance"]) + dB), "goldBalance" to j(pf(cur["goldBalance"]) + dG), "silverBalance" to j(pf(cur["silverBalance"]) + dS))
        if (dB != 0.0 || dG != 0.0 || dS != 0.0) patch["openingUpdatedAt"] = Instant.now().toString()
        ref.set(patch, SetOptions.merge()).await()
    }

    suspend fun customer(c: Doc, name0: String, nameHi: String, mobile0: String, aadhar0: String, pan0: String, gstin0: String, city: String) {
        val name = name0.trim(); val mobile = mobile0.trim(); val aadhar = aadhar0.trim(); val pan = pan0.trim().uppercase()
        val gstin = gstin0.trim().uppercase().replace(Regex("\\s+"), "")
        if (name.isEmpty() || mobile.isEmpty()) throw IllegalStateException("Naam aur mobile zaroori hai")
        if (aadhar.isNotEmpty() && (aadhar.length != 12 || aadhar.toLongOrNull() == null)) throw IllegalStateException("Aadhar 12 ank ka ho, ya khaali chhodo")
        if (gstin.isNotEmpty() && !Regex("^[0-9]{2}[A-Z0-9]{13}$").matches(gstin)) throw IllegalStateException("GSTIN 15 akshar ka hota hai (jaise 27ABCDE1234F1Z5). Theek se bharo ya khaali chhodo.")
        val myId = c.str("id")
        val all = db.collection("customers").get().await().documents.mapNotNull { it.data }
        for (x in all) {
            if (myId.isNotEmpty() && x.str("id") == myId) continue
            if (x.str("name").lowercase() == name.lowercase() && x.str("mobile") == mobile) throw IllegalStateException("Ye naam aur mobile wala grahak pehle se hai")
            if (aadhar.isNotEmpty() && x.str("aadhar") == aadhar) throw IllegalStateException("Ye Aadhar pehle se kisi aur grahak ka hai")
            if (pan.isNotEmpty() && x.str("pan") == pan) throw IllegalStateException("Ye PAN pehle se kisi aur grahak ka hai")
        }
        db.collection("customers").document(c.str("_docId").ifEmpty { myId }).set(linkedMapOf("name" to name, "nameHi" to nameHi.trim(), "mobile" to mobile,
            "aadhar" to aadhar, "pan" to pan, "gstin" to gstin, "city" to city), SetOptions.merge()).await()
    }
}
