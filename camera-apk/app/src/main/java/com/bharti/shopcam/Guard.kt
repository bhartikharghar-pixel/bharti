package com.bharti.shopcam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.util.Calendar
import kotlin.math.abs

/**
 * Dukaan ka pehredaar:
 *  - Subah: band ke baad pehli halchal = "dukaan khuli" (samay ke saath, late ho to bataye)
 *  - Raat:  band hone ke baad 5 minute sab shaant rahe to pehra chalu;
 *           phir koi bhi halchal / roshni / tez awaaz = ALARM
 *
 * Andhere me AI aadmi nahi pehchaan paati, isliye tasveer ka badlav (halchal, torch, light)
 * aur awaaz bhi dekhte hain.
 */
class Guard(private val c: Context, private val onEvent: (kind: String, text: String) -> Unit) {

    companion object {
        const val QUIET_MIN = 5          // band ke baad itne minute shaanti, phir pehra
        const val LATE_MIN = 15          // khulne ke samay se itne minute baad = late
        @Volatile var state = ""         // screen par dikhane ke liye
    }

    private var prev: IntArray? = null
    private var prevBright = -1
    private var hits = 0
    private var armed = false
    private var quietSince = 0L
    private var lastAlarm = 0L
    private var wasNight = false

    init {
        // camera din me chalu hua to maan lo dukaan khul chuki hai (galat "khuli" message na jaye)
        val now = Calendar.getInstance()
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        if (m >= Prefs.openHour(c) * 60 && m < Prefs.closeHour(c) * 60) Prefs.setOpened(c, Stats.today(), "")
    }

    /** Abhi raat ka pehra hai? (band ke samay se subah khulne se 1 ghanta pehle tak) */
    fun nightNow(): Boolean {
        if (!Prefs.guardOn(c)) return false
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val from = Prefs.closeHour(c)
        val to = (Prefs.openHour(c) + 23) % 24          // khulne se 1 ghanta pehle
        return if (from <= to) h in from until to else (h >= from || h < to)
    }

    /** Subah khulne ka intezaar? */
    private fun morningNow(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val from = (Prefs.openHour(c) + 23) % 24
        return !nightNow() && h >= from && h < Prefs.closeHour(c)
    }

    /** Is waqt tasveer jaldi jaldi chahiye? (raat ko aadha second) */
    fun fast(): Boolean = nightNow() || (morningNow() && !Prefs.openedToday(c))

    /**
     * Har nayi tasveer par. people = AI ne kitne aadmi dekhe (-1 = AI ne is baar nahi dekha)
     */
    fun step(bmp: Bitmap, people: Int) {
        val now = System.currentTimeMillis()
        val moved = motion(bmp)
        val loud = AudioHub.running && AudioHub.level >= 70
        val active = moved || people > 0 || loud
        // ek akeli jhilmil par nahi - lagataar 2 baar (ya aadmi dikhe) tab
        hits = if (active) hits + 1 else 0
        val sure = people > 0 || hits >= 2
        val why = when {
            people > 0 -> "aadmi dikha"
            moved && lightJump -> "roshni badli"
            moved -> "halchal"
            else -> "tez awaaz"
        }

        if (nightNow()) {
            if (!wasNight) { wasNight = true; armed = false; quietSince = now }
            if (!armed) {
                if (active) quietSince = now
                val left = QUIET_MIN - ((now - quietSince) / 60000).toInt()
                state = "🌙 Pehra $left min me (shaanti ka intezaar)"
                if (now - quietSince >= QUIET_MIN * 60_000L) {
                    armed = true
                    onEvent("arm", "🛡 Pehra chalu — " + hhmm())
                }
            } else {
                state = "🛡 Pehra chalu"
                if (sure && now - lastAlarm > 60_000) {
                    lastAlarm = now
                    onEvent("alarm", "🚨 RAAT ME HALCHAL — $why  " + hhmm())
                }
            }
            return
        }
        if (wasNight) { wasNight = false; armed = false; state = "" }

        if (morningNow() && !Prefs.openedToday(c)) {
            state = "🔒 Khulne ka intezaar"
            if (sure) {
                val cal = Calendar.getInstance()
                val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                val late = m - (Prefs.openHour(c) * 60 + LATE_MIN)
                Prefs.setOpened(c, Stats.today(), hhmm())
                if (late > 0) onEvent("late", "⏰ Dukaan LATE khuli — " + hhmm() + "  ($late min late)")
                else onEvent("open", "🔓 Dukaan khuli — " + hhmm())
            }
        } else state = ""
    }

    private var lightJump = false

    /** Pichli tasveer se kitna badla? chhoti 32x24 tasveer par, taaki phone par bojh na ho */
    private fun motion(bmp: Bitmap): Boolean {
        val s = try { Bitmap.createScaledBitmap(bmp, 32, 24, true) } catch (e: Exception) { return false }
        val px = IntArray(32 * 24)
        s.getPixels(px, 0, 32, 0, 0, 32, 24)
        if (s !== bmp) s.recycle()
        var sum = 0
        for (i in px.indices) {
            val p = px[i]
            val y = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
            px[i] = y; sum += y
        }
        val bright = sum / px.size
        val old = prev
        prev = px
        val ob = prevBright
        prevBright = bright
        if (old == null || ob < 0) return false
        var changed = 0
        for (i in px.indices) if (abs(px[i] - old[i]) > 30) changed++
        lightJump = abs(bright - ob) > 25
        return lightJump || changed > px.size * 6 / 100
    }

    private fun hhmm(): String =
        java.text.SimpleDateFormat("hh:mm a", java.util.Locale.US).format(java.util.Date())
}
