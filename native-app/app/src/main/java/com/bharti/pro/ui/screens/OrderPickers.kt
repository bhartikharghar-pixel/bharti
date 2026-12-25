package com.bharti.pro.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bharti.pro.data.CatSetup
import com.bharti.pro.data.OrderCats
import com.bharti.pro.data.OrderItemPhoto
import com.bharti.pro.data.Repo
import com.bharti.pro.data.tr
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * v154: Naya Order ke dropdown (category, purity) — sideways patti ki jagah. Sabse neeche "+ Nayi ...".
 * Aur har item ki photo (📷 / 🖼) + item list ki chhoti photo (dabao = badi).
 */
@Composable
fun OrderDrop(value: String, options: List<String>, addText: String, modifier: Modifier = Modifier, onSel: (String) -> Unit, onAdd: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(12.dp))
                .press { open = true }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value.ifEmpty { tr("Chuno") }, color = if (value.isEmpty()) C.Text3 else C.Text, style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("▾", color = C.Text2, style = MaterialTheme.typography.titleSmall)
        }
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 380.dp).background(C.Card)) {
            options.forEach { o ->
                DropdownMenuItem(text = {
                    Text((if (o == value) "✓ " else "") + o, color = if (o == value) C.GoldDeep else C.Text, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (o == value) FontWeight.Bold else FontWeight.Normal)
                }, onClick = { open = false; onSel(o) })
            }
            DropdownMenuItem(text = { Text(tr(addText), color = C.Blue, style = MaterialTheme.typography.labelLarge) }, onClick = { open = false; onAdd() })
        }
    }
}

/** + Nayi category (settings/order_custom_cats, website ke "+ Add New Item" jaisa) */
@Composable
fun NewOrderCatDialog(metal: String, base: List<String>, onDone: (String) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, containerColor = C.Card,
        title = { Text(if (metal == "Silver") "Nayi category (Chaandi)" else "Nayi category (Sona)") },
        text = {
            Column {
                FField(name, { name = it.take(30) }, if (metal == "Silver") "Jaise Toe ring, Kamarband" else "Jaise Nath, Tikka, Kada")
                Text("Save karte hi ye chun li jayegi aur aage ke sab orderon me dikhegi.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            }
        },
        confirmButton = {
            TextButton({
                if (busy) return@TextButton
                busy = true; err = null
                scope.launch {
                    try { onDone(OrderCats.add(metal, name, base)) }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) }
                    finally { busy = false }
                }
            }) { Text(if (busy) "…" else "Save", color = C.Ink) }
        },
        dismissButton = { TextButton({ if (!busy) onClose() }) { Text("Rehne do", color = C.Text2) } })
}

/** + Nayi purity (gold_rates customPurities, CatSetup.addPurity — wahi list jo Settings / stock category me) */
@Composable
fun NewOrderPurityDialog(metal: String, onDone: (String) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var pct by remember { mutableStateOf("") }
    var pctTouched by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, containerColor = C.Card,
        title = { Text(if (metal == "Silver") "Nayi purity (Chaandi)" else "Nayi purity (Sona)") },
        text = {
            Column {
                FLabel("Naam")
                FField(name, { name = it.take(20); if (!pctTouched) pct = OrderCats.guessPct(it) }, if (metal == "Silver") "Jaise 92 tunch, 80" else "Jaise 21K, 23K")
                Spacer(Modifier.height(8.dp))
                FLabel("Kitna pure (%)")
                FField(pct, { v -> pctTouched = true; pct = v.filter { it.isDigit() || it == '.' } }, if (metal == "Silver") "92" else "87.5", number = true)
                Text("Bhav isi % se lagega. Ye purity stock aur Settings me bhi dikhegi.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            }
        },
        confirmButton = {
            TextButton({
                if (busy) return@TextButton
                val p = pct.toDoubleOrNull() ?: 0.0
                err = null
                if (name.isBlank()) { err = "Purity ka naam likho"; return@TextButton }
                busy = true
                scope.launch {
                    try { CatSetup.addPurity(metal, name, p); onDone(OrderCats.purityName(metal, name)) }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) }
                    finally { busy = false }
                }
            }) { Text(if (busy) "…" else "Save", color = C.Ink) }
        },
        dismissButton = { TextButton({ if (!busy) onClose() }) { Text("Rehne do", color = C.Text2) } })
}

/** "+ Item jodo" ke upar: is item ki photo. value = nayi photo (data:image...), keepThumb = pehle se judi (order badlo) */
@Composable
fun ItemPhotoRow(value: String, keepThumb: String, onChange: (String) -> Unit, onDropKeep: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var big by remember { mutableStateOf(false) }
    val src = value.ifEmpty { keepThumb }
    val img = remember(src) { if (src.isNotEmpty()) OrderDesignStore.decode(src) else null }
    val camFile = remember { File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "new_item.jpg") }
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
    if (big && img != null) AlertDialog(onDismissRequest = { big = false }, confirmButton = { TextButton({ big = false }) { Text("Band karo", color = C.Ink) } },
        text = { Image(img, null, Modifier.fillMaxWidth().heightIn(max = 460.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit) }, containerColor = C.Card)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(C.Card).press { if (img != null) big = true }, contentAlignment = Alignment.Center) {
            if (busy) CircularProgressIndicator(color = C.Ink, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            else if (img != null) Image(img, null, Modifier.size(46.dp), contentScale = ContentScale.Crop) else Text("📷", color = C.Text3)
        }
        Column(Modifier.weight(1f)) {
            Text(tr(if (src.isNotEmpty()) "Is item ki photo" else "Is item ki photo (chahe to)"), color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("📷 " + tr("Photo"), color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { if (!busy) cam() }.padding(vertical = 4.dp))
                Text("🖼 " + tr("Gallery"), color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { if (!busy) gal.launch("image/*") }.padding(vertical = 4.dp))
                if (src.isNotEmpty()) Text(tr("Hatao"), color = C.Red, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.press { if (value.isNotEmpty()) onChange("") else onDropKeep() }.padding(vertical = 4.dp))
            }
        }
    }
}

/** Item list / order detail me item ki chhoti photo. local = abhi li gayi (save se pehle). Photo na ho to kuch nahi. */
@Composable
fun ItemThumb(i: Map<String, Any?>, local: String? = null, size: Int = 40) {
    val src = local?.takeIf { it.isNotEmpty() } ?: OrderItemPhoto.thumb(i)
    if (src.isEmpty() && !OrderItemPhoto.has(i)) return
    val img = remember(src) { if (src.isNotEmpty()) OrderDesignStore.decode(src) else null }
    var big by remember { mutableStateOf(false) }
    Box(Modifier.padding(end = 8.dp).size(size.dp).clip(RoundedCornerShape(8.dp)).background(C.Field).press { big = true }, contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.size(size.dp), contentScale = ContentScale.Crop) else Text("📷", color = C.Text3, style = MaterialTheme.typography.bodySmall)
    }
    if (big) {
        var data by remember { mutableStateOf(local?.takeIf { it.isNotEmpty() }) }
        LaunchedEffect(i) { if (data == null) data = withContext(Dispatchers.IO) { try { OrderItemPhoto.full(i) } catch (_: Exception) { "" } }.ifEmpty { src } }
        val bmp = remember(data) { data?.takeIf { it.isNotEmpty() }?.let { OrderDesignStore.decode(it) } }
        AlertDialog(onDismissRequest = { big = false }, confirmButton = { TextButton({ big = false }) { Text("Band karo", color = C.Ink) } },
            title = { Text(i["category"]?.toString().orEmpty() + (i["description"]?.toString()?.takeIf { it.isNotBlank() }?.let { " – $it" } ?: "")) },
            text = {
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.Center) {
                    when {
                        data == null -> CircularProgressIndicator(color = C.Ink)
                        bmp == null -> Text("Photo nahi mili", color = C.Text2)
                        else -> Image(bmp, null, Modifier.fillMaxWidth().heightIn(max = 460.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
                    }
                }
            }, containerColor = C.Card)
    }
}
