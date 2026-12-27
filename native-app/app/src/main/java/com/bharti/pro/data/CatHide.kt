package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions

/**
 * v175: category hatana / chhupana. settings/category_hidden = { "Gold|Ring": true }. Website ka jodidaar: cat-code.js (look, isHidden).
 * Naam gold_/silver_categories me hi rehta hai: purane hisaab me sona / chaandi usi list se pehchana jata hai. Sirf chunne wali jagah nahi dikhta.
 */
object CatHide {
    const val KEY = "category_hidden"
    private fun m(metal: String) = if (metal == "Silver") "Silver" else "Gold"
    private fun low(s: String) = s.trim().lowercase()
    private fun hk(metal: String, cat: String) = low(m(metal)) + "|" + low(cat)
    fun isHidden(metal: String, cat: String, v: Any?): Boolean = (v as? Map<*, *>)?.entries?.any { it.value == true && low(it.key.toString()) == hk(metal, cat) } == true
    fun shown(metal: String, cats: List<String>, v: Any?, keep: String = ""): List<String> = cats.filter { it == keep || !isHidden(metal, it, v) }

    suspend fun set(metal: String, cat: String, on: Boolean) = pakka {
        val ref = Repo.db.collection("settings").document(KEY)
        val now = LinkedHashMap<String, Any?>(); (ref.bGet().get("value") as? Map<*, *>)?.forEach { (k, v) -> now[k.toString()] = if (low(k.toString()) == hk(metal, cat)) false else v }
        if (on) now[m(metal) + "|" + cat] = true
        ref.bSet(mapOf("key" to KEY, "value" to now), SetOptions.merge())
    }

    enum class Kind { LIVE, HIDE, DELETE }
    class Look(val kind: Kind, val n: Int = 0)
    private val DEAD = setOf("sold", "removed", "extracted", "cancelled")

    /** both = naam sona aur chaandi dono me hai: tab isi dhaatu ka maal gino */
    private fun judgeInv(cat: String, both: Boolean, metal: String, all: List<Map<String, Any?>>): Look {
        val inv = all.filter { low(it.str("category")) == low(cat) && (!both || Calc.isSilver(it) == (metal == "Silver")) }
        fun st(i: Map<String, Any?>) = i.str("status").ifEmpty { "stock" }
        val live = inv.filter { st(it) !in DEAD && (st(it) == "order_reserved" || listOf("grossWt", "netWt", "weight").any { k -> anyNum(it[k]) > 0 }) }
        if (live.isNotEmpty()) return Look(Kind.LIVE, live.size)
        // remove / cancel hua maal: metal likha ho tabhi hatao (warna pehchaan category ki list se hoti hai)
        return Look(if (inv.any { st(it) == "sold" || st(it) !in DEAD || it.str("metal").isBlank() }) Kind.HIDE else Kind.DELETE)
    }
    suspend fun look(metal: String, cat: String, both: Boolean): Look {
        suspend fun all(c: String) = Repo.db.collection(c).bGet().documents.map { it.data ?: emptyMap<String, Any?>() }
        val l = judgeInv(cat, both, metal, all("inventory"))
        if (l.kind != Kind.DELETE) return l
        for (c in listOf("sales", "orders", "purchases", "jangads")) if (all(c).any { CatSetup.hasCategory(it, cat) }) return Look(Kind.HIDE)
        return l
    }
    fun liveMsg(cat: String, n: Int) = "\"$cat\" me abhi $n item stock me hain. Pehle unhe becho ya Remove karo."
    fun hideMsg(cat: String) = "\"$cat\" ka purana hisaab hai, isliye delete nahi hogi.\n\nList se chhupa dein? Purane bill aur History waise hi rahenge, aur jab chaho wapas dikha sakte ho."
}
