package com.bharti.shopcam

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dukaan me jo baatein hoti hain, unki awaaz Telegram par.
 * Mic (AudioHub) ka har 100 ms ka tukda dekhte hain:
 *   awaaz aayi -> "baat shuru"; 4 second chup -> "baat khatam" -> wo hissa bhejo.
 * Khaamoshi nahi jaati, sirf bolne wala hissa (aage-peeche 1 second ke saath).
 * Sirf dukaan khuli ho tab (raat ko nahi).
 */
class Talk(private val c: Context, private val shopOpen: () -> Boolean) {

    companion object {
        const val SILENCE_MS = 4_000L
        const val MAX_MS = 60_000L
        const val MIN_SPEECH_MS = 2_000L
        @Volatile var msg = ""
        @Volatile var sent = 0
    }

    @Volatile private var startNs = 0L
    @Volatile private var lastLoudNs = 0L
    @Volatile private var loudMs = 0L
    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)

    private val listener: (ShortArray, Int) -> Unit = { buf, n -> onChunk(buf, n) }

    fun start() { AudioHub.listen(listener); msg = "sun raha hai" }
    fun stop() { AudioHub.unlisten(listener); msg = "" }

    private fun onChunk(buf: ShortArray, n: Int) {
        val now = System.nanoTime()
        if (!shopOpen()) { startNs = 0L; return }
        var peak = 0
        for (j in 0 until n) { val v = Math.abs(buf[j].toInt()); if (v > peak) peak = v }
        val lvl = peak * 100 / 32768
        val loud = lvl >= Prefs.talkThr(c)
        if (loud) {
            if (startNs == 0L) { startNs = now; loudMs = 0L }
            lastLoudNs = now
            loudMs += n * 1000L / AudioHub.RATE
        }
        if (startNs == 0L) return
        val quiet = (now - lastLoudNs) / 1_000_000L
        val long = (now - startNs) / 1_000_000L
        if (quiet >= SILENCE_MS || long >= MAX_MS) {
            val from = startNs - 1_000_000_000L
            val to = minOf(now, lastLoudNs + 1_000_000_000L)
            val spoke = loudMs
            startNs = if (long >= MAX_MS && quiet < SILENCE_MS) now else 0L   // lambi baat: agla hissa turant
            loudMs = 0L
            if (spoke >= MIN_SPEECH_MS / 4 && (to - from) / 1_000_000L >= MIN_SPEECH_MS) send(from, to)
        }
    }

    private fun send(fromNs: Long, toNs: Long) {
        if (!busy.compareAndSet(false, true)) return       // pichla abhi ja raha hai
        val wall = System.currentTimeMillis() - (System.nanoTime() - fromNs) / 1_000_000L
        Thread {
            try {
                // aakhri hissa mic se aa jaye
                Thread.sleep(300)
                val pcm = AudioHub.slice(fromNs, toNs) ?: return@Thread
                val dir = File(c.cacheDir, "talk").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val t = SimpleDateFormat("hh-mm-ss_a", Locale.US).format(Date(wall))
                val f = File(dir, "baat_$t.m4a")
                if (!Joiner.audioM4a(pcm, f)) { msg = "awaaz file nahi bani"; return@Thread }
                val sec = pcm.size / AudioHub.RATE
                val cap = "🗣 Baat — " + SimpleDateFormat("hh:mm a", Locale.US).format(Date(wall)) +
                        "  (" + sec + " sec)  ·  " + Prefs.camName(c)
                val ok = Tg.file(c, "sendAudio", "audio", f, "audio/mp4", cap,
                    mapOf("title" to "Baat " + SimpleDateFormat("hh:mm a", Locale.US).format(Date(wall)),
                          "performer" to Prefs.camName(c)))
                if (ok) { sent++; msg = "bheji: $sent" } else msg = "nahi gayi: " + Tg.lastErr
                f.delete()
            } catch (e: Exception) {
                msg = "galti: " + (e.message ?: "")
            } finally { busy.set(false) }
        }.start()
    }
}
