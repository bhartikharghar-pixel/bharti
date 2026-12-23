package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.BtPrinter
import org.json.JSONArray
import org.json.JSONObject

/** Firestore record -> JSON text (JS me data dene ke liye) */
fun jsJson(v: Any?): String = jsVal(v).let { if (it is JSONObject || it is JSONArray) it.toString() else JSONObject.wrap(it)?.toString() ?: "null" }
private fun jsVal(v: Any?): Any? = when (v) {
    null -> JSONObject.NULL
    is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> if (k != null && !k.toString().startsWith("_")) o.put(k.toString(), jsVal(x)) } }
    is List<*> -> JSONArray().also { a -> v.forEach { a.put(jsVal(it)) } }
    is com.google.firebase.Timestamp -> java.time.Instant.ofEpochMilli(v.toDate().time).toString()
    is Number, is Boolean, is String -> v
    else -> v.toString()
}

/**
 * Thermal receipt (58/80mm Bluetooth, jaise VEER): website ka hi thermal-print.js (BJThermal) app ke andar.
 * specJs = JS jo `T` (BJThermal) se { title, blocks, footer } banata hai — website ke code se hubahu.
 * Upar parchi ki jhalak, "Printer par chhapo" (printer pehli baar chunna, website wali setting yaad), "Normal print / PDF".
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThermalPrintSheet(job: String, specJs: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val fmt by remember { Repo.setting("bill_print_format") }.collectAsStateWithLifecycle()
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            setBackgroundColor(android.graphics.Color.WHITE)
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> web.evaluateJavascript("window.__btPerm && window.__btPerm($ok);", null) }
    DisposableEffect(Unit) { onDispose { try { web.destroy() } catch (_: Exception) {} } }
    LaunchedEffect(fmt, com.bharti.pro.data.Shop.p) {
        val main = Handler(Looper.getMainLooper())
        web.addJavascriptInterface(object {
            @JavascriptInterface fun btState(): String = BtPrinter.state(ctx)
            @JavascriptInterface fun btAskPerm() { main.post { if (Build.VERSION.SDK_INT >= 31) perm.launch(Manifest.permission.BLUETOOTH_CONNECT) else web.evaluateJavascript("window.__btPerm && window.__btPerm(true);", null) } }
            @JavascriptInterface fun btPaired(): String = BtPrinter.paired(ctx)
            @JavascriptInterface fun btPrint(address: String, b64: String, cbId: String) {
                Thread {
                    val err = try { BtPrinter.print(ctx, address, Base64.decode(b64, Base64.DEFAULT)) } catch (e: Exception) { e.message ?: "error" }
                    main.post { web.evaluateJavascript("window.__btPrintDone && window.__btPrintDone(${JSONObject.quote(cbId)}, ${err == null}, ${JSONObject.quote(err ?: "")});", null) }
                }.start()
            }
        }, "AndroidInterface")
        web.addJavascriptInterface(object {
            @JavascriptInterface fun ready() { main.post { ready = true } }
            @JavascriptInterface fun done() { main.post { busy = false } }
            @JavascriptInterface fun fail(m: String) { main.post { busy = false; Toast.makeText(ctx, "Parchi nahi bani: $m", Toast.LENGTH_LONG).show() } }
        }, "BJN")
        web.webChromeClient = object : WebChromeClient() {
            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult): Boolean {
                android.app.AlertDialog.Builder(ctx).setMessage(message).setPositiveButton("OK") { _, _ -> result.confirm() }.setOnCancelListener { result.confirm() }.show(); return true
            }
            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult): Boolean {
                android.app.AlertDialog.Builder(ctx).setMessage(message).setPositiveButton("OK") { _, _ -> result.confirm() }
                    .setNegativeButton("Cancel") { _, _ -> result.cancel() }.setOnCancelListener { result.cancel() }.show(); return true
            }
        }
        val fmtJ = com.bharti.pro.data.Shop.fmt(fmt)?.let { jsJson(it) } ?: "null"
        val html = """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<script>window.getSetting = async function(k){ return k === 'bill_print_format' ? $fmtJ : null; };</script>
<script src="thermal-print.js?v=5"></script>
<style>body{margin:0;background:#eee;text-align:center}img{width:100%;max-width:384px;background:#fff;box-shadow:0 1px 4px rgba(0,0,0,.2)}@media print{body{background:#fff}img{max-width:58mm;box-shadow:none}}</style>
</head><body><img id="pv">
<script>
window.__spec = async function(){ var T = window.BJThermal; $specJs };
// thermal-print.js buildBlocks jaisa: dukaan ka naam + title + blocks + footer, phir canvas (sirf jhalak ke liye)
async function pvBlocks(r){
  var c = {}; try { var f = await getSetting('bill_print_format'); c = (f && f.common) || {}; } catch(e) {}
  var name = ${if (com.bharti.pro.data.Cloud.OFFLINE) "((c.logoTop || '') + ' ' + (c.logoSub || '')).trim()" else "((c.logoTop || 'भारती') + ' ' + (c.logoSub || 'ज्वेलर्स')).trim()"};
  var addr = c.address !== undefined ? c.address : 'प्लॉट नं.डी ५६, गोखले स्कुल समोर,\nसेक्टर १२, खारघर, नवी मुंबई ४१०२१०.';
  var head = [{ t: 'center', text: name, b: true, s: 1.5 }];
  if (c.logoImg) head.unshift({ t: 'img', src: c.logoImg, w: 0.5, h: 0.3 });
  if (addr) head.push({ t: 'center', text: String(addr).trim().replace(/,?\s*\n+\s*/g, ', '), s: 0.8 });
  if (c.mobile) head.push({ t: 'center', text: 'Mob: ' + c.mobile, s: 0.85 });
  head.push({ t: 'line2' });
  if (r.title) { head.push({ t: 'center', text: r.title, b: true, s: 1.15 }); head.push({ t: 'line' }); }
  var all = head.concat(r.blocks || [], [{ t: 'line' }, { t: 'center', text: r.footer || 'धन्यवाद! Receipt sambhal ke rakhein.', s: 0.85 }, { t: 'gap', h: 6 }]);
  for (var b of all) if (b && b.t === 'img' && b.src && !b._img) b._img = await new Promise(function(res){ var i = new Image(); i.onload = function(){ res(i); }; i.onerror = function(){ res(null); }; i.src = b.src; });
  return all;
}
window.bjDoPrint = async function(){ try { await BJThermal.print(await window.__spec()); } catch(e) { alert('Print nahi hua: ' + (e && e.message || e)); } BJN.done(); };
(async function(){
  try { var r = await window.__spec(); document.getElementById('pv').src = BJThermal.render(await pvBlocks(r)).toDataURL('image/png'); BJN.ready(); }
  catch (e) { BJN.fail(String(e && e.message || e)); }
})();
</script></body></html>"""
        web.webViewClient = WebViewClient()
        web.loadDataWithBaseURL(SITE, html, "text/html", "utf-8", null)
    }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 14.dp).navigationBarsPadding()) {
            Text(job, color = C.Ink, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            AndroidView({ web }, Modifier.fillMaxWidth().height(440.dp).background(Color(0xFFEEEEEE)))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FButton(if (busy) "Chhap rahi…" else "🖨 Printer par chhapo", Modifier.weight(1.3f), busy = busy) { if (ready) { busy = true; web.evaluateJavascript("bjDoPrint()", null) } }
                FButton("Normal print / PDF", Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) {
                    if (!ready) return@FButton
                    try {
                        val pm = ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager
                        pm.print(job, web.createPrintDocumentAdapter(job), PrintAttributes.Builder().build())
                    } catch (e: Exception) { Toast.makeText(ctx, "Print nahi hua: ${e.message}", Toast.LENGTH_LONG).show() }
                }
            }
            Text("Printer badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(vertical = 10.dp).press { web.evaluateJavascript("BJThermal.forget && BJThermal.forget(); bjDoPrint()", null); busy = true })
        }
    }
}

/** WhatsApp par sandesh (bjWaOpen jaisa) */
fun openWhatsApp(ctx: Context, mobile: String, msg: String) {
    var p = mobile.filter { it.isDigit() }
    if (p.length == 10) p = "91$p"
    // v98: Settings ki pasand (WhatsApp Business / Personal) pehle, na ho to doosra, phir koi bhi
    val first = if (ctx.getSharedPreferences("bj", Context.MODE_PRIVATE).getString("bj_wa_which", "business") == "personal") "com.whatsapp" else "com.whatsapp.w4b"
    val uri = Uri.parse("https://wa.me/$p?text=" + Uri.encode(msg))
    for (pkg in listOf(first, if (first == "com.whatsapp") "com.whatsapp.w4b" else "com.whatsapp", null)) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { if (pkg != null) setPackage(pkg) }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        catch (_: Exception) {}
    }
    Toast.makeText(ctx, "WhatsApp nahi khula", Toast.LENGTH_SHORT).show()
}
