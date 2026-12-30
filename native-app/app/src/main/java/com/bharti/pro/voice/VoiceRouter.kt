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
    /** v190: akela "सेव" phone aksar aise sunta hai. Sirf "सेव करूं?" ke jawab me, aur sirf jab poori baat itni hi ho */
    val saveLike = f("सेब", "सेवा", "शेव", "सेवे", "सेवन", "सेफ", "सव", "साव", "safe", "seb", "sev", "sewa", "shave", "seva")
    val print = f("प्रिंट", "print", "प्रिंटर")
    val yes = f("हां", "हाँ", "हा", "हान", "haan", "han", "ha", "haa", "ok", "okay", "ओके", "ठीक", "theek", "thik", "सही", "sahi", "जी", "ji", "डाल", "डालो", "daalo", "dalo")
    val no = f("नहीं", "नही", "नई", "nahi", "nahin", "na", "ना", "no", "मत", "mat")
    val cancel = f("कैंसिल", "कैंसल", "केंसिल", "cancel", "कैन्सल", "रद्द", "रद", "radd", "रहने", "rehne", "खत्म", "khatam")
    val skip = f("छोड़ो", "छोड़", "छोडो", "chhodo", "chodo", "skip", "बस", "bas", "कुछ", "kuch", "रहने", "rehne")
    val remove = f("हटाओ", "हटा", "hatao", "hata", "निकालो", "nikalo", "डिलीट", "delete", "मिटाओ", "mitao")
    val add = f("जोड़ो", "जोड़", "जोडो", "jodo", "add", "और", "aur", "plus")
    val change = f("करो", "करिए", "कीजिए", "karo", "kar", "बदलो", "badlo", "बदल", "change")
    val all = f("दोनों", "दोनो", "dono", "सब", "सारे", "sab", "sabhi", "सभी", "teeno", "तीनों")

    val cash = f("कैश", "केश", "कैस", "केस", "कॅश", "case", "नकद", "नगद", "cash", "nakad", "nagad", "kash", "galla", "गल्ला", "गल्ले")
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
    /** "बिजली का बिल" / "light bill" / "फोन बिल" = kharche ka bill, bikri nahi */
    private val utility = setOf("बिजली", "लाइट", "light", "bijli", "electric", "फोन", "फ़ोन", "phone", "मोबाइल", "mobile", "नेट", "net", "wifi", "वाईफाई",
        "पानी", "pani", "paani", "गैस", "gas", "रिचार्ज", "recharge", "dth", "केबल", "cable").map { VoiceText.fold(it) }.toSet()

    /**
     * v186: poore vaakya me kaam ka shabd ("500 रुपये का खर्च" me "खर्च" chautha shabd hai). Do alag kaam ke shabd hon to MULTI (poochho).
     * head = sirf pehle itne shabd (kharcha chalte waqt beech me doosra kaam pakadne ke liye 2).
     */
    fun route(text: String, head: Int = 1000): Intent {
        val t = VoiceText.tokens(text).take(head)
        val found = HashSet<Intent>()
        t.forEachIndexed { i, w ->
            val it0 = VoiceWords.intentOf(w) ?: return@forEachIndexed
            // "बिजली का बिल" jaisa bill = kharche ka, jab saath me kharcha bhi bola ho
            if (it0 == Intent.BILL && (t.getOrNull(i - 1) in utility || t.getOrNull(i - 2) in utility)) { found.add(Intent.NONE); return@forEachIndexed }
            found.add(it0)
        }
        val real = found - Intent.NONE
        return when (real.size) { 0 -> Intent.NONE; 1 -> real.first(); else -> Intent.MULTI }
    }

    /** "kaunsa kaam?" ke jawab me */
    fun answer(text: String): Intent = route(text)
}
