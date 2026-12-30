package com.bharti.pro.voice

/**
 * v184 Voice: baat-cheet ka dimaag (Android ke bina, jaanch ke liye alag).
 * Har bola hua vaakya -> Out: kya bolna hai, phir sunna hai ya nahi, aur koi kaam (page kholo / save karo).
 * Save SIRF "सेव" bolne par (akela "हाँ" kaafi nahi). 2 minute chup = draft hata do, kuch save nahi.
 */
class VoiceTalk {
    sealed class Act {
        object None : Act()
        data class Open(val intent: Intent) : Act()
        /** v189: bhara hua Naya Bill kholo (save nahi) */
        data class Bill(val d: SaleDraft) : Act()
        data class Save(val rows: List<KRow>, val useLock: Boolean, val print: Boolean) : Act()
    }
    data class Out(val say: String, val listen: Boolean, val act: Act = Act.None)
    enum class St { IDLE, ASK_INTENT, KH_START, KH_ASK, KH_READY, KH_LOCK, SL_START, SL_ASK, SL_READY }

    var st = St.IDLE; private set
    val rows = ArrayList<KRow>()
    var miss: VoiceKharcha.Miss? = null; private set
    private var original = ""
    private var lastAt = 0L
    private var silent = 0
    private var tries = 0
    private var print = false

    var sale: SaleDraft? = null; private set
    var saleMiss: VoiceSale.Miss? = null; private set
    val saleReady get() = st == St.SL_READY

    val active get() = st != St.IDLE
    val ready get() = st == St.KH_READY

    fun reset() { st = St.IDLE; rows.clear(); miss = null; original = ""; silent = 0; tries = 0; print = false; sale = null; saleMiss = null }

    private fun toks(t: String) = VoiceText.tokens(t)
    private fun has(t: String, set: Set<String>) = toks(t).any { it in set }
    private fun only(t: String, set: Set<String>) = toks(t).let { it.isNotEmpty() && it.all { w -> w in set } }

    private val saveTail = VoiceWords.change + VoiceWords.yes + setOf("दो", "do", "दीजिए")
    /** v190: "सेव करूं?" ke jawab me "सेव" ya usse milta shabd ("सेब"), aur kuch nahi. Akela "सब" bhi (phone "सेव" ko aise bhi sunta hai) */
    private fun saveOnly(t: String): Boolean = toks(t).let { l -> l == listOf("सब") || l.size in 1..4 && (l[0] in VoiceWords.save || l[0] in VoiceWords.saveLike) && l.drop(1).all { it in saveTail } }

    /** v190: phone ke 3 andaazon me se chuno. Sirf "सेव करूं?" / "बिल खोलूं?" ke jawab me; kisi me bhi cancel / nahi ho to pehla hi */
    fun pick(alts: List<String>): String {
        val a = alts.first()
        if (st != St.KH_READY && st != St.SL_READY || alts.any { has(it, VoiceWords.cancel) || has(it, VoiceWords.no) }) return a
        if (toks(a).size > 3 || toks(a).any { VoiceNum.isNumWord(it) || VoiceWords.modeOf(it) != null }) return a // badlaav bola hai, save nahi
        return alts.firstOrNull { if (st == St.KH_READY) saveOnly(it) else saveOnly(it) || VoiceSale.wantsOpen(it) } ?: a
    }

    private fun next(): Out {
        tries = 0
        val m = VoiceKharcha.missing(rows)
        miss = m
        return if (m != null) { st = St.KH_ASK; Out(VoiceKharcha.question(rows, m), true) }
        else { st = St.KH_READY; Out(VoiceKharcha.readback(rows), true) }
    }

    private fun startKharcha(text: String, fallback: String = ""): Out {
        var r = VoiceKharcha.parse(text).filter { it.amount != null || it.note.isNotBlank() }
        if (r.isEmpty() && fallback.isNotBlank()) r = VoiceKharcha.parse(fallback).filter { it.amount != null || it.note.isNotBlank() }
        rows.clear(); rows.addAll(r)
        if (rows.isEmpty()) { st = St.KH_START; tries = 0; return Out("बोलिए, किस चीज़ का कितना खर्चा?", true) }
        return next()
    }

    // ---------- v189 Bill (VoiceSale)
    private fun saleNext(): Out {
        tries = 0
        val d = sale!!; val m = VoiceSale.missing(d); saleMiss = m
        return if (m != null) { st = St.SL_ASK; Out(VoiceSale.question(d, m), true) } else { st = St.SL_READY; Out(VoiceSale.readback(d), true) }
    }

    private fun startSale(text: String, fallback: String = ""): Out {
        var d = VoiceSale.parse(text)
        if (VoiceSale.empty(d) && fallback.isNotBlank()) d = VoiceSale.parse(fallback)
        sale = d; tries = 0
        if (VoiceSale.empty(d)) { st = St.SL_START; return Out("बोलिए, किसको क्या बेचा, कितने ग्राम, कितने रुपये?", true) }
        return saleNext()
    }

    private fun saleHeard(text: String): Out {
        val other = VoiceRouter.route(text, 2)
        if (other == Intent.KHARCHA || other == Intent.GIRVI || other == Intent.VYAPARI) return Out("पहले यह बिल खोलिए या कैंसिल कीजिए।", true)
        val d = sale!!
        return when (st) {
            St.SL_START -> {
                val n = VoiceSale.parse(text)
                if (VoiceSale.empty(n)) { tries++; if (tries >= 2) { reset(); Out("समझ नहीं आया। फिर से टैप कीजिए।", false) } else Out("जैसे बोलिए: रमेश को चांदी की पायल, पचास ग्राम, छह हज़ार, कैश।", true) }
                else { sale = n; saleNext() }
            }
            St.SL_ASK -> {
                val m = saleMiss!!
                if (VoiceSale.answer(d, m, text)) saleNext()
                else { tries++; if (tries >= 3) Out("समझ नहीं आया। ड्राफ्ट रखा है, टैप करके फिर बोलिए। " + VoiceSale.question(d, m), false) else Out("समझ नहीं आया। " + VoiceSale.question(d, m), true) }
            }
            else -> when {
                VoiceSale.wantsOpen(text) || saveOnly(text) -> Out("", false, Act.Bill(d))
                only(text, VoiceWords.no) -> Out("क्या बदलना है? बोलिए, या कैंसिल।", true)
                VoiceSale.edit(d, text) != VoiceKharcha.Edit.NOTHING -> saleNext()
                else -> Out("समझ नहीं आया। खोलो बोलिए, कैंसिल बोलिए, या जो बदलना है वो।", true)
            }
        }
    }

    fun billOpened(): Out { reset(); return Out("बिल भर दिया। देखकर सेव आप दबाइए।", false) }
    fun billBlocked(): Out = Out("पहले से खुला बिल भरा हुआ है। उसे सेव या खाली कीजिए, फिर खोलो बोलिए।", false)

    private val notYet = "यह अभी आवाज़ से नहीं होता, स्क्रीन खोल रहा हूँ।"

    fun heard(text0: String, now: Long): Out {
        val text = text0.trim()
        if (text.isEmpty()) return noSpeech(now)
        lastAt = now; silent = 0
        // Cancel kabhi bhi (par naam ke sawaal me "रहने दो" = naam chhodo)
        val cancelSet = if (st == St.KH_ASK && miss is VoiceKharcha.Miss.Note || st == St.SL_ASK && saleMiss is VoiceSale.Miss.Cust) VoiceWords.cancel - VoiceWords.skip else VoiceWords.cancel
        if (st != St.IDLE && has(text, cancelSet)) { reset(); return Out("ठीक है, कैंसिल। कुछ सेव नहीं हुआ।", false) }

        when (st) {
            St.IDLE -> return when (val i = VoiceRouter.route(text)) {
                Intent.KHARCHA -> startKharcha(text)
                Intent.BILL -> startSale(text)
                Intent.GIRVI, Intent.VYAPARI -> Out(notYet, false, Act.Open(i))
                else -> { st = St.ASK_INTENT; original = text; Out("यह खर्चा है, बिल है, गिरवी है, या व्यापारी पेमेंट?", true) }
            }
            St.ASK_INTENT -> return when (val i = VoiceRouter.answer(text)) {
                Intent.KHARCHA -> startKharcha(text, original)
                Intent.BILL -> startSale(text, original)
                Intent.GIRVI, Intent.VYAPARI -> { reset(); Out(notYet, false, Act.Open(i)) }
                else -> { reset(); Out("समझ नहीं आया। फिर से टैप करके बोलिए, पहले काम का नाम, जैसे खर्चा।", false) }
            }
            St.SL_START, St.SL_ASK, St.SL_READY -> return saleHeard(text)
            else -> {}
        }
        // Kharcha chal raha hai: beech me doosra kaam nahi
        val other = VoiceRouter.route(text, 2)
        if (st != St.KH_LOCK && (other == Intent.BILL || other == Intent.GIRVI || other == Intent.VYAPARI)) return Out("पहले यह खर्चा सेव या कैंसिल कीजिए।", true)

        return when (st) {
            St.KH_START -> {
                val r = VoiceKharcha.parse(text).filter { it.amount != null || it.note.isNotBlank() }
                if (r.isEmpty()) { tries++; if (tries >= 2) { reset(); Out("समझ नहीं आया, कुछ सेव नहीं हुआ। फिर से टैप कीजिए।", false) } else Out("बोलिए, किस चीज़ का कितना खर्चा? जैसे चाय एक सौ पचास कैश।", true) }
                else { rows.addAll(r); next() }
            }
            St.KH_ASK -> {
                val m = miss!!
                if (has(text, VoiceWords.save)) return Out("पहले यह बताइए। " + VoiceKharcha.question(rows, m), true)
                if (VoiceKharcha.answer(rows, m, text)) next()
                else if (VoiceKharcha.edit(rows, text) != VoiceKharcha.Edit.NOTHING) { if (rows.isEmpty()) { reset(); Out("सब हटा दिया। कुछ सेव नहीं हुआ।", false) } else next() }
                else { tries++; if (tries >= 3) { Out("समझ नहीं आया। ड्राफ्ट रखा है, टैप करके फिर बोलिए। " + VoiceKharcha.question(rows, m), false) } else Out(VoiceKharcha.question(rows, m), true) }
            }
            St.KH_READY -> when {
                has(text, VoiceWords.save) || saveOnly(text) -> { print = has(text, VoiceWords.print); Out("", false, Act.Save(rows.map { it.copy() }, false, print)) }
                only(text, VoiceWords.yes) -> Out("पक्का करने के लिए सेव बोलिए, या कैंसिल।", true)
                only(text, VoiceWords.no) -> Out("क्या बदलना है? बोलिए, या कैंसिल।", true)
                else -> when (VoiceKharcha.edit(rows, text)) {
                    VoiceKharcha.Edit.CHANGED, VoiceKharcha.Edit.ADDED -> next()
                    VoiceKharcha.Edit.REMOVED -> if (rows.isEmpty()) { reset(); Out("सब हटा दिया। कुछ सेव नहीं हुआ।", false) } else next()
                    VoiceKharcha.Edit.NOTHING -> Out("समझ नहीं आया। सेव बोलिए, कैंसिल बोलिए, या जो बदलना है वो, जैसे पानी साठ करो।", true)
                }
            }
            St.KH_LOCK -> when {
                has(text, VoiceWords.save) || only(text, VoiceWords.yes) || has(text, VoiceWords.yes) && !has(text, VoiceWords.no) ->
                    Out("", false, Act.Save(rows.map { it.copy() }, true, print))
                has(text, VoiceWords.no) -> { reset(); Out("ठीक है, नहीं डाला। कुछ सेव नहीं हुआ।", false) }
                else -> Out("हाँ या ना बोलिए। अगले खुले दिन की तारीख में डालूं?", true)
            }
            else -> Out("", false)
        }
    }

    /** Kuch suna nahi (chup / shor) */
    fun noSpeech(@Suppress("UNUSED_PARAMETER") now: Long): Out {
        silent++
        return when {
            st == St.IDLE -> Out("सुनाई नहीं दिया।", false)
            silent <= 1 -> Out("सुनाई नहीं दिया, फिर से बोलिए।", true)
            else -> Out("जब तैयार हों, ईयरबड पर टैप कीजिए।", false)
        }
    }

    /** Save se pehle din lock mila */
    fun locked(label: String): Out { st = St.KH_LOCK; return Out("आज का दिन लॉक है। $label की तारीख में डालूं?", true) }

    fun saved(n: Int, printAsked: Boolean): Out {
        reset()
        val s = if (n == 1) "सेव हो गया।" else "${VoiceText.words(n.toLong())} खर्चे सेव हो गए।"
        return Out(if (printAsked) "$s खर्चे का प्रिंट नहीं होता।" else s, false)
    }

    /** Kuch hi save hue: jo ho gaye wo draft se hatao */
    fun partSaved(done: Int, why: String): Out {
        repeat(done.coerceAtMost(rows.size)) { rows.removeAt(0) }
        st = St.KH_READY
        return Out("${if (done > 0) VoiceText.words(done.toLong()) + " सेव हुए, " else ""}बाकी सेव नहीं हुआ। $why", false)
    }

    /** 2 minute kuch nahi = draft hatao */
    fun idle(now: Long): Out? {
        if (st == St.IDLE || now - lastAt < 120_000) return null
        reset(); return Out("दो मिनट कुछ नहीं सुना, ड्राफ्ट हटा दिया। कुछ सेव नहीं हुआ।", false)
    }

    fun touch(now: Long) { lastAt = now }
}
