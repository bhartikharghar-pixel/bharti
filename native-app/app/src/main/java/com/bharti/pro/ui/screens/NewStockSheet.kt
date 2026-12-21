package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StockWriter
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.util.Locale

private val BASE_GOLD = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra")
private val BASE_SILVER = listOf("Payal", "Bracelet", "Ring", "Chain", "Coin", "Idol/Murti", "Utensils")

/** Stock me naya item (inventory.html Add Custom Stock). Save ke baad tag print website ke print se (jo printer abhi chalta hai wahi) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewStockSheet(nav: Nav, inv: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val modesV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val subsV by remember { Repo.setting("sub_categories") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = ratesV as? Map<String, Any?>
    val modes = modesV as? Map<*, *>

    var metal by remember { mutableStateOf("Gold") }
    val silver = metal == "Silver"
    val cats = remember(gcV, scV, silver) {
        val g = (gcV as? List<*>)?.map { it.toString() } ?: BASE_GOLD
        val s = (scV as? List<*>)?.map { it.toString() } ?: BASE_SILVER
        (if (silver) s else (if (g.any { it.lowercase() == "fine" }) g else g + "Fine")) + listOf("Other", "MIX")
    }
    var cat by remember { mutableStateOf("") }
    var prod by remember { mutableStateOf("") } // v105: chaandi product
    val pbV by remember { Repo.setting("product_box") }.collectAsStateWithLifecycle()
    val purs = StockWriter.purities(metal, rates)
    var purity by remember { mutableStateOf("22K") }
    var bulk by remember { mutableStateOf(false) }
    var useFolder by remember { mutableStateOf(false) }
    var sub by remember { mutableStateOf("") }
    var newSub by remember { mutableStateOf("") }
    var pieces by remember { mutableStateOf("1") }
    var gross by remember { mutableStateOf("") }; var stone by remember { mutableStateOf("") }
    val pg = remember { mutableStateListOf<String>() }; val ps = remember { mutableStateListOf<String>() }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var printIds by remember { mutableStateOf<List<String>?>(null) }
    var tagIds by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(metal) { purity = if (silver) "Silver 92.5%" else "22K"; cat = ""; prod = "" }
    LaunchedEffect(cat) { bulk = cat.isNotEmpty() && StockWriter.isBulk(cat, modes); useFolder = false; sub = ""; newSub = "" }
    val nPcs = (pieces.toIntOrNull() ?: 1).coerceIn(1, 50)
    val multi = !bulk && nPcs > 1
    LaunchedEffect(nPcs, multi) { if (multi) { while (pg.size < nPcs) { pg.add(""); ps.add("") }; while (pg.size > nPcs) { pg.removeAt(pg.size - 1); ps.removeAt(ps.size - 1) } } }
    val subs = remember(subsV, inv, cat) {
        val perm = ((subsV as? Map<*, *>)?.get(cat) as? List<*>)?.map { it.toString() } ?: emptyList()
        val ext = inv.filter { it.str("category") == cat }.map { it.str("name") }
            .filter { it.isNotBlank() && !it.lowercase().contains("loose") && !it.lowercase().contains("mix") && it != cat }.map { it.replace(Regex("\\s+\\d+$"), "").trim() }
        (perm + ext).distinct().sortedBy { it.lowercase() }
    }
    val tG = if (multi) pg.sumOf { it.toDoubleOrNull() ?: 0.0 } else gross.toDoubleOrNull() ?: 0.0
    val tS = if (multi) ps.sumOf { it.toDoubleOrNull() ?: 0.0 } else stone.toDoubleOrNull() ?: 0.0
    val net = Math.max(0.0, tG - tS)

    tagIds?.let { ids -> TagPrintSheet(ids, nav) { tagIds = null; onClose() } }
    printIds?.let { ids ->
        AlertDialog(onDismissRequest = { printIds = null; onClose() },
            confirmButton = { TextButton({ printIds = null; tagIds = ids }) { Text("Tag print karo", color = C.Ink) } },
            dismissButton = { TextButton({ printIds = null; onClose() }) { Text("Baad me", color = C.Text2) } },
            title = { Text("${ids.size} item stock me jud gaye") },
            text = { Text("Tag abhi print karein? TSC printer phone se USB OTG cable par juda ho to seedha chhapega.") }, containerColor = C.Card)
    }

    fun save() {
        err = null
        val useProd = silver && prod.isNotBlank()
        if (useProd && cat.isEmpty()) cat = SilverPick.boxFor(prod, inv, pbV as? Map<*, *>) ?: ""
        if (cat.isEmpty()) { err = if (useProd) "\"$prod\" naya product hai: ek baar box chuno" else "Category chuniye"; return }
        if (tG <= 0) { err = "Sahi wazan likhiye"; return }
        val bulkNow = if (useProd) true else bulk
        val catNow = cat
        busy = true
        scope.launch {
            try {
                val subName = if (sub == "+") newSub.trim() else sub
                if (sub == "+" && subName.isNotEmpty()) StockWriter.addSubCat(cat, subName)
                com.bharti.pro.data.LooseKey.product = if (useProd) prod else ""
                val ids = StockWriter.save(StockWriter.In(metal, catNow, purity, bulkNow, useFolder && !useProd, subName, nPcs, tG, tS,
                    if (multi) pg.indices.map { StockWriter.Piece(pg[it].toDoubleOrNull() ?: 0.0, ps[it].toDoubleOrNull() ?: 0.0) } else emptyList()))
                if (useProd) SilverPick.remember(prod, catNow)
                android.widget.Toast.makeText(ctx, if (useProd) "Stock me jud gaya: $prod → $catNow" else "Stock me jud gaya", android.widget.Toast.LENGTH_SHORT).show()
                if (ids.isNotEmpty()) printIds = ids else onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Stock me naya item", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            FChips(listOf("Sona", "Chaandi"), if (silver) "Chaandi" else "Sona") { metal = if (it == "Chaandi") "Silver" else "Gold" }
            if (silver) { Spacer(Modifier.height(10.dp)); SilverProductChips(prod, inv) { p, nb -> prod = p; if (nb != null && nb != SilverPick.boxFor(p, inv, pbV as? Map<*, *>)) cat = nb } } // v105
            Spacer(Modifier.height(10.dp)); FLabel(if (silver && prod.isNotBlank()) "Box (chunna zaroori nahi)" else "Category")
            FChips(cats.map { if (it == "MIX") "Mixed / Untagged" else it }, if (cat == "MIX") "Mixed / Untagged" else cat, scroll = true) { cat = if (it == "Mixed / Untagged") "MIX" else it }
            Spacer(Modifier.height(10.dp)); FLabel("Purity")
            FChips(purs.map { it.second }, purs.firstOrNull { it.first == purity }?.second ?: "", scroll = true) { l -> purs.firstOrNull { it.second == l }?.let { purity = it.first } }
            if (cat.isNotEmpty() && !(silver && prod.isNotBlank())) {
                Spacer(Modifier.height(10.dp)); FLabel("Stock kaisa")
                FChips(listOf("Alag-alag tag", "Loose / Bulk"), if (bulk) "Loose / Bulk" else "Alag-alag tag") { bulk = it == "Loose / Bulk" || cat == "MIX" }
                if (bulk) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text("Folder / sub-category chalu karo", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(useFolder, { useFolder = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.Ink, checkedThumbColor = C.Gold))
                }
                if (!bulk || useFolder) {
                    Spacer(Modifier.height(8.dp)); FLabel("Sub-category / design")
                    FChips(listOf("Koi nahi") + subs + "+ Nayi", when (sub) { "" -> "Koi nahi"; "+" -> "+ Nayi"; else -> sub }, scroll = true) {
                        sub = when (it) { "Koi nahi" -> ""; "+ Nayi" -> "+"; else -> it }
                    }
                    if (sub == "+") { Spacer(Modifier.height(6.dp)); FField(newSub, { newSub = it }, "Nayi sub-category ka naam") }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(0.7f)) { FLabel("Piece"); FField(pieces, { pieces = it }, "1", digitsOnly = true) }
                if (!multi) {
                    Column(Modifier.weight(1f)) { FLabel("Gross (g)"); FField(gross, { gross = it }, "0.000", number = true) }
                    Column(Modifier.weight(1f)) { FLabel("Stone (g)"); FField(stone, { stone = it }, "0", number = true) }
                }
            }
            if (multi) {
                Spacer(Modifier.height(8.dp)); FLabel("Har piece ka wazan (har piece ka alag tag banega)")
                pg.indices.forEach { k ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        FField(pg[k], { pg[k] = it }, "Piece ${k + 1} gross", Modifier.weight(1f), number = true)
                        FField(ps[k], { ps[k] = it }, "Stone", Modifier.weight(0.8f), number = true)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Net ${String.format(Locale.US, "%.3f", net)} g  •  Fine ${String.format(Locale.US, "%.3f", net * StockWriter.purityFactor(purity))} g",
                color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
            Text("Photo website ke HUID & Photo page par lagti hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Stock me jodo", busy = busy) { save() }
            Spacer(Modifier.height(20.dp))
        }
    }
}
