package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StockOps
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private class StockAsk(val text: String, val act: suspend () -> String)

/** inventory.html: Quick Remove, Restore Stock, Barcode Tracking */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockToolsSheet(inv: List<Doc>, startTab: String = "Nikalo", trackCode: String = "", onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratesRaw by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val rates = ratesRaw as? Map<*, *>
    var tab by remember { mutableStateOf(startTab) }
    var silver by remember { mutableStateOf(false) }
    var loose by remember { mutableStateOf(true) }
    var q by remember { mutableStateOf(trackCode) }
    val picked = remember { mutableStateListOf<String>() }
    val wt = remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val pcs = remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var ask by remember { mutableStateOf<StockAsk?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    fun idOf(d: Doc) = d.str("_docId").ifEmpty { d.str("id") }

    ask?.let { a ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({
                ask = null; busy = true; err = null
                scope.launch {
                    try { android.widget.Toast.makeText(ctx, a.act(), android.widget.Toast.LENGTH_SHORT).show(); picked.clear() }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }) { Text("Haan", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Pakka?") }, text = { Text(a.text) }, containerColor = C.Card)
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Stock ke kaam", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Seg(listOf("Nikalo", "Wapas", "Track"), tab, { tab = it; picked.clear(); err = null })
            Spacer(Modifier.height(10.dp))
            when (tab) {
                "Nikalo" -> {
                    FChips(listOf("Sona", "Chaandi"), if (silver) "Chaandi" else "Sona") { silver = it == "Chaandi"; picked.clear() }
                    Spacer(Modifier.height(6.dp))
                    FChips(listOf("Loose maal", "Tag wala"), if (loose) "Loose maal" else "Tag wala") { loose = it == "Loose maal"; picked.clear() }
                    Spacer(Modifier.height(8.dp))
                    val base = inv.filter { it.str("status") == "stock" && Calc.isSilver(it) == silver }
                    if (loose) {
                        val list = base.filter { StockOps.isLoose(it) }
                        if (list.isEmpty()) Text("Koi loose maal nahi mila", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        list.forEach { d ->
                            val id = idOf(d)
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(d.str("subFolder").ifBlank { d.str("category") }, color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("${d.str("category")} • ${d.str("purity")} • ${Fmt.wt(d.num("grossWt").takeIf { it != 0.0 } ?: d.num("weight"))} (${d.num("pieces").toInt()} pcs)", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FField(pcs.value[id] ?: "", { v -> pcs.value = pcs.value + (id to v) }, "Pcs", Modifier.weight(0.7f), digitsOnly = true)
                                    Spacer(Modifier.width(6.dp))
                                    FField(wt.value[id] ?: "", { v -> wt.value = wt.value + (id to v) }, "Ghatao g", Modifier.weight(1f), number = true)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Nikalo", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                                        val w = (wt.value[id] ?: "").toDoubleOrNull() ?: 0.0; val p = (pcs.value[id] ?: "").toIntOrNull() ?: 0
                                        if (w <= 0 && p <= 0) { err = "Pehle wajan ya pieces likho"; return@press }
                                        ask = StockAsk("${d.str("category")} me se ${w} g aur $p pcs nikalein?") {
                                            StockOps.removeLoose(d, w, p, rates); wt.value = wt.value - id; pcs.value = pcs.value - id; "Stock nikal gaya"
                                        }
                                    })
                                }
                            }
                        }
                    } else {
                        SearchBox(q, { q = it }, "Barcode ya naam")
                        val t = q.trim().uppercase()
                        val list = base.filter { !StockOps.isLoose(it) && it.str("category") != "MIX" && (t.isEmpty() || it.str("barcode").uppercase().contains(t) || it.str("name").uppercase().contains(t)) }.take(300)
                        list.forEach { d -> PickRow(d, idOf(d) in picked) { on -> if (on) picked.add(idOf(d)) else picked.remove(idOf(d)) } }
                        Spacer(Modifier.height(8.dp))
                        FButton("${picked.size} item nikalo", busy = busy) {
                            val sel = inv.filter { idOf(it) in picked }
                            if (sel.isEmpty()) { err = "Koi item nahi chuna"; return@FButton }
                            ask = StockAsk("In ${sel.size} item ko stock se nikalein?") { StockOps.removeTagged(sel); "${sel.size} tag nikal gaye" }
                        }
                    }
                }
                "Wapas" -> {
                    Text("Hataya ya extracted maal wapas Active Stock me", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    SearchBox(q, { q = it }, "Barcode, category ya naam")
                    val t = q.trim().uppercase()
                    val list = inv.filter { (it.str("status") == "removed" || it.str("status") == "extracted") &&
                        (t.isEmpty() || it.str("barcode").uppercase().contains(t) || it.str("category").uppercase().contains(t) || it.str("name").uppercase().contains(t)) }
                        .sortedByDescending { it.str("removeDate") }.take(300)
                    if (list.isEmpty()) Text("Hataya hua maal nahi mila", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    list.forEach { d -> PickRow(d, idOf(d) in picked) { on -> if (on) picked.add(idOf(d)) else picked.remove(idOf(d)) } }
                    Spacer(Modifier.height(8.dp))
                    FButton("${picked.size} item wapas stock me", busy = busy) {
                        val sel = inv.filter { idOf(it) in picked }
                        if (sel.isEmpty()) { err = "Kam se kam ek item chuno"; return@FButton }
                        ask = StockAsk("In ${sel.size} item ko wapas Active Stock me laayein?") { StockOps.restore(sel); "Stock wapas aa gaya" }
                    }
                }
                else -> TrackPanel(inv, q) { q = it }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PickRow(d: Doc, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().press { onChange(!on) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, { onChange(it) })
        Column(Modifier.weight(1f)) {
            Text(StockOps.cleanBarcode(d.str("barcode")), color = C.Text, style = MaterialTheme.typography.titleSmall)
            Text("${d.str("category")} • ${d.str("purity")} • ${Fmt.wt(d.num("grossWt").takeIf { it != 0.0 } ?: d.num("weight"))}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TrackPanel(inv: List<Doc>, q: String, onQ: (String) -> Unit) {
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val merch by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    SearchBox(q, onQ, "Barcode likho")
    Spacer(Modifier.height(8.dp))
    if (q.trim().length < 2) { Text("Barcode likho, uska poora safar dikhega", color = C.Text3, style = MaterialTheme.typography.bodySmall); return }
    val t = remember(q, inv, sales.docs, merch.docs) { StockOps.track(q, inv, sales.docs, merch.docs) }
    if (t == null) { Text("\"${q.trim().uppercase()}\" ka koi record nahi mila", color = C.Red, style = MaterialTheme.typography.bodyMedium); return }
    Text("${t.code} • ${t.status}", color = C.Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (t.head.isNotBlank()) Text(t.head, color = C.Text2, style = MaterialTheme.typography.bodySmall)
    t.steps.forEach { s ->
        Spacer(Modifier.height(8.dp))
        Text(s.title, color = if (s.out) C.Red else C.Green, style = MaterialTheme.typography.titleSmall)
        s.lines.forEach { Text(it, color = C.Text2, style = MaterialTheme.typography.bodySmall) }
    }
}
