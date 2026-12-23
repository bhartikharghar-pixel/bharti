package com.bharti.pro.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.A4Printer
import com.bharti.pro.web.BtPrinter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * v98: settings.html ke Thermal printer, A4 WiFi printer aur WhatsApp card app me.
 * Setting wahi phone storage (WebView localStorage) me likhi jaati hai jo website likhti hai:
 * bj_thermal_v1 {paper, address, name}, bj_a4_v1 {host, port, path, name, model, duplex}, bj_wa_which (business / personal).
 * Isliye app ke saare print (website ke code se) waise hi chalte rehte hain.
 */
private val KEYS = listOf("bj_thermal_v1", "bj_a4_v1", "bj_wa_which", "bj_mic_off")

/** Website ki phone storage padho / likho (site ki ek chhoti file khol kar) */
class WebStore {
    var web: WebView? = null
    val vals = androidx.compose.runtime.mutableStateMapOf<String, String?>()
    var ready by mutableStateOf(false)
    fun set(k: String, v: String?) {
        vals[k] = v
        val js = if (v == null) "localStorage.removeItem(${JSONObject.quote(k)})" else "localStorage.setItem(${JSONObject.quote(k)}, ${JSONObject.quote(v)})"
        web?.evaluateJavascript("try { $js } catch (e) {}", null)
    }
    fun obj(k: String): JSONObject? = vals[k]?.let { try { JSONObject(it) } catch (_: Exception) { null } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun rememberWebStore(): WebStore {
    val ctx = LocalContext.current
    val st = remember { WebStore() }
    val web = remember { WebView(ctx).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true } }
    DisposableEffect(Unit) {
        st.web = web
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, u: String) {
                val js = "(function(){var o={};" + KEYS.joinToString("") { "try{o[${JSONObject.quote(it)}]=localStorage.getItem(${JSONObject.quote(it)});}catch(e){}" } + "return JSON.stringify(o);})()"
                view.evaluateJavascript(js) { r ->
                    try {
                        val o = JSONObject(JSONArray("[$r]").getString(0))
                        KEYS.forEach { k -> st.vals[k] = if (o.isNull(k)) null else o.optString(k) }
                    } catch (_: Exception) {}
                    st.ready = true
                }
            }
        }
        web.loadUrl(SITE + "lang.js")
        onDispose { st.web = null; try { web.stopLoading(); web.destroy() } catch (_: Exception) {} }
    }
    AndroidView({ web }, Modifier.fillMaxWidth().height(1.dp).alpha(0f))
    return st
}

/** Thermal (Bluetooth) printer: roll, printer chuno, test, hatao */
@Composable
fun ThermalPrinterCard(st: WebStore) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = st.obj("bj_thermal_v1") ?: JSONObject()
    val paper = if (c.optInt("paper", 58) == 80) 80 else 58
    var pick by remember { mutableStateOf<List<JSONObject>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun save(o: JSONObject) = st.set("bj_thermal_v1", o.toString())
    fun openPick() {
        when (BtPrinter.state(ctx)) {
            "nobt" -> { Toast.makeText(ctx, "Is phone me Bluetooth nahi hai", Toast.LENGTH_LONG).show(); return }
            "off" -> { Toast.makeText(ctx, "Bluetooth band hai. Pehle chalu karo.", Toast.LENGTH_LONG).show(); return }
        }
        val arr = try { JSONArray(BtPrinter.paired(ctx)) } catch (_: Exception) { JSONArray() }
        val list = (0 until arr.length()).map { arr.getJSONObject(it) }
        if (list.isEmpty()) Toast.makeText(ctx, "Koi Bluetooth printer pair nahi hai. Phone Settings > Bluetooth me printer ko Pair karo (PIN aksar 0000 ya 1234).", Toast.LENGTH_LONG).show()
        else pick = list
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) openPick() else Toast.makeText(ctx, "Printer ke liye Bluetooth ki ijazat chahiye", Toast.LENGTH_LONG).show()
    }
    fun test() {
        val addr = c.optString("address")
        if (addr.isBlank()) { Toast.makeText(ctx, "Pehle printer chuno", Toast.LENGTH_SHORT).show(); return }
        busy = true
        scope.launch {
            val w = if (paper == 80) 48 else 32
            val line = "-".repeat(w)
            val txt = "${com.bharti.pro.data.Shop.upper}\n$line\nTest print theek hai\nRoll: ${paper}mm\n$line\n\n\n\n"
            val bytes = byteArrayOf(0x1B, 0x40, 0x1B, 0x61, 0x01) + txt.toByteArray(Charsets.US_ASCII) + byteArrayOf(0x1B, 0x61, 0x00)
            val err = withContext(Dispatchers.IO) { BtPrinter.print(ctx, addr, bytes) }
            busy = false
            Toast.makeText(ctx, err ?: "Test print bhej diya", Toast.LENGTH_LONG).show()
        }
    }
    Glass(Modifier.fillMaxWidth()) {
        Text("🧾 Thermal printer (receipt)", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Repair, girvi aur parchi ki chhoti receipt Bluetooth printer (jaise VEER B41) par. Ye setting isi phone ke liye hai.",
            color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
        Text(if (!st.ready) "…" else c.optString("address").takeIf { it.isNotBlank() }?.let { "✅ Printer: ${c.optString("name")} ($it)" } ?: "⚠️ Abhi koi printer nahi chuna",
            color = C.Text2, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Text("Roll ki chaudai", color = C.Text2, style = MaterialTheme.typography.labelMedium)
        FChips(listOf("2 inch (58mm)", "3 inch (80mm)"), if (paper == 80) "3 inch (80mm)" else "2 inch (58mm)") { s ->
            val o = st.obj("bj_thermal_v1") ?: JSONObject(); o.put("paper", if (s.startsWith("3")) 80 else 58); save(o)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FButton("Printer chuno", Modifier.weight(1f)) {
                if (Build.VERSION.SDK_INT >= 31 && !BtPrinter.hasPerm(ctx)) perm.launch(Manifest.permission.BLUETOOTH_CONNECT) else openPick()
            }
            FButton("Test print", Modifier.weight(1f), busy = busy) { test() }
        }
        if (c.optString("address").isNotBlank()) Text("Printer hatao", color = C.Red, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp).press { val o = st.obj("bj_thermal_v1") ?: JSONObject(); o.remove("address"); o.remove("name"); save(o) })
        Text("Pehli baar: printer chalu karo, phone Settings > Bluetooth me Pair karo, phir yahan Printer chuno aur Test print.",
            color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
    }
    pick?.let { list ->
        AlertDialog(onDismissRequest = { pick = null }, containerColor = C.Card,
            confirmButton = { TextButton({ pick = null }) { Text("Band karo", color = C.Text2) } },
            title = { Text("Printer chuno") },
            text = {
                Column {
                    list.forEach { d ->
                        Text("${d.optString("name")}  •  ${d.optString("address")}", color = C.Text, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().press {
                                val o = st.obj("bj_thermal_v1") ?: JSONObject(); o.put("address", d.optString("address")); o.put("name", d.optString("name")); save(o)
                                pick = null; Toast.makeText(ctx, "Printer chun liya: ${d.optString("name")}", Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 10.dp))
                    }
                }
            })
    }
}

/** A4 WiFi printer (Brother): dhundo, chuno, test, hatao */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun A4PrinterCard(st: WebStore) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = st.obj("bj_a4_v1")
    var found by remember { mutableStateOf<List<JSONObject>?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    fun choose(p: JSONObject) {
        busy = "jaanch"
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                try { val (cf, info) = A4Printer.connect(ctx, A4Printer.Cfg.from(p.toString())); Triple(cf, info.model ?: "", info.mode() != null) } catch (e: Exception) { null }
            }
            busy = null
            if (res == null || !res.third) { Toast.makeText(ctx, "Printer se baat nahi hui. Printer chalu hai aur phone usi WiFi par hai?", Toast.LENGTH_LONG).show(); return@launch }
            val (cf, model, _) = res
            val o = cf.json().put("model", model).put("name", p.optString("name").ifBlank { model.ifBlank { cf.host } })
            o.put("duplex", c?.optBoolean("duplex", true) ?: true)
            st.set("bj_a4_v1", o.toString())
            found = null
            Toast.makeText(ctx, "A4 printer chun liya: ${o.optString("name")}", Toast.LENGTH_SHORT).show()
        }
    }
    fun search() {
        busy = "dhundo"
        scope.launch {
            val list = withContext(Dispatchers.IO) { try { A4Printer.discover(ctx, 7000) } catch (_: Exception) { emptyList() } }
            busy = null
            if (list.isEmpty()) Toast.makeText(ctx, "Koi printer nahi mila. Printer chalu karo aur phone usi WiFi par rakho.", Toast.LENGTH_LONG).show()
            else found = list
        }
    }
    var testWeb by remember { mutableStateOf(false) }
    Glass(Modifier.fillMaxWidth()) {
        Text("🖨 A4 printer (WiFi)", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Bill, order receipt aur Day Book bina print screen ke seedha WiFi printer (jaise Brother HL-B2080DW) se. Ye setting isi phone ke liye hai.",
            color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
        Text(if (!st.ready) "…" else c?.let { "✅ Printer: ${it.optString("name").ifBlank { it.optString("model") }} (${it.optString("host")})" } ?: "⚠️ Abhi koi A4 printer nahi chuna (print screen khulegi)",
            color = C.Text2, style = MaterialTheme.typography.bodySmall)
        if (c != null) Row(Modifier.padding(top = 6.dp)) {
            Text("Dono taraf chhapo", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(c.optBoolean("duplex", true), { v -> c.put("duplex", v); st.set("bj_a4_v1", c.toString()) })
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FButton(if (busy == "dhundo") "Dhundh raha…" else "Printer dhundo", Modifier.weight(1f), busy = busy != null) { search() }
            FButton("Test print", Modifier.weight(1f), busy = testWeb) {
                if (c == null) Toast.makeText(ctx, "Pehle printer chuno", Toast.LENGTH_SHORT).show() else testWeb = true
            }
        }
        if (c != null) Text("Printer hatao", color = C.Red, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp).press { st.set("bj_a4_v1", null) })
        Text("Pehli baar: printer chalu karo, phone aur printer ek hi WiFi par rakho, phir Printer dhundo aur apna printer chuno.",
            color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
    }
    found?.let { list ->
        AlertDialog(onDismissRequest = { found = null }, containerColor = C.Card,
            confirmButton = { TextButton({ found = null }) { Text("Band karo", color = C.Text2) } },
            title = { Text("Printer chuno") },
            text = {
                Column {
                    if (busy == "jaanch") Text("Printer se jod raha hoon…", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    list.forEach { p ->
                        Text("${p.optString("name").ifBlank { p.optString("host") }}  •  ${p.optString("host")}", color = C.Text, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().press { if (busy == null) choose(p) }.padding(vertical = 10.dp))
                    }
                }
            })
    }
    if (testWeb && c != null) A4TestPrint(c) { err ->
        testWeb = false
        Toast.makeText(ctx, err ?: "Test page printer ko bhej diya", Toast.LENGTH_LONG).show()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun A4TestPrint(cfg: JSONObject, done: (String?) -> Unit) {
    val ctx = LocalContext.current
    val web = remember { WebView(ctx).apply { settings.javaScriptEnabled = true } }
    DisposableEffect(Unit) {
        var fired = false
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, u: String) {
                if (fired) return; fired = true
                Handler(Looper.getMainLooper()).postDelayed({
                    try { A4Printer.printWebView(ctx, view, A4Printer.Cfg.from(cfg.toString()), "${com.bharti.pro.data.Shop.name} test") { err, _ -> done(err) } }
                    catch (t: Throwable) { done(t.message ?: "Print nahi hua") }
                }, 300)
            }
        }
        val html = "<html><body style='font-family:sans-serif;padding:40px'><h1>${com.bharti.pro.data.Shop.esc(com.bharti.pro.data.Shop.upper)}</h1><h2>Test print theek hai</h2><p>Printer: ${cfg.optString("name")}</p></body></html>"
        web.loadDataWithBaseURL(SITE, html, "text/html", "utf-8", null)
        onDispose { try { web.destroy() } catch (_: Exception) {} }
    }
    AndroidView({ web }, Modifier.fillMaxWidth().height(400.dp).alpha(0f))
}

/** WhatsApp: Business ya Personal (bj_wa_which) */
@Composable
fun WhatsAppCard(st: WebStore) {
    val ctx = LocalContext.current
    val cur = st.vals["bj_wa_which"] ?: ctx.getSharedPreferences("bj", android.content.Context.MODE_PRIVATE).getString("bj_wa_which", "business") ?: "business"
    Glass(Modifier.fillMaxWidth()) {
        Text("💬 WhatsApp", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Grahak ko message kaunse WhatsApp se jaye. Chuna hua WhatsApp phone me na ho to doosra khulega.",
            color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
        FChips(listOf("WhatsApp Business", "Personal WhatsApp"), if (cur == "personal") "Personal WhatsApp" else "WhatsApp Business") { s ->
            val v = if (s.startsWith("Personal")) "personal" else "business"
            st.set("bj_wa_which", v) // website ke page ke liye
            ctx.getSharedPreferences("bj", android.content.Context.MODE_PRIVATE).edit().putString("bj_wa_which", v).apply() // app ke WhatsApp button ke liye
        }
    }
}
