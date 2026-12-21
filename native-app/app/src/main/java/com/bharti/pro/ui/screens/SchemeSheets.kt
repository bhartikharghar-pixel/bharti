package com.bharti.pro.ui.screens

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SchemeOps
import com.bharti.pro.data.Writer
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

private class SchemeAsk(val text: String, val act: suspend () -> String)

private fun n0(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** schemes.html "Start Custom Scheme" / "Purani BC chadhao (diary se)" */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSchemeSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    var legacy by remember { mutableStateOf(false) }
    var cust by remember { mutableStateOf<Doc?>(null) }
    var cq by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("") }
    var paidReq by remember { mutableStateOf("11") }; var bonusReq by remember { mutableStateOf("1") }
    var start by remember { mutableStateOf(LocalDate.now()) }
    val ticks = remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val a = amt.toDoubleOrNull() ?: 0.0
    val pr = paidReq.toIntOrNull() ?: 11; val br = bonusReq.toIntOrNull() ?: 1
    val months = (1..pr.coerceIn(1, 60)).map { it to SchemeOps.monthDate(start, it - 1) }
    fun on(n: Int, d: LocalDate) = ticks.value[n] ?: !d.isAfter(LocalDate.now())

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text(if (legacy) "Purani BC chadhao (diary se)" else "Nayi BC scheme", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            FChips(listOf("Nayi", "Purani (diary se)"), if (legacy) "Purani (diary se)" else "Nayi") { legacy = it != "Nayi"; ticks.value = emptyMap(); if (!legacy) start = LocalDate.now() }
            Spacer(Modifier.height(10.dp))
            FLabel("Grahak")
            val c = cust
            if (c != null) Row(Modifier.fillMaxWidth()) {
                Text("${c.str("name")} • ${c.str("mobile")}", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
            } else {
                SearchBox(cq, { cq = it }, "Naam ya mobile")
                val q = cq.trim().lowercase(); val dg = q.filter { it.isDigit() }
                if (q.length >= 2) custs.docs.filter { it.str("name").lowercase().contains(q) || (dg.length >= 3 && it.str("mobile").contains(dg)) }.take(6).forEach { r ->
                    Row(Modifier.fillMaxWidth().press { cust = r; cq = "" }.padding(vertical = 8.dp)) {
                        Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(r.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FLabel("Har mahine ki kist")
            FField(amt, { amt = it }, "₹ kist", number = true, prefix = "₹")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Grahak bharega (mahine)"); FField(paidReq, { paidReq = it }, "11", digitsOnly = true) }
                Column(Modifier.weight(1f)) { FLabel("Dukaan ka bonus (mahine)"); FField(bonusReq, { bonusReq = it }, "1", digitsOnly = true) }
            }
            Spacer(Modifier.height(8.dp))
            DateBtn("Shuru ki tareekh", start, { start = it; ticks.value = emptyMap() }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Line2("Grahak dega ($pr mahine)", Fmt.rs(a * pr))
            Line2("Dukaan ka bonus ($br mahine)", "+" + Fmt.rs(a * br), C.Purple)
            Line2("Kul maturity", Fmt.rs(a * (pr + br)), C.GoldDeep, bold = true)
            if (legacy) {
                Spacer(Modifier.height(8.dp))
                FLabel("Diary me jo mahine jama hain, unpar tick (cash book me entry nahi banegi)")
                months.chunked(4).forEach { row ->
                    FChips(row.map { (k, d) -> (if (on(k, d)) "✓ " else "") + "M$k ${d.monthValue}/${d.year % 100}" }, "") { lbl ->
                        val k = lbl.removePrefix("✓ ").removePrefix("M").substringBefore(" ").toInt()
                        val d = months.first { it.first == k }.second
                        ticks.value = ticks.value + (k to !on(k, d))
                    }
                    Spacer(Modifier.height(4.dp))
                }
                val cnt = months.count { (k, d) -> on(k, d) }
                Text("Jama: $cnt mahine = ${Fmt.rs(cnt * a)}", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge)
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton(if (legacy) "Purani BC save karo" else "BC khata kholo", busy = busy) {
                err = null; busy = true
                scope.launch {
                    try {
                        SchemeOps.create(cust?.str("id") ?: "", a, start, pr, br, if (legacy) months.filter { (k, d) -> on(k, d) }.map { it.first }.toSet() else null)
                        android.widget.Toast.makeText(ctx, if (legacy) "Purani BC chadh gayi ($pr+$br)" else "Nayi BC ($pr+$br) khul gayi", android.widget.Toast.LENGTH_LONG).show()
                        onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** schemes.html manage modal: kist jama, undo, redeem, paisa wapas, wallet se wapas, delete */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchemeManageSheet(s: Doc, onKist: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val c = custs.docs.firstOrNull { it.str("id") == s.str("customerId") }
    val cName = c?.str("name")?.ifBlank { null } ?: s.str("custName").ifBlank { "Grahak" }
    val wallet = c?.num("bcBalance") ?: 0.0
    val st = s.str("status")
    val ledger = s.list("ledger")
    val hasPays = ledger.any { it.str("status") == "paid" || it.str("status") == "bonus_applied" }
    val r = SchemeOps.retInfo(s)
    val docId = s.str("_docId").ifEmpty { s.str("id") }
    var mode by remember { mutableStateOf<String?>(null) } // "ret" | "wallet" | "redeem"
    var amt by remember { mutableStateOf("") }; var payMode by remember { mutableStateOf("Cash") }; var note by remember { mutableStateOf("") }
    var withB by remember { mutableStateOf(true) }
    var confirm by remember { mutableStateOf<SchemeAsk?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var passbook by remember { mutableStateOf(false) }
    if (passbook) BcPassbookPrintSheet(s.str("id").ifEmpty { docId }, cName) { passbook = false }

    fun ask(text: String, act: suspend (Writer.Lock?) -> String) {
        err = null; busy = true
        scope.launch {
            val l = try { Writer.checkLock() } catch (_: Exception) { null }
            busy = false
            confirm = SchemeAsk(text + (l?.let { "\n\n${it.why}\nCashbook entry agle khule din par." } ?: "")) { act(l) }
        }
    }
    confirm?.let { cf ->
        AlertDialog(onDismissRequest = { confirm = null },
            confirmButton = { TextButton({
                confirm = null; busy = true
                scope.launch {
                    try { val msg = cf.act(); android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show(); onClose() }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }) { Text("Haan", color = C.Ink) } },
            dismissButton = { TextButton({ confirm = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Pakka?") }, text = { Text(cf.text) }, containerColor = C.Card)
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("${SchemeOps.bcNo(s)} • $cName", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${Fmt.rs(s.num("amount"))}/mahina • Jama ${r.jamaM}/${SchemeOps.paidReq(s)} • " + when (st) { "active" -> "Chalu"; "completed" -> "Matured"; else -> "Band" } +
                (if (wallet > 0) " • Wallet ${Fmt.rs(wallet)}" else ""), color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 6.dp)) {
                Text("🖨 Passbook", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { passbook = true }.padding(vertical = 4.dp))
                if (st == "active") Text("💬 WhatsApp yaad", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                    scope.launch { bcWhatsAppReminder(ctx, s, c?.str("mobile") ?: "") }
                }.padding(vertical = 4.dp))
            }
            Spacer(Modifier.height(12.dp))
            val light = SolidColor(C.Field)
            if (st == "active") { FButton("Kist jama karo") { onKist() }; Spacer(Modifier.height(8.dp)) }
            if (st == "completed") { FButton("Redeem: ${Fmt.rs(s.num("amount") * (SchemeOps.paidReq(s) + SchemeOps.bonusReq(s)))} wallet me") { mode = "redeem"; note = "" }; Spacer(Modifier.height(8.dp)) }
            if ((st == "active" || st == "completed") && r.jamaM > 0) { FButton("💵 Paisa wapas do (BC band)", brush = light, textColor = C.Ink) { mode = "ret"; withB = r.matured; amt = n0(r.paidTotal + if (r.matured) r.bonus else 0.0) }; Spacer(Modifier.height(8.dp)) }
            if (st == "redeemed" && wallet > 0) { FButton("💵 Wallet se paisa wapas do", brush = light, textColor = C.Ink) { mode = "wallet"; amt = n0(wallet) }; Spacer(Modifier.height(8.dp)) }
            if (hasPays && (st == "active" || st == "completed")) {
                Text("↶ Aakhri kist undo karo", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp).press {
                    ask("Aakhri bhari kist hata dein? Mahina phir se baaki ho jayega aur cash book me ulti entry banegi.") { l -> SchemeOps.undoLast(docId, l) }
                })
            }
            if (st == "active") {
                Text("🗑 BC khata delete karo", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp).press {
                    confirm = SchemeAsk("Ye scheme poori tarah hat jayegi. Cash book ki purani kist ki entry nahi hategi.") { SchemeOps.delete(docId); "Scheme hat gayi" }
                })
            }
            when (mode) {
                "redeem" -> {
                    Spacer(Modifier.height(8.dp))
                    FField(note, { note = it }, "Note / reference (ichha ho to)")
                    Spacer(Modifier.height(8.dp))
                    FButton("Redeem karo", busy = busy) {
                        ask("Scheme band hogi aur poori maturity grahak ke BC wallet me judegi. Bonus cash book me kharcha banega.") { l -> "Redeem ho gaya: ${Fmt.rs(SchemeOps.redeem(docId, note, l))} wallet me" }
                    }
                }
                "ret", "wallet" -> {
                    Spacer(Modifier.height(8.dp))
                    if (mode == "ret") {
                        Text("Jama: ${r.jamaM} mahine = ${Fmt.rs(r.paidTotal)}" + if (r.matured) " • Bonus ${Fmt.rs(r.bonus)}" else " • BC poori nahi hui, bonus nahi banta",
                            color = C.Text2, style = MaterialTheme.typography.bodySmall)
                        if (r.matured) FChips(listOf("Bonus ke saath", "Bina bonus"), if (withB) "Bonus ke saath" else "Bina bonus") {
                            withB = it == "Bonus ke saath"; amt = n0(r.paidTotal + if (withB) r.bonus else 0.0)
                        }
                    } else Text("Wallet me abhi ${Fmt.rs(wallet)}. Jitna wapas doge utna wallet se kam ho jayega.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    FField(amt, { amt = it }, "Wapas rakam", number = true, prefix = "₹")
                    val a = Math.round(amt.toDoubleOrNull() ?: 0.0).toDouble()
                    if (mode == "ret") {
                        val prin = Math.min(a, r.paidTotal); val bon = if (withB && r.matured) Math.max(0.0, a - r.paidTotal) else 0.0; val kaat = Math.max(0.0, r.paidTotal - a)
                        Text("Jama ka wapas ${Fmt.rs(prin)}" + (if (bon > 0) " • Bonus ${Fmt.rs(bon)}" else "") + (if (kaat > 0) " • Kaata ${Fmt.rs(kaat)}" else ""),
                            color = if (kaat > 0) C.Red else C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    FChips(listOf("Cash", "UPI", "Bank"), payMode) { payMode = it }
                    Spacer(Modifier.height(8.dp))
                    FField(note, { note = it }, "Note (ichha ho to)")
                    Spacer(Modifier.height(8.dp))
                    FButton("Paisa wapas diya, save karo", busy = busy) {
                        if (a <= 0) { err = "Wapas rakam likho"; return@FButton }
                        if (mode == "wallet") ask("$cName ko wallet se ${Fmt.rs(a)} ($payMode) wapas dein?") { l -> SchemeOps.returnWallet(docId, a, payMode, note.trim(), cName, l); "${Fmt.rs(a)} wapas diya ($payMode)" }
                        else ask("$cName ko ${SchemeOps.bcNo(s)} ka ${Fmt.rs(a)} ($payMode) wapas dein? BC band ho jayegi.") { l -> SchemeOps.returnScheme(docId, a, withB, payMode, note.trim(), cName, l); "${Fmt.rs(a)} wapas diya ($payMode), BC band" }
                    }
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(20.dp))
        }
    }
}
