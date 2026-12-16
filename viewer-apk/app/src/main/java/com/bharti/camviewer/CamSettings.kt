package com.bharti.camviewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/**
 * "⚙ Camera" tab: camera phone ki saari settings yahin se.
 * Kaun si settings hain, ye camera khud batata hai (/settings) - yahan bas dikhana hai.
 */
class CamSettings(private val a: Activity, private val onZones: (String, String) -> Unit) {

    private val h = Handler(Looper.getMainLooper())
    val view: ScrollView = ScrollView(a)
    private val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    @Volatile private var loading = false
    private var poll = false

    init {
        col.setPadding(dp(12), dp(8), dp(12), dp(24))
        view.addView(col)
    }

    private fun dp(v: Int) = Ui.dp(a, v)
    private fun toast(s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()

    fun load() {
        if (loading) return
        loading = true
        if (col.childCount == 0) col.addView(Ui.text(a, "Camera se settings la raha hai…", 15f, Ui.MUTED).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(40), 0, 0) })
        Thread {
            val j = Cam.getJson(Cam.url(a, "/settings"), 5000)
            h.post {
                loading = false
                if (j == null) { msgOnly("Camera se settings nahi aayi.\nDono phone ek WiFi par hain? Camera app nayi hai?"); return@post }
                if (j.has("err")) { msgOnly("Code galat hai 🔑"); return@post }
                if (!j.has("items")) { msgOnly("Camera phone ki app purani hai.\nUs phone me ek baar naya APK daalo, phir yahin se update ho jayega."); return@post }
                render(j)
                onZones(j.optString("zone"), j.optString("galla"))
            }
        }.start()
    }

    /** Update chal raha ho to har 2 second haal dekho */
    fun startPoll() { poll = true; h.removeCallbacks(pollTick); h.postDelayed(pollTick, 2000) }
    fun stopPoll() { poll = false; h.removeCallbacks(pollTick) }
    private val pollTick = Runnable { if (poll && view.isShown) load(); if (poll) startPoll() }

    private fun msgOnly(s: String) {
        col.removeAllViews()
        col.addView(Ui.text(a, s, 15f, Ui.MUTED).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(40), dp(8), dp(16)) })
        col.addView(Ui.pill(a, "↻ Dobara", Ui.MAROON) { load() })
    }

    private fun card(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = Ui.round(Ui.CARD, dp(12).toFloat())
        elevation = dp(1).toFloat()
    }

    private fun addCard(c: View) {
        col.addView(c, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(6)) })
    }

    private fun head(s: String) = Ui.text(a, s, 15f, Ui.MAROON, true).apply { setPadding(0, dp(4), 0, dp(6)) }

    private fun render(j: JSONObject) {
        val y = view.scrollY
        col.removeAllViews()
        val st = j.optJSONObject("st") ?: JSONObject()

        // ---- haal ----
        val s = card()
        s.addView(head("📊 Camera ka haal"))
        fun line(t: String) = s.addView(Ui.text(a, t, 14f, Ui.TEXT).apply { setPadding(0, dp(2), 0, dp(2)) })
        line((if (st.optBoolean("running")) "✅ Chalu — " else "⛔ Band — ") + st.optString("status"))
        if (st.optString("src") == "DVR") line("📡 DVR: " + st.optString("dvr"))
        if (st.optString("lens").isNotEmpty()) line("🔭 Lens: " + st.optString("lens"))
        if (st.optString("guard").isNotEmpty()) line(st.optString("guard"))
        line("🔔 Firebase: " + st.optString("firebase"))
        line("✈️ Telegram: " + st.optString("telegram"))
        line("🎙 Mic: " + (if (!st.optBoolean("mic")) "ijazat nahi" else if (st.optBoolean("micOn")) "chalu" else "band") +
                (if (st.optString("talk").isNotEmpty()) "  ·  baatein: " + st.optString("talk") else ""))
        line("💰 Galla: " + st.optString("galla"))
        line("🎞 Clip: " + st.optInt("clips") + "  ·  jagah " + st.optString("usedGb") + " GB")
        line("🌐 IP: " + st.optString("ip") + "   ·   App version: " + st.optInt("version"))
        addCard(s)

        // ---- settings, group ke hisaab se ----
        val items = j.optJSONArray("items") ?: JSONArray()
        var cur: LinearLayout? = null
        var curGroup = ""
        for (i in 0 until items.length()) {
            val itm = items.getJSONObject(i)
            val g = itm.optString("group")
            if (g != curGroup || cur == null) {
                cur?.let { c -> addCard(c) }
                val nc = card(); cur = nc; curGroup = g
                nc.addView(head(g))
            }
            val cc = cur!!
            cc.addView(row(itm))
            if (g.contains("Telegram") && (i + 1 >= items.length() || items.getJSONObject(i + 1).optString("group") != g)) {
                val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
                r.addView(Ui.pill(a, "Chat ID lao", Ui.MAROON) { act("findchat") })
                r.addView(View(a), Ui.lp(dp(8), 1))
                r.addView(Ui.pill(a, "Test bhejo", Ui.GREEN) { act("testtg") })
                cc.addView(r)
            }
        }
        cur?.let { c -> addCard(c) }

        // ---- buttons ----
        val b = card()
        b.addView(head("🧪 Test"))
        fun btn(t: String, color: Int, f: () -> Unit) {
            b.addView(Ui.pill(a, t, color) { f() }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        }
        btn("🎬 Test clip banao", Ui.MAROON) { act("testclip") }
        if (st.optString("src") == "DVR") btn("📡 DVR check karo", Ui.GREEN) { act("testdvr") }
        btn("🚨 Test alarm bhejo", Ui.RED) { act("testalarm") }
        btn("🔄 Camera dobara chalu karo", Color.parseColor("#8A7F7B")) { act("restartcam") }
        addCard(b)

        // ---- update ----
        val u = card()
        u.addView(head("📲 Update"))
        val latest = st.optInt("latest")
        val camLatest = maxOf(latest, SelfUpdate.cameraLatest)
        u.addView(Ui.text(a, "Camera app: version " + st.optInt("version") +
                (if (camLatest > 0) "   ·   naya: $camLatest" else "") +
                (if (camLatest > st.optInt("version")) "  📲" else "  ✅"), 14f))
        u.addView(Ui.text(a, "Viewer app: version " + SelfUpdate.current() +
                (if (SelfUpdate.viewerLatest > 0) "   ·   naya: " + SelfUpdate.viewerLatest else "") +
                (if (SelfUpdate.viewerLatest > SelfUpdate.current()) "  📲" else "  ✅"), 14f))
        val um = st.optString("update")
        if (um.isNotEmpty()) u.addView(Ui.text(a, um, 14f, Ui.MAROON, true).apply { setPadding(0, dp(4), 0, 0) })
        u.addView(Ui.text(a, "Camera phone khud naya APK utaarega. Android ke niyam se wahan ek baar \"Install\" dabana padega.",
            12f, Ui.MUTED).apply { setPadding(0, dp(4), 0, dp(6)) })
        u.addView(Ui.pill(a, "📲 Camera app update karo", Ui.MAROON) { act("update"); startPoll() },
            LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        u.addView(Ui.pill(a, "📱 Is Viewer app ka update", Color.parseColor("#8A7F7B")) { SelfUpdate.run(a) },
            LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        addCard(u)

        // update khatam ho gaya to haal dekhna band
        if (poll && (um.startsWith("✅") || um.startsWith("❌") || um.startsWith("📲") || um.startsWith("⚠️"))) stopPoll()
        view.post { view.scrollTo(0, y) }
    }

    private fun row(item: JSONObject): View {
        val it = item
        val k = it.optString("k"); val type = it.optString("type")
        val label = it.optString("label"); val v = it.optString("v"); val help = it.optString("help")
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        if (type == "bool") {
            val sw = Switch(a).apply {
                text = label; textSize = 15f; isChecked = v == "true"
                setOnCheckedChangeListener { _, on -> set(k, if (on) "true" else "false") }
            }
            box.addView(sw)
        } else {
            val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            r.addView(Ui.text(a, label, 15f, Ui.TEXT), Ui.lp(0, -2, 1f))
            val shown = when (type) {
                "choice" -> optLabel(it, v)
                "password" -> if (v.isEmpty()) "— bharo" else "✅ bhara hai"
                else -> if (v.isEmpty()) "— bharo" else if (k == "tgToken") v.take(8) + "…" else v
            }
            r.addView(Ui.text(a, "$shown  ›", 14f, Ui.MAROON, true).apply { maxWidth = dp(190); maxLines = 2; gravity = Gravity.END })
            r.setOnClickListener { when (type) { "choice" -> pick(item); "password" -> editPass(k, label, help); else -> edit(k, label, v, help) } }
            box.addView(r)
        }
        if (help.isNotEmpty() && type != "text") box.addView(Ui.text(a, help, 12f, Ui.MUTED).apply { setPadding(0, dp(2), 0, 0) })
        return box
    }

    private fun optLabel(it: JSONObject, v: String): String {
        val o = it.optJSONArray("opts") ?: return v
        for (i in 0 until o.length()) { val p = o.getJSONArray(i); if (p.optString(0) == v) return p.optString(1) }
        return v
    }

    private fun pick(it: JSONObject) {
        val o = it.optJSONArray("opts") ?: return
        val vals = Array(o.length()) { i -> o.getJSONArray(i).optString(0) }
        val labels: Array<CharSequence> = Array(o.length()) { i -> o.getJSONArray(i).optString(1) }
        val cur = vals.indexOf(it.optString("v"))
        AlertDialog.Builder(a).setTitle(it.optString("label"))
            .setSingleChoiceItems(labels, cur) { d, w -> d.dismiss(); set(it.optString("k"), vals[w]) }
            .setNegativeButton("Rehne do", null).show()
    }

    private fun edit(k: String, label: String, v: String, help: String) {
        val et = EditText(a).apply {
            setText(v); textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            if (help.isNotEmpty()) hint = help
        }
        val box = FrameLayout(a).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(et) }
        AlertDialog.Builder(a).setTitle(label).setView(box)
            .setPositiveButton("Save") { _, _ -> set(k, et.text.toString().trim()) }
            .setNegativeButton("Rehne do", null).show()
    }

    /** Password: chhupa hua, pehle se kuch nahi bhara, aur yahan (Viewer me) kahin save nahi hota */
    private fun editPass(k: String, label: String, help: String) {
        val et = EditText(a).apply {
            textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "naya password"
        }
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), 0); addView(et) }
        if (help.isNotEmpty()) box.addView(Ui.text(a, help, 12f, Ui.MUTED).apply { setPadding(0, dp(4), 0, 0) })
        AlertDialog.Builder(a).setTitle(label).setView(box)
            .setPositiveButton("Save") { _, _ -> val p = et.text.toString(); if (p.isNotEmpty()) set(k, p) }
            .setNegativeButton("Rehne do", null).show()
    }

    fun set(k: String, v: String) {
        Thread {
            val j = Cam.getJson(Cam.url(a, "/set", "&k=" + Cam.enc(k) + "&v=" + Cam.enc(v)), 6000)
            h.post {
                when {
                    j == null -> toast("Camera tak nahi pahuncha — WiFi check karo")
                    j.has("err") -> toast("Nahi laga: " + j.optString("err"))
                    j.optString("warn").isNotEmpty() -> toast("⚠️ " + j.optString("warn"))
                    else -> toast("✅ Camera par lag gaya")
                }
                if (k == "rtdb" && v.startsWith("https://")) { Cam.setRtdb(a, v); WatchService.stop(a); h.postDelayed({ WatchService.start(a) }, 800) }
                h.postDelayed({ load() }, 1500)
            }
        }.start()
    }

    private fun act(name: String) {
        toast("Bhej raha hoon…")
        Thread {
            val j = Cam.getJson(Cam.url(a, "/act", "&a=" + Cam.enc(name)), 25000)
            h.post {
                val m = j?.optString("msg")?.ifEmpty { null } ?: "Camera tak nahi pahuncha"
                if (name == "testdvr" && j != null) AlertDialog.Builder(a).setTitle("📡 DVR check").setMessage(m).setPositiveButton("Theek", null).show()
                else toast(m)
                h.postDelayed({ load() }, 1500)
            }
        }.start()
    }
}
