package com.bharti.pro.voice

/**
 * v184 Voice (bina net): bole hue shabd saaf karna + rakam ko Hindi shabdon me bolna.
 * Phone ka Hindi (hi-IN) sunne wala system zyada tar Devanagari likhta hai ("चाय 150 रुपए कैश"),
 * aur hum haath se likha Hinglish ("chai 150 cash") bhi samajhte hain.
 * Is file me Android ka kuch nahi: computer par kotlinc se jaancha ja sakta hai.
 */
object VoiceText {
    /** ़ (nukta) hatao, ँ -> ं, Devanagari ank -> 0-9, chhote akshar */
    fun fold(s: String): String {
        val b = StringBuilder(s.length)
        for (ch in s.lowercase()) when (ch) {
            '\u093C' -> {}
            '\u0901' -> b.append('\u0902')
            in '\u0966'..'\u096F' -> b.append('0' + (ch - '\u0966'))
            else -> b.append(ch)
        }
        return b.toString()
    }

    private val JOIN = listOf(
        "यू पी आई" to "यूपीआई", "यू पी आइ" to "यूपीआई", "u p i" to "upi", "गूगल पे" to "gpay", "google pay" to "gpay",
        "फोन पे" to "phonepe", "phone pe" to "phonepe", "पेटीएम" to "paytm", "रहने दो" to "रहने", "rehne do" to "rehne", "rahne do" to "rehne",
    )

    /** Bole hue vaakya ke tukde (shabd / ank). ₹, comma wale ank, "150रुपए" sab alag. */
    fun tokens(s: String): List<String> {
        var t = fold(s)
        t = t.replace(Regex("(\\d),(?=\\d)"), "$1")
        t = t.replace("₹", " ₹ ")
        t = t.replace(Regex("(\\d)(?=[\\p{L}])"), "$1 ").replace(Regex("([\\p{L}\\p{M}])(?=\\d)"), "$1 ")
        t = t.replace(Regex("[^\\p{L}\\p{M}\\d.₹\\s]"), " ")
        t = t.replace(Regex("(?<!\\d)\\.|\\.(?!\\d)"), " ")
        t = " " + t.replace(Regex("\\s+"), " ").trim() + " "
        for ((a, b) in JOIN) t = t.replace(" $a ", " $b ")
        return t.trim().split(' ').filter { it.isNotEmpty() }
    }

    /** 0 se 99 tak Hindi ginti (bolne ke liye) */
    val HI = arrayOf(
        "शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ",
        "दस", "ग्यारह", "बारह", "तेरह", "चौदह", "पंद्रह", "सोलह", "सत्रह", "अठारह", "उन्नीस",
        "बीस", "इक्कीस", "बाईस", "तेईस", "चौबीस", "पच्चीस", "छब्बीस", "सत्ताईस", "अट्ठाईस", "उनतीस",
        "तीस", "इकतीस", "बत्तीस", "तैंतीस", "चौंतीस", "पैंतीस", "छत्तीस", "सैंतीस", "अड़तीस", "उनतालीस",
        "चालीस", "इकतालीस", "बयालीस", "तैंतालीस", "चवालीस", "पैंतालीस", "छियालीस", "सैंतालीस", "अड़तालीस", "उनचास",
        "पचास", "इक्यावन", "बावन", "तिरपन", "चौवन", "पचपन", "छप्पन", "सत्तावन", "अट्ठावन", "उनसठ",
        "साठ", "इकसठ", "बासठ", "तिरसठ", "चौंसठ", "पैंसठ", "छियासठ", "सड़सठ", "अड़सठ", "उनहत्तर",
        "सत्तर", "इकहत्तर", "बहत्तर", "तिहत्तर", "चौहत्तर", "पचहत्तर", "छिहत्तर", "सतहत्तर", "अठहत्तर", "उन्यासी",
        "अस्सी", "इक्यासी", "बयासी", "तिरासी", "चौरासी", "पचासी", "छियासी", "सत्तासी", "अट्ठासी", "नवासी",
        "नब्बे", "इक्यानवे", "बानवे", "तिरानवे", "चौरानवे", "पचानवे", "छियानवे", "सत्तानवे", "अट्ठानवे", "निन्यानवे",
    )

    /** 2,35,150 -> "दो लाख पैंतीस हज़ार एक सौ पचास" */
    fun words(n0: Long): String {
        if (n0 == 0L) return HI[0]
        var n = n0
        val p = ArrayList<String>()
        if (n < 0) { p.add("माइनस"); n = -n }
        val cr = n / 10_000_000; n %= 10_000_000
        if (cr > 0) p.add(words(cr) + " करोड़")
        val lk = n / 100_000; n %= 100_000
        if (lk > 0) p.add(HI[lk.toInt()] + " लाख")
        val hz = n / 1000; n %= 1000
        if (hz > 0) p.add(HI[hz.toInt()] + " हज़ार")
        val sa = n / 100; n %= 100
        if (sa > 0) p.add(HI[sa.toInt()] + " सौ")
        if (n > 0) p.add(HI[n.toInt()])
        return p.joinToString(" ")
    }

    fun rupees(a: Long) = words(a) + (if (a == 1L) " रुपया" else " रुपये")
}
