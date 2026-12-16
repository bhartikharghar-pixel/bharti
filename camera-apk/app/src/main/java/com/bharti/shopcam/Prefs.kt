package com.bharti.shopcam

import android.content.Context

/** App ki settings — ek hi jagah. */
object Prefs {
    private const val F = "shopcam"
    const val SEG_SEC = 5                 // ek tukda kitne second ka
    const val BEFORE_SEC = 15             // entry se pehle kitna
    const val AFTER_SEC = 15              // entry ke baad kitna

    fun sp(c: Context) = c.getSharedPreferences(F, Context.MODE_PRIVATE)

    /** Video ki quality: "UHD" (4K) / "FHD" (1080p) / "HD" (720p) / "SD" */
    fun quality(c: Context): String = sp(c).getString("quality", "UHD") ?: "UHD"
    fun setQuality(c: Context, v: String) = sp(c).edit().putString("quality", v).apply()

    /** Kitne din ke clip rakhne hain */
    fun keepDays(c: Context): Int = sp(c).getInt("keepDays", 30)
    fun setKeepDays(c: Context, v: Int) = sp(c).edit().putInt("keepDays", v).apply()

    /** Zyada se zyada kitni jagah (GB) */
    fun maxGb(c: Context): Int = sp(c).getInt("maxGb", 100)
    fun setMaxGb(c: Context, v: Int) = sp(c).edit().putInt("maxGb", v).apply()

    /** Awaaz bhi record karein? (default: nahi) */
    fun audio(c: Context): Boolean = sp(c).getBoolean("audio", false)
    fun setAudio(c: Context, v: Boolean) = sp(c).edit().putBoolean("audio", v).apply()

    /** Dukaan ki app se jodne ka code */
    fun pairCode(c: Context): String {
        var p = sp(c).getString("pair", null)
        if (p == null) {
            p = (100000..999999).random().toString()
            sp(c).edit().putString("pair", p).apply()
        }
        return p
    }
    fun newPairCode(c: Context): String {
        val p = (100000..999999).random().toString()
        sp(c).edit().putString("pair", p).apply()
        return p
    }

    // ---- AI ----
    fun aiOn(c: Context): Boolean = sp(c).getBoolean("aiOn", true)
    fun setAiOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("aiOn", v).apply()

    /** Aadmi dikhte hi clip banao */
    fun clipOnPerson(c: Context): Boolean = sp(c).getBoolean("clipPerson", false)
    fun setClipOnPerson(c: Context, v: Boolean) = sp(c).edit().putBoolean("clipPerson", v).apply()

    /** Itne minute koi na dikhe to "dukaan khaali" ka alert */
    fun emptyMin(c: Context): Int = sp(c).getInt("emptyMin", 5)
    fun setEmptyMin(c: Context, v: Int) = sp(c).edit().putInt("emptyMin", v).apply()

    /** Counter ke paas itne minute se zyada khada rahe to alert */
    fun loiterMin(c: Context): Int = sp(c).getInt("loiterMin", 10)
    fun setLoiterMin(c: Context, v: Int) = sp(c).edit().putInt("loiterMin", v).apply()

    /** Dukaan ka samay (24 ghante ke hisaab se) - iske bahar alert nahi */
    fun openHour(c: Context): Int = sp(c).getInt("openHour", 9)
    fun closeHour(c: Context): Int = sp(c).getInt("closeHour", 22)
    fun setHours(c: Context, o: Int, cl: Int) = sp(c).edit().putInt("openHour", o).putInt("closeHour", cl).apply()

    /** Kai dabbe, 0..1 me: "l,t,r,b;l,t,r,b" (purana ek dabba bhi isi me padh jata hai) */
    fun rects(c: Context, key: String): List<android.graphics.RectF> = parseRects(sp(c).getString(key, "") ?: "")
    fun parseRects(s: String): List<android.graphics.RectF> = s.split(";").mapNotNull { one ->
        val p = one.split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (p.size == 4) android.graphics.RectF(p[0].coerceIn(0f, 1f), p[1].coerceIn(0f, 1f), p[2].coerceIn(0f, 1f), p[3].coerceIn(0f, 1f))
            .takeIf { it.width() > 0.02f && it.height() > 0.02f } else null
    }.take(6)
    fun rectsStr(l: List<android.graphics.RectF>): String = l.joinToString(";") {
        String.format(java.util.Locale.US, "%.4f,%.4f,%.4f,%.4f", it.left, it.top, it.right, it.bottom)
    }
    fun setRects(c: Context, key: String, l: List<android.graphics.RectF>) {
        val e = sp(c).edit()
        if (l.isEmpty()) e.remove(key) else e.putString(key, rectsStr(l))
        e.apply()
    }

    /** Counter (staff wali jagah) - kai dabbe, jaise L-shape */
    fun zone(c: Context): Area? = rects(c, "zone").let { if (it.isEmpty()) null else Area(it) }
    fun addZone(c: Context, r: android.graphics.RectF) = setRects(c, "zone", rects(c, "zone") + r)
    fun clearZone(c: Context) = setRects(c, "zone", emptyList())

    // ---- Pehra (raat ka alarm) aur subah khulna ----
    fun guardOn(c: Context): Boolean = sp(c).getBoolean("guardOn", true)
    fun setGuardOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("guardOn", v).apply()

    /** Aaj dukaan khul chuki? (din me ek hi baar "khuli" ka message) */
    fun openedToday(c: Context): Boolean = sp(c).getString("openedDay", "") == Stats.today()
    /** time khaali = camera din me chalu hua, asli samay pata nahi */
    fun setOpened(c: Context, day: String, time: String) {
        val e = sp(c).edit().putString("openedDay", day)
        if (time.isNotEmpty()) {
            val j = try { org.json.JSONObject(sp(c).getString("opens", "{}") ?: "{}") } catch (x: Exception) { org.json.JSONObject() }
            j.put(day, time)
            // sirf aakhri 40 din
            val keys = j.keys().asSequence().toList().sorted()
            for (k in keys.dropLast(40)) j.remove(k)
            e.putString("opens", j.toString())
        }
        e.apply()
    }
    /** din -> khulne ka samay */
    fun opens(c: Context): org.json.JSONObject =
        try { org.json.JSONObject(sp(c).getString("opens", "{}") ?: "{}") } catch (x: Exception) { org.json.JSONObject() }

    /** Firebase Realtime Database ka link - isi se raat ka alarm ghar tak jaata hai */
    fun rtdbUrl(c: Context): String = sp(c).getString("rtdb", "") ?: ""
    fun setRtdbUrl(c: Context, v: String) = sp(c).edit().putString("rtdb", v.trim().trimEnd('/')).apply()

    // ---- Baatein (awaaz Telegram par) ----
    fun talkOn(c: Context): Boolean = sp(c).getBoolean("talkOn", false)
    fun setTalkOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("talkOn", v).apply()
    /** kitni tez awaaz ko "baat" maanein (0..100, kam = zyada sunega) */
    fun talkThr(c: Context): Int = sp(c).getInt("talkThr", 15)
    fun setTalkThr(c: Context, v: Int) = sp(c).edit().putInt("talkThr", v).apply()

    // ---- Galla (paise ka draw) ----
    fun gallas(c: Context): List<android.graphics.RectF> = rects(c, "galla")
    fun addGalla(c: Context, r: android.graphics.RectF) = setRects(c, "galla", gallas(c) + r)
    fun clearGalla(c: Context) = setRects(c, "galla", emptyList())

    /** Lens: "normal" (1x) / "wide" (0.6x) / "auto" (din me wide, raat ke pehre me normal) */
    fun lens(c: Context): String = sp(c).getString("lens", "normal") ?: "normal"
    fun setLens(c: Context, v: String) = sp(c).edit().putString("lens", v).apply()

    fun camName(c: Context): String = sp(c).getString("camName", "Dukaan Camera") ?: "Dukaan Camera"
    fun setCamName(c: Context, v: String) = sp(c).edit().putString("camName", v).apply()

    /** Telegram alert (@BotFather se bot ka token) */
    fun tgToken(c: Context): String = sp(c).getString("tgToken", "") ?: ""
    fun tgChat(c: Context): String = sp(c).getString("tgChat", "") ?: ""
    fun setTg(c: Context, t: String, ch: String) =
        sp(c).edit().putString("tgToken", t.trim()).putString("tgChat", ch.trim()).apply()

    /** Entry/clip banne par bhi Telegram bhejein? (alert to hamesha jata hai) */
    fun tgClips(c: Context): Boolean = sp(c).getBoolean("tgClips", true)
    fun setTgClips(c: Context, v: Boolean) = sp(c).edit().putBoolean("tgClips", v).apply()

    // ---- Video kahan se: phone ka camera ya CP Plus DVR ----
    /** "phone" / "dvr" / "both" (phone + DVR saath) */
    fun source(c: Context): String = sp(c).getString("source", "phone") ?: "phone"
    fun isDvr(c: Context) = source(c) == "dvr"
    fun isBoth(c: Context) = source(c) == "both"
    fun usesDvr(c: Context) = source(c) == "dvr" || source(c) == "both"
    fun dvrIp(c: Context): String = sp(c).getString("dvrIp", "") ?: ""
    fun dvrUser(c: Context): String = sp(c).getString("dvrUser", "admin") ?: "admin"
    /** Sirf isi phone me rehta hai (allowBackup band hai). Kahin bheja ya dikhaya nahi jaata. */
    fun dvrPass(c: Context): String = sp(c).getString("dvrPass", "") ?: ""
    /** "1", "2", "1,2" ... */
    fun dvrCamsStr(c: Context): String = sp(c).getString("dvrCams", "1") ?: "1"
    fun dvrCams(c: Context): List<Int> = dvrCamsStr(c).split(",").mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 1..16 }.distinct().ifEmpty { listOf(1) }
    /** Clip kis stream se: "main" (saaf) / "sub" (halki, kam jagah) */
    fun dvrRec(c: Context): String = sp(c).getString("dvrRec", "main") ?: "main"
    fun setDvr(c: Context, ip: String, user: String, pass: String?, cams: String) {
        val e = sp(c).edit().putString("dvrIp", ip.trim()).putString("dvrUser", user.trim()).putString("dvrCams", cams)
        if (pass != null) e.putString("dvrPass", pass)
        e.apply()
    }
    fun setSource(c: Context, v: String) = sp(c).edit().putString("source", v).apply()
}
