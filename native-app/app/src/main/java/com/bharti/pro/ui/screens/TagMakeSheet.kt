package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Cloud
import com.bharti.pro.data.Doc
import com.bharti.pro.data.PhotoStore
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StockFix
import com.bharti.pro.data.StockWriter
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

private val TG = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra")
private val TS = listOf("Payal", "Bracelet", "Ring", "Chain", "Coin", "Idol/Murti", "Utensils")

/**
 * inventory.html openTagModal / confirmTagging ("GENERATE STOCK") hubahu: loose / MIX maal ke wazan me se
 * alag tag wale piece. Kaam website ke hi code se (chhupa page): barcode generateSafeBarcode, EXT- parchi,
 * extracted record, asli maal ghatao ya poora ho to removed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagMakeSheet(item: Doc, nav: Nav, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val modesV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val subsV by remember { Repo.setting("sub_categories") }.collectAsStateWithLifecycle()
    val modes = modesV as? Map<*, *>
    val silv = Calc.isSilver(item)
    fun individual(c: String): Boolean { val u = c.uppercase(); if (u == "MIX" || u.contains("LOOSE") || u.contains("BULK")) return false; if (Cloud.OFFLINE && StockWriter.isBulk(c, modes)) return false; return (modes?.get(c)?.toString() ?: "individual") == "individual" }
    val hidV by remember { Repo.setting(com.bharti.pro.data.CatHide.KEY) }.collectAsStateWithLifecycle() // v175
    val cats = remember(gcV, scV, modesV, hidV) {
        val base = if (silv) (scV as? List<*>)?.map { it.toString() } ?: TS else (gcV as? List<*>)?.map { it.toString() } ?: TG
        com.bharti.pro.data.CatHide.shown(if (silv) "Silver" else "Gold", base, hidV, item.str("category")).filter { individual(it) } + "Other"
    }
    var cat by remember { mutableStateOf(item.str("category").takeIf { it != "MIX" && it in cats && it != "Other" } ?: cats.firstOrNull() ?: "Other") }
    val subs = remember(subsV, inv.docs, cat) {
        val perm = ((subsV as? Map<*, *>)?.get(cat) as? List<*>)?.map { it.toString() } ?: emptyList()
        val ext = inv.docs.filter { it.str("category") == cat && it.str("name").isNotBlank() }.map { it.str("name") }
            .filter { !it.lowercase().contains("loose") && !it.lowercase().contains("mix") && it != cat }.map { it.replace(Regex("\\s+\\d+$"), "").trim() }
        (perm + ext).distinct().sortedBy { it.lowercase() }
    }
    var sub by remember { mutableStateOf("") }
    var newSub by remember { mutableStateOf("") }
    val weights = remember { mutableStateListOf("") }
    var pcsText by remember { mutableStateOf("1") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf<List<String>?>(null) }
    var printIds by remember { mutableStateOf<List<String>?>(null) }
    val job = remember { InvJob() }
    InvJobHost(job)
    val available = item.num("grossWt").let { if (it != 0.0) it else item.num("weight") }
    val sum = weights.sumOf { it.toDoubleOrNull() ?: 0.0 }

    printIds?.let { ids -> TagPrintSheet(ids, nav) { printIds = null; onClose() } }
    made?.let { ids ->
        AlertDialog(onDismissRequest = { made = null; onClose() }, containerColor = C.Card,
            text = { Text("✅ ${ids.size} naye tag wale item ban gaye." + if (ids.isNotEmpty()) "\n\nInka tag print karna hai?" else "") },
            confirmButton = { if (ids.isNotEmpty()) TextButton({ made = null; printIds = ids }) { Text("Tag print karo", color = C.Ink) } else TextButton({ made = null; onClose() }) { Text("OK", color = C.Ink) } },
            dismissButton = { if (ids.isNotEmpty()) TextButton({ made = null; onClose() }) { Text("Baad me", color = C.Text2) } })
    }

    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 22.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("🏷 Tag banao", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            Text((item.str("name").ifBlank { item.str("category") }) + " • " + item.str("purity") + " • bacha " + String.format(java.util.Locale.US, "%.3f", available) + " g",
                color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            FLabel("Category")
            FChips(cats, cat, scroll = true) { cat = it; sub = "" }
            Spacer(Modifier.height(10.dp))
            FLabel("Sub-category (naam)")
            FChips(listOf("—") + subs + "+ Naya", when (sub) { "" -> "—"; "+" -> "+ Naya"; else -> sub }, scroll = true) { sub = when (it) { "—" -> ""; "+ Naya" -> "+"; else -> it } }
            if (sub == "+") { Spacer(Modifier.height(6.dp)); FField(newSub, { newSub = it }, "Nayi sub-category") }
            Spacer(Modifier.height(10.dp))
            FLabel("Pieces")
            FField(pcsText, { s -> pcsText = s.filter { it.isDigit() }.take(2); val n = (pcsText.toIntOrNull() ?: 1).coerceIn(1, 50) // v153: khaali ho sake, warna 2 likhne par 12
                if ((pcsText.toIntOrNull() ?: 0) > 50) pcsText = "50"
                while (weights.size < n) weights.add(""); while (weights.size > n) weights.removeAt(weights.size - 1) }, "1", number = true)
            Spacer(Modifier.height(10.dp))
            weights.forEachIndexed { i, w ->
                FField(w, { weights[i] = it.filter { c -> c.isDigit() || c == '.' } }, "Piece ${i + 1} Gross (g)", number = true)
                Spacer(Modifier.height(8.dp))
            }
            Text("Kul: ${String.format(java.util.Locale.US, "%.3f", sum)} g", color = C.GoldDeep, style = MaterialTheme.typography.bodyMedium)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton(if (busy) "Ban raha hai…" else "GENERATE STOCK", busy = busy) {
                if (busy) return@FButton
                err = null
                if (sum <= 0) { err = "Enter Valid Weights"; return@FButton }
                if (sum > available + 0.01) { err = "Weight Exceeds Source"; return@FButton }
                if (sub == "+" && newSub.isBlank()) { err = "Nayi sub-category ka naam likho"; return@FButton }
                busy = true
                val srcId = item.str("id").ifBlank { item.str("_docId") }
                val doc = "EXT-" + System.currentTimeMillis()
                val ws = JSONArray(); weights.forEach { ws.put(it.toDoubleOrNull() ?: 0.0) }
                scope.launch {
                    try {
                        val subName = if (sub == "+") newSub.trim().also { StockWriter.addSubCat(cat, it) } else sub
                        if (Cloud.OFFLINE) { // v153
                            val ph = PhotoStore.invFull(item).takeIf { it.startsWith("data:image") } ?: ""
                            made = StockFix.tag(srcId, cat, subName, weights.map { it.toDoubleOrNull() ?: 0.0 }, ph, if (ph.isEmpty()) "" else PhotoStore.thumb(ph, 160, 60))
                            return@launch
                        }
                        job.run(js(srcId, cat, subName, ws.toString(), doc), TAG_READY)
                        // naye item website ne banaye: unki id is parchi (docNo) se
                        made = Repo.db.collection("inventory").whereEqualTo("docNo", doc).get().await().documents
                            .filter { it.getString("source") == "extraction" && it.getString("status") == "stock" }.map { it.getString("id") ?: it.id }
                    } catch (e: Exception) { err = "Tag nahi bane: " + (e.message ?: "") }
                    finally { busy = false }
                }
            }
        }
    }
}

private const val TAG_READY = StockPhotoJs.READY + " && typeof allInventory !== 'undefined' && allInventory.length > 0 && typeof generateSafeBarcode === 'function' && typeof getPurityFactor === 'function' && typeof checkIsSilver === 'function' && typeof getItemPhotoFull === 'function'"

/** confirmTagging ka hissa, website ke page par (allInventory, generateSafeBarcode, getPurityFactor, checkIsSilver) */
private fun js(srcId: String, cat: String, subCat: String, weights: String, doc: String) = """
var srcId = ${JSONObject.quote(srcId)}, cat = ${JSONObject.quote(cat)}, subCat = ${JSONObject.quote(subCat)}, ws = $weights, extractDocNo = ${JSONObject.quote(doc)};
var item = allInventory.find(function(i){ return String(i.id) === String(srcId); });
if (!item) { BJN.fail('Maal nahi mila'); return; }
var sum = 0; ws.forEach(function(w){ sum += (parseFloat(w) || 0); });
sum = parseFloat(sum.toFixed(3));
var available = parseFloat(item.grossWt || item.weight);
if (sum <= 0) { BJN.fail('Enter Valid Weights'); return; }
if (sum > available + 0.01) { BJN.fail('Weight Exceeds Source'); return; }
var purity = item.purity, count = ws.length;
var tagPhoto = (await getItemPhotoFull(item)) || '';
var finalName = subCat ? subCat : cat;
var isSilv = checkIsSilver(item);
var metalType = isSilv ? 'Silver' : 'Gold';
var prefix = String(cat).substring(0,3).toUpperCase();
for (var i = 0; i < ws.length; i++) {
  var g = parseFloat(ws[i]) || 0;
  if (g > 0) {
    var barcode = isSilv ? ('SIL-' + prefix + '-' + Date.now().toString().slice(-4) + i) : generateSafeBarcode(cat);
    var newItem = { barcode: barcode, category: cat, name: '' + finalName, purity: purity, metal: metalType, grossWt: g, netWt: g, fineWt: g * getPurityFactor(purity), pieces: 1, status: 'stock', source: 'extraction', addedDate: new Date().toISOString(), docNo: extractDocNo, image: tagPhoto, imageUrl: tagPhoto };
    await addItem('inventory', newItem);
    allInventory.push(newItem);
  }
}
var dummy = { barcode: item.barcode + '-EXT-' + Date.now(), category: item.category, name: (item.name || item.category) + ' (Extracted)', purity: item.purity, metal: metalType,
  grossWt: sum, stoneWt: 0, netWt: sum, fineWt: sum * getPurityFactor(item.purity), pieces: count, status: 'extracted', addedDate: item.addedDate,
  removeDate: new Date().toISOString(), removeDocNo: extractDocNo, source: 'extraction' };
await addItem('inventory', dummy);
allInventory.push(dummy);
if (available - sum <= 0.01) {
  item.status = 'removed'; item.removeDocNo = extractDocNo; item.removeDate = new Date().toISOString();
  await updateItem('inventory', item);
} else {
  item.grossWt = Number(parseFloat((available - sum).toFixed(3)));
  item.netWt = Number(parseFloat((parseFloat(item.netWt) - sum).toFixed(3)));
  if (item.netWt < 0) item.netWt = 0;
  item.fineWt = Number(parseFloat((item.netWt * getPurityFactor(item.purity)).toFixed(3)));
  var cp = parseInt(item.pieces) || 1;
  item.pieces = Number(Math.max(1, cp - count));
  await updateItem('inventory', item);
}
BJN.done('');"""
