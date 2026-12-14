package com.bharti.shopcam

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Chhote video tukdo ko ek mp4 me jodta hai, aur AudioHub ki lagataar awaaz
 * saath me lagata hai.
 *
 * Har tukda apne ASLI shuru hone ke samay par rakha jata hai (do tukdo ke
 * beech camera ko dobara chalne me jo pal lagta hai, wahan tasveer ruki
 * dikhegi). Isse awaaz kabhi video se aage-peeche nahi hoti.
 */
object Joiner {

    data class Part(val file: File, val startNs: Long)

    private class Aac(val data: ByteArray, val ptsUs: Long, val flags: Int)

    /** audio: clip ke shuru (parts[0].startNs) se shuru hone wali 16 kHz awaaz */
    fun join(parts0: List<Part>, out: File, audio: ShortArray?): Boolean {
        val parts = parts0.filter { it.file.exists() && it.file.length() > 1024 }.sortedBy { it.startNs }
        if (parts.isEmpty()) return false
        val t0 = parts[0].startNs

        var muxer: MediaMuxer? = null
        var started = false
        try {
            // video ka format pehle tukde se
            var vFmt: MediaFormat? = null
            run {
                val ex = MediaExtractor()
                try {
                    ex.setDataSource(parts[0].file.absolutePath)
                    for (i in 0 until ex.trackCount) {
                        val f = ex.getTrackFormat(i)
                        if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) { vFmt = f; break }
                    }
                } finally { ex.release() }
            }
            val vf = vFmt ?: return false
            var rot = 0
            if (vf.containsKey(MediaFormat.KEY_ROTATION)) {
                rot = vf.getInteger(MediaFormat.KEY_ROTATION)
                vf.setInteger(MediaFormat.KEY_ROTATION, 0)
            }

            // awaaz ko AAC me badlo (pehle hi, kyunki muxer ko saare track shuru me chahiye)
            var aFmt: MediaFormat? = null
            val aac = ArrayList<Aac>()
            if (audio != null && audio.isNotEmpty()) {
                try { aFmt = encode(audio, aac) } catch (e: Exception) { Log.w("Joiner", "aac", e); aac.clear(); aFmt = null }
            }

            val mx = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mx
            if (rot != 0) mx.setOrientationHint(rot)
            val vTrack = mx.addTrack(vf)
            val af = aFmt
            val aTrack = if (af != null && aac.isNotEmpty()) mx.addTrack(af) else -1
            mx.start(); started = true

            val buf = ByteBuffer.allocate(4 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var lastV = -1L
            var ai = 0

            fun audioUpTo(us: Long) {
                if (aTrack < 0) return
                while (ai < aac.size && aac[ai].ptsUs <= us) {
                    val a = aac[ai++]
                    val bb = ByteBuffer.wrap(a.data)
                    info.set(0, a.data.size, a.ptsUs, a.flags)
                    mx.writeSampleData(aTrack, bb, info)
                }
            }

            for (p in parts) {
                val ex = MediaExtractor()
                try {
                    ex.setDataSource(p.file.absolutePath)
                    var vIn = -1
                    for (i in 0 until ex.trackCount) {
                        if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) { vIn = i; break }
                    }
                    if (vIn < 0) continue
                    ex.selectTrack(vIn)
                    // tukda apne asli samay par
                    val first = ex.sampleTime.coerceAtLeast(0L)
                    var off = (p.startNs - t0) / 1000 - first
                    if (first + off <= lastV) off = lastV + 33_333L - first
                    while (true) {
                        buf.clear()
                        val sz = ex.readSampleData(buf, 0)
                        if (sz < 0) break
                        var pts = ex.sampleTime + off
                        if (pts <= lastV) pts = lastV + 1000
                        audioUpTo(pts)
                        info.set(0, sz, pts, ex.sampleFlags)
                        mx.writeSampleData(vTrack, buf, info)
                        lastV = pts
                        ex.advance()
                    }
                } catch (e: Exception) {
                    Log.w("Joiner", "tukda kharab: " + p.file.name, e)   // baaki phir bhi jud jayein
                } finally {
                    try { ex.release() } catch (e: Exception) {}
                }
            }
            if (lastV < 0) return false
            audioUpTo(lastV + 40_000L)        // video khatam hone tak ki awaaz
            return true
        } catch (e: Exception) {
            Log.e("Joiner", "join", e)
            return false
        } finally {
            try { if (started) muxer?.stop() } catch (e: Exception) {}
            try { muxer?.release() } catch (e: Exception) {}
        }
    }

    /** Sirf awaaz: 16 kHz PCM -> .m4a file (Telegram par baatein bhejne ke liye) */
    fun audioM4a(pcm: ShortArray, out: File): Boolean {
        var mx: MediaMuxer? = null
        return try {
            val aac = ArrayList<Aac>()
            val f = encode(pcm, aac) ?: return false
            if (aac.isEmpty()) return false
            val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            mx = m
            val t = m.addTrack(f)
            m.start()
            val info = MediaCodec.BufferInfo()
            for (a in aac) {
                info.set(0, a.data.size, a.ptsUs, a.flags)
                m.writeSampleData(t, ByteBuffer.wrap(a.data), info)
            }
            m.stop()
            out.exists() && out.length() > 0
        } catch (e: Exception) {
            Log.w("Joiner", "m4a", e); false
        } finally {
            try { mx?.release() } catch (e: Exception) {}
        }
    }

    /** 16 kHz mono PCM -> AAC. Output format lautata hai. */
    private fun encode(pcm: ShortArray, out: ArrayList<Aac>): MediaFormat? {
        val rate = AudioHub.RATE
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 48_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var outFmt: MediaFormat? = null
        try {
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var pos = 0
            var inDone = false
            var outDone = false
            val step = 1024
            while (!outDone) {
                if (!inDone) {
                    val ii = codec.dequeueInputBuffer(10_000)
                    if (ii >= 0) {
                        val ib = codec.getInputBuffer(ii)!!
                        ib.clear()
                        if (pos >= pcm.size) {
                            codec.queueInputBuffer(ii, 0, 0, pos * 1_000_000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            val n = minOf(step, pcm.size - pos, ib.capacity() / 2)
                            val sb = ib.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            sb.put(pcm, pos, n)
                            codec.queueInputBuffer(ii, 0, n * 2, pos * 1_000_000L / rate, 0)
                            pos += n
                        }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outFmt = codec.outputFormat
                    oi >= 0 -> {
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                            val ob = codec.getOutputBuffer(oi)!!
                            ob.position(info.offset); ob.limit(info.offset + info.size)
                            val d = ByteArray(info.size); ob.get(d)
                            out.add(Aac(d, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()))
                        }
                        codec.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                    }
                }
            }
        } finally {
            try { codec.stop() } catch (e: Exception) {}
            try { codec.release() } catch (e: Exception) {}
        }
        return outFmt
    }
}
