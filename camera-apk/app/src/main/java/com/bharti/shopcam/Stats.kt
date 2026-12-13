package com.bharti.shopcam

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Din ka hisaab - phone me hi, ek chhoti json file me. */
object Stats {
    private fun f(c: Context, day: String) = File(dir(c), "day_$day.json")
    private fun dir(c: Context) = File(c.filesDir, "stats").apply { mkdirs() }
    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun load(c: Context, day: String): JSONObject = try {
        val x = f(c, day); if (x.exists()) JSONObject(x.readText()) else JSONObject()
    } catch (e: Exception) { JSONObject() }

    private fun save(c: Context, day: String, j: JSONObject) {
        try { f(c, day).writeText(j.toString()) } catch (e: Exception) {}
    }

    /** Har ghante ke log (sabse zyada ek saath kitne dikhe) */
    fun noteHour(c: Context, people: Int) {
        val day = today()
        val j = load(c, day)
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY).toString()
        val hrs = j.optJSONObject("hours") ?: JSONObject()
        if (people > hrs.optInt(h, 0)) hrs.put(h, people)
        j.put("hours", hrs)
        save(c, day, j)
    }

    fun addVisitor(c: Context, dwellSec: Int, inZoneSec: Int) {
        val day = today(); val j = load(c, day)
        j.put("visitors", j.optInt("visitors") + 1)
        j.put("dwellSum", j.optInt("dwellSum") + dwellSec)
        if (dwellSec > j.optInt("maxDwell")) j.put("maxDwell", dwellSec)
        j.put("zoneSum", j.optInt("zoneSum") + inZoneSec)
        save(c, day, j)
    }

    /** Dukaan kitni der khaali rahi (second) */
    fun addEmpty(c: Context, sec: Int) {
        val day = today(); val j = load(c, day)
        j.put("emptySec", j.optInt("emptySec") + sec)
        save(c, day, j)
    }

    fun addAlert(c: Context, kind: String) {
        val day = today(); val j = load(c, day)
        val a = j.optJSONArray("alerts") ?: JSONArray()
        a.put(JSONObject().put("at", System.currentTimeMillis()).put("kind", kind))
        j.put("alerts", a); save(c, day, j)
    }

    fun get(c: Context, day: String = today()): JSONObject = load(c, day)

    fun days(c: Context): List<String> =
        (dir(c).listFiles { x -> x.name.startsWith("day_") } ?: emptyArray())
            .map { it.name.removePrefix("day_").removeSuffix(".json") }
            .sortedDescending()

    /** Padhne layak hisaab */
    fun summary(c: Context, day: String = today()): String {
        val j = get(c, day)
        val v = j.optInt("visitors")
        if (v == 0 && j.optInt("emptySec") == 0) return "Aaj ka koi hisaab nahi."
        val hrs = j.optJSONObject("hours") ?: JSONObject()
        var bestH = -1; var bestV = 0
        for (k in hrs.keys()) { val x = hrs.optInt(k); if (x > bestV) { bestV = x; bestH = k.toInt() } }
        val avg = if (v > 0) j.optInt("dwellSum") / v else 0
        val sb = StringBuilder()
        sb.append("Log aaye (andaza): ").append(v).append("\n")
        if (bestH >= 0) sb.append("Sabse bheed: ").append(bestH).append(" baje — ").append(bestV).append(" log\n")
        sb.append("Aurat rukne ka samay: ").append(avg / 60).append(" min ").append(avg % 60).append(" sec\n")
        sb.append("Sabse zyada der: ").append(j.optInt("maxDwell") / 60).append(" min\n")
        sb.append("Counter ke paas kul: ").append(j.optInt("zoneSum") / 60).append(" min\n")
        sb.append("Dukaan khaali rahi: ").append(j.optInt("emptySec") / 60).append(" min\n")
        val al = j.optJSONArray("alerts")
        if (al != null && al.length() > 0) sb.append("Alert: ").append(al.length())
        return sb.toString()
    }

    /** 60 din se purana hisaab hata do */
    fun cleanup(c: Context) {
        val keep = Prefs.keepDays(c).coerceAtLeast(60)
        val cut = System.currentTimeMillis() - keep * 24L * 3600_000L
        dir(c).listFiles()?.forEach { if (it.lastModified() < cut) it.delete() }
    }
}
