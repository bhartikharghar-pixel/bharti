package com.bharti.pro.voice

/** Bol kar bill ka ek item. price = GST samet poori raqam */
data class SItem(var name: String = "", var metal: String = "", var purity: String = "", var weight: Double? = null, var price: Long? = null, var qty: Int = 1, var code: String = "")

/** Bol kar bana bill (draft). Save yahan se kabhi nahi hota: Naya Bill bhar kar khulta hai, Save aadmi dabata hai. */
class SaleDraft {
    val items = ArrayList<SItem>()
    var cust = ""; var custDone = false; var mobile = ""
    /** Alag se bola paisa (true = Cash, false = UPI) */
    val pays = ArrayList<Pair<Boolean, Long>>()
    /** Poora (ya bacha hua) paisa is tareeke se */
    var full: Boolean? = null
    var credit = false
    /** v190: Cash aur UPI dono bola, par kitna-kitna nahi */
    var split = false
    var balance: Long? = null
    var discount = 0L
    val notes = LinkedHashSet<String>()

    val total: Long get() = items.sumOf { it.price ?: 0L } - discount
    val payKnown get() = !split && (pays.isNotEmpty() || full != null || credit && balance == null)
    fun payments(): List<Pair<Boolean, Long>> {
        val said = pays.sumOf { it.second }; val rest = total - said - (balance ?: 0L); val f = full
        return if (f != null && rest > 0) pays + (f to rest) else pays.toList()
    }
    val paid: Long get() = payments().sumOf { it.second }
}

/**
 * v189 Voice Bill: "बिल रमेश चांदी की पायल 50 ग्राम 6000 कैश" -> grahak, item, wazan, raqam, paisa. Bina net, Android ke bina.
 * Raqam = GST samet poora daam. Jo saaf na ho wo andaaze se nahi bharta, poochta hai.
 */
object VoiceSale {
    private fun f(vararg w: String) = w.map { VoiceText.fold(it) }.toSet()
    private val gold = f("सोना", "सोने", "सोनेकी", "गोल्ड", "sona", "sone", "gold")
    private val silver = f("चांदी", "चाँदी", "चान्दी", "सिल्वर", "chandi", "chaandi", "silver")
    /** bola hua -> bill par naam + pakki dhaatu ("" = poochho) */
    private val names: Map<String, Pair<String, String>> = HashMap<String, Pair<String, String>>().apply {
        fun a(n: String, m: String, vararg w: String) = w.forEach { put(VoiceText.fold(it), n to m) }
        a("Payal", "Silver", "पायल", "पायलें", "पाजेब", "payal", "paayal", "pajeb")
        a("Bichiya", "Silver", "बिछिया", "बिछुआ", "बिछिये", "जोड़वी", "bichiya", "bichhiya", "bichiyaa", "jodvi")
        a("Kamarband", "Silver", "कमरबंद", "कमरबंध", "kamarband")
        a("Mangalsutra", "Gold", "मंगलसूत्र", "मंगळसूत्र", "mangalsutra")
        a("Ring", "", "अंगूठी", "अंगुठी", "अंगूठियां", "रिंग", "anguthi", "angoothi", "ring")
        a("Chain", "", "चेन", "चैन", "chain", "chen")
        a("Earring", "", "इयररिंग", "ईयररिंग", "इयरिंग", "earring", "earrings")
        a("Jhumka", "", "झुमका", "झुमके", "झुमकी", "jhumka", "jhumke", "jhumki")
        a("Bali", "", "बाली", "बालियां", "bali", "baali")
        a("Tops", "", "टॉप्स", "टॉप", "टाप्स", "tops")
        a("Necklace", "", "हार", "नेकलेस", "haar", "necklace")
        a("Kangan", "", "कंगन", "kangan")
        a("Bangle", "", "चूड़ी", "चूड़ियां", "चूड़ा", "बैंगल", "बांगड़ी", "chudi", "choodi", "bangle", "bangles", "bangdi")
        a("Kada", "", "कड़ा", "कड़े", "kada")
        a("Nath", "", "नथ", "नथनी", "nath", "nathni")
        a("Nose Pin", "", "नोजपिन", "nosepin")
        a("Pendant", "", "पेंडेंट", "पेंडल", "पैंडेंट", "लॉकेट", "लाकेट", "pendant", "pendal", "locket")
        a("Bracelet", "", "ब्रेसलेट", "bracelet")
        a("Coin", "", "सिक्का", "सिक्के", "कॉइन", "coin", "sikka")
        a("Maang Tikka", "", "टीका", "मांगटीका", "tika", "tikka")
        a("Mala", "", "माला", "mala")
        a("Set", "", "सेट", "set")
        a("Murti", "", "मूर्ति", "murti")
        a("Glass", "", "गिलास", "ग्लास", "gilas", "glass")
        a("Katori", "", "कटोरी", "katori")
        a("Chammach", "", "चम्मच", "chammach")
    }
    private val gram = f("ग्राम", "ग्रॅम", "ग्राम्स", "ग्रा", "gram", "grams", "gm", "gms", "g")
    private val milli = f("मिली", "मिलीग्राम", "मिग्रा", "mili", "milligram", "mg")
    private val tola = f("तोला", "तोले", "tola", "tole")
    private val karat = f("कैरेट", "कैरट", "केरेट", "केरट", "कैरेट्स", "कारेट", "carat", "karat", "ct", "kt", "k", "के")
    private val point = f("पॉइंट", "पॉईंट", "प्वाइंट", "पाइंट", "दशमलव", "point")
    private val due = f("बाकी", "बाक़ी", "उधार", "उधारी", "baki", "baaki", "udhar", "udhaar", "udhari")
    private val credW = f("उधार", "उधारी", "udhar", "udhaar", "udhari")
    private val disc = f("डिस्काउंट", "छूट", "discount", "chhoot")
    private val totalW = f("टोटल", "कुल", "total", "kul")
    private val making = f("मेकिंग", "मजदूरी", "मजूरी", "बनवाई", "making", "majduri", "भाव", "रेट", "bhav", "rate")
    private val old = f("पुराना", "पुरानी", "पुराने", "purana", "purani", "purane")
    private val custMark = f("ग्राहक", "कस्टमर", "नाम", "grahak", "customer", "naam")
    private val ko = f("को", "ko", "ने", "ne")
    private val sep = f("और", "aur", "तथा", "plus", "एवं")
    private val verbDo = f("लिख", "कर", "डाल", "दे", "जोड़", "बना", "लगा", "खोल", "likh", "kar", "daal", "dal", "de", "bana", "khol")
    private val openW = f("खोलो", "खोल", "खोलिए", "खोलें", "भरो", "भर", "बनाओ", "बना", "kholo", "khol", "bharo", "banao", "bana", "open")
    private val filler = f(
        "का", "की", "के", "को", "ने", "में", "मे", "से", "है", "हैं", "था", "थी", "लिखो", "लिख", "डालो", "करो", "कर", "वाला", "वाले", "वाली", "लिए", "दिया", "दिए", "दी", "लिया", "ली", "लिए",
        "गया", "गई", "हुआ", "हुई", "भाई", "जी", "अभी", "आज", "पैसा", "पैसे", "पेमेंट", "मोड", "नया", "नई", "एंट्री", "वजन", "वज़न", "वेट", "रकम", "कीमत", "दाम", "नंबर", "मोबाइल", "फोन", "पर", "बस", "यह", "ये", "एक", "पीस", "नग", "जोड़ी", "जोड़", "वो", "हम", "हमने", "मैंने", "गए", "मिला", "मिले", "समेत", "जीएसटी", "सही", "बदलो", "ठीक", "हो", "दोनों", "दोनो", "आधा", "आधे", "फिर", "बोला", "मिलाकर",
        "ka", "ki", "ke", "ko", "ne", "me", "mein", "se", "hai", "likho", "likh", "daalo", "dalo", "karo", "kar", "wala", "wale", "wali", "liye", "diya", "liya", "li", "di", "gaya", "bhai", "ji", "aaj", "abhi",
        "paisa", "paise", "payment", "naya", "nayi", "entry", "wajan", "vajan", "weight", "raqam", "rakam", "kimat", "daam", "number", "mobile", "phone", "par", "bas", "ye", "piece", "pcs", "jodi", "gst", "mila", "badlo", "ho", "dono", "aadha", "adha",
    )

    fun wantsOpen(text: String) = VoiceText.tokens(text).let { t -> t.isNotEmpty() && t.all { it in openW || it in VoiceWords.yes || it in VoiceWords.save || it in VoiceWords.bill || it in filler || it == "दो" || it == "do" } && t.any { it in openW || it in VoiceWords.yes || it in VoiceWords.save } }

    /** Ek vaakya me jo bhi mila */
    private class Got {
        val items = ArrayList<SItem>()
        val bare = ArrayList<Long>(); val bound = ArrayList<Pair<Boolean, Long>>()
        /** kai tareeke bina rakam ke: dono */
        var both = false
        var lone: Boolean? = null; var rest: Boolean? = null; var credit = false
        var balance: Long? = null; var discount: Long? = null; var total: Long? = null
        val name = ArrayList<String>(); var marked = false; var mobile = ""
        val notes = ArrayList<String>()
        /** kai item: item ke saath bola paisa hi uska daam */
        var priceMode: Boolean? = null
        /** ek tareeke ki rakam boli, doosra tareeka bina rakam */
        var other: Boolean? = null
    }

    private fun scan(text: String): Got {
        val g = Got()
        // stock ka code sirf jab chipka hua likha ho: RNG11
        val codes = Regex("(?<![A-Za-z0-9])[A-Za-z]{2,5}-?\\d{1,6}(?![A-Za-z0-9])").findAll(text).map { it.value }.toList()
        var src = text; codes.forEach { src = src.replace(it, " ") }
        var t = VoiceText.tokens(src).toMutableList()
        // 10 ank ka mobile (98765 43210 bhi)
        run {
            var i = 0
            while (i < t.size) {
                var j = i; var s = ""
                while (j < t.size && t[j].all { it.isDigit() } && s.length < 10) { s += t[j]; j++ }
                if (s.length == 10 && s[0] in '6'..'9') { g.mobile = s; t = (t.subList(0, i) + t.subList(j, t.size)).toMutableList(); break }
                i++
            }
        }
        // "5 पॉइंट 4" = 5.4
        run {
            val o = ArrayList<String>(); var i = 0
            while (i < t.size) {
                val b = t.getOrNull(i + 2)?.let { x -> if (x.all { it.isDigit() }) x else VoiceNum.plainOf(x)?.takeIf { it == Math.floor(it) }?.toInt()?.toString() }
                val a = VoiceNum.plainOf(t[i])?.takeIf { it == Math.floor(it) }
                if (a != null && t.getOrNull(i + 1) in point && b != null) { o.add("${a.toInt()}.$b"); i += 3 } else { o.add(t[i]); i++ }
            }
            t = o
        }
        // Purity: "22 कैरेट", 916, 925
        var purity = ""
        run {
            val o = ArrayList<String>(); var i = 0
            while (i < t.size) {
                val v = VoiceNum.plainOf(t[i]); val nx = t.getOrNull(i + 1); val unit = nx != null && (nx in gram || VoiceNum.isCur(nx))
                val isK = v != null && v in setOf(14.0, 18.0, 20.0, 22.0, 23.0, 24.0) && nx in karat
                val p = when { isK -> "${v!!.toInt()}K"; t[i] == "916" && !unit -> "22K"; (t[i] == "925" || t[i] == "92.5") && !unit -> "92.5"; else -> "" }
                if (p.isNotEmpty()) {
                    // pichhle item ki purity; item abhi aana ho to agle ki (neeche)
                    o.add("\u0002$p"); if (purity.isEmpty()) purity = p; i += if (isK) 2 else 1
                } else { o.add(t[i]); i++ }
            }
            t = o
        }
        // Purana maal is raste se nahi: us tukde ko chhodo, note do
        run {
            val i = t.indexOfFirst { it in old }
            if (i >= 0) {
                var j = i; while (j < t.size && t[j] !in sep) j++
                t = (t.subList(0, i) + t.subList(j, t.size)).toMutableList()
                g.notes.add("Purana maal bola tha: Old Gold se khud jodo")
            }
        }
        val clean = ArrayList<String>()
        for ((i, w) in t.withIndex()) {
            if ((w == "दो" || w == "do") && t.getOrNull(i - 1) in verbDo) continue
            if (VoiceWords.intentOf(w) == Intent.BILL) continue
            clean.add(w)
        }
        val ps = VoiceNum.pieces(clean)
        val used = BooleanArray(ps.size)
        fun w(i: Int) = ps.getOrNull(i)?.word
        fun n(i: Int) = ps.getOrNull(i)?.num
        // ank + ikaai
        val wt = HashMap<Int, Double>()
        for (i in ps.indices) {
            val v = n(i) ?: continue
            when (w(i + 1)) {
                in gram -> { var x = v; used[i] = true; used[i + 1] = true
                    if (n(i + 2) != null && w(i + 3) in milli) { x += n(i + 2)!! / 1000; used[i + 2] = true; used[i + 3] = true }
                    if (x > 0) wt[i] = x }
                in milli -> if (!used[i]) { used[i] = true; used[i + 1] = true; if (v > 0) wt[i] = v / 1000 }
                in tola -> { used[i] = true; used[i + 1] = true; g.notes.add("Wazan tola me bola tha, gram me likho") }
                else -> {}
            }
        }
        // chhoot / total / making-bhav wala ank
        for (i in ps.indices) {
            val x = w(i) ?: continue
            val k = when { n(i + 1) != null && !used[i + 1] -> i + 1; x in disc && i > 0 && n(i - 1) != null && !used[i - 1] -> i - 1; else -> -1 }
            when (x) {
                in disc -> { used[i] = true; if (k >= 0) { used[k] = true; g.discount = Math.round(n(k)!!) } }
                in totalW -> { used[i] = true; if (k > i) { used[k] = true; g.total = Math.round(n(k)!!) } }
                in making -> { used[i] = true; if (k > i) { used[k] = true; g.notes.add("$x ${VoiceText.words(Math.round(n(k)!!))} bola tha: making / bhav bill me khud dekho") } }
                else -> {}
            }
        }
        // baaki / udhaar
        for (i in ps.indices) {
            val x = w(i) ?: continue
            if (x !in due || used[i]) continue
            used[i] = true
            var a = i + 1; while (w(a) in due) { used[a] = true; if (w(a) in credW) g.credit = true; a++ } // "बाकी उधार"
            when {
                i > 0 && n(i - 1) != null && !used[i - 1] -> { used[i - 1] = true; g.balance = Math.round(n(i - 1)!!); g.credit = true }
                n(a) != null && !used[a] && VoiceWords.modeOf(w(a + 1) ?: "") == null -> { used[a] = true; g.balance = Math.round(n(a)!!); g.credit = true }
                w(a)?.let { VoiceWords.modeOf(it) } != null -> { g.rest = VoiceWords.modeOf(w(a)!!); used[a] = true }
                n(a) != null -> {} // "बाकी 2000 यूपीआई": neeche paisa ban jayega
                else -> g.credit = true
            }
        }
        // ginti: "2 पायल"
        val qty = HashMap<Int, Int>()
        for (i in ps.indices) if (n(i) != null && !used[i] && !ps[i].cur) {
            val nx = w(i + 1); val v = n(i)!!
            if (nx != null && (nx in names || nx in gold && w(i + 2) == null || nx in silver && w(i + 2) == null) && v <= 20 && v == Math.floor(v) && v >= 1) { used[i] = true; qty[i + 1] = v.toInt() }
            else if (ps[i].word1) used[i] = true
        }
        // Cash / UPI: turant pehle wala ank, warna turant baad wala
        val mode = HashMap<Int, Boolean>()
        for (i in ps.indices) {
            val m = w(i)?.let { VoiceWords.modeOf(it) } ?: continue
            if (used[i]) continue
            used[i] = true
            var p = i - 1; while (p >= 0 && ps[p].word?.let { it in filler } == true) p--
            when {
                p >= 0 && n(p) != null && !used[p] && p !in mode -> mode[p] = m
                n(i + 1) != null && !used[i + 1] -> mode[i + 1] = m
                else -> { if (g.lone != null && g.lone != m) g.both = true; g.lone = m }
            }
        }
        // tukde ("और" se)
        val segs = ArrayList<IntRange>(); var s0 = 0
        for (i in ps.indices) if (w(i) in sep) { segs.add(s0 until i); s0 = i + 1; used[i] = true }
        segs.add(s0 until ps.size)
        var firstThing = Int.MAX_VALUE
        for (i in ps.indices) if (n(i) != null || w(i)?.let { it in names || it in gold || it in silver || it.startsWith("\u0002") } == true) { firstThing = i; break }
        // grahak: "को" se pehle, "ग्राहक / नाम" ke baad, ya item se pehle wale anjaan shabd
        val nameAt = HashSet<Int>()
        fun free(i: Int): Boolean { val x = w(i) ?: return false; return i in ps.indices && !used[i] && x !in names && x !in gold && x !in silver && x !in filler && x !in sep && x !in custMark && x !in karat && !x.startsWith("\u0002") && x !in openW && VoiceWords.modeOf(x) == null && x.any { it.isLetter() } }
        for (i in ps.indices) {
            if (w(i) in ko) { var p = i - 1; while (p >= 0 && w(p) in f("भाई", "जी", "bhai", "ji")) p--; while (p >= 0 && free(p)) { nameAt.add(p); p-- }; if (nameAt.isNotEmpty()) g.marked = true }
            if (w(i) in custMark) { var p = i + 1; while (p < ps.size && w(p) in filler) p++; while (free(p)) { nameAt.add(p); g.marked = true; p++ } }
        }
        if (nameAt.isEmpty()) for (i in ps.indices) if (i < firstThing && free(i)) nameAt.add(i)
        nameAt.sorted().forEach { g.name.add(w(it)!!); used[it] = true }
        // items
        val nums = ps.indices.filter { n(it) != null && !used[it] }
        val taken = HashSet<Int>()
        class Seg(val item: SItem, val r: IntRange)
        val got = ArrayList<Seg>()
        for (r in segs) {
            val itSeg = SItem(); var has = false; var metal = ""; val extra = ArrayList<String>()
            for (i in r) {
                val x = w(i)
                if (i in wt) { itSeg.weight = wt[i]; has = true }
                if (x == null) continue
                when {
                    x in names -> { val nm = names[x]!!; if (itSeg.name.isEmpty()) itSeg.name = nm.first else if (!itSeg.name.contains(nm.first)) itSeg.name += " " + nm.first; if (itSeg.metal.isEmpty()) itSeg.metal = nm.second; qty[i]?.let { itSeg.qty = it }; has = true }
                    x in gold -> { metal = "Gold"; has = true }
                    x in silver -> { metal = "Silver"; has = true }
                    x.startsWith("\u0002") -> { itSeg.purity = x.drop(1); has = true }
                    free(i) -> extra.add(x)
                }
            }
            if (metal.isNotEmpty()) itSeg.metal = metal
            if (itSeg.purity == "92.5" && itSeg.metal.isEmpty()) itSeg.metal = "Silver"
            if (itSeg.purity.endsWith("K") && itSeg.metal.isEmpty()) itSeg.metal = "Gold"
            // "सोने की <anjaan>" : wahi item ka naam
            if (itSeg.name.isEmpty() && metal.isNotEmpty() && extra.isNotEmpty()) itSeg.name = extra.joinToString(" ") { VoiceName.roman(it) }
            if (has) got.add(Seg(itSeg, r))
        }
        codes.forEachIndexed { k, c -> val x = got.getOrNull(k)?.item; if (x != null && x.code.isEmpty()) x.code = c.uppercase() else got.add(Seg(SItem(code = c.uppercase()), IntRange.EMPTY)) }
        if (got.size > 1) for (sg in got) {
            val k = nums.firstOrNull { it in sg.r && it !in taken } ?: continue
            taken.add(k); sg.item.price = Math.round(n(k)!!); mode[k]?.let { g.priceMode = it }
        }
        for (k in nums) if (k !in taken) { val v = Math.round(n(k)!!); if (v > 0) { val m = mode[k]; if (m != null) g.bound.add(m to v) else g.bare.add(v) } }
        for (sg in got) if (sg.item.purity in setOf("14K", "20K", "23K")) { g.notes.add("Purity ${sg.item.purity} boli thi: bill me khud badlo"); sg.item.purity = "" }
        g.items.addAll(got.map { it.item })
        // "4000 यूपीआई और कैश": baaki doosre tareeke se
        val b1 = g.bound.singleOrNull()
        if (b1 != null && g.lone != null && g.lone != b1.first && g.rest == null) g.other = g.lone
        return g
    }

    private fun nameOf(g: Got) = g.name.joinToString(" ")

    /** Pehla vaakya -> draft */
    fun parse(text: String): SaleDraft {
        val g = scan(text); val d = SaleDraft()
        d.items.addAll(g.items); d.cust = nameOf(g); d.mobile = g.mobile; d.custDone = d.cust.isNotBlank() || d.mobile.isNotBlank()
        d.discount = g.discount ?: 0; d.notes.addAll(g.notes); d.credit = g.credit; d.balance = g.balance
        if (d.items.isEmpty() && (g.bare.isNotEmpty() || g.bound.isNotEmpty() || g.total != null)) d.items.add(SItem())
        if (d.items.size == 1) {
            val it = d.items[0]; val paidSum = g.bound.sumOf { b -> b.second }
            val b = if (g.total != null) listOf(g.total!!) else g.bare
            when {
                b.size == 1 && paidSum <= b[0] -> { it.price = b[0]; d.pays.addAll(g.bound); d.split = g.both && g.bound.isEmpty() || g.other != null && paidSum >= b[0]; if (d.split) d.pays.clear() else d.full = g.rest ?: g.other ?: g.lone.takeIf { g.bound.isEmpty() } }
                b.isNotEmpty() -> d.full = null // do khule ank ya paisa daam se zyada: poochho
                g.bound.size == 1 && g.balance == null && !g.credit && g.rest == null -> { it.price = g.bound[0].second; if (g.other != null) d.split = true else d.full = g.bound[0].first }
                g.bound.size == 1 && (g.credit && g.balance == null || g.rest != null) -> { d.pays.addAll(g.bound); d.full = g.rest } // "4000 कैश बाकी उधार": daam nahi bola
                g.bound.isNotEmpty() -> { it.price = paidSum + (g.balance ?: 0); d.pays.addAll(g.bound) }
                else -> if (g.both) d.split = true else d.full = g.lone
            }
        } else if (d.items.size > 1) {
            d.pays.addAll(g.bound)
            if (g.bound.isEmpty() && (g.both || g.priceMode != null && g.lone != null && g.lone != g.priceMode)) d.split = true
            else d.full = g.rest ?: g.other ?: (g.priceMode ?: g.lone).takeIf { g.bound.isEmpty() }
            if (g.bare.isNotEmpty()) d.notes.add("Ye raqam samajh nahi aayi: " + g.bare.joinToString(", ") { "₹$it" })
        }
        return d
    }

    fun empty(d: SaleDraft) = d.items.isEmpty() && d.cust.isBlank() && d.mobile.isBlank()

    sealed class Miss { object Item : Miss(); data class Metal(val i: Int) : Miss(); data class Weight(val i: Int) : Miss(); data class Price(val i: Int) : Miss(); object Pay : Miss(); object Split : Miss(); object Left : Miss(); object Cust : Miss() }

    fun missing(d: SaleDraft): Miss? {
        if (d.items.isEmpty()) return Miss.Item
        d.items.forEachIndexed { i, x ->
            if (x.code.isEmpty()) {
                if (x.name.isBlank()) return if (i == 0) Miss.Item else { x.name = "Item"; Miss.Metal(i).takeIf { x.metal.isEmpty() } ?: return@forEachIndexed }
                if (x.metal.isEmpty()) return Miss.Metal(i)
                if (x.weight == null) return Miss.Weight(i)
            }
            if (x.price == null) return Miss.Price(i)
        }
        if (d.split) return Miss.Split
        if (!d.payKnown) return Miss.Pay
        if (!d.credit && d.full == null && d.total > d.paid) return Miss.Left // chupchap udhaar nahi
        return if (d.custDone) null else Miss.Cust
    }

    private fun hi(x: SItem) = (if (x.qty > 1) VoiceText.words(x.qty.toLong()) + " " else "") + x.name.ifBlank { x.code }.ifBlank { "आइटम" }

    fun question(d: SaleDraft, m: Miss): String = when (m) {
        is Miss.Item -> "क्या बेचा? जैसे सोने की अंगूठी।"
        is Miss.Metal -> "${hi(d.items[m.i])} सोने की या चांदी की?"
        is Miss.Weight -> "${hi(d.items[m.i])} का वज़न कितने ग्राम?"
        is Miss.Price -> "${hi(d.items[m.i])} के कितने रुपये, जीएसटी समेत?"
        is Miss.Pay -> if (d.balance != null) "जो पैसा मिला वो कैश या यूपीआई?" else "पैसा कैश, यूपीआई, या उधार?"
        is Miss.Split -> "कुल ${VoiceText.rupees(d.total)}। कैश कितना, यूपीआई कितना?"
        is Miss.Left -> "बाकी ${VoiceText.rupees(d.total - d.paid)} उधार, कैश या यूपीआई?"
        is Miss.Cust -> "ग्राहक का नाम?"
    }

    /** Sawaal ka jawab. false = kaam ki baat nahi mili */
    fun answer(d: SaleDraft, m: Miss, text: String): Boolean {
        val g = scan(text)
        fun money(): Long? = (listOfNotNull(g.total) + g.bare + g.bound.map { it.second }).singleOrNull()
        fun modeOnly() = if (g.credit || g.both || g.other != null) null else g.bound.singleOrNull()?.first ?: g.lone
        return when (m) {
            is Miss.Item -> {
                val x = g.items.firstOrNull()
                val nm = x?.name?.ifBlank { null } ?: g.name.takeIf { x?.code.isNullOrEmpty() && it.isNotEmpty() }?.joinToString(" ") { VoiceName.roman(it) }
                if (nm == null && x?.code.isNullOrEmpty()) return false
                if (d.items.isEmpty()) d.items.add(SItem())
                val o = d.items[0]; o.name = nm ?: ""; if (x != null) over(o, x)
                if (o.price == null) o.price = money()
                if (!d.payKnown) d.full = modeOnly()
                true
            }
            is Miss.Metal -> { val x = g.items.firstOrNull { it.metal.isNotEmpty() } ?: return false; d.items[m.i].metal = x.metal; if (x.purity.isNotEmpty()) d.items[m.i].purity = x.purity; true }
            is Miss.Weight -> { val v = g.items.firstOrNull { it.weight != null }?.weight ?: VoiceNum.pieces(VoiceText.tokens(text)).filter { it.num != null }.singleOrNull()?.num; if (v == null || v <= 0) return false; d.items[m.i].weight = v; true }
            is Miss.Price -> { val v = money() ?: return false; if (v <= 0) return false; d.items[m.i].price = v; if (!d.payKnown) d.full = modeOnly(); true }
            is Miss.Pay -> pay(d, g, text)
            is Miss.Split -> {
                val b = g.bound; val n = g.bare
                val ok = when {
                    b.isEmpty() && n.size == 1 && n[0] <= d.total -> { d.pays.clear(); d.pays.add(true to n[0]); d.full = false; true } // akeli rakam = Cash (pehle wahi poocha), baaki UPI; readback me sunai deta hai
                    b.isEmpty() && n.size == 2 && n[0] + n[1] == d.total -> { d.pays.clear(); d.pays.add(true to n[0]); d.pays.add(false to n[1]); d.full = null; true }
                    b.isEmpty() && n.isEmpty() && !g.both && g.lone != null -> { d.pays.clear(); d.full = g.lone; true } // "सब कैश"
                    n.isEmpty() && b.size == 1 && b[0].second <= d.total -> { d.pays.clear(); d.pays.addAll(b); d.full = if (g.credit) null else !b[0].first; d.credit = g.credit; d.balance = null; true }
                    n.isEmpty() && b.size > 1 -> { d.pays.clear(); d.pays.addAll(b); d.full = g.rest; d.credit = g.credit; d.balance = null; true }
                    n.isEmpty() && b.isEmpty() && g.credit -> { d.pays.clear(); d.full = null; d.credit = true; d.balance = g.balance; true }
                    else -> false
                }
                if (ok) d.split = false
                ok
            }
            is Miss.Left -> {
                val m1 = g.rest ?: g.lone; val left = d.total - d.paid
                when {
                    g.bare.isNotEmpty() || g.both -> false
                    g.bound.isNotEmpty() -> { if (g.bound.sumOf { it.second } == d.total) d.pays.clear(); d.pays.addAll(g.bound); if (g.bound.sumOf { it.second } > left && d.paid > d.total) { repeat(g.bound.size) { d.pays.removeAt(d.pays.size - 1) }; false } else { if (g.credit) d.credit = true; true } }
                    m1 != null -> { d.full = m1; true }
                    g.credit || VoiceText.tokens(text).any { it in VoiceWords.yes } -> { d.credit = true; true }
                    else -> false
                }
            }
            is Miss.Cust -> {
                val t = VoiceText.tokens(text)
                // v190: naam ke sawaal par paisa bola = paisa, naam nahi
                if (g.bound.isNotEmpty() || g.lone != null || g.both || g.credit) {
                    if (!pay(d, g, text)) return false
                    if (g.name.isNotEmpty()) { d.cust = nameOf(g); d.custDone = true }
                    if (g.mobile.isNotEmpty()) { d.mobile = g.mobile; d.custDone = true }
                    return true
                }
                if (t.all { it in VoiceWords.yes }) return false
                val nm = t.filter { it !in filler && it !in custMark && it !in VoiceWords.skip && VoiceNum.plainOf(it) == null && it.any { c -> c.isLetter() } }
                if (g.mobile.isNotEmpty()) d.mobile = g.mobile
                if (nm.isNotEmpty()) d.cust = nm.joinToString(" ")
                if (nm.isEmpty() && g.mobile.isEmpty() && t.none { it in VoiceWords.skip || it in VoiceWords.no }) return false
                d.custDone = true; true
            }
        }
    }

    private fun over(o: SItem, x: SItem) {
        if (x.name.isNotBlank()) o.name = x.name
        if (x.metal.isNotEmpty()) o.metal = x.metal
        if (x.purity.isNotEmpty()) o.purity = x.purity
        if (x.weight != null) o.weight = x.weight
        if (x.code.isNotEmpty()) o.code = x.code
        if (x.qty > 1) o.qty = x.qty
        if (o.metal == "Silver" && o.purity.endsWith("K") || o.metal == "Gold" && o.purity == "92.5") o.purity = ""
    }

    private val dono = f("दोनों", "दोनो", "dono", "आधा", "आधे", "aadha", "adha")
    private fun pay(d: SaleDraft, g: Got, text: String): Boolean {
        val mode = g.rest ?: g.lone
        if (g.bare.isNotEmpty() && g.bound.isNotEmpty()) return false // v190: koi rakam samajh nahi aayi: dobara poochho, udhaar me mat daalo
        if (g.both && g.bound.isEmpty() || mode == null && g.bound.isEmpty() && VoiceText.tokens(text).any { it in dono } || g.other != null && g.bound[0].second >= d.total) {
            d.split = true; d.pays.clear(); d.full = null; d.credit = false; d.balance = null; return true
        }
        if (g.bound.isEmpty() && mode == null && !g.credit) return false
        if (g.bound.isNotEmpty()) { d.pays.clear(); d.pays.addAll(g.bound); d.full = g.rest ?: g.other; d.balance = null; d.credit = g.credit }
        else if (mode != null) { d.pays.clear(); d.full = mode; d.credit = g.credit; d.balance = g.balance ?: d.balance.takeIf { _ -> d.balance != null && g.balance == null && !g.credit } }
        else { d.pays.clear(); d.full = null; d.credit = true; d.balance = g.balance }
        d.split = false
        return true
    }

    /** Readback ke baad: "5000 करो", "वज़न 40 ग्राम", "यूपीआई करो", "नाम सुरेश", "पायल हटाओ", "और झुमका ... जोड़ो" */
    fun edit(d: SaleDraft, text: String): VoiceKharcha.Edit {
        val t = VoiceText.tokens(text); if (t.isEmpty()) return VoiceKharcha.Edit.NOTHING
        val g = scan(text)
        if (t.first() in VoiceWords.add && g.items.any { it.name.isNotBlank() || it.code.isNotEmpty() }) {
            if (g.items.size == 1 && g.items[0].price == null) g.items[0].price = (g.bare + g.bound.map { it.second }).singleOrNull()
            d.items.addAll(g.items.filter { it.name.isNotBlank() || it.code.isNotEmpty() }); d.notes.addAll(g.notes); return VoiceKharcha.Edit.ADDED
        }
        if (g.total == null && g.bare.isNotEmpty() && g.bound.isNotEmpty()) return VoiceKharcha.Edit.NOTHING // v190
        val x = g.items.firstOrNull()
        val at = if (x != null && x.name.isNotBlank()) d.items.indices.filter { d.items[it].name == x.name } else emptyList()
        val target = if (at.size == 1) d.items[at[0]] else if (d.items.size == 1) d.items[0] else null
        if (t.any { it in VoiceWords.remove }) { if (at.size != 1) return VoiceKharcha.Edit.NOTHING; d.items.removeAt(at[0]); return VoiceKharcha.Edit.REMOVED }
        var ch = false
        if (x != null) { if (target == null) return VoiceKharcha.Edit.NOTHING; over(target, x); ch = true }
        val price = g.total ?: g.bare.singleOrNull() ?: if (at.size == 1 && d.items.size > 1) x?.price else null
        if (price != null) { if (target == null) return VoiceKharcha.Edit.NOTHING; target.price = price; ch = true }
        if (g.discount != null) { d.discount = g.discount!!; ch = true }
        if (pay(d, g, text)) ch = true
        if (g.marked && g.name.isNotEmpty()) { d.cust = nameOf(g); d.mobile = g.mobile; d.custDone = true; ch = true } else if (g.mobile.isNotEmpty()) { d.mobile = g.mobile; ch = true }
        d.notes.addAll(g.notes)
        return if (ch) VoiceKharcha.Edit.CHANGED else VoiceKharcha.Edit.NOTHING
    }

    fun gm(w: Double): String = java.math.BigDecimal(w).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    private fun purityHi(x: SItem) = if (x.metal == "Silver") (if (x.purity == "92.5") "चांदी साढ़े बानवे" else "चांदी") else "सोना " + VoiceText.words((x.purity.dropLast(1).toLongOrNull() ?: 22L)) + " कैरेट"

    /** "रमेश। Payal, चांदी, 50 ग्राम, छह हज़ार रुपये। पूरा पैसा कैश। बिल खोलूं?" */
    fun readback(d: SaleDraft): String {
        val sb = StringBuilder()
        sb.append(if (d.cust.isBlank()) (if (d.mobile.isBlank()) "ग्राहक का नाम नहीं। " else "") else "ग्राहक ${d.cust}। ")
        for (x in d.items) {
            sb.append(hi(x))
            if (x.code.isEmpty()) sb.append(", ").append(purityHi(x)).append(", ").append(gm(x.weight ?: 0.0)).append(" ग्राम")
            sb.append(", ").append(VoiceText.rupees(x.price ?: 0)).append("। ")
        }
        if (d.discount > 0) sb.append("छूट ").append(VoiceText.rupees(d.discount)).append("। ")
        if (d.items.size > 1 || d.discount > 0) sb.append("कुल ").append(VoiceText.rupees(d.total)).append("। ")
        val p = d.payments(); val left = d.total - d.paid
        when {
            p.isEmpty() -> sb.append("पूरा उधार। ")
            p.size == 1 && left == 0L -> sb.append("पूरा पैसा ").append(if (p[0].first) "कैश। " else "यूपीआई। ")
            else -> {
                p.forEach { sb.append(VoiceText.rupees(it.second)).append(if (it.first) " कैश। " else " यूपीआई। ") }
                if (left > 0) sb.append("बाकी उधार ").append(VoiceText.rupees(left)).append("। ") else if (left < 0) sb.append(VoiceText.rupees(-left)).append(" ज़्यादा मिला। ")
            }
        }
        sb.append("बिल खोलूं?")
        return sb.toString()
    }

    /** Screen ke dabbe ki lines */
    fun lines(d: SaleDraft): List<Pair<String, String>> {
        val o = ArrayList<Pair<String, String>>()
        fun rs(v: Long) = com.bharti.pro.voice.VoiceName.rs(v)
        if (d.cust.isNotBlank() || d.mobile.isNotBlank()) o.add("Grahak" to listOf(d.cust, d.mobile).filter { it.isNotBlank() }.joinToString(" · "))
        d.items.forEach { x ->
            val a = listOfNotNull(((if (x.qty > 1) "${x.qty} " else "") + x.name).ifBlank { x.code }.ifBlank { "Item ?" }, x.metal.ifBlank { null }?.let { m -> if (m == "Gold") "Gold " + x.purity.ifBlank { "22K" } else "Silver" + if (x.purity.isNotEmpty()) " 92.5%" else "" }, x.weight?.let { gm(it) + " g" })
            o.add(a.joinToString(" · ") to (x.price?.let { rs(it) } ?: "₹ ?"))
        }
        if (d.discount > 0) o.add("Chhoot" to "−" + rs(d.discount))
        if (d.items.isNotEmpty() && d.items.all { it.price != null } && d.payKnown) {
            d.payments().forEach { o.add((if (it.first) "Cash mila" else "UPI mila") to rs(it.second)) }
            (d.total - d.paid).takeIf { it > 0 }?.let { o.add("Baaki (udhaar)" to rs(it)) }
        }
        return o
    }
}

/** Naam: Hindi me suna, app me aksar Angrezi me likha ("रमेश" = "RAMESH") */
object VoiceName {
    private val cons = mapOf('क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h")
    private val vow = mapOf('अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऋ' to "ri")
    private val mat = mapOf('ा' to "aa", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ृ' to "ri")

    private fun raw(w: String): String {
        val s = VoiceText.fold(w); val b = StringBuilder()
        for ((i, c) in s.withIndex()) {
            val nx = s.getOrNull(i + 1)
            when {
                c in cons -> { b.append(cons[c]); if (nx != null && nx !in mat && nx != '्') b.append("a") }
                c in vow -> b.append(vow[c]); c in mat -> b.append(mat[c])
                c == 'ं' -> b.append("n"); c == '्' || c == 'ः' -> {}
                else -> b.append(c)
            }
        }
        return b.toString()
    }
    /** Dikhane / likhne ke liye: "रमेश पाटिल" -> "Ramesh Patil" */
    fun roman(w: String) = w.split(' ').filter { it.isNotBlank() }.joinToString(" ") { x -> raw(x).replace("aa", "a").replaceFirstChar { it.uppercase() } }

    /** Milane ke liye: a hata do, i / u / e / o rakho ("राम" Reema na ban jaye) */
    fun key(w: String): String {
        var s = raw(w).lowercase().filter { it in 'a'..'z' }
        for ((a, b) in listOf("ee" to "i", "oo" to "u", "ai" to "e", "ay" to "e", "au" to "o", "ou" to "o", "sh" to "s", "ph" to "f", "w" to "v", "z" to "j", "ck" to "k", "q" to "k")) s = s.replace(a, b)
        s = s.replace("a", "").replace(Regex("(?<=[kgcjtdbs])h"), "").replace("y", "i")
        return s.replace(Regex("(.)\\1+"), "$1")
    }

    /** Bole hue naam ke saare shabd jis naam me hon, uske number */
    fun <T> find(spoken: String, all: List<T>, name: (T) -> String): List<T> {
        val q = spoken.split(' ').map { key(it) }.filter { it.length >= 2 }
        if (q.isEmpty()) return emptyList()
        return all.filter { d -> val k = name(d).split(Regex("[^\\p{L}\\p{M}]+")).map { key(it) }.toSet(); q.all { it in k } }
    }

    fun rs(v: Long): String { val s = Math.abs(v).toString(); if (s.length <= 3) return "₹" + s
        val h = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed(); return "₹$h,${s.takeLast(3)}" }
}
