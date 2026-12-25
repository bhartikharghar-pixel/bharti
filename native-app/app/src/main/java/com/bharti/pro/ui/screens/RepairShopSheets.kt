package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.RepairFlow
import com.bharti.pro.data.RepairShop
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.AppSheet
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** v160: Repair "Dukaan me repair" + dukaan se laga sona (data/RepairShop.kt) */

private fun g3(v: Double) = String.format(java.util.Locale.US, "%.3f g", v)

/** Laga sona ka form (wajan, tunch, stock) — Dukaan me repair aur delivery dono me */
@Stable
class LagaState {
    var wt by mutableStateOf("")
    var tunch by mutableStateOf("")
    var stock by mutableStateOf("")
    var q by mutableStateOf("")
    val w get() = wt.toDoubleOrNull() ?: 0.0
    val t get() = tunch.toDoubleOrNull() ?: 0.0
}

@Composable
fun LagaFields(o: Doc, st: LagaState) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val silver = RepairFlow.isSilver(o)
    val dh = if (silver) "chaandi" else "sona"
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FField(st.wt, { st.wt = it }, "Dukaan ka $dh laga (g)", Modifier.weight(1.3f), number = true)
        FField(st.tunch, { st.tunch = it }, "Tunch %", Modifier.weight(1f), number = true)
    }
    if (st.w > 0) {
        Spacer(Modifier.height(6.dp))
        FLabel("Kis stock se ghatana hai")
        val all = RepairShop.stockList(inv.docs, silver)
        val sel = all.firstOrNull { it.str("id") == st.stock }
        if (sel != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
                Text("✓ ${sel.str("barcode")} | ${sel.str("purity")} | ${RepairFlow.js(QuickDay.pf(sel["netWt"]))}g", color = C.GoldDeep, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { st.stock = "" })
            }
        } else if (all.isEmpty()) {
            Text("Stock me fine / loose $dh nahi mila. Pehle Stock me jodo.", color = C.Red, style = MaterialTheme.typography.bodySmall)
        } else {
            if (all.size > 8) SearchBox(st.q, { st.q = it }, "Barcode / naam")
            val q = st.q.trim().lowercase()
            all.filter { q.isEmpty() || (it.str("barcode") + " " + it.str("name") + " " + it.str("category")).lowercase().contains(q) }.take(15).forEach { i ->
                Text("${i.str("barcode")} | ${i.str("purity")} | ${RepairFlow.js(QuickDay.pf(i["netWt"]))}g", color = C.Text, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().press {
                        st.stock = i.str("id"); st.q = ""
                        if (st.tunch.isBlank()) RepairShop.tunchOf(i.str("purity")).takeIf { it > 0 }?.let { st.tunch = RepairFlow.js(Math.round(it * 100) / 100.0) }
                    }.padding(vertical = 7.dp))
            }
        }
        val e = RepairShop.eq(o, st.w, st.t)
        if (st.t > 0) Text("Bill me ${g3(e)} (${RepairFlow.js(RepairFlow.workBase(o))}${RepairFlow.sym(o)} ke hisaab se) judega", color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

fun lagaError(o: Doc, st: LagaState): String? {
    if (st.w <= 0) return null
    if (st.t <= 0 || st.t > 100) return "Laga ${if (RepairFlow.isSilver(o)) "chaandi" else "sona"} ka tunch % likho (1 se 100)"
    if (st.stock.isEmpty()) return "Dukaan ka maal kis stock se ghatana hai, chuniye"
    return null
}

/** Pending repair par "Karigar ko do" ke paas */
@Composable
fun RepPendingButtons(onKarigar: () -> Unit, onShop: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FButton("Karigar ko do", Modifier.weight(1f)) { onKarigar() }
        FButton("Dukaan me repair", Modifier.weight(1f), brush = C.goldBrush, textColor = C.Ink) { onShop() }
    }
}

/** Repair detail me: dukaan me hua to kitna laga */
@Composable
fun RepShopInfo(o: Doc) {
    if (!RepairShop.atShop(o)) return
    val m = RepairFlow.meta(o)
    KV("Repair", "Dukaan me (${Fmt.date(m["shopRepairDate"])})", C.Purple, bold = true)
    val w = RepairShop.lagaWt(o)
    KV("Dukaan se laga", if (w > 0) "${g3(w)} @ ${RepairFlow.js(RepairShop.lagaTunch(o))}%" else "—", C.GoldDeep, bold = w > 0)
    if (QuickDay.pf(m["shopLabour"]) > 0) KV("Majdoori", Fmt.rs(QuickDay.pf(m["shopLabour"])))
    if (o.str("status") in setOf("delivered", "billed") && QuickDay.pf(m["outWt"]) > 0) KV("Dete waqt wajan", g3(QuickDay.pf(m["outWt"])))
    m["shopRepairNote"]?.toString()?.takeIf { it.isNotBlank() }?.let { KV("Note", it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepShopSheet(o: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val meta = RepairFlow.meta(o)
    val silver = RepairFlow.isSilver(o)
    val st = remember { LagaState() }
    var lab by remember { mutableStateOf(QuickDay.pf(meta["estLabour"]).takeIf { it > 0 }?.let { RepairFlow.js(it) } ?: "") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<OfficeWriter.DayLock?>(null) }
    fun save(l: OfficeWriter.DayLock?) {
        busy = true; err = null
        scope.launch {
            try {
                RepairShop.repairHere(o, st.w, st.t, st.stock, lab.toDoubleOrNull() ?: 0.0, note, l)
                android.widget.Toast.makeText(ctx, "Dukaan me repair ho gaya, Ready me hai", android.widget.Toast.LENGTH_LONG).show(); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { l ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; save(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") }, text = { Text("${l.why}\nDukaan ka maal ${Fmt.date(l.target.toString())} ki Metal Daybook me ghatega.") }, containerColor = C.Card)
    }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Dukaan me repair • ${o.str("invoiceNo")}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Grahak ka maal: ${g3(QuickDay.pf(meta["custOldWt"]))} (${RepairFlow.js(RepairFlow.workBase(o))}${RepairFlow.sym(o)}) · ${o.str("description")}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            LagaFields(o, st)
            Text("Dukaan ka ${if (silver) "chaandi" else "sona"} nahi laga to khaali chhod do. Laga ho to stock se ghatega (Metal Daybook me Gaya), bikri nahi banegi.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(10.dp))
            FField(lab, { lab = it }, "Majdoori (grahak se)", number = true, prefix = "₹")
            Spacer(Modifier.height(8.dp))
            FField(note, { note = it }, "Note (kya kaam kiya)")
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Repair ho gaya (Ready)", busy = busy, brush = C.goldBrush, textColor = C.Ink) {
                err = lagaError(o, st)
                if (err != null) return@FButton
                busy = true
                scope.launch {
                    val l = try { RepairFlow.locks(false).rec } catch (_: Exception) { null }
                    busy = false
                    if (l != null && st.w > 0) ask = l else save(l)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/** Delivery (Bill karo) ke upar ka dabba: aata wajan, laga sona, karigar ka bana */
@Composable
fun RepBillSummary(o: Doc, late: LagaState?) {
    val m = RepairFlow.meta(o)
    val cw = QuickDay.pf(m["custOldWt"]); val fin = QuickDay.pf(m["finishedWt"])
    val dh = if (RepairFlow.isSilver(o)) "chaandi" else "sona"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
        SRow("Aate waqt wajan (grahak ka)", g3(cw))
        if (RepairShop.atShop(o)) {
            SRow("Repair", "Dukaan me", C.Purple, true)
            val w = RepairShop.lagaWt(o)
            if (w > 0) {
                SRow("Dukaan se laga $dh", "${g3(w)} @ ${RepairFlow.js(RepairShop.lagaTunch(o))}%")
                SRow("Bill me laga", g3(RepairFlow.shopUsed(o)), C.GoldDeep, true)
            } else if (late != null && late.w > 0 && late.t > 0) SRow("Bill me laga", g3(RepairShop.eq(o, late.w, late.t)), C.GoldDeep, true)
            else SRow("Dukaan se laga $dh", "—")
        } else {
            val sg = RepairShop.lagaWt(o)
            if (sg > 0) SRow("Karigar ko dukaan se diya", g3(sg))
            SRow("Karigar se bana", g3(fin))
            SRow("Dukaan ka laga (bill me)", g3(RepairFlow.shopUsed(o)), C.GoldDeep, true)
        }
    }
}

@Composable
private fun SRow(k: String, v: String, col: Color = C.Text, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(v, color = col, style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}
