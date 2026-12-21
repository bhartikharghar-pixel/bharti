package com.bharti.pro.data

import android.content.Context
import org.json.JSONObject

/**
 * lang.js / lang-dict.js jaisa: screen ke shabd Hinglish / हिंदी / English. Sirf dikhawa — hisaab, data aur print nahi badalte.
 * Shabdkosh website ka hi (assets/lang-dict.json, lang-dict.js ke D se bana). Hinglish = kuch nahi badalta.
 */
object Lang {
    @Volatile var code: String = "hl"; private set
    private var map: Map<String, String> = emptyMap()

    fun init(ctx: Context) {
        code = ctx.getSharedPreferences("bj", Context.MODE_PRIVATE).getString("bj_lang", "hl") ?: "hl"
        if (code != "hi" && code != "en") { map = emptyMap(); return }
        val col = if (code == "hi") 0 else 1
        map = try {
            val o = JSONObject(ctx.assets.open("lang-dict.json").bufferedReader().use { it.readText() })
            val m = HashMap<String, String>()
            o.keys().forEach { k -> val a = o.getJSONArray(k); val v = a.optString(col, ""); if (v.isNotEmpty() && v != k) m[k] = v }
            m
        } catch (_: Exception) { emptyMap() }
    }

    fun set(ctx: Context, v: String) { ctx.getSharedPreferences("bj", Context.MODE_PRIVATE).edit().putString("bj_lang", v).apply(); init(ctx) }

    private val ws = Regex("\\s+")
    fun t(s: String): String {
        if (map.isEmpty() || s.isEmpty() || s.length > 400) return s
        val k = s.replace(ws, " ").trim()
        return map[k] ?: s
    }
}

/** Screen ka shabd chuni bhasha me (Lang.t) */
fun tr(s: String): String = Lang.t(s)
