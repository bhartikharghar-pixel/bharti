package com.bharti.pro.data

/**
 * v112: Ek parchi, kai line. Andar har line ki alag purchase (PurchaseWriter.save) banti hai, sab par ek hi parchiId.
 * PurchaseWriter save ke shuru me ParchiTag.take() padhta hai: parchiId/parchiNo likhta hai, sirf parchi par stock nahi chhoota,
 * aur GST poori parchi par gin kar line me baanta hua (gst) likhta hai.
 */
object ParchiTag {
    /** makingOnly (v124): "Bhav fix nahi" parchi ka making - Fixed line, bina wazan / bina stock, sirf vyapari ke paise khaate me */
    class Tag(val id: String, val no: String, val noStock: Boolean, val gst: Double?, val makingOnly: Boolean = false)
    @Volatile var next: Tag? = null
    fun take(): Tag? { val t = next; next = null; return t }
    fun newId(): String = "PCH" + System.currentTimeMillis()
}

/** Kai line ki parchi ka hisaab: line ka ₹, GST aur paisa diya baantna (kul hamesha parchi jitna) */
object KaiLine {
    class In(val gross: Double, val touch: Double, val wast: Double, val makingPerG: Double, val silver: Boolean)
    class Out(val net: Double, val fine: Double, val making: Double, val sub: Double, val gst: Double, val bill: Double, val cash: Double, val bank: Double)

    /** Bade se bade hisse ko pehle; rupaye ka bacha farak aakhri line me, taaki jod bilkul kul ke barabar */
    private fun split(total: Double, weights: List<Double>): List<Double> {
        if (weights.isEmpty()) return emptyList()
        val w = weights.sum()
        if (w <= 0) return weights.mapIndexed { i, _ -> if (i == 0) total else 0.0 }
        val parts = weights.dropLast(1).map { Math.round(total * it / w).toDouble() }
        return parts + (Math.round((total - parts.sum()) * 100) / 100.0)
    }

    fun plan(lines: List<In>, unfixed: Boolean, rate: Double, gstOn: Boolean, gstPct: Double, paidCash: Double, paidBank: Double): List<Out> {
        val base = lines.map { l ->
            val net = Math.max(0.0, l.gross)
            val fine = net * l.touch / 100 + net * l.wast / 100
            val making = Math.round(net * l.makingPerG * 100) / 100.0
            val sub = if (unfixed) 0.0 else Math.round(fine * rate + making).toDouble()
            Triple(net, fine, making) to sub
        }
        val subs = base.map { it.second }
        val totalSub = subs.sum()
        val totalGst = if (!unfixed && gstOn) Math.round(totalSub * gstPct / 100).toDouble() else 0.0
        val gsts = if (totalGst > 0) split(totalGst, subs) else subs.map { 0.0 }
        val bills = subs.mapIndexed { i, s -> s + gsts[i] }
        val (cash, bank) = if (unfixed) {
            lines.indices.map { if (it == 0) paidCash else 0.0 } to lines.indices.map { if (it == 0) paidBank else 0.0 }
        } else split(paidCash, bills) to split(paidBank, bills)
        return base.mapIndexed { i, (t, s) -> Out(t.first, t.second, t.third, s, gsts[i], bills[i], cash[i], bank[i]) }
    }
}
