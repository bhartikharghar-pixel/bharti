package com.bharti.pro.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.AiPrompts
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Gemini
import com.bharti.pro.data.KaamWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private const val SHOP = "Shop Expense"; private const val GHAR = "Ghar Kharcha"
private val KH_CATS = listOf(SHOP, "Tea & Snacks", "Petrol", "Shop Rent", "Electricity Bill", "Packaging", "Puja & Temple", GHAR)

/** Note se andaaz (website vkParse jaisa, chhota roop) */
private fun guessCat(note: String): String {
    val n = note.lowercase()
    return when {
        Regex("ghar|home|सब्जी|ghar ka").containsMatchIn(n) -> GHAR
        Regex("chai|tea|nasta|nashta|snack|pani|water|coffee|चाय").containsMatchIn(n) -> "Tea & Snacks"
        Regex("petrol|diesel|पेट्रोल").containsMatchIn(n) -> "Petrol"
        Regex("rent|bhada|kiraya|किराया").containsMatchIn(n) -> "Shop Rent"
        Regex("bijli|light|electric|बिजली").containsMatchIn(n) -> "Electricity Bill"
        Regex("pack|box|thaili|bag").containsMatchIn(n) -> "Packaging"
        Regex("puja|pooja|mandir|agarbatti|फूल|phool").containsMatchIn(n) -> "Puja & Temple"
        else -> SHOP
    }
}

class KhRow(amount: String, note: String, cat: String, cash: Boolean) {
    var amount by mutableStateOf(amount); var note by mutableStateOf(note); var cat by mutableStateOf(cat); var cash by mutableStateOf(cash)
}

private fun modeCash(m: String?) = !(m ?: "").trim().lowercase().let { it == "b" || it.contains("upi") || it.contains("bank") || it.contains("gpay") }

private fun expRows(arr: JSONArray?): List<KhRow> {
    val l = ArrayList<KhRow>()
    if (arr != null) for (i in 0 until arr.length()) {
        val x = arr.optJSONObject(i) ?: continue
        val a = Math.round(x.optDouble("amount", 0.0)); if (a <= 0) continue
        val note = x.optString("note").let { if (it == "null") "" else it.trim() }
        l.add(KhRow(a.toString(), note, guessCat(note), modeCash(x.optString("mode"))))
    }
    return l
}

/** Gemini key ka dabba — key aap khud daalte ho, sirf is phone me rehti hai */
@Composable
private fun KeyBox(onSaved: () -> Unit) {
    val ctx = LocalContext.current
    var k by remember { mutableStateOf("") }
    Text("Pehle apni Gemini key daalo (ek hi baar, sirf is phone me rahegi). Website wali key yahan apne aap nahi aati.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(6.dp))
    FField(k, { k = it.trim() }, "Gemini key", password = true)
    Spacer(Modifier.height(8.dp))
    FButton("Key save karo") { if (k.isNotBlank()) { Gemini.setKey(ctx, k); k = ""; onSaved() } }
}

/** Kharcha list (photo ya bol kar aaya) -> dekh kar Save */
@Composable
private fun KharchEditor(rows: MutableList<KhRow>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Writer.Lock?>(null) }
    fun go(lock: Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try {
                val good = rows.filter { (it.amount.toDoubleOrNull() ?: 0.0) > 0 }
                good.forEach { r -> Writer.simple(false, r.amount.toDouble(), r.cash, r.cat, r.note.trim(), lock) }
                Toast.makeText(ctx, "${good.size} kharcha save ho gaya", Toast.LENGTH_SHORT).show(); onDone()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { l ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; go(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") }, text = { Text("${l.why}\nKharcha ${l.target} ki date par darj hoga.") }, containerColor = C.Card)
    }
    Text("💸 Kharcha (dekh kar save karo)", color = C.Text, style = MaterialTheme.typography.titleSmall)
    rows.forEachIndexed { i, r ->
        Column(Modifier.padding(top = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(r.amount, { r.amount = it }, "₹", Modifier.weight(0.8f), digitsOnly = true, prefix = "₹")
                FField(r.note, { r.note = it }, "Note", Modifier.weight(1.4f))
            }
            Spacer(Modifier.height(4.dp))
            FChips(KH_CATS.map { if (it == GHAR) "Ghar (dukan ka nahi)" else it }, if (r.cat == GHAR) "Ghar (dukan ka nahi)" else r.cat, scroll = true) { r.cat = if (it.startsWith("Ghar")) GHAR else it }
            Spacer(Modifier.height(4.dp))
            FChips(listOf("Cash", "Bank / UPI"), if (r.cash) "Cash" else "Bank / UPI") { r.cash = it == "Cash" }
            if (rows.size > 1) Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 2.dp).press { rows.removeAt(i) })
        }
    }
    Text("+ Kharcha", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp).press { rows.add(KhRow("", "", SHOP, true)) })
    val tot = rows.sumOf { it.amount.toDoubleOrNull() ?: 0.0 }
    Line2("Kul kharcha", com.bharti.pro.data.Fmt.rs(tot), C.Red, bold = true)
    err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
    Spacer(Modifier.height(8.dp))
    FButton("✓ Kharcha save karo", busy = busy) {
        if (tot <= 0) { err = "Rakam likho"; return@FButton }
        busy = true
        scope.launch { val l = try { Writer.checkLock() } catch (_: Exception) { null }; busy = false; if (l != null) ask = l else go(null) }
    }
}

private fun readBitmap(ctx: android.content.Context, uri: Uri): String {
    val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opt) }
    var s = 1; while (Math.max(opt.outWidth, opt.outHeight) / (s * 2) >= 1024) s *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: throw IllegalStateException("Photo khul nahi paayi")
    val k = Math.min(1.0, 1024.0 / Math.max(bmp.width, bmp.height))
    val sc = if (k < 1) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true) else bmp
    val out = ByteArrayOutputStream(); sc.compress(Bitmap.CompressFormat.JPEG, 75, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

/** 📷 Slip ki photo -> Gemini padhta hai (website photo-slip.js ka PROMPT). Kharcha yahin save, order ki parchi Naya Order me aur sale ki parchi Naya Bill me bharti hai */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSlipSheet(nav: Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasKey by remember { mutableStateOf(Gemini.hasKey(ctx)) }
    var step by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var res by remember { mutableStateOf<JSONObject?>(null) }
    val rows = remember { mutableStateListOf<KhRow>() }
    var lastB64 by remember { mutableStateOf("") }
    val custs by remember { com.bharti.pro.data.Repo.live("customers") }.collectAsStateWithLifecycle()
    val camFile = remember { File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "slip.jpg") }
    val camUri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", camFile) }

    var purchase by remember { mutableStateOf(false) }
    fun read(uri: Uri) {
        err = null; res = null; rows.clear(); step = "Photo chhoti kar raha hoon"
        scope.launch {
            try {
                val b64 = withContext(Dispatchers.IO) { readBitmap(ctx, uri) }
                lastB64 = b64
                step = "Gemini se jawab"
                if (purchase) {
                    // 🛒 vyapari ki parchi: alag sawal, phir Parchi se Purchase screen (save wahan khud dabate ho)
                    val pp = JSONArray().put(JSONObject().put("text", com.bharti.pro.data.PurchaseSlip.PROMPT)).put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                    var pr = com.bharti.pro.data.PurchaseSlip.parse(Gemini.ask(ctx, pp))
                    if (pr.lines.isEmpty() && Gemini.lastModel != Gemini.STRONG) { step = "Dhyan se dobara padh raha hoon"; try { pr = com.bharti.pro.data.PurchaseSlip.parse(Gemini.ask(ctx, pp, model = Gemini.STRONG)) } catch (_: Exception) {} }
                    if (pr.lines.isEmpty()) { err = "Parchi me koi item line nahi padh paaye. Saaf photo lo (poori parchi, seedhi)."; return@launch }
                    com.bharti.pro.data.PurchaseSlip.pending = pr
                    onClose(); nav.go("purchaseslip"); return@launch
                }
                val parts = JSONArray().put(JSONObject().put("text", AiPrompts.SLIP)).put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                var r = Gemini.ask(ctx, parts)
                val weak = r.optString("type").isEmpty() || (r.optString("type") == "kharch" && expRows(r.optJSONArray("expenses")).isEmpty())
                if (weak && Gemini.lastModel != Gemini.STRONG) { step = "Dhyan se dobara padh raha hoon"; try { r = Gemini.ask(ctx, parts, model = Gemini.STRONG) } catch (_: Exception) {} }
                val ex = expRows(r.optJSONArray("expenses"))
                val type = if (r.optString("type") == "order") "order" else if (r.optString("type") == "kharch" || (r.optString("item_code").let { it.isBlank() || it == "null" } && (r.optJSONArray("items")?.length() ?: 0) == 0 && ex.isNotEmpty())) "kharch" else "sale"
                r.put("_type", type)
                if (type == "kharch") rows.addAll(ex.ifEmpty { listOf(KhRow("", "", SHOP, true)) })
                res = r
            } catch (e: Gemini.NoKey) { hasKey = false } catch (e: Exception) { err = e.message ?: "Photo nahi padh paaye" } finally { step = null }
        }
    }
    val cam = rememberSafeCamera(camUri) { ok -> if (ok) read(camUri) }
    val gal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) read(u) }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("📷 Slip ki photo", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Text("Kharcha yahin save hota hai, order ya sale ki parchi Naya Order / Naya Bill me bharti hai. Save aap khud dabate ho.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            if (!hasKey) { KeyBox { hasKey = true }; Spacer(Modifier.height(20.dp)); return@Column }
            val r = res
            if (step != null) Text("⏳ $step…", color = C.Blue, style = MaterialTheme.typography.titleSmall)
            else if (r == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FButton("📷 Camera", Modifier.weight(1f)) { purchase = false; cam() }
                    FButton("🖼 Gallery", Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) { purchase = false; gal.launch("image/*") }
                }
                if (!com.bharti.pro.data.Repo.isSalesman) {
                    Spacer(Modifier.height(14.dp))
                    Text("🛒 Vyapari ki parchi (Purchase)", color = C.Text, style = MaterialTheme.typography.titleSmall)
                    Text("Bhav, har item ka wazan, majduri aur box padh kar Purchase bharega. Save aap dekh kar dabaoge.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FButton("🛒 Camera", Modifier.weight(1f)) { purchase = true; cam() }
                        FButton("🛒 Gallery", Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) { purchase = true; gal.launch("image/*") }
                    }
                }
            } else when (r.optString("_type")) {
                "kharch" -> KharchEditor(rows) { onClose() }
                "order" -> {
                    val o = r.optJSONObject("order")
                    Text("📒 Order Book ki parchi", color = C.Text, style = MaterialTheme.typography.titleSmall)
                    Text(listOfNotNull(r.optString("customer_name").takeIf { it.isNotBlank() && it != "null" }, r.optString("mobile").takeIf { it.isNotBlank() && it != "null" },
                        o?.optString("book_no")?.takeIf { it.isNotBlank() && it != "null" }?.let { "OD No. $it" }).joinToString(" · "), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    val items = o?.optJSONArray("items")
                    Text("${items?.length() ?: 0} item" + (o?.optDouble("total")?.takeIf { !it.isNaN() && it > 0 }?.let { " · total ${Fmt.rs(it)}" } ?: "") +
                        (o?.optDouble("advance")?.takeIf { !it.isNaN() && it > 0 }?.let { " · advance ${Fmt.rs(it)}" } ?: ""), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    Text("Naya Order khulega aur parchi se bhara milega. Order apne-aap save nahi hoga: dekh kar Order save karo khud dabao.", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp)); FButton("📒 Naya Order me bharo") {
                        com.bharti.pro.data.OrderSlip.pending = com.bharti.pro.data.OrderSlip.fromSlip(r, custs.docs, lastB64)
                        onClose(); nav.go("neworder")
                    }
                }
                else -> {
                    Text("🧾 Sale / estimate ki parchi", color = C.Text, style = MaterialTheme.typography.titleSmall)
                    Text(listOfNotNull(r.optString("customer_name").takeIf { it.isNotBlank() && it != "null" }, r.optString("mobile").takeIf { it.isNotBlank() && it != "null" },
                        r.optJSONArray("items")?.length()?.takeIf { it > 0 }?.let { "$it item" }).joinToString(" · "), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    Text("Naya Bill khulega aur parchi se bhara milega. Bill apne-aap save nahi hoga: dekh kar Save khud dabao.",
                        color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp)); FButton("🧾 Naya Bill me bharo") {
                        com.bharti.pro.data.SaleSlip.pending = com.bharti.pro.data.SaleSlip.Pre(r)
                        onClose(); nav.go("newbill")
                    }
                }
            }
            if (r != null && step == null) Text("Dusri photo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp).press { res = null; rows.clear() })
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 🎤 Bolo: phone ka bolne-se-likhna + Gemini samjhe (website smart-voice.js ka PROMPT): kharcha, kaam, dhoondo */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(nav: Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasKey by remember { mutableStateOf(Gemini.hasKey(ctx)) }
    var heard by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var res by remember { mutableStateOf<JSONObject?>(null) }
    val rows = remember { mutableStateListOf<KhRow>() }
    var kTitle by remember { mutableStateOf("") }; var kParty by remember { mutableStateOf("") }; var kDue by remember { mutableStateOf("") }

    fun understand(text: String) {
        if (text.isBlank()) return
        heard = text; err = null; res = null; rows.clear(); busy = true
        scope.launch {
            try {
                val d0 = LocalDate.now()
                val today = "TODAY: $d0 (${d0.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)})"
                val r = Gemini.ask(ctx, JSONArray().put(JSONObject().put("text", AiPrompts.VOICE + "\n" + today + "\n\nCommand: " + text)))
                when (r.optString("intent")) {
                    "kharch" -> rows.addAll(expRows(r.optJSONArray("expenses")).ifEmpty { listOf(KhRow("", text, guessCat(text), true)) })
                    "kaam" -> { val k = r.optJSONObject("kaam"); kTitle = k?.optString("title")?.takeIf { it != "null" }?.ifBlank { text } ?: text
                        kParty = k?.optString("party")?.takeIf { it != "null" } ?: ""; kDue = k?.optString("due_date")?.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) } ?: "" }
                }
                res = r
            } catch (e: Gemini.NoKey) { hasKey = false } catch (e: Exception) { err = e.message ?: "Samajh nahi aaya" } finally { busy = false }
        }
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { a ->
        val t = a.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: ""
        if (t.isNotBlank()) understand(t)
    }
    fun listen() {
        try {
            mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN").putExtra(RecognizerIntent.EXTRA_PROMPT, "Bolo, main samajh lunga"))
        } catch (_: Exception) { err = "Is phone me bolne wala system nahi mila. Neeche likh do." }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("🎤 Bolo, main samajh lunga", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Text("\"500 ka kharch chai\" · \"kal Hallmark centre se payal lani hai\" · \"सुनील की girvi\"", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            if (!hasKey) { KeyBox { hasKey = true }; Spacer(Modifier.height(20.dp)); return@Column }
            FButton(if (busy) "Samajh raha hoon…" else "🎤 Bolo", busy = busy) { listen() }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(typed, { typed = it }, "Ya yahan likho", Modifier.weight(1f))
                FButton("Aage", Modifier.weight(0.45f)) { understand(typed); typed = "" }
            }
            if (heard.isNotBlank()) Text("Suna: \"$heard\"", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            val r = res
            if (r != null) {
                Spacer(Modifier.height(10.dp))
                when (r.optString("intent")) {
                    "kharch" -> KharchEditor(rows) { onClose() }
                    "kaam" -> {
                        Text("🏪 Dukaan ka kaam", color = C.Text, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp)); FField(kTitle, { kTitle = it }, "Kaam")
                        Spacer(Modifier.height(6.dp)); FField(kParty, { kParty = it }, "Kiske saath (zaroori nahi)")
                        Spacer(Modifier.height(6.dp))
                        val opts = listOf("Aaj" to LocalDate.now().toString(), "Kal" to LocalDate.now().plusDays(1).toString(), "1 hafta" to LocalDate.now().plusDays(7).toString(), "Bina tarikh" to "")
                        FChips(opts.map { it.first } + if (kDue.isNotEmpty() && opts.none { it.second == kDue }) listOf(KaamWriter.fmtD(kDue)) else emptyList(),
                            opts.firstOrNull { it.second == kDue }?.first ?: KaamWriter.fmtD(kDue)) { l -> opts.firstOrNull { it.first == l }?.let { kDue = it.second } }
                        Spacer(Modifier.height(8.dp))
                        FButton("✓ Kaam save karo", busy = busy) {
                            if (kTitle.isBlank()) { err = "Kaam likho"; return@FButton }
                            busy = true
                            scope.launch {
                                try { KaamWriter.addShop(kTitle.trim(), kParty.trim(), kDue, "", viaVoice = true); Toast.makeText(ctx, "Kaam & Yaad me jud gaya", Toast.LENGTH_SHORT).show(); onClose() }
                                catch (e: Exception) { err = "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                            }
                        }
                    }
                    "search", "new_customer" -> {
                        Text("Grahak ki list kholta hoon, wahan naam dhoondo.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp)); FButton("Customers kholo") { onClose(); nav.go("customers") }
                    }
                    "payment" -> {
                        Text("Kisi ko paisa diya / liya: Home par Money In / Out se darj karo.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    }
                    "sale" -> {
                        val sj = com.bharti.pro.data.SaleSlip.fromVoice(r)
                        Text("🧾 Sale: " + listOfNotNull(sj.optString("customer_name").takeIf { it.isNotBlank() }, sj.optJSONArray("items")?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }).joinToString(" · "),
                            color = C.Text, style = MaterialTheme.typography.titleSmall)
                        Text("Naya Bill khulega aur boli hui sale se bhara milega. Bill apne-aap save nahi hoga: dekh kar Save khud dabao.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp)); FButton("🧾 Naya Bill me bharo") { com.bharti.pro.data.SaleSlip.pending = com.bharti.pro.data.SaleSlip.Pre(sj); onClose(); nav.go("newbill") }
                    }
                    else -> Text("Samajh nahi aaya. Dobara bolo, jaise \"500 ka kharch chai\".", color = C.Orange, style = MaterialTheme.typography.bodyMedium)
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(24.dp))
        }
    }
}
