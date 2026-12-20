package com.bharti.pro.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.mutableStateListOf
import com.bharti.pro.ui.components.SearchBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.TscUsb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** inventory.html autoPrint ka filter: MIX / LOOSE / bika / hata nahi */
fun tagPrintable(i: Doc): Boolean {
    val bc = i.str("barcode"); val st = i.str("status")
    return i.str("category") != "MIX" && !bc.contains("MIX") && st !in setOf("sold", "removed", "cancelled", "extracted") && !bc.startsWith("LOOSE") && bc.isNotBlank()
}

private fun toTag(i: Doc): TscUsb.Tag {
    val g = (i.num("grossWt").takeIf { it != 0.0 } ?: i.num("weight"))
    val n = i.num("netWt").takeIf { it != 0.0 } ?: g
    fun f(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
    return TscUsb.Tag(f(g), f(n), i.str("purity"), i.str("category").uppercase(), i.str("barcode"))
}

/**
 * Stock tag print: TSC printer phone par USB OTG se seedha (TSPL), ya purana tarika (website ka print page).
 * ids = inventory ki id ya _docId.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagPrintSheet(ids: List<String>, nav: Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val items = ids.mapNotNull { id -> inv.docs.firstOrNull { it.str("id") == id || it.str("_docId") == id } ?: inv.docs.firstOrNull { id.isNotBlank() && it.str("barcode") == id } }.filter(::tagPrintable)
    val prefs = remember { ctx.getSharedPreferences("bj_tag", Context.MODE_PRIVATE) }
    var flip by remember { mutableStateOf(prefs.getBoolean("flip", false)) }
    var shift by remember { mutableStateOf(prefs.getInt("shift", 0)) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 22.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("Tag print (${items.size})", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            if (items.isEmpty()) Text(if (inv.loading) "Stock aa raha hai…" else "In me koi tag chhapne layak item nahi (MIX / loose / bika hua).", color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            items.take(8).forEach { i -> Text("• ${i.str("barcode")}  ${i.str("category")}  ${i.str("purity")}  ${toTag(i).gross} g", color = C.Text2, style = MaterialTheme.typography.bodySmall) }
            if (items.size > 8) Text("… aur ${items.size - 8}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(14.dp))
            FButton(if (busy) "Chhap raha…" else "🖨 TSC printer (USB) par chhapo", busy = busy) {
                if (busy || items.isEmpty()) return@FButton
                val d = TscUsb.find(ctx)
                if (d == null) { msg = "USB par koi printer nahi mila. OTG cable se TSC printer jodo, printer chalu karo, phir dobara dabao."; return@FButton }
                busy = true; msg = null
                scope.launch {
                    val ok = TscUsb.askPerm(ctx, d)
                    val err = if (!ok) "USB printer ki ijazat nahi mili" else withContext(Dispatchers.IO) { try { TscUsb.send(ctx, d, TscUsb.tspl(items.map(::toTag), flip, shift)) } catch (e: Exception) { e.message ?: "error" } }
                    busy = false
                    msg = err ?: "✅ ${items.size} tag printer ko chale gaye"
                }
            }
            msg?.let { Text(it, color = if (it.startsWith("✅")) C.Green else C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tag ulta chhape to ghumao", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(flip, { flip = it; prefs.edit().putBoolean("flip", it).apply() })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Likhai khiskao: ${if (shift > 0) "+" else ""}$shift mm", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("◀", color = C.Blue, style = MaterialTheme.typography.titleMedium, modifier = Modifier.press { shift = (shift - 1).coerceAtLeast(-10); prefs.edit().putInt("shift", shift).apply() })
                Text("▶", color = C.Blue, style = MaterialTheme.typography.titleMedium, modifier = Modifier.press { shift = (shift + 1).coerceAtMost(10); prefs.edit().putInt("shift", shift).apply() })
            }
            Text("Purane tarike se (website ka print page)", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 14.dp).press { onClose(); nav.web("inventory.html?print=" + ids.joinToString(",")) })
        }
    }
}

/** inventory.html openSelectPrintModal: stock (aur order ke liye rakhe) tag wale item chuno, phir TagPrintSheet */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagPickSheet(nav: Nav, onClose: () -> Unit) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    var go by remember { mutableStateOf<List<String>?>(null) }
    go?.let { TagPrintSheet(it, nav) { go = null; onClose() } }
    val all = remember(inv.docs) {
        inv.docs.filter { (it.str("status") == "stock" || it.str("status") == "order_reserved") && it.str("category") != "MIX" && !it.str("barcode").contains("MIX") && !it.str("barcode").startsWith("LOOSE") && it.str("barcode").isNotBlank() }
            .sortedByDescending { it.str("addedDate") }
    }
    val t = q.trim().uppercase()
    val list = if (t.isEmpty()) all else all.filter { it.str("barcode").uppercase().contains(t) || it.str("category").uppercase().contains(t) || it.str("purity").uppercase().contains(t) }
    fun key(i: Doc) = i.str("id").ifBlank { i.str("_docId") }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 18.dp).navigationBarsPadding()) {
            Text("Tag print: item chuno", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            SearchBox(q, { q = it }, "Barcode, category, purity")
            Row(verticalAlignment = Alignment.CenterVertically) {
                val allOn = list.isNotEmpty() && list.all { key(it) in picked }
                Checkbox(allOn, { on -> list.forEach { val k = key(it); if (on) { if (k !in picked) picked.add(k) } else picked.remove(k) } })
                Text("Sab chuno (${list.size})", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${picked.size} chune", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge)
            }
            LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
                items(list, key = { key(it) }) { i ->
                    val k = key(i)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().press { if (k in picked) picked.remove(k) else picked.add(k) }) {
                        Checkbox(k in picked, { on -> if (on) picked.add(k) else picked.remove(k) })
                        Column(Modifier.weight(1f)) {
                            Text(i.str("barcode"), color = C.Blue, style = MaterialTheme.typography.labelLarge)
                            Text("${i.str("category")} | ${i.str("purity")} | ${toTag(i).gross} g", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FButton("🖨 ${picked.size} tag chhapo") { if (picked.isNotEmpty()) go = picked.toList() }
        }
    }
}
