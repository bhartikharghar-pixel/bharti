package com.bharti.shopcam

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Viewer app se camera ki settings.
 * Camera khud batata hai kaun si settings hain (naam, kis tarah ki, kya chunav) -
 * Viewer bas wahi list dikhata hai. Nayi setting aaye to sirf camera app badalni padti hai.
 */
object Cfg {

    private class It(val k: String, val label: String, val type: String, val group: String,
                     val opts: List<Pair<String, String>> = emptyList(), val int: Boolean = false,
                     val reload: String = "", val help: String = "")

    private fun hrs(from: Int, to: Int) = (from..to).map {
        it.toString() to String.format(java.util.Locale.US, "%d:00 %s", if (it % 12 == 0) 12 else it % 12, if (it < 12) "AM" else "PM")
    }

    private val items = listOf(
        It("source", "Video kahan se", "choice", "📡 Video kahan se", listOf("phone" to "Is phone ka camera",
            "dvr" to "CP Plus DVR (taar wale camera)", "both" to "Phone + DVR (teeno saath)"), reload = "camera",
            help = "DVR chuna to camera phone dukaan ke TP-Link WiFi par hi rehna chahiye."),
        It("dvrIp", "DVR ka IP", "text", "📡 Video kahan se", reload = "camera", help = "jaise 192.168.0.100"),
        It("dvrUser", "DVR user", "text", "📡 Video kahan se", reload = "camera", help = "aksar admin"),
        It("dvrPass", "DVR password", "password", "📡 Video kahan se", reload = "camera",
            help = "Sirf camera phone me rehta hai, kahin aur nahi jaata"),
        It("dvrCams", "Kaunse camera", "choice", "📡 Video kahan se", listOf("1" to "CAM1", "2" to "CAM2",
            "1,2" to "CAM1 + CAM2", "3" to "CAM3", "4" to "CAM4", "1,2,3" to "CAM1 + CAM2 + CAM3",
            "1,2,3,4" to "Chaaron"), reload = "camera",
            help = "Ek se zyada chuna to tasveer aamne-saamne judti hai. Badalne ke baad galla aur counter dabbe dobara banao."),
        It("dvrRec", "DVR clip ki quality", "choice", "📡 Video kahan se", listOf("main" to "Saaf (zyada jagah)",
            "sub" to "Halki (kam jagah)"), reload = "camera"),

        It("lens", "Lens", "choice", "📹 Camera", listOf("normal" to "Normal (1x)", "wide" to "Wide (0.6x)",
            "auto" to "Apne aap (din Wide, raat Normal)"), reload = "camera",
            help = "Wide me zyada dikhta hai par andhere me kamzor. Badalne ke baad dabbe dobara banao."),
        It("quality", "Video quality", "choice", "📹 Camera", listOf("UHD" to "4K", "FHD" to "1080p", "HD" to "720p", "SD" to "SD"), reload = "camera"),
        It("camName", "Camera ka naam", "text", "📹 Camera"),

        It("openHour", "Dukaan khulti hai", "choice", "🕘 Samay aur raat ka pehra", hrs(5, 13), int = true),
        It("closeHour", "Dukaan band hoti hai", "choice", "🕘 Samay aur raat ka pehra", hrs(16, 23), int = true),
        It("guardOn", "Raat ka pehra (halchal = alarm)", "bool", "🕘 Samay aur raat ka pehra"),
        It("rtdb", "Firebase link (ghar tak alarm)", "text", "🕘 Samay aur raat ka pehra",
            help = "https://…firebaseio.com ya …firebasedatabase.app"),

        It("talkOn", "Baatein Telegram par (awaaz)", "bool", "🎙 Awaaz", reload = "audio",
            help = "Staff ko bata dena ki mic chalu hai."),
        It("talkThr", "Kitni awaaz pakde", "choice", "🎙 Awaaz",
            listOf("25" to "Kam (sirf saaf baat)", "15" to "Medium", "8" to "Zyada (dheemi bhi)"), int = true),
        It("audio", "Clip me awaaz", "bool", "🎙 Awaaz", reload = "audio"),
        It("voiceOn", "Shabd sunkar clip (payment, paisa…)", "bool", "🎙 Awaaz", reload = "audio"),

        It("aiOn", "AI (aadmi pehchanna)", "bool", "🤖 AI", reload = "camera"),
        It("clipPerson", "Aadmi dikhte hi clip", "bool", "🤖 AI"),
        It("emptyMin", "Dukaan khaali ka alert", "choice", "🤖 AI",
            listOf("3" to "3 min", "5" to "5 min", "10" to "10 min", "20" to "20 min", "9999" to "Band"), int = true),
        It("loiterMin", "Counter par zyada der ka alert", "choice", "🤖 AI",
            listOf("5" to "5 min", "10" to "10 min", "15" to "15 min", "30" to "30 min", "9999" to "Band"), int = true),

        It("tgToken", "Bot token", "text", "✈️ Telegram"),
        It("tgChat", "Chat ID", "text", "✈️ Telegram"),
        It("tgClips", "Har clip par message", "bool", "✈️ Telegram"),

        It("keepDays", "Clip kitne din rakhein", "choice", "💾 Jagah",
            listOf("7" to "7 din", "15" to "15 din", "30" to "30 din", "60" to "60 din", "90" to "90 din"), int = true),
        It("maxGb", "Zyada se zyada jagah", "choice", "💾 Jagah",
            listOf("20" to "20 GB", "50" to "50 GB", "100" to "100 GB", "200" to "200 GB"), int = true),
    )

    /** Password kabhi wapas nahi bhejte - sirf ye nishaan ki bhara hai */
    const val MASK = "••••••"

    /** Abhi ki value (Prefs ke default ke saath) */
    private fun value(c: Context, k: String): Any = when (k) {
        "source" -> Prefs.source(c); "dvrIp" -> Prefs.dvrIp(c); "dvrUser" -> Prefs.dvrUser(c)
        "dvrPass" -> if (Prefs.dvrPass(c).isEmpty()) "" else MASK
        "dvrCams" -> Prefs.dvrCamsStr(c); "dvrRec" -> Prefs.dvrRec(c)
        "lens" -> Prefs.lens(c); "quality" -> Prefs.quality(c); "camName" -> Prefs.camName(c)
        "openHour" -> Prefs.openHour(c); "closeHour" -> Prefs.closeHour(c)
        "guardOn" -> Prefs.guardOn(c); "rtdb" -> Prefs.rtdbUrl(c)
        "talkOn" -> Prefs.talkOn(c); "talkThr" -> Prefs.talkThr(c)
        "audio" -> Prefs.audio(c); "voiceOn" -> VoiceTrigger.enabled(c)
        "aiOn" -> Prefs.aiOn(c); "clipPerson" -> Prefs.clipOnPerson(c)
        "emptyMin" -> Prefs.emptyMin(c); "loiterMin" -> Prefs.loiterMin(c)
        "tgToken" -> Prefs.tgToken(c); "tgChat" -> Prefs.tgChat(c); "tgClips" -> Prefs.tgClips(c)
        "keepDays" -> Prefs.keepDays(c); "maxGb" -> Prefs.maxGb(c)
        else -> ""
    }

    fun get(c: Context): JSONObject {
        val arr = JSONArray()
        for (i in items) {
            val o = JSONObject().put("k", i.k).put("label", i.label).put("type", i.type)
                .put("group", i.group).put("v", value(c, i.k).toString()).put("help", i.help)
            if (i.opts.isNotEmpty()) {
                val op = JSONArray()
                for ((v, l) in i.opts) op.put(JSONArray().put(v).put(l))
                o.put("opts", op)
            }
            arr.put(o)
        }
        val used = Clips.usedBytes(c) / (1024.0 * 1024 * 1024)
        val st = JSONObject()
            .put("running", CamService.running).put("status", CamService.status)
            .put("src", if (Prefs.usesDvr(c)) "DVR" else "phone")
            .put("dvr", if (Prefs.usesDvr(c)) (CamService.svc?.dvrSummary() ?: Dvr.msg) else "")
            .put("lens", if (Prefs.isDvr(c)) "" else CamService.lensMsg).put("guard", Guard.state)
            .put("firebase", if (!Remote.on(c)) "link nahi bhara" else if (Remote.lastErr.isNotEmpty()) "⚠️ " + Remote.lastErr else "✅ theek")
            .put("telegram", if (!Tg.on(c)) "token / chat id nahi" else if (Tg.lastErr.isNotEmpty()) "⚠️ " + Tg.lastErr else "✅ theek")
            .put("talk", Talk.msg).put("galla", "aaj " + Galla.count + " baar" + (if (Galla.msg.isNotEmpty()) " · " + Galla.msg else ""))
            .put("mic", AudioHub.allowed(c)).put("micOn", AudioHub.running)
            .put("update", Updater.msg).put("version", Updater.current()).put("latest", Updater.latest)
            .put("clips", Clips.list(c).size).put("usedGb", String.format(java.util.Locale.US, "%.1f", used))
            .put("ip", LanServer.myIp() ?: "").put("people", CamService.people).put("ai", CamService.aiMsg)
        return JSONObject().put("ok", true).put("items", arr).put("st", st)
            .put("zone", Prefs.rectsStr(Prefs.rects(c, "zone"))).put("galla", Prefs.rectsStr(Prefs.gallas(c)))
    }

    /** Ek setting badlo. Lautata hai: khaali = theek, warna chetawani */
    fun set(c: Context, k: String, v: String): String {
        if (k == "zone" || k == "galla") {
            // poori list aati hai: "l,t,r,b;l,t,r,b" (khaali = sab hatao)
            Prefs.setRects(c, k, Prefs.parseRects(v))
            return ""
        }
        val item = items.firstOrNull { x -> x.k == k } ?: return "ye setting nahi hai"
        val e = Prefs.sp(c).edit()
        when {
            k == "rtdb" -> { Prefs.setRtdbUrl(c, v); return "" }
            k == "tgToken" -> { Prefs.setTg(c, v, Prefs.tgChat(c)); return "" }
            k == "tgChat" -> { Prefs.setTg(c, Prefs.tgToken(c), v); return "" }
            k == "dvrPass" -> {
                // khaali ya nishaan wapas aaya = purana hi rakho (trim nahi - password me space ho sakta hai)
                if (v.isEmpty() || v == MASK) return "Password nahi badla"
                e.putString(k, v)
            }
            k == "dvrIp" -> e.putString(k, v.trim().substringAfter("://").substringBefore("/").substringBefore(":"))
            item.type == "bool" -> e.putBoolean(k, v == "true")
            item.int -> e.putInt(k, v.toIntOrNull() ?: return "galat number")
            else -> e.putString(k, v.trim())
        }
        e.apply()
        if (k == "keepDays" || k == "maxGb") Thread { Clips.cleanup(c) }.start()
        val dvrOnly = k.startsWith("dvr") && !Prefs.usesDvr(c)
        if (item.reload.isNotEmpty() && !dvrOnly) CamService.svc?.reload(item.reload)
        if (k == "source" && v != "phone" && Prefs.dvrIp(c).isBlank()) return "Ab DVR ka IP, user aur password bharo"
        if (item.reload == "audio" && v == "true" && !AudioHub.allowed(c))
            return "Mic ki ijazat nahi hai — camera phone par ek baar app kholo aur Allow karo"
        return ""
    }

    private fun parseRect(v: String): android.graphics.RectF? {
        val p = v.split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (p.size != 4) return null
        val r = android.graphics.RectF(p[0].coerceIn(0f, 1f), p[1].coerceIn(0f, 1f), p[2].coerceIn(0f, 1f), p[3].coerceIn(0f, 1f))
        return if (r.width() > 0.02f && r.height() > 0.02f) r else null
    }

    /** Buttons */
    fun act(c: Context, a: String): JSONObject {
        val o = JSONObject().put("ok", true)
        when (a) {
            "testclip" -> {
                val s = CamService.svc ?: return o.put("ok", false).put("msg", "camera band hai")
                s.triggerNow("test"); o.put("msg", "Clip ban rahi hai… 20 second baad Clips me")
            }
            "testtg" -> {
                val ok = Tg.photo(c, "✅ Test — " + Prefs.camName(c) + " (Viewer se)", CamService.frame)
                o.put("ok", ok).put("msg", if (ok) "Telegram par pahunch gaya ✅" else "Nahi gaya: " + Tg.lastErr)
            }
            "findchat" -> {
                val id = Tg.findChat(c)
                if (id.isNotBlank()) Prefs.setTg(c, Prefs.tgToken(c), id)
                o.put("ok", id.isNotBlank()).put("msg", if (id.isNotBlank()) "Chat ID mil gaya: $id" else "Nahi mila: " + Tg.lastErr)
            }
            "testalarm" -> {
                val ok = Remote.push(c, "alarm", "🧪 TEST ALARM — sab theek hai", CamService.frame)
                o.put("ok", ok).put("msg", if (ok) "Bhej diya ✅ — is phone me alarm bajna chahiye" else "Nahi gaya: " + Remote.lastErr)
            }
            "restartcam" -> {
                val s = CamService.svc ?: return o.put("ok", false).put("msg", "camera band hai")
                s.reload("camera"); s.reload("audio"); o.put("msg", "Camera dobara chalu ho raha hai…")
            }
            "testdvr" -> {
                val r = Dvr.test(c)
                o.put("ok", !r.contains("❌")).put("msg", r)
            }
            "update" -> { Updater.start(c, false); o.put("msg", "Update dekh raha hai…") }
            "updateforce" -> { Updater.start(c, true); o.put("msg", "Update utar raha hai…") }
            else -> o.put("ok", false).put("msg", "pata nahi")
        }
        return o
    }
}
