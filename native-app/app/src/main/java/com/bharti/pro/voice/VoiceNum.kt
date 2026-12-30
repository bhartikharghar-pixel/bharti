package com.bharti.pro.voice

/**
 * v184 Voice: bole hue ank. "डेढ़ सौ" = 150, "साढ़े तीन हज़ार" = 3500, "ढाई सौ" = 250, "2 हज़ार 500" = 2500,
 * "सवा सौ" = 125, "पौने दो सौ" = 175, "dhai hazaar" = 2500, "1,500" = 1500.
 * Do alag ank saath ho ("150 50") to do alag rakam maante hain.
 */
object VoiceNum {
    /** Vaakya ka ek tukda: ya shabd, ya ank. cur = ank ke saath ₹ / रुपये bola gaya. word1 = akela "एक" (shayad "ek chai") */
    data class Piece(val word: String? = null, val num: Double? = null, val cur: Boolean = false, val word1: Boolean = false)

    private val plain = HashMap<String, Double>().apply {
        VoiceText.HI.forEachIndexed { i, w -> put(VoiceText.fold(w), i.toDouble()) }
        val extra = mapOf(
            "पांच" to 5, "छः" to 6, "छे" to 6, "छै" to 6, "छ" to 6, "नो" to 9, "पंद्रा" to 15, "सोला" to 16, "अठारा" to 18,
            "इक्कावन" to 51, "बयालिस" to 42, "चालिस" to 40, "पचपन" to 55, "निनानवे" to 99, "नवे" to 90,
            "ek" to 1, "do" to 2, "teen" to 3, "tin" to 3, "char" to 4, "chaar" to 4, "panch" to 5, "paanch" to 5, "pach" to 5,
            "chhe" to 6, "che" to 6, "chhah" to 6, "saat" to 7, "sat" to 7, "aath" to 8, "ath" to 8, "nau" to 9, "das" to 10,
            "gyarah" to 11, "gyara" to 11, "barah" to 12, "bara" to 12, "terah" to 13, "tera" to 13, "chaudah" to 14, "chauda" to 14,
            "pandrah" to 15, "pandra" to 15, "solah" to 16, "sola" to 16, "satrah" to 17, "satra" to 17, "atharah" to 18, "athara" to 18,
            "unnis" to 19, "bees" to 20, "bis" to 20, "pachees" to 25, "pachis" to 25, "tees" to 30, "tis" to 30, "pantees" to 35,
            "chalees" to 40, "chalis" to 40, "paintalis" to 45, "pachaas" to 50, "pachas" to 50, "pachpan" to 55, "saath" to 60, "sath" to 60,
            "painsath" to 65, "sattar" to 70, "pachattar" to 75, "assi" to 80, "pachasi" to 85, "nabbe" to 90, "nabbey" to 90,
            "dhai" to 2.5, "dhaai" to 2.5, "ढाई" to 2.5, "dedh" to 1.5, "derh" to 1.5, "डेढ" to 1.5, "डेड" to 1.5,
        )
        extra.forEach { (k, v) -> put(VoiceText.fold(k), v.toDouble()) }
    }
    private val mult = mapOf(
        "सौ" to 100.0, "सो" to 100.0, "sau" to 100.0, "so" to 100.0, "hundred" to 100.0,
        "हजार" to 1000.0, "हज़ार" to 1000.0, "hazar" to 1000.0, "hazaar" to 1000.0, "hajar" to 1000.0, "hajaar" to 1000.0, "thousand" to 1000.0, "k" to 1000.0,
        "लाख" to 100_000.0, "lakh" to 100_000.0, "lac" to 100_000.0, "laakh" to 100_000.0,
        "करोड" to 10_000_000.0, "crore" to 10_000_000.0, "karod" to 10_000_000.0,
    ).mapKeys { VoiceText.fold(it.key) }
    private val delta = mapOf(
        "साढे" to 0.5, "सारे" to 0.5, "sadhe" to 0.5, "saade" to 0.5, "sade" to 0.5, "saadhe" to 0.5, "sarhe" to 0.5,
        "सवा" to 0.25, "sawa" to 0.25, "sava" to 0.25, "पौने" to -0.25, "paune" to -0.25, "pone" to -0.25,
    ).mapKeys { VoiceText.fold(it.key) }
    private val curWords = setOf("₹", "रुपये", "रुपए", "रुपया", "रूपए", "रूपये", "रूपया", "रु", "rs", "rupaye", "rupay", "rupees", "rupee", "rupiya", "rupaiya", "रुपैया", "rupe").map { VoiceText.fold(it) }.toSet()

    fun isCur(w: String) = w in curWords
    fun plainOf(w: String): Double? = w.toDoubleOrNull() ?: plain[w]
    fun isNumWord(w: String) = plainOf(w) != null || mult.containsKey(w) || delta.containsKey(w)

    /** Shabd + ank ke tukde. "so"/"k" jaise chhote Roman shabd sirf ank ke baad hi multiplier maane jaate hain. */
    fun pieces(tokens: List<String>): List<Piece> {
        val out = ArrayList<Piece>()
        var total = 0.0; var cur = 0.0; var has = false; var lastMult = false; var pend = 0.0; var pendOn = false
        var started = false; var onlyEk = true; var count = 0; var big = 0.0
        fun emit() {
            if (started) {
                val v = total + cur
                out.add(Piece(num = v, word1 = onlyEk && count == 1 && v == 1.0))
            }
            total = 0.0; cur = 0.0; has = false; lastMult = false; pend = 0.0; pendOn = false; started = false; onlyEk = true; count = 0; big = 0.0
        }
        for (w in tokens) {
            val pv = plainOf(w)
            val m = mult[w]?.takeIf { !(w == "so" || w == "k" || w == "सो") || started }
            val d = delta[w]
            when {
                pv != null -> {
                    val v = pv + pend; pend = 0.0; pendOn = false
                    if (has && !lastMult) emit()
                    cur += v; has = true; lastMult = false; started = true; count++
                    if (w != "एक" && w != "ek") onlyEk = false
                }
                m != null -> {
                    // v189: "6 हज़ार 4 हज़ार" = do alag rakam, 10,000 nahi
                    if (m >= 1000 && big > 0 && m >= big && has) { val c = cur; cur = 0.0; emit(); cur = c; has = true; count = 1 }
                    if (m >= 1000) big = m
                    started = true
                    if (pendOn && !has) { cur = 1.0 + pend; has = true; pend = 0.0; pendOn = false } // "सवा सौ" = 125
                    if (m == 100.0) { cur = (if (has) cur else 1.0) * 100.0; has = true } else { total += (if (has) cur else 1.0) * m; cur = 0.0; has = false }
                    lastMult = true; onlyEk = false; count++
                }
                d != null -> { if (has && !lastMult) emit(); pend = d; pendOn = true }
                else -> {
                    emit()
                    if (isCur(w)) {
                        // ₹ 150 ya 150 रुपये: pichhla / agla ank rakam hai
                        val last = out.lastOrNull()
                        if (last != null && last.num != null && !last.cur) out[out.size - 1] = last.copy(cur = true, word1 = false)
                        else out.add(Piece(word = w))
                    } else out.add(Piece(word = w))
                }
            }
        }
        emit()
        // "₹ 150": ₹ ke turant baad wala ank bhi rakam
        for (i in 0 until out.size - 1) if (out[i].word != null && isCur(out[i].word!!) && out[i + 1].num != null) out[i + 1] = out[i + 1].copy(cur = true, word1 = false)
        return out.filter { !(it.word != null && isCur(it.word)) }
    }

    /** Pehla ank (jawab me "150" / "डेढ़ सौ") */
    fun first(text: String): Double? = pieces(VoiceText.tokens(text)).firstOrNull { it.num != null }?.num
}
