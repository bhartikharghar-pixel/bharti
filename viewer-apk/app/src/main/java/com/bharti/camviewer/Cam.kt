package com.bharti.camviewer

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dukaan Camera wale phone se baat:
 *  - code yaad rakhna
 *  - WiFi par camera dhoondhna (pehle NSD "aawaz", na mile to 8766 port par sab ghar khatkhatana)
 *  - chhote http kaam
 */
object Cam {
    const val SERVICE_TYPE = "_bjcam._tcp."
    const val FIXED_PORT = 8766

    private fun sp(c: Context) = c.getSharedPreferences("cam", Context.MODE_PRIVATE)
    fun code(c: Context): String = sp(c).getString("code", "") ?: ""
    fun setCode(c: Context, v: String) = sp(c).edit().putString("code", v.trim()).apply()
    /** "192.168.1.5:8766" */
    fun host(c: Context): String = sp(c).getString("host", "") ?: ""
    fun setHost(c: Context, v: String) = sp(c).edit().putString("host", v.trim()).apply()
    fun manual(c: Context): Boolean = sp(c).getBoolean("manual", false)
    fun setManual(c: Context, v: Boolean) = sp(c).edit().putBoolean("manual", v).apply()

    /** Raat ka alarm (Firebase se, ghar par bhi) */
    fun alarmOn(c: Context): Boolean = sp(c).getBoolean("alarmOn", true)
    fun setAlarmOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("alarmOn", v).apply()
    fun rtdb(c: Context): String = sp(c).getString("rtdb", "") ?: ""
    fun setRtdb(c: Context, v: String) = sp(c).edit().putString("rtdb", v.trim().trimEnd('/')).apply()
    /** aakhri dekhi hui khabar ka samay - dobara alarm na baje */
    fun seenAt(c: Context): Long = sp(c).getLong("seenAt", 0L)
    fun setSeenAt(c: Context, v: Long) = sp(c).edit().putLong("seenAt", v).apply()

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun url(c: Context, path: String, extra: String = ""): String =
        "http://" + host(c) + path + "?code=" + enc(code(c)) + extra

    /** Chhota GET jo JSON laaye; galti par null */
    fun getJson(u: String, timeout: Int = 2500): JSONObject? = try {
        val k = URL(u).openConnection() as HttpURLConnection
        k.connectTimeout = timeout; k.readTimeout = timeout + 2000
        k.useCaches = false
        val t = k.inputStream.bufferedReader().use { it.readText() }
        k.disconnect()
        JSONObject(t)
    } catch (e: Exception) { null }

    fun ping(hostPort: String, timeout: Int = 1500): JSONObject? {
        val j = getJson("http://$hostPort/ping", timeout) ?: return null
        return if (j.optString("app") == "bjcam") j else null
    }

    /** Apne phone ka WiFi wala IP (192.168.x.x jaisa) */
    fun myIp(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .map { it.hostAddress ?: "" }
            .firstOrNull { it.startsWith("192.168.") || it.startsWith("10.") || it.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[01])\\..*")) }
    } catch (e: Exception) { null }

    /**
     * Camera dhoondho. Pehle purana pata, phir NSD, phir poora WiFi (port 8766).
     * done(hostPort, naam) - main thread par; na mile to (null, null).
     */
    fun find(c: Context, status: (String) -> Unit, done: (String?, String?) -> Unit) {
        val ui = Handler(Looper.getMainLooper())
        val finished = AtomicBoolean(false)
        fun finish(hp: String?, name: String?) {
            if (finished.compareAndSet(false, true)) {
                if (hp != null) setHost(c, hp)
                ui.post { done(hp, name) }
            }
        }
        Thread {
            // 1) pichli baar wala pata
            val old = host(c)
            if (old.isNotEmpty()) {
                val j = ping(old)
                if (j != null) { finish(old, j.optString("name")); return@Thread }
            }
            if (manual(c)) { finish(null, null); return@Thread }

            // 2) NSD - camera khud "main yahan hoon" bolta hai
            ui.post { status("WiFi par camera dhoondh raha hai…") }
            var lock: WifiManager.MulticastLock? = null
            var nsd: NsdManager? = null
            var disc: NsdManager.DiscoveryListener? = null
            try {
                val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                lock = wm.createMulticastLock("bjview").apply { setReferenceCounted(false); acquire() }
                val n = c.getSystemService(Context.NSD_SERVICE) as NsdManager
                nsd = n
                disc = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(t: String) {}
                    override fun onDiscoveryStopped(t: String) {}
                    override fun onStartDiscoveryFailed(t: String, e: Int) {}
                    override fun onStopDiscoveryFailed(t: String, e: Int) {}
                    override fun onServiceLost(i: NsdServiceInfo) {}
                    override fun onServiceFound(i: NsdServiceInfo) {
                        if (finished.get()) return
                        try {
                            @Suppress("DEPRECATION")
                            n.resolveService(i, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(i2: NsdServiceInfo, e: Int) {}
                                override fun onServiceResolved(r: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val ip = r.host?.hostAddress ?: return
                                    if (ip.contains(":")) return       // IPv6 nahi
                                    val hp = ip + ":" + r.port
                                    Thread {
                                        val j = ping(hp)
                                        if (j != null) finish(hp, j.optString("name"))
                                    }.start()
                                }
                            })
                        } catch (e: Exception) {}
                    }
                }
                n.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, disc)
            } catch (e: Exception) {}

            // NSD ko 4 second do
            for (k in 0 until 40) { if (finished.get()) break; Thread.sleep(100) }

            // 3) poora WiFi khatkhatao (8766 par)
            if (!finished.get()) {
                val me = myIp()
                if (me != null) {
                    val base = me.substringBeforeLast(".")
                    ui.post { status("Poore WiFi me dhoondh raha hai…") }
                    val pool = Executors.newFixedThreadPool(32)
                    for (x in 1..254) {
                        val ip = "$base.$x"
                        if (ip == me) continue
                        pool.execute {
                            if (finished.get()) return@execute
                            val hp = "$ip:$FIXED_PORT"
                            val j = ping(hp, 700)
                            if (j != null) finish(hp, j.optString("name"))
                        }
                    }
                    pool.shutdown()
                    try { pool.awaitTermination(25, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) {}
                }
            }
            try { if (disc != null) nsd?.stopServiceDiscovery(disc) } catch (e: Exception) {}
            try { lock?.release() } catch (e: Exception) {}
            finish(null, null)
        }.start()
    }
}
