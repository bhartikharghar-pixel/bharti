package com.bharti.jewellers

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Dukaan ka camera (purana phone) isi WiFi par apni aawaz lagata hai.
 * Yahan use dhoondhte hain aur "clip banao" ka sandesh bhejte hain.
 * Video camera wale phone me hi rehta hai - yahan sirf sandesh jaata hai.
 */
object ShopCam {
    private const val TYPE = "_bjcam._tcp."
    private const val SP = "shopcam"

    @Volatile private var host: String? = null
    @Volatile private var port: Int = 0
    @Volatile private var looking = false
    @Volatile var lastMsg: String = ""

    private fun sp(c: Context) = c.getSharedPreferences(SP, Context.MODE_PRIVATE)
    fun code(c: Context): String = sp(c).getString("code", "") ?: ""
    fun setCode(c: Context, v: String) = sp(c).edit().putString("code", v.trim()).apply()
    fun enabled(c: Context): Boolean = code(c).length == 6

    /** WiFi par camera dhoondho (ek baar; mila to yaad rakh lete hain) */
    fun find(c: Context, then: ((Boolean) -> Unit)? = null) {
        if (looking) { then?.invoke(host != null); return }
        looking = true
        try {
            val nsd = c.getSystemService(Context.NSD_SERVICE) as NsdManager
            var done = false
            var listener: NsdManager.DiscoveryListener? = null
            fun finish(ok: Boolean) {
                if (done) return
                done = true
                try { listener?.let { nsd.stopServiceDiscovery(it) } } catch (e: Exception) {}
                looking = false
                then?.invoke(ok)
            }
            listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(t: String) {}
                override fun onServiceFound(info: NsdServiceInfo) {
                    if (!info.serviceType.contains("bjcam")) return
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(i: NsdServiceInfo, code: Int) {}
                        override fun onServiceResolved(i: NsdServiceInfo) {
                            host = i.host?.hostAddress
                            port = i.port
                            lastMsg = "camera mila: $host:$port"
                            finish(true)
                        }
                    })
                }
                override fun onServiceLost(info: NsdServiceInfo) { host = null }
                override fun onDiscoveryStopped(t: String) { looking = false }
                override fun onStartDiscoveryFailed(t: String, code: Int) { finish(false) }
                override fun onStopDiscoveryFailed(t: String, code: Int) { looking = false }
            }
            nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            // 4 second baad dhoondhna band
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                finish(host != null)
            }, 4000)
        } catch (e: Exception) {
            looking = false
            lastMsg = "dhoondhne me dikkat: " + (e.message ?: "")
            then?.invoke(false)
        }
    }

    private fun call(path: String): String? {
        val h = host ?: return null
        return try {
            val u = URL("http://$h:$port$path")
            val cn = u.openConnection() as HttpURLConnection
            cn.connectTimeout = 2500; cn.readTimeout = 4000
            val t = BufferedReader(InputStreamReader(cn.inputStream)).readText()
            cn.disconnect(); t
        } catch (e: Exception) {
            lastMsg = "camera se baat nahi hui: " + (e.message ?: "")
            host = null          // agli baar dobara dhoondhenge
            null
        }
    }

    /** Entry hone par clip banao. Chup-chaap - kaam na ho to app par koi asar nahi. */
    fun snap(c: Context, reason: String, bill: String) {
        if (!enabled(c)) return
        Thread {
            try {
                val q = "/snap?code=" + code(c) + "&reason=" + enc(reason) + "&bill=" + enc(bill)
                if (host == null) {
                    find(c) { ok -> if (ok) call(q) }
                } else if (call(q) == null) {
                    find(c) { ok -> if (ok) call(q) }
                }
            } catch (e: Exception) { Log.w("ShopCam", "snap", e) }
        }.also { it.isDaemon = true }.start()
    }

    /** Settings me dikhane ke liye haalat */
    fun status(c: Context): String {
        val j = JSONObject()
        j.put("paired", enabled(c))
        j.put("code", code(c))
        val t = if (host != null) call("/ping") else null
        if (t != null) {
            j.put("found", true).put("host", host).put("cam", JSONObject(t))
        } else {
            j.put("found", false).put("msg", lastMsg)
        }
        return j.toString()
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
