package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions

/**
 * v156: Order ke item (category) ki list — orders.html njLoadCats / njCatChanged hubahu:
 * settings/order_custom_cats = { Gold: [...], Silver: [...] } me dukaan ke apne naam, website ki list ke baad.
 * Purity ki nayi entry CatSetup.addPurity se (gold_rates customPurities, wahi list jo stock / Settings me hai).
 */
object OrderCats {
    const val KEY = "order_custom_cats"
    private fun m(metal: String) = if (metal == "Silver") "Silver" else "Gold"

    fun custom(v: Any?, metal: String): List<String> =
        ((v as? Map<*, *>)?.get(m(metal)) as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } } ?: emptyList()

    /** base (app ki list) + dukaan ki apni, dohraye bina */
    fun list(base: List<String>, v: Any?, metal: String): List<String> {
        val out = ArrayList(base)
        custom(v, metal).forEach { c -> if (out.none { it.equals(c, true) }) out.add(c) }
        if (out.none { it.equals("Other", true) }) out.add("Other")
        return out
    }

    private fun nice(n: String) = n.trim().replace(Regex("\\s+"), " ").let { if (it.isEmpty()) it else it.substring(0, 1).uppercase() + it.substring(1) }

    /** Nayi category hamesha ke liye. Lautata hai jo naam chuna jaye (pehle se ho to wahi). */
    suspend fun add(metal: String, name: String, base: List<String>): String {
        val n = nice(name)
        if (n.isEmpty()) throw IllegalStateException("Category ka naam likho")
        if (n.length > 30) throw IllegalStateException("Naam chhota rakho (30 akshar tak)")
        base.firstOrNull { it.equals(n, true) }?.let { return it }
        return pakka {
            val ref = Repo.db.collection("settings").document(KEY)
            val cur = ref.bGet().get("value") as? Map<*, *>
            val gold = custom(cur, "Gold").toMutableList(); val silver = custom(cur, "Silver").toMutableList()
            val l = if (m(metal) == "Silver") silver else gold
            val have = l.firstOrNull { it.equals(n, true) }
            if (have == null) {
                l.add(n)
                ref.bSet(linkedMapOf("id" to KEY, "key" to KEY, "value" to linkedMapOf("Gold" to gold, "Silver" to silver)), SetOptions.merge())
            }
            have ?: n
        }
    }

    /** "21K" → 87.5, "92 tunch" → 92 (andaaz; user badal sakta hai) */
    fun guessPct(name: String): String {
        val t = name.trim().uppercase()
        Regex("^(\\d{1,2}(?:\\.\\d+)?)\\s*K(?:T|ARAT)?$").find(t)?.let { r ->
            val k = r.groupValues[1].toDouble(); if (k in 1.0..24.0) return OrderWriter.jsNum(Math.round(k / 24 * 1000) / 10.0).toString()
        }
        Regex("(\\d{1,3}(?:\\.\\d+)?)").find(t)?.let { r -> val v = r.groupValues[1].toDouble(); if (v in 1.0..100.0) return OrderWriter.jsNum(v).toString() }
        return ""
    }

    /** CatSetup.addPurity ke baad order ki list me us purity ka naam (OrderWriter.goldPurities / silverList jaisa) */
    fun purityName(metal: String, name: String): String {
        val n = name.trim().uppercase()
        return if (metal == "Silver") (if (Regex("SIL", RegexOption.IGNORE_CASE).containsMatchIn(n)) n else "Silver $n") else n
    }
}
