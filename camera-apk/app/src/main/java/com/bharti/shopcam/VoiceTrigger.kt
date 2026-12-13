package com.bharti.shopcam

import android.content.Context
import android.util.Log
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Kaam ke shabd (paisa, haar, tola, girvi...) sunte hi clip.
 *
 * Pehle Google ka system tha: har kuch second me beep karta tha, aur video
 * recording ke saath mic ke liye ladta tha. Ab phone ke andar ka chhota Hindi
 * model (Vosk) chalta hai - internet nahi, beep nahi, aur mic AudioHub se
 * milta hai (wahi awaaz jo clip me jaati hai).
 *
 * Model sirf humari list ke shabd + kuch aam bolchaal ke shabd hi pehchanta hai.
 * Isse dukaan ke shor me galat shabd kam pakde jaate hain.
 *
 * Saaf baat: shor me ye har baar sahi nahi pakdega. App se aane wala trigger
 * asli hai, ye uske saath ek madad hai.
 */
class VoiceTrigger(private val ctx: Context, private val onWord: (String) -> Unit) {

    companion object {
        private const val MODEL_DIR = "vosk-hi"
        private const val MODEL_VER = "small-hi-0.22"

        /** Roman shabd -> model jo Hindi me sunta hai */
        val HI: Map<String, List<String>> = linkedMapOf(
            "paisa" to listOf("पैसा", "पैसे"),
            "paise" to listOf("पैसे"),
            "rupaye" to listOf("रुपये", "रुपया", "रूपये", "रुपए"),
            "rupay" to listOf("रुपये", "रुपया", "रूपये", "रुपए"),
            "payment" to listOf("पेमेंट"),
            "cash" to listOf("कैश", "केश"),
            "online" to listOf("ऑनलाइन", "ओनलाइन"),
            "gpay" to listOf("गूगल पे"),
            "phonepe" to listOf("फोनपे", "फोन पे"),
            "paytm" to listOf("पेटीएम"),
            "upi" to listOf("यूपीआई"),
            "scan" to listOf("स्कैन"),
            "transfer" to listOf("ट्रांसफर"),
            "bill" to listOf("बिल"),
            "udhari" to listOf("उधारी", "उधार"),
            "jama" to listOf("जमा"),
            "byaaj" to listOf("ब्याज"),
            "girvi" to listOf("गिरवी"),
            "hazaar" to listOf("हजार", "हज़ार"),
            "lakh" to listOf("लाख"),
            "bhav" to listOf("भाव"),
            "rate" to listOf("रेट"),
            "tola" to listOf("तोला"),
            "gram" to listOf("ग्राम"),
            "carat" to listOf("कैरेट"),
            "hallmark" to listOf("हॉलमार्क"),
            "sona" to listOf("सोना", "सोने"),
            "chandi" to listOf("चांदी", "चाँदी"),
            "haar" to listOf("हार"),
            "necklace" to listOf("नेकलेस"),
            "chain" to listOf("चेन", "चैन"),
            "pendant" to listOf("पेंडेंट"),
            "angoothi" to listOf("अंगूठी"),
            "ring" to listOf("रिंग"),
            "payal" to listOf("पायल"),
            "kangan" to listOf("कंगन"),
            "kada" to listOf("कड़ा"),
            "mangalsutra" to listOf("मंगलसूत्र"),
            "jhumka" to listOf("झुमका", "झुमके"),
            "bali" to listOf("बाली"),
            "nath" to listOf("नथ")
        )

        /** Aam bolchaal - inhe sunkar clip NAHI banti; ye bas galat pakad kam karte hain */
        private val FILLER = ("है का के की में नहीं हाँ हां क्या और तो यह ये वो दो दे लो ले कितना कितने " +
                "भैया जी अच्छा ठीक कैसा आप हम मैं तुम कर करो दिखाओ देखो एक बस अभी यहाँ वहाँ पर से " +
                "को भी था थी हो गया आज कल नया पुराना बड़ा छोटा लेकिन मतलब बात काम घर दुकान वाला " +
                "वाली चाहिए दीजिए बताओ बोलो सुनो चलो आओ जाओ रखो दिया लिया").split(" ")

        val DEFAULT_WORDS = listOf(
            "paisa", "rupaye", "payment", "cash", "online", "gpay", "phonepe", "paytm", "upi",
            "bill", "udhari", "jama", "byaaj", "girvi", "hazaar", "lakh", "bhav", "rate",
            "tola", "gram", "sona", "chandi", "haar", "chain", "angoothi", "payal", "kangan",
            "mangalsutra", "jhumka"
        )

        fun words(c: Context): List<String> {
            val s = Prefs.sp(c).getString("words", null)
            return if (s.isNullOrBlank()) DEFAULT_WORDS
            else s.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        }
        fun setWords(c: Context, csv: String) = Prefs.sp(c).edit().putString("words", csv).apply()
        fun enabled(c: Context) = Prefs.sp(c).getBoolean("voiceOn", false)
        fun setEnabled(c: Context, v: Boolean) = Prefs.sp(c).edit().putBoolean("voiceOn", v).apply()

        private fun isHindi(s: String) = s.any { it in 'ऀ'..'ॿ' }

        /** Ek shabd ke Hindi roop (Hindi me likha ho to wahi) */
        fun forms(w: String): List<String> = when {
            isHindi(w) -> listOf(w)
            else -> HI[w] ?: emptyList()
        }

        /** Model ke shabd-kosh me ye shabd hai? (CI ne vosk-words.txt banaya hai) */
        @Volatile private var vocab: HashSet<String>? = null
        fun known(c: Context, hindi: String): Boolean? {
            if (vocab == null) try {
                val set = HashSet<String>(200_000)
                c.assets.open("vosk-words.txt").bufferedReader().forEachLine { set.add(it.trim()) }
                vocab = set
            } catch (e: Exception) { return null }
            return hindi.split(" ").all { it in vocab!! }
        }

        /** Jo shabd model nahi samajh sakta (UI me dikhane ke liye) */
        fun unknown(c: Context): List<String> = words(c).filter { w ->
            val f = forms(w)
            f.isEmpty() || f.none { known(c, it) != false }
        }
    }

    @Volatile private var alive = false
    @Volatile var lastHeard = ""
    @Volatile var lastErr = ""
    @Volatile var state = "band"
    @Volatile var hits = 0
    @Volatile var heardCount = 0
    private var lastFire = 0L
    private var thread: Thread? = null
    private val q = ArrayBlockingQueue<ShortArray>(60)          // ~6 second
    private val feed: (ShortArray, Int) -> Unit = { b, n -> q.offer(b.copyOf(n)) }

    fun start() {
        if (alive) return
        if (!AudioHub.allowed(ctx)) { lastErr = "mic ki permission nahi di gayi"; return }
        alive = true
        thread = Thread({ run() }, "VoiceTrigger").apply { start() }
    }

    fun stop() {
        alive = false
        AudioHub.unlisten(feed)
        try { thread?.interrupt() } catch (e: Exception) {}
        state = "band"
    }

    /** assets se model ek baar phone me utaar do */
    private fun modelPath(): File? {
        val dst = File(ctx.filesDir, MODEL_DIR)
        val mark = File(dst, ".ok-$MODEL_VER")
        if (mark.exists()) return dst
        state = "Hindi model taiyaar ho raha hai (sirf pehli baar, 1 minute)…"
        dst.deleteRecursively(); dst.mkdirs()
        fun copy(a: String, d: File) {
            val kids = ctx.assets.list(a) ?: emptyArray()
            if (kids.isEmpty()) {
                ctx.assets.open(a).use { i -> d.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
            } else {
                d.mkdirs()
                for (k in kids) copy("$a/$k", File(d, k))
            }
        }
        return try {
            copy(MODEL_DIR, dst); mark.writeText("ok"); dst
        } catch (e: Exception) {
            lastErr = "model nahi utra: " + (e.message ?: ""); null
        }
    }

    private fun run() {
        var model: Model? = null
        var rec: Recognizer? = null
        try {
            val dir = modelPath() ?: return
            state = "model khul raha hai…"
            model = Model(dir.absolutePath)

            // phrase -> roman shabd
            val want = LinkedHashMap<String, String>()
            for (w in words(ctx)) for (f in forms(w)) {
                if (known(ctx, f) != false) want.putIfAbsent(f, w)
            }
            if (want.isEmpty()) { lastErr = "list me koi shabd model nahi jaanta"; state = "band"; return }
            val gram = org.json.JSONArray()
            for (p in want.keys) gram.put(p)
            for (f in FILLER) if (f !in want && known(ctx, f) != false) gram.put(f)
            gram.put("[unk]")
            rec = Recognizer(model, AudioHub.RATE.toFloat(), gram.toString())
            rec.setWords(true)

            AudioHub.listen(feed)
            state = "sun raha hai (" + want.size + " shabd)"
            lastErr = ""
            var partWord = ""; var partCount = 0

            while (alive) {
                val b = q.poll(500, TimeUnit.MILLISECONDS) ?: continue
                if (rec.acceptWaveForm(b, b.size)) {
                    // poora vakya khatam
                    val j = JSONObject(rec.result)
                    val text = j.optString("text").trim()
                    partWord = ""; partCount = 0
                    if (text.isEmpty() || text == "[unk]") continue
                    heardCount++
                    val toks = j.optJSONArray("result")
                    val words = ArrayList<Pair<String, Double>>()
                    if (toks != null) for (i in 0 until toks.length()) {
                        val t = toks.getJSONObject(i)
                        words.add(t.optString("word") to t.optDouble("conf", 0.0))
                    }
                    lastHeard = words.joinToString(" ") {
                        it.first + (if (it.first in want) " (" + (it.second * 100).toInt() + "%)" else "")
                    }.take(80)
                    for ((p, roman) in want) {
                        val conf = phraseConf(words, p) ?: continue
                        if (conf >= 0.60) { fire(roman, p, conf); break }
                    }
                } else {
                    // beech ka andaza - shabd 3 baar tika rahe to pakka maano
                    val part = JSONObject(rec.partialResult).optString("partial").trim()
                    if (part.isEmpty()) { partWord = ""; partCount = 0; continue }
                    val hit = want.keys.firstOrNull { (" $part ").contains(" $it ") }
                    if (hit == null) { partWord = ""; partCount = 0; continue }
                    if (hit == partWord) partCount++ else { partWord = hit; partCount = 1 }
                    if (partCount >= 3) {
                        lastHeard = "$part …"
                        heardCount++
                        if (fire(want[hit]!!, hit, -1.0)) { rec.reset(); partWord = ""; partCount = 0 }
                    }
                }
            }
        } catch (e: InterruptedException) {
        } catch (e: Throwable) {
            lastErr = "shabd wala system: " + (e.message ?: e.javaClass.simpleName)
            Log.e("VoiceTrigger", "run", e)
        } finally {
            AudioHub.unlisten(feed)
            try { rec?.close() } catch (e: Throwable) {}
            try { model?.close() } catch (e: Throwable) {}
            if (!alive) state = "band" else state = "ruk gaya"
        }
    }

    private fun phraseConf(words: List<Pair<String, Double>>, phrase: String): Double? {
        val p = phrase.split(" ")
        for (i in 0..words.size - p.size) {
            var ok = true; var c = 1.0
            for (k in p.indices) {
                if (words[i + k].first != p[k]) { ok = false; break }
                c = minOf(c, words[i + k].second)
            }
            if (ok) return c
        }
        return null
    }

    /** true = clip ka hukm diya */
    private fun fire(roman: String, hindi: String, conf: Double): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastFire < 25_000) return false          // ek baar me baar-baar nahi
        lastFire = now; hits++
        Log.i("VoiceTrigger", "pakda: $roman ($hindi) conf=$conf")
        onWord(roman)
        return true
    }
}
