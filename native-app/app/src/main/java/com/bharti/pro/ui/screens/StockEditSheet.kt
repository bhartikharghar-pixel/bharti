package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.BillWriter
import com.bharti.pro.data.Cloud
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StockFix
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import org.json.JSONObject

private val EG = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra")
private val ES = listOf("Payal", "Bracelet", "Ring", "Chain", "Coin", "Idol/Murti", "Utensils")

/** inventory.html editItem / saveEdit ("Update Item") hubahu: metal, category, naam, HUID, gross / stone wazan */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockEditSheet(item: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val modesV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val rates = ratesV as? Map<*, *>
    val isSilv0 = if (item.str("metal").isNotBlank()) item.str("metal").uppercase() == "SILVER" else com.bharti.pro.data.Calc.isSilver(item)
    var metal by remember { mutableStateOf(if (isSilv0) "Silver" else "Gold") }
    val hidV by remember { Repo.setting(com.bharti.pro.data.CatHide.KEY) }.collectAsStateWithLifecycle() // v175
    val cats = remember(gcV, scV, modesV, metal, item, hidV) {
        val base = if (metal == "Silver") (scV as? List<*>)?.map { it.toString() } ?: ES else (gcV as? List<*>)?.map { it.toString() } ?: EG
        val l = (com.bharti.pro.data.CatHide.shown(metal, base, hidV, item.str("category")) + "Other" + "MIX").distinct().toMutableList()
        val c = item.str("category"); if (c.isNotBlank() && c !in l) l.add(0, c)
        if (Cloud.OFFLINE) StockFix.cats(item, l, modesV as? Map<*, *>) else l
    }
    var cat by remember { mutableStateOf(item.str("category").ifBlank { "Other" }) }
    var name by remember { mutableStateOf(item.str("name").ifBlank { item.str("subFolder") }) }
    var huid by remember { mutableStateOf(item.str("huid")) }
    fun t(v: Double) = if (v == 0.0) "0" else if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
    var gross by remember { mutableStateOf(t(item.num("grossWt").let { if (it != 0.0) it else item.num("weight") })) }
    var stone by remember { mutableStateOf(t(item.num("stoneWt"))) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val job = remember { InvJob() }
    InvJobHost(job)

    val g = gross.toDoubleOrNull() ?: 0.0; val st = stone.toDoubleOrNull() ?: 0.0
    val net = Math.max(0.0, g - st)

    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 22.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("Item badlo", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            Text(item.str("barcode") + " • " + item.str("purity"), color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            FLabel("Metal")
            FChips(listOf("Gold", "Silver"), metal) { metal = it }
            Spacer(Modifier.height(10.dp))
            FLabel("Category")
            FChips(cats.map { if (it == "MIX") "Mixed / Untagged" else it }, if (cat == "MIX") "Mixed / Untagged" else cat, scroll = true) { cat = if (it == "Mixed / Untagged") "MIX" else it }
            Spacer(Modifier.height(10.dp))
            FLabel("Naam")
            FField(name, { name = it }, "Item ka naam")
            Spacer(Modifier.height(10.dp))
            FLabel("HUID")
            FField(huid, { huid = it }, "HUID")
            Spacer(Modifier.height(10.dp))
            Row {
                Column(Modifier.weight(1f)) { FLabel("Gross (g)"); FField(gross, { gross = it.filter { c -> c.isDigit() || c == '.' } }, "0", number = true) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) { FLabel("Stone (g)"); FField(stone, { stone = it.filter { c -> c.isDigit() || c == '.' } }, "0", number = true) }
            }
            Text("Net: ${String.format(java.util.Locale.US, "%.3f", net)} g", color = C.GoldDeep, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton(if (busy) "Save ho raha hai…" else "Update Item", busy = busy) {
                if (busy) return@FButton
                busy = true; err = null
                val id = item.str("id").ifBlank { item.str("_docId") }
                val nm = name.trim()
                val fb = BillWriter.purityFactor(item.str("purity"), rates)
                val loose = item.str("barcode").startsWith("LOOSE")
                // website ke updateItem se, taaki dukaan ka online catalog bhi theek rahe
                val js = """
var id = ${JSONObject.quote(id)};
var it = await getItem('inventory', id); if (!it) { BJN.fail('Item nahi mila'); return; }
var nm = ${JSONObject.quote(nm)}, g = $g, s = $st, n = Math.max(0, g - s);
var pf = (typeof getPurityFactor === 'function') ? getPurityFactor(it.purity) : $fb;
var p = { metal: ${JSONObject.quote(metal)}, category: ${JSONObject.quote(cat)}, huid: ${JSONObject.quote(huid.trim())}, grossWt: g, stoneWt: s, netWt: n, fineWt: n * pf };
if (nm) { p.name = nm; if ($loose) p.subFolder = nm; }
if (typeof bjWtLog === 'function') p.wtLog = bjWtLog(it, parseFloat(it.netWt) || parseFloat(it.weight) || 0, n);
await updateItem('inventory', id, p);
BJN.done('');"""
                scope.launch {
                    try { if (Cloud.OFFLINE) StockFix.edit(id, metal, cat, nm, huid, g, st) else job.run(js); android.widget.Toast.makeText(ctx, "Item update ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                    catch (e: Exception) { err = "Save nahi hua: " + (e.message ?: "") }
                    finally { busy = false }
                }
            }
        }
    }
}
