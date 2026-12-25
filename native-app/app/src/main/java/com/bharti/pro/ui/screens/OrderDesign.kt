package com.bharti.pro.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.bDelete
import com.bharti.pro.data.bSet
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant

/** Order ki design photo (orders.html setOrderDesign / photo-store.js): photos/order_design_<id> me poori, order me sirf jhalak */
object OrderDesignStore {
    private val db get() = Repo.db

    fun decode(dataUrl: String): ImageBitmap? = try {
        val b = Base64.decode(dataUrl.substringAfter(","), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
    } catch (_: Exception) { null }

    /** compressImageToDataURL(file, 800, 0.72) */
    fun compress(ctx: android.content.Context, uri: Uri, maxW: Int = 800, q: Int = 72): String {
        val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opt) }
        var s = 1; while (opt.outWidth / (s * 2) >= maxW) s *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: throw IllegalStateException("Photo khul nahi paayi")
        val sc = if (bmp.width > maxW) Bitmap.createScaledBitmap(bmp, maxW, Math.round(bmp.height * maxW.toDouble() / bmp.width).toInt(), true) else bmp
        val o = ByteArrayOutputStream(); sc.compress(Bitmap.CompressFormat.JPEG, q, o)
        return "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    }
    private fun thumb(dataUrl: String): String = try {
        val b = Base64.decode(dataUrl.substringAfter(","), Base64.DEFAULT)
        val bmp = BitmapFactory.decodeByteArray(b, 0, b.size)
        val k = Math.min(1.0, 120.0 / Math.max(bmp.width, bmp.height))
        val sc = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.width * k).toInt()), Math.max(1, Math.round(bmp.height * k).toInt()), true)
        val o = ByteArrayOutputStream(); sc.compress(Bitmap.CompressFormat.JPEG, 60, o)
        "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) { "" }

    /** getOrderDesign */
    suspend fun full(o: Doc, all: List<Doc>): String {
        if (o.str("designPhoto").isNotEmpty()) return o.str("designPhoto")
        if (o["designPhotoRef"] == true) return try { db.collection("photos").document("order_design_${o.str("id")}").get().await().getString("data") ?: "" } catch (_: Exception) { "" }
        if (o.str("designFromOrderId").isNotEmpty()) all.firstOrNull { it.str("id") == o.str("designFromOrderId") && it !== o }?.let { return full(it, all) }
        return ""
    }

    /** setOrderDesign + updateItem */
    suspend fun set(o: Doc, dataUrl: String) = com.bharti.pro.data.pakka { set0(o, dataUrl) } // v116
    private suspend fun set0(o: Doc, dataUrl: String) {
        val ref = db.collection("orders").document(o.str("_docId").ifEmpty { o.str("id") })
        val pid = "order_design_${o.str("id")}"
        val u = linkedMapOf<String, Any?>("designFromOrderId" to FieldValue.delete())
        if (dataUrl.isEmpty()) {
            if (o["designPhotoRef"] == true) db.collection("photos").document(pid).bDelete()
            u["designPhoto"] = ""; u["designPhotoRef"] = false; u["designThumb"] = ""
        } else {
            if (dataUrl.length > 950_000) throw IllegalStateException("Photo bahut badi hai") // Firestore ki 1 MB hadd
            db.collection("photos").document(pid).bSet(linkedMapOf("id" to pid, "kind" to "order_design", "refId" to o.str("id"), "data" to dataUrl, "savedAt" to Instant.now().toString()))
            u["designPhoto"] = ""; u["designPhotoRef"] = true; u["designThumb"] = thumb(dataUrl)
        }
        ref.bSet(u, SetOptions.merge())
    }
}

/** Order detail me design photo: dekho (poori), badlo (camera / gallery), hatao */
@Composable
fun OrderDesignBox(o: Doc, all: List<Doc>, canEdit: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val thumbSrc = o.str("designThumb").ifEmpty { o.str("designPhoto") }
    val thumb = remember(thumbSrc) { if (thumbSrc.isNotEmpty()) OrderDesignStore.decode(thumbSrc) else null }
    var full by remember { mutableStateOf<ImageBitmap?>(null) }
    var showFull by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var askDel by remember { mutableStateOf(false) }
    val hasAny = thumbSrc.isNotEmpty() || o["designPhotoRef"] == true || o.str("designFromOrderId").isNotEmpty()
    val camFile = remember { File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "design.jpg") }
    val camUri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", camFile) }
    fun put(uri: Uri) {
        busy = "Photo save ho rahi hai…"
        scope.launch {
            try { val d = withContext(Dispatchers.IO) { com.bharti.pro.data.PhotoPatti.stamp(OrderDesignStore.compress(ctx, uri), com.bharti.pro.data.PhotoPatti.orderLines(o)) }; OrderDesignStore.set(o, d); full = null
                android.widget.Toast.makeText(ctx, "Design photo badal gayi", android.widget.Toast.LENGTH_SHORT).show() }
            catch (e: Exception) { android.widget.Toast.makeText(ctx, "Photo save nahi hui: " + (e.message ?: ""), android.widget.Toast.LENGTH_LONG).show() } finally { busy = null }
        }
    }
    val cam = rememberSafeCamera(camUri) { ok -> if (ok) put(camUri) }
    val gal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) put(u) }
    LaunchedEffect(showFull) { if (showFull && full == null) { val d = OrderDesignStore.full(o, all); full = if (d.isNotEmpty()) OrderDesignStore.decode(d) else null } }

    if (showFull) AlertDialog(onDismissRequest = { showFull = false }, confirmButton = { TextButton({ showFull = false }) { Text("Band karo", color = C.Ink) } },
        text = { val f = full ?: thumb; if (f != null) Image(f, null, Modifier.fillMaxWidth().heightIn(max = 480.dp), contentScale = ContentScale.Fit) else Text("Photo load ho rahi hai…") }, containerColor = C.Card)
    if (askDel) AlertDialog(onDismissRequest = { askDel = false },
        confirmButton = { TextButton({ askDel = false; busy = "Hata rahe hain…"; scope.launch { try { OrderDesignStore.set(o, "") } catch (_: Exception) {}; busy = null; full = null } }) { Text("Haan, hatao", color = C.Red) } },
        dismissButton = { TextButton({ askDel = false }) { Text("Nahi", color = C.Text2) } },
        text = { Text("Kya aap is order ki design photo hatana chahte hain?") }, containerColor = C.Card)

    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).press { if (hasAny) showFull = true }, contentAlignment = Alignment.Center) {
            if (thumb != null) Image(thumb, null, Modifier.size(64.dp), contentScale = ContentScale.Crop) else Text(if (hasAny) "🖼" else "—", color = C.Text3)
        }
        Column(Modifier.weight(1f)) {
            Text(if (busy != null) busy!! else if (hasAny) "Design photo (dabao = badi)" else "Design photo nahi hai", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            if (canEdit && busy == null) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("📷 Camera", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cam() }.padding(vertical = 4.dp))
                Text("🖼 Gallery", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { gal.launch("image/*") }.padding(vertical = 4.dp))
                if (hasAny && o.str("designFromOrderId").isEmpty()) Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { askDel = true }.padding(vertical = 4.dp))
            }
        }
    }
}

/** v129: naya order lete waqt hi design photo (order ke saath save hoti hai) */
@Composable
fun NewDesignPhoto(value: String, onChange: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val img = remember(value) { if (value.isNotEmpty()) OrderDesignStore.decode(value) else null }
    val camFile = remember { File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "new_design.jpg") }
    val camUri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", camFile) }
    fun put(uri: Uri) {
        busy = true
        scope.launch {
            try {
                val d = withContext(Dispatchers.IO) { OrderDesignStore.compress(ctx, uri) }
                if (d.length > 940_000) throw IllegalStateException("Photo bahut badi hai")
                onChange(d)
            } catch (e: Exception) { android.widget.Toast.makeText(ctx, "Photo nahi lagi: " + (e.message ?: ""), android.widget.Toast.LENGTH_LONG).show() } finally { busy = false }
        }
    }
    val cam = rememberSafeCamera(camUri) { ok -> if (ok) put(camUri) }
    val gal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) put(u) }
    com.bharti.pro.ui.components.Glass(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(C.Field), contentAlignment = Alignment.Center) {
                if (img != null) Image(img, null, Modifier.size(52.dp), contentScale = ContentScale.Crop) else Text("—", color = C.Text3)
            }
            Column(Modifier.weight(1f)) {
                Text(if (busy) "Photo taiyaar ho rahi hai…" else "Design photo", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("📷 Camera", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cam() }.padding(vertical = 4.dp))
                    Text("🖼 Gallery", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { gal.launch("image/*") }.padding(vertical = 4.dp))
                    if (value.isNotEmpty()) Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { onChange("") }.padding(vertical = 4.dp))
                }
            }
        }
    }
}
