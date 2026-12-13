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
 */
class LanServer(private val ctx: Context) {

    companion object {
        const val SERVICE_TYPE = "_bjcam._tcp."
        const val FIXED_PORT = 8766
        @Volatile var port = 0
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
                val route = path.substringBefore("?")
                val body = route(route, q)
                send(cl.getOutputStream(), body)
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
                .put("status", CamService.status)
                .put("people", CamService.people).put("ai", CamService.aiMsg)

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
                        .put("at", f.lastModified()).put("info", Clips.info(f)))
                }
                JSONObject().put("ok", true).put("clips", arr)
            }

            else -> JSONObject().put("err", "pata nahi")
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
