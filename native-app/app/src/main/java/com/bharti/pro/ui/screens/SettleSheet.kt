package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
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
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SettleWriter
import com.bharti.pro.data.Writer
import com.bharti.pro.data.jsFixed
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun s3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
private fun nn(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** Vyapari se/ko: paisa + sona/chaandi (merchants.html "Record Settlement") */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettleSheet(m: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val purch by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val cat = m.str("category").ifEmpty { "Both" }
    var dir by remember { mutableStateOf("OUT") }
    var metal by remember { mutableStateOf(if (cat == "Silver") "Silver" else "Gold") }
    var amt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }
    var wt by remember { mutableStateOf("") }
    var pur by remember { mutableStateOf("100") }
    var fixed by remember { mutableStateOf(false) }
    var rate by remember { mutableStateOf("") }
    var item by remember { mutableStateOf<Doc?>(null) }
    var purId by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<OfficeWriter.DayLock?, Writer.Lock?>?>(null) }
    val cutSt = remember { PayCutState() } // v172: isi waqt bhav kaato

    val w = wt.toDoubleOrNull() ?: 0.0
    val pct = (pur.toDoubleOrNull() ?: 100.0).let { if (it < 0) 100.0 else if (it > 100) 100.0 else it }
    val fine = jsFixed(w * pct / 100, 3)
    val a = amt.toDoubleOrNull() ?: 0.0
    val r = rate.toDoubleOrNull() ?: 0.0
    val stock = if (dir == "OUT") SettleWriter.stockFor(inv.docs, m.str("id"), metal) else emptyList()
    val plist = SettleWriter.purchasesFor(purch.docs, m)
    val cutShow = a > 0 && !Repo.isSalesman
    val cutC = if (cutShow && cutSt.on) cutSt.calc(a, metal == "Silver") else null

    fun save(rl: OfficeWriter.DayLock?, cl: Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try {
                val cut = if (cutShow) cutSt.cut() else null
                com.bharti.pro.data.PayCut.settle(m, SettleWriter.In(dir, a, mode, metal, w, pct, fixed, r, item, purId), rl, cl, cut)
                android.widget.Toast.makeText(ctx, if (cut != null && cutC != null) "Payment + bhav kata: ${s3(cutC.fine)} g" else "Hisaab darj ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { (rl, cl) ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; save(rl, cl) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") },
            text = { Text(listOfNotNull(rl?.let { "${it.why}\nKhaata entry ${Fmt.date(it.target.toString())} par." }, cl?.let { "${it.why}\nCashbook entry ${Fmt.date(it.target.toString())} par." }).joinToString("\n\n")) },
            containerColor = C.Card)
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Sona / Chaandi / Paisa hisaab", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(m.str("name"), color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Seg(listOf("⬆ Gaya (Nama)", "⬇ Aaya (Jama)"), if (dir == "OUT") "⬆ Gaya (Nama)" else "⬇ Aaya (Jama)", { dir = if (it.startsWith("⬆")) "OUT" else "IN"; item = null })
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(amt, { amt = it }, "Paisa ₹ (optional)", Modifier.weight(1f), number = true, prefix = "₹")
                Column(Modifier.weight(1f)) { FChips(listOf("Cash", "UPI", "Bank Transfer"), mode, scroll = true) { mode = it } }
            }
            Spacer(Modifier.height(10.dp))
            if (cat == "Both") { FChips(listOf("Sona", "Chaandi"), if (metal == "Gold") "Sona" else "Chaandi") { metal = if (it == "Sona") "Gold" else "Silver"; item = null }; Spacer(Modifier.height(6.dp)) }
            if (cutShow) { PayCutBox(cutSt, a, metal == "Silver"); Spacer(Modifier.height(8.dp)) }
            if (dir == "OUT") {
                FLabel("Stock se do (ya khaali = haath se wazan)")
                val sel = item
                if (sel != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp)) {
                        Text("✓ ${sel.str("barcode")} | ${sel.str("purity")} | ${s3(SettleWriter.invGross(sel))} g" + if (SettleWriter.isPending(sel)) " ⚠️ PENDING" else "",
                            color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("Hatao", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { item = null; wt = ""; pur = "100" })
                    }
                } else stock.take(15).forEach { i ->
                    Text("${i.str("barcode")} | ${i.str("purity")} | ${s3(SettleWriter.invGross(i))} g", color = C.Text, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().press { item = i; wt = s3(SettleWriter.invGross(i)); pur = nn(jsFixed(SettleWriter.purityFactor(i.str("purity")) * 100, 2)) }.padding(vertical = 6.dp))
                }
                Spacer(Modifier.height(6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(wt, { v -> val mx = item?.let { SettleWriter.invGross(it) }; wt = if (mx != null && (v.toDoubleOrNull() ?: 0.0) > mx) s3(mx) else v }, "Wazan g (gross)", Modifier.weight(1f), number = true)
                FField(pur, { pur = it }, "Purity %", Modifier.weight(1f), number = true)
            }
            if (w > 0) {
                Text("${s3(w)}g × ${nn(pct)}% = ${s3(fine)} g pure", color = C.GoldDeep, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(6.dp))
                FChips(listOf("Unfixed (sona khaate me)", "Fixed (bhav se paisa)"), if (fixed) "Fixed (bhav se paisa)" else "Unfixed (sona khaate me)", scroll = true) { fixed = it.startsWith("Fixed") }
                if (fixed) {
                    Spacer(Modifier.height(6.dp))
                    FField(rate, { rate = it }, "Bhav ₹/g (pure)", number = true, prefix = "₹")
                    Text("= ${Fmt.rs(Math.round(fine * r).toDouble())}", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (plist.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FLabel("Kis purchase ka? (optional)")
                val opts = listOf("" to "Khaate me (general)") + plist.take(12).map { p ->
                    p.str("id") to "PUR-${p.str("purchaseNo").ifEmpty { p.str("id") }} (${Fmt.date(p["date"])}) " + if (p.str("type") == "Fixed") "Baaki ${Fmt.rs(QuickDay.pf(p["dueAmount"]))}" else "${p.str("totalFineWeight")}g"
                }
                opts.forEach { (k, lbl) ->
                    Text((if (purId == k) "● " else "○ ") + lbl, color = if (purId == k) C.Ink else C.Text2, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().press { purId = k }.padding(vertical = 5.dp))
                }
            }
            if (a > 0 || fine > 0) {
                Spacer(Modifier.height(10.dp))
                val mN = if (metal == "Silver") "Chandi" else "Sona"
                val parts = listOfNotNull(if (a > 0) "${Fmt.rs(Math.round(a).toDouble())} $mode" + (if (cutC != null && cutC.fine > 0) " → bhav kata = ${s3(cutC.fine)} g $mN" else "") else null,
                    if (fine > 0) "${s3(fine)} g ${if (metal == "Silver") "Chandi" else "Sona"}" + (if (fixed) " (bhav ₹${nn(r)}/g = ${Fmt.rs(Math.round(fine * r).toDouble())})" else "") else null)
                Text((if (dir == "IN") "⬇ ${m.str("name")} se AAYA (Jama): " else "⬆ ${m.str("name")} ko GAYA (Nama): ") + parts.joinToString(" + ") +
                    "\nIske baad: " + payAfterLine(m, dir, a, if (fixed && fine > 0) Math.round(fine * r).toDouble() else 0.0, metal, if (fixed) 0.0 else fine, cutC?.fine ?: 0.0),
                    color = if (dir == "IN") Color(0xFF059669) else C.Red, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.Field).padding(10.dp))
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Khaate me darj karo", busy = busy) {
                err = null
                if (a <= 0 && fine <= 0) { err = "Paisa ya wazan bhariye"; return@FButton }
                if (fixed && fine > 0 && r <= 0) { err = "Fixed ke liye bhav bhariye"; return@FButton }
                if (cutC != null) {
                    if (cutC.rate <= 0 || cutC.fine <= 0) { err = "Bhav kaatne ke liye bhav daalo"; return@FButton }
                    if (purId.isNotEmpty()) { err = "Bill ke against payment me bhav nahi kata jata. \"Khaate me (general)\" chuno."; return@FButton }
                }
                busy = true
                scope.launch {
                    val rl = try { OfficeWriter.recordLock() } catch (_: Exception) { null }
                    val cl = if (a > 0) try { Writer.checkLock() } catch (_: Exception) { null } else null
                    busy = false
                    if (rl != null || cl != null) ask = rl to cl else save(null, null)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
