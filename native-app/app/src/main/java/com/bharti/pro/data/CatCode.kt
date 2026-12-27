package com.bharti.pro.data

/**
 * v174: category ke tag ke akshar. settings/category_codes = { "Mang tika": "MTK" } — sirf NAYI sone ki category.
 * Jiska yahan kuch nahi uska purana niyam (naam ke pehle 3 akshar), isliye purani category aur purane tag waise hi.
 * Website ka jodidaar: cat-code.js. Badlo to dono jagah.
 */
object CatCode {
    const val KEY = "category_codes"
    private val RESERVED = setOf("MIX", "SIL", "LOO", "ORD", "RAW", "EXT", "CUS", "OLD", "URD", "FIN", "OTH")
    private fun low(s: String) = s.trim().lowercase()
    fun saved(cat: String, codes: Map<*, *>?): String = codes?.entries?.firstOrNull { low(it.key.toString()) == low(cat) }?.value?.toString().orEmpty()
    fun of(cat: String, codes: Map<*, *>?): String = saved(cat, codes).ifEmpty { if (cat.uppercase() == "MIX") "MIX" else cat.take(3).uppercase() }
    fun clean(s: String) = s.uppercase().filter { it in 'A'..'Z' }.take(3)

    /** null = theek, warna kaaran. cats = sona + chaandi ki saari category */
    fun why(code: String, name: String, cats: List<String>, codes: Map<*, *>?, inv: List<Map<String, Any?>>): String? {
        if (!Regex("[A-Z]{3}").matches(code)) return "Tag ke 3 akshar likho (A se Z)"
        if (code in RESERVED || code.startsWith("BL")) return "$code app ka apna hai, dusra rakho"
        cats.firstOrNull { low(it) != low(name) && of(it, codes) == code }?.let { return "$code pehle se \"$it\" ka hai, dusra rakho" }
        val i = inv.firstOrNull { val b = it.str("barcode").uppercase(); b.length > 3 && b.startsWith(code) && b[3] in '0'..'9' && low(it.str("category")) != low(name) } ?: return null
        return "$code ke tag pehle se " + (if (i.str("category").isNotBlank()) "\"${i.str("category")}\" me " else "") + "bane hain, dusra rakho"
    }

    /** Pehla khaali: naam ke 3 akshar, phir naam ke hi doosre akshar, phir koi bhi */
    fun suggest(name: String, cats: List<String>, codes: Map<*, *>?, inv: List<Map<String, Any?>>): String {
        val words = name.uppercase().split(Regex("[^A-Z]+")).filter { it.isNotEmpty() }; val s = words.joinToString("")
        if (s.isEmpty()) return ""
        fun tail(w: String) = w.drop(1).filter { it !in "AEIOU" } + w.drop(1).filter { it in "AEIOU" }
        val r = tail(s); val az = 'A'..'Z'
        val list = sequence {
            yield(s.take(3))
            if (words.size > 1) for (x in tail(words[1]) + tail(words[0])) yield("${words[0][0]}${words[1][0]}$x")
            for (i in r.indices) for (j in i + 1 until r.length) yield("${s[0]}${r[i]}${r[j]}")
            for (a in az) yield("${s[0]}${s.getOrElse(1) { 'A' }}$a")
            for (a in az) for (b in az) yield("${s[0]}$a$b")
        }
        return list.firstOrNull { it.length == 3 && why(it, name, cats, codes, inv) == null }.orEmpty()
    }

    /** pakka { } ke andar bhi chalta hai */
    suspend fun read(): Map<*, *>? = (try { Repo.db.collection("settings").document(KEY).bGet().get("value") }
        catch (e: com.google.firebase.firestore.FirebaseFirestoreException) { if (Repo.online()) throw e else Repo.setting(KEY).value }) as? Map<*, *> // bina net aur record bana hi na ho
    /** "" = akshar khaali (merge me chaabi mit-ti nahi) */
    suspend fun put(name: String, code: String) =
        Repo.db.collection("settings").document(KEY).bSet(mapOf("key" to KEY, "value" to (read() ?: emptyMap<String, Any?>()).entries.associate { it.key.toString() to it.value } + (name to code)), com.google.firebase.firestore.SetOptions.merge())
}
