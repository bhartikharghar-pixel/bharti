package com.bharti.jewellers

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Kaam & Yaad - roz 2 baar (subah 11 baje, shaam 5 baje) phone notification.
 * Web app jab bhi khulta hai, baaki kaam ki list (naam, kaam, tarikh) yahan save kar deta hai.
 * Notification ke waqt usi din ki tarikh se ginti hoti hai: aaj ke + late kaam. Kuch na ho to notification nahi.
 */
object KaamReminder {
    private const val PREFS = "kaam_reminder"
    private const val KEY_ITEMS = "items"
    const val CHANNEL = "kaam_yaad"
    const val EXTRA_SLOT = "slot"
    val SLOTS = intArrayOf(11, 17) // 11 baje, 5 baje (shaam)

    fun save(ctx: Context, json: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, json).apply()
    }

    fun scheduleAll(ctx: Context) {
        for (h in SLOTS) schedule(ctx, h)
    }

    private fun pending(ctx: Context, hour: Int): PendingIntent {
        val i = Intent(ctx, KaamAlarmReceiver::class.java).putExtra(EXTRA_SLOT, hour).setAction("com.bharti.jewellers.KAAM_$hour")
        return PendingIntent.getBroadcast(ctx, 7000 + hour, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(ctx: Context, hour: Int) {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 30_000) add(Calendar.DAY_OF_YEAR, 1)
        }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // 10 minute ki khidki: exact alarm ki alag permission nahi chahiye, phone sota ho tab bhi bajega
        am.setWindow(AlarmManager.RTC_WAKEUP, c.timeInMillis, 10 * 60 * 1000L, pending(ctx, hour))
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Kaam & Yaad", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Roz subah 11 aur shaam 5 baje aaj ke aur late kaam"
                })
            }
        }
    }

    fun notifyNow(ctx: Context) {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, null) ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
        val late = mutableListOf<String>()
        val aaj = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val d = o.optString("d")
                if (d.isBlank() || d > today) continue
                val line = "${o.optString("n")}: ${o.optString("t")}"
                if (d < today) late.add("⏰ $line") else aaj.add("📌 $line")
            }
        } catch (_: Exception) { return }
        val total = late.size + aaj.size
        if (total == 0) return

        ensureChannel(ctx)
        val open = Intent(ctx, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_URL, MainActivity.KAAM_URL)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(ctx, 7100, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = "📋 Aaj ${aaj.size} kaam" + if (late.isNotEmpty()) ", ${late.size} late" else ""
        val lines = (late + aaj)
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        lines.take(6).forEach { style.addLine(it) }
        if (lines.size > 6) style.setSummaryText("+${lines.size - 6} aur")
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_kaam)
            .setColor(0xFF6C1122.toInt())
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(style)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(7200, n) } catch (_: SecurityException) { }
    }
}

class KaamAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                KaamReminder.scheduleAll(ctx)
            else -> {
                val slot = intent.getIntExtra(KaamReminder.EXTRA_SLOT, -1)
                KaamReminder.notifyNow(ctx)
                if (slot >= 0) KaamReminder.schedule(ctx, slot) // agle din ke liye
            }
        }
    }
}
