package com.bharti.shopcam

import android.graphics.RectF

/**
 * Saada tracker: do frame ke dabbo ko milata hai, taaki pata chale ki
 * ye wahi aadmi hai jo pehle tha - isse "kitni der ruka" nikalta hai.
 * Camera ek jagah tika ho to theek kaam karta hai.
 */
class Tracker(private val gapMs: Long = 12_000) {   // 12 s tak chhup jaye to bhi wahi aadmi

    data class P(
        val id: Int,
        var box: RectF,
        val since: Long,
        var lastSeen: Long,
        var inZoneMs: Long = 0,        // counter ke andar (staff)
        var outZoneMs: Long = 0,       // counter ke bahar (customer)
        var wasInZone: Boolean = false
    )

    private val list = ArrayList<P>()
    private var nextId = 1
    var totalToday = 0; private set

    fun reset() { list.clear(); totalToday = 0 }

    private fun iou(a: RectF, b: RectF): Float {
        val l = maxOf(a.left, b.left); val t = maxOf(a.top, b.top)
        val r = minOf(a.right, b.right); val bo = minOf(a.bottom, b.bottom)
        if (r <= l || bo <= t) return 0f
        val inter = (r - l) * (bo - t)
        val ua = (a.right - a.left) * (a.bottom - a.top)
        val ub = (b.right - b.left) * (b.bottom - b.top)
        return inter / (ua + ub - inter)
    }

    /** Naye frame ke dabbe do; jo log abhi dikh rahe hain wo wapas milte hain */
    fun update(boxes: List<RectF>, zone: RectF?, now: Long, dtMs: Long): List<P> {
        val used = HashSet<Int>()
        for (b in boxes) {
            var best: P? = null; var bestV = 0.25f
            for (p in list) {
                if (p.id in used) continue
                val v = iou(p.box, b)
                if (v > bestV) { bestV = v; best = p }
            }
            if (best != null) {
                best.box = b; best.lastSeen = now; used.add(best.id)
            } else {
                list.add(P(nextId++, b, now, now)); totalToday++
                used.add(nextId - 1)
            }
        }
        // zone me kitni der
        if (zone != null) {
            for (p in list) {
                if (p.lastSeen != now) continue
                val cx = (p.box.left + p.box.right) / 2
                val cy = p.box.bottom          // pair ke paas ka point
                val inZ = zone.contains(cx, cy)
                if (inZ) p.inZoneMs += dtMs else p.outZoneMs += dtMs
                p.wasInZone = inZ
            }
        }
        // jo kaafi der se nahi dikhe, unhe hata do
        list.removeAll { now - it.lastSeen > gapMs }
        return list.filter { it.lastSeen == now }
    }

    fun present(now: Long) = list.count { now - it.lastSeen <= gapMs }
    fun all(): List<P> = list.toList()
}
