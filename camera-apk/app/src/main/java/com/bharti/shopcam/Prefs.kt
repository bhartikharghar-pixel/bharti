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
    fun openHour(c: Context): Int = sp(c).getInt("openHour", 10)
    fun closeHour(c: Context): Int = sp(c).getInt("closeHour", 21)
    fun setHours(c: Context, o: Int, cl: Int) = sp(c).edit().putInt("openHour", o).putInt("closeHour", cl).apply()

    /** Counter ka ilaaka (0..1 me), "l,t,r,b" */
    fun zone(c: Context): android.graphics.RectF? {
        val s = sp(c).getString("zone", null) ?: return null
        val p = s.split(",").mapNotNull { it.toFloatOrNull() }
        return if (p.size == 4) android.graphics.RectF(p[0], p[1], p[2], p[3]) else null
    }
    fun setZone(c: Context, r: android.graphics.RectF?) {
        val e = sp(c).edit()
        if (r == null) e.remove("zone") else e.putString("zone", "${r.left},${r.top},${r.right},${r.bottom}")
        e.apply()
    }

    fun camName(c: Context): String = sp(c).getString("camName", "Dukaan Camera") ?: "Dukaan Camera"
    fun setCamName(c: Context, v: String) = sp(c).edit().putString("camName", v).apply()

    /** Telegram alert (@BotFather se bot ka token) */
    fun tgToken(c: Context): String = sp(c).getString("tgToken", "") ?: ""
    fun tgChat(c: Context): String = sp(c).getString("tgChat", "") ?: ""
    fun setTg(c: Context, t: String, ch: String) =
        sp(c).edit().putString("tgToken", t.trim()).putString("tgChat", ch.trim()).apply()

    /** Entry/clip banne par bhi Telegram bhejein? (alert to hamesha jata hai) */
    fun tgClips(c: Context): Boolean = sp(c).getBoolean("tgClips", false)
    fun setTgClips(c: Context, v: Boolean) = sp(c).edit().putBoolean("tgClips", v).apply()
}
