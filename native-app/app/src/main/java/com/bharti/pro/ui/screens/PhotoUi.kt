package com.bharti.pro.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.PhotoStore
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.AutoLogin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Ek photo ka dabba: chhoti jhalak (dabao = badi), 📷 Camera / 🖼 Gallery se badlo, Hatao.
 * save(dataUrl) — "" = hatao. maxW/q = website ka compress.
 */
@Composable
fun PhotoBox(label: String, thumbSrc: String, has: Boolean, canEdit: Boolean, full: suspend () -> String,
             save: (suspend (String) -> Unit)?, canRemove: Boolean = false, maxW: Int = 800, q: Int = 72, key: String = label,
             crop: Boolean = false, maxH: Int = 100000) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val thumb = remember(thumbSrc) { if (thumbSrc.startsWith("data:image")) OrderDesignStore.decode(thumbSrc) else null }
    var big by remember { mutableStateOf<ImageBitmap?>(null) }
    var showFull by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var askDel by remember { mutableStateOf(false) }
    val safe = remember(key) { key.filter { it.isLetterOrDigit() }.take(30).ifEmpty { "p" } }
    val camFile = remember(safe) { File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "ph_$safe.jpg") }
    val camUri = remember(camFile) { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", camFile) }
    var cropUri by remember { mutableStateOf<Uri?>(null) }
    var lastCam by remember { mutableStateOf(false) }
    fun putBmp(bmp: android.graphics.Bitmap) {
        val s = save ?: return
        busy = "Photo save ho rahi hai…"
        scope.launch {
            try { val d = withContext(Dispatchers.Default) { PhotoKit.dataUrl(PhotoKit.fit(bmp, maxW, maxH), q) }; s(d); big = null
                android.widget.Toast.makeText(ctx, "$label save ho gayi", android.widget.Toast.LENGTH_SHORT).show() }
            catch (e: Exception) { android.widget.Toast.makeText(ctx, "Photo save nahi hui: " + (e.message ?: ""), android.widget.Toast.LENGTH_LONG).show() } finally { busy = null }
        }
    }
    fun put(uri: Uri) {
        if (crop) { cropUri = uri; return }
        val s = save ?: return
        busy = "Photo save ho rahi hai…"
        scope.launch {
            try { val d = withContext(Dispatchers.IO) { if (maxH < 100000) PhotoKit.dataUrl(PhotoKit.fit(PhotoKit.load(ctx, uri, 4000), maxW, maxH), q) else OrderDesignStore.compress(ctx, uri, maxW, q) }; s(d); big = null
                android.widget.Toast.makeText(ctx, "$label save ho gayi", android.widget.Toast.LENGTH_SHORT).show() }
            catch (e: Exception) { android.widget.Toast.makeText(ctx, "Photo save nahi hui: " + (e.message ?: ""), android.widget.Toast.LENGTH_LONG).show() } finally { busy = null }
        }
    }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) put(camUri) }
    val gal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) put(u) }
    cropUri?.let { u -> PhotoCropDialog(u, onRetake = { cropUri = null; if (lastCam) cam.launch(camUri) else gal.launch("image/*") }) { b -> cropUri = null; if (b != null) putBmp(b) } }
    LaunchedEffect(showFull) { if (showFull && big == null) { val d = try { full() } catch (_: Exception) { "" }; big = if (d.startsWith("data:image")) OrderDesignStore.decode(d) else null } }

    if (showFull) AlertDialog(onDismissRequest = { showFull = false }, confirmButton = { TextButton({ showFull = false }) { Text("Band karo", color = C.Ink) } },
        title = { Text(label) },
        text = { val f = big ?: thumb; if (f != null) Image(f, null, Modifier.fillMaxWidth().heightIn(max = 480.dp), contentScale = ContentScale.Fit) else Text("Photo load ho rahi hai…") }, containerColor = C.Card)
    if (askDel) AlertDialog(onDismissRequest = { askDel = false },
        confirmButton = { TextButton({ askDel = false; val s = save ?: return@TextButton; busy = "Hata rahe hain…"; scope.launch { try { s("") } catch (_: Exception) {}; busy = null; big = null } }) { Text("Haan, hatao", color = C.Red) } },
        dismissButton = { TextButton({ askDel = false }) { Text("Nahi", color = C.Text2) } },
        text = { Text("Kya aap ye $label hatana chahte hain?") }, containerColor = C.Card)

    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).press { if (has) showFull = true }, contentAlignment = Alignment.Center) {
            if (thumb != null) Image(thumb, null, Modifier.size(64.dp), contentScale = ContentScale.Crop) else Text(if (has) "🖼" else "—", color = C.Text3)
        }
        Column(Modifier.weight(1f)) {
            Text(busy ?: if (has) "$label (dabao = badi)" else "$label nahi hai", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            if (canEdit && save != null && busy == null) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("📷 Camera", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { lastCam = true; cam.launch(camUri) }.padding(vertical = 4.dp))
                Text("🖼 Gallery", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { lastCam = false; gal.launch("image/*") }.padding(vertical = 4.dp))
                if (has && canRemove) Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { askDel = true }.padding(vertical = 4.dp))
            }
        }
    }
}

/** Girvi: gahne ki photo (badlo) + grahak ki photo aur KYC (dekhna) */
@Composable
fun GirviPhotoCard(l: Doc, cust: Doc?) {
    val canEdit = !Repo.isSalesman
    Column {
        PhotoBox("Gahne ki photo", PhotoStore.loanThumb(l), PhotoStore.loanHas(l), canEdit, { PhotoStore.loanFull(l) },
            { d -> if (d.isNotEmpty()) PhotoStore.setLoan(l, d) }, maxW = 750, q = 75, key = "loan" + l.str("id"))
        if (cust != null) {
            val p = PhotoStore.custPhoto(cust); val k = PhotoStore.custKyc(cust)
            if (p.isNotEmpty()) PhotoBox("Grahak ki photo", p, true, false, { p }, null, key = "cp" + cust.str("id"))
            PhotoBox("KYC (Aadhaar)", k, k.isNotEmpty(), canEdit, { k }, { d -> PhotoStore.setCust(cust, "kycPhoto", d) }, canRemove = true, key = "kyc" + cust.str("id"))
        }
    }
}

/** Grahak: photo aur KYC */
@Composable
fun CustomerPhotoCard(c: Doc) {
    val canEdit = !Repo.isSalesman
    val p = PhotoStore.custPhoto(c); val k = PhotoStore.custKyc(c)
    Column {
        PhotoBox("Grahak ki photo", p, p.isNotEmpty(), canEdit, { p }, { d -> PhotoStore.setCust(c, "photo", d) }, canRemove = true, key = "cp" + c.str("id"))
        PhotoBox("KYC (Aadhaar)", k, k.isNotEmpty(), canEdit, { k }, { d -> PhotoStore.setCust(c, "kycPhoto", d) }, canRemove = true, key = "kyc" + c.str("id"))
    }
}

/** Purchase ki photo (bill / parchi) */
@Composable
fun PurchasePhotoBox(p: Doc) {
    val img = p.str("image")
    PhotoBox("Purchase ki photo", img, img.isNotEmpty(), !Repo.isSalesman, { img }, { d -> PhotoStore.setPurchase(p, d) }, canRemove = true, key = "pu" + p.str("id"))
}

/**
 * Stock / HUID item ki photo. Save website ke db.js updateItem se hi (app ke andar chhupa page),
 * kyunki wahi photo ko 'photos' khaane me rakhta hai aur dukaan ke online catalog me bhi bhejta hai.
 */
@Composable
fun StockPhotoBox(i0: Doc) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val smPhoto by remember { Repo.setting("salesman_photo") }.collectAsStateWithLifecycle()
    val i = inv.docs.firstOrNull { it.str("_docId") == i0.str("_docId") } ?: i0
    val own = StockPhotoJs.canEdit(smPhoto)
    val has = PhotoStore.invHas(i)
    val job = remember { InvJob() }
    // photo-box.js jaisa: salesman sirf khaali gehne me photo daale; badalna / hatana malik (ya switch chalu)
    PhotoBox("Item ki photo", PhotoStore.invThumb(i), has, own || !has, { PhotoStore.invFull(i) }, { d ->
        val id = StockPhotoJs.invId(i)
        job.run(if (d.isEmpty()) StockPhotoJs.delPhoto(id, StockPhotoJs.by()) else StockPhotoJs.setPhoto(id, d, StockPhotoJs.by(), onlyIfEmpty = !own))
    }, canRemove = own, maxW = 720, maxH = 1280, q = 72, key = "inv" + i.str("id"), crop = true)
    InvJobHost(job)
}

/**
 * Website ka page app ke andar chhupa load karke ek kaam (JS) chalao. onResult(null) = ho gaya, warna galti.
 * run me BJN.done('') ya BJN.fail(msg).
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun WebJob(page: String, ready: String, run: String, onResult: (String?) -> Unit) {
    val ctx = LocalContext.current
    val url = SITE + page
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.databaseEnabled = true
            settings.userAgentString = settings.userAgentString + " BhartiJewellersApp/1.0 BhartiPro"
        }
    }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        var fired = false
        fun end(e: String?) = main.post { if (!fired) { fired = true; onResult(e) } }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun done(m: String) = end(null)
            @JavascriptInterface fun fail(m: String) = end(m.ifBlank { "Save nahi hua" })
        }, "BJN")
        var started = false
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, u: String) {
                AutoLogin.script(ctx, url)?.let { view.evaluateJavascript(it, null) }
                if (u.contains("login.html") || started) return
                started = true
                view.evaluateJavascript("""
(async function(){
  try {
    for (var i = 0; i < 90; i++) { var ok = false; try { ok = !!($ready); } catch (e) {} if (ok) break; await new Promise(function(r){ setTimeout(r, 500); }); if (i === 89) { BJN.fail('Internet / login nahi mila, dobara try karo'); return; } }
    $run
  } catch (e) { BJN.fail(String(e && e.message || e)); }
})();""", null)
            }
        }
        web.loadUrl(url)
        main.postDelayed({ end("Bahut der lag gayi, dobara try karo") }, 90_000)
        onDispose { try { web.stopLoading(); web.destroy() } catch (_: Exception) {} }
    }
    AndroidView({ web }, Modifier.fillMaxWidth().height(1.dp).alpha(0f))
}
