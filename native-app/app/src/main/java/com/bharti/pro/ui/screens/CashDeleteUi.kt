package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.bharti.pro.data.CashLink
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.CashDelete
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun toastL(ctx: android.content.Context, m: String) = android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show()

/** v173: Cashbook ki har entry par 🗑: kya badlega dikhao, Security PIN, phir rokad + khaata ek saath (data/CashLink.kt) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashbookDelete(doc: Doc, nav: Nav) {
    if (Repo.isSalesman || !CashLink.shows(doc)) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val id = doc.str("_docId").ifEmpty { doc.str("id") }
    var look by remember(id) { mutableStateOf<CashLink.Look?>(null) }
    var busy by remember(id) { mutableStateOf(false) }
    Text(if (busy && look == null) "..." else "🗑 Hatao", color = C.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press {
        if (busy) return@press
        busy = true
        scope.launch {
            try { look = CashLink.look(id) }
            catch (e: Exception) { toastL(ctx, if (e is IllegalStateException) e.message ?: "" else "Jaanch nahi hui: " + Repo.friendly(e)) } finally { busy = false }
        }
    })
    look?.let { o ->
        var pin by remember { mutableStateOf("") }; var err by remember { mutableStateOf<String?>(null) }
        fun run(old: Boolean) {
            if (busy) return
            if (pin.isBlank()) { err = "Security PIN daalo"; return }
            busy = true; err = null
            scope.launch {
                try { CashLink.apply(id, old, pin.trim()); toastL(ctx, if (old) "Rokad se nikal gaya, khaate me purani book ke naam se hai" else "Entry hat gayi, juda hisaab bhi theek"); look = null }
                catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Nahi hua: " + Repo.friendly(e); if (err?.contains("PIN dalein") == true) pin = "" } finally { busy = false }
            }
        }
        AppSheet(onDismissRequest = { if (!busy) look = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
                Text("${Fmt.rs(Math.abs(o.tx.num("amount")))} • ${o.tx.str("category")}", color = C.Text, style = MaterialTheme.typography.titleMedium)
                Text("${Fmt.date(o.tx["date"])} • ${o.tx.str("note")}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                if (o.del) Text("Hatane par:", color = C.Text, style = MaterialTheme.typography.titleSmall)
                o.lines.forEach { Text((if (o.del) "• " else "") + it, color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 3.dp)) }
                o.warn.forEach { Text("⚠️ $it", color = C.Orange, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                if (o.del) {
                    Spacer(Modifier.height(10.dp)); FField(pin, { pin = it.take(8) }, "Security PIN", digitsOnly = true, password = true)
                    err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                    Spacer(Modifier.height(10.dp)); FButton("🗑 Hatao", brush = androidx.compose.ui.graphics.SolidColor(C.Red), textColor = androidx.compose.ui.graphics.Color.White, busy = busy) { run(false) }
                    if (o.old) { Spacer(Modifier.height(8.dp)); FButton("📒 Purani book ka tha", busy = busy) { run(true) }
                        Text("Khaate me jama rahega, sirf rokad se niklega.", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                }
                o.open?.let { t -> Spacer(Modifier.height(10.dp)); FButton(t.label) { look = null
                    when (t.kind) {
                        "loan" -> nav.go("loan/${t.id}")
                        "sale" -> nav.go(if (t.id.isEmpty()) "sales" else "sale/${t.id}")
                        "order", "repairs" -> { if (t.id.isNotEmpty()) OrderOpen.id.value = t.id; nav.go(t.kind) }
                        "merchant" -> nav.go(if (t.id.isEmpty()) "merchants" else "merchant/${t.id}")
                        else -> nav.go(t.kind)
                    } } }
            }
        }
    }
}

/** Passbook (index.html): 🗑 deletePassbookEntry (haath wali / Quick Sale) ya ⧉ deleteDuplicateEntry */
@Composable
fun PassbookDelete(doc: Doc, isDup: Boolean, all: List<Doc>) {
    if (Repo.isSalesman) return
    val canDel = CashDelete.passbookDeletable(doc)
    if (!canDel && !isDup) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Text(if (canDel) "🗑" else "⧉ Dohrayi", color = if (canDel) C.Red else C.Orange, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(start = 6.dp).press { ask = true })
    if (ask) AlertDialog(onDismissRequest = { if (!busy) ask = false }, containerColor = C.Card,
        text = { Text(if (canDel) "Kya aap is entry ko delete karna chahte hain? Isse juda account balance bhi reverse ho jayega."
            else "Ye entry dohrayi hui hai:\n\n${doc.str("note").ifBlank { doc.str("category") }}\n${Fmt.rs(doc.num("amount"))} (${doc.str("mode")})\n\nIsi din bilkul aisi ek aur entry hai. Sirf ye EK hatani hai?") },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            busy = true
            scope.launch {
                try {
                    if (canDel) toastL(ctx, CashDelete.passbookDelete(doc, all, rates)) else { CashDelete.deleteDuplicate(doc); toastL(ctx, "Dohrayi entry hata di") }
                    ask = false
                } catch (e: Exception) { toastL(ctx, if (e is IllegalStateException) e.message ?: "" else "Nahi hati: " + Repo.friendly(e)) } finally { busy = false }
            }
        }) { Text(if (busy) "..." else "Haan, hatao", color = C.Red) } },
        dismissButton = { TextButton({ if (!busy) ask = false }) { Text("Nahi", color = C.Text2) } })
}

/** cashflow.html saveContraEntry: galla se bank me jama / bank se nikaal kar galla */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContraSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var deposit by remember { mutableStateOf(true) }
    var amt by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockAsk by remember { mutableStateOf<Writer.Lock?>(null) }
    fun go(lk: Writer.Lock?) {
        busy = true
        scope.launch {
            try { CashDelete.contra(deposit, amt.toDoubleOrNull() ?: 0.0, note, lk); toastL(ctx, "Contra Voucher Saved!"); onClose() }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Contra save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    lockAsk?.let { lk ->
        AlertDialog(onDismissRequest = { lockAsk = null }, containerColor = C.Card,
            text = { Text("${lk.why}\n\nYe entry ${lk.target.dayOfMonth}/${lk.target.monthValue}/${lk.target.year} (agle din) ki date par darj hogi.") },
            confirmButton = { TextButton({ lockAsk = null; go(lk) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ lockAsk = null }) { Text("Entry mat karo", color = C.Red) } })
    }
    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🔁 Contra (Cash ↔ Bank)", color = C.Text, style = MaterialTheme.typography.titleMedium)
            FChips(listOf("Galla → Bank (jama)", "Bank → Galla (nikala)"), if (deposit) "Galla → Bank (jama)" else "Bank → Galla (nikala)") { deposit = it.startsWith("Galla") }
            FField(amt, { amt = it }, "Rakam", number = true, prefix = "₹")
            FField(note, { note = it }, if (deposit) "Cash Deposit to Bank" else "Cash Withdrawal from Bank")
            Text("Do entry banengi (ek OUT, ek IN), kul hisaab par asar nahi — sirf galla aur bank badlenge.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
            FButton("Save", busy = busy) {
                err = null
                if ((amt.toDoubleOrNull() ?: 0.0) <= 0) { err = "Enter a valid amount"; return@FButton }
                busy = true
                scope.launch { val lk = try { Writer.checkLock() } catch (_: Exception) { null }; busy = false; if (lk != null) lockAsk = lk else go(null) }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
