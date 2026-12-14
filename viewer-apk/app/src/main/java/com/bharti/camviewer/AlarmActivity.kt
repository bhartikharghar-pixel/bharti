package com.bharti.camviewer

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

/** Poori laal screen: kya hua, us pal ki photo, "Band karo" aur "Live dekho" */
class AlarmActivity : AppCompatActivity() {

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.statusBarColor = Ui.RED
        build()
    }

    private fun build() {
        val dp = { v: Int -> Ui.dp(this, v) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#B71C1C"))
            setPadding(dp(20), dp(36), dp(20), dp(24))
        }
        col.addView(Ui.text(this, "🚨", 64f).apply { gravity = Gravity.CENTER })
        col.addView(Ui.text(this, "Dukaan me halchal!", 28f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        col.addView(Ui.text(this, WatchService.lastText, 17f, Color.WHITE).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(16))
        })
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; adjustViewBounds = true }
        try {
            val s = WatchService.lastPic
            if (s.isNotEmpty()) {
                val bytes = Base64.decode(s, Base64.DEFAULT)
                img.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
            } else img.visibility = View.GONE
        } catch (e: Exception) { img.visibility = View.GONE }
        col.addView(img, Ui.lp(-1, 0, 1f))
        col.addView(View(this), Ui.lp(1, dp(16)))
        col.addView(Ui.pill(this, "🔕  BAND KARO", Color.WHITE, Color.parseColor("#B71C1C")) {
            WatchService.stopAlarm(); finish()
        }.apply { textSize = 22f; setPadding(dp(20), dp(16), dp(20), dp(16)) }, Ui.lp(-1, -2))
        col.addView(View(this), Ui.lp(1, dp(12)))
        col.addView(Ui.pill(this, "📹  Live dekho", Color.parseColor("#55000000")) {
            WatchService.stopAlarm()
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }.apply { textSize = 18f; setPadding(dp(20), dp(12), dp(20), dp(12)) }, Ui.lp(-1, -2))
        col.addView(Ui.text(this, "Ghar par ho to Live tabhi chalega jab dono phone ek WiFi par hon. " +
                "Bahar se Telegram par photo aur clip ka message dekho.", 13f, Color.parseColor("#FFD7D7")).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0)
        })
        setContentView(col)
    }
}
