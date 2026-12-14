package com.bharti.shopcam

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * Live camera ke upar: AI ke dabbe aur counter ka ilaaka.
 * Ungli kheench kar ilaaka banaya ja sakta hai.
 */
class Overlay(c: Context) : View(c) {

    var boxes: List<RectF> = emptyList()      // 0..1 me
    var zone: Area? = null                    // 0..1 me, kai dabbe
    var drawMode = false
    var onZone: ((RectF?) -> Unit)? = null
    var galla: List<RectF> = emptyList()      // paise ke draw, 0..1 me
    var target = "counter"                    // abhi kaunsa dabba ban raha hai
    var onGalla: ((RectF) -> Unit)? = null

    private var sx = 0f; private var sy = 0f
    private var cur: RectF? = null
    private var c1x = -1f; private var c1y = -1f      // pehla kona (tap wala tarika)

    private val pStaff = Paint().apply { color = Color.parseColor("#1b5e20"); style = Paint.Style.STROKE; strokeWidth = 6f }
    private val pCust = Paint().apply { color = Color.parseColor("#1565c0"); style = Paint.Style.STROKE; strokeWidth = 6f }
    private val pZone = Paint().apply { color = Color.parseColor("#f9a825"); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val pFill = Paint().apply { color = Color.parseColor("#33f9a825"); style = Paint.Style.FILL }
    private val pGalla = Paint().apply { color = Color.parseColor("#e53935"); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val pGallaF = Paint().apply { color = Color.parseColor("#33e53935"); style = Paint.Style.FILL }
    private val pTxt = Paint().apply { color = Color.WHITE; textSize = 34f; isFakeBoldText = true }
    private val pTxtBg = Paint().apply { color = Color.parseColor("#99000000") }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val gl = galla + (if (target == "galla" && cur != null) listOf(cur!!) else emptyList())
        for ((i, g) in gl.withIndex()) {
            val r = RectF(g.left * w, g.top * h, g.right * w, g.bottom * h)
            cv.drawRect(r, pGallaF); cv.drawRect(r, pGalla)
            cv.drawText(if (gl.size > 1) "galla " + (i + 1) else "galla", r.left + 8, r.top + 38, pTxt)
        }
        val zl = (zone?.rects ?: emptyList()) + (if (target != "galla" && cur != null) listOf(cur!!) else emptyList())
        for (z in zl) {
            val r = RectF(z.left * w, z.top * h, z.right * w, z.bottom * h)
            cv.drawRect(r, pFill); cv.drawRect(r, pZone)
            cv.drawText("counter", r.left + 8, r.top + 38, pTxt)
        }
        var staff = 0; var cust = 0
        for (b in boxes) {
            val r = RectF(b.left * w, b.top * h, b.right * w, b.bottom * h)
            val cx = (b.left + b.right) / 2; val cy = b.bottom
            val inZ = zone?.contains(cx, cy) == true
            if (inZ) staff++ else cust++
            cv.drawRect(r, if (inZ) pStaff else pCust)
        }
        val msg = if (zone == null) "Log: ${boxes.size}" else "Staff $staff  ·  Customer $cust"
        cv.drawRect(0f, 0f, pTxt.measureText(msg) + 24, 56f, pTxtBg)
        cv.drawText(msg, 12f, 40f, pTxt)
        if (drawMode && c1x >= 0f) {
            cv.drawCircle(c1x * w, c1y * h, 16f, pZone)
            cv.drawCircle(c1x * w, c1y * h, 5f, pFill)
        }
        if (drawMode && cur == null) {
            val t = if (c1x >= 0f) "Ab doosra kona (daaya-niche) dabao"
                    else "Ungli kheencho, ya counter ke do kone dabao"
            cv.drawRect(0f, h - 60, pTxt.measureText(t) + 24, h, pTxtBg)
            cv.drawText(t, 12f, h - 20, pTxt)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!drawMode) return false
        val w = width.toFloat(); val h = height.toFloat()
        if (w < 1f || h < 1f) return false
        val x = (e.x / w).coerceIn(0f, 1f)
        val y = (e.y / h).coerceIn(0f, 1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // page ko scroll karne se roko, warna ungli page kheench leta hai
                parent?.requestDisallowInterceptTouchEvent(true)
                sx = x; sy = y; cur = RectF(x, y, x, y)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                cur = RectF(minOf(sx, x), minOf(sy, y), maxOf(sx, x), maxOf(sy, y))
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val r = cur
                cur = null
                val minS = if (target == "galla") 0.04f else 0.08f
                if (r != null && r.width() > minS && r.height() > minS) {
                    // kheench kar bana
                    c1x = -1f; c1y = -1f
                    done(r)
                } else {
                    // chhota - matlab tap. do tap = do kone
                    if (c1x < 0f) { c1x = x; c1y = y }
                    else {
                        val z = RectF(minOf(c1x, x), minOf(c1y, y), maxOf(c1x, x), maxOf(c1y, y))
                        c1x = -1f; c1y = -1f
                        if (z.width() > minS && z.height() > minS) done(z)
                    }
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                cur = null; invalidate()
            }
        }
        return true
    }

    private fun done(r: RectF) {
        if (target == "galla") { galla = galla + r; onGalla?.invoke(r) }
        else { zone = Area((zone?.rects ?: emptyList()) + r); onZone?.invoke(r) }
        drawMode = false; target = "counter"
    }

    /** "Ilaaka banao" dabane par naya shuru; what = "counter" ya "galla" */
    fun startDraw(what: String = "counter") {
        target = what
        drawMode = true; cur = null; c1x = -1f; c1y = -1f; invalidate()
    }
}
