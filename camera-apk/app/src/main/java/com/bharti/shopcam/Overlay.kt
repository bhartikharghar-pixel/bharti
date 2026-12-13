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
    var zone: RectF? = null                   // 0..1 me
    var drawMode = false
    var onZone: ((RectF?) -> Unit)? = null

    private var sx = 0f; private var sy = 0f
    private var cur: RectF? = null

    private val pStaff = Paint().apply { color = Color.parseColor("#1b5e20"); style = Paint.Style.STROKE; strokeWidth = 6f }
    private val pCust = Paint().apply { color = Color.parseColor("#1565c0"); style = Paint.Style.STROKE; strokeWidth = 6f }
    private val pZone = Paint().apply { color = Color.parseColor("#f9a825"); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val pFill = Paint().apply { color = Color.parseColor("#33f9a825"); style = Paint.Style.FILL }
    private val pTxt = Paint().apply { color = Color.WHITE; textSize = 34f; isFakeBoldText = true }
    private val pTxtBg = Paint().apply { color = Color.parseColor("#99000000") }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val z = cur ?: zone
        if (z != null) {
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
        if (drawMode && cur == null) {
            val t = "Ungli kheench kar counter ka ilaaka banao"
            cv.drawRect(0f, h - 60, pTxt.measureText(t) + 24, h, pTxtBg)
            cv.drawText(t, 12f, h - 20, pTxt)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!drawMode) return false
        val w = width.toFloat(); val h = height.toFloat()
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { sx = e.x / w; sy = e.y / h; cur = RectF(sx, sy, sx, sy) }
            MotionEvent.ACTION_MOVE -> {
                cur = RectF(minOf(sx, e.x / w), minOf(sy, e.y / h), maxOf(sx, e.x / w), maxOf(sy, e.y / h))
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val r = cur
                cur = null
                if (r != null && (r.width() > 0.05f && r.height() > 0.05f)) { zone = r; onZone?.invoke(r) }
                invalidate()
            }
        }
        return true
    }
}
