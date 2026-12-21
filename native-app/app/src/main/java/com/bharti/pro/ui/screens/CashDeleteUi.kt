package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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

/** Cashbook (cashflow.html deleteManualTx): sirf haath wali entry par 🗑 */
@Composable
fun CashbookDelete(doc: Doc) {
    if (Repo.isSalesman || !CashDelete.cashbookDeletable(doc)) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<CashDelete.Plan?>(null) }
    var busy by remember { mutableStateOf(false) }
    Text(if (busy) "..." else "🗑 Hatao", color = C.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press {
        if (busy) return@press
        busy = true
        scope.launch {
            try {
                val p = CashDelete.cashbookPlan(doc.str("_docId").ifEmpty { doc.str("id") })
                if (p == null) toastL(ctx, "Entry nahi mili (shayad pehle hi hat chuki)") else plan = p
            } catch (e: Exception) { toastL(ctx, if (e is IllegalStateException) e.message ?: "" else "Jaanch nahi hui: " + Repo.friendly(e)) } finally { busy = false }
        }
    })
    plan?.let { p ->
        AlertDialog(onDismissRequest = { if (!busy) plan = null }, containerColor = C.Card,
            title = { Text("${Fmt.rs(doc.num("amount"))} • ${doc.str("category")}") },
            text = { Text(p.message) },
            confirmButton = { TextButton({
                if (busy) return@TextButton
                busy = true
                scope.launch {
                    try { CashDelete.cashbookRun(p); toastL(ctx, if (p.jude.isNotEmpty()) "Entry aur juda hisaab hat gaya" else "Entry hat gayi"); plan = null }
                    catch (e: Exception) { toastL(ctx, "Delete nahi hua. Dobara try karein. (" + Repo.friendly(e) + ")") } finally { busy = false }
                }
            }) { Text(if (busy) "..." else "Haan, hatao", color = C.Red) } },
            dismissButton = { TextButton({ if (!busy) plan = null }) { Text("Nahi", color = C.Text2) } })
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
    ModalBottomSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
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
