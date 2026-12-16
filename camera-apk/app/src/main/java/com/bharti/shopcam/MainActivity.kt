package com.bharti.shopcam

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import android.widget.FrameLayout
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ek hi saada screen: haalat, jodne ka code, clip ki list, settings. */
class MainActivity : AppCompatActivity() {

    private lateinit var statusT: TextView
    private lateinit var tgT: TextView
    private lateinit var guardT: TextView
    private lateinit var codeT: TextView
    private lateinit var listL: LinearLayout
    private lateinit var aiT: TextView
    private lateinit var statT: TextView
    private lateinit var preview: ImageView
    private lateinit var overlay: Overlay
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); h.postDelayed(this, 3000) }
    }
    // tasveer tez badalti hai, baaki hisaab har 3 second
    private val frameTick = object : Runnable {
        override fun run() {
            CamService.frame?.let { if (!it.isRecycled) preview.setImageBitmap(it) }
            overlay.boxes = CamService.boxes
            overlay.invalidate()
            h.postDelayed(this, 150)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        root.addView(col)
        setContentView(root)

        col.addView(title("📹 Dukaan Camera"))

        // Live camera + uske upar AI ke dabbe
        preview = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; setBackgroundColor(0xFF000000.toInt()) }
        overlay = Overlay(this).apply {
            zone = Prefs.zone(this@MainActivity)
            onZone = { r ->
                Prefs.addZone(this@MainActivity, r)
                drawMode = false
                toast("Counter dabba jud gaya")
                refresh()
            }
        }
        val camBox = FrameLayout(this)
        val fp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        camBox.addView(preview as View, fp)
        camBox.addView(overlay as View, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        col.addView(camBox, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(260)))
        val zrow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        zrow.addView(btn("＋ Counter dabba jodo") {
            overlay.startDraw()
            toast("Counter ke do kone dabao — pehle baaya-upar, phir daaya-niche")
        }, 1f)
        zrow.addView(btn("Counter dabbe hatao") {
            Prefs.clearZone(this); overlay.zone = null; overlay.invalidate(); refresh()
        }, 1f)
        col.addView(zrow)
        overlay.galla = Prefs.gallas(this)
        overlay.onGalla = { r ->
            Prefs.addGalla(this, r)
            toast("Galla ka dabba save ho gaya 💰")
            refresh()
        }
        val grow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        grow2.addView(btn("＋ Galla dabba jodo") {
            overlay.startDraw("galla")
            toast("Galle (paise ke draw) ke upar ungli kheencho — chhota dabba bhi chalega")
        }, 1f)
        grow2.addView(btn("Galla dabbe hatao") {
            Prefs.clearGalla(this); overlay.galla = emptyList(); overlay.invalidate(); refresh()
        }, 1f)
        col.addView(grow2)
        col.addView(body("Galle ke dabbe me haath ya draw hila to: poori clip phone me + chhoti clip Telegram par."))
        col.addView(body("Ilaaka banane ke do tarike: tasveer par ungli kheencho, " +
                "ya counter ke do kone dabao (baaya-upar, phir daaya-niche). " +
                "Is waqt page scroll nahi hoga."))

        statusT = body("…"); col.addView(statusT)

        col.addView(title("Jodne ka code"))
        codeT = TextView(this).apply {
            textSize = 30f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        }
        col.addView(codeT)
        col.addView(body("Dukaan wali app me Settings > Camera me ye code daalo. Dono phone ek hi WiFi par hone chahiye."))
        col.addView(btn("Naya code banao") { Prefs.newPairCode(this); refresh() })

        col.addView(title("Camera"))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("Chalu karo") { ensurePermsThenStart() }, 1f)
        row.addView(btn("Band karo") {
            Prefs.sp(this).edit().putBoolean("autoStart", false).apply()
            CamService.stop(this); h.postDelayed({ refresh() }, 600)
        }, 1f)
        col.addView(row)
        col.addView(btn("Abhi ek clip banao (test)") {
            if (CamService.running) { CamService.trigger(this, "test", "") ; toast("Clip ban raha hai… 20 second") }
            else toast("Pehle camera chalu karo")
        })

        col.addView(title("📡 Video kahan se"))
        col.addView(spinner("Video", listOf("Is phone ka camera", "CP Plus DVR (taar wale camera)", "Phone + DVR (teeno saath)"),
            listOf("phone", "dvr", "both"), Prefs.source(this)) {
            if (it != Prefs.source(this)) { Prefs.setSource(this, it); restartIfRunning(); refresh()
                if (it != "phone" && Prefs.dvrIp(this).isBlank()) dvrDialog() }
        })
        val drow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        drow.addView(btn("DVR settings bharo") { dvrDialog() }, 1f)
        drow.addView(btn("DVR check karo") { dvrTest() }, 1f)
        col.addView(drow)
        col.addView(body("DVR chuna to ye phone dukaan ke TP-Link WiFi par hi rakho. Password sirf isi phone me rehta hai."))

        col.addView(title("🤖 AI (phone par hi, internet nahi)"))
        aiT = body("…"); col.addView(aiT)

        val aiBox = CheckBox(this).apply {
            text = "AI chalu karo (aadmi pehchanna)"; isChecked = Prefs.aiOn(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setAiOn(this@MainActivity, v); restartIfRunning() }
        }
        col.addView(aiBox)
        val pc = CheckBox(this).apply {
            text = "Aadmi dikhte hi clip banao"; isChecked = Prefs.clipOnPerson(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setClipOnPerson(this@MainActivity, v) }
        }
        col.addView(pc)
        val vo = CheckBox(this).apply {
            text = "Aawaz sunkar clip (payment, paisa, haar…)"
            isChecked = VoiceTrigger.enabled(this@MainActivity)
            setOnCheckedChangeListener { _, v ->
                VoiceTrigger.setEnabled(this@MainActivity, v)
                if (v) ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.RECORD_AUDIO), 8)
                restartIfRunning()
            }
        }
        col.addView(vo)
        col.addView(body("Phone ke andar ka Hindi model sunta hai — internet nahi, beep nahi. " +
                "Shor me har baar sahi nahi pakdega; counter ke paas rakha phone sabse achha sunta hai."))
        col.addView(btn("Sunne wale shabd badlo") { editWords() })

        col.addView(spinner("Dukaan khaali ka alert", listOf("3 min", "5 min", "10 min", "20 min", "Band"),
            listOf("3", "5", "10", "20", "9999"), Prefs.emptyMin(this).toString()) { Prefs.setEmptyMin(this, it.toInt()) })
        col.addView(spinner("Counter par zyada der ka alert", listOf("5 min", "10 min", "15 min", "30 min", "Band"),
            listOf("5", "10", "15", "30", "9999"), Prefs.loiterMin(this).toString()) { Prefs.setLoiterMin(this, it.toInt()) })

        col.addView(title("🛡 Dukaan ka samay aur raat ka pehra"))
        val hrsShow = (0..23).map { hr -> String.format(Locale.US, "%d:00 %s", if (hr % 12 == 0) 12 else hr % 12, if (hr < 12) "AM" else "PM") }
        val hrsVal = (0..23).map { it.toString() }
        col.addView(spinner("Dukaan khulti hai", hrsShow, hrsVal, Prefs.openHour(this).toString()) {
            Prefs.setHours(this, it.toInt(), Prefs.closeHour(this)); refresh() })
        col.addView(spinner("Dukaan band hoti hai", hrsShow, hrsVal, Prefs.closeHour(this).toString()) {
            Prefs.setHours(this, Prefs.openHour(this), it.toInt()); refresh() })
        val gd = CheckBox(this).apply {
            text = "Raat ka pehra chalu (band ke baad halchal = alarm)"; isChecked = Prefs.guardOn(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setGuardOn(this@MainActivity, v) }
        }
        col.addView(gd)
        col.addView(body("Band hone ke baad 5 minute sab shaant raha to pehra chalu hota hai. " +
                "Phir koi halchal, torch/light ya tez awaaz hui to: Telegram + ghar wale Viewer phone me alarm. " +
                "Subah khulne se 1 ghanta pehle pehra hat jata hai; pehli halchal = \"Dukaan khuli\" ka message " +
                "(khulne ke samay se 15 min baad = Late)."))
        col.addView(body("Ghar tak alarm ke liye Firebase Realtime Database ka link (https://…firebaseio.com ya …firebasedatabase.app):"))
        val rt = EditText(this).apply {
            hint = "https://xxxx-default-rtdb.firebaseio.com"; setText(Prefs.rtdbUrl(this@MainActivity)); setSingleLine()
        }
        col.addView(rt)
        guardT = body("…"); col.addView(guardT)
        val grow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        grow.addView(btn("Save") { Prefs.setRtdbUrl(this, rt.text.toString()); toast("Save ho gaya"); refresh() }, 1f)
        grow.addView(btn("Test alarm bhejo") {
            Prefs.setRtdbUrl(this, rt.text.toString())
            guardT.text = "Bhej raha hoon…"
            Thread {
                val ok = Remote.push(this, "alarm", "🧪 TEST ALARM — sab theek hai", CamService.frame)
                h.post { toast(if (ok) "Bhej diya ✅ — Viewer phone me alarm bajna chahiye" else "Nahi gaya: " + Remote.lastErr); refresh() }
            }.start()
        }, 1f)
        col.addView(grow)

        col.addView(title("🗣 Baatein Telegram par (awaaz)"))
        val tk = CheckBox(this).apply {
            text = "Dukaan khuli ho tab baatein record karke Telegram par bhejo"
            isChecked = Prefs.talkOn(this@MainActivity)
            setOnCheckedChangeListener { _, v ->
                Prefs.setTalkOn(this@MainActivity, v)
                if (v) ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.RECORD_AUDIO), 6)
                restartIfRunning()
            }
        }
        col.addView(tk)
        col.addView(spinner("Kitni awaaz pakde", listOf("Kam (sirf saaf/tez baat)", "Medium", "Zyada (dheemi baat bhi)"),
            listOf("25", "15", "8"), Prefs.talkThr(this).toString()) { Prefs.setTalkThr(this, it.toInt()) })
        col.addView(body("Sirf bolne wala hissa jata hai (khaamoshi nahi), ek tukda zyada se zyada 1 minute. " +
                "Staff ko bata dena ki dukaan me camera aur mic chalu hai."))

        col.addView(title("📊 Aaj ka hisaab"))
        statT = body("…"); col.addView(statT)
        col.addView(btn("Purane din dekho") { showDays() })

        col.addView(title("Alert mere phone par (Telegram)"))
        col.addView(body("Dukaan khaali ya counter par zyada der — alert tumhare phone par " +
                "Telegram se aayega, tasveer ke saath. Kahin se bhi, mufat.\n" +
                "1) Telegram me @BotFather kholo, /newbot likho, naam do\n" +
                "2) Jo token mile wo yahan paste karo\n" +
                "3) Apne naye bot ko Telegram me 'hi' bhejo\n" +
                "4) Niche 'Chat ID lao' dabao"))
        val tkn = EditText(this).apply {
            hint = "Bot token (123456:AAE…)"; setText(Prefs.tgToken(this@MainActivity)); setSingleLine()
        }
        col.addView(tkn)
        val cht = EditText(this).apply {
            hint = "Chat ID"; setText(Prefs.tgChat(this@MainActivity)); setSingleLine()
        }
        col.addView(cht)
        tgT = body("…"); col.addView(tgT)
        val trow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        trow.addView(btn("Save") {
            Prefs.setTg(this, tkn.text.toString(), cht.text.toString())
            toast("Save ho gaya"); refresh()
        }, 1f)
        trow.addView(btn("Chat ID lao") {
            Prefs.setTg(this, tkn.text.toString(), cht.text.toString())
            tgT.text = "Dhoondh raha hoon…"
            Thread {
                val id = Tg.findChat(this)
                h.post {
                    if (id.isNotBlank()) {
                        cht.setText(id)
                        Prefs.setTg(this, tkn.text.toString(), id)
                        toast("Mil gaya: " + id)
                    } else toast("Nahi mila: " + Tg.lastErr)
                    refresh()
                }
            }.start()
        }, 1f)
        trow.addView(btn("Test") {
            Prefs.setTg(this, tkn.text.toString(), cht.text.toString())
            tgT.text = "Bhej raha hoon…"
            Thread {
                val ok = Tg.photo(this, "✅ Test — " + Prefs.camName(this) + " jud gaya",
                    CamService.frame)
                h.post { toast(if (ok) "Telegram par pahunch gaya ✅" else "Nahi gaya: " + Tg.lastErr); refresh() }
            }.start()
        }, 1f)
        col.addView(trow)
        val tc = CheckBox(this).apply {
            text = "Har clip par bhi message bhejo (sirf alert nahi)"
            isChecked = Prefs.tgClips(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setTgClips(this@MainActivity, v) }
        }
        col.addView(tc)

        col.addView(title("Settings"))
        col.addView(spinner("Video quality", listOf("4K (UHD)", "1080p (FHD)", "720p (HD)", "SD"),
            listOf("UHD", "FHD", "HD", "SD"), Prefs.quality(this)) { Prefs.setQuality(this, it); restartIfRunning() })
        col.addView(spinner("Lens", listOf("Normal (1x)", "Wide (0.6x)", "Apne aap (din Wide, raat Normal)"),
            listOf("normal", "wide", "auto"), Prefs.lens(this)) { Prefs.setLens(this, it); restartIfRunning() })
        col.addView(body("Wide me dukaan zyada dikhti hai, par andhere me picture kamzor aur kai phone par 4K nahi milta. " +
                "Lens ki haalat upar camera ki jaankari me dikhegi."))
        col.addView(spinner("Kitne din rakhein", listOf("7 din", "15 din", "30 din", "60 din", "90 din"),
            listOf("7", "15", "30", "60", "90"), Prefs.keepDays(this).toString()) { Prefs.setKeepDays(this, it.toInt()); Clips.cleanup(this); refresh() })
        col.addView(spinner("Zyada se zyada jagah", listOf("20 GB", "50 GB", "100 GB", "200 GB"),
            listOf("20", "50", "100", "200"), Prefs.maxGb(this).toString()) { Prefs.setMaxGb(this, it.toInt()); Clips.cleanup(this); refresh() })
        val au = CheckBox(this).apply {
            text = "Awaaz bhi record karo"; isChecked = Prefs.audio(this@MainActivity)
            setOnCheckedChangeListener { _, v ->
                Prefs.setAudio(this@MainActivity, v)
                if (v) ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.RECORD_AUDIO), 7)
                restartIfRunning()
            }
        }
        col.addView(au)
        col.addView(body("Awaaz band rakhna behtar hai — customer ki baatein record karna alag kanooni cheez hai."))

        col.addView(title("Clip"))
        listL = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listL)

        refresh()
        // pehle chalu tha (phone restart / update) to khulte hi apne aap chalu
        if (!CamService.running && Prefs.sp(this).getBoolean("autoStart", false)) ensurePermsThenStart()
        try { getSystemService(android.app.NotificationManager::class.java).cancel(77) } catch (e: Exception) {}
    }

    override fun onResume() {
        super.onResume(); h.post(tick)
        CamService.svc?.setLive(true); h.post(frameTick)
    }
    override fun onPause() {
        super.onPause(); h.removeCallbacks(tick)
        CamService.svc?.setLive(false); h.removeCallbacks(frameTick)
    }

    /** DVR ka IP, user, password aur camera - ek baar bharna */
    private fun dvrDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        fun et(hint: String, v: String, pass: Boolean = false) = EditText(this).apply {
            this.hint = hint; setText(v); setSingleLine()
            inputType = if (pass) android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                        else android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val ip = et("DVR ka IP (jaise 192.168.0.100)", Prefs.dvrIp(this))
        val us = et("User (aksar admin)", Prefs.dvrUser(this))
        val pw = et(if (Prefs.dvrPass(this).isEmpty()) "Password" else "Password (bhara hai — badalna ho to hi likho)", "", true)
        box.addView(ip); box.addView(us); box.addView(pw)
        box.addView(TextView(this).apply { text = "Kaunse camera:"; setPadding(0, dp(10), 0, 0) })
        val cur = Prefs.dvrCams(this)
        val cbs = (1..4).map { n -> CheckBox(this).apply { text = "CAM$n"; isChecked = n in cur } }
        val cr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (c in cbs) cr.addView(c)
        box.addView(cr)
        AlertDialog.Builder(this).setTitle("CP Plus DVR").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Save") { _, _ ->
                val cams = cbs.withIndex().filter { it.value.isChecked }.joinToString(",") { (it.index + 1).toString() }.ifEmpty { "1" }
                val ipv = ip.text.toString().trim().substringAfter("://").substringBefore("/").substringBefore(":")
                Prefs.setDvr(this, ipv, us.text.toString().trim().ifEmpty { "admin" },
                    pw.text.toString().ifEmpty { null }, cams)
                toast("Save ho gaya")
                if (Prefs.usesDvr(this)) restartIfRunning()
                refresh()
            }
            .setNegativeButton("Rehne do", null).show()
    }

    private fun dvrTest() {
        toast("DVR se jud raha hai…")
        Thread {
            val r = Dvr.test(this)
            h.post { AlertDialog.Builder(this).setTitle("DVR check").setMessage(r).setPositiveButton("Theek", null).show() }
        }.start()
    }

    private fun restartIfRunning() {
        if (CamService.running) { CamService.stop(this); h.postDelayed({ CamService.start(this) }, 900) }
    }

    private fun ensurePermsThenStart() {
        val need = ArrayList<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.CAMERA)
        // mic ek baar maang lo (Viewer se baad me awaaz wale kaam chalu ho sakein); mana kiya to bhi camera chalega
        val micMissing = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        if (micMissing && (need.isNotEmpty() || !Prefs.sp(this).getBoolean("askedMic", false))) {
            Prefs.sp(this).edit().putBoolean("askedMic", true).apply()
            need.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) { ActivityCompat.requestPermissions(this, need.toTypedArray(), 9); return }
        CamService.start(this); h.postDelayed({ refresh() }, 1200)
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        if (rc == 9 && r.isNotEmpty() && r[0] == PackageManager.PERMISSION_GRANTED) ensurePermsThenStart()
    }

    private fun refresh() {
        codeT.text = Prefs.pairCode(this)
        val used = Clips.usedBytes(this) / (1024.0 * 1024 * 1024)
        val n = Clips.list(this).size
        statusT.text = (if (CamService.running) "✅ Chalu — " + CamService.status else "⛔ Band") +
                (if (Prefs.usesDvr(this)) "\n📡 DVR: " + (CamService.svc?.dvrSummary() ?: Dvr.msg) else "") +
                "\nClip: $n   jagah: %.2f GB / %d GB".format(used, Prefs.maxGb(this)) +
                "\nWiFi: " + (LanServer.myIp() ?: "—") + ":" + (if (LanServer.port > 0) LanServer.port.toString() else "—") +
                (if (CamService.viewers.get() > 0) "   👁 dekh rahe: " + CamService.viewers.get() else "") +
                (if (CamService.lensMsg.isNotEmpty()) "\nLens: " + CamService.lensMsg else "") +
                "\nQuality: " + Prefs.quality(this) + "   rakhna: " + Prefs.keepDays(this) + " din"
        overlay.zone = Prefs.zone(this)
        overlay.galla = Prefs.gallas(this)
        val op = Prefs.opens(this).optString(Stats.today(), "")
        guardT.text = (if (Guard.state.isNotEmpty()) Guard.state + "\n" else "") +
                (if (Prefs.talkOn(this)) "🗣 Baatein: " + Talk.msg.ifEmpty { "—" } + "\n" else "") +
                (if (Prefs.gallas(this).isNotEmpty()) "💰 Galla: aaj ${Galla.count} baar" + (if (Galla.msg.isNotEmpty()) " · " + Galla.msg else "") + "\n" else "") +
                (if (op.isNotEmpty()) "Aaj khuli: $op\n" else "") +
                (if (!Remote.on(this)) "⚠️ Firebase link nahi — alarm sirf Telegram par jayega"
                 else if (Remote.lastErr.isNotEmpty()) "⚠️ Firebase: " + Remote.lastErr
                 else "✅ Firebase link bhara hai")
        tgT.text = if (!Tg.on(this)) "⚠️ Telegram chalu nahi — token aur chat ID bharo"
            else "✅ Telegram chalu" +
                (if (Tg.sent > 0) "  ·  " + Tg.sent + " message gaye" else "") +
                (if (Tg.lastErr.isNotBlank()) "\n⚠️ " + Tg.lastErr else "")
        aiT.text = (if (!Prefs.aiOn(this)) "AI band hai"
            else if (!Vision.ready && CamService.running) "AI taiyar ho rahi hai… " + Vision.lastErr
            else "Abhi dikh rahe hain: " + CamService.people + " log" +
                 (if (Prefs.zone(this) != null) "   (counter ka ilaaka tay hai)" else "   (counter ka ilaaka nahi tay)")) +
            (if (VoiceTrigger.enabled(this)) {
                val v = CamService.voice0
                "\n🎤 " + (v?.state ?: "band") + "  ·  awaaz " + "▮".repeat((AudioHub.level / 10).coerceIn(0, 10)) +
                "\n   suna: " + (v?.lastHeard?.ifBlank { "—" } ?: "—") +
                "   (" + (v?.heardCount ?: 0) + " baar, " + (v?.hits ?: 0) + " clip)" +
                (if (!v?.lastErr.isNullOrBlank()) "\n   ⚠️ " + v?.lastErr else "") +
                (if (AudioHub.err.isNotBlank()) "\n   ⚠️ " + AudioHub.err else "")
            } else "")
        statT.text = Stats.summary(this)
        listL.removeAllViews()
        val fmt = SimpleDateFormat("dd/MM  hh:mm a", Locale.US)
        for (f in Clips.list(this).take(30)) {
            val info = Clips.info(f)
            val bill = info.optString("bill", "")
            val line = TextView(this).apply {
                text = fmt.format(Date(f.lastModified())) + "   " +
                        "%.0f MB".format(f.length() / 1048576.0) +
                        (if (bill.isNotBlank()) "   bill $bill" else "") +
                        "   [" + info.optString("reason", "-") + "]"
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { play(f) }
                setOnLongClickListener { askDelete(f); true }
            }
            listL.addView(line)
        }
        if (n == 0) listL.addView(body("Abhi koi clip nahi."))
    }

    private fun play(f: File) {
        try {
            val u = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "video/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: Exception) { toast("Nahi khula: " + e.message) }
    }

    private fun askDelete(f: File) {
        AlertDialog.Builder(this).setMessage("Ye clip hata dein?")
            .setPositiveButton("Haan") { _, _ -> Clips.delete(f); refresh() }
            .setNegativeButton("Nahi", null).show()
    }

    private fun editWords() {
        val cur = VoiceTrigger.words(this).joinToString(", ")
        val inp = EditText(this).apply { setText(cur); setSingleLine(false); minLines = 3 }
        AlertDialog.Builder(this)
            .setTitle("Shabd (comma se alag)")
            .setView(inp)
            .setPositiveButton("Save") { _, _ -> VoiceTrigger.setWords(this, inp.text.toString()); restartIfRunning() }
            .setNeutralButton("Pehle jaise") { _, _ -> VoiceTrigger.setWords(this, ""); restartIfRunning() }
            .setNegativeButton("Rehne do", null).show()
    }

    private fun showDays() {
        val days = Stats.days(this)
        if (days.isEmpty()) { toast("Abhi koi hisaab nahi"); return }
        AlertDialog.Builder(this).setTitle("Kaunsa din")
            .setItems(days.toTypedArray()) { _, i ->
                AlertDialog.Builder(this).setTitle(days[i])
                    .setMessage(Stats.summary(this, days[i]))
                    .setPositiveButton("Theek", null).show()
            }.show()
    }

    // ---- chhote helper ----
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun title(s: String) = TextView(this).apply {
        text = s; textSize = 17f; setTypeface(null, android.graphics.Typeface.BOLD)
        setPadding(0, dp(18), 0, dp(6))
    }
    private fun body(s: String) = TextView(this).apply { text = s; textSize = 14f }
    private fun btn(s: String, f: () -> Unit) = Button(this).apply { text = s; setOnClickListener { f() } }
    private fun LinearLayout.addView(v: View, w: Float) =
        addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w))

    private fun spinner(label: String, show: List<String>, vals: List<String>, cur: String,
                        onPick: (String) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(TextView(this).apply { text = label; textSize = 14f; setPadding(0, dp(8), 0, 0) })
        val sp = Spinner(this)
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, show)
        val idx = vals.indexOf(cur); if (idx >= 0) sp.setSelection(idx)
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            var first = true
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (first) { first = false; return }
                onPick(vals[pos])
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        box.addView(sp)
        return box
    }
}
