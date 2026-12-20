package com.bharti.pro.data

import kotlinx.coroutines.tasks.await
import java.time.Instant

/**
 * Naya grahak — customers.html saveCustomer (naya) aur loans.html saveNewCustomerFromPopup hubahu,
 * db.js addItem ka _checkDuplicateCustomerMobile bhi (mobile pehle se ho to mana). Photo / KYC photo → website.
 */
object CustomerWriter {
    private val db get() = Repo.db
    private var lastId = 0L
    @Synchronized private fun newId(): String { var n = System.currentTimeMillis(); if (n <= lastId) n = lastId + 1; lastId = n; return n.toString() }
    private fun normMob(v: Any?) = (v?.toString() ?: "").filter { it.isDigit() }.takeLast(10)

    /** Same naam + mobile wala pehle se ho (girvi popup me usi ko chun lete hain) */
    class Exists(val docId: String, val name: String) : Exception()

    /** forLoan = girvi popup wala schema (kycPhoto, bina nameHi/gstin). Lautata hai naye grahak ki docId */
    suspend fun save(name0: String, nameHi: String, mobile0: String, aadhar0: String, pan0: String, gstin0: String, city0: String, forLoan: Boolean): String {
        val name = name0.trim(); val mobile = mobile0.trim(); val aadhar = aadhar0.trim(); val pan = pan0.trim().uppercase()
        val gstin = gstin0.trim().uppercase().replace(Regex("\\s+"), ""); val city = city0.trim()
        if (name.isEmpty() || mobile.isEmpty()) throw IllegalStateException("Naam aur mobile zaroori hai")
        if (aadhar.isNotEmpty() && (aadhar.length != 12 || aadhar.toLongOrNull() == null)) throw IllegalStateException("Aadhar 12 ank ka ho, ya khaali chhodo")
        if (!forLoan && gstin.isNotEmpty() && !Regex("^[0-9]{2}[A-Z0-9]{13}$").matches(gstin)) throw IllegalStateException("GSTIN 15 akshar ka hota hai (jaise 27ABCDE1234F1Z5). Theek se bharo ya khaali chhodo.")
        val all = db.collection("customers").get().await().documents.mapNotNull { d -> d.data?.let { LinkedHashMap<String, Any?>(it).also { m -> m["_docId"] = d.id } } }
        val exact = all.firstOrNull { it.str("name").trim().lowercase() == name.lowercase() && it.str("mobile").trim() == mobile }
        if (exact != null) {
            if (forLoan) throw Exists(exact.str("_docId"), exact.str("name"))
            throw IllegalStateException("Ye naam aur mobile wala grahak pehle se hai")
        }
        if (aadhar.isNotEmpty() && all.any { it.str("aadhar").trim() == aadhar }) throw IllegalStateException("Ye Aadhar pehle se kisi aur grahak ka hai")
        if (pan.isNotEmpty() && all.any { it.str("pan").trim().uppercase() == pan }) throw IllegalStateException("Ye PAN pehle se kisi aur grahak ka hai")
        // db.js _checkDuplicateCustomerMobile
        val mob = normMob(mobile)
        if (mob.isNotEmpty() && !Regex("^0+$").matches(mob)) {
            val same = all.filter { normMob(it["mobile"]) == mob }
            if (same.isNotEmpty()) {
                val names = same.take(5).joinToString(", ") { it.str("name").ifEmpty { "Customer" } } + if (same.size > 5) " aur ${same.size - 5} aur" else ""
                throw IllegalStateException("Mobile $mobile pehle se in grahak ka hai: $names. Wahi grahak hai to search karke purana chuno; alag insaan hai to doosra mobile daalo.")
            }
        }
        val id = newId()
        val now = Instant.now().toString()
        val doc: LinkedHashMap<String, Any?> = if (forLoan) linkedMapOf("name" to name, "mobile" to mobile, "aadhar" to aadhar, "pan" to pan, "city" to city,
            "photo" to "", "kycPhoto" to "", "tags" to emptyList<Any>(), "redeemedCoins" to 0L, "joined" to now, "inquiries" to emptyList<Any>())
        else linkedMapOf("name" to name, "nameHi" to nameHi.trim(), "mobile" to mobile, "aadhar" to aadhar, "pan" to pan, "gstin" to gstin, "city" to city,
            "photo" to "", "tags" to emptyList<Any>(), "redeemedCoins" to 0L, "joined" to now, "inquiries" to emptyList<Any>())
        doc["id"] = id
        db.collection("customers").document(id).set(doc).await()
        return id
    }
}
