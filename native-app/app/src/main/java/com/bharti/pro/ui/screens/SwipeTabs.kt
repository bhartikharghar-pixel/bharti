package com.bharti.pro.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Neeche ki patti ke pages me ungli se khiska kar jaana (v90).
 * Kram: Home → Naya Bill → Sales History → Order → Girvi.
 * Jo cheez khud side me khiskti hai (chips ki line, list) uska swipe pehle usi ka rehta hai.
 */
object SwipeTabs {
    val order: List<String> get() = BarPrefs.swipeOrder() // v99: chuni hui patti ke kram se

    /** Naya Bill me maal / purana sona / payment bhara ho to swipe se page nahi badlega */
    @Volatile var block = false

    fun target(route: String?, dir: Int): String? {
        val i = order.indexOf(route)
        if (i < 0) return null
        return order.getOrNull(i + dir)
    }
}

/** dir = +1 (aage, ungli daayein se baayein) ya -1 (peeche) */
fun Modifier.swipeTabs(enabled: Boolean, route: String?, onSwipe: (Int) -> Unit): Modifier =
    if (!enabled) this else this.then(Modifier.pointerInput(route) {
        val need = 90.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            var dx = 0f
            var dy = 0f
            var dead = false
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Final)
                if (ev.changes.size > 1) dead = true
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                val d = ch.positionChangeIgnoreConsumed()
                dx += d.x; dy += d.y
                // koi andar ki cheez (chips ki line, slider, list) ne khiskana le liya
                if (ch.isConsumed && (abs(d.x) > 0f || abs(d.y) > 0f)) dead = true
                if (!ch.pressed) break
            }
            if (!dead && abs(dx) > need && abs(dx) > abs(dy) * 1.6f) onSwipe(if (dx < 0) 1 else -1)
        }
    })
