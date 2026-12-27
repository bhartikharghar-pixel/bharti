package com.bharti.pro.data

/**
 * v170: Nayi Purchase form me hi "+ Item add karo" (Sale jaisa; website purchase-items.js hubahu). Purana "Kai line" page hata.
 * Vyapari / tareekh / bhav / paisa / chhoot / parchi ka fine aur total poori parchi par; item apna wazan, purity, making.
 */
data class PItem(
    val cat: String, val prod: String, val subCat: String, val purity: String, val touch: String, val mark: String, val pieces: Int,
    val gross: Double, val stone: Double, val pg: List<String>, val ps: List<String>, val wast: String, val wastPct: Boolean,
    val making: Double, val other: Double, val umk: Double = 0.0, val saved: String? = null,
)

object PurchaseItems {
    class In(val fine: Double, val making: Double, val other: Double)
    class Head(val unfixed: Boolean, val rate100: Double, val gstOn: Boolean, val gstPct: Double, val slipFine: Double, val slipAmt: Double, val disc: Double, val cash: Double, val bank: Double)
    class Row(val fine: Double, val gst: Double, val sys: Double, val bill: Double, val disc: Double, val cash: Double, val bank: Double)

    private fun r2(v: Double) = Math.round(v * 100) / 100.0
    private fun r3(v: Double) = Math.round(v * 1000) / 1000.0
    private fun r0(v: Double) = Math.round(v).toDouble()

    /** total ko hisse ke hisaab se baanto; bacha farak aakhri me, jod hamesha barabar */
    private fun split(total: Double, w: List<Double>, r: (Double) -> Double): List<Double> {
        val s = w.sum()
        if (s <= 0) return w.mapIndexed { i, _ -> if (i == 0) total else 0.0 }
        val p = w.dropLast(1).map { r(total * it / s) }
        return p + r3(total - p.sum())
    }

    /** Paisa pehle item se bharte jao (har item ka baaki saaf rahe); zyada diya ho to aakhri item par */
    private fun pour(total: Double, room: List<Double>): List<Double> {
        var left = total
        val out = room.map { x -> val t = r2(Math.max(0.0, Math.min(left, x))); left = r2(left - t); t }.toMutableList()
        if (left > 0) out[out.size - 1] = r2(out.last() + left)
        return out
    }

    fun plan(list: List<In>, h: Head): List<Row> {
        if (list.isEmpty()) return emptyList()
        val sysFine = list.map { it.fine }
        val fine = if (h.slipFine > 0) split(h.slipFine, sysFine, ::r3) else sysFine
        val sub = list.mapIndexed { k, i -> if (h.unfixed) 0.0 else r0(fine[k] * h.rate100 + i.making + i.other) }
        val gstT = if (!h.unfixed && h.gstOn) r0(sub.sum() * h.gstPct / 100) else 0.0
        val gst = if (gstT > 0) split(gstT, sub, ::r0) else sub.map { 0.0 }
        val sys = sub.mapIndexed { k, s -> s + gst[k] }
        val slip = if (h.unfixed) 0.0 else r0(h.slipAmt)
        val bill = if (slip > 0) split(slip, sys, ::r0) else sys
        val first = { v: Double -> list.indices.map { if (it == 0) v else 0.0 } }
        val disc = if (h.unfixed) first(0.0) else pour(r0(Math.max(0.0, h.disc)), bill)
        val cash = if (h.unfixed) first(h.cash) else pour(h.cash, bill.mapIndexed { k, b -> b - disc[k] })
        val bank = if (h.unfixed) first(h.bank) else pour(h.bank, bill.mapIndexed { k, b -> b - disc[k] - cash[k] })
        return list.indices.map { Row(fine[it], gst[it], sys[it], bill[it], disc[it], cash[it], bank[it]) }
    }

    /** null = theek; warna kya kami hai */
    fun check(i: PItem, cat: String, bulk: Boolean, noStock: Boolean): String? {
        if (cat.isBlank()) return "Category chuno (✏️ dabao)"
        if (i.gross <= 0) return "Item ka wazan bharo"
        if (i.gross - i.stone <= 0) return "Stone ka wazan gross se kam hona chahiye"
        if (!bulk && i.pieces > 1 && !noStock) {
            for (k in 0 until i.pieces) if ((i.pg.getOrNull(k)?.toDoubleOrNull() ?: 0.0) <= 0) return "Piece ${k + 1} ka wazan bharo"
        }
        return null
    }
}
