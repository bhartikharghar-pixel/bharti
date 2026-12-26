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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.RepairFlow
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun jsFixed3(v: Double) = com.bharti.pro.data.jsFixed(v, 3)
private fun g3(v: Double) = String.format(java.util.Locale.US, "%.3f g", v)
private fun tst(ctx: android.content.Context, m: String) = android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show()

@Composable
private fun SumRow(k: String, v: String, col: Color = C.Text, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(v, color = col, style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun LockAsk(l: RepairFlow.Locks?, onNo: () -> Unit, onYes: () -> Unit) {
    if (l == null) return
    AlertDialog(onDismissRequest = onNo,
        confirmButton = { TextButton(onYes) { Text("Haan, agle din", color = C.Ink) } },
        dismissButton = { TextButton(onNo) { Text("Nahi", color = C.Red) } },
        title = { Text("Din lock hai") },
        text = { Text(listOfNotNull(l.rec?.let { "${it.why}\nKhaata/bill entry ${Fmt.date(it.target.toString())} par." }, l.cash?.let { "${it.why}\nCashbook entry ${Fmt.date(it.target.toString())} par." }).joinToString("\n\n")) },
        containerColor = C.Card)
}

private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("bharti_pro", android.content.Context.MODE_PRIVATE)

// ============================ KARIGAR KO DO ============================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepAssignSheet(o: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val meta = RepairFlow.meta(o)
    val silver = RepairFlow.isSilver(o)
    val def = remember { prefs(ctx).getString("bj_default_repair_karigar_id", "") ?: "" }
    var mId by remember { mutableStateOf(def) }
    var mq by remember { mutableStateOf("") }
    var shop by remember { mutableStateOf("0") }
    var stock by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<RepairFlow.Locks?>(null) }
    val sg = shop.toDoubleOrNull() ?: 0.0
    fun save(l: RepairFlow.Locks) {
        busy = true; err = null
        scope.launch {
            try {
                if (def.isEmpty()) prefs(ctx).edit().putString("bj_default_repair_karigar_id", mId).apply()
                RepairFlow.assign(o, mId, sg, stock, l); tst(ctx, "Karigar ko de diya"); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    LockAsk(ask, { ask = null }) { val l = ask!!; ask = null; save(l) }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Repair karigar ko do • ${o.str("invoiceNo")}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Grahak ka maal: ${g3(QuickDay.pf(meta["custOldWt"]))} (${if (QuickDay.pf(meta["custOldPurity"]) != 0.0) RepairFlow.js(QuickDay.pf(meta["custOldPurity"])) + RepairFlow.sym(o) else if (silver) "92.5%" else "22K"})", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            FLabel("Karigar")
            val sel = mer.docs.firstOrNull { it.str("id") == mId }
            if (sel != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("✓ " + sel.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { mId = "" })
                }
            } else {
                SearchBox(mq, { mq = it }, "Karigar ka naam")
                val q = mq.trim().lowercase()
                mer.docs.filter { q.isEmpty() || it.str("name").lowercase().contains(q) }.sortedBy { it.str("name").lowercase() }.take(if (q.isEmpty()) 8 else 15).forEach { m ->
                    Text(m.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { mId = m.str("id"); mq = "" }.padding(vertical = 7.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            FField(shop, { shop = it }, "Dukaan se fine ${if (silver) "chaandi" else "sona"} (g)", number = true)
            if (sg > 0) {
                Spacer(Modifier.height(6.dp))
                FLabel("Kis stock se ghatana hai")
                RepairFlow.sources(inv.docs, silver).forEach { i ->
                    val on = stock == i.str("id")
                    Text("${if (on) "✓ " else ""}${i.str("barcode")} | ${i.str("purity")} | ${RepairFlow.js(QuickDay.pf(i["netWt"]))}g", color = if (on) C.GoldDeep else C.Text, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.fillMaxWidth().press { stock = i.str("id") }.padding(vertical = 7.dp))
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Karigar ko do", busy = busy) {
                err = null
                if (mId.isEmpty()) { err = "Karigar chuniye"; return@FButton }
                if (sg > 0 && stock.isEmpty()) { err = "Fine sona/chaandi kis stock se ghatana hai, chuniye"; return@FButton }
                busy = true
                scope.launch {
                    val l = try { RepairFlow.locks(false) } catch (_: Exception) { RepairFlow.Locks(null, null) }
                    busy = false
                    if (l.rec != null) ask = l else save(l)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

// ============================ MAAL AAYA ============================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepReceiveSheet(o: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val wb = RepairFlow.workBase(o); val s = RepairFlow.sym(o)
    val iw = RepairFlow.issuedWork(o)
    var fin by remember { mutableStateOf(if (iw > 0) String.format(java.util.Locale.US, "%.3f", iw) else "") }
    var ret by remember { mutableStateOf("0") }
    var lab by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }
    var loss by remember { mutableStateOf("0.1") }
    var pct by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<RepairFlow.Locks?>(null) }
    val a = RepairFlow.audit(o, fin.toDoubleOrNull() ?: 0.0, ret.toDoubleOrNull() ?: 0.0, loss.toDoubleOrNull() ?: 0.0, pct)
    fun save(l: RepairFlow.Locks) {
        busy = true; err = null
        scope.launch {
            try {
                RepairFlow.receive(o, fin.toDoubleOrNull() ?: 0.0, ret.toDoubleOrNull() ?: 0.0, lab.toDoubleOrNull() ?: 0.0, paid.toDoubleOrNull() ?: 0.0, mode, loss.toDoubleOrNull() ?: 0.0, pct, l)
                tst(ctx, "Maal aa gaya, repair Ready"); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    LockAsk(ask, { ask = null }) { val l = ask!!; ask = null; save(l) }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Maal aaya • ${o.str("invoiceNo")}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Karigar ko diya: ${g3(iw)} (${RepairFlow.js(wb)}$s)", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(fin, { fin = it }, "Bana maal (${RepairFlow.js(wb)}$s) g", Modifier.weight(1f), number = true)
                FField(ret, { ret = it }, "Kachcha wapas g", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(loss, { loss = it }, "Ghaat chhoot", Modifier.weight(1f), number = true)
                Column(Modifier.width(150.dp)) { FChips(listOf("%", "gram"), if (pct) "%" else "gram") { pct = it == "%" } }
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
                SumRow("Diya (${RepairFlow.js(wb)}$s)", g3(a.issued)); SumRow("Wapas aaya", g3(a.returned))
                SumRow("Asli ghaat", g3(a.actual)); SumRow("Chhoot", g3(a.allowed))
                SumRow("Zyada ghaat", "${g3(a.excess)} → ${g3(a.excessFine)} ${if (RepairFlow.isSilver(o)) "fine" else "24K"}", if (a.excess > 0.0005) C.Red else C.Green, bold = true)
                Text(if (a.excess > 0.0005) "⚠️ Limit se zyada ghaat! ${g3(a.excessFine)} fine karigar se lena hai." else "✓ Ghaat limit ke andar hai", color = if (a.excess > 0.0005) C.Red else C.Green, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(lab, { lab = it }, "Karigar majduri", Modifier.weight(1f), number = true, prefix = "₹")
                FField(paid, { paid = it }, "Abhi diya", Modifier.weight(1f), number = true, prefix = "₹")
            }
            if ((paid.toDoubleOrNull() ?: 0.0) > 0) { Spacer(Modifier.height(6.dp)); FChips(listOf("Cash", "UPI"), mode) { mode = it } }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Maal aaya — Ready", busy = busy) {
                err = null
                if ((fin.toDoubleOrNull() ?: 0.0) <= 0) { err = "Bana hua wazan bhariye"; return@FButton }
                busy = true
                scope.launch {
                    val l = try { RepairFlow.locks((paid.toDoubleOrNull() ?: 0.0) > 0) } catch (_: Exception) { RepairFlow.Locks(null, null) }
                    busy = false
                    if (l.rec != null || l.cash != null) ask = l else save(l)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

// ============================ BILL ============================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepBillSheet(o: Doc, custName: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val meta = RepairFlow.meta(o)
    val fin = QuickDay.pf(meta["finishedWt"]); val cw = QuickDay.pf(meta["custOldWt"])
    var rate by remember { mutableStateOf(RepairFlow.js(QuickDay.pf(meta["estRate"]))) }
    var lab by remember { mutableStateOf(RepairFlow.js(QuickDay.pf(meta["shopLabour"]).takeIf { com.bharti.pro.data.RepairShop.atShop(o) && it > 0 } ?: QuickDay.pf(meta["estLabour"]))) }
    val late = remember { if (com.bharti.pro.data.RepairShop.atShop(o) && com.bharti.pro.data.RepairShop.lagaWt(o) <= 0) LagaState() else null } // v160
    var outWt by remember { mutableStateOf(if (QuickDay.pf(meta["outWt"]) > 0) RepairFlow.js(QuickDay.pf(meta["outWt"])) else "") }
    val pays = remember { mutableStateListOf<Pair<String, Double>>() }
    var pAmt by remember { mutableStateOf("") }; var pMode by remember { mutableStateOf("Cash") }
    var refMode by remember { mutableStateOf("") } // v163: apne aap Cash nahi
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<RepairFlow.Locks?>(null) }
    var askWt by remember { mutableStateOf(false) }
    var askBill by remember { mutableStateOf<String?>(null) } // v163 RepairBillCheck
    val lateEq = if (late != null && late.w > 0 && late.t > 0) com.bharti.pro.data.RepairShop.eq(o, late.w, late.t) else 0.0
    val total = if (lateEq > 0) Math.round((RepairFlow.shopUsed(o) + jsFixed3(lateEq)) * (rate.toDoubleOrNull() ?: 0.0) + (lab.toDoubleOrNull() ?: 0.0)).toDouble()
        else RepairFlow.billTotal(o, rate.toDoubleOrNull() ?: 0.0, lab.toDoubleOrNull() ?: 0.0)
    val adv = QuickDay.pf(o["advancePaid"])
    val rem = total - adv - pays.sumOf { it.second }
    fun save(l: RepairFlow.Locks) {
        busy = true; err = null
        scope.launch {
            try {
                RepairFlow.bill(o, rate.toDoubleOrNull() ?: 0.0, lab.toDoubleOrNull() ?: 0.0, pays.toList(), refMode, outWt.toDoubleOrNull() ?: 0.0, l,
                    late?.takeIf { it.w > 0 }?.let { RepairFlow.Laga(it.w, it.t, it.stock) })
                tst(ctx, "Repair bill ho gaya, grahak ko de diya"); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    fun go() {
        busy = true
        scope.launch {
            val l = try { RepairFlow.locks(true) } catch (_: Exception) { RepairFlow.Locks(null, null) }
            busy = false
            if (l.rec != null || l.cash != null) ask = l else save(l)
        }
    }
    LockAsk(ask, { ask = null }) { val l = ask!!; ask = null; save(l) }
    RepBillAsk(askBill, { askBill = null }) { askBill = null; if ((outWt.toDoubleOrNull() ?: 0.0) <= 0) askWt = true else go() }
    if (askWt) AlertDialog(onDismissRequest = { askWt = false },
        confirmButton = { TextButton({ askWt = false; go() }) { Text("Bina wazan deliver", color = C.Ink) } },
        dismissButton = { TextButton({ askWt = false }) { Text("Wazan bharunga", color = C.Text2) } },
        title = { Text("Dete waqt ka wazan nahi liya") }, text = { Text("Kaante par tolkar \"dete waqt wazan\" bharna achha rahega, taaki fark record me rahe.") }, containerColor = C.Card)

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Repair bill • ${o.str("invoiceNo").ifEmpty { "ORD-INVR" + o.str("id").padStart(3, '0') }}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(custName, color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            RepBillSummary(o, late) // v160
            if (late != null) { Spacer(Modifier.height(8.dp)); LagaFields(o, late) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(rate, { rate = it }, "Bhav / g", Modifier.weight(1f), number = true, prefix = "₹")
                FField(lab, { lab = it }, "Majduri", Modifier.weight(1f), number = true, prefix = "₹")
            }
            Spacer(Modifier.height(8.dp))
            FField(outWt, { outWt = it }, "Grahak ko dete waqt wazan (g)", number = true)
            val w = outWt.toDoubleOrNull() ?: 0.0
            if (w > 0) {
                if (cw > 0) Text("Aate waqt ${g3(cw)} · Fark ${RepairFlow.js(Math.round((w - cw) * 1000) / 1000.0)}g", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                if (fin > 0 && !com.bharti.pro.data.RepairShop.atShop(o)) Text("Karigar se bana ${g3(fin)} · Fark ${RepairFlow.js(Math.round((w - fin) * 1000) / 1000.0)}g", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                val shopG = com.bharti.pro.data.RepairShop.lagaWt(o) + (late?.w ?: 0.0)
                if (com.bharti.pro.data.RepairShop.atShop(o) && shopG > 0) Text("Grahak ka + dukaan ka ${g3(cw + shopG)} · Fark ${RepairFlow.js(Math.round((w - cw - shopG) * 1000) / 1000.0)}g", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                val refD = if (com.bharti.pro.data.RepairShop.atShop(o)) w - cw - shopG else if (fin > 0) w - fin else if (cw > 0) w - cw else 0.0
                if (cw > 0 || fin > 0) Text(if (Math.abs(refD) > 0.02) "⚠️ Wazan me fark hai, ek baar check kar lo" else "✓ Wazan theek hai", color = if (Math.abs(refD) > 0.02) C.Red else C.Green, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
                SumRow("Kul bill", Fmt.rs(total), C.Ink, true); SumRow("Advance", "-" + Fmt.rs(adv), C.Green)
                pays.forEachIndexed { k, (md, a) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$md ${Fmt.rs(a)}", color = C.Green, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text("✕", color = C.Red, modifier = Modifier.press { pays.removeAt(k) }.padding(4.dp))
                    }
                }
                SumRow(if (rem < 0) "Grahak ko wapas" else "Baaki", Fmt.rs(Math.abs(rem)), if (rem < 0) C.Blue else C.Red, true)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(pAmt, { pAmt = it }, "Paisa liya", Modifier.weight(1f), number = true, prefix = "₹")
                Text("+ Jodo", color = C.Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.Field).press { val a = pAmt.toDoubleOrNull() ?: 0.0; if (a > 0) { pays.add(pMode to a); pAmt = "" } }.padding(horizontal = 14.dp, vertical = 10.dp))
            }
            Spacer(Modifier.height(6.dp))
            FChips(listOf("Cash", "UPI", "Card"), pMode) { pMode = it }
            if (rem < 0) { Spacer(Modifier.height(8.dp)); FLabel("Grahak ko ${Fmt.rs(-rem)} wapas kaise diya?"); FChips(listOf("Cash", "UPI", "Khaate me jama"), if (refMode == "ADV") "Khaate me jama" else refMode) { refMode = if (it == "Khaate me jama") "ADV" else it } }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Bill karo aur grahak ko do", brush = C.greenBrush, textColor = Color.White, busy = busy) {
                err = null
                if (o["customerId"] == null || o.str("customerId").isEmpty()) { err = "Grahak nahi juda"; return@FButton }
                if ((pAmt.toDoubleOrNull() ?: 0.0) > 0) { err = "Likha hua paisa pehle \"+ Jodo\" karein"; return@FButton }
                if (late != null) lagaError(o, late)?.let { err = it; return@FButton }
                val got = adv + pays.sumOf { it.second }; val refund = Math.max(0.0, got - total)
                RepairBillCheck.error(total, got, refund, refMode)?.let { err = it; return@FButton }
                RepairBillCheck.ask(total, got, refund, refMode)?.let { askBill = it; return@FButton }
                if ((outWt.toDoubleOrNull() ?: 0.0) <= 0) askWt = true else go()
            }
            Text("Receipt print: bill ke baad is repair ko kholkar.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
        }
    }
}
