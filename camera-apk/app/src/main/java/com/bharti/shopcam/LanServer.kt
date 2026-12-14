package com.bharti.shopcam

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

/**
 * Chhota sa server jo isi WiFi par sunta hai, aur apni aawaz bhi lagata hai
 * (NSD/mDNS), taaki dukaan wali app ise khud dhoondh le - IP daalne ki zaroorat nahi.
 *
 *   GET /ping                      -> {"app":"bjcam","name":...}
 *   GET /snap?code=123456&bill=12  -> clip banao
 *   GET /clips?code=123456         -> clip ki list
 *   GET /live?code=123456          -> seedhi picture (MJPEG, Viewer app ke liye)
 *   GET /clip?code=..&name=..      -> clip ki video (Range ke saath, aage-peeche khiskane ke liye)
 *   GET /thumb?code=..&name=..     -> clip ki chhoti photo
 */
class LanServer(private val ctx: Context) {

    companion object {
        const val SERVICE_TYPE = "_bjcam._tcp."
        const val FIXED_PORT = 8766
        @Volatile var port = 0
        /** Is phone ka WiFi wala IP - Viewer me khud daalna pade to */
        fun myIp(): String? = try {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<java.net.Inet4Address>()
                .map { it.hostAddress ?: "" }
                .firstOrNull { it.startsWith("192.168.") || it.startsWith("10.") || it.startsWith("172.") }
        } catch (e: Exception) { null }
    }

    private var sock: ServerSocket? = null
    private var th: Thread? = null
    private var nsd: NsdManager? = null
    private var reg: NsdManager.RegistrationListener? = null
    @Volatile private var alive = false

    fun start() {
        if (alive) return
        alive = true
        th = Thread {
            try {
                // Pakka port, taaki NSD na chale to bhi app dhoondh sake
                val s = try { ServerSocket(FIXED_PORT) } catch (e: Exception) { ServerSocket(0) }
                sock = s
                port = s.localPort
                advertise(port)
                while (alive) {
                    try { handle(s.accept()) } catch (e: Exception) { if (alive) Log.w("LanServer", "accept", e) }
                }
            } catch (e: Exception) {
                Log.e("LanServer", "server nahi chala", e)
            }
        }.also { it.isDaemon = true; it.start() }
    }

    fun stop() {
        alive = false
        try { reg?.let { nsd?.unregisterService(it) } } catch (e: Exception) {}
        try { sock?.close() } catch (e: Exception) {}
    }

    /** WiFi par "main camera hoon" ki aawaz */
    private fun advertise(p: Int) {
        try {
            val info = NsdServiceInfo().apply {
                serviceName = "BJCam-" + Prefs.camName(ctx).replace(" ", "")
                serviceType = SERVICE_TYPE
                port = p
            }
            nsd = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
            reg = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(i: NsdServiceInfo) { Log.i("LanServer", "aawaz lag gayi: " + i.serviceName) }
                override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) { Log.w("LanServer", "aawaz fail $code") }
                override fun onServiceUnregistered(i: NsdServiceInfo) {}
                override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
            }
            nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg)
        } catch (e: Exception) {
            Log.w("LanServer", "NSD nahi chala", e)
        }
    }

    private fun handle(cl: Socket) {
        Thread {
            try {
                cl.soTimeout = 5000
                val r = BufferedReader(InputStreamReader(cl.getInputStream()))
                val line = r.readLine() ?: return@Thread
                val path = line.split(" ").getOrNull(1) ?: "/"
                val q = HashMap<String, String>()
                if (path.contains("?")) {
                    for (kv in path.substringAfter("?").split("&")) {
                        val i = kv.indexOf("=")
                        if (i > 0) q[kv.substring(0, i)] = URLDecoder.decode(kv.substring(i + 1), "UTF-8")
                    }
                }
                // baaki headers padho (Range chahiye video ke liye)
                var range: String? = null
                while (true) {
                    val h = r.readLine() ?: break
                    if (h.isEmpty()) break
                    if (h.lowercase().startsWith("range:")) range = h.substringAfter(":").trim()
                }
                val route = path.substringBefore("?")
                val ok = q["code"] == Prefs.pairCode(ctx)
                when (route) {
                    "/live" -> if (ok) { cl.soTimeout = 0; liveStream(cl.getOutputStream()) }
                               else send(cl.getOutputStream(), JSONObject().put("err", "galat code"))
                    "/clip", "/thumb" -> {
                        val f = if (ok) clipFile(q["name"], route == "/thumb") else null
                        if (f == null) sendStatus(cl.getOutputStream(), 404, "nahi mila")
                        else sendFile(cl.getOutputStream(), f, range,
                            if (route == "/thumb") "image/jpeg" else "video/mp4")
                    }
                    else -> send(cl.getOutputStream(), route(route, q))
                }
            } catch (e: Exception) {
                Log.w("LanServer", "request", e)
            } finally {
                try { cl.close() } catch (e: Exception) {}
            }
        }.also { it.isDaemon = true }.start()
    }

    private fun route(path: String, q: Map<String, String>): JSONObject {
        val ok = q["code"] == Prefs.pairCode(ctx)
        return when (path) {
            // jodne se pehle bhi chalega, taaki app camera dhoondh sake
            "/ping" -> JSONObject().put("app", "bjcam").put("name", Prefs.camName(ctx))
                .put("running", CamService.running).put("clips", CamService.clipsMade)
                .put("status", CamService.status).put("live", true).put("viewers", CamService.viewers.get()).put("guard", Guard.state)
                .put("people", CamService.people).put("ai", CamService.aiMsg)

            // Viewer app ko settings: Firebase link (raat ka alarm) aur khulne ke samay
            "/cfg" -> if (!ok) JSONObject().put("err", "galat code") else
                JSONObject().put("ok", true).put("rtdb", Prefs.rtdbUrl(ctx))
                    .put("open", Prefs.openHour(ctx)).put("close", Prefs.closeHour(ctx))
                    .put("guardOn", Prefs.guardOn(ctx)).put("guard", Guard.state)
                    .put("opens", Prefs.opens(ctx))

            // Viewer se poori settings
            "/settings" -> if (!ok) JSONObject().put("err", "galat code") else Cfg.get(ctx)
            "/set" -> if (!ok) JSONObject().put("err", "galat code") else {
                val warn = Cfg.set(ctx, q["k"] ?: "", q["v"] ?: "")
                JSONObject().put("ok", true).put("warn", warn)
            }
            "/act" -> if (!ok) JSONObject().put("err", "galat code") else Cfg.act(ctx, q["a"] ?: "")

            "/stats" -> if (!ok) JSONObject().put("err", "galat code") else
                JSONObject().put("ok", true).put("today", Stats.get(ctx))
                    .put("text", Stats.summary(ctx)).put("people", CamService.people)

            "/snap" -> if (!ok) JSONObject().put("err", "galat code") else {
                CamService.trigger(ctx, q["reason"] ?: "app", q["bill"])
                JSONObject().put("ok", true).put("msg", "clip ban raha hai")
            }

            "/clips" -> if (!ok) JSONObject().put("err", "galat code") else {
                val arr = org.json.JSONArray()
                for (f in Clips.list(ctx).take(50)) {
                    arr.put(JSONObject().put("name", f.name).put("size", f.length())
                        .put("at", f.lastModified()).put("info", Clips.info(f))
                        .put("thumb", Clips.thumb(f).exists()))
                }
                JSONObject().put("ok", true).put("clips", arr)
            }

            else -> JSONObject().put("err", "pata nahi")
        }
    }

    /** Sirf clips folder ki file - naam me koi chalaki na chale */
    private fun clipFile(name: String?, thumb: Boolean): java.io.File? {
        if (name == null || !Regex("^clip_[0-9A-Za-z_-]+\\.mp4$").matches(name)) return null
        val mp4 = java.io.File(Clips.clipDir(ctx), name)
        val f = if (thumb) Clips.thumb(mp4) else mp4
        return if (f.exists()) f else null
    }

    private fun sendStatus(os: OutputStream, code: Int, msg: String) {
        val b = msg.toByteArray()
        os.write(("HTTP/1.1 $code X\r\nContent-Type: text/plain\r\nContent-Length: ${b.size}\r\n" +
                "Connection: close\r\n\r\n").toByteArray())
        os.write(b); os.flush()
    }

    /** Video bhejna - "bytes=100-" jaisa Range aaye to sirf utna hissa (player aage-peeche khiska sake) */
    private fun sendFile(os: OutputStream, f: java.io.File, range: String?, type: String) {
        val len = f.length()
        var start = 0L; var end = len - 1; var partial = false
        if (range != null && range.startsWith("bytes=")) {
            val spec = range.removePrefix("bytes=").substringBefore(",")
            val a = spec.substringBefore("-").trim(); val b = spec.substringAfter("-").trim()
            try {
                if (a.isEmpty()) { start = maxOf(0L, len - b.toLong()) }      // aakhri N byte
                else { start = a.toLong(); if (b.isNotEmpty()) end = minOf(b.toLong(), len - 1) }
                partial = true
            } catch (e: Exception) { start = 0; end = len - 1; partial = false }
        }
        if (start >= len || start > end) {
            os.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$len\r\nContent-Length: 0\r\n\r\n".toByteArray())
            os.flush(); return
        }
        val n = end - start + 1
        val head = StringBuilder()
            .append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            .append("Content-Type: $type\r\n")
            .append("Accept-Ranges: bytes\r\n")
            .append("Content-Length: $n\r\n")
        if (partial) head.append("Content-Range: bytes $start-$end/$len\r\n")
        head.append("Connection: close\r\n\r\n")
        os.write(head.toString().toByteArray())
        java.io.RandomAccessFile(f, "r").use { raf ->
            raf.seek(start)
            val buf = ByteArray(64 * 1024)
            var left = n
            while (left > 0) {
                val k = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (k <= 0) break
                os.write(buf, 0, k); left -= k
            }
        }
        os.flush()
    }

    /** Seedhi picture: har nayi tasveer JPEG bana kar bhejte raho, jab tak dekhne wala jude rahe */
    private fun liveStream(os: OutputStream) {
        val B = "bjframe"
        os.write(("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=$B\r\n" +
                "Cache-Control: no-cache\r\nConnection: close\r\n\r\n").toByteArray())
        os.flush()
        CamService.viewers.incrementAndGet()
        try {
            var last: android.graphics.Bitmap? = null
            var idle = 0
            val bo = java.io.ByteArrayOutputStream(200 * 1024)
            while (alive && CamService.running) {
                val f = CamService.frame
                if (f == null || f === last) {
                    Thread.sleep(40)
                    // camera ruk gaya ho to bhi judav zinda rakho
                    if (++idle < 100) continue
                }
                idle = 0
                if (f == null) continue
                last = f
                bo.reset()
                try { f.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, bo) } catch (e: Exception) { continue }
                os.write(("--$B\r\nContent-Type: image/jpeg\r\nContent-Length: ${bo.size()}\r\n\r\n").toByteArray())
                bo.writeTo(os)
                os.write("\r\n".toByteArray())
                os.flush()
            }
        } catch (e: Exception) {
            // dekhne wale ne band kar diya - koi baat nahi
        } finally {
            CamService.viewers.decrementAndGet()
        }
    }

    private fun send(os: OutputStream, j: JSONObject) {
        val b = j.toString().toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Content-Length: ${b.size}\r\n\r\n"
        os.write(head.toByteArray()); os.write(b); os.flush()
    }
}
