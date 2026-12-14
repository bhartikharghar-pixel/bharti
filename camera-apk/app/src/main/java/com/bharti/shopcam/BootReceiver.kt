package com.bharti.shopcam

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat

/**
 * Phone restart / app update ke baad camera apne aap chalu.
 * Kuch phone peeche se camera chalu nahi karne dete - tab ek notification:
 * use dabao, app khulegi aur camera chalu ho jayega.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!Prefs.sp(c).getBoolean("autoStart", false)) return
        try { CamService.start(c) } catch (e: Exception) {}
        val app = c.applicationContext
        val pr = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            try { if (!(CamService.running && CamService.status == "chalu")) ask(app) } finally { pr.finish() }
        }, 8_000)
    }

    companion object {
        fun ask(c: Context) {
            try {
                val nm = c.getSystemService(NotificationManager::class.java)
                if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("start") == null)
                    nm.createNotificationChannel(NotificationChannel("start", "Camera chalu karo", NotificationManager.IMPORTANCE_HIGH))
                val pi = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val n = NotificationCompat.Builder(c, "start")
                    .setSmallIcon(android.R.drawable.presence_video_busy)
                    .setContentTitle("📹 Dukaan Camera band hai")
                    .setContentText("Yahan dabao — camera chalu ho jayega")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(pi).setAutoCancel(true).build()
                nm.notify(77, n)
            } catch (e: Exception) {}
        }
    }
}
