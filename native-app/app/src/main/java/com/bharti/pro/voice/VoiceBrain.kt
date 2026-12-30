package com.bharti.pro.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.time.LocalDate

/** v184 Voice: screen par dikhne wali haalat (draft, kya suna, kya bola) */
object VoiceBus {
    var panel by mutableStateOf(false)
    var listening by mutableStateOf(false)
    var speaking by mutableStateOf(false)
    var partial by mutableStateOf("")
    var heard by mutableStateOf("")
    var said by mutableStateOf("")
    var ask by mutableStateOf("") // draft ka aakhri sawaal / readback (chup ya dikkat wale sandesh se nahi badalta)
    var rows by mutableStateOf<List<KRow>>(emptyList())
    var ready by mutableStateOf(false)
    var sale by mutableStateOf<List<Pair<String, String>>>(emptyList()) // v189: bill ka draft
    var saleReady by mutableStateOf(false)
    var active by mutableStateOf(false)
    var problem by mutableStateOf<String?>(null)
    var openRoute by mutableStateOf<String?>(null)
    var serviceOn by mutableStateOf(false)
    @Volatile var uiVisible = false
}

object VoicePrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("bj_voice", Context.MODE_PRIVATE)
    fun on(ctx: Context) = p(ctx).getBoolean("on", false)
    fun set(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("on", v).apply()
}

/**
 * v184 Voice ka beech wala hissa: VoiceTalk (dimaag) + save (Writer.simple, KharchEditor jaisa) + page kholna.
 * Kaan / zubaan (VoiceService) ho to bol kar, warna sirf screen par (likh kar bhi chalta hai).
 */
object VoiceBrain {
    private val talk = VoiceTalk()
    private val main = Handler(Looper.getMainLooper())
    private val scope = MainScope()
    internal var service: VoiceService? = null
    private var app: Context? = null
    private var lastLock: Writer.Lock? = null
    private var ticking = false

    private fun now() = System.currentTimeMillis()
    fun hasMic(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun modeOn(ctx: Context) = VoicePrefs.on(ctx)

    /** App khulte hi: Voice mode chalu ho to sunne wali service shuru (app saamne ho tabhi Android mic wali service chalne deta hai) */
    fun onAppOpen(ctx: Context) {
        app = ctx.applicationContext
        if (modeOn(ctx) && hasMic(ctx) && !Repo.isSalesman) VoiceService.start(ctx)
    }

    /** Home ka 🎤 / Settings ka "Abhi bolo" / earbud tap */
    fun tap(ctx: Context) {
        app = ctx.applicationContext
        VoiceBus.panel = true
        val s = service
        if (s != null) s.tap() else if (hasMic(ctx)) VoiceService.start(ctx, tap = true)
        else VoiceBus.problem = "Mic ki ijaazat nahi hai. Settings > Voice mode chalu karo."
    }

    /** Screen par likh kar (ya kaan se suna hua) */
    fun input(text: String) {
        if (text.isBlank()) return
        VoiceBus.heard = text; VoiceBus.partial = ""
        handle(talk.heard(text, now()), fromTalk = true)
    }

    /** v190: kaan se aaye 3 andaaze */
    fun heard(alts: List<String>) = input(talk.pick(alts))

    fun silence() = handle(talk.noSpeech(now()))

    fun cancelDraft() { if (talk.active) input("कैंसिल") }

    /** Sunne me dikkat (pack nahi, mic nahi...) */
    fun trouble(sayHi: String, show: String) { VoiceBus.problem = show; speak(sayHi, false) }

    private fun sync() {
        VoiceBus.rows = talk.rows.map { it.copy() }
        VoiceBus.ready = talk.ready
        VoiceBus.sale = talk.sale?.let { VoiceSale.lines(it) } ?: emptyList(); VoiceBus.saleReady = talk.saleReady
        VoiceBus.active = talk.active
        if (talk.active && !ticking) { ticking = true; main.postDelayed(tick, 10_000) }
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            talk.idle(now())?.let { handle(it) }
            if (talk.active) main.postDelayed(this, 10_000) else ticking = false
        }
    }

    private fun handle(o: VoiceTalk.Out, fromTalk: Boolean = false) {
        sync()
        if (!talk.active) VoiceBus.ask = "" else if (fromTalk && o.say.isNotBlank()) VoiceBus.ask = o.say
        when (val a = o.act) {
            is VoiceTalk.Act.Open -> {
                val r = when (a.intent) { Intent.BILL -> "sales"; Intent.GIRVI -> "loans"; else -> "merchants" }
                VoiceBus.openRoute = r
                if (VoiceBus.uiVisible) speak(o.say, false)
                else { service?.notifyOpen(r); speak(o.say + " फ़ोन पर नोटिफिकेशन दबाइए।", false) }
            }
            is VoiceTalk.Act.Save -> save(a)
            is VoiceTalk.Act.Bill -> openBill(a.d)
            else -> speak(o.say, o.listen)
        }
    }

    /** v189: draft -> parchi wala hi raasta (SaleSlip) -> bhara hua Naya Bill. Yahan kuch save nahi hota. */
    private fun openBill(d: SaleDraft) {
        if (com.bharti.pro.ui.screens.SwipeTabs.block) { VoiceBus.problem = "Naya Bill me pehle se maal bhara hai. Use save ya khaali karo, phir \"खोलो\"."; handle(talk.billBlocked(), fromTalk = true); return }
        val items = org.json.JSONArray()
        d.items.forEach { x ->
            items.put(org.json.JSONObject().put("name", (if (x.qty > 1) "${x.qty} " else "") + x.name).put("code", x.code).put("metal", x.metal).put("purity", x.purity)
                .put("gross_g", x.weight ?: 0.0).put("amount", x.price ?: 0L))
        }
        val pays = org.json.JSONArray()
        d.payments().forEach { (cash, v) -> pays.put(org.json.JSONObject().put("amount", v).put("mode", if (cash) "c" else "u")) }
        val r = org.json.JSONObject().put("type", "sale").put("items", items).put("payments", pays).put("discount", d.discount).put("customer_name", d.cust).put("mobile", d.mobile)
        com.bharti.pro.data.SaleSlip.offer(com.bharti.pro.data.SaleSlip.Pre(r, voice = true, notes = d.notes.toList()))
        val out = talk.billOpened()
        VoiceBus.openRoute = "sales"; VoiceBus.problem = null
        if (VoiceBus.uiVisible) { handle(out); VoiceBus.panel = false }
        else { service?.notifyOpen("sales"); handle(out.copy(say = out.say + " फ़ोन पर नोटिफिकेशन दबाइए।")) }
    }

    private val monthHi = arrayOf("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर")
    private fun dayLabel(d: LocalDate) = if (d == LocalDate.now().plusDays(1)) "कल" else "${VoiceText.words(d.dayOfMonth.toLong())} ${monthHi[d.monthValue - 1]}"

    /** KharchEditor jaisa hi: pehle din-lock dekho, lock ho to poochho, phir har kharcha Writer.simple(false, ...) */
    private fun save(a: VoiceTalk.Act.Save) {
        scope.launch {
            if (Repo.user.value == null) { speak("पहले ऐप में लॉगिन कीजिए।", false); return@launch }
            if (Repo.isSalesman) { speak("आवाज़ से खर्चा सिर्फ़ मालिक के लिए है।", false); return@launch }
            if (com.bharti.pro.data.Cloud.locked) { speak("ऐप का प्लान बंद है, अभी सेव नहीं हो सकता।", false); return@launch }
            val lock: Writer.Lock? = if (a.useLock) (lastLock ?: try { Writer.checkLock() } catch (_: Exception) { null })
                else try { Writer.checkLock() } catch (_: Exception) { null }
            if (!a.useLock && lock != null) { lastLock = lock; handle(talk.locked(dayLabel(lock.target)), fromTalk = true); return@launch }
            var done = 0
            try {
                for (r in a.rows) {
                    val amt = r.amount ?: continue
                    if (amt <= 0) continue
                    Writer.simple(false, amt.toDouble(), r.cash ?: true, r.cat, r.note.trim(), lock)
                    done++
                }
                lastLock = null
                app?.let { Toast.makeText(it, "$done kharcha save ho gaya", Toast.LENGTH_SHORT).show() }
                handle(talk.saved(done, a.print))
            } catch (e: Exception) {
                val why = if (e is IllegalStateException) (e.message ?: "") else "Save nahi hua: " + Repo.friendly(e)
                VoiceBus.problem = why
                handle(talk.partSaved(done, "स्क्रीन पर देखिए।"))
            }
        }
    }

    private fun speak(text: String, listen: Boolean) {
        if (text.isNotBlank()) VoiceBus.said = text
        val s = service
        when {
            s == null -> {}
            text.isNotBlank() -> s.say(text, listen)
            listen -> s.listen()
            else -> s.idle()
        }
    }
}
