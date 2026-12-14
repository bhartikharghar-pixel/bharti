package com.bharti.camviewer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * Live picture ke upar: counter (peela) aur galla (laal) ke dabbe.
 * Dabba banane ke waqt ungli se kheencho. Sab 0..1 me (tasveer ke hisaab se, screen ke nahi).
 */
class ZoneView(c: Context, private val imgRect: () -> RectF?) : View(c) {

    var counter: RectF? = null
    var galla: RectF? = null
    var drawing = ""                 // "" / "zone" / "galla"
    var onDone: ((String, RectF) -> Unit)? = null
    private var cur: RectF? = null
    private var sx = 0f; private var sy = 0f

    private val pC = Paint().apply { color = Color.parseColor("#f9a825"); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val pCf = Paint().apply { color = Color.parseColor("#33f9a825") }
    private val pG = Paint().apply { color = Color.parseColor("#e53935"); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val pGf = Paint().apply { color = Color.parseColor("#33e53935") }
    private val pT = Paint().apply { color = Color.WHITE; textSize = 34f; isFakeBoldText = true; setShadowLayer(4f, 0f, 0f, Color.BLACK) }
    private val pBg = Paint().apply { color = Color.parseColor("#AA000000") }

    fun start(what: String) { drawing = what; cur = null; invalidate() }
    fun cancel() { drawing = ""; cur = null; invalidate() }

    override fun onDraw(cv: Canvas) {
        val ir = imgRect() ?: return
        fun box(r: RectF?, s: Paint, f: Paint, name: String) {
            if (r == null) return
            val x = RectF(ir.left + r.left * ir.width(), ir.top + r.top * ir.height(),
                ir.left + r.right * ir.width(), ir.top + r.bottom * ir.height())
            cv.drawRect(x, f); cv.drawRect(x, s)
            cv.drawText(name, x.left + 8, x.top + 38, pT)
        }
        box(if (drawing == "zone" && cur != null) cur else counter, pC, pCf, "counter")
        box(if (drawing == "galla" && cur != null) cur else galla, pG, pGf, "galla")
        if (drawing.isNotEmpty()) {
            val t = if (drawing == "galla") "Galle ke upar ungli kheencho" else "Counter ke upar ungli kheencho"
            cv.drawRect(0f, 0f, width.toFloat(), 70f, pBg)
            cv.drawText(t, 20f, 48f, pT)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (drawing.isEmpty()) return false
        val ir = imgRect() ?: return true
        val x = ((e.x - ir.left) / ir.width()).coerceIn(0f, 1f)
        val y = ((e.y - ir.top) / ir.height()).coerceIn(0f, 1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { sx = x; sy = y; cur = RectF(x, y, x, y) }
            MotionEvent.ACTION_MOVE -> cur = RectF(minOf(sx, x), minOf(sy, y), maxOf(sx, x), maxOf(sy, y))
            MotionEvent.ACTION_UP -> {
                val r = cur
                if (r != null && r.width() > 0.03f && r.height() > 0.03f) {
                    val w = drawing
                    if (w == "galla") galla = r else counter = r
                    drawing = ""; cur = null
                    onDone?.invoke(w, r)
                }
            }
            MotionEvent.ACTION_CANCEL -> cur = null
        }
        invalidate()
        return true
    }
}
