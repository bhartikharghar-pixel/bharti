package com.bharti.pro.data

/**
 * v140: Purchase badalne (edit) aur kai line parchi ki suraksha.
 *  - editWarn: delete jaisi chetawani edit par bhi (loose maal kuch bik chuka ho to box ka wazan galat ho sakta hai)
 *  - slipKey: kai line ki line edit me parchi ka ₹ tabhi rahe jab wazan / bhav / making waise hi hon
 *  - pieces: tag wali category me har piece ka wazan ("4.1, 3.9")
 */
object PurchaseEditGuard {
    fun editWarn(p: Doc, inv: List<Doc>): String? {
        val w = PurchaseWriter.deleteWarn(p, inv) ?: return null
        return w.substringBefore("\n\nDelete karoge") +
            "\n\nBadloge to pehle is purchase ka poora wazan box se ghatega (0 se neeche nahi), phir naya judega. Isse box ka stock galat ho sakta hai."
    }

    fun isParchiLine(p: Doc?) = p != null && p.str("parchiId").isNotBlank()

    fun slipKey(vararg parts: Any?) = parts.joinToString("|") { it?.toString().orEmpty().trim() }

    fun pieces(text: String): List<Double> =
        text.split(Regex("[,;\\s]+")).mapNotNull { it.trim().toDoubleOrNull() }.filter { it > 0 }

    /** null = theek; warna galti ka sandesh */
    fun piecesErr(lineNo: Int, pcs: Int, total: Double, text: String): String? {
        val l = pieces(text)
        if (l.size != pcs) return "Line $lineNo: is box me har piece ka alag tag banta hai. $pcs piece ka wazan alag-alag likho (abhi ${l.size} likhe)."
        val sum = jsFixed(l.sum(), 3)
        if (Math.abs(sum - total) > 0.0015) return "Line $lineNo: piece ka jod ${String.format(java.util.Locale.US, "%.3f", sum)} g hai, line ka wazan ${String.format(java.util.Locale.US, "%.3f", total)} g. Dono barabar karo."
        return null
    }
}
