package com.bharti.pro.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.BillFormat
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import com.bharti.pro.ui.components.press
import kotlinx.coroutines.launch

/** Settings > Bill Print Format (settings.html bfInit / bfCollect / bfSave / bfReset) */
@Suppress("UNCHECKED_CAST")
@Composable
fun BillFormatScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fmt by remember { mutableStateOf<LinkedHashMap<String, Any?>?>(null) }
    var tab by remember { mutableStateOf("Sona") }
    var busy by remember { mutableStateOf(false) }
    var askReset by remember { mutableStateOf(false) }
    var ver by remember { mutableStateOf(0) }   // form dobara bharne ke liye
    // form ki values (string / bool), key = "gold.title", "common.gstin" ...
    val vals = remember { mutableStateMapOf<String, String>() }
    val flags = remember { mutableStateMapOf<String, Boolean>() }

    fun fill(f: Map<String, Any?>) {
        vals.clear(); flags.clear()
        val c = f["common"] as Map<String, Any?>
        listOf("logoTop", "logoSub", "gstin", "gstType", "mobile", "cityPin", "state", "signLabel", "tcSideText", "address", "reviewUrl").forEach { vals["common.$it"] = c[it]?.toString() ?: "" }
        vals["common.tcList"] = ((c["tcList"] as? List<*>) ?: emptyList<Any>()).joinToString("\n")
        val ot = com.bharti.pro.data.OrderTerms.of(c) // v185
        vals["common.orderTcList"] = ot.list.joinToString("\n"); vals["common.orderCancelPct"] = ot.pctText; flags["common.orderTcPage"] = ot.page
        flags["common.showReviewQr"] = c["showReviewQr"] != false; flags["common.reviewInWa"] = c["reviewInWa"] != false
        for (m in listOf("gold", "silver")) {
            val F = f[m] as Map<String, Any?>
            vals["$m.title"] = F["title"]?.toString() ?: ""; vals["$m.hsn"] = F["hsn"]?.toString() ?: ""
            vals["$m.purityMode"] = F["purityMode"]?.toString() ?: "simple"; vals["$m.rateUnit"] = F["rateUnit"]?.toString() ?: "g"
            vals["$m.wtDec"] = if ((F["wtDec"]?.toString() ?: "3").startsWith("2")) "2" else "3"; vals["$m.makingMode"] = F["makingMode"]?.toString() ?: "both"
            val cols = (F["cols"] as? Map<String, Any?>) ?: emptyMap()
            BillFormat.COLS.forEach { (k, _) -> flags["$m.cols.$k"] = cols[k] != false }
            listOf("showBarcode", "showUrd", "tcPage").forEach { flags["$m.$it"] = F[it] == true }
        }
        ver++
    }
    fun collect(): Map<String, Any?> {
        val f = BillFormat.merge(fmt ?: BillFormat.defaults(), null)
        val c = LinkedHashMap(f["common"] as Map<String, Any?>)
        listOf("logoTop", "logoSub", "gstin", "gstType", "mobile", "cityPin", "state", "signLabel", "tcSideText", "address").forEach { c[it] = vals["common.$it"] ?: "" }
        c["reviewUrl"] = (vals["common.reviewUrl"] ?: "").trim()
        c["showReviewQr"] = flags["common.showReviewQr"] == true; c["reviewInWa"] = flags["common.reviewInWa"] == true
        c["tcList"] = (vals["common.tcList"] ?: "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        c["orderTcList"] = (vals["common.orderTcList"] ?: "").split("\n").map { it.trim() }.filter { it.isNotEmpty() } // v185
        c["orderCancelPct"] = com.bharti.pro.data.OrderWriter.jsNum((vals["common.orderCancelPct"] ?: "").trim().toDoubleOrNull()?.takeIf { it in 0.0..100.0 } ?: 10.0)
        c["orderTcPage"] = flags["common.orderTcPage"] == true
        f["common"] = c
        for (m in listOf("gold", "silver")) {
            val F = LinkedHashMap(f[m] as Map<String, Any?>)
            F["title"] = (vals["$m.title"] ?: "").trim().ifEmpty { F["title"] }
            F["hsn"] = (vals["$m.hsn"] ?: "").trim()
            F["purityMode"] = vals["$m.purityMode"]; F["rateUnit"] = vals["$m.rateUnit"]; F["wtDec"] = (vals["$m.wtDec"] ?: "3").toLong(); F["makingMode"] = vals["$m.makingMode"]
            F["cols"] = LinkedHashMap<String, Any?>().also { cm -> BillFormat.COLS.forEach { (k, _) -> cm[k] = flags["$m.cols.$k"] == true } }
            listOf("showBarcode", "showUrd", "tcPage").forEach { F[it] = flags["$m.$it"] == true }
            f[m] = F
        }
        return f
    }
    LaunchedEffect(Unit) { val f = BillFormat.load(); fmt = f; fill(f) }

    if (askReset) AlertDialog(onDismissRequest = { askReset = false },
        confirmButton = { TextButton({ askReset = false; fill(BillFormat.defaults()); android.widget.Toast.makeText(ctx, "Default bhar diya - Save dabao", android.widget.Toast.LENGTH_SHORT).show() }) { Text("Haan", color = C.Ink) } },
        dismissButton = { TextButton({ askReset = false }) { Text("Nahi", color = C.Text2) } },
        text = { Text("Bill ka format shuruaati (default) par wapas karein? Abhi ke badlaav hat jayenge (Save dabane par).") }, containerColor = C.Card)

    @Composable
    fun Txt(key: String, label: String, lines: Int = 1) {
        OutlinedTextField(vals[key] ?: "", { vals[key] = it }, label = { Text(label) }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            singleLine = lines == 1, minLines = lines, textStyle = MaterialTheme.typography.bodyMedium)
    }
    @Composable
    fun Chk(key: String, label: String) {
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(flags[key] == true, { flags[key] = it }); Text(label, color = C.Text, style = MaterialTheme.typography.bodyMedium) }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Bill Print Format", "Bill par kya aur kaise chhape", onBack = nav::back)
            if (fmt == null) { ShimmerList(); return@Column }
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Seg(listOf("Sona", "Chaandi", "Dukaan / T&C"), tab, { tab = it })
                androidx.compose.runtime.key(ver) {
                    if (tab == "Dukaan / T&C") Glass(Modifier.fillMaxWidth()) {
                        Txt("common.logoTop", "Naam (bada)"); Txt("common.logoSub", "Naam ke neeche")
                        Txt("common.gstin", "GSTIN"); Txt("common.gstType", "GST Type")
                        Txt("common.mobile", "Dukaan mobile (khali = na chhape)"); Txt("common.cityPin", "City & Pin")
                        Txt("common.state", "State & Code"); Txt("common.signLabel", "Neeche sign ki jagah"); Txt("common.tcSideText", "T&C panne ki side patti")
                        Txt("common.address", "Pata (har line nayi line me)", 3)
                        Spacer(Modifier.height(6.dp))
                        FLabel("Google rating (review) link")
                        Txt("common.reviewUrl", "Review link (https://g.page/r/.../review)")
                        Chk("common.showReviewQr", "Bill pe rating ka QR chhape"); Chk("common.reviewInWa", "Customer ke WhatsApp message me link bheje")
                        Txt("common.tcList", "Terms & Conditions (har sharat nayi line me)", 8)
                        Spacer(Modifier.height(6.dp))
                        FLabel("Order receipt ke niyam (doosra panna)")
                        Chk("common.orderTcPage", "Order receipt ke peeche niyam chhape")
                        Txt("common.orderCancelPct", "Cancel charge (order ki rakam ka %)")
                        Txt("common.orderTcList", "Order ke niyam (har niyam nayi line me, {pct} = upar wala %)", 8)
                    } else {
                        val m = if (tab == "Sona") "gold" else "silver"
                        Glass(Modifier.fillMaxWidth()) {
                            Txt("$m.title", "Bill ka naam"); Txt("$m.hsn", "HSN code (item me na ho to)")
                            Spacer(Modifier.height(6.dp))
                            FLabel("Purity kaise dikhe")
                            val pm = listOf("asis" to "Jaisi item me hai", "simple" to if (m == "silver") "Sirf \"Silver\"" else "Sirf karat (22K)", "hide" to "Na dikhaye")
                            FChips(pm.map { it.second }, pm.firstOrNull { it.first == vals["$m.purityMode"] }?.second ?: "", scroll = true) { s -> vals["$m.purityMode"] = pm.first { it.second == s }.first }
                            Spacer(Modifier.height(8.dp))
                            FLabel("Kaunse column chhapne hain")
                            BillFormat.COLS.chunked(2).forEach { row -> Row { row.forEach { (k, l) -> Row(Modifier.weight(1f)) { Chk("$m.cols.$k", l) } } } }
                            Spacer(Modifier.height(8.dp))
                            FLabel("Rate kaise")
                            FChips(listOf("Per gram", "Per kg"), if (vals["$m.rateUnit"] == "kg") "Per kg" else "Per gram") { vals["$m.rateUnit"] = if (it == "Per kg") "kg" else "g" }
                            Spacer(Modifier.height(6.dp))
                            FLabel("Wazan")
                            FChips(listOf("0.000 (3)", "0.00 (2)"), if (vals["$m.wtDec"] == "2") "0.00 (2)" else "0.000 (3)") { vals["$m.wtDec"] = if (it.startsWith("0.00 ")) "2" else "3" }
                            Spacer(Modifier.height(6.dp))
                            FLabel("Making kaise")
                            val mm = listOf("both" to "% / per g aur ₹ dono", "amt" to "Sirf ₹", "hide" to "Na dikhaye")
                            FChips(mm.map { it.second }, mm.firstOrNull { it.first == vals["$m.makingMode"] }?.second ?: "", scroll = true) { s -> vals["$m.makingMode"] = mm.first { it.second == s }.first }
                            Spacer(Modifier.height(8.dp))
                            FLabel("Aur")
                            Chk("$m.showBarcode", "Item ke neeche barcode"); Chk("$m.showUrd", "Purana sona (URD) ka hissa"); Chk("$m.tcPage", "Terms & Conditions ka doosra panna")
                        }
                    }
                }
                FButton("Bill format save karo", busy = busy) {
                    busy = true
                    scope.launch {
                        try { val f = collect(); BillFormat.save(f); fmt = BillFormat.merge(BillFormat.defaults(), f); android.widget.Toast.makeText(ctx, "Bill format save ho gaya", android.widget.Toast.LENGTH_SHORT).show() }
                        catch (e: Exception) { android.widget.Toast.makeText(ctx, "Save nahi hua: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() } finally { busy = false }
                    }
                }
                Text("↺ Default par wapas", color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.press { askReset = true }.padding(4.dp))
                Text("Bill ka namuna: kisi bhi bill par Print dabao, naya format wahi lag jayega.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
