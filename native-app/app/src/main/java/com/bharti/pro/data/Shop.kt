package com.bharti.pro.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.tasks.await

/**
 * Dukaan ka naam, pata, GST, logo — EK hi jagah se.
 * LIVE app: hamesha Bharti Jewellers (neeche ke pakke shabd, pehle jaise hi).
 * OFFLINE app: har grahak apni dukaan ki jaankari khud bharta hai (src/offline ShopInfo.kt).
 * Jagah: settings/bill_print_format > common (bill, receipt, GST report sab wahi padhte hain) + shopName, shopNameLocal, logoImg.
 */
object Shop {
    data class P(
        val name: String = "", val local: String = "", val logoTop: String = "", val logoSub: String = "", val address: String = "",
        val gstin: String = "", val gstType: String = "", val mobile: String = "", val cityPin: String = "", val state: String = "",
        val signLabel: String = "", val tcSide: String = "", val reviewUrl: String = "", val logo: String = "",
    )
    private val BHARTI = P("Bharti Jewellers", "भारती ज्वेलर्स", "भारती", "ज्वेलर्स", "प्लॉट नं.डी ५६, गोखले स्कुल समोर,\nसेक्टर १२, खारघर, नवी मुंबई ४१०२१०.",
        "27BGYPJ5125N1ZM", "SGST + CGST", "", "Kharghar - 410210", "27 - Maharashtra", "For Bharti Jewellers", "BHARTI JEWELLERS", "https://g.page/r/CRM2sCAbQtjyEBM/review")
    /** offline me naam na bhara ho tab */
    private const val NONE = "Meri Dukaan"

    var p by mutableStateOf(if (Cloud.OFFLINE) P() else BHARTI); private set
    /** offline: record padh liya gaya (tab tak pehli baar wala page na dikhe) */
    var loaded by mutableStateOf(!Cloud.OFFLINE); private set
    val missing get() = Cloud.OFFLINE && loaded && p.name.isBlank()

    val name get() = p.name.ifBlank { NONE }
    val upper get() = name.uppercase()
    val logoTop get() = p.logoTop.ifBlank { name }
    val logoSub get() = p.logoSub
    val city get() = p.cityPin.substringBefore(" - ").trim()
    val nameCity get() = "*$name*" + if (city.isBlank()) "" else ", $city"
    /** barcode tag par: printer sirf angrezi chhapta hai aur jagah 16 akshar ki hai */
    val tag get() = if (!Cloud.OFFLINE) "BHARTI JEW." else tagOf(p.name)
    fun tagOf(n: String): String {
        val a = n.uppercase().filter { it in ' '..'~' }.replace(Regex("\\s+"), " ").trim()
        return (if (a.length <= 16) a else a.replace(Regex("JEWELL?ERS?|JEWELL?ERY"), "JEW.")).take(16).trim()
    }
    /** file ke naam ke liye */
    val slug get() = name.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').ifEmpty { "Dukaan" }

    fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun addressHtml() = esc(p.address).replace("\n", "<br>")
    /** order receipt / jangad ke upar logo (live me khali) */
    fun logoHtml(px: Int = 56) = if (p.logo.startsWith("data:image/")) "<img src=\"${p.logo}\" style=\"max-height:${px}px; max-width:${px * 3}px;\">" else ""

    private fun Map<*, *>.s(k: String) = this[k]?.toString()?.trim() ?: ""
    fun of(c: Map<*, *>?): P {
        c ?: return P()
        val n = c.s("shopName").ifEmpty { (c.s("logoTop") + " " + c.s("logoSub")).trim() }
        return P(n, c.s("shopNameLocal"), c.s("logoTop"), c.s("logoSub"), c.s("address"), c.s("gstin").uppercase().replace(" ", ""), c.s("gstType"), c.s("mobile"), c.s("cityPin"),
            c.s("state"), c.s("signLabel"), c.s("tcSideText"), c.s("reviewUrl"), c.s("logoImg"))
    }

    /** offline: login se pehle bhi (login page par naam) aur restore ke baad bhi apne aap taaza */
    fun watch() {
        if (!Cloud.OFFLINE) return
        Repo.db.collection("settings").document(BillFormat.KEY).addSnapshotListener { s, _ ->
            if (s != null) p = of((s.get("value") as? Map<*, *>)?.get("common") as? Map<*, *>)
            loaded = true
        }
    }

    /** naam -> bill ke upar do line: aakhri shabd (Jewellers) neeche */
    fun split(n: String): Pair<String, String> {
        val w = n.trim().split(Regex("\\s+"))
        return if (w.size < 2) n.trim() to "" else w.dropLast(1).joinToString(" ") to w.last()
    }

    /** purane `common` par nayi jaankari. Bill Print Format me haath se badle hue shabd tabhi badlein jab naam badla ho. */
    fun apply(old: Map<String, Any?>, n: P): LinkedHashMap<String, Any?> {
        val o = of(old); val c = LinkedHashMap(old)
        if (o.name != n.name || o.local != n.local || o.logoTop.isBlank()) {
            val (a, b) = split(n.local.ifBlank { n.name })
            c["logoTop"] = a; c["logoSub"] = b; c["signLabel"] = "For ${n.name}"; c["tcSideText"] = n.name.uppercase()
        }
        c["shopName"] = n.name; c["shopNameLocal"] = n.local; c["address"] = n.address; c["gstin"] = n.gstin; c["mobile"] = n.mobile
        c["gstType"] = if (n.gstin.isBlank()) "" else o.gstType.ifBlank { "SGST + CGST" }
        c["cityPin"] = n.cityPin; c["state"] = n.state; c["reviewUrl"] = n.reviewUrl; c["logoImg"] = n.logo
        return c
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun save(n: P) {
        if (!Cloud.OFFLINE) return
        val f = BillFormat.load()
        f["common"] = apply(f["common"] as Map<String, Any?>, n)
        BillFormat.save(f)
        Repo.db.waitForPendingWrites().await()
    }

    /** bill-print.js / thermal-print.js ko poora format do, warna khali khaane me unka apna default naam aa jata */
    @Suppress("UNCHECKED_CAST")
    fun fmt(saved: Any?): Any? = if (!Cloud.OFFLINE) saved else BillFormat.merge(BillFormat.defaults(), saved as? Map<String, Any?>).also {
        val c = it["common"] as LinkedHashMap<String, Any?>
        if (c["logoTop"]?.toString().isNullOrBlank()) c["logoTop"] = logoTop
    }
}
