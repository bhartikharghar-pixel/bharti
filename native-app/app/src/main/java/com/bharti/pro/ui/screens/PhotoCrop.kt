package com.bharti.pro.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bharti.pro.ui.components.press
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** crop-tool.js, photo-enhance.js (bjSplitPhoto) aur photo-box.js (shrink) jaisa photo ka kaam */
object PhotoKit {
    /** Photo kholo (phone ki EXIF ghumaav ke saath, jaise browser), lambi taraf max px tak */
    fun load(ctx: Context, uri: Uri, max: Int): Bitmap {
        val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opt) }
        var s = 1; while (Math.max(opt.outWidth, opt.outHeight) / (s * 2) >= max) s *= 2
        var bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
            ?: throw IllegalStateException("Photo khul nahi payi")
        val deg = try { ctx.contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90; ExifInterface.ORIENTATION_ROTATE_180 -> 180; ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0 }
        } ?: 0 } catch (_: Exception) { 0 }
        if (deg != 0) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
        return fit(bmp, max, max)
    }
    /** Chhota karo: maxW x maxH ke andar (bada kabhi nahi) */
    fun fit(b: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val r = Math.min(1.0, Math.min(maxW.toDouble() / b.width, maxH.toDouble() / b.height))
        if (r >= 1.0) return b
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.width * r).toInt()), Math.max(1, Math.round(b.height * r).toInt()), true)
    }
    fun rotate90(b: Bitmap): Bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(90f) }, true)
    fun dataUrl(b: Bitmap, q: Int): String {
        val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, q, o)
        return "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    }
    /** bjSplitPhoto: lambi taraf se beech me kaato. Chaudi -> baayan/daayan, lambi -> upar/neeche. [pehla, doosra] */
    fun split(ctx: Context, uri: Uri, maxSide: Int = 1080, q: Int = 82): List<String> {
        val img = load(ctx, uri, 4000)
        val w = img.width; val h = img.height
        val parts = if (w >= h) { val half = w / 2; listOf(Bitmap.createBitmap(img, 0, 0, half, h), Bitmap.createBitmap(img, w - half, 0, half, h)) }
        else { val half = h / 2; listOf(Bitmap.createBitmap(img, 0, 0, w, half), Bitmap.createBitmap(img, 0, h - half, w, half)) }
        return parts.map { dataUrl(fit(it, maxSide, maxSide), q) }
    }
}

private data class CRect(val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * BJCrop.open(file, { square: true, onRetake }) jaisa: chaukor dabba, kone kheencho / dabba khiskao, ⟳ Ghumao.
 * onDone(bitmap) = crop ki hui photo (1800 px tak), onDone(null) = cancel.
 */
@Composable
fun PhotoCropDialog(uri: Uri, onRetake: (() -> Unit)?, onDone: (Bitmap?) -> Unit) {
    val ctx = LocalContext.current
    var work by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var err by remember(uri) { mutableStateOf<String?>(null) }
    var rect by remember(uri) { mutableStateOf<CRect?>(null) }
    LaunchedEffect(uri) {
        try { work = withContext(Dispatchers.IO) { PhotoKit.load(ctx, uri, 1800) } } catch (e: Exception) { err = "Photo khul nahi payi" }
    }
    fun startRect(b: Bitmap): CRect { val s = Math.min(b.width, b.height) * 0.9f; return CRect((b.width - s) / 2, (b.height - s) / 2, s, s) }

    Dialog(onDismissRequest = { onDone(null) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF111111)), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("✂️ Chaukor dabba: gahna beech me rakho", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 36.dp, start = 12.dp, end = 12.dp, bottom = 10.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                val b = work
                if (b == null) { Text(err ?: "Photo khul rahi hai…", color = Color.White); return@BoxWithConstraints }
                val dens = LocalDensity.current
                val maxWpx = with(dens) { maxWidth.toPx() }; val maxHpx = with(dens) { maxHeight.toPx() }
                val scale = Math.min(maxWpx / b.width, maxHpx / b.height)
                val cw = b.width * scale; val ch = b.height * scale
                val img = remember(b) { b.asImageBitmap() }
                Canvas(Modifier.size(with(dens) { cw.toDp() }, with(dens) { ch.toDp() }).pointerInput(b, scale) {
                    var mode = ""; var start = Offset.Zero; var r0 = CRect(0f, 0f, 0f, 0f)
                    detectDragGestures(
                        onDragStart = { o ->
                            val p = Offset(o.x / scale, o.y / scale); val hit = 34f / scale; val r = rect ?: startRect(b)
                            val corners = listOf("tl" to Offset(r.x, r.y), "tr" to Offset(r.x + r.w, r.y), "bl" to Offset(r.x, r.y + r.h), "br" to Offset(r.x + r.w, r.y + r.h))
                            mode = corners.firstOrNull { Math.abs(p.x - it.second.x) < hit && Math.abs(p.y - it.second.y) < hit }?.first ?: ""
                            if (mode.isEmpty() && p.x > r.x && p.x < r.x + r.w && p.y > r.y && p.y < r.y + r.h) mode = "move"
                            var rr = r
                            if (mode.isEmpty()) { rr = CRect(p.x, p.y, 1f, 1f); mode = "br"; rect = rr }
                            start = p; r0 = rr
                        },
                        onDragEnd = { val r = rect; if (r == null || r.w < 20 || r.h < 20) rect = startRect(b) },
                        onDragCancel = { val r = rect; if (r == null || r.w < 20 || r.h < 20) rect = startRect(b) },
                        onDrag = { ch2, _ ->
                            ch2.consume()
                            val p = Offset(ch2.position.x / scale, ch2.position.y / scale)
                            val dx = p.x - start.x; val dy = p.y - start.y; val minS = 40f / scale
                            val W = b.width.toFloat(); val H = b.height.toFloat()
                            rect = if (mode == "move") {
                                r0.copy(x = Math.min(Math.max(0f, r0.x + dx), W - r0.w), y = Math.min(Math.max(0f, r0.y + dy), H - r0.h))
                            } else {
                                // chaukor: saamne wala kona tika rahe, dono taraf barabar
                                val l = mode.contains('l'); val t = mode.contains('t')
                                val ax = if (l) r0.x + r0.w else r0.x; val ay = if (t) r0.y + r0.h else r0.y
                                val sx = if (l) -1 else 1; val sy = if (t) -1 else 1
                                val cx = (if (l) r0.x else r0.x + r0.w) + dx; val cy = (if (t) r0.y else r0.y + r0.h) + dy
                                val room = Math.min(if (sx > 0) W - ax else ax, if (sy > 0) H - ay else ay)
                                val s = Math.max(Math.min(minS, room), Math.min(room, Math.max((cx - ax) * sx, (cy - ay) * sy)))
                                CRect(if (sx > 0) ax else ax - s, if (sy > 0) ay else ay - s, s, s)
                            }
                        })
                }) {
                    drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(b.width, b.height), dstOffset = IntOffset.Zero, dstSize = IntSize(Math.round(cw), Math.round(ch)))
                    val r = rect ?: startRect(b)
                    val x = r.x * scale; val y = r.y * scale; val w = r.w * scale; val h = r.h * scale
                    val dim = Color(0x8C000000)
                    drawRect(dim, Offset(0f, 0f), Size(size.width, y))
                    drawRect(dim, Offset(0f, y + h), Size(size.width, size.height - y - h))
                    drawRect(dim, Offset(0f, y), Size(x, h))
                    drawRect(dim, Offset(x + w, y), Size(size.width - x - w, h))
                    drawRect(Color.White, Offset(x, y), Size(w, h), style = Stroke(2f))
                    val g = Color(0x59FFFFFF)
                    for (i in 1..2) {
                        drawLine(g, Offset(x + w * i / 3, y), Offset(x + w * i / 3, y + h), 1f)
                        drawLine(g, Offset(x, y + h * i / 3), Offset(x + w, y + h * i / 3), 1f)
                    }
                    val s = 16f * density
                    listOf(Offset(x, y), Offset(x + w, y), Offset(x, y + h), Offset(x + w, y + h)).forEach { c ->
                        drawRect(Color(0xFFFFC107), Offset(c.x - s / 2, c.y - s / 2), Size(s, s))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                CropBtn("✕", Color(0xFF616161)) { onDone(null) }
                CropBtn("⟳ Ghumao", Color(0xFF424242)) { work?.let { work = PhotoKit.rotate90(it); rect = null } }
                if (onRetake != null) CropBtn("📷 Dobara", Color(0xFF795548)) { onRetake() }
                CropBtn("✓ Crop karo", Color(0xFF2E7D32)) {
                    val b = work ?: return@CropBtn; val r = rect ?: startRect(b)
                    val x = Math.max(0, Math.round(r.x)); val y = Math.max(0, Math.round(r.y))
                    val w = Math.max(1, Math.min(b.width - x, Math.round(r.w))); val h = Math.max(1, Math.min(b.height - y, Math.round(r.h)))
                    onDone(Bitmap.createBitmap(b, x, y, w, h))
                }
            }
        }
    }
}

@Composable
private fun CropBtn(t: String, bg: Color, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(bg).press(onClick).padding(horizontal = 12.dp, vertical = 12.dp)) {
        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}
