package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.LoanTools
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.components.TapRow
import com.bharti.pro.ui.components.TapBtn
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset

private fun toast(ctx: android.content.Context, m: String) = android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show()

/** Loan detail me: ✓ audit, ✏️ byaaj dar, 🗑 delete, rakhte / wapas wajan, grahak ki Sale udhari jama */
@Composable
fun LoanToolsCard(l: Doc, custName: String, onDeleted: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val owner = !Repo.isSalesman
    var rateAsk by remember { mutableStateOf(false) }
    var delAsk by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Glass(Modifier.fillMaxWidth()) {
        if (owner) TapRow {
            val a = LoanTools.audited(l)
            TapBtn(if (a) "✓ Check hua (${LoanTools.daysLeft(l)} din)" else "○ Check karo", if (a) C.Green else C.Text2) { scope.launch { try { LoanTools.toggleAudit(l) } catch (e: Exception) { toast(ctx, Repo.friendly(e)) } } }
            TapBtn("✏️ Byaaj dar", C.Blue) { rateAsk = true }
            TapBtn("🗑 Delete", C.Red) { delAsk = true }
        }
        // wajan (loanWtText / relWtBlocks)
        if (l.num("weight") > 0) {
            Spacer(Modifier.height(8.dp))
            KV("Rakhte waqt wajan", LoanTools.wt3(l["weight"]) + "g")
            if (l.num("releaseWt") > 0) {
                KV("Wapas dete waqt wajan", LoanTools.wt3(l["releaseWt"]) + "g")
                val d = LoanTools.relDiff(l)
                KV("Fark", LoanTools.diffStr(d), if (Math.abs(d) > 0.02) C.Red else C.Green)
            }
        }
        if (LoanTools.canLateRelWt(l)) LateRelWt(l)
        CustDueBox(l.str("customerId"), custName)
    }
    if (rateAsk) {
        var v by remember { mutableStateOf(QuickJs(l["ratePercent"])) }
        AlertDialog(onDismissRequest = { rateAsk = false }, containerColor = C.Card,
            title = { Text("A/C #${LoanTools.no(l)} ka naya byaaj (%)") },
            text = { Column {
                Text("Ye naya rate SHURU SE (Day 1) sabhi mahino par lagega! (Abhi: ${QuickJs(l["ratePercent"])}%)", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp)); FField(v, { v = it }, "2", number = true)
            } },
            confirmButton = { TextButton({
                val r = v.toDoubleOrNull()
                if (r == null || r < 0) { toast(ctx, "Sahi number daalo"); return@TextButton }
                rateAsk = false
                scope.launch {
                    try { LoanTools.setRate(l, r); toast(ctx, "Byaaj $r% ho gaya. Shuru se ab tak ka saara byaaj naye rate se badal gaya.") }
                    catch (e: Exception) { toast(ctx, "Rate update nahi hua: " + Repo.friendly(e)) }
                }
            }) { Text("Save", color = C.Ink) } },
            dismissButton = { TextButton({ rateAsk = false }) { Text("Nahi", color = C.Text2) } })
    }
    if (delAsk) AlertDialog(onDismissRequest = { if (!busy) delAsk = false }, containerColor = C.Card,
        title = { Text("⚠️ Kya aap sure hain?") },
        text = { Text("\"$custName\" ka Loan A/C #${LoanTools.no(l)} (${l.str("description").ifBlank { "Gold Item" }} - ${Fmt.rs(l.num("amount"))}) humesha ke liye DELETE ho jayega!\n\nIs loan se judi Cashbook entries bhi hat jayengi. Ye wapas nahi aayega!") },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            busy = true
            scope.launch {
                try {
                    val o = LoanTools.delete(l)
                    toast(ctx, "🗑️ Loan A/C #${LoanTools.no(l)} delete ho gaya" + (if (o.stoppedAtLocked) ". Kuch cashbook entry locked din ki thi, wo nahi hati (Quick page par PIN se unlock karke hatao)." else " (${o.removed} cashbook entry bhi hati)"))
                    delAsk = false; onDeleted()
                } catch (e: Exception) { toast(ctx, "Delete nahi hua: " + Repo.friendly(e)) } finally { busy = false }
            }
        }) { Text(if (busy) "..." else "Haan, delete", color = C.Red) } },
        dismissButton = { TextButton({ if (!busy) delAsk = false }) { Text("Nahi", color = C.Text2) } })
}

private fun QuickJs(v: Any?) = com.bharti.pro.data.QuickDay.js(v?.let { com.bharti.pro.data.anyNum(it) })

/** saveLateRelWt: band girvi me wapas dete waqt ka wajan baad me */
@Composable
private fun LateRelWt(l: Doc) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var w by remember { mutableStateOf("") }
    val wv = w.toDoubleOrNull() ?: 0.0
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp)) {
        Text("Girvi wapas dete waqt ka wajan (baad me)", color = C.Text2, style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            FField(w, { w = it }, "Wajan (g)", Modifier.weight(1f), number = true)
            Text("Save", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                if (wv <= 0) { toast(ctx, "Wajan daalo"); return@press }
                scope.launch { try { val d = LoanTools.saveRelWt(l, wv); toast(ctx, "✅ Wapas wajan save: ${LoanTools.wt3(wv)}g (fark ${LoanTools.diffStr(d)})") } catch (e: Exception) { toast(ctx, "Wajan save nahi hua: " + Repo.friendly(e)) } }
            })
        }
        if (wv > 0 && l.num("weight") > 0) {
            val d = Math.round((wv - l.num("weight")) * 1000) / 1000.0
            val bad = Math.abs(d) > 0.02
            Text((if (bad) "⚠️ " else "✓ ") + "Rakhte waqt ${LoanTools.wt3(l["weight"])}g tha · Ab ${LoanTools.wt3(wv)}g · Fark ${LoanTools.diffStr(d)}",
                color = if (bad) C.Red else C.Green, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** ldLoadDue + ldPayDue: grahak ki Sale udhari, Girvi page se jama */
@Composable
private fun CustDueBox(custId: String, name: String) {
    if (custId.isEmpty()) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val bills = remember(sales.docs, custId) { LoanTools.dueBills(custId, sales.docs) }
    val tot = bills.sumOf { it.num("pendingAmount") }
    if (tot <= 0) return
    var open by remember { mutableStateOf(false) }
    var cash by remember { mutableStateOf("") }; var upi by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(C.RedSoft).padding(10.dp)) {
        Row(Modifier.fillMaxWidth().press { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text("Sale udhari (Due)", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(Fmt.rs(Math.round(tot).toDouble()) + if (open) "  −" else "  +", color = C.Red, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        if (open) {
            bills.forEach { s -> KV("${Fmt.date(s["date"] ?: s["createdAt"])} · ${s.str("invoiceNo").ifBlank { "Bill " + s.str("id").takeLast(4) }}", Fmt.rs(Math.round(s.num("pendingAmount")).toDouble()), C.Red) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                FField(cash, { cash = it }, "Cash", Modifier.weight(1f), number = true, prefix = "₹")
                FField(upi, { upi = it }, "UPI", Modifier.weight(1f), number = true, prefix = "₹")
                Text(if (busy) "..." else "Jama", color = C.Red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.press {
                    val c = cash.toDoubleOrNull() ?: 0.0; val u = upi.toDoubleOrNull() ?: 0.0
                    if (c + u <= 0) { toast(ctx, "Cash ya UPI rakam likho"); return@press }
                    if (c + u > tot + 0.5) { toast(ctx, "Udhari sirf ${Fmt.rs(Math.round(tot).toDouble())} hai. Isse zyada nahi le sakte."); return@press }
                    ask = true
                })
            }
        }
    }
    if (ask) {
        val c = cash.toDoubleOrNull() ?: 0.0; val u = upi.toDoubleOrNull() ?: 0.0
        AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card,
            text = { Text("$name ki Sale udhari me ${Fmt.rs(Math.round(c + u).toDouble())} jama karein?\n(Cash ₹${QuickJs(c)}, UPI ₹${QuickJs(u)})") },
            confirmButton = { TextButton({
                ask = false; busy = true
                scope.launch {
                    try {
                        val lk = try { Writer.checkLock() } catch (_: Exception) { null }
                        LoanTools.payDue(custId, name, bills, c, u, lk)
                        cash = ""; upi = ""
                        toast(ctx, "✅ ${Fmt.rs(Math.round(c + u).toDouble())} udhari me jama ho gaya" + (lk?.let { " (cashbook ${it.target.dayOfMonth}/${it.target.monthValue} par, din lock tha)" } ?: ""))
                    } catch (e: Exception) { toast(ctx, "Due jama nahi hua: " + (if (e is IllegalStateException) e.message else Repo.friendly(e))) } finally { busy = false }
                }
            }) { Text("Haan, jama", color = C.Ink) } },
            dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Text2) } })
    }
}

/** Girvi list me grahak ka ✓ (toggleCustomerAuditCheck) */
@Composable
fun CustAuditTick(active: List<Doc>, closed: List<Doc>, closedTab: Boolean) {
    if (Repo.isSalesman) return
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    val ls = (active + closed).filter { it.str("status") == if (closedTab) "closed" else "active" }
    if (ls.isEmpty()) return
    val all = ls.all { LoanTools.audited(it) }
    Text(if (all) "✓" else "○", color = if (all) C.Green else C.Text3, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 6.dp).press { scope.launch { try { LoanTools.toggleAuditAll(ls) } catch (e: Exception) { toast(ctx, Repo.friendly(e)) } } })
}

/** clearAllAuditChecks */
@Composable
fun ClearAuditLink(all: List<Doc>) {
    if (Repo.isSalesman) return
    val n = all.count { com.bharti.pro.data.truthy(it["auditCheckedAt"]) }
    if (n == 0) return
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    Text("✓ $n check hue · sab hatao", color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { ask = true })
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card,
        text = { Text("Kya aap sabhi $n checked loans ke Right (✓) nishan hatana chahte hain?") },
        confirmButton = { TextButton({ ask = false; scope.launch { try { LoanTools.clearAudit(all); toast(ctx, "Sabhi Right (✓) nishan hata diye gaye hain!") } catch (e: Exception) { toast(ctx, "Reset karne me error aayi.") } } }) { Text("Haan", color = C.Red) } },
        dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Text2) } })
}

/** saveBulkOldLoans: purani diary ki kai girvi ek saath (cashbook me asar nahi) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OldLoansSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    var cust by remember { mutableStateOf<Doc?>(null) }
    var q by remember { mutableStateOf("") }
    class R { var day by mutableStateOf<LocalDate?>(null); var desc by mutableStateOf(""); var wt by mutableStateOf(""); var amt by mutableStateOf(""); var rate by mutableStateOf("2"); val jama = mutableStateListOf<OldJamaRow>() }
    val rows = remember { mutableStateListOf(R()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardTitle("📒 Purani diary ki girvi")
            Text("Diary me likhi purani girvi app me chadhao: rakam poori likho, aur uspe jo paisa aa chuka hai wo \"+ Purana jama\" me. Daybook / galla me kuch nahi jayega.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            val c = cust
            if (c != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Selected: ${c.str("name")} (${c.str("mobile")})", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
            } else {
                SearchBox(q, { q = it }, "Grahak ka naam ya mobile")
                val t = q.trim().lowercase()
                if (t.length >= 2) custs.docs.filter { it.str("name").lowercase().contains(t) || it.str("mobile").contains(t) }.take(6).forEach { r ->
                    Text("${r.str("name")}  (${r.str("mobile")})", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { cust = r; q = "" }.padding(vertical = 6.dp))
                }
            }
            rows.forEachIndexed { k, r ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Girvi ${k + 1}", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        if (rows.size > 1) Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { rows.removeAt(k) })
                    }
                    DateBtn("Girvi ki date", r.day ?: LocalDate.now(ZoneOffset.UTC), { r.day = it })
                    if (r.day == null) Text("Date chuno (zaroori)", color = C.Red, style = MaterialTheme.typography.bodySmall)
                    FField(r.desc, { r.desc = it }, "Saaman (khaali = Purana Gold Loan)")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FField(r.wt, { r.wt = it }, "Wajan g", Modifier.weight(1f), number = true)
                        FField(r.amt, { r.amt = it }, "Rakam", Modifier.weight(1.2f), number = true, prefix = "₹")
                        FField(r.rate, { r.rate = it }, "Byaaj %", Modifier.weight(0.8f), number = true)
                    }
                    OldJamaRows(r.jama, "is girvi par jo paisa aa chuka hai") // v171
                }
            }
            Text("+ Aur girvi", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { rows.add(R()) })
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
            FButton("Sab save karo", busy = busy) {
                err = null
                val cc = cust ?: run { err = "Pehle ek Customer select karein!"; return@FButton }
                if (rows.any { it.day == null }) { err = "Sabhi loans mein Date daalna zaroori hai!"; return@FButton }
                if (rows.any { (it.amt.toDoubleOrNull() ?: 0.0) <= 0 }) { err = "Sabhi loans mein valid Amount daalna zaroori hai!"; return@FButton }
                rows.firstNotNullOfOrNull { oldJamaErr(it.jama) }?.let { e -> err = e; return@FButton }
                busy = true
                scope.launch {
                    try {
                        val nos = LoanTools.saveOld(cc.str("id"), rows.map { LoanTools.OldRow(it.day!!, it.desc, it.wt.toDoubleOrNull() ?: 0.0, it.amt.toDoubleOrNull() ?: 0.0, it.rate.toDoubleOrNull() ?: 2.0, oldJamaList(it.jama)) })
                        toast(ctx, "✅ ${nos.size} purane loan ban gaye (#${nos.joinToString(", #")}). Cashbook me koi asar nahi.")
                        onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
        }
    }
}
