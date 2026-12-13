package com.bharti.shopcam

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Mic ka EK hi malik. Pehle video recording aur Google ka shabd-sunne wala
 * dono mic ke liye ladte the - dono adhure rehte the. Ab sirf ye sunta hai:
 *  - aakhri 2 minute ki awaaz yaad rakhta hai (clip me lagane ke liye)
 *  - wahi awaaz shabd pakadne wale (Vosk) ko bhi deta hai
 *
 * Har sample ka samay System.nanoTime() ke hisaab se pata hai, taaki
 * clip me awaaz video se mel khaye.
 */
object AudioHub {

    const val RATE = 16000
    private const val RING_SEC = 120
    private const val CHUNK = RATE / 10                 // 100 ms

    private val ring = ShortArray(RATE * RING_SEC)
    private val lock = Any()
    private var written = 0L                            // ab tak kitne sample aaye
    private var baseNs = 0L                             // sample 0 ka samay (nanoTime)

    @Volatile var running = false; private set
    @Volatile var level = 0                             // 0..100 abhi kitni tez awaaz
    @Volatile var err = ""
    @Volatile var source = ""

    private var thread: Thread? = null
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(ShortArray, Int) -> Unit>()

    fun listen(f: (ShortArray, Int) -> Unit) { listeners.add(f) }
    fun unlisten(f: (ShortArray, Int) -> Unit) { listeners.remove(f) }

    fun allowed(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun start(c: Context) {
        if (running) return
        if (!allowed(c)) { err = "mic ki permission nahi di"; return }
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufBytes = maxOf(min, CHUNK * 2) * 4

        // camera ki taraf wala mic (CAMCORDER) pehle, na chale to aam mic
        var ar: AudioRecord? = null
        for ((src, name) in listOf(MediaRecorder.AudioSource.CAMCORDER to "camera mic",
                                   MediaRecorder.AudioSource.MIC to "mic")) {
            try {
                @Suppress("MissingPermission")
                val a = AudioRecord(src, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufBytes)
                if (a.state == AudioRecord.STATE_INITIALIZED) { ar = a; source = name; break }
                a.release()
            } catch (e: Exception) { Log.w("AudioHub", "src $name", e) }
        }
        if (ar == null) { err = "mic khul nahi raha"; return }

        synchronized(lock) { written = 0L; baseNs = 0L }
        running = true; err = ""
        val rec = ar
        thread = Thread({ loop(rec) }, "AudioHub").apply { priority = Thread.MAX_PRIORITY; start() }
    }

    @Synchronized
    fun stop() {
        running = false
        try { thread?.join(1500) } catch (e: Exception) {}
        thread = null
        level = 0
    }

    private fun loop(ar: AudioRecord) {
        val buf = ShortArray(CHUNK)
        val ts = AudioTimestamp()
        var lastAnchor = 0L
        try {
            ar.startRecording()
            while (running) {
                val n = ar.read(buf, 0, CHUNK)
                if (n <= 0) { if (n < 0) { err = "mic padhne me galti $n"; Thread.sleep(50) }; continue }
                val nowNs = System.nanoTime()
                synchronized(lock) {
                    // ghoomte dabbe me daalo
                    var pos = (written % ring.size).toInt()
                    var i = 0
                    while (i < n) {
                        val k = minOf(n - i, ring.size - pos)
                        System.arraycopy(buf, i, ring, pos, k)
                        i += k; pos = (pos + k) % ring.size
                    }
                    written += n
                    // samay ka hisaab: mic khud batata hai (sabse sahi), warna andaza
                    var anchored = false
                    if (nowNs - lastAnchor > 1_000_000_000L) {
                        try {
                            if (ar.getTimestamp(ts, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS &&
                                ts.framePosition > 0) {
                                baseNs = ts.nanoTime - ts.framePosition * 1_000_000_000L / RATE
                                anchored = true; lastAnchor = nowNs
                            }
                        } catch (e: Exception) {}
                    }
                    if (!anchored && baseNs == 0L) {
                        baseNs = nowNs - written * 1_000_000_000L / RATE
                    }
                }
                // kitni tez awaaz (UI ke liye)
                var peak = 0
                for (j in 0 until n) { val v = Math.abs(buf[j].toInt()); if (v > peak) peak = v }
                level = (peak * 100 / 32768)
                for (f in listeners) try { f(buf, n) } catch (e: Exception) {}
            }
        } catch (e: Exception) {
            err = "mic: " + (e.message ?: "")
            Log.e("AudioHub", "loop", e)
        } finally {
            try { ar.stop() } catch (e: Exception) {}
            try { ar.release() } catch (e: Exception) {}
            running = false
        }
    }

    /**
     * fromNs se toNs tak ki awaaz (nanoTime). Jo hissa nahi hai (bahut purana
     * ya abhi aaya nahi) wahan chup (0) bhar dete hain.
     */
    fun slice(fromNs: Long, toNs: Long): ShortArray? {
        if (toNs <= fromNs) return null
        synchronized(lock) {
            if (written == 0L || baseNs == 0L) return null
            val total = ((toNs - fromNs) * RATE / 1_000_000_000L).toInt()
            if (total <= 0) return null
            val out = ShortArray(total)
            val startIdx = (fromNs - baseNs) * RATE / 1_000_000_000L
            val oldest = maxOf(0L, written - ring.size)
            for (i in 0 until total) {
                val idx = startIdx + i
                if (idx < oldest || idx >= written) continue
                out[i] = ring[(idx % ring.size).toInt()]
            }
            return out
        }
    }
}
