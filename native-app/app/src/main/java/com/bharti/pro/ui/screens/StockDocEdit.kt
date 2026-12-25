package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** inventory.html ke parchi kaam, website ke updateItem se (online catalog bhi theek) */
object StockDocJs {
    const val READY = StockPhotoJs.READY + " && typeof getPurityFactor === 'function'"
    private fun arr(ids: List<String>) = JSONArray().apply { ids.forEach { put(it) } }.toString()

    /** cancelDocument IN: saare item cancelled */
    fun cancelIn(ids: List<String>) = "var ids = ${arr(ids)}; for (var i = 0; i < ids.length; i++) { await updateItem('inventory', ids[i], { status: 'cancelled' }); } BJN.done('');"

    /** cancelDocument OUT: hataya maal wapas stock me */
    fun cancelOut(ids: List<String>) = "var ids = ${arr(ids)}; for (var i = 0; i < ids.length; i++) { var p = { status: 'stock', removeCancelled: true }, o = await getItem('inventory', ids[i]); if (o && typeof bjBackLog === 'function' && (o.status === 'removed' || o.status === 'extracted')) p.backLog = bjBackLog(o, o.netWt || o.grossWt || o.weight); await updateItem('inventory', ids[i], p); } BJN.done('');"

    /** saveDocumentChanges: sirf badle item */
    fun save(rows: List<Row>): String {
        val a = JSONArray(); rows.forEach { r -> a.put(JSONObject().put("id", r.id).put("pur", r.pur).put("met", r.met).put("gw", r.gw).put("sw", r.sw)) }
        return """
var rows = $a;
for (var i = 0; i < rows.length; i++) {
  var r = rows[i], nw = Math.max(0, r.gw - r.sw);
  var p = { purity: r.pur, metal: r.met, grossWt: r.gw, stoneWt: r.sw, netWt: nw, fineWt: nw * getPurityFactor(r.pur) }, o = await getItem('inventory', r.id);
  if (o && typeof bjWtLog === 'function') p.wtLog = bjWtLog(o, parseFloat(o.netWt) || parseFloat(o.weight) || 0, nw);
  await updateItem('inventory', r.id, p);
}
BJN.done('');"""
    }
    class Row(val id: String, val pur: String, val met: String, val gw: Double, val sw: Double)
}

private class EditRow(val item: Doc) {
    var met by mutableStateOf(if (item.str("metal").isNotBlank()) (if (item.str("metal").uppercase() == "SILVER") "Silver" else "Gold") else if (Calc.isSilver(item)) "Silver" else "Gold")
    var pur by mutableStateOf(item.str("purity"))
    var gw by mutableStateOf(t(anyNum(item["grossWt"]).let { if (it != 0.0) it else anyNum(item["weight"]) }))
    var sw by mutableStateOf(t(anyNum(item["stoneWt"])))
    companion object { fun t(v: Double) = if (v == 0.0) "0" else if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }
}

/** editDocument / saveDocumentChanges hubahu: parchi ke har item ki metal, purity, gross, stone */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockDocEditSheet(docNo: String, items: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val rates = ratesV as? Map<*, *>
    val rows = remember(items) { mutableStateListOf<EditRow>().apply { items.forEach { add(EditRow(it)) } } }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val job = remember { InvJob() }
    InvJobHost(job)
    fun purOpts(silver: Boolean, cur: String): List<Pair<String, String>> {
        val base = if (silver) listOf("Silver" to "Silver", "Silver 92.5%" to "Silver 92.5%") else listOf("24K" to "24K", "22K" to "22K", "18K" to "18K")
        val cp = ((rates?.get(if (silver) "customSilverPurities" else "customPurities") as? List<*>) ?: emptyList<Any?>()).mapNotNull { it as? Map<*, *> }
            .map { val v = jsPct(it["pct"]) + "%"; v to "${it["name"]} ($v)" }
        val l = (base + cp).toMutableList()
        if (cur.isNotBlank() && l.none { it.first == cur }) l.add(cur to cur)
        return l
    }

    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("Parchi badlo [$docNo]", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            rows.forEach { r ->
                val i = r.item
                Text((if (i.str("barcode").startsWith("LOOSE")) i.str("subFolder").ifBlank { i.str("name") } else cleanBarcode(i.str("barcode"))) + "  •  " + i.str("category"),
                    color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                FChips(listOf("Gold", "Silver"), r.met) { r.met = it }
                Spacer(Modifier.height(4.dp))
                val opts = purOpts(r.met == "Silver", r.pur)
                FChips(opts.map { it.second }, opts.firstOrNull { it.first == r.pur }?.second ?: "", scroll = true) { lab -> opts.firstOrNull { it.second == lab }?.let { r.pur = it.first } }
                Spacer(Modifier.height(4.dp))
                Row {
                    Column(Modifier.weight(1f)) { FField(r.gw, { r.gw = it.filter { c -> c.isDigit() || c == '.' } }, "Gross", number = true) }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) { FField(r.sw, { r.sw = it.filter { c -> c.isDigit() || c == '.' } }, "Stone", number = true) }
                }
                val nw = Math.max(0.0, (r.gw.toDoubleOrNull() ?: 0.0) - (r.sw.toDoubleOrNull() ?: 0.0))
                Text("Net ${String.format(java.util.Locale.US, "%.3f", nw)} g", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton(if (busy) "Save ho raha hai…" else "Save Changes", busy = busy, modifier = Modifier.fillMaxWidth()) {
                if (busy) return@FButton
                val changed = rows.mapNotNull { r ->
                    val i = r.item
                    val gw = r.gw.toDoubleOrNull() ?: 0.0; val sw = r.sw.toDoubleOrNull() ?: 0.0; val nw = Math.max(0.0, gw - sw)
                    val same = i.str("purity") == r.pur && i.str("metal") == r.met && i.num("grossWt") == gw && i.num("stoneWt") == sw && i.num("netWt") == nw
                    if (same) null else StockDocJs.Row(i.str("id").ifBlank { i.str("_docId") }, r.pur, r.met, gw, sw)
                }
                if (changed.isEmpty()) { onClose(); return@FButton }
                busy = true; err = null
                scope.launch {
                    try { if (com.bharti.pro.data.Cloud.OFFLINE) com.bharti.pro.data.StockFix.saveDoc(changed.map { com.bharti.pro.data.StockFix.Row(it.id, it.pur, it.met, it.gw, it.sw) }) else job.run(StockDocJs.save(changed), StockDocJs.READY); android.widget.Toast.makeText(ctx, "Parchi update ho gayi", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                    catch (e: Exception) { err = "Save nahi hua: " + (e.message ?: "") }
                    finally { busy = false }
                }
            }
        }
    }
}

private fun jsPct(v: Any?): String = when (v) {
    is Number -> v.toDouble().let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
    else -> v?.toString() ?: ""
}
