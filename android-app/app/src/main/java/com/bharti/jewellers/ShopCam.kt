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
            // Iske bina kai phone mDNS ki aawaz sun hi nahi paate
            val wifi = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            val mlock = try { wifi?.createMulticastLock("bjcam")?.apply { setReferenceCounted(true); acquire() } } catch (e: Exception) { null }

            val nsd = c.getSystemService(Context.NSD_SERVICE) as NsdManager
            var done = false
            var listener: NsdManager.DiscoveryListener? = null
            fun finish(ok: Boolean) {
                if (done) return
                done = true
                try { listener?.let { nsd.stopServiceDiscovery(it) } } catch (e: Exception) {}
                try { if (mlock?.isHeld == true) mlock.release() } catch (e: Exception) {}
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
                if (host != null && call(q) != null) return@Thread
                // na mile to dhoondho (aawaz se, phir poore WiFi me)
                val latch = java.util.concurrent.CountDownLatch(1)
                find(c) { latch.countDown() }
                try { latch.await(6, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) {}
                if (host == null) scan(c)?.let { host = it; port = LanServer_FIXED }
                if (host != null) call(q)
            } catch (e: Exception) { Log.w("ShopCam", "snap", e) }
        }.also { it.isDaemon = true }.start()
    }

    /** Settings me dikhane ke liye haalat. Pehle dhoondhta hai, phir poochhta hai. */
    fun status(c: Context): String {
        val j = JSONObject()
        j.put("paired", enabled(c))
        j.put("code", code(c))
        j.put("myIp", myIp() ?: "-")

        var t = if (host != null) call("/ping") else null
        if (t == null) {
            // 1) WiFi par aawaz se dhoondho
            val latch = java.util.concurrent.CountDownLatch(1)
            find(c) { latch.countDown() }
            try { latch.await(6, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) {}
            if (host != null) t = call("/ping")
            j.put("nsd", host != null)
        }
        if (t == null) {
            // 2) Aawaz na aaye to poore WiFi me pakke port par dhoondho
            val found = scan(c)
            j.put("scan", found ?: "nahi mila")
            if (found != null) { host = found; port = LanServer_FIXED; t = call("/ping") }
        }

        if (t != null) {
            j.put("found", true).put("host", host).put("port", port).put("cam", JSONObject(t))
        } else {
            j.put("found", false).put("msg", lastMsg)
        }
        return j.toString()
    }

    private const val LanServer_FIXED = 8766

    /** Phone ka apna WiFi pata */
    private fun myIp(): String? = try {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address }
            ?.hostAddress
    } catch (e: Exception) { null }

    /** Poore WiFi me 8766 port par camera dhoondho (jab NSD na chale) */
    private fun scan(c: Context): String? {
        val ip = myIp() ?: return null
        val base = ip.substringBeforeLast(".")
        val pool = java.util.concurrent.Executors.newFixedThreadPool(40)
        val hit = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val done = java.util.concurrent.CountDownLatch(254)
        for (i in 1..254) {
            val target = "$base.$i"
            pool.execute {
                try {
                    if (hit.get() == null) {
                        java.net.Socket().use { sk ->
                            sk.connect(java.net.InetSocketAddress(target, LanServer_FIXED), 300)
                            hit.compareAndSet(null, target)
                        }
                    }
                } catch (e: Exception) {
                } finally { done.countDown() }
            }
        }
        try { done.await(6, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) {}
        pool.shutdownNow()
        return hit.get()
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
