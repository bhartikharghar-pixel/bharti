package com.bharti.shopcam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Galla (paise ka draw) par nazar.
 *  - camera ki tasveer me galle ka dabba (Prefs.galla) - usme halchal = galla khula
 *  - Telegram ke liye chhoti clip: pichhle 6 second + agle 10 second ki
 *    chhoti tasveerein (640px) jodkar 1-2 MB ki mp4 - asli 4K clip phone me alag banti hai
 */
class Galla(private val c: Context, private val onOpen: (String) -> Unit) {

    companion object {
        const val BEFORE_MS = 6_000L
        const val AFTER_MS = 10_000L
        @Volatile var msg = ""
        @Volatile var count = 0
    }

    private class Fr(val t: Long, val jpg: ByteArray)

    private val prev = HashMap<Int, IntArray>()       // har galle ki pichli tasveer
    private val hits = HashMap<Int, Int>()
    private var sig = ""
    private var which = ""
    private var lastOpen = 0L
    private val ring = ArrayDeque<Fr>()
    @Volatile private var recordingUntil = 0L
    private var after = ArrayList<Fr>()
    private var before: List<Fr> = emptyList()
    private var openedAt = 0L

    /** Is waqt tasveer jaldi chahiye? (galla bana ho to 3/sec, clip ke waqt 8/sec) */
    fun wanted(): Long = when {
        Prefs.gallas(c).isEmpty() -> 0L
        System.currentTimeMillis() < recordingUntil -> 120L
        else -> 300L
    }

    /** Har nayi tasveer par (main thread nahi) */
    fun step(bmp: Bitmap) {
        val zs = Prefs.gallas(c)
        if (zs.isEmpty()) { prev.clear(); hits.clear(); return }
        val sg = Prefs.rectsStr(zs)
        if (sg != sig) { sig = sg; prev.clear(); hits.clear() }      // dabbe badle
        val now = System.currentTimeMillis()

        // chhoti JPEG ring me (Telegram wali clip ke liye)
        val jpg = small(bmp)
        if (jpg != null) {
            if (now < recordingUntil) after.add(Fr(now, jpg))
            else {
                ring.addLast(Fr(now, jpg))
                while (ring.isNotEmpty() && now - ring.peekFirst()!!.t > BEFORE_MS) ring.pollFirst()
            }
        }
        if (recordingUntil in 1 until now) finishClip()

        // galle ke dabbe me halchal
        var hit = -1
        for ((i, z) in zs.withIndex()) {
            val moved = zoneMotion(bmp, z, i)
            val n = if (moved) (hits[i] ?: 0) + 1 else 0
            hits[i] = n
            if (n >= 2 && hit < 0) hit = i
        }
        if (hit >= 0 && now - lastOpen > 60_000 && recordingUntil == 0L) {
            lastOpen = now; hits.clear()
            which = if (zs.size > 1) "Galla " + (hit + 1) else "Galla"
            count++
            openedAt = now
            before = ring.toList(); ring.clear()
            after = ArrayList()
            recordingUntil = now + AFTER_MS
            msg = which.lowercase() + " khula " + SimpleDateFormat("hh:mm a", Locale.US).format(Date(now))
            onOpen(which)
        }
    }

    private fun zoneMotion(bmp: Bitmap, z: RectF, idx: Int): Boolean {
        val r = Rect((z.left * bmp.width).toInt(), (z.top * bmp.height).toInt(),
            (z.right * bmp.width).toInt(), (z.bottom * bmp.height).toInt())
        if (r.width() < 8 || r.height() < 8) return false
        val s = try {
            val crop = Bitmap.createBitmap(bmp, r.left, r.top, r.width(), r.height())
            val sc = Bitmap.createScaledBitmap(crop, 24, 24, true)
            if (crop !== bmp && crop !== sc) crop.recycle()
            sc
        } catch (e: Exception) { return false }
        val px = IntArray(24 * 24)
        s.getPixels(px, 0, 24, 0, 0, 24, 24)
        s.recycle()
        for (i in px.indices) {
            val p = px[i]
            px[i] = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
        }
        val old = prev[idx]; prev[idx] = px
        if (old == null) return false
        var changed = 0
        for (i in px.indices) if (abs(px[i] - old[i]) > 28) changed++
        // dabbe ka 12% se zyada badla = haath / draw hila
        return changed > px.size * 12 / 100
    }

    private fun small(b: Bitmap): ByteArray? = try {
        val sc = minOf(1f, 640f / maxOf(b.width, b.height))
        val s = if (sc < 1f) Bitmap.createScaledBitmap(b, (b.width * sc).toInt(), (b.height * sc).toInt(), true) else b
        val o = ByteArrayOutputStream(60 * 1024)
        s.compress(Bitmap.CompressFormat.JPEG, 70, o)
        if (s !== b) s.recycle()
        o.toByteArray()
    } catch (e: Exception) { null }

    private fun finishClip() {
        recordingUntil = 0L
        val frames = before + after
        before = emptyList(); after = ArrayList()
        val at = openedAt
        val wh = which
        if (frames.size < 3) return
        Thread {
            try {
                val dir = File(c.cacheDir, "galla").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val f = File(dir, "galla_" + SimpleDateFormat("HH-mm-ss", Locale.US).format(Date(at)) + ".mp4")
                if (!encode(frames, at, f)) { msg = "chhoti clip nahi bani"; return@Thread }
                if (Tg.on(c)) {
                    val cap = "💰 $wh khula — " + SimpleDateFormat("hh:mm a", Locale.US).format(Date(at)) +
                            "  ·  " + Prefs.camName(c) + "\n(chhoti clip; poori clip camera phone / Viewer me)"
                    val ok = Tg.file(c, "sendVideo", "video", f, "video/mp4", cap, mapOf("supports_streaming" to "true"))
                    msg = if (ok) "galla clip Telegram par gayi" else "Telegram: " + Tg.lastErr
                }
                f.delete()
            } catch (e: Exception) { msg = "galti: " + (e.message ?: "") }
        }.start()
    }

    /**
     * JPEG tasveerein -> H.264 mp4. Encoder ki surface par canvas se tasveer banate hain;
     * har tasveer ka asli samay muxer me khud likhte hain (tasveerein barabar gap par nahi aatin).
     */
    private fun encode(frames: List<Fr>, markAt: Long, out: File): Boolean {
        val b0 = BitmapFactory.decodeByteArray(frames[0].jpg, 0, frames[0].jpg.size) ?: return false
        val w = (b0.width / 16) * 16; val h = (b0.height / 16) * 16
        b0.recycle()
        if (w < 64 || h < 64) return false
        val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 900_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 10)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var mx: MediaMuxer? = null
        var started = false
        try {
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surf = codec.createInputSurface()
            codec.start()
            val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            mx = m
            var track = -1
            val info = MediaCodec.BufferInfo()
            val t0 = frames[0].t
            val pts = ArrayDeque<Long>()
            var lastPts = -1L
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val tp = Paint().apply { color = Color.WHITE; textSize = h / 18f; isFakeBoldText = true; setShadowLayer(4f, 0f, 0f, Color.BLACK) }
            val tf = SimpleDateFormat("hh:mm:ss a", Locale.US)

            fun drain(end: Boolean) {
                var waits = 0
                while (true) {
                    val oi = codec.dequeueOutputBuffer(info, if (end) 20_000 else 0)
                    if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end || ++waits > 250) return else continue }
                    if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track = m.addTrack(codec.outputFormat); m.start(); started = true; continue
                    }
                    if (oi < 0) continue
                    val ob = codec.getOutputBuffer(oi)
                    if (ob != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && started) {
                        var p = pts.pollFirst() ?: (lastPts + 100_000L)
                        if (p <= lastPts) p = lastPts + 1000
                        lastPts = p
                        info.presentationTimeUs = p
                        ob.position(info.offset); ob.limit(info.offset + info.size)
                        m.writeSampleData(track, ob, info)
                    }
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(oi, false)
                    if (eos) return
                }
            }

            for (fr in frames) {
                val bmp = BitmapFactory.decodeByteArray(fr.jpg, 0, fr.jpg.size) ?: continue
                val cv: Canvas = surf.lockHardwareCanvas()
                try {
                    cv.drawColor(Color.BLACK)
                    cv.drawBitmap(bmp, null, Rect(0, 0, w, h), paint)
                    val label = tf.format(Date(fr.t)) + if (fr.t >= markAt) "  ● " + which.lowercase() else ""
                    cv.drawText(label, 12f, h - 16f, tp)
                } finally { surf.unlockCanvasAndPost(cv) }
                bmp.recycle()
                pts.addLast((fr.t - t0) * 1000L)
                Thread.sleep(35)                       // encoder ko saans lene do
                drain(false)
            }
            codec.signalEndOfInputStream()
            drain(true)
            if (started) m.stop()
            surf.release()
            return started && out.length() > 1000
        } catch (e: Exception) {
            Log.w("Galla", "encode", e); return false
        } finally {
            try { codec.stop() } catch (e: Exception) {}
            try { codec.release() } catch (e: Exception) {}
            try { mx?.release() } catch (e: Exception) {}
        }
    }
}
