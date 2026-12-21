package com.bharti.pro.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.bharti.pro.data.Cust360
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun t360(ctx: android.content.Context, m: String) = android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show()
private fun errMsg(e: Exception) = if (e is IllegalStateException) e.message ?: "" else "Save nahi hua: " + Repo.friendly(e)

/** Customers list ke upar: Pipeline, + Lead, same mobile, bina number, Hindi naam (sirf malik) */
@Composable
fun CustToolsRow(custs: List<Doc>) {
    if (Repo.isSalesman) return
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val orders by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val deps by remember { Repo.live("deposits") }.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<String?>(null) }
    val leads = remember(custs) { Cust360.pipeline(custs) }
    val dups = remember(custs) { Cust360.dupGroups(custs) }
    val noMob = remember(custs) { Cust360.noMobile(custs) }
    val hiN = remember(custs, sales.docs, loans.docs, orders.docs, deps.docs) { Cust360.hiPending(custs, sales.docs, loans.docs, orders.docs, deps.docs) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("pipe", "🎯 Pipeline (${leads.size})", true), Triple("lead", "+ Lead", true), Triple("dup", "📱 Same mobile (${dups.size})", dups.isNotEmpty()),
            Triple("nomob", "☎️ Bina number (${noMob.size})", noMob.isNotEmpty()), Triple("hi", "अ Hindi naam (${hiN.size})", hiN.isNotEmpty())).forEach { (k, l, show) ->
            if (show) Text(l, color = C.Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(C.Field).press { sheet = k }.padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
    when (sheet) {
        "pipe" -> PipelineSheet(leads) { sheet = null }
        "lead" -> LeadSheet(custs, null) { sheet = null }
        "dup" -> FixMobileSheet("📱 Same mobile wale grahak", dups.flatMap { it.second }, custs, true) { sheet = null }
        "nomob" -> FixMobileSheet("☎️ Bina number / galat number", noMob, custs, false) { sheet = null }
        "hi" -> HindiNameSheet(hiN) { sheet = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = C.Text, style = MaterialTheme.typography.titleMedium)
            content()
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** CRM pipeline (renderCrmTable) — chalu lead / kaam; offer bhejo, update likho, ho gaya */
@Composable
fun PipelineSheet(leads: List<Cust360.Lead>, onClose: () -> Unit) {
    Sheet("🎯 Pipeline (follow-up / kaam)", onClose) {
        if (leads.isEmpty()) Text("Koi chalu follow-up ya kaam nahi. Naya walk-in \"+ Lead\" se jodo.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        leads.forEach { LeadCard(it) }
    }
}

@Composable
fun LeadCard(ld: Cust360.Lead) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val q = ld.q; val c = ld.c
    var upd by remember { mutableStateOf<String?>(null) }
    var doneAsk by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("${c.str("name")} • ${c.str("mobile")}", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("${q.str("item")} — ${q.str("reason")}" + (if (q.str("price").isNotBlank()) " • Budget ₹${q.str("price")}" else ""), color = C.Text2, style = MaterialTheme.typography.bodySmall)
        if (q.str("task").isNotBlank() && !(q.str("reason") == "Kaam (Yaad)" && q.str("task") == q.str("item"))) Text("📋 ${q.str("task")}", color = C.GoldDeep, style = MaterialTheme.typography.bodySmall)
        if (q.str("occasion").isNotBlank() && q.str("occasion") != "None") Text("🎉 ${q.str("occasion")} ${q.str("date")}", color = C.Purple, style = MaterialTheme.typography.bodySmall)
        else if (q.str("reason") == "Kaam (Yaad)" && (q.str("dueDate").isNotBlank() || q.str("date").isNotBlank())) Text("📌 ${q.str("dueDate").ifBlank { q.str("date") }} tak", color = C.Orange, style = MaterialTheme.typography.bodySmall)
        ((q["history"] as? List<*>) ?: emptyList<Any>()).take(3).forEach { h -> Text("• $h", color = C.Text3, style = MaterialTheme.typography.labelSmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
            val off = Cust360.offerFor(q)
            if (off == null) Text("✓ Ho gaya", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { doneAsk = true })
            else Text(off.first, color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                scope.launch {
                    try {
                        Cust360.offerSent(c, ld.idx, off.second)
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${Cust360.waPhone(c.str("mobile"))}?text=" + Uri.encode(Cust360.waText(c.str("name"), off.second)))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) { t360(ctx, errMsg(e)) }
                }
            })
            Text("+ Update likho", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { upd = "" })
        }
    }
    upd?.let { v ->
        AlertDialog(onDismissRequest = { upd = null }, containerColor = C.Card, title = { Text("Kya hua? (grahak ka jawab / kaam)") },
            text = { FField(v, { upd = it }, "Update") },
            confirmButton = { TextButton({ val tx = upd ?: ""; upd = null; scope.launch { try { Cust360.followUp(c, ld.idx, tx) } catch (e: Exception) { t360(ctx, errMsg(e)) } } }) { Text("Save", color = C.Ink) } },
            dismissButton = { TextButton({ upd = null }) { Text("Nahi", color = C.Text2) } })
    }
    if (doneAsk) AlertDialog(onDismissRequest = { doneAsk = false }, containerColor = C.Card, text = { Text("Ye kaam ho gaya? Pipeline se hat jayega (customer ke 360 me record rahega).") },
        confirmButton = { TextButton({ doneAsk = false; scope.launch { try { Cust360.markDone(c, ld.idx) } catch (e: Exception) { t360(ctx, errMsg(e)) } } }) { Text("Haan", color = C.Green) } },
        dismissButton = { TextButton({ doneAsk = false }) { Text("Nahi", color = C.Text2) } })
}

/** openLeadModal / saveLead */
@Composable
fun LeadSheet(custs: List<Doc>, forCust: Doc?, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(forCust?.str("name") ?: "") }; var mob by remember { mutableStateOf(forCust?.str("mobile") ?: "") }
    var item by remember { mutableStateOf("") }; var task by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf(Cust360.REASONS[0]) }; var price by remember { mutableStateOf("") }
    var occ by remember { mutableStateOf("None") }; var date by remember { mutableStateOf<LocalDate?>(null) }
    var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }
    Sheet("🎯 Naya walk-in / lead", onClose) {
        FField(name, { name = it }, "Naam"); FField(mob, { mob = it }, "Mobile", digitsOnly = true)
        FField(item, { item = it }, "Kya dekha (item)"); FField(task, { task = it }, "Kaam / kya karna hai (optional)")
        FLabel("Kyun nahi liya"); FChips(Cust360.REASONS, reason, scroll = true) { reason = it }
        FField(price, { price = it }, "Budget ₹ (optional)", number = true)
        FLabel("Mauka"); FChips(Cust360.OCCASIONS, occ) { occ = it }
        DateBtn("Tareekh (optional)", date ?: LocalDate.now(), { date = it })
        err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
        FButton("Pipeline me jodo", busy = busy) {
            busy = true; err = null
            scope.launch {
                try { Cust360.saveLead(name.trim(), mob.trim(), item.trim(), task.trim(), reason, price.trim(), occ, date?.toString() ?: "", custs); t360(ctx, "Pipeline me jud gaya"); onClose() }
                catch (e: Exception) { err = errMsg(e) } finally { busy = false }
            }
        }
    }
}

/** saveDupMobile / saveNoMobile */
@Composable
private fun FixMobileSheet(title: String, list: List<Doc>, custs: List<Doc>, dup: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    Sheet(title, onClose) {
        if (!dup) SearchBox(q, { q = it }, "Naam")
        val shown = list.filter { q.isBlank() || it.str("name").lowercase().contains(q.trim().lowercase()) }
        if (shown.isEmpty()) Text(if (dup) "Ab koi same mobile number nahi hai ✓" else "Sabka number theek hai ✓", color = C.Green, style = MaterialTheme.typography.bodyMedium)
        shown.forEach { c ->
            var v by remember(c.str("_docId")) { mutableStateOf(if (dup) c.str("mobile") else "") }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1.2f)) {
                    Text(c.str("name").ifBlank { "Customer" }, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(if (dup) "📱 ${Cust360.norm(c["mobile"])}" else c.str("mobile").ifBlank { "number nahi" }, color = C.Text3, style = MaterialTheme.typography.labelSmall)
                }
                FField(v, { v = it }, "10 ank", Modifier.weight(1f), digitsOnly = true)
                Text("Save", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                    scope.launch {
                        try { if (dup) Cust360.saveDupMobile(c, v, custs) else Cust360.saveNoMobile(c, v, custs); t360(ctx, "Number save ho gaya") }
                        catch (e: Exception) { t360(ctx, if (e is IllegalStateException) e.message ?: "" else "Number save nahi hua. Internet check karke dobara try karein.") }
                    }
                })
            }
        }
    }
}

/** Hindi naam bharo (saveHiName) — sabse haal ke grahak pehle */
@Composable
private fun HindiNameSheet(list: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }; var count by remember { mutableStateOf(25) }
    Sheet("अ Hindi naam bharo", onClose) {
        Text("Bill / parchi par Hindi naam chhapta hai. Phone ke keyboard me Hindi chuno ya bol kar likho.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        SearchBox(q, { q = it }, "Naam ya mobile")
        val f = list.filter { q.isBlank() || it.str("name").lowercase().contains(q.trim().lowercase()) || it.str("mobile").contains(q.trim()) }
        if (f.isEmpty()) Text("Sabke Hindi naam bhare hain 👍", color = C.Green, style = MaterialTheme.typography.bodyMedium)
        f.take(count).forEach { c ->
            var v by remember(c.str("_docId")) { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(c.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(c.str("mobile"), color = C.Text3, style = MaterialTheme.typography.labelSmall)
                }
                FField(v, { v = it }, "हिंदी नाम", Modifier.weight(1f))
                Text("✓", color = C.Green, style = MaterialTheme.typography.titleMedium, modifier = Modifier.press {
                    scope.launch { try { Cust360.saveHi(c, v) } catch (e: Exception) { t360(ctx, errMsg(e)) } }
                })
            }
        }
        if (f.size > count) Text("Aur dikhao (${f.size - count} aur)", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { count += 25 })
    }
}

/** Customer detail me: coins, is grahak ki pipeline, + lead, Udhari me lagao */
@Composable
fun Cust360Card(c: Doc, sales: List<Doc>) {
    if (Repo.isSalesman) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val deps by remember { Repo.live("deposits") }.collectAsStateWithLifecycle()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val coins = remember(c, sales) { Cust360.coins(c, sales) }
    var redeem by remember { mutableStateOf<String?>(null) }
    var lead by remember { mutableStateOf(false) }
    var adj by remember { mutableStateOf<Cust360.DepRow?>(null) }
    val id = c.str("id")
    val leads = c.list("inquiries").mapIndexedNotNull { i, q -> if (q["status"] == "Done") null else Cust360.Lead(c, i, q) }
    val adjRows = remember(deps.docs, id) { Cust360.adjustable(id, deps.docs) }
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🪙 Loyalty Coins: $coins", color = C.GoldDeep, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("Redeem", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { if (coins <= 0) t360(ctx, "Is grahak ke paas redeem karne ko coins nahi hain.") else redeem = "" })
        }
        Text("Making ka 10% = coins. 1 coin = ₹1 chhoot (bill me haath se chhoot lagao).", color = C.Text3, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🎯 Follow-up / kaam (${leads.size})", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("+ Lead", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { lead = true })
        }
        leads.forEach { Spacer(Modifier.height(4.dp)); LeadCard(it) }
        if (adjRows.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Grahak ka Jama (Deposit) alag pada hai aur Udhari Diya bhi baaki hai. Agar ye jama usi udhari ka paisa tha to \"Udhari me lagao\" dabao — shuddh baaki wahi rahega, cashbook me nayi entry nahi.",
                color = C.Text2, style = MaterialTheme.typography.bodySmall)
            adjRows.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Jama ${Fmt.date(r.dep["date"])}: ${Fmt.rs(r.dep.num("amount"))}" + if (r.left < r.dep.num("amount")) " (bacha ${Fmt.rs(r.left)})" else "", color = C.Text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text("Udhari me lagao", color = C.Purple, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { adj = r })
                }
            }
        }
    }
    if (lead) LeadSheet(custs.docs, c) { lead = false }
    redeem?.let { v ->
        AlertDialog(onDismissRequest = { redeem = null }, containerColor = C.Card, title = { Text("Grahak ke paas $coins coins") },
            text = { Column { Text("Aaj ke bill me kitne coins ki chhoot? (1 coin = ₹1)", color = C.Text2, style = MaterialTheme.typography.bodySmall); FField(v, { redeem = it }, "Coins", digitsOnly = true) } },
            confirmButton = { TextButton({
                val a = (redeem ?: "").toIntOrNull() ?: 0; redeem = null
                scope.launch { try { Cust360.redeem(c, a, coins); t360(ctx, "$a coins redeem ho gaye! Sales / bill me ₹$a ki chhoot haath se lagao.") } catch (e: Exception) { t360(ctx, errMsg(e)) } }
            }) { Text("Kaato", color = C.Ink) } },
            dismissButton = { TextButton({ redeem = null }) { Text("Nahi", color = C.Text2) } })
    }
    adj?.let { r ->
        val mx = Cust360.maxAdjust(id, r, deps.docs)
        var v by remember(r) { mutableStateOf(com.bharti.pro.data.QuickDay.js(mx)) }
        val amt = Math.floor((v.replace(",", "").toDoubleOrNull() ?: 0.0) * 100 + 0.5) / 100
        val p = if (amt > 0 && amt <= mx + 0.005) Cust360.plan(id, amt, deps.docs) else emptyList()
        AlertDialog(onDismissRequest = { adj = null }, containerColor = C.Card, title = { Text("Jama ko Udhari Diya me lagao") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Jama ${Fmt.date(r.dep["date"])}: ${Fmt.rs(r.dep.num("amount"))} · zyada se zyada ${Fmt.rs(mx)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                FField(v, { v = it }, "Rakam", number = true, prefix = "₹")
                p.forEach { (u, x) -> Text("• Udhari Diya ${Fmt.date(u["date"])}: baaki ${Fmt.rs(u.num("amount"))} → ${Fmt.rs(u.num("amount") - x)}", color = C.Text, style = MaterialTheme.typography.bodySmall) }
                Text("Cashbook me koi nayi entry nahi banegi (paisa pehle hi aa chuka hai).", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            } },
            confirmButton = { TextButton({
                if (amt <= 0) { t360(ctx, "Sahi raqam daalo."); return@TextButton }
                if (amt > mx + 0.005) { t360(ctx, "${Fmt.rs(mx)} se zyada nahi laga sakte."); return@TextButton }
                adj = null
                scope.launch {
                    try { val f = Cust360.applyDep(c, r.dep, amt, deps.docs); t360(ctx, if (f.isEmpty()) "${Fmt.rs(amt)} Udhari Diya me lag gaya." else "Jama ghat gaya, par ye Udhari Diya update nahi hua: ${f.joinToString()}. Dues & Deposit page par haath se theek karein.") }
                    catch (e: Exception) { t360(ctx, "Kuch save nahi hua. Internet check karke dobara try karein.") }
                }
            }) { Text("Haan, lagao", color = C.Purple) } },
            dismissButton = { TextButton({ adj = null }) { Text("Nahi", color = C.Text2) } })
    }
}

/** saveCustDue: bill ka baaki (Cash / UPI / Bank Transfer / Card, tareekh) */
@Composable
fun CustDueDialog(s: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val due = s.num("pendingAmount")
    var amt by remember { mutableStateOf(com.bharti.pro.data.QuickDay.js(due)) }
    var mode by remember { mutableStateOf("Cash") }; var day by remember { mutableStateOf(LocalDate.now()) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, containerColor = C.Card, title = { Text("Baaki lo • Bill ${s.str("invoiceNo").ifBlank { s.str("id") }}") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Bill ${Fmt.rs(s.num("grandTotal"))} | Jama ${Fmt.rs(s.num("paidAmount"))} | Baaki ${Fmt.rs(due)}", color = C.Red, style = MaterialTheme.typography.bodySmall)
            FField(amt, { amt = it }, "Rakam", number = true, prefix = "₹")
            FChips(listOf("Cash", "UPI", "Bank Transfer", "Card"), mode, scroll = true) { mode = it }
            DateBtn("Tareekh", day, { day = it })
        } },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            busy = true
            scope.launch {
                try {
                    val lk = try { Writer.checkLock(day) } catch (_: Exception) { null }
                    val left = Cust360.custDue(s.str("_docId").ifEmpty { s.str("id") }, amt.toDoubleOrNull() ?: 0.0, mode, day, lk)
                    t360(ctx, "✅ ${Fmt.rs(amt.toDoubleOrNull() ?: 0.0)} jama ho gaye. Baaki ab ${Fmt.rs(left)}" + (lk?.let { " (cashbook ${it.target.dayOfMonth}/${it.target.monthValue} par, din lock tha)" } ?: ""))
                    onClose()
                } catch (e: Exception) { t360(ctx, if (e is IllegalStateException) e.message ?: "" else "Paisa jama nahi hua. Internet check karke dobara try karein.") } finally { busy = false }
            }
        }) { Text(if (busy) "..." else "Jama karo", color = C.Green) } },
        dismissButton = { TextButton({ if (!busy) onClose() }) { Text("Nahi", color = C.Text2) } })
}
