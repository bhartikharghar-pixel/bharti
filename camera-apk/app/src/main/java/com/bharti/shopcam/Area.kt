package com.bharti.shopcam

import android.graphics.RectF

/** Ek ya zyada dabbe (jaise L-shape counter = 2 dabbe). Koi bhi dabba ho - andar maana jayega. */
class Area(val rects: List<RectF>) {
    fun contains(x: Float, y: Float): Boolean = rects.any { it.contains(x, y) }
}
