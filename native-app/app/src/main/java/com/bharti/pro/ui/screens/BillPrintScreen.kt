package com.bharti.pro.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.print.BjPdfMaker
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.A4Printer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Firestore ka record -> JSON (Timestamp ko ISO text) */
private fun toJson(v: Any?): Any? = when (v) {
    null -> JSONObject.NULL
    is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> if (k != null && k != "_docId") o.put(k.toString(), toJson(x)) } }
    is List<*> -> JSONArray().also { a -> v.forEach { a.put(toJson(it)) } }
    is com.google.firebase.Timestamp -> java.time.Instant.ofEpochMilli(v.toDate().time).toString()
    is Number, is Boolean, is String -> v
    else -> v.toString()
}

/**
 * Bill print: website ka hi bill-print.js (Settings > Bill Print Format) — A4 bill bilkul website jaisa.
 * Print (Android print screen / PDF save), seedha A4 WiFi printer (Settings me chuna ho), WhatsApp par PDF.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BillPrintScreen(nav: Nav, saleDocId: String) {
    val ctx = LocalContext.current
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val fmt by remember { Repo.setting("bill_print_format") }.collectAsStateWithLifecycle()
    val sale = sales.docs.firstOrNull { it.str("_docId") == saleDocId }
    val cust = sale?.let { s -> custs.docs.firstOrNull { it.str("id") == s.str("customerId") } }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var a4 by remember { mutableStateOf<String?>(null) }
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            setBackgroundColor(android.graphics.Color.WHITE)
        }
    }
    DisposableEffect(Unit) { onDispose { try { web.destroy() } catch (_: Exception) {} } }
    val inv = sale?.let { it.str("invoiceNo").ifEmpty { it.str("billNo") } } ?: ""
    val job = "Bill $inv".trim()

    // Bill banao (sale + grahak + format aate hi)
    val key = listOf(com.bharti.pro.data.Shop.p.hashCode(), sale?.hashCode(), cust?.hashCode(), fmt?.hashCode(), sales.loading, custs.loading)
    androidx.compose.runtime.LaunchedEffect(key) {
        if (sale == null || sales.loading || custs.loading) return@LaunchedEffect
        ready = false
        val c: Doc = cust ?: mapOf("name" to "Customer", "mobile" to "", "city" to "")
        val saleJ = (toJson(sale) as JSONObject).toString()
        val custJ = (toJson(c) as JSONObject).toString()
        val fmtJ = com.bharti.pro.data.Shop.fmt(fmt)?.let { toJson(it).toString() } ?: "null"
        web.addJavascriptInterface(object {
            @JavascriptInterface fun done(ok: Boolean, a4cfg: String?) {
                Handler(Looper.getMainLooper()).post { ready = ok; a4 = a4cfg?.takeIf { it.isNotBlank() && it != "null" } }
            }
            @JavascriptInterface fun fail(msg: String) { Handler(Looper.getMainLooper()).post { Toast.makeText(ctx, "Bill nahi bana: $msg", Toast.LENGTH_LONG).show() } }
        }, "BJN")
        val html = """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=820">
<script>window.getSetting = async function(k){ return k === 'bill_print_format' ? $fmtJ : null; };</script>
<script src="qrcode-gen.js?v=1"></script><script src="bill-print.js?v=6"></script>
</head><body style="margin:0;background:#fff">
<div id="bjBillArea" style="display:block"></div>
<script>
(async function(){
  try {
    var st = document.createElement('style'); st.textContent = window.billPrintCss; document.head.appendChild(st);
    var sale = $saleJ, cust = $custJ;
    var f = await loadBillFormat(true);
    var a = document.getElementById('bjBillArea');
    a.innerHTML = buildBillHtml(sale, cust, f, { isGst: sale.isGstBill !== false });
    a.style.display = 'block';
    var cfg = null; try { cfg = localStorage.getItem('bj_a4_v1'); } catch(e) {}
    BJN.done(true, cfg);
  } catch (e) { BJN.fail(String(e && e.message || e)); }
})();
</script></body></html>"""
        web.webViewClient = WebViewClient()
        web.loadDataWithBaseURL(SITE, html, "text/html", "utf-8", null)
    }

    fun systemPrint() {
        try {
            val pm = ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager
            pm.print(job.ifBlank { com.bharti.pro.data.Shop.name }, web.createPrintDocumentAdapter(job.ifBlank { "Bill" }),
                PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
        } catch (e: Exception) { Toast.makeText(ctx, "Print nahi hua: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    fun directA4() {
        val cfg = a4 ?: return systemPrint()
        busy = "a4"
        try {
            A4Printer.printWebView(ctx, web, A4Printer.Cfg.from(cfg), job) { err, _ ->
                Handler(Looper.getMainLooper()).post {
                    busy = null
                    if (err == null) Toast.makeText(ctx, "✅ Print printer ko chala gaya", Toast.LENGTH_SHORT).show()
                    else { Toast.makeText(ctx, "⚠️ Seedha print nahi hua: $err — print screen khol rahe hain", Toast.LENGTH_LONG).show(); systemPrint() }
                }
            }
        } catch (e: Exception) { busy = null; systemPrint() }
    }

    fun sharePdf() {
        busy = "pdf"
        try {
            val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
            val out = File(dir, "Bill_${inv.ifBlank { "Bill" }.replace(Regex("[^A-Za-z0-9_-]"), "_")}.pdf")
            out.delete()
            val attrs = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setResolution(PrintAttributes.Resolution("bj", "bj", 300, 300))
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build()
            BjPdfMaker.make(web.createPrintDocumentAdapter(job), attrs, out) { f, e ->
                Handler(Looper.getMainLooper()).post {
                    busy = null
                    if (f == null) { Toast.makeText(ctx, e ?: "PDF nahi bana", Toast.LENGTH_LONG).show(); return@post }
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                    val mob = cust?.str("mobile")?.filter { it.isDigit() }?.takeLast(10) ?: ""
                    val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                        .putExtra(Intent.EXTRA_TEXT, "${com.bharti.pro.data.Shop.name} - Bill $inv").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (mob.length == 10) send.putExtra("jid", "91$mob@s.whatsapp.net")
                    ctx.startActivity(Intent.createChooser(send, "Bill bhejo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        } catch (e: Exception) { busy = null; Toast.makeText(ctx, "PDF nahi bana: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Bill print", inv.ifBlank { null }, onBack = nav::back)
            Box(Modifier.weight(1f).fillMaxWidth().background(Color.White)) {
                AndroidView({ web }, Modifier.fillMaxSize())
                if (!ready) Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
                    if (sale == null && !sales.loading) Text("Bill nahi mila", color = C.Text2)
                    else CircularProgressIndicator(color = C.Gold)
                }
            }
            Row(Modifier.fillMaxWidth().background(C.Card).navigationBarsPadding().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FButton("Print", Modifier.weight(1f)) { if (ready) systemPrint() }
                if (a4 != null) FButton(if (busy == "a4") "Bhej rahe…" else "A4 printer", Modifier.weight(1f), busy = busy == "a4") { if (ready) directA4() }
                FButton("WhatsApp PDF", Modifier.weight(1f), brush = C.greenBrush, textColor = Color.White, busy = busy == "pdf") { if (ready) sharePdf() }
            }
            if (ready) Text("Format badalna: Settings > Bill Print Format", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
        }
    }
}
