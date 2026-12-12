package com.bharti.jewellers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.print.BjPdfMaker
import android.print.PrintAttributes
import android.webkit.WebView
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A4 WiFi printer (Brother HL-B2080DW jaisa, AirPrint/Mopria wala) - bina print screen ke seedha print.
 * WebView ka print -> PDF -> page ki photo (PWG/URF raster) -> IPP se printer ko.
 */
object A4Printer {
    data class Cfg(val host: String, val port: Int, val path: String, val name: String, val duplex: Boolean = true) {
        fun json(): JSONObject = JSONObject().put("host", host).put("port", port).put("path", path).put("name", name).put("duplex", duplex)

        companion object {
            fun from(s: String): Cfg {
                val o = JSONObject(s)
                return Cfg(o.optString("host").trim(), o.optInt("port", 631).let { if (it <= 0) 631 else it },
                    o.optString("path", "ipp/print").ifBlank { "ipp/print" }, o.optString("name"), o.optBoolean("duplex", true))
            }
        }
    }

    @Volatile private var busy = false

    // ───────── WiFi par printer dhundo (mDNS / Bonjour) ─────────
    fun discover(ctx: Context, ms: Long, wantName: String? = null): List<JSONObject> {
        val nsd = ctx.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        val queue = LinkedBlockingQueue<NsdServiceInfo>()
        val failed = CountDownLatch(1)
        val out = ArrayList<JSONObject>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) { queue.offer(serviceInfo) }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { failed.countDown() }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        nsd.discoverServices("_ipp._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
        val end = SystemClock.elapsedRealtime() + ms
        val seen = HashSet<String>()
        try {
            while (SystemClock.elapsedRealtime() < end && failed.count > 0) {
                val si = queue.poll(250, TimeUnit.MILLISECONDS) ?: continue
                if (!seen.add(si.serviceName)) continue
                val r = resolve(nsd, si) ?: continue
                out.add(r)
                if (wantName != null && r.optString("name") == wantName) break
            }
        } finally {
            try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) { }
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun resolve(nsd: NsdManager, si: NsdServiceInfo): JSONObject? {
        val latch = CountDownLatch(1)
        var res: JSONObject? = null
        try {
            nsd.resolveService(si, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) { latch.countDown() }
                override fun onServiceResolved(s: NsdServiceInfo) {
                    try {
                        var addr: InetAddress? = s.host
                        if (Build.VERSION.SDK_INT >= 34) {
                            addr = s.hostAddresses.firstOrNull { it is Inet4Address } ?: addr
                        }
                        if (addr != null) {
                            val at = s.attributes ?: emptyMap()
                            fun txt(k: String) = at[k]?.let { String(it, Charsets.UTF_8) } ?: ""
                            res = JSONObject()
                                .put("name", s.serviceName ?: "")
                                .put("host", (addr.hostAddress ?: "").substringBefore('%'))
                                .put("port", if (s.port > 0) s.port else 631)
                                .put("path", txt("rp").ifBlank { "ipp/print" })
                                .put("model", txt("ty"))
                        }
                    } catch (_: Exception) { }
                    latch.countDown()
                }
            })
            latch.await(5, TimeUnit.SECONDS)
        } catch (_: Exception) { }
        return res
    }

    /** printer se jaankari; IP badal gaya ho to naam se dobara dhundo. Pair(cfg jo chala, info) */
    fun connect(ctx: Context, cfg: Cfg): Pair<Cfg, BjIpp.Info> {
        try {
            return Pair(cfg, BjIpp.getInfo(cfg.host, cfg.port, cfg.path))
        } catch (e: IOException) {
            if (cfg.name.isBlank()) throw e
            val f = discover(ctx, 6000, cfg.name).firstOrNull { it.optString("name") == cfg.name } ?: throw e
            val c2 = Cfg(f.optString("host"), f.optInt("port", 631), f.optString("path", cfg.path), cfg.name, cfg.duplex)
            if (c2.host.isBlank() || (c2.host == cfg.host && c2.port == cfg.port)) throw e
            return Pair(c2, BjIpp.getInfo(c2.host, c2.port, c2.path))
        }
    }

    /**
     * WebView ka abhi wala print (CSS @media print ke hisaab se) seedha printer par.
     * done(err, cfgJsonAgarBadla) - main thread par.
     */
    fun printWebView(ctx: Context, webView: WebView, cfg: Cfg, job: String, done: (String?, JSONObject?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        if (busy) { done("Pichla print abhi chal raha hai", null); return }
        busy = true
        Thread {
            var err: String? = null
            var changed: JSONObject? = null
            try {
                val (c, info) = connect(ctx, cfg)
                if (c != cfg) changed = c.json()
                val mode = info.mode() ?: throw IOException("Ye printer seedha print nahi leta")
                if (info.state == 5) throw IOException("Printer ruka hua hai (kagaz/toner dekho)")

                // 1. PDF banao (UI thread par)
                val pdf = File(ctx.cacheDir, "bj_a4.pdf")
                pdf.delete()
                val latch = CountDownLatch(1)
                var pdfErr: String? = null
                main.post {
                    try {
                        fun mils(mm: Float) = (mm / 25.4f * 1000f).roundToInt()
                        val attrs = PrintAttributes.Builder()
                            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                            .setResolution(PrintAttributes.Resolution("bj", "bj", 300, 300))
                            .setMinMargins(PrintAttributes.Margins(mils(info.marginMm(3)), mils(info.marginMm(0)), mils(info.marginMm(1)), mils(info.marginMm(2))))
                            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                            .build()
                        val ad = webView.createPrintDocumentAdapter(job.ifBlank { "Bharti" })
                        BjPdfMaker.make(ad, attrs, pdf) { _, e -> pdfErr = e; latch.countDown() }
                    } catch (t: Throwable) {
                        pdfErr = "PDF: " + (t.message ?: t.javaClass.simpleName); latch.countDown()
                    }
                }
                if (!latch.await(40, TimeUnit.SECONDS)) throw IOException("PDF banne me der lagi")
                pdfErr?.let { throw IOException(it) }
                if (!pdf.exists() || pdf.length() < 100) throw IOException("PDF khaali bana")

                // 2. printer ko bhejo
                err = if (mode == "pdf") BjIpp.printDoc(c.host, c.port, c.path, info, job, "application/pdf", pdf.readBytes(), c.duplex && pageCount(pdf) >= 2)
                else sendRaster(pdf, c, info, job, mode == "urf")
            } catch (t: Throwable) {
                err = t.message ?: t.javaClass.simpleName
            } finally {
                busy = false
            }
            val e = err; val ch = changed
            main.post { done(e, ch) }
        }.start()
    }

    private fun pageCount(pdf: File): Int = try {
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd -> PdfRenderer(pfd).use { it.pageCount } }
    } catch (_: Exception) { 1 }

    private fun sendRaster(pdf: File, c: Cfg, info: BjIpp.Info, job: String, urf: Boolean): String? {
        val dpi = if (urf) info.urfDpi() else info.pickDpi()
        val gray = urf || info.useGray()
        val w = (210f / 25.4f * dpi).roundToInt()
        val h = (297f / 25.4f * dpi).roundToInt()
        // Dono taraf: setting ON ho, printer support kare aur 2 ya zyada page hon (bill + Terms). Ek page ka kaam ek taraf hi.
        var duplex = false
        val data: ByteArray = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                duplex = c.duplex && info.duplexOk() && r.pageCount >= 2
                val pw = BjIpp.PwgWriter(r.pageCount, urf)
                pw.setDuplex(duplex)
                val band = 400
                val bmp = Bitmap.createBitmap(w, band, Bitmap.Config.ARGB_8888)
                val px = IntArray(w)
                val lum = ByteArray(w)
                try {
                    for (i in 0 until r.pageCount) {
                        val pg = r.openPage(i)
                        try {
                            pw.beginPage(w, h, dpi, gray)
                            val land = pg.width > pg.height
                            var y0 = 0
                            while (y0 < h) {
                                val bh = min(band, h - y0)
                                bmp.eraseColor(Color.WHITE)
                                val m = Matrix()
                                if (!land) m.setScale(w / pg.width.toFloat(), h / pg.height.toFloat())
                                else { m.setScale(h / pg.width.toFloat(), w / pg.height.toFloat()); m.postRotate(90f); m.postTranslate(w.toFloat(), 0f) }
                                m.postTranslate(0f, -y0.toFloat())
                                pg.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                for (y in 0 until bh) {
                                    bmp.getPixels(px, 0, w, 0, y, w, 1)
                                    for (x in 0 until w) {
                                        val p = px[x]
                                        val a = p ushr 24
                                        val l = ((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8
                                        lum[x] = (if (a >= 255) l else (l * a + 255 * (255 - a)) / 255).toByte()
                                    }
                                    pw.line(lum)
                                }
                                y0 += bh
                            }
                            pw.endPage()
                        } finally { pg.close() }
                    }
                } finally { bmp.recycle() }
                pw.bytes()
            }
        }
        return BjIpp.printDoc(c.host, c.port, c.path, info, job, if (urf) "image/urf" else "image/pwg-raster", data, duplex)
    }
}
