package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bharti.pro.web.A4Printer
import com.bharti.pro.web.AutoLogin
import com.bharti.pro.ui.theme.C
import org.json.JSONObject

/**
 * Bada (A4) print: website ka wahi page app ke andar, bina dikhe, load hota hai aur uska apna print code chalta hai
 * (Quick Book rojmel, Daybook, vyapari khaata). Print Android print / PDF se, ya Settings me chuna A4 WiFi printer seedha.
 * run = async JS, page ke data aane ke baad chalta hai; khud window.print() / bjPrintA4 bulata hai, ya BJN.fail(msg).
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PagePrintSheet(job: String, page: String, ready: String, run: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    if (com.bharti.pro.data.Cloud.OFFLINE) { // ye print website ke page se banta hai; offline me agle hisse me aayega
        androidx.compose.runtime.LaunchedEffect(Unit) { android.widget.Toast.makeText(ctx, "Ye print offline app me abhi nahi bana hai, agle APK me aayega", android.widget.Toast.LENGTH_LONG).show(); onClose() }
        return
    }
    var msg by remember { mutableStateOf("Print taiyaar ho raha hai…") }
    var err by remember { mutableStateOf(false) }
    val url = SITE + page
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.databaseEnabled = true
            settings.useWideViewPort = true; settings.loadWithOverviewMode = true
            settings.userAgentString = settings.userAgentString + " BhartiJewellersApp/1.0 BhartiPro"
        }
    }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        fun a4Cb(id: String, ok: Boolean, data: String) = main.post { web.evaluateJavascript("window.__a4Cb && window.__a4Cb(${JSONObject.quote(id)}, $ok, $data);", null) }
        fun systemPrint() = main.post {
            try {
                val pm = ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager
                pm.print(job, web.createPrintDocumentAdapter(job), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                msg = "Print screen khul gayi. Wahan printer ya \"Save as PDF\" chuno."
            } catch (e: Exception) { err = true; msg = "Print nahi hua: ${e.message}" }
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun isApp(): Boolean = true
            @JavascriptInterface fun appVersion(): String = "pro-1"
            @JavascriptInterface fun printPage() = systemPrint()
            @JavascriptInterface fun a4Supported(): Boolean = true
            @JavascriptInterface fun a4Discover(cbId: String) = a4Cb(cbId, false, JSONObject.quote("Printer Settings me chuno"))
            @JavascriptInterface fun a4Check(cfgJson: String, cbId: String) = a4Cb(cbId, false, JSONObject.quote("Printer Settings me chuno"))
            @JavascriptInterface fun a4Print(cfgJson: String, jobName: String, cbId: String) = main.post {
                msg = "A4 printer par bhej rahe hain…"
                try {
                    A4Printer.printWebView(ctx, web, A4Printer.Cfg.from(cfgJson), jobName) { e, changed ->
                        main.post { msg = if (e == null) "✅ Print printer ko chala gaya" else "Seedha print nahi hua: $e" }
                        a4Cb(cbId, e == null, if (e == null) (changed?.toString() ?: "null") else JSONObject.quote(e))
                    }
                } catch (t: Throwable) { a4Cb(cbId, false, JSONObject.quote(t.message ?: "error")) }
            }
        }, "AndroidInterface")
        web.addJavascriptInterface(object {
            @JavascriptInterface fun status(m: String) { main.post { msg = m } }
            @JavascriptInterface fun fail(m: String) { main.post { err = true; msg = m } }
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
        var started = false
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) { if (u.contains("login.html")) msg = "Login ho raha hai…" }
            override fun onPageFinished(view: WebView, u: String) {
                AutoLogin.script(ctx, url)?.let { view.evaluateJavascript(it, null) }
                if (u.contains("login.html") || started) return
                started = true
                view.evaluateJavascript("""
(async function(){
  try {
    for (var i = 0; i < 120; i++) { var ok = false; try { ok = !!($ready); } catch (e) {} if (ok) break; await new Promise(function(r){ setTimeout(r, 500); }); if (i === 119) { BJN.fail('Data nahi aaya. Internet dekh kar dobara try karo.'); return; } }
    await new Promise(function(r){ setTimeout(r, 800); });
    $run
  } catch (e) { BJN.fail('Print nahi bana: ' + (e && e.message || e)); }
})();""", null)
            }
        }
        web.loadUrl(url)
        onDispose { try { web.stopLoading(); web.destroy() } catch (_: Exception) {} }
    }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(job, color = C.Ink, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            if (!err && !msg.startsWith("✅") && !msg.startsWith("Print screen")) CircularProgressIndicator(color = C.GoldDeep, modifier = Modifier.padding(bottom = 10.dp))
            Text(msg, color = if (err) C.Red else C.Text, style = MaterialTheme.typography.bodyMedium)
            // page dikhta nahi; print ke liye WebView ka hona zaroori hai
            AndroidView({ web }, Modifier.fillMaxWidth().height(2.dp).alpha(0f))
        }
    }
}

/** Quick Book: Hindi rojmel (quick.html printBahiKhataRojmel — sirf lock hue din ka) */
@Composable
fun QuickBookPrintSheet(day: String, onClose: () -> Unit) = PagePrintSheet("Rojmel $day", "quick.html", ready =
    "typeof updateDashboardAndLogs === 'function' && document.getElementById('printBahiKhataContainer') && document.getElementById('printBahiKhataContainer').innerHTML.length > 200",
    run = """
var d = ${JSONObject.quote(day)};
document.getElementById('selectedDate').value = d;
await updateDashboardAndLogs();
if (!isDayLocked(d)) { BJN.fail('Ye din abhi lock nahi hai. Print sirf lock hue din ka hota hai, pehle Cash Milan karke din lock karo.'); return; }
BJN.status('Print screen khul rahi hai…');
doPrintRojmel();
""", onClose = onClose)

/** Daybook (daybook.html renderDaybook + print) */
@Composable
fun DaybookPrintSheet(day: String, onClose: () -> Unit) = PagePrintSheet("Daybook $day", "daybook.html", ready =
    "typeof renderDaybook === 'function' && document.getElementById('daybookDate') && document.getElementById('daybookDate').value",
    run = """
document.getElementById('daybookDate').value = ${JSONObject.quote(day)};
await renderDaybook();
await new Promise(function(r){ setTimeout(r, 600); });
BJN.status('Print screen khul rahi hai…');
window.print();
""", onClose = onClose)

/** Vyapari ka paper khaata (merchants.html generateReport → openStatement → printStatement) */
@Composable
fun MerchantKhataPrintSheet(merchantId: String, name: String, onClose: () -> Unit) = PagePrintSheet("Khaata $name", "merchants.html", ready =
    "typeof generateReport === 'function' && typeof allMerchants !== 'undefined' && allMerchants.length > 0",
    run = """
window._khView = null;
await generateReport(${JSONObject.quote(merchantId)});
for (var k = 0; k < 40 && !window._khView; k++) await new Promise(function(r){ setTimeout(r, 300); });
if (!window._khView) { BJN.fail('Khaata nahi khula'); return; }
openStatement();
BJN.status('Print screen khul rahi hai…');
printStatement();
""", onClose = onClose)
