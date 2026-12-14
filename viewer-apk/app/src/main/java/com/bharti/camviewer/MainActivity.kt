package com.bharti.camviewer

import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.InputType
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Dukaan Camera Viewer:
 *   Live  - camera phone ki seedhi picture (same WiFi)
 *   Clips - bani hui clip ki list, tap karo to chalegi
 */
class MainActivity : AppCompatActivity() {

    private val h = Handler(Looper.getMainLooper())
    private lateinit var root: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var bottom: LinearLayout
    private lateinit var subTitle: TextView
    private lateinit var content: FrameLayout

    // Live
    private lateinit var livePanel: FrameLayout
    private lateinit var liveImg: ImageView
    private lateinit var liveMsg: TextView
    private lateinit var liveBadge: TextView
    private lateinit var liveBtns: LinearLayout
    @Volatile private var liveOn = false
    @Volatile private var liveConn: HttpURLConnection? = null
    private var lastFrame: Bitmap? = null
    private var frames = 0
    private var fullScreen = false

    // Clips
    private lateinit var clipsPanel: LinearLayout
    private lateinit var clipsList: LinearLayout
    private lateinit var clipsHead: TextView
    private val thumbs = LruCache<String, Bitmap>(60)
    private val thumbPool = Executors.newFixedThreadPool(3)

    // Dhoondhna
    private lateinit var findPanel: LinearLayout
    private lateinit var findMsg: TextView
    private lateinit var findBtns: LinearLayout

    private lateinit var tabLive: TextView
    private lateinit var tabClips: TextView
    private lateinit var tabCam: TextView
    private lateinit var updBar: TextView
    private var camVersion = 0
    private lateinit var camSet: CamSettings
    private lateinit var zoneView: ZoneView
    private var tab = "live"
    private var connected = false
    private var searching = false
    private var camName = ""
    private var opens: JSONObject? = null
    private lateinit var opensBox: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Ui.MAROON_DARK
        build()
        if (Cam.code(this).isEmpty()) askCode(first = true) else search()
        WatchService.start(this)
        askPerms()
        SelfUpdate.check { banner() }
    }

    /** Alarm ke liye: notification ki ijazat, battery wali rok hatana, poori screen alarm */
    private fun askPerms() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 5)
        }
    }

    private fun batteryOk(): Boolean = try {
        (getSystemService(POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(packageName)
    } catch (e: Exception) { true }

    private fun fullScreenOk(): Boolean = if (Build.VERSION.SDK_INT >= 34) try {
        getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
    } catch (e: Exception) { true } else true

    /** Raat ka alarm theek se bajega? jo kami ho wo theek karwao */
    private fun alarmSetup() {
        val lines = ArrayList<String>()
        val rt = Cam.rtdb(this)
        lines.add(if (rt.startsWith("https://")) "✅ Firebase link mil gaya" else "❌ Firebase link nahi — camera phone me bharo, phir yahan dukaan ke WiFi par ek baar kholo")
        lines.add(if (Cam.alarmOn(this)) "✅ Alarm chalu" else "⛔ Alarm band hai")
        lines.add("Haal: " + WatchService.status)
        lines.add(if (batteryOk()) "✅ Battery ki rok nahi" else "❌ Battery bachat app ko sula degi — \"Theek karo\" dabao")
        lines.add(if (fullScreenOk()) "✅ Poori screen alarm ki ijazat" else "❌ Poori screen alarm ki ijazat nahi")
        val d = AlertDialog.Builder(this).setTitle("🔔 Raat ka alarm")
            .setMessage(lines.joinToString("\n\n"))
            .setPositiveButton(if (Cam.alarmOn(this)) "Alarm band karo" else "Alarm chalu karo") { _, _ ->
                Cam.setAlarmOn(this, !Cam.alarmOn(this))
                if (Cam.alarmOn(this)) WatchService.start(this) else WatchService.stop(this)
                toast(if (Cam.alarmOn(this)) "Alarm chalu" else "Alarm band")
            }
            .setNeutralButton("Theek karo") { _, _ -> fixAlarm() }
            .setNegativeButton("Firebase link") { _, _ -> askRtdb() }
        d.show()
    }

    private fun fixAlarm() {
        try {
            if (!batteryOk()) {
                startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:$packageName")))
                return
            }
            if (!fullScreenOk() && Build.VERSION.SDK_INT >= 34) {
                startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    android.net.Uri.parse("package:$packageName")))
                return
            }
            toast("Sab theek hai ✅")
        } catch (e: Exception) { toast("Settings nahi khuli") }
    }

    private fun askRtdb() {
        val et = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = "https://xxxx-default-rtdb.firebaseio.com"
            setText(Cam.rtdb(this@MainActivity)); textSize = 14f
        }
        val box = FrameLayout(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(et) }
        AlertDialog.Builder(this).setTitle("Firebase link")
            .setMessage("Camera phone me jo link bhara hai wahi. Dukaan ke WiFi par app kholne se ye apne aap aa jata hai.")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                Cam.setRtdb(this, et.text.toString())
                WatchService.stop(this); h.postDelayed({ WatchService.start(this) }, 800)
            }
            .setNegativeButton("Rehne do", null).show()
    }

    /** Camera se settings lao (Firebase link, khulne ke samay) */
    private fun loadCfg() {
        Thread {
            val j = Cam.getJson(Cam.url(this, "/cfg"), 3000) ?: return@Thread
            if (j.has("err")) return@Thread
            h.post {
                val rt = j.optString("rtdb")
                if (rt.startsWith("https://") && rt != Cam.rtdb(this)) {
                    Cam.setRtdb(this, rt)
                    WatchService.stop(this); h.postDelayed({ WatchService.start(this) }, 800)
                    toast("🔔 Raat ka alarm jud gaya")
                } else WatchService.start(this)
                opens = j.optJSONObject("opens")
                openHourCfg = j.optInt("open", 9)
                if (tab == "clips") renderOpens()
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        h.post(pingTick)
        if (connected && tab == "live") startLive()
    }

    override fun onPause() {
        super.onPause()
        h.removeCallbacks(pingTick)
        stopLive()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (fullScreen) { setFull(false); return }
        if (::zoneView.isInitialized && zoneView.drawing.isNotEmpty()) { zoneView.cancel(); liveBtns.visibility = View.VISIBLE; return }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    // ---------------- layout ----------------

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun build() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG) }

        // upar ki patti
        top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.MAROON)
            setPadding(dp(16), dp(12), dp(8), dp(12))
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(Ui.text(this, "Dukaan Camera", 19f, Color.WHITE, true))
        subTitle = Ui.text(this, "Jud raha hai…", 13f, Ui.GOLD)
        titles.addView(subTitle)
        top.addView(titles, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val gear = Ui.text(this, "⚙", 24f, Color.WHITE).apply {
            setPadding(dp(14), dp(4), dp(14), dp(4))
            setOnClickListener { settings() }
        }
        top.addView(gear)
        root.addView(top)
        updBar = Ui.text(this, "", 14f, Ui.MAROON_DARK, true).apply {
            setBackgroundColor(Ui.GOLD); gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8)); visibility = View.GONE
        }
        root.addView(updBar)

        content = FrameLayout(this)
        root.addView(content, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        buildLive(); buildClips()
        camSet = CamSettings(this) { z, g -> setZones(z, g) }
        content.addView(camSet.view, FrameLayout.LayoutParams(-1, -1))
        buildFind()

        // neeche ke do tab
        bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
        }
        tabLive = tabView("📹  Live") { showTab("live") }
        tabClips = tabView("🎞  Clips") { showTab("clips") }
        tabCam = tabView("⚙  Camera") { showTab("cam") }
        bottom.addView(tabLive, Ui.lp(0, dp(58), 1f))
        bottom.addView(tabClips, Ui.lp(0, dp(58), 1f))
        bottom.addView(tabCam, Ui.lp(0, dp(58), 1f))
        root.addView(bottom)

        setContentView(root)
        showFind("Camera dhoondh raha hai…", false)
        paintTabs()
    }

    private fun tabView(s: String, on: () -> Unit) = Ui.text(this, s, 16f, Ui.MUTED, true).apply {
        gravity = Gravity.CENTER
        setOnClickListener { on() }
    }

    private fun paintTabs() {
        for ((v, name) in listOf(tabLive to "live", tabClips to "clips", tabCam to "cam")) {
            val sel = tab == name
            v.setTextColor(if (sel) Ui.MAROON else Ui.MUTED)
            v.background = if (sel) Ui.round(Color.parseColor("#F3E4E6"), 0f) else null
        }
    }

    private fun buildLive() {
        livePanel = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        liveImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setOnClickListener { setFull(!fullScreen) }
        }
        livePanel.addView(liveImg, FrameLayout.LayoutParams(-1, -1))
        zoneView = ZoneView(this) { imgRect() }
        zoneView.onChanged = { which ->
            camSet.set(which, zoneView.str(if (which == "galla") zoneView.galla else zoneView.counter))
            liveBtns.visibility = View.VISIBLE
        }
        livePanel.addView(zoneView, FrameLayout.LayoutParams(-1, -1))

        liveMsg = Ui.text(this, "Jud raha hai…", 16f, Color.WHITE).apply { gravity = Gravity.CENTER }
        livePanel.addView(liveMsg, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))

        liveBadge = Ui.text(this, "● LIVE", 13f, Color.WHITE, true).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = Ui.round(Ui.RED, dp(12).toFloat())
            visibility = View.GONE
        }
        livePanel.addView(liveBadge, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            setMargins(dp(12), dp(12), 0, 0)
        })

        liveBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        val semi = Color.parseColor("#99000000")
        liveBtns.addView(Ui.pill(this, "▭ Dabba", semi) { zoneMenu() })
        liveBtns.addView(View(this), Ui.lp(dp(10), 1))
        liveBtns.addView(Ui.pill(this, "📷 Photo", semi) { savePhoto() })
        liveBtns.addView(View(this), Ui.lp(dp(10), 1))
        liveBtns.addView(Ui.pill(this, "⛶ Bada", semi) { setFull(!fullScreen) })
        livePanel.addView(liveBtns, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, dp(12), dp(12))
        })
        content.addView(livePanel, FrameLayout.LayoutParams(-1, -1))
    }

    private fun buildClips() {
        clipsPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(6))
        }
        clipsHead = Ui.text(this, "Clips", 16f, Ui.TEXT, true)
        head.addView(clipsHead, Ui.lp(0, -2, 1f))
        head.addView(Ui.pill(this, "↻ Taaza", Ui.MAROON) { loadClips() })
        clipsPanel.addView(head)
        opensBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0) }
        clipsPanel.addView(opensBox)
        val sc = ScrollView(this)
        clipsList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(12), dp(16))
        }
        sc.addView(clipsList)
        clipsPanel.addView(sc, Ui.lp(-1, 0, 1f))
        content.addView(clipsPanel, FrameLayout.LayoutParams(-1, -1))
    }

    private fun buildFind() {
        findPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            setBackgroundColor(Ui.BG)
        }
        findPanel.addView(Ui.text(this, "📡", 48f).apply { gravity = Gravity.CENTER })
        findMsg = Ui.text(this, "", 16f, Ui.TEXT).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(18)) }
        findPanel.addView(findMsg)
        findBtns = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        findBtns.addView(Ui.pill(this, "🔍  Dobara dhoondho", Ui.MAROON) { search() })
        findBtns.addView(View(this), Ui.lp(1, dp(10)))
        findBtns.addView(Ui.pill(this, "🔑  Code badlo", Color.parseColor("#8A7F7B")) { askCode(false) })
        findBtns.addView(View(this), Ui.lp(1, dp(10)))
        findBtns.addView(Ui.pill(this, "✏️  Camera ka IP khud daalo", Color.parseColor("#8A7F7B")) { askIp() })
        findPanel.addView(findBtns)
        content.addView(findPanel, FrameLayout.LayoutParams(-1, -1))
    }

    // ---------------- dhoondhna / jodna ----------------

    /** Live picture asal me ImageView ke kis hisse me dikh rahi hai */
    private fun imgRect(): android.graphics.RectF? {
        val d = liveImg.drawable ?: return null
        val r = android.graphics.RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        if (r.width() <= 0f || r.height() <= 0f) return null
        liveImg.imageMatrix.mapRect(r)
        r.offset(liveImg.paddingLeft.toFloat(), liveImg.paddingTop.toFloat())
        return r
    }

    private fun parseR(s: String): List<android.graphics.RectF> = s.split(";").mapNotNull { one ->
        val p = one.split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (p.size == 4) android.graphics.RectF(p[0], p[1], p[2], p[3]) else null
    }

    private fun setZones(z: String, g: String) {
        if (zoneView.drawing.isNotEmpty()) return
        zoneView.counter.clear(); zoneView.counter.addAll(parseR(z))
        zoneView.galla.clear(); zoneView.galla.addAll(parseR(g))
        zoneView.invalidate()
    }

    /** Naya update ho to upar peeli patti */
    private fun banner() {
        when {
            SelfUpdate.viewerLatest > SelfUpdate.current() -> {
                updBar.text = "📲 Viewer ka naya update hai — yahan dabao"
                updBar.setOnClickListener { SelfUpdate.run(this) }
                updBar.visibility = View.VISIBLE
            }
            camVersion > 0 && SelfUpdate.cameraLatest > camVersion -> {
                updBar.text = "📲 Camera app ka naya update hai — yahan dabao"
                updBar.setOnClickListener { showTab("cam") }
                updBar.visibility = View.VISIBLE
            }
            else -> updBar.visibility = View.GONE
        }
    }

    /** Camera se dabbe lao (live par dikhane ke liye) */
    private fun fetchZones() {
        Thread {
            val j = Cam.getJson(Cam.url(this, "/settings"), 5000) ?: return@Thread
            if (!j.has("items")) return@Thread
            h.post {
                setZones(j.optString("zone"), j.optString("galla"))
                camVersion = j.optJSONObject("st")?.optInt("version") ?: 0
                banner()
            }
        }.start()
    }

    private fun zoneMenu() {
        if (lastFrame == null) { toast("Pehle picture aane do"); return }
        val items = arrayOf(
            "🟨  ＋ Counter dabba jodo  (abhi " + zoneView.counter.size + ")",
            "💰  ＋ Galla dabba jodo  (abhi " + zoneView.galla.size + ")",
            "✕  Ek dabba hatao (us par tap karke)",
            "Counter ke sab dabbe hatao",
            "Galle ke sab dabbe hatao")
        AlertDialog.Builder(this).setTitle("Dabba")
            .setItems(items) { _, w ->
                when (w) {
                    0 -> { liveBtns.visibility = View.GONE; zoneView.start("zone") }
                    1 -> { liveBtns.visibility = View.GONE; zoneView.start("galla") }
                    2 -> {
                        if (zoneView.counter.isEmpty() && zoneView.galla.isEmpty()) toast("Koi dabba nahi hai")
                        else { liveBtns.visibility = View.GONE; zoneView.start("delete") }
                    }
                    3 -> { zoneView.counter.clear(); zoneView.invalidate(); camSet.set("zone", "") }
                    4 -> { zoneView.galla.clear(); zoneView.invalidate(); camSet.set("galla", "") }
                }
            }
            .setNegativeButton("Rehne do", null).show()
    }

    private fun showFind(msg: String, buttons: Boolean) {
        findMsg.text = msg
        findBtns.visibility = if (buttons) View.VISIBLE else View.GONE
        findPanel.visibility = View.VISIBLE
        livePanel.visibility = View.GONE
        clipsPanel.visibility = View.GONE
        camSet.view.visibility = View.GONE
    }

    private fun search() {
        if (searching) return
        searching = true; connected = false
        stopLive()
        showFind("Camera dhoondh raha hai…\n\nDono phone ek hi WiFi par hone chahiye.", false)
        subTitle.text = "Dhoondh raha hai…"
        Cam.find(this, { s -> findMsg.text = s + "\n\nDono phone ek hi WiFi par hone chahiye." }) { hp, name ->
            searching = false
            if (hp == null) {
                subTitle.text = "Camera nahi mila"
                showFind("Camera nahi mila 😕\n\n" +
                        "• Camera wale phone me \"Dukaan Camera\" chalu hai?\n" +
                        "• Dono phone ek hi WiFi par hain? (mobile data band karo)\n" +
                        "• Kuch router ek phone ko dusre se baat nahi karne dete (client isolation)", true)
            } else {
                camName = name ?: ""
                connected = true
                loadCfg()
                fetchZones()
                subTitle.text = "● " + (if (camName.isNotEmpty()) camName else "Camera") + "  ·  " + hp.substringBefore(":")
                showTab(tab)
            }
        }
    }

    private fun showTab(t: String) {
        tab = t; paintTabs()
        if (!connected) return
        findPanel.visibility = View.GONE
        livePanel.visibility = if (t == "live") View.VISIBLE else View.GONE
        clipsPanel.visibility = if (t == "clips") View.VISIBLE else View.GONE
        camSet.view.visibility = if (t == "cam") View.VISIBLE else View.GONE
        if (t == "live") startLive() else { stopLive(); zoneView.cancel(); liveBtns.visibility = View.VISIBLE }
        if (t == "clips") loadClips()
        if (t == "cam") camSet.load() else camSet.stopPoll()
    }

    /** Har 10 second camera ka haal (upar ki patti me) */
    private val pingTick = object : Runnable {
        override fun run() {
            if (connected) {
                val hp = Cam.host(this@MainActivity)
                Thread {
                    val j = Cam.ping(hp, 2500)
                    h.post {
                        if (!connected) return@post
                        if (j == null) {
                            subTitle.text = "⚠ Camera se judav nahi  ·  " + hp.substringBefore(":")
                        } else {
                            val nm = j.optString("name").ifEmpty { "Camera" }
                            val st = if (j.optBoolean("running")) "chalu" else "band hai!"
                            val ai = j.optString("ai")
                            subTitle.text = "● " + nm + " " + st + (if (ai.isNotEmpty()) "  ·  " + ai else "")
                        }
                    }
                }.start()
            }
            h.postDelayed(this, 10_000)
        }
    }

    // ---------------- Live ----------------

    private fun startLive() {
        if (liveOn || !connected) return
        liveOn = true
        liveMsg.text = "Jud raha hai…"; liveMsg.visibility = View.VISIBLE
        Thread { liveLoop() }.start()
        h.post(fpsTick)
    }

    private fun stopLive() {
        liveOn = false
        h.removeCallbacks(fpsTick)
        val k = liveConn; liveConn = null
        Thread { try { k?.disconnect() } catch (e: Exception) {} }.start()
        if (::liveBadge.isInitialized) liveBadge.visibility = View.GONE
    }

    private val fpsTick = object : Runnable {
        override fun run() {
            if (!liveOn) return
            if (frames > 0) {
                liveBadge.text = "● LIVE  " + frames + " fps"
                liveBadge.visibility = View.VISIBLE
                liveMsg.visibility = View.GONE
            }
            frames = 0
            h.postDelayed(this, 1000)
        }
    }

    private fun liveLoop() {
        while (liveOn) {
            try {
                val k = URL(Cam.url(this, "/live")).openConnection() as HttpURLConnection
                k.connectTimeout = 4000; k.readTimeout = 8000; k.useCaches = false
                liveConn = k
                val type = k.contentType ?: ""
                if (type.startsWith("application/json")) {
                    k.disconnect()
                    h.post {
                        liveOn = false
                        liveMsg.text = "Code galat hai 🔑\nCamera phone par jo 6 ank ka code hai wo daalo."
                        liveMsg.visibility = View.VISIBLE
                        askCode(false)
                    }
                    return
                }
                val ins = BufferedInputStream(k.inputStream, 128 * 1024)
                while (liveOn) {
                    val len = partLength(ins)
                    if (len <= 0) break
                    val buf = ByteArray(len)
                    var got = 0
                    while (got < len) {
                        val n = ins.read(buf, got, len - got)
                        if (n < 0) throw java.io.EOFException()
                        got += n
                    }
                    val bmp = BitmapFactory.decodeByteArray(buf, 0, len) ?: continue
                    h.post {
                        if (liveOn) { liveImg.setImageBitmap(bmp); lastFrame = bmp; frames++ }
                    }
                }
                k.disconnect()
            } catch (e: Exception) {
                if (liveOn) h.post {
                    liveBadge.visibility = View.GONE
                    liveMsg.text = "Camera se judav toota…\ndobara jod raha hai"
                    liveMsg.visibility = View.VISIBLE
                }
            }
            if (liveOn) try { Thread.sleep(2000) } catch (e: Exception) {}
        }
    }

    /** Agle tukde ke headers padho, Content-Length lautao (-1 = khatam) */
    private fun partLength(ins: InputStream): Int {
        var len = -1
        var seenHeader = false
        while (true) {
            val line = readLine(ins) ?: return -1
            if (line.isEmpty()) {
                if (seenHeader && len > 0) return len
                continue                    // boundary ke pehle/baad ki khaali line
            }
            if (line.startsWith("--")) continue
            seenHeader = true
            val i = line.indexOf(':')
            if (i > 0 && line.substring(0, i).trim().equals("Content-Length", true)) {
                len = line.substring(i + 1).trim().toIntOrNull() ?: -1
            }
        }
    }

    private fun readLine(ins: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = ins.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) break
            if (c != '\r'.code) sb.append(c.toChar())
            if (sb.length > 1000) break
        }
        return sb.toString()
    }

    private fun setFull(on: Boolean) {
        fullScreen = on
        top.visibility = if (on) View.GONE else View.VISIBLE
        bottom.visibility = if (on) View.GONE else View.VISIBLE
        val ctl = WindowInsetsControllerCompat(window, window.decorView)
        if (on) {
            ctl.hide(WindowInsetsCompat.Type.systemBars())
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ctl.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        WindowCompat.setDecorFitsSystemWindows(window, true)
    }

    private fun savePhoto() {
        val b = lastFrame ?: run { toast("Abhi picture nahi aayi"); return }
        val name = "Dukaan_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
        Thread {
            val ok = try {
                if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/DukaanCamera")
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)!!
                    contentResolver.openOutputStream(uri)!!.use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                } else {
                    val dir = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "DukaanCamera").apply { mkdirs() }
                    File(dir, name).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                }
                true
            } catch (e: Exception) { false }
            h.post { toast(if (ok) "📷 Photo gallery me save (DukaanCamera)" else "Photo save nahi hui") }
        }.start()
    }

    // ---------------- Clips ----------------

    /** Pichle 7 din dukaan kab khuli */
    private fun renderOpens() {
        opensBox.removeAllViews()
        val o = opens ?: return
        val keys = o.keys().asSequence().toList().sortedDescending().take(7)
        if (keys.isEmpty()) return
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = Ui.round(Color.parseColor("#FFF6E5"), dp(12).toFloat(), dp(1), Ui.GOLD)
        }
        card.addView(Ui.text(this, "🔓 Dukaan kab khuli", 14f, Ui.MAROON, true))
        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        for (k in keys) {
            val d = try { inFmt.parse(k) } catch (e: Exception) { null }
            val lbl = if (d != null) dayLabel(d.time) else k
            val t = o.optString(k)
            val late = lateOf(t)
            card.addView(Ui.text(this, lbl + "  —  " + t + (if (late) "  ⏰ late" else ""), 14f,
                if (late) Ui.RED else Ui.TEXT).apply { setPadding(0, dp(3), 0, 0) })
        }
        opensBox.addView(card)
    }

    private var openHourCfg = 9
    private fun lateOf(t: String): Boolean = try {
        val d = SimpleDateFormat("hh:mm a", Locale.US).parse(t)!!
        val c = Calendar.getInstance().apply { time = d }
        c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) > openHourCfg * 60 + 15
    } catch (e: Exception) { false }

    private fun loadClips() {
        clipsHead.text = "Clips  ·  la raha hai…"
        Thread {
            val j = Cam.getJson(Cam.url(this, "/clips"), 4000)
            h.post { showClips(j); renderOpens() }
        }.start()
    }

    private fun showClips(j: JSONObject?) {
        clipsList.removeAllViews()
        if (j == null) {
            clipsHead.text = "Clips"
            clipsList.addView(note("Camera se list nahi aayi.\nWiFi check karo aur ↻ Taaza dabao."))
            return
        }
        if (j.has("err")) {
            clipsHead.text = "Clips"
            clipsList.addView(note("Code galat hai 🔑  (⚙ me jaakar sahi code daalo)"))
            return
        }
        val arr = j.optJSONArray("clips")
        val n = arr?.length() ?: 0
        clipsHead.text = "Clips  ·  $n"
        if (arr == null || n == 0) {
            clipsList.addView(note("Abhi koi clip nahi bani."))
            return
        }
        var lastDay = ""
        for (i in 0 until n) {
            val c = arr.getJSONObject(i)
            val info = c.optJSONObject("info") ?: JSONObject()
            val at = info.optLong("at", c.optLong("at"))
            val day = dayLabel(at)
            if (day != lastDay) {
                lastDay = day
                clipsList.addView(Ui.text(this, day, 14f, Ui.MAROON, true).apply {
                    setPadding(dp(4), dp(14), 0, dp(6))
                })
            }
            clipsList.addView(clipRow(c, info, at))
        }
    }

    private fun note(s: String) = Ui.text(this, s, 15f, Ui.MUTED).apply {
        gravity = Gravity.CENTER; setPadding(dp(16), dp(40), dp(16), dp(16))
    }

    private fun dayLabel(t: Long): String {
        val a = Calendar.getInstance().apply { timeInMillis = t }
        val now = Calendar.getInstance()
        fun same(x: Calendar, y: Calendar) = x.get(Calendar.YEAR) == y.get(Calendar.YEAR) &&
                x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
        if (same(a, now)) return "Aaj"
        now.add(Calendar.DAY_OF_YEAR, -1)
        if (same(a, now)) return "Kal"
        return SimpleDateFormat("dd MMM yyyy, EEE", Locale("en", "IN")).format(Date(t))
    }

    private fun reasonLabel(r: String): String = when {
        r.startsWith("bola") -> "🗣 " + r
        r == "aadmi dikha" -> "🚶 Aadmi dikha"
        r == "test" -> "🧪 Test"
        r == "app" -> "🧾 Entry"
        r.isEmpty() -> "🎬 Clip"
        else -> "🎬 " + r
    }

    private fun clipRow(c: JSONObject, info: JSONObject, at: Long): View {
        val name = c.optString("name")
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(12), dp(8))
            background = Ui.round(Ui.CARD, dp(12).toFloat())
            elevation = dp(1).toFloat()
        }
        val img = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = Ui.round(Color.parseColor("#2A2A2A"), dp(8).toFloat())
            clipToOutline = true
        }
        row.addView(img, Ui.lp(dp(112), dp(64)))
        if (c.optBoolean("thumb")) loadThumb(name, img)

        val txt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        val time = SimpleDateFormat("hh:mm a", Locale.US).format(Date(at))
        txt.addView(Ui.text(this, time, 17f, Ui.TEXT, true))
        val bill = info.optString("bill")
        txt.addView(Ui.text(this, reasonLabel(info.optString("reason")) +
                (if (bill.isNotBlank()) "  ·  Bill $bill" else ""), 13f, Ui.MUTED).apply { maxLines = 1 })
        val mb = c.optLong("size") / (1024.0 * 1024.0)
        txt.addView(Ui.text(this, String.format(Locale.US, "%.1f MB", mb), 12f, Ui.MUTED))
        row.addView(txt, Ui.lp(0, -2, 1f))
        row.addView(Ui.text(this, "▶", 22f, Ui.MAROON))

        row.setOnClickListener {
            val title = dayLabel(at) + "  " + time + (if (bill.isNotBlank()) "  ·  Bill $bill" else "")
            startActivity(Intent(this, PlayerActivity::class.java)
                .putExtra("name", name).putExtra("title", title))
        }
        val wrap = LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)) }
        wrap.addView(row, Ui.lp(-1, -2))
        return wrap
    }

    private fun loadThumb(name: String, iv: ImageView) {
        thumbs.get(name)?.let { iv.setImageBitmap(it); return }
        iv.tag = name
        thumbPool.execute {
            try {
                val k = URL(Cam.url(this, "/thumb", "&name=" + Cam.enc(name))).openConnection() as HttpURLConnection
                k.connectTimeout = 3000; k.readTimeout = 5000
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val b = k.inputStream.use { BitmapFactory.decodeStream(it, null, opts) }
                k.disconnect()
                if (b != null) {
                    thumbs.put(name, b)
                    h.post { if (iv.tag == name) iv.setImageBitmap(b) }
                }
            } catch (e: Exception) {}
        }
    }

    // ---------------- settings ----------------

    private fun settings() {
        val hp = Cam.host(this)
        val items = arrayOf(
            "🔑  Code badlo  (abhi: " + Cam.code(this).ifEmpty { "—" } + ")",
            "🔍  Camera dobara dhoondho",
            "✏️  Camera ka IP khud daalo" + (if (hp.isNotEmpty()) "  (abhi: " + hp.substringBefore(":") + ")" else ""),
            "🔔  Raat ka alarm" + (if (WatchService.running) "  (chalu)" else "  (band)")
        )
        AlertDialog.Builder(this).setTitle("Settings")
            .setItems(items) { _, w ->
                when (w) {
                    0 -> askCode(false)
                    1 -> { Cam.setManual(this, false); Cam.setHost(this, ""); search() }
                    2 -> askIp()
                    3 -> alarmSetup()
                }
            }.setNegativeButton("Band", null).show()
    }

    private fun askCode(first: Boolean) {
        val et = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "6 ank ka code"
            setText(Cam.code(this@MainActivity))
            textSize = 22f; gravity = Gravity.CENTER
        }
        val box = FrameLayout(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(et) }
        AlertDialog.Builder(this)
            .setTitle(if (first) "Camera se jodo" else "Code badlo")
            .setMessage("Camera wale phone par \"Dukaan Camera\" app me jo 6 ank ka code dikhta hai, wo yahan daalo.")
            .setView(box)
            .setCancelable(!first)
            .setPositiveButton("Jodo") { _, _ ->
                val v = et.text.toString().trim()
                if (v.length < 4) { toast("Sahi code daalo"); askCode(first); return@setPositiveButton }
                Cam.setCode(this, v)
                if (connected) { stopLive(); showTab(tab) } else search()
            }
            .apply { if (!first) setNegativeButton("Rehne do", null) }
            .show()
    }

    private fun askIp() {
        val et = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            hint = "192.168.1.5"
            setText(Cam.host(this@MainActivity).substringBefore(":"))
            textSize = 20f; gravity = Gravity.CENTER
        }
        val box = FrameLayout(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(et) }
        AlertDialog.Builder(this)
            .setTitle("Camera ka IP")
            .setMessage("Apne aap na mile tab hi. Camera phone ki app me IP likha hota hai. Khaali chhodo to apne aap dhoondhega.")
            .setView(box)
            .setPositiveButton("Theek") { _, _ ->
                val v = et.text.toString().trim()
                if (v.isEmpty()) { Cam.setManual(this, false); Cam.setHost(this, "") }
                else { Cam.setManual(this, true); Cam.setHost(this, if (v.contains(":")) v else v + ":" + Cam.FIXED_PORT) }
                search()
            }
            .setNegativeButton("Rehne do", null)
            .show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
