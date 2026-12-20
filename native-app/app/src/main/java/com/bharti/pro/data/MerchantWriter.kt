package com.bharti.pro.data

import kotlinx.coroutines.tasks.await
import java.time.Instant

/**
 * Naya vyapari — merchants.html saveMerchant (naya khata wala hissa) hubahu:
 *  - same naam (trim, chhota-bada ek) wala pehle se ho to naya khata nahi (mobile mile ya na ho)
 *  - naam same par mobile alag ho to poochho (force = true par hi banao)
 *  - merchantNo = sabse bada + 1 (db.js _assignShortNo), id = Date.now()
 *  - opening = balance (balance >0 = humein dena, <0 = lena)
 */
object MerchantWriter {
    private val db get() = Repo.db

    class Dup(val kind: String, val names: List<String>, val docId: String?) : Exception()

    private fun nm(s: String) = s.trim().replace(Regex("\\s+"), " ").lowercase()
    private fun ph(s: String) = s.filter { it.isDigit() }.takeLast(10)

    class In(val name: String, val nameHi: String, val mobile: String, val gstin: String, val category: String,
             val opBal: Double, val opGold: Double, val opSilver: Double)

    /** Lautata hai naye vyapari ka docId. Dup(kind="same") = pehle se hai; Dup(kind="ask") = naam same, mobile alag */
    suspend fun save(i: In, force: Boolean): String {
        val name = i.name.trim()
        if (name.isEmpty()) throw IllegalStateException("Vyapari ka naam likhiye")
        val gstin = i.gstin.trim().uppercase().replace(Regex("\\s+"), "")
        if (gstin.isNotEmpty() && !Regex("^[0-9]{2}[A-Z0-9]{13}$").matches(gstin))
            throw IllegalStateException("GSTIN 15 akshar ka hota hai (jaise 27ABCDE1234F1Z5)")
        val all = db.collection("merchants").get().await().documents.map { d -> (d.data ?: emptyMap()) + ("_docId" to d.id) }
        val byName = all.filter { nm(it.str("name")) == nm(name) }
        val same = if (ph(i.mobile).isNotEmpty()) byName.filter { ph(it.str("mobile")).isEmpty() || ph(it.str("mobile")) == ph(i.mobile) } else byName
        if (same.isNotEmpty()) throw Dup("same", same.map { it.str("name") }, same.first().str("_docId"))
        if (byName.isNotEmpty() && !force) throw Dup("ask", byName.map { it.str("name") }, null)

        val opGold = if (i.category == "Silver") 0.0 else i.opGold
        val opSilver = if (i.category == "Gold") 0.0 else i.opSilver
        var mx = 0L
        all.forEach { m -> m["merchantNo"]?.toString()?.let { Regex("^-?\\d+").find(it.trim())?.value?.toLongOrNull() }?.let { if (it > mx) mx = it } }
        val id = System.currentTimeMillis().toString()
        val n = OrderWriter::jsNum
        val data = linkedMapOf<String, Any?>(
            "name" to name, "nameHi" to i.nameHi.trim(), "mobile" to i.mobile.trim(), "gstin" to gstin, "category" to i.category,
            "openingBalance" to n(i.opBal), "openingGold" to n(opGold), "openingSilver" to n(opSilver),
            "openingUpdatedAt" to Instant.now().toString(),
            "balance" to n(i.opBal), "goldBalance" to n(opGold), "silverBalance" to n(opSilver),
            "merchantNo" to (mx + 1), "id" to id,
        )
        db.collection("merchants").document(id).set(data).await()
        return id
    }
}
