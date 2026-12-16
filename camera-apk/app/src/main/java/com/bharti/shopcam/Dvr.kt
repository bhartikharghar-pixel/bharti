package com.bharti.shopcam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Base64
import android.util.Log
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * CP Plus (Dahua) DVR se video - phone ke camera ki jagah.
 *
 *  - Har chuna hua camera (CAM1, CAM2…) ka "main" stream seedha mp4 tukdo me save hota hai
 *    (video dobara nahi banti, isliye phone par bojh kam aur quality DVR jaisi).
 *  - "sub" stream (halki) decode karke tasveer banti hai - AI, galla, raat ka pehra aur live ke liye.
 *  - Password sirf is phone ki settings me; URL me kabhi nahi jaata (Digest login).
 */
class Dvr(
    private val ctx: Context,
    private val onSeg: (ch: Int, f: File, startNs: Long) -> Unit,
) {
    companion object {
        @Volatile var msg = ""            // screen / Viewer par haal
        @Volatile var okAt = 0L           // aakhri baar tasveer kab aayi
        const val PORT = 554

        /** Ek baar judkar dekho - Viewer ke "DVR check" button ke liye */
        fun test(c: Context): String {
            val ip = Prefs.dvrIp(c)
            if (ip.isBlank()) return "DVR ka IP nahi bhara"
            val out = StringBuilder()
            for (ch in Prefs.dvrCams(c)) {
                for (sub in listOf(0, 1)) {
                    val r = try {
                        val s = Rtsp(ip, PORT, path(ch, sub), Prefs.dvrUser(c), Prefs.dvrPass(c))
                        try { val t = s.describeOnly(); "✅ $t" } finally { s.close() }
                    } catch (e: Exception) {
                        if (e is java.net.SocketTimeoutException || e is java.net.ConnectException ||
                            e is java.net.NoRouteToHostException) return "❌ " + why(e, c)
                        "❌ " + why(e, c)
                    }
                    out.append("CAM$ch ").append(if (sub == 0) "saaf" else "halki").append(": ").append(r).append("\n")
                }
            }
            return out.toString().trim()
        }

        fun path(ch: Int, sub: Int) = "/cam/realmonitor?channel=$ch&subtype=$sub"

        /** Galti ko seedhi bhasha me */
        fun why(e: Exception, c: Context): String {
            val m = e.message ?: e.javaClass.simpleName
            return when {
                e is AuthErr -> "user ya password galat hai"
                e is java.net.SocketTimeoutException || e is java.net.ConnectException ||
                        e is java.net.NoRouteToHostException ->
                    "DVR (" + Prefs.dvrIp(c) + ") tak nahi pahuncha — camera phone TP-Link WiFi par hai? " +
                            "(is phone ka IP: " + (LanServer.myIp() ?: "WiFi nahi") + ")"
                m.contains("404") -> "ye camera DVR me nahi hai"
                else -> m
            }
        }
    }

    class AuthErr : Exception("login galat")

    private class Ch(val n: Int) {
        @Volatile var latest: Bitmap? = null      // sabse nayi chhoti tasveer
        @Volatile var latestAt = 0L
        @Volatile var msg = "jud raha hai…"
        @Volatile var recMsg = ""
        val threads = ArrayList<Thread>()
        val sessions = ArrayList<Rtsp>()
        @Volatile var subFails = 0
        @Volatile var subWorked = false
        @Volatile var liveFromMain = false
    }

    private val chans = ArrayList<Ch>()
    @Volatile private var alive = false
    /** Tasveer kitni der me ek baar banani hai (CamService batata hai) */
    @Volatile var convEvery = 500L
    @Volatile var maxSide = 640f

    val channels: List<Int> get() = chans.map { it.n }

    fun start() {
        if (alive) return
        alive = true
        msg = "DVR se jud raha hai…"
        val ip = Prefs.dvrIp(ctx)
        if (ip.isBlank()) { msg = "❌ DVR ka IP nahi bhara (Viewer → ⚙ Camera → DVR)"; return }
        val recSub = Prefs.dvrRec(ctx) == "sub"
        for (n in Prefs.dvrCams(ctx)) {
            val ch = Ch(n)
            chans.add(ch)
            if (recSub) {
                spawn(ch, 1, rec = true, live = true)
            } else {
                spawn(ch, 0, rec = true, live = false)
                spawn(ch, 1, rec = false, live = true)
            }
        }
    }

    fun stop() {
        alive = false
        for (c in chans) {
            synchronized(c.sessions) { for (s in c.sessions) try { s.close() } catch (e: Exception) {} }
            for (t in c.threads) try { t.interrupt() } catch (e: Exception) {}
        }
        chans.clear()
    }

    /** Ek RTSP judav, toote to apne aap dobara */
    private fun spawn(ch: Ch, sub: Int, rec: Boolean, live: Boolean) {
        val t = Thread {
            var wait = 3000L
            while (alive) {
                // halki stream baar baar fail ho (kuch DVR me band hoti hai) to tasveer saaf stream se
                if (sub == 1 && !rec && !ch.subWorked && ch.subFails >= 2) {
                    ch.liveFromMain = true
                    ch.msg = "halki stream nahi chali — saaf stream se tasveer"
                    return@Thread
                }
                val s = Rtsp(Prefs.dvrIp(ctx), PORT, path(ch.n, sub), Prefs.dvrUser(ctx), Prefs.dvrPass(ctx))
                synchronized(ch.sessions) { ch.sessions.add(s) }
                var recw: SegWriter? = null
                var dec: Decoder? = null
                try {
                    s.open()
                    if (sub == 1) { ch.subWorked = true; ch.subFails = 0 }
                    wait = 3000L
                    if (rec) recw = SegWriter(ch.n, s.codec)
                    val wantLive = live || ch.liveFromMain
                    if (wantLive) dec = Decoder(ch, s.codec)
                    s.readLoop { au ->
                        if (!alive) throw InterruptedException()
                        recw?.add(au, s)
                        if (dec != null || ch.liveFromMain) {
                            if (dec == null) dec = Decoder(ch, s.codec)
                            dec?.add(au, s)
                        }
                    }
                } catch (e: InterruptedException) {
                    break
                } catch (e: Exception) {
                    if (!alive) break
                    if (sub == 1 && !rec && !ch.subWorked) ch.subFails++
                    val w = why(e, ctx)
                    ch.msg = "CAM${ch.n}: $w"
                    msg = "❌ CAM${ch.n}: $w"
                    Log.w("Dvr", "CAM${ch.n} sub=$sub", e)
                } finally {
                    try { recw?.close() } catch (e: Exception) {}
                    try { dec?.close() } catch (e: Exception) {}
                    try { s.close() } catch (e: Exception) {}
                    synchronized(ch.sessions) { ch.sessions.remove(s) }
                }
                if (!alive) break
                try { Thread.sleep(wait) } catch (e: InterruptedException) { break }
                wait = minOf(wait * 2, 20_000L)
            }
        }
        t.isDaemon = true
        t.name = "dvr-cam${ch.n}-$sub"
        ch.threads.add(t)
        t.start()
    }

    // ---------- tasveer ----------

    /** Kisi camera ki apni tasveer (clip ki photo ke liye) */
    fun latestOf(n: Int): Bitmap? = chans.firstOrNull { it.n == n }?.latest

    /** Sab chune hue camera ek saath (1 ho to wahi). Nayi Bitmap - lene wala recycle kar sakta hai. */
    /** Live/AI ki ek tasveer. phone di ho to uska khaana bhi (Phone + DVR). Nayi Bitmap lautti hai. */
    fun grab(side: Float, phone: Bitmap? = null, withPhone: Boolean = false): Bitmap? {
        val cs = chans.toList()
        if (cs.isEmpty() && !withPhone) return null
        val now = System.currentTimeMillis()
        val ph = phone?.takeIf { !it.isRecycled }
        val fresh = cs.mapNotNull { it.latest }.isNotEmpty() || ph != null
        if (!fresh) return null
        if (cs.size == 1 && !withPhone) {
            val b = cs[0].latest ?: return null
            return try { b.copy(Bitmap.Config.ARGB_8888, false) } catch (e: Exception) { null }
        }
        // khaane: DVR camera + (phone)
        val n = cs.size + (if (withPhone) 1 else 0)
        // aamne-saamne (2) ya 2x2 (3-4)
        val cols = if (n <= 2) n else 2
        val rows = (n + cols - 1) / cols
        val ref = cs.firstNotNullOfOrNull { it.latest }
        val aspect = if (ref != null) ref.width.toFloat() / ref.height else 16f / 9f
        val limit = side * 1.6f
        var cw = limit / cols
        var chh = cw / aspect
        if (chh * rows > limit) { chh = limit / rows; cw = chh * aspect }
        val W = cw.toInt().coerceAtLeast(16); val H = chh.toInt().coerceAtLeast(16)
        val out = Bitmap.createBitmap(W * cols, H * rows, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.drawColor(Color.rgb(20, 20, 20))
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        val tp = Paint().apply { color = Color.WHITE; textSize = (H / 14f).coerceAtLeast(12f); isAntiAlias = true
            setShadowLayer(3f, 1f, 1f, Color.BLACK) }
        // tasveer ko khaane me bina khinche bithao
        fun fit(b: Bitmap, x: Int, y: Int) {
            val s = minOf(W.toFloat() / b.width, H.toFloat() / b.height)
            val w = (b.width * s).toInt(); val hh = (b.height * s).toInt()
            val l = x + (W - w) / 2; val t = y + (H - hh) / 2
            try { cv.drawBitmap(b, null, Rect(l, t, l + w, t + hh), p) } catch (e: Exception) {}
        }
        for ((i, c) in cs.withIndex()) {
            val x = (i % cols) * W; val y = (i / cols) * H
            val b = c.latest
            if (b != null && !b.isRecycled && now - c.latestAt < 30_000) fit(b, x, y)
            else cv.drawText("CAM${c.n}: video nahi aa rahi", x + 10f, y + H / 2f, tp)
            cv.drawText("CAM${c.n}", x + 8f, y + tp.textSize + 4f, tp)
        }
        if (withPhone) {
            val i = cs.size
            val x = (i % cols) * W; val y = (i / cols) * H
            if (ph != null) fit(ph, x, y) else cv.drawText("Phone: tasveer nahi aa rahi", x + 10f, y + H / 2f, tp)
            cv.drawText("Phone", x + 8f, y + tp.textSize + 4f, tp)
        }
        return out
    }

    /** Sab camera theek chal rahe hain? (haal ke liye) */
    fun summary(): String {
        if (chans.isEmpty()) return msg
        val now = System.currentTimeMillis()
        return chans.joinToString("  ·  ") { c ->
            val live = c.latest != null && now - c.latestAt < 15_000
            "CAM${c.n}: " + (if (live) "✅ chal raha" else c.msg) + (if (c.recMsg.isNotEmpty()) " (" + c.recMsg + ")" else "")
        }
    }

    // ---------- mp4 tukde (bina dobara banaye) ----------

    private inner class SegWriter(private val n: Int, private val codec: String) {
        private var mx: MediaMuxer? = null
        private var track = -1
        private var file: File? = null
        private var t0 = 0L            // tukde ka pehla timestamp (90 kHz)
        private var startNs = 0L
        private var startMs = 0L
        private var lastPts = -1L
        private var frames = 0

        fun add(au: Au, s: Rtsp) {
            if (au.key) {
                val since = System.currentTimeMillis() - startMs
                if (mx == null || since >= Prefs.SEG_SEC * 1000L) {
                    finish()
                    begin(au, s)
                }
            }
            val m = mx ?: return
            var pts = (au.ts - t0) * 1000L / 90L
            if (pts <= lastPts) pts = lastPts + 1000
            lastPts = pts
            val data = annexB(au.vcl)
            val info = MediaCodec.BufferInfo()
            info.set(0, data.size, pts, if (au.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            try { m.writeSampleData(track, ByteBuffer.wrap(data), info); frames++ }
            catch (e: Exception) { Log.w("Dvr", "sample", e); finish() }
        }

        private fun begin(au: Au, s: Rtsp) {
            val fmt = s.format() ?: return
            val f = File(Clips.segDir(ctx), "seg_c${n}_${System.currentTimeMillis()}.mp4")
            try {
                val m = MediaMuxer(f.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                track = m.addTrack(fmt)
                m.start()
                mx = m; file = f
                t0 = au.ts; lastPts = -1L; frames = 0
                startNs = System.nanoTime(); startMs = System.currentTimeMillis()
                chans.firstOrNull { it.n == n }?.recMsg = ""
            } catch (e: Exception) {
                Log.w("Dvr", "muxer", e)
                chans.firstOrNull { it.n == n }?.recMsg = "record nahi: " + (e.message ?: "")
                try { f.delete() } catch (x: Exception) {}
                mx = null
            }
        }

        private fun finish() {
            val m = mx ?: return
            val f = file
            mx = null; file = null
            val ok = try { m.stop(); true } catch (e: Exception) { false }
            try { m.release() } catch (e: Exception) {}
            if (f != null) {
                if (ok && frames > 0 && f.length() > 1024) onSeg(n, f, startNs) else f.delete()
            }
        }

        fun close() = finish()
    }

    // ---------- decode karke chhoti tasveer ----------

    private inner class Decoder(private val ch: Ch, private val codec: String) {
        private var mc: MediaCodec? = null
        private var needKey = true
        private var lastConv = 0L
        private var t0 = -1L

        fun add(au: Au, s: Rtsp) {
            if (mc == null) {
                if (!au.key) return
                val fmt = s.format() ?: return
                try {
                    val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
                    fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 * 1024 * 1024)
                    c.configure(fmt, null, null, 0)
                    c.start()
                    mc = c; needKey = false; t0 = au.ts
                } catch (e: Exception) {
                    ch.msg = "video khul nahi rahi: " + (e.message ?: ""); return
                }
            }
            val c = mc ?: return
            if (needKey && !au.key) return
            needKey = false
            try {
                val ii = c.dequeueInputBuffer(20_000)
                if (ii < 0) { needKey = true; drain(c); return }       // decoder peeche - agli key frame se
                val ib = c.getInputBuffer(ii)!!
                ib.clear()
                val data = annexB(if (au.key) s.params() + au.vcl else au.vcl)
                if (data.size > ib.capacity()) { c.queueInputBuffer(ii, 0, 0, 0, 0); needKey = true; return }
                ib.put(data)
                c.queueInputBuffer(ii, 0, data.size, (au.ts - t0) * 1000L / 90L, 0)
                drain(c)
            } catch (e: Exception) {
                Log.w("Dvr", "decode", e)
                close(); needKey = true
            }
        }

        private fun drain(c: MediaCodec) {
            val info = MediaCodec.BufferInfo()
            while (true) {
                val oi = c.dequeueOutputBuffer(info, 0)
                if (oi < 0) { if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) return else continue }
                val now = System.currentTimeMillis()
                if (now - lastConv >= convEvery && info.size >= 0) {
                    lastConv = now
                    val b = try { toBitmap(c, oi) } catch (e: Exception) { null }
                    if (b != null) {
                        ch.latest = b; ch.latestAt = now; ch.msg = "✅ chal raha"
                        okAt = now; msg = "✅ DVR se video aa rahi hai"
                    }
                }
                c.releaseOutputBuffer(oi, false)
            }
        }

        private fun toBitmap(c: MediaCodec, oi: Int): Bitmap? {
            val img = try { c.getOutputImage(oi) } catch (e: Exception) { null }
            if (img != null) {
                try { return Yuv.image(img, maxSide) } finally { img.close() }
            }
            val ob = c.getOutputBuffer(oi) ?: return null
            return Yuv.buffer(ob, c.outputFormat, maxSide)
        }

        fun close() {
            val c = mc ?: return
            mc = null
            try { c.stop() } catch (e: Exception) {}
            try { c.release() } catch (e: Exception) {}
        }
    }
}

/** Ek poori tasveer (frame) ke NAL tukde */
class Au(val vcl: List<ByteArray>, val ts: Long, val key: Boolean)

private val START = byteArrayOf(0, 0, 0, 1)
fun annexB(nals: List<ByteArray>): ByteArray {
    val bo = ByteArrayOutputStream(nals.sumOf { it.size + 4 })
    for (n in nals) { bo.write(START); bo.write(n) }
    return bo.toByteArray()
}

/**
 * Chhota RTSP client: TCP par (interleaved), Digest/Basic login, H.264 aur H.265.
 * Sirf video track lete hain (CP Plus camera me awaaz aksar nahi hoti; awaaz phone ke mic se).
 */
class Rtsp(private val host: String, private val port: Int, private val path: String,
           private val user: String, private val pass: String) {

    private var sock: Socket? = null
    private var ins: InputStream? = null
    private var out: OutputStream? = null
    private var cseq = 1
    private var authHdr: String? = null
    private var authChallenge: Map<String, String>? = null
    private var authBasic = false
    private var session = ""
    private var timeoutSec = 60
    private val url = "rtsp://$host:$port$path"
    var codec = ""; private set           // "h264" / "h265"
    private var pt = -1
    private var vps: ByteArray? = null
    private var sps: ByteArray? = null
    private var pps: ByteArray? = null
    @Volatile private var closed = false

    private class Resp(val code: Int, val headers: Map<String, String>, val body: String)

    fun close() {
        closed = true
        try { sock?.close() } catch (e: Exception) {}
    }

    private fun connect() {
        val s = Socket()
        s.connect(InetSocketAddress(host, port), 5000)
        s.soTimeout = 10_000
        s.tcpNoDelay = true
        sock = s
        ins = BufferedInputStream(s.getInputStream(), 256 * 1024)
        out = s.getOutputStream()
    }

    /** Sirf login aur video ki jaankari (test ke liye) */
    fun describeOnly(): String {
        connect()
        val sdp = describe()
        parseSdp(sdp)
        return codec.uppercase() + (dims()?.let { "  " + it.first + "x" + it.second } ?: "")
    }

    fun open() {
        connect()
        request("OPTIONS", url, emptyMap())
        val sdp = describe()
        val ctrl = parseSdp(sdp)
        val r = request("SETUP", ctrl, mapOf("Transport" to "RTP/AVP/TCP;unicast;interleaved=0-1"))
        if (r.code != 200) throw Exception("SETUP " + r.code)
        val ses = r.headers["session"] ?: ""
        session = ses.substringBefore(";").trim()
        Regex("timeout=(\\d+)").find(ses)?.groupValues?.get(1)?.toIntOrNull()?.let { timeoutSec = it.coerceIn(10, 300) }
        val p = request("PLAY", baseUrl ?: url, mapOf("Range" to "npt=0.000-"))
        if (p.code != 200) throw Exception("PLAY " + p.code)
    }

    private var baseUrl: String? = null

    private fun describe(): String {
        val r = request("DESCRIBE", url, mapOf("Accept" to "application/sdp"))
        if (r.code == 401) throw Dvr.AuthErr()
        if (r.code != 200) throw Exception("DVR ne mana kiya (" + r.code + ")")
        baseUrl = r.headers["content-base"]?.trim()?.ifEmpty { null } ?: r.headers["content-location"]?.trim()?.ifEmpty { null }
        return r.body
    }

    /** SDP se video track: codec, payload type, parameter sets; control URL lautata hai */
    private fun parseSdp(sdp: String): String {
        var inVideo = false
        var ctrl = ""
        for (raw in sdp.lines()) {
            val l = raw.trim()
            if (l.startsWith("m=")) { if (inVideo && codec.isNotEmpty()) break; inVideo = l.startsWith("m=video"); if (inVideo) pt = l.split(" ").getOrNull(3)?.toIntOrNull() ?: -1; continue }
            if (!inVideo) continue
            if (l.startsWith("a=rtpmap:")) {
                val enc = l.substringAfter(" ").substringBefore("/").uppercase()
                codec = when (enc) { "H264" -> "h264"; "H265", "HEVC" -> "h265"; else -> codec }
            } else if (l.startsWith("a=control:")) {
                ctrl = l.substringAfter("a=control:").trim()
            } else if (l.startsWith("a=fmtp:")) {
                val kv = l.substringAfter(" ").split(";").associate {
                    val i = it.indexOf('='); if (i > 0) it.substring(0, i).trim().lowercase() to it.substring(i + 1).trim() else "" to ""
                }
                fun b64(s: String?): ByteArray? = try { if (s.isNullOrEmpty()) null else Base64.decode(s, Base64.DEFAULT) } catch (e: Exception) { null }
                kv["sprop-parameter-sets"]?.split(",")?.let { ps ->
                    for (p in ps) { val b = b64(p) ?: continue; if (b.isNotEmpty()) when (b[0].toInt() and 0x1f) { 7 -> sps = b; 8 -> pps = b } }
                }
                b64(kv["sprop-vps"])?.let { vps = it }
                b64(kv["sprop-sps"])?.let { sps = it }
                b64(kv["sprop-pps"])?.let { pps = it }
            }
        }
        if (codec.isEmpty()) throw Exception("video H.264/H.265 nahi hai")
        val base = baseUrl ?: url
        return when {
            ctrl.isEmpty() || ctrl == "*" -> base
            ctrl.startsWith("rtsp://", true) -> ctrl
            base.endsWith("/") -> base + ctrl
            else -> "$base/$ctrl"
        }
    }

    // ---------- RTSP request + login ----------

    @Synchronized
    private fun send(method: String, u: String, extra: Map<String, String>) {
        val sb = StringBuilder().append(method).append(' ').append(u).append(" RTSP/1.0\r\n")
            .append("CSeq: ").append(cseq++).append("\r\n")
            .append("User-Agent: BhartiShopCam\r\n")
        if (session.isNotEmpty()) sb.append("Session: ").append(session).append("\r\n")
        auth(method, u)?.let { sb.append("Authorization: ").append(it).append("\r\n") }
        for ((k, v) in extra) sb.append(k).append(": ").append(v).append("\r\n")
        sb.append("\r\n")
        out!!.write(sb.toString().toByteArray()); out!!.flush()
    }

    private fun request(method: String, u: String, extra: Map<String, String>): Resp {
        send(method, u, extra)
        var r = readResp()
        if (r.code == 401 && (authChallenge == null || authHdr == null)) {
            val ch = r.headers["www-authenticate"] ?: throw Dvr.AuthErr()
            setChallenge(ch)
            send(method, u, extra)
            r = readResp()
            if (r.code == 401) throw Dvr.AuthErr()
        }
        return r
    }

    private fun setChallenge(all: String) {
        // kai header ho sakte hain (\n se jode) - Digest pehle
        val parts = all.split("\n").map { it.trim() }
        val dig = parts.firstOrNull { it.startsWith("Digest", true) }
        if (dig != null) {
            val m = HashMap<String, String>()
            Regex("(\\w+)=(\"([^\"]*)\"|[^,\\s]+)").findAll(dig.substring(6)).forEach {
                m[it.groupValues[1].lowercase()] = it.groupValues[3].ifEmpty { it.groupValues[2].trim('"') }
            }
            authChallenge = m; authBasic = false
        } else {
            authChallenge = emptyMap(); authBasic = true
        }
        authHdr = "set"
    }

    private var nc = 0
    private fun auth(method: String, u: String): String? {
        val c = authChallenge ?: return null
        if (authBasic) return "Basic " + Base64.encodeToString("$user:$pass".toByteArray(), Base64.NO_WRAP)
        val realm = c["realm"] ?: ""; val nonce = c["nonce"] ?: ""
        val ha1 = md5("$user:$realm:$pass"); val ha2 = md5("$method:$u")
        val qop = c["qop"]?.split(",")?.map { it.trim() }?.firstOrNull { it == "auth" }
        val sb = StringBuilder("Digest username=\"").append(user).append("\", realm=\"").append(realm)
            .append("\", nonce=\"").append(nonce).append("\", uri=\"").append(u).append("\"")
        if (qop != null) {
            nc++
            val ncs = String.format("%08x", nc)
            val cn = md5(System.nanoTime().toString()).take(16)
            sb.append(", qop=").append(qop).append(", nc=").append(ncs).append(", cnonce=\"").append(cn).append("\"")
                .append(", response=\"").append(md5("$ha1:$nonce:$ncs:$cn:$qop:$ha2")).append("\"")
        } else {
            sb.append(", response=\"").append(md5("$ha1:$nonce:$ha2")).append("\"")
        }
        c["opaque"]?.let { sb.append(", opaque=\"").append(it).append("\"") }
        if (c.containsKey("algorithm")) sb.append(", algorithm=MD5")
        return sb.toString()
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { String.format("%02x", it) }

    private fun readLine(): String {
        val i = ins!!
        val bo = ByteArrayOutputStream(128)
        while (true) {
            val b = i.read()
            if (b < 0) throw java.io.EOFException("DVR ne judav tod diya")
            if (b == '\n'.code) break
            if (b != '\r'.code) bo.write(b)
            if (bo.size() > 8192) throw Exception("galat jawab")
        }
        return bo.toString("UTF-8")
    }

    /** Status line pehle hi padh li ho to first me de do */
    private fun readResp(first: String? = null): Resp {
        var line = first ?: readLine()
        while (!line.startsWith("RTSP/")) {
            // beech me video ka packet aa gaya ho (PLAY ke baad) - chhod do
            if (line.isEmpty()) { line = readLine(); continue }
            line = readLine()
        }
        val code = line.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
        val h = LinkedHashMap<String, String>()
        while (true) {
            val l = readLine()
            if (l.isEmpty()) break
            val i = l.indexOf(':')
            if (i > 0) {
                val k = l.substring(0, i).trim().lowercase(); val v = l.substring(i + 1).trim()
                h[k] = if (h.containsKey(k)) h[k] + "\n" + v else v
            }
        }
        val len = h["content-length"]?.toIntOrNull() ?: 0
        val body = if (len > 0) String(readN(len), Charsets.UTF_8) else ""
        return Resp(code, h, body)
    }

    private fun readN(n: Int): ByteArray {
        val b = ByteArray(n); var o = 0
        while (o < n) { val k = ins!!.read(b, o, n - o); if (k < 0) throw java.io.EOFException("DVR ne judav tod diya"); o += k }
        return b
    }

    // ---------- video ----------

    fun format(): MediaFormat? {
        val s = sps ?: return null; val p = pps ?: return null
        val (w, h) = dims() ?: (1920 to 1080)
        return if (codec == "h265") {
            val v = vps ?: return null
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_HEVC, w, h).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(annexB(listOf(v, s, p))))
            }
        } else {
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(annexB(listOf(s))))
                setByteBuffer("csd-1", ByteBuffer.wrap(annexB(listOf(p))))
            }
        }
    }

    fun params(): List<ByteArray> = listOfNotNull(if (codec == "h265") vps else null, sps, pps)

    fun dims(): Pair<Int, Int>? = try { sps?.let { if (codec == "h265") SpsParse.h265(it) else SpsParse.h264(it) } } catch (e: Exception) { null }

    /** Video padhte raho; har poori frame par onAu */
    fun readLoop(onAu: (Au) -> Unit) {
        val i = ins!!
        sock?.soTimeout = 15_000
        var lastKeep = System.currentTimeMillis()
        val nals = ArrayList<ByteArray>()
        var curTs = -1L
        var fu: ByteArrayOutputStream? = null
        var tsHigh = 0L; var lastRaw = -1L
        var gotKey = false

        fun flush() {
            if (nals.isEmpty()) return
            val vcl = ArrayList<ByteArray>()
            var key = false
            for (n in nals) {
                if (codec == "h265") {
                    val t = (n[0].toInt() shr 1) and 0x3f
                    when (t) {
                        32 -> vps = n; 33 -> sps = n; 34 -> pps = n
                        35, 39, 40 -> {}
                        else -> { if (t < 32) { vcl.add(n); if (t in 16..21) key = true } }
                    }
                } else {
                    val t = n[0].toInt() and 0x1f
                    when (t) {
                        7 -> sps = n; 8 -> pps = n
                        6, 9 -> {}
                        else -> { if (t in 1..5) { vcl.add(n); if (t == 5) key = true } }
                    }
                }
            }
            nals.clear()
            if (vcl.isEmpty()) return
            if (key) gotKey = true
            if (!gotKey) return
            onAu(Au(vcl, curTs, key))
        }

        while (!closed) {
            val now = System.currentTimeMillis()
            if (now - lastKeep > timeoutSec * 1000L / 2) {
                lastKeep = now
                try { send("GET_PARAMETER", baseUrl ?: url, emptyMap()) } catch (e: Exception) { throw e }
            }
            val b = i.read()
            if (b < 0) throw java.io.EOFException("DVR ne judav tod diya")
            if (b != '$'.code) {
                // RTSP ka jawab (keepalive) - poora padh ke chhodo
                if (b == 'R'.code) { readResp("R" + readLine()) }
                continue
            }
            val chn = i.read()
            val len = (i.read() shl 8) or i.read()
            if (len <= 0) continue
            val pkt = readN(len)
            if (chn != 0 || len < 12) continue
            val v0 = pkt[0].toInt() and 0xff
            val cc = v0 and 0x0f
            val marker = (pkt[1].toInt() and 0x80) != 0
            val ptype = pkt[1].toInt() and 0x7f
            if (pt >= 0 && ptype != pt) continue
            val raw = ((pkt[4].toLong() and 0xff) shl 24) or ((pkt[5].toLong() and 0xff) shl 16) or
                    ((pkt[6].toLong() and 0xff) shl 8) or (pkt[7].toLong() and 0xff)
            if (lastRaw >= 0 && raw < lastRaw && lastRaw - raw > 0x80000000L) tsHigh += 0x100000000L
            lastRaw = raw
            val ts = tsHigh + raw
            var off = 12 + cc * 4
            if ((v0 and 0x10) != 0 && pkt.size >= off + 4) {
                val el = ((pkt[off + 2].toInt() and 0xff) shl 8) or (pkt[off + 3].toInt() and 0xff)
                off += 4 + el * 4
            }
            var end = pkt.size
            if ((v0 and 0x20) != 0) end -= (pkt[pkt.size - 1].toInt() and 0xff)
            if (off >= end) continue
            if (curTs >= 0 && ts != curTs) { flush(); fu = null }
            curTs = ts

            if (codec == "h265") {
                if (end - off < 2) continue
                val t = (pkt[off].toInt() shr 1) and 0x3f
                when (t) {
                    48 -> { // AP
                        var p = off + 2
                        while (p + 2 <= end) {
                            val n = ((pkt[p].toInt() and 0xff) shl 8) or (pkt[p + 1].toInt() and 0xff); p += 2
                            if (n <= 0 || p + n > end) break
                            nals.add(pkt.copyOfRange(p, p + n)); p += n
                        }
                    }
                    49 -> { // FU
                        if (end - off < 3) continue
                        val fh = pkt[off + 2].toInt() and 0xff
                        val ft = fh and 0x3f
                        if ((fh and 0x80) != 0) {
                            fu = ByteArrayOutputStream(64 * 1024)
                            fu.write(((pkt[off].toInt() and 0x81) or (ft shl 1)))
                            fu.write(pkt[off + 1].toInt())
                        }
                        val f = fu
                        if (f != null) {
                            f.write(pkt, off + 3, end - off - 3)
                            if ((fh and 0x40) != 0) { nals.add(f.toByteArray()); fu = null }
                        }
                    }
                    else -> nals.add(pkt.copyOfRange(off, end))
                }
            } else {
                val t = pkt[off].toInt() and 0x1f
                when (t) {
                    24 -> { // STAP-A
                        var p = off + 1
                        while (p + 2 <= end) {
                            val n = ((pkt[p].toInt() and 0xff) shl 8) or (pkt[p + 1].toInt() and 0xff); p += 2
                            if (n <= 0 || p + n > end) break
                            nals.add(pkt.copyOfRange(p, p + n)); p += n
                        }
                    }
                    28 -> { // FU-A
                        if (end - off < 2) continue
                        val fh = pkt[off + 1].toInt() and 0xff
                        if ((fh and 0x80) != 0) {
                            fu = ByteArrayOutputStream(64 * 1024)
                            fu.write((pkt[off].toInt() and 0xe0) or (fh and 0x1f))
                        }
                        val f = fu
                        if (f != null) {
                            f.write(pkt, off + 2, end - off - 2)
                            if ((fh and 0x40) != 0) { nals.add(f.toByteArray()); fu = null }
                        }
                    }
                    else -> if (t in 1..23) nals.add(pkt.copyOfRange(off, end))
                }
            }
            if (marker) { flush(); fu = null; curTs = -1 }
        }
    }
}

/** SPS se video ki chaudai-oonchai */
object SpsParse {
    private class Bits(b: ByteArray) {
        private val d: ByteArray
        private var p = 0
        init {
            // 00 00 03 hatao
            val o = ByteArrayOutputStream(b.size); var z = 0
            for (x in b) { val v = x.toInt() and 0xff; if (z >= 2 && v == 3) { z = 0; continue }; o.write(v); z = if (v == 0) z + 1 else 0 }
            d = o.toByteArray()
        }
        fun u(n: Int): Int { var r = 0; repeat(n) { r = (r shl 1) or bit() }; return r }
        fun bit(): Int { val v = (d[p shr 3].toInt() shr (7 - (p and 7))) and 1; p++; return v }
        fun skip(n: Int) { p += n }
        fun ue(): Int { var z = 0; while (bit() == 0 && z < 32) z++; return ((1 shl z) - 1) + u(z) }
        fun se(): Int { val k = ue(); return if (k and 1 == 1) (k + 1) / 2 else -(k / 2) }
    }

    fun h264(sps: ByteArray): Pair<Int, Int> {
        val b = Bits(sps)
        b.skip(8)
        val prof = b.u(8); b.skip(16); b.ue()
        var chroma = 1
        if (prof in listOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            chroma = b.ue(); if (chroma == 3) b.skip(1)
            b.ue(); b.ue(); b.skip(1)
            if (b.bit() == 1) {
                for (i in 0 until if (chroma != 3) 8 else 12) {
                    if (b.bit() == 1) {
                        val size = if (i < 6) 16 else 64
                        var last = 8; var next = 8
                        for (j in 0 until size) { if (next != 0) { next = (last + b.se() + 256) % 256 }; last = if (next == 0) last else next }
                    }
                }
            }
        }
        b.ue()
        val poc = b.ue()
        if (poc == 0) b.ue() else if (poc == 1) { b.skip(1); b.se(); b.se(); val n = b.ue(); repeat(n) { b.se() } }
        b.ue(); b.skip(1)
        val wm = b.ue(); val hm = b.ue()
        val fmo = b.bit()
        if (fmo == 0) b.skip(1)
        b.skip(1)
        var w = (wm + 1) * 16; var h = (2 - fmo) * (hm + 1) * 16
        if (b.bit() == 1) {
            val cx = if (chroma == 0) 1 else 2; val cy = (if (chroma == 1 || chroma == 0) 2 else 1) * (2 - fmo)
            val l = b.ue(); val r = b.ue(); val t = b.ue(); val bo = b.ue()
            w -= (l + r) * cx; h -= (t + bo) * cy
        }
        return w to h
    }

    fun h265(sps: ByteArray): Pair<Int, Int> {
        val b = Bits(sps)
        b.skip(16)
        b.skip(4)
        val maxSub = b.u(3); b.skip(1)
        // profile_tier_level
        b.skip(96)
        val pp = IntArray(maxSub); val lp = IntArray(maxSub)
        for (i in 0 until maxSub) { pp[i] = b.bit(); lp[i] = b.bit() }
        if (maxSub > 0) for (i in maxSub until 8) b.skip(2)
        for (i in 0 until maxSub) { if (pp[i] == 1) b.skip(88); if (lp[i] == 1) b.skip(8) }
        b.ue()
        val chroma = b.ue()
        if (chroma == 3) b.skip(1)
        var w = b.ue(); var h = b.ue()
        if (b.bit() == 1) {
            val sx = if (chroma == 1 || chroma == 2) 2 else 1; val sy = if (chroma == 1) 2 else 1
            val l = b.ue(); val r = b.ue(); val t = b.ue(); val bo = b.ue()
            w -= (l + r) * sx; h -= (t + bo) * sy
        }
        return w to h
    }
}

/** Decoder ki YUV tasveer -> chhoti Bitmap */
object Yuv {
    fun image(img: android.media.Image, maxSide: Float): Bitmap? {
        val cr = img.cropRect
        val w = cr.width(); val hh = cr.height()
        if (w <= 0 || hh <= 0) return null
        val pl = img.planes
        if (pl.size < 3) return null
        val y = pl[0]; val u = pl[1]; val v = pl[2]
        val step = maxOf(1, kotlin.math.ceil(maxOf(w, hh) / maxSide).toInt())
        val ow = w / step; val oh = hh / step
        val yb = bytes(y.buffer); val ub = bytes(u.buffer); val vb = bytes(v.buffer)
        val ys = y.rowStride; val yp = y.pixelStride
        val us = u.rowStride; val up = u.pixelStride
        val vs = v.rowStride; val vp = v.pixelStride
        val px = IntArray(ow * oh)
        var k = 0
        for (r in 0 until oh) {
            val sy = cr.top + r * step
            val cyr = sy / 2
            for (cI in 0 until ow) {
                val sx = cr.left + cI * step
                val Y = at(yb, sy * ys + sx * yp, 0)
                val cx = sx / 2
                val U = at(ub, cyr * us + cx * up, 128) - 128
                val V = at(vb, cyr * vs + cx * vp, 128) - 128
                px[k++] = rgb(Y, U, V)
            }
        }
        return Bitmap.createBitmap(px, ow, oh, Bitmap.Config.ARGB_8888)
    }

    /** Purane decoder (getOutputImage na de): NV12 / I420 maan ke */
    fun buffer(ob: ByteBuffer, f: MediaFormat, maxSide: Float): Bitmap? {
        val w = f.getInteger(MediaFormat.KEY_WIDTH); val h = f.getInteger(MediaFormat.KEY_HEIGHT)
        val stride = if (f.containsKey("stride")) f.getInteger("stride") else w
        val slice = if (f.containsKey("slice-height")) f.getInteger("slice-height") else h
        val color = if (f.containsKey(MediaFormat.KEY_COLOR_FORMAT)) f.getInteger(MediaFormat.KEY_COLOR_FORMAT) else 21
        val d = bytes(ob)
        val step = maxOf(1, kotlin.math.ceil(maxOf(w, h) / maxSide).toInt())
        val ow = w / step; val oh = h / step
        val px = IntArray(ow * oh)
        val cStart = stride * slice
        var k = 0
        for (r in 0 until oh) {
            val sy = r * step
            for (c in 0 until ow) {
                val sx = c * step
                val Y = at(d, sy * stride + sx, 0)
                val U: Int; val V: Int
                if (color == 19) {   // I420
                    val qi = (sy / 2) * (stride / 2) + sx / 2
                    U = at(d, cStart + qi, 128) - 128
                    V = at(d, cStart + cStart / 4 + qi, 128) - 128
                } else {             // NV12
                    val ci = cStart + (sy / 2) * stride + (sx / 2) * 2
                    U = at(d, ci, 128) - 128
                    V = at(d, ci + 1, 128) - 128
                }
                px[k++] = rgb(Y, U, V)
            }
        }
        return Bitmap.createBitmap(px, ow, oh, Bitmap.Config.ARGB_8888)
    }

    private fun at(a: ByteArray, i: Int, def: Int): Int = if (i >= 0 && i < a.size) a[i].toInt() and 0xff else def

    private fun bytes(b: ByteBuffer): ByteArray {
        val d = b.duplicate(); d.position(0)
        val a = ByteArray(d.remaining()); d.get(a); return a
    }

    private fun rgb(y0: Int, u: Int, v: Int): Int {
        val y = (y0 - 16).coerceAtLeast(0) * 1192
        val r = ((y + 1634 * v) shr 10).coerceIn(0, 255)
        val g = ((y - 833 * v - 400 * u) shr 10).coerceIn(0, 255)
        val b = ((y + 2066 * u) shr 10).coerceIn(0, 255)
        return (0xff shl 24) or (r shl 16) or (g shl 8) or b
    }
}
