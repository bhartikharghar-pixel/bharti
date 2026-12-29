package com.bharti.pro.voice

/**
 * v184 Voice: pehle 1-3 shabd se kaam pehchano (Kharcha / Bill / Girvi / Vyapari).
 * Saaf na ho, ya do kaam ke shabd ho, to NONE / MULTI: app khud andaaza laga kar save nahi karti, poochhti hai.
 */
enum class Intent { KHARCHA, BILL, GIRVI, VYAPARI, NONE, MULTI }

object VoiceWords {
    private fun f(vararg w: String) = w.map { VoiceText.fold(it) }.toSet()
    private val kharchPre = f("खर्च", "खरच", "kharch", "kharach", "kharcha", "expense")
    val bill = f("बिल", "bill", "सेल", "sale", "बिक्री", "bikri", "बेचा", "becha", "इनवॉइस", "invoice")
    val girvi = f("गिरवी", "गिरवीं", "girvi", "girwi", "giravi", "गिरवि", "गिर्वी")
    val vyapari = f("व्यापारी", "वैपारी", "बेपारी", "ब्यापारी", "व्यपारी", "vyapari", "vyapaari", "vyopari", "byapari", "bepari", "merchant", "मर्चेंट", "वेपारी")

    val save = f("सेव", "save", "सेफ", "seve")
    val print = f("प्रिंट", "print", "प्रिंटर")
    val yes = f("हां", "हाँ", "हा", "हान", "haan", "han", "ha", "haa", "ok", "okay", "ओके", "ठीक", "theek", "thik", "सही", "sahi", "जी", "ji", "डाल", "डालो", "daalo", "dalo")
    val no = f("नहीं", "नही", "नई", "nahi", "nahin", "na", "ना", "no", "मत", "mat")
    val cancel = f("कैंसिल", "कैंसल", "केंसिल", "cancel", "कैन्सल", "रद्द", "रद", "radd", "रहने", "rehne", "खत्म", "khatam")
    val skip = f("छोड़ो", "छोड़", "छोडो", "chhodo", "chodo", "skip", "बस", "bas", "कुछ", "kuch", "रहने", "rehne")
    val remove = f("हटाओ", "हटा", "hatao", "hata", "निकालो", "nikalo", "डिलीट", "delete", "मिटाओ", "mitao")
    val add = f("जोड़ो", "जोड़", "जोडो", "jodo", "add", "और", "aur", "plus")
    val change = f("करो", "करिए", "कीजिए", "karo", "kar", "बदलो", "badlo", "बदल", "change")
    val all = f("दोनों", "दोनो", "dono", "सब", "सारे", "sab", "sabhi", "सभी", "teeno", "तीनों")

    val cash = f("कैश", "केश", "कैस", "नकद", "नगद", "cash", "nakad", "nagad", "kash", "galla", "गल्ला", "गल्ले")
    val upi = f("यूपीआई", "यूपीआइ", "upi", "gpay", "phonepe", "paytm", "पेटीएम", "ऑनलाइन", "आनलाइन", "online", "बैंक", "bank", "स्कैनर", "scanner", "qr", "क्यूआर", "गूगल", "google", "जीपे")

    /** Kis ka shabd hai: kharcha ke liye "खर्च..." se shuru koi bhi roop (खर्चा, खर्चे, kharche) */
    fun intentOf(w: String): Intent? = when {
        kharchPre.any { w.startsWith(it) } -> Intent.KHARCHA
        w in bill -> Intent.BILL
        w in girvi -> Intent.GIRVI
        w in vyapari -> Intent.VYAPARI
        else -> null
    }

    /** null = koi mode nahi, true = Cash, false = UPI / bank */
    fun modeOf(w: String): Boolean? = when (w) { in cash -> true; in upi -> false; else -> null }
}

object VoiceRouter {
    /** Sirf pehle 3 shabd dekhte hain: "chai ka bill nahi, kharcha" jaisa beech ka shabd galti se kaam na badle */
    fun route(text: String, head: Int = 3): Intent {
        val t = VoiceText.tokens(text).take(head)
        val found = t.mapNotNull { VoiceWords.intentOf(it) }.toSet()
        return when (found.size) { 0 -> Intent.NONE; 1 -> found.first(); else -> Intent.MULTI }
    }

    /** "kaunsa kaam?" ke jawab me: poore chhote jawab me dhoondo */
    fun answer(text: String): Intent = route(text, head = 6)
}
