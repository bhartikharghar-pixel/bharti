package com.bharti.camviewer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * Live picture ke upar: counter (peele) aur galla (laal) ke dabbe - kai dabbe ho sakte hain
 * (jaise L-shape counter = 2 dabbe). Sab 0..1 me (tasveer ke hisaab se, screen ke nahi).
 *   mode "zone" / "galla" -> ungli kheench kar naya dabba
 *   mode "delete"         -> kisi dabbe par tap = use hatao
 */
class ZoneView(c: Context, private val imgRect: () -> RectF?) : View(c) {

    val counter = ArrayList<RectF>()
    val galla = ArrayList<RectF>()
    var drawing = ""
    /** (kaunsa: "zone"/"galla") - list badal gayi, camera ko bhejo */
    var onChanged: ((String) -> Unit)? = null
    private var cur: RectF? = null
    private var sx = 0f; private var sy = 0f

    private val pC = Paint().apply { color = Color.parseColor("#f9a825"); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val pCf = Paint().apply { color = Color.parseColor("#33f9a825") }
    private val pG = Paint().apply { color = Color.parseColor("#e53935"); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val pGf = Paint().apply { color = Color.parseColor("#33e53935") }
    private val pT = Paint().apply { color = Color.WHITE; textSize = 34f; isFakeBoldText = true; setShadowLayer(4f, 0f, 0f, Color.BLACK) }
    private val pBg = Paint().apply { color = Color.parseColor("#AA000000") }
    private val pX = Paint().apply { color = Color.WHITE; textSize = 44f; isFakeBoldText = true; setShadowLayer(5f, 0f, 0f, Color.BLACK) }

    fun start(what: String) { drawing = what; cur = null; invalidate() }
    fun cancel() { drawing = ""; cur = null; invalidate() }

    private fun screen(ir: RectF, r: RectF) = RectF(ir.left + r.left * ir.width(), ir.top + r.top * ir.height(),
        ir.left + r.right * ir.width(), ir.top + r.bottom * ir.height())

    override fun onDraw(cv: Canvas) {
        val ir = imgRect() ?: return
        val del = drawing == "delete"
        fun boxes(list: List<RectF>, extra: RectF?, s: Paint, f: Paint, name: String) {
            val all = if (extra != null) list + extra else list
            for ((i, r) in all.withIndex()) {
                val x = screen(ir, r)
                cv.drawRect(x, f); cv.drawRect(x, s)
                cv.drawText(if (all.size > 1) "$name ${i + 1}" else name, x.left + 8, x.top + 38, pT)
                if (del && i < list.size) cv.drawText("✕", x.right - 44, x.top + 46, pX)
            }
        }
        boxes(counter, if (drawing == "zone") cur else null, pC, pCf, "counter")
        boxes(galla, if (drawing == "galla") cur else null, pG, pGf, "galla")
        if (drawing.isNotEmpty()) {
            val t = when (drawing) {
                "galla" -> "Galle ke upar ungli kheencho"
                "zone" -> "Staff ki jagah (counter ke andar) ungli kheencho"
                else -> "Jo dabba hatana hai us par tap karo"
            }
            cv.drawRect(0f, 0f, width.toFloat(), 70f, pBg)
            cv.drawText(t, 20f, 48f, pT)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (drawing.isEmpty()) return false
        val ir = imgRect() ?: return true
        val x = ((e.x - ir.left) / ir.width()).coerceIn(0f, 1f)
        val y = ((e.y - ir.top) / ir.height()).coerceIn(0f, 1f)
        if (drawing == "delete") {
            if (e.actionMasked == MotionEvent.ACTION_UP) {
                // chhota dabba pehle (galla aksar counter ke andar hota hai)
                val g = galla.indexOfFirst { it.contains(x, y) }
                if (g >= 0) { galla.removeAt(g); drawing = ""; onChanged?.invoke("galla") }
                else {
                    val c = counter.indexOfFirst { it.contains(x, y) }
                    if (c >= 0) { counter.removeAt(c); drawing = ""; onChanged?.invoke("zone") }
                }
                invalidate()
            }
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { sx = x; sy = y; cur = RectF(x, y, x, y) }
            MotionEvent.ACTION_MOVE -> cur = RectF(minOf(sx, x), minOf(sy, y), maxOf(sx, x), maxOf(sy, y))
            MotionEvent.ACTION_UP -> {
                val r = cur
                if (r != null && r.width() > 0.03f && r.height() > 0.03f) {
                    val w = drawing
                    if (w == "galla") galla.add(r) else counter.add(r)
                    drawing = ""; cur = null
                    onChanged?.invoke(w)
                }
            }
            MotionEvent.ACTION_CANCEL -> cur = null
        }
        invalidate()
        return true
    }

    fun str(l: List<RectF>): String = l.joinToString(";") {
        String.format(java.util.Locale.US, "%.4f,%.4f,%.4f,%.4f", it.left, it.top, it.right, it.bottom)
    }
}
