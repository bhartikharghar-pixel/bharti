package com.bharti.pro.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bharti.pro.data.BackupWriter
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate

private const val SHOP_URL = SITE + "shop.html"

/** settings.html "Grahak ka Shopping Page": scLoad / scSave / scCount / scShareWa / scSyncAll */
@Composable
fun ShopPageCard() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var wa by remember { mutableStateOf("") }
    var mk by remember { mutableStateOf("10") }
    var name by remember { mutableStateOf("Bharti Jewellers") }
    var state by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var sync by remember { mutableStateOf(false) }
    @Suppress("UNCHECKED_CAST")
    LaunchedEffect(Unit) {
        try {
            val s = (Repo.db.collection("settings").document("shop_catalog").get().await().get("value") as? Map<String, Any?>) ?: emptyMap()
            wa = (s["whatsapp"]?.toString() ?: "").replace(Regex("^91(?=\\d{10}$)"), "")
            mk = if (s["makingPct"] == null || s["makingPct"] == "") "10" else com.bharti.pro.data.OrderWriter.jsNum(anyNum(s["makingPct"])).toString()
            name = s["shopName"]?.toString()?.ifEmpty { null } ?: "Bharti Jewellers"
        } catch (_: Exception) {}
    }
    suspend fun count() {
        state = "Gin rahe hain..."
        state = try { "✅ Page par abhi ${Repo.db.collection("catalog").get().await().size()} item dikh rahe hain." }
        catch (e: Exception) { if (e.message?.contains("PERMISSION", true) == true) "⚠️ Firebase rules abhi purane hain. Website ke Settings me diye rules Publish karo." else "Ginti nahi mili: ${e.message}" }
    }
    if (sync) WebJob("settings.html", "window.firebase && firebase.auth && firebase.auth().currentUser && typeof bjCatalogSyncAll === 'function'",
        "var r = await bjCatalogSyncAll(); if (window.BJ_CAT_STATE && window.BJ_CAT_STATE.denied) BJN.fail('Firebase rules abhi purane hain'); else BJN.done(JSON.stringify(r));") { e ->
        sync = false
        if (e != null) state = "Nahi hua: $e" else scope.launch { count() }
    }
    Glass(Modifier.fillMaxWidth()) {
        Text("🛍️ Grahak ka Shopping Page", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Ye link grahak ko bhejo: photo wale stock item, karat, wajan aur aaj ke bhav se daam (bhav × wajan + making + 3% GST). Kharid daam / HUID grahak ko nahi dikhta.",
            color = C.Text3, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        FLabel("Aapka WhatsApp number (order isi par aayega)"); FField(wa, { wa = it }, "10 ank", digitsOnly = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { FLabel("Making %"); FField(mk, { mk = it }, "10", number = true) }
            Column(Modifier.weight(2f)) { FLabel("Dukaan ka naam"); FField(name, { name = it }, "Bharti Jewellers") }
        }
        Spacer(Modifier.height(8.dp))
        FButton("Save karo", busy = busy) {
            var w = wa.filter { it.isDigit() }
            if (w.length == 12 && w.startsWith("91")) w = w.drop(2)
            if (w.length == 11 && w.startsWith("0")) w = w.drop(1)
            if (w.isNotEmpty() && w.length != 10) { state = "WhatsApp number 10 ank ka daaliye."; return@FButton }
            val m = mk.toDoubleOrNull()
            if (m == null || m < 0 || m > 50) { state = "Making % 0 se 50 ke beech daaliye."; return@FButton }
            busy = true
            scope.launch {
                try {
                    val value = linkedMapOf<String, Any?>("whatsapp" to (if (w.isNotEmpty()) "91$w" else ""), "makingPct" to com.bharti.pro.data.OrderWriter.jsNum(m),
                        "shopName" to name.trim().ifEmpty { "Bharti Jewellers" }, "city" to "Kharghar", "updatedAt" to Instant.now().toString())
                    Repo.db.collection("settings").document("shop_catalog").set(mapOf("key" to "shop_catalog", "value" to value), SetOptions.merge()).await()
                    val ok = try { OfficeWriter.pushCatalogInfo(); true } catch (_: Exception) { false }
                    android.widget.Toast.makeText(ctx, if (ok) "Save ho gaya" else "Save hua, par Firebase rules lagana baaki", android.widget.Toast.LENGTH_SHORT).show()
                    count()
                } catch (e: Exception) { state = "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(SHOP_URL, color = C.Blue, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 6.dp)) {
            Text("Link copy", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("shop", SHOP_URL))
                android.widget.Toast.makeText(ctx, "Link copy ho gaya", android.widget.Toast.LENGTH_SHORT).show()
            })
            Text("WhatsApp pe bhejo", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                val msg = "Namaste! ${name.trim().ifEmpty { "Bharti Jewellers" }} ke gehne dekhiye aur pasand aaye to WhatsApp par order kijiye:\n$SHOP_URL"
                ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/?text=" + android.net.Uri.encode(msg))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
            Text(if (sync) "Bhej rahe hain..." else "Abhi sab bhejo", color = C.Purple, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { if (!sync) { state = "Bhej rahe hain... (thoda samay lagega)"; sync = true } })
        }
        Text(state ?: "Page par kitne item hain - dekho", color = if (state == null) C.Blue else C.Text2, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 6.dp).press { if (state == null) scope.launch { count() } })
    }
}

/** settings.html Backup & Restore: exportData (JSON share) / importData (file se cloud me) */
@Composable
fun BackupCard() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<String?>(null) }
    var pendUri by remember { mutableStateOf<android.net.Uri?>(null) } // offline: badi file memory me poori nahi khulti
    // v149 (offline): password wali backup file
    var askPw by remember { mutableStateOf(false) }; var pw by remember { mutableStateOf("") }; var pwErr by remember { mutableStateOf<String?>(null) }
    fun src(u: android.net.Uri): () -> java.io.InputStream = { ctx.contentResolver.openInputStream(u) ?: throw IllegalStateException("File nahi khuli") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (com.bharti.pro.data.Cloud.OFFLINE) {
            busy = true; msg = null
            scope.launch {
                try { val a = withContext(Dispatchers.IO) { com.bharti.pro.data.Cloud.backupAsks(src(uri)) }; pendUri = uri; if (a) { pw = ""; pwErr = null; askPw = true } else pending = "" }
                catch (e: Exception) { msg = "Restore Error: ${e.message}" } finally { busy = false }
            }
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            pending = try { withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } } } catch (e: Exception) { msg = "File nahi padh paaye: ${e.message}"; null }
        }
    }
    if (askPw) AlertDialog(onDismissRequest = { if (!busy) { askPw = false; pendUri = null } }, containerColor = C.Card,
        title = { Text("Backup ka password") },
        text = { Column { Text("Is file par password laga hai. Jis password se backup bana tha wahi daalo."); Spacer(Modifier.height(8.dp)); FField(pw, { pw = it }, "Backup password", password = true)
            pwErr?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) } } },
        confirmButton = { TextButton({
            val u = pendUri; if (!busy && u != null) { busy = true; pwErr = null; scope.launch {
                try { if (withContext(Dispatchers.IO) { com.bharti.pro.data.Cloud.backupUnlock(src(u), pw) }) { askPw = false; pw = ""; pending = "" } else pwErr = "Password galat hai" }
                catch (e: Exception) { pwErr = e.message } finally { busy = false }
            } }
        }) { Text(if (busy) "Khol rahe hain..." else "Kholo", color = C.Ink) } },
        dismissButton = { TextButton({ if (!busy) { askPw = false; pendUri = null } }) { Text("Nahi", color = C.Text2) } })
    pending?.let { text ->
        AlertDialog(onDismissRequest = { pending = null }, containerColor = C.Card,
            text = { Text("⚠️ Restore: file ka saara data ${if (com.bharti.pro.data.Cloud.OFFLINE) "is phone" else "Firebase"} me chadh jayega (same id wali record us file jaisi ho jayegi). Aage badhein?") },
            confirmButton = { TextButton({
                pending = null; busy = true; msg = "Data chadha rahe hain..."
                scope.launch {
                    try { val (d, s) = pendUri?.let { u -> withContext(Dispatchers.IO) {
                        // pehle abhi ka data Downloads me, taaki galat file chadh jaye to wapas aa sakein
                        val f0 = File(ctx.cacheDir, "restore_se_pehle.json")
                        try { if ((com.bharti.pro.data.Cloud.exportFile(f0) ?: 0) > 0) com.bharti.pro.data.Cloud.saveLocal(ctx, f0) } finally { f0.delete() }
                        com.bharti.pro.data.Cloud.restore({ ctx.contentResolver.openInputStream(u) ?: throw IllegalStateException("File nahi khuli") }) { n -> msg = "Data chadha rahe hain... $n" }
                    } } ?: BackupWriter.restore(text) { n -> msg = "Data chadha rahe hain... $n" }; pendUri = null; msg = "✅ Restore ho gaya ($d record" + (if (s > 0) ", $s bina ID ke chhode" else "") + ")" }
                    catch (e: Exception) { msg = "Restore Error: ${e.message}" } finally { busy = false }
                }
            }) { Text("Haan, restore", color = C.Red) } },
            dismissButton = { TextButton({ pending = null; pendUri = null }) { Text("Nahi", color = C.Text2) } })
    }
    Glass(Modifier.fillMaxWidth()) {
        Text("💾 Backup & Restore", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Poore data (bikri, order, purana sona, cashbook, sab) ki ek file." + if (com.bharti.pro.data.Cloud.OFFLINE) "" else " Website wali file jaisi hi, dono jagah chalti hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        FButton(if (com.bharti.pro.data.Cloud.OFFLINE) "Backup file banao" else "Backup file banao (.json)", busy = busy) {
            busy = true; msg = "Backup ban raha hai..."
            scope.launch {
                try {
                    var f0 = File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "Offline_Backup_${LocalDate.now()}.json")
                    val n0 = withContext(Dispatchers.IO) { com.bharti.pro.data.Cloud.exportFile(f0) }
                    if (n0 != null && com.bharti.pro.data.Cloud.backupExt(f0) != ".json") { val x = File(f0.parentFile, f0.nameWithoutExtension + ".ssb"); x.delete(); if (f0.renameTo(x)) f0 = x }
                    val o = if (n0 != null) BackupWriter.Out("", n0, emptyList()) else BackupWriter.build { s -> msg = "Backup ban raha hai... $s" }
                    if (o.total == 0) { msg = "Backup nahi bana! Koi data nahi mila."; return@launch }
                    val f = if (n0 != null) f0 else File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "${if (com.bharti.pro.data.Cloud.OFFLINE) "Offline_" else "BhartiJewellers_Cloud"}Backup_${LocalDate.now()}.json")
                    if (n0 == null) withContext(Dispatchers.IO) { f.writeText(o.json) }
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                    val send = Intent(Intent.ACTION_SEND).setType(if (f.name.endsWith(".ssb")) "application/octet-stream" else "application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    ctx.startActivity(Intent.createChooser(send, "Backup file kahan rakhein").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    msg = if (o.failed.isNotEmpty()) "Backup bana, lekin ye hissa nahi aa paya: ${o.failed.joinToString(", ")}. Internet check karke dobara lein." else "✅ Backup taiyaar (${o.total} record)"
                } catch (e: Exception) { msg = "Backup nahi bana: ${e.message}" } finally { busy = false }
            }
        }
        Text("Restore from File", color = C.Red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 10.dp).press { if (!busy) pick.launch(arrayOf("application/json", "text/plain", "*/*")) })
        msg?.let { Text(it, color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
    }
}
