package com.bharti.shopcam

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Chhote tukdo ko ek chalne-layak mp4 me jodta hai.
 * Saare tukde ek hi camera setting se bane hain, isliye format ek jaisa hota hai.
 */
object Joiner {

    fun join(parts: List<File>, out: File): Boolean {
        val good = parts.filter { it.exists() && it.length() > 1024 }
        if (good.isEmpty()) return false
        if (good.size == 1) return good[0].copyTo(out, overwrite = true).exists()

        var muxer: MediaMuxer? = null
        try {
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var vTrack = -1
            var aTrack = -1
            var started = false
            var offsetUs = 0L
            val buf = ByteBuffer.allocate(2 * 1024 * 1024)

            for (part in good) {
                val ex = MediaExtractor()
                try {
                    ex.setDataSource(part.absolutePath)
                    var vIn = -1; var aIn = -1
                    for (i in 0 until ex.trackCount) {
                        val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("video/") && vIn < 0) vIn = i
                        if (mime.startsWith("audio/") && aIn < 0) aIn = i
                    }
                    if (vIn < 0) { ex.release(); continue }

                    if (!started) {
                        vTrack = muxer.addTrack(ex.getTrackFormat(vIn))
                        if (aIn >= 0) aTrack = muxer.addTrack(ex.getTrackFormat(aIn))
                        muxer.start(); started = true
                    }

                    var partMax = 0L
                    for (pair in listOf(vIn to vTrack, aIn to aTrack)) {
                        val (inIdx, outIdx) = pair
                        if (inIdx < 0 || outIdx < 0) continue
                        ex.selectTrack(inIdx)
                        val info = android.media.MediaCodec.BufferInfo()
                        while (true) {
                            buf.clear()
                            val sz = ex.readSampleData(buf, 0)
                            if (sz < 0) break
                            info.offset = 0
                            info.size = sz
                            info.presentationTimeUs = ex.sampleTime + offsetUs
                            info.flags = ex.sampleFlags
                            if (info.presentationTimeUs > partMax) partMax = info.presentationTimeUs
                            muxer.writeSampleData(outIdx, buf, info)
                            ex.advance()
                        }
                        ex.unselectTrack(inIdx)
                    }
                    // agla tukda isi ke baad chale
                    offsetUs = partMax + 33_333L
                } catch (e: Exception) {
                    // ek tukda kharab ho to baaki phir bhi jud jayein
                } finally {
                    try { ex.release() } catch (e: Exception) {}
                }
            }
            if (!started) return false
            return true
        } catch (e: Exception) {
            return false
        } finally {
            try { muxer?.stop() } catch (e: Exception) {}
            try { muxer?.release() } catch (e: Exception) {}
        }
    }
}
