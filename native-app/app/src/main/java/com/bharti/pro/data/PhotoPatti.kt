package com.bharti.pro.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * v160: order ki photo ke neeche kaali patti me detail (website orders.html njPhotoLines + njPhotoCompose jaisa):
 * "Necklace - design | 22K | 13.390 g | Size 16", neeche sunehre me "Delivery: 22/12/2026". Lambi line agli line me jaati hai.
 * Likhawat photo me hi chhapti hai. Gadbad ho to bina patti wali asli photo hi lautati hai (order kabhi na ruke).
 */
object PhotoPatti {
    fun line(i: Map<String, Any?>): String {
        val wt = anyNum(i["netWt"]).takeIf { it != 0.0 } ?: anyNum(i["grossWt"])
        val desc = i.str("description")
        return listOf(i.str("category") + (if (desc.isNotBlank()) " - $desc" else ""), i.str("purity"),
            if (wt > 0) String.format(Locale.US, "%.3f g", wt) else "", if (i.str("size").isNotBlank()) "Size " + i.str("size") else "").filter { it.isNotBlank() }.joinToString(" | ")
    }

    /** due = "YYYY-MM-DD..." (order ki dueDate) */
    fun lines(items: List<Map<String, Any?>>, due: String): List<String> {
        val d = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(due)?.destructured?.let { (y, m, dd) -> "Delivery: $dd/$m/$y" }
        return items.map { line(it) }.filter { it.isNotBlank() } + listOfNotNull(d)
    }

    /** Order kholkar lagayi photo: banwane wale item (sab stock ke hon to sab) */
    fun orderLines(o: Map<String, Any?>): List<String> {
        val all = o.list("orderItems"); val custom = all.filter { it["fromStock"] != true && it.str("stockId").isBlank() }
        val due = Fmt.parse(o["dueDate"])?.atZone(java.time.ZoneId.systemDefault())?.toLocalDate()?.toString() ?: ""
        return lines(custom.ifEmpty { all }, due)
    }

    fun wrap(text: String, maxW: Float, measure: (String) -> Float): List<String> {
        val out = ArrayList<String>(); var cur = ""
        text.split(" ").forEach { w ->
            val t = if (cur.isNotEmpty()) "$cur $w" else w
            if (measure(t) <= maxW) { cur = t; return@forEach }
            if (cur.isNotEmpty()) out.add(cur)
            var piece = w // bahut lamba akela shabd: tukdon me
            while (measure(piece) > maxW && piece.length > 1) {
                var k = piece.length; while (k > 1 && measure(piece.substring(0, k)) > maxW) k--
                out.add(piece.substring(0, k)); piece = piece.substring(k)
            }
            cur = piece
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    suspend fun stamp(dataUrl: String, lines: List<String>): String = withContext(Dispatchers.Default) {
        if (lines.isEmpty() || !dataUrl.startsWith("data:image")) return@withContext dataUrl
        try {
            val b = Base64.decode(dataUrl.substringAfter(","), Base64.DEFAULT)
            val src = BitmapFactory.decodeByteArray(b, 0, b.size) ?: return@withContext dataUrl
            val w = Math.min(1080, src.width); val h = Math.round(src.height * w.toDouble() / src.width).toInt()
            val fs = Math.max(22, Math.round(w / 26f)); val lh = Math.round(fs * 1.35f); val pad = Math.round(fs * 0.6f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { textSize = fs.toFloat(); typeface = Typeface.DEFAULT_BOLD }
            val gold = Color.rgb(0xC5, 0xA0, 0x59)
            val rows = lines.flatMapIndexed { k, l ->
                val col = if (k == lines.size - 1 && l.startsWith("Delivery")) gold else Color.WHITE
                wrap(l, (w - pad * 2).toFloat()) { p.measureText(it) }.map { it to col }
            }
            val band = rows.size * lh + pad * 2
            val out = Bitmap.createBitmap(w, h + band, Bitmap.Config.ARGB_8888)
            val c = Canvas(out); c.drawColor(Color.WHITE)
            c.drawBitmap(src, null, android.graphics.Rect(0, 0, w, h), p)
            val bg = Paint().apply { color = Color.rgb(0x11, 0x11, 0x11) }
            c.drawRect(0f, h.toFloat(), w.toFloat(), (h + band).toFloat(), bg)
            bg.color = gold; c.drawRect(0f, h.toFloat(), w.toFloat(), (h + Math.max(3, Math.round(fs / 8f))).toFloat(), bg)
            rows.forEachIndexed { k, (t, col) -> p.color = col; c.drawText(t, pad.toFloat(), h + pad + k * lh - p.ascent(), p) }
            for (q in listOf(85, 72, 55)) {
                val o = ByteArrayOutputStream(); out.compress(Bitmap.CompressFormat.JPEG, q, o)
                val url = "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
                if (url.length <= 940_000) return@withContext url // Firestore ki 1 MB hadd
            }
            dataUrl
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { dataUrl }
    }
}
