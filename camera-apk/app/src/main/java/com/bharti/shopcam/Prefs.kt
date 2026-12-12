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

    fun camName(c: Context): String = sp(c).getString("camName", "Dukaan Camera") ?: "Dukaan Camera"
    fun setCamName(c: Context, v: String) = sp(c).edit().putString("camName", v).apply()
}
