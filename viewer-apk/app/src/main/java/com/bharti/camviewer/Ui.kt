package com.bharti.camviewer

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Rang aur chhote helper - poora UI code se banta hai, XML nahi */
object Ui {
    val MAROON = Color.parseColor("#7A1F2B")
    val MAROON_DARK = Color.parseColor("#5C1420")
    val GOLD = Color.parseColor("#E8C47A")
    val BG = Color.parseColor("#F6F1EE")
    val CARD = Color.WHITE
    val TEXT = Color.parseColor("#222222")
    val MUTED = Color.parseColor("#7A6E6A")
    val GREEN = Color.parseColor("#2E9E4F")
    val RED = Color.parseColor("#D93636")

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun round(color: Int, radiusPx: Float, stroke: Int = 0, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = radiusPx
            if (stroke > 0) setStroke(stroke, strokeColor)
        }

    fun text(c: Context, s: String, sp: Float = 15f, color: Int = TEXT, bold: Boolean = false): TextView =
        TextView(c).apply {
            text = s; textSize = sp; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    /** Gol kinare wala button */
    fun pill(c: Context, s: String, bg: Int, fg: Int = Color.WHITE, onClick: (View) -> Unit): TextView =
        text(c, s, 14f, fg, true).apply {
            gravity = Gravity.CENTER
            val p = dp(c, 10)
            setPadding(p + dp(c, 4), p - dp(c, 2), p + dp(c, 4), p - dp(c, 2))
            background = round(bg, dp(c, 20).toFloat())
            isClickable = true
            setOnClickListener(onClick)
        }

    fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
}
