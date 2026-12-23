package com.bharti.pro.offline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.GstReport
import com.bharti.pro.data.Shop
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.screens.FButton
import com.bharti.pro.ui.screens.FField
import com.bharti.pro.ui.screens.FLabel
import com.bharti.pro.ui.screens.OrderDesignStore
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Offline app: grahak apni dukaan ka naam, pata, GST, logo bharta hai. first = pehli baar app kholne par; baad me Settings > Dukaan ki jaankari */
@Composable
fun ShopInfo(first: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val o = remember { Shop.p.let { p -> License.s.let { l -> if (first && p.name.isBlank() && l != null) p.copy(name = l.shop, mobile = l.phone, cityPin = l.city) else p } } }
    var name by rememberSaveable { mutableStateOf(o.name) }
    var local by rememberSaveable { mutableStateOf(o.local) }
    var addr by rememberSaveable { mutableStateOf(o.address) }
    var city by rememberSaveable { mutableStateOf(o.cityPin.substringBefore(" - ").trim()) }
    var pin by rememberSaveable { mutableStateOf(o.cityPin.substringAfter(" - ", "").trim()) }
    var mobile by rememberSaveable { mutableStateOf(o.mobile) }
    var gstin by rememberSaveable { mutableStateOf(o.gstin) }
    var state by rememberSaveable { mutableStateOf(o.state) }
    var review by rememberSaveable { mutableStateOf(o.reviewUrl) }
    var logo by remember { mutableStateOf(o.logo) }
    var pick by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    fun stateOf(code: String) = GstReport.STATES[code]?.let { "$code - $it" }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) scope.launch { try { logo = withContext(Dispatchers.IO) { smallLogo(ctx, u) }; err = null } catch (_: Exception) { err = "Ye photo khul nahi paayi. Doosri chuno." } }
    }
    fun save() {
        val g = gstin.uppercase().filter { !it.isWhitespace() }; val m = mobile.filter { it.isDigit() }
        err = when {
            name.isBlank() -> "Dukaan ka naam likho"
            g.isNotEmpty() && (!Regex("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][0-9A-Z]{3}").matches(g) || stateOf(g.take(2)) == null) -> "GST number sahi nahi hai (15 akshar, jaise 27ABCDE1234F1Z5). GST nahi hai to khali chhodo."
            g.isNotEmpty() && state.isNotBlank() && state.take(2) != g.take(2) -> "GST number ${stateOf(g.take(2))} ka hai, par rajya ${state} chuna hai"
            m.isNotEmpty() && m.length !in 10..12 -> "Mobile number 10 ank ka daalo"
            pin.isNotEmpty() && pin.length != 6 -> "PIN code 6 ank ka hota hai"
            review.isNotBlank() && !review.trim().startsWith("http") -> "Google link https:// se shuru hota hai"
            else -> null
        }
        if (err != null || busy) return
        busy = true
        scope.launch {
            try {
                Shop.save(o.copy(name = name.trim().replace(Regex("\\s+"), " "), local = local.trim().replace(Regex("\\s+"), " "),
                    address = addr.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n"), gstin = g, mobile = m,
                    cityPin = listOf(city.trim(), pin).filter { it.isNotEmpty() }.joinToString(" - "), state = state.ifBlank { stateOf(g.take(2)) ?: "" }, reviewUrl = review.trim(), logo = logo))
                Toast.makeText(ctx, "Dukaan ki jaankari save ho gayi", Toast.LENGTH_SHORT).show()
                if (!first) onClose()   // pehli baar: naam aate hi app khud khul jata hai
            } catch (e: Exception) { err = "Save nahi hua: ${e.message}" } finally { busy = false }
        }
    }

    if (pick) AlertDialog(onDismissRequest = { pick = false }, confirmButton = { TextButton({ pick = false }) { Text("Band karo", color = C.Text2) } }, containerColor = C.Card,
        title = { Text("Rajya chuno", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.height(380.dp).verticalScroll(rememberScrollState())) {
                GstReport.STATES.entries.sortedBy { it.value }.forEach { (k, v) ->
                    Text(v, color = C.Text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().press { state = "$k - $v"; pick = false }.padding(vertical = 10.dp))
                }
            }
        })

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Dukaan ki jaankari", if (first) "App shuru karne se pehle" else "Bill, receipt aur message par yahi aata hai", onBack = if (first) null else onClose)
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Glass(Modifier.fillMaxWidth()) {
                    FLabel("Dukaan ka naam (English me) *"); FField(name, { name = it.take(60) }, "Jaise Shree Ganesh Jewellers")
                    Spacer(Modifier.height(8.dp))
                    FLabel("Bill par bada naam apni bhasha me (chaho to)"); FField(local, { local = it.take(60) }, "Jaise श्री गणेश ज्वेलर्स")
                    Spacer(Modifier.height(8.dp))
                    FLabel("Logo (chaho to)")
                    val img = remember(logo) { if (logo.isBlank()) null else OrderDesignStore.decode(logo) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (img != null) { Image(img, "Dukaan ka logo", Modifier.height(64.dp)); Spacer(Modifier.width(14.dp)) }
                        Text(if (img == null) "+ Photo se logo chuno" else "Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { photo.launch("image/*") }.padding(vertical = 8.dp))
                        if (img != null) { Spacer(Modifier.width(18.dp)); Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { logo = "" }.padding(vertical = 8.dp)) }
                    }
                }
                Glass(Modifier.fillMaxWidth()) {
                    FLabel("Pata (bill ke upar)")
                    OutlinedTextField(addr, { addr = it.take(250) }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4, textStyle = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(3f)) { FLabel("Shehar"); FField(city, { city = it.take(40) }, "") }
                        Column(Modifier.weight(2f)) { FLabel("PIN code"); FField(pin, { pin = it.take(6) }, "", digitsOnly = true) }
                    }
                    Spacer(Modifier.height(8.dp))
                    FLabel("Dukaan ka mobile (bill par)"); FField(mobile, { mobile = it.take(12) }, "", digitsOnly = true)
                }
                Glass(Modifier.fillMaxWidth()) {
                    FLabel("GST number (nahi hai to khali chhodo)")
                    FField(gstin, { v -> gstin = v.uppercase().filter { !it.isWhitespace() }.take(15); if (gstin.length == 15) stateOf(gstin.take(2))?.let { state = it } }, "")
                    Spacer(Modifier.height(8.dp))
                    FLabel("Rajya")
                    Text(state.ifBlank { "Chuno ›" }, color = if (state.isBlank()) C.Blue else C.Text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().press { pick = true }.padding(vertical = 8.dp))
                    Spacer(Modifier.height(4.dp))
                    FLabel("Google rating link (chaho to, bill par QR banega)"); FField(review, { review = it.take(200) }, "")
                }
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
                FButton(if (first) "Save karke app kholo" else "Save karo", busy = busy) { save() }
                if (first) Text("Purana backup wapas lana hai? Abhi chhodo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { onClose() }.padding(vertical = 8.dp))
                Text("Baad me Settings > Dukaan ki jaankari se badal sakte ho. Bill ke niyam (T&C) Settings > Bill Print Format me hain.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Logo chhota karke safed kaagaz par (PNG ka khali hissa kaala na chhape). 480 x 320 se bada nahi. */
private fun smallLogo(ctx: Context, u: Uri): String {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, b) }
    var s = 1; while (b.outWidth / (s * 2) >= 480 && b.outHeight / (s * 2) >= 320) s *= 2
    val src = ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: throw IllegalStateException("photo")
    val k = minOf(480f / src.width, 320f / src.height, 1f)
    val out = Bitmap.createBitmap(maxOf(1, (src.width * k).toInt()), maxOf(1, (src.height * k).toInt()), Bitmap.Config.ARGB_8888)
    Canvas(out).apply { drawColor(Color.WHITE); drawBitmap(src, null, RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) }
    val o = ByteArrayOutputStream(); out.compress(Bitmap.CompressFormat.JPEG, 88, o)
    return "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
}
