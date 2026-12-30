package com.bharti.pro.voice

/** Ek kharcha (bol kar): rakam, kis cheez ka (note), Cash / UPI. null = abhi nahi bola */
class KRow(var amount: Long?, var note: String, var cash: Boolean?) {
    var noteDone = note.isNotBlank()
    val cat: String get() = VoiceKharcha.cat(note)
    fun copy() = KRow(amount, note, cash).also { it.noteDone = noteDone }
}

/**
 * v184 Voice Kharcha: "खर्चा लिखो चाय 150 और पानी 50 कैश" -> do kharche (chai ₹150, paani ₹50, dono Cash).
 * Chhoota khaana = sirf wahi sawaal. Readback ke baad "पानी 60 करो" = sirf wo badle, "पानी हटाओ" = hatao, "और ... जोड़ो" = naya.
 */
object VoiceKharcha {
    private fun f(vararg w: String) = w.map { VoiceText.fold(it) }.toSet()
    private val stop = f(
        "का", "की", "के", "को", "में", "मे", "से", "है", "हैं", "था", "थे", "लिखो", "लिख", "लिखिए", "लिखना", "लिखें", "डालो", "डाल", "डालिए", "करो", "कर", "करना", "करिए",
        "वाला", "वाले", "वाली", "लिए", "लिये", "दिया", "दिए", "दी", "लिया", "गया", "गए", "गई", "हुआ", "हुए", "एंट्री", "entry", "नोट", "note", "भाई", "जी", "अभी", "आज",
        "ka", "ki", "ke", "ko", "me", "mein", "se", "hai", "likho", "likh", "daalo", "dalo", "karo", "kar", "wala", "wale", "wali", "liye", "diya", "liya", "gaya", "hua",
        "bhai", "abhi", "aaj", "mode", "मोड", "पेमेंट", "payment", "दोनों", "दोनो", "dono", "सब", "sab", "सारे", "पैसा", "पैसे", "paisa", "paise", "मैंने", "हमने", "maine",
        "ok", "ओके", "बस", "bas", "किए", "किया", "किये", "kiye", "kiya", "kia", "हो", "गये", "हां", "हाँ", "haan", "और", "aur", "यह", "ये", "ye", "yeh", "है।",
    )
    private val verbBeforeDo = f("लिख", "कर", "डाल", "दे", "जोड़", "बना", "लगा", "likh", "kar", "daal", "dal", "de", "jod", "bana", "laga", "चढ़ा")
    private val sep = f("और", "aur", "तथा", "plus", "फिर", "phir", "then", "एवं", "evam", "साथ")

    private const val SEP = "\u0001s"; private const val CASH = "\u0001c"; private const val UPI = "\u0001u"

    /** Note se category (AiSheets guessCat jaisi, Devanagari ke saath). Naam wahi jo Kharcha me hain. */
    fun cat(note: String): String {
        val n = VoiceText.fold(note)
        fun r(p: String) = Regex(VoiceText.fold(p)).containsMatchIn(n)
        return when {
            r("ghar|home|सब्जी|sabzi|sabji|घर|राशन|ration") -> "Ghar Kharcha"
            r("chai|tea|nasta|nashta|snack|pani|paani|water|coffee|चाय|पानी|नाश्ता|नास्ता|कॉफी|काफी|समोसा|samosa|बिस्कुट|biscuit|दूध|doodh|dudh") -> "Tea & Snacks"
            r("petrol|diesel|पेट्रोल|डीजल|डीज़ल|cng|सीएनजी") -> "Petrol"
            r("rent|bhada|kiraya|किराया|भाड़ा|रेंट") -> "Shop Rent"
            r("bijli|light|electric|बिजली|लाइट|इलेक्ट्रिक") -> "Electricity Bill"
            r("pack|box|thaili|bag|पैक|डिब्बा|डिब्बे|थैली|बैग|बॉक्स") -> "Packaging"
            r("puja|pooja|mandir|agarbatti|फूल|phool|पूजा|मंदिर|अगरबत्ती|प्रसाद|prasad") -> "Puja & Temple"
            else -> "Shop Expense"
        }
    }

    /** Tokens se kharcha wale shabd, "लिख दो" ka "दो", aur stop shabd hatao; aur / mode ko nishaan banao */
    private fun clean(text: String, keepSep: Boolean = true): List<String> {
        val t = VoiceText.tokens(text)
        val o = ArrayList<String>()
        for ((i, w) in t.withIndex()) {
            val prev = if (i > 0) t[i - 1] else ""
            when {
                VoiceWords.intentOf(w) == Intent.KHARCHA -> {}
                (w == "दो" || w == "do") && prev in verbBeforeDo -> {}
                w in sep -> if (keepSep) o.add(SEP)
                VoiceWords.modeOf(w) == true -> o.add(CASH)
                VoiceWords.modeOf(w) == false -> o.add(UPI)
                w in stop -> {}
                else -> o.add(w)
            }
        }
        return o
    }

    private class Acc { val words = ArrayList<String>(); var amt: Double? = null; var cur = false; var cash: Boolean? = null
        fun empty() = words.isEmpty() && amt == null }

    /** Vaakya -> kharche. Ek se zyada mode bole hon to har line ka apna, ek hi mode ho to sab par. */
    fun parse(text: String): List<KRow> {
        val ps = VoiceNum.pieces(clean(text))
        val items = ArrayList<Acc>(); var cur = Acc(); var globalMode: Boolean? = null
        val modes = HashSet<Boolean>()
        fun close() { if (!cur.empty()) items.add(cur); cur = Acc() }
        for ((i, p) in ps.withIndex()) {
            val w = p.word
            when {
                w == SEP -> close()
                w == CASH || w == UPI -> {
                    val m = w == CASH; modes.add(m)
                    when { !cur.empty() -> cur.cash = m; items.isNotEmpty() -> { if (items.last().cash == null) items.last().cash = m else globalMode = m }; else -> globalMode = m }
                }
                w != null -> { if (cur.amt != null) close(); cur.words.add(w) }
                p.num != null -> {
                    // "एक चाय 20": akela "एक" ke baad shabd = ginti nahi, hata do
                    if (p.word1 && ps.getOrNull(i + 1)?.word?.let { it != SEP && it != CASH && it != UPI } == true) continue
                    if (cur.amt != null) close()
                    cur.amt = p.num; cur.cur = p.cur
                }
            }
        }
        close()
        // "150 चाय" (pehle rakam) = ek hi kharcha; "2 चाय 40" = 2 ginti
        val merged = ArrayList<Acc>()
        var i = 0
        while (i < items.size) {
            val a = items[i]; val b = items.getOrNull(i + 1)
            if (b != null && a.words.isEmpty() && a.amt != null && b.words.isNotEmpty()) {
                if (b.amt == null) { b.amt = a.amt; b.cur = a.cur; if (b.cash == null) b.cash = a.cash; merged.add(b); i += 2; continue }
                if (!a.cur && a.amt!! <= 20 && a.amt == Math.floor(a.amt!!)) { b.words.add(0, a.amt!!.toLong().toString()); if (b.cash == null) b.cash = a.cash; merged.add(b); i += 2; continue }
            }
            merged.add(a); i++
        }
        val one = if (modes.size == 1) modes.first() else globalMode
        return merged.map { a ->
            KRow(a.amt?.let { Math.round(it) }?.takeIf { it > 0 }, a.words.joinToString(" "), a.cash ?: one)
        }
    }

    sealed class Miss { data class Amount(val i: Int) : Miss(); data class Note(val i: Int) : Miss(); data class Mode(val idx: List<Int>) : Miss() }

    fun missing(rows: List<KRow>): Miss? {
        rows.indexOfFirst { it.amount == null }.takeIf { it >= 0 }?.let { return Miss.Amount(it) }
        rows.indexOfFirst { !it.noteDone && it.note.isBlank() }.takeIf { it >= 0 }?.let { return Miss.Note(it) }
        val m = rows.indices.filter { rows[it].cash == null }
        return if (m.isEmpty()) null else Miss.Mode(m)
    }

    private fun modeHi(c: Boolean) = if (c) "कैश" else "यूपीआई"
    private fun countHi(n: Int) = if (n == 1) "एक खर्चा" else "${VoiceText.words(n.toLong())} खर्चे"

    fun question(rows: List<KRow>, m: Miss): String = when (m) {
        is Miss.Amount -> rows[m.i].note.let { if (it.isBlank()) "कितने रुपये?" else "$it के कितने रुपये?" }
        is Miss.Note -> "${VoiceText.rupees(rows[m.i].amount ?: 0)}, किस चीज़ का खर्चा है?"
        is Miss.Mode -> if (m.idx.size == rows.size) (if (rows.size == 1) "कैश या यूपीआई?" else "सब कैश या यूपीआई?")
            else rows[m.idx[0]].note.ifBlank { "इस खर्चे" }.let { "$it का पैसा कैश या यूपीआई?" }
    }

    /** Sawaal ka jawab lagao. false = jawab me kaam ki baat nahi mili (dobara poochho) */
    fun answer(rows: List<KRow>, m: Miss, text: String): Boolean {
        val toks = VoiceText.tokens(text)
        val mode = toks.firstNotNullOfOrNull { VoiceWords.modeOf(it) }
        val all = toks.any { it in VoiceWords.all }
        val ps = VoiceNum.pieces(clean(text, keepSep = false))
        val num = ps.firstOrNull { it.num != null }?.num?.let { Math.round(it) }?.takeIf { it > 0 }
        val words = ps.mapNotNull { it.word }.filter { it != CASH && it != UPI && it !in VoiceWords.skip && it !in VoiceWords.yes }
        return when (m) {
            is Miss.Amount -> {
                if (num == null) return false
                val r = rows[m.i]; r.amount = num
                if (r.note.isBlank() && words.isNotEmpty()) { r.note = words.joinToString(" "); r.noteDone = true }
                if (mode != null && r.cash == null) r.cash = mode
                true
            }
            is Miss.Note -> {
                val r = rows[m.i]
                if (words.isEmpty()) { if (toks.any { it in VoiceWords.skip }) { r.noteDone = true; true } else false }
                else { r.note = words.joinToString(" "); r.noteDone = true; if (mode != null && r.cash == null) r.cash = mode; true }
            }
            is Miss.Mode -> {
                if (mode == null) return false
                val idx = if (all || m.idx.size == rows.size) rows.indices.filter { rows[it].cash == null } else listOf(m.idx[0])
                idx.forEach { rows[it].cash = mode }
                true
            }
        }
    }

    fun total(rows: List<KRow>) = rows.sumOf { it.amount ?: 0 }

    /** Save se pehle sunana: "दो खर्चे। चाय, एक सौ पचास रुपये। पानी, पचास रुपये। दोनों कैश। कुल दो सौ रुपये। सेव करूं?" */
    fun readback(rows: List<KRow>): String {
        val same = rows.map { it.cash }.distinct().singleOrNull()
        val sb = StringBuilder()
        if (rows.size == 1) {
            val r = rows[0]
            sb.append("एक खर्चा: ").append(r.note.ifBlank { "बिना नाम" }).append(", ").append(VoiceText.rupees(r.amount ?: 0))
            r.cash?.let { sb.append(", ").append(modeHi(it)) }
            sb.append("। ")
        } else {
            sb.append(countHi(rows.size)).append("। ")
            for (r in rows) {
                sb.append(r.note.ifBlank { "बिना नाम" }).append(", ").append(VoiceText.rupees(r.amount ?: 0))
                if (same == null) r.cash?.let { sb.append(", ").append(modeHi(it)) }
                sb.append("। ")
            }
            if (same != null) sb.append(if (rows.size == 2) "दोनों " else "सब ").append(modeHi(same)).append("। ")
            sb.append("कुल ").append(VoiceText.rupees(total(rows))).append("। ")
        }
        sb.append("सेव करूं?")
        return sb.toString()
    }

    enum class Edit { CHANGED, ADDED, REMOVED, NOTHING }

    private fun near(a: String, b: String) = a == b || a.length >= 3 && b.length >= 3 && (a.startsWith(b.take(3)) || b.startsWith(a.take(3)))

    /** Readback ke baad badlaav. "पानी 60 करो" / "चाय यूपीआई करो" / "पानी हटाओ" / "और समोसा 40 जोड़ो" */
    fun edit(rows: MutableList<KRow>, text: String): Edit {
        val toks = VoiceText.tokens(text)
        if (toks.isEmpty()) return Edit.NOTHING
        val isAdd = toks.first() in VoiceWords.add || toks.any { it == VoiceText.fold("जोड़ो") || it == "jodo" || it == "add" || it == VoiceText.fold("जोड़") }
        if (isAdd) {
            val rest = toks.filter { it !in VoiceWords.add }.joinToString(" ")
            val nw = parse(rest).filter { it.amount != null || it.note.isNotBlank() }
            if (nw.isEmpty()) return Edit.NOTHING
            rows.addAll(nw); return Edit.ADDED
        }
        val isRemove = toks.any { it in VoiceWords.remove }
        val mode = toks.firstNotNullOfOrNull { VoiceWords.modeOf(it) }
        val all = toks.any { it in VoiceWords.all }
        val ps = VoiceNum.pieces(clean(text, keepSep = false))
        val num = ps.firstOrNull { it.num != null }?.num?.let { Math.round(it) }?.takeIf { it > 0 }
        val words = ps.mapNotNull { it.word }.filter { it != CASH && it != UPI && it !in VoiceWords.remove && it !in VoiceWords.change && it !in VoiceWords.all }
        val score = rows.map { r -> val nw = VoiceText.tokens(r.note); words.count { w -> nw.any { near(it, w) } } }
        val best = score.maxOrNull() ?: 0
        val target: Int? = when {
            best > 0 && score.count { it == best } == 1 -> score.indexOf(best)
            best == 0 && rows.size == 1 -> 0
            else -> null
        }
        if (isRemove) {
            val t = target ?: return Edit.NOTHING
            rows.removeAt(t); return Edit.REMOVED
        }
        if (mode != null && (all || target == null && words.isEmpty())) { rows.forEach { it.cash = mode }; if (num == null) return Edit.CHANGED }
        val t = target ?: return if (mode != null && (all || words.isEmpty())) Edit.CHANGED else Edit.NOTHING
        var ch = false
        if (num != null) { rows[t].amount = num; ch = true }
        if (mode != null) { rows[t].cash = mode; ch = true }
        return if (ch) Edit.CHANGED else Edit.NOTHING
    }
}
