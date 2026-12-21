package com.bharti.pro.ui.screens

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
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SaleDue
import com.bharti.pro.data.Writer
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Bill ka baaki paisa jama (sales.html dueModal): raqam, Cash / UPI, tareekh */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleDueSheet(s: Doc, custName: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val due = anyNum(s["pendingAmount"])
    var amt by remember { mutableStateOf(if (due > 0) Math.round(due).toString() else "") }
    var mode by remember { mutableStateOf("Cash") }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var askLock by remember { mutableStateOf<Writer.Lock?>(null) }
    var done by remember { mutableStateOf<SaleDue.Done?>(null) }
    val inv = s.str("invoiceNo").ifBlank { s.str("id") }

    fun go(lock: Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try { done = SaleDue.save(s.str("_docId").ifBlank { s.str("id") }, amt.toDoubleOrNull() ?: 0.0, mode == "Cash", day, lock) }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Paisa jama nahi hua. Internet check karke dobara try karein. (" + Repo.friendly(e) + ")" }
            finally { busy = false }
        }
    }
    fun start() {
        val a = amt.toDoubleOrNull() ?: 0.0
        if (a <= 0) { err = "Raqam daalein."; return }
        if (a > due + 0.5) { err = "Baki sirf ${Fmt.rs(due)} hai. Isse zyada nahi le sakte."; return }
        busy = true; err = null
        scope.launch {
            val l = try { Writer.checkLock(day) } catch (_: Exception) { null }
            busy = false
            if (l != null) askLock = l else go(null)
        }
    }

    askLock?.let { l ->
        AlertDialog(onDismissRequest = { askLock = null },
            confirmButton = { TextButton({ askLock = null; go(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ askLock = null }) { Text("Entry mat karo", color = C.Text2) } },
            text = { Text("${l.why}\n\nCashbook me ye entry ${Fmt.date(l.target.toString())} (agle khule din) ki date par darj hogi.") }, containerColor = C.Card)
    }
    done?.let { d ->
        AlertDialog(onDismissRequest = { done = null; onClose() },
            confirmButton = { TextButton({ done = null; onClose() }) { Text("OK", color = C.Ink) } },
            text = { Text("✅ ${Fmt.rs(amt.toDoubleOrNull() ?: 0.0)} jama ho gaye. Bill ${d.inv} ka baki ab ${Fmt.rs(d.left)} hai." + (d.cashWarn?.let { "\n\n⚠ $it" } ?: "")) }, containerColor = C.Card)
    }

    ModalBottomSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 22.dp).navigationBarsPadding()) {
            Text("Baaki paisa jama", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            Text("Bill $inv" + (if (custName.isNotBlank()) " — $custName" else "") + "\nBill: ${Fmt.rs(anyNum(s["grandTotal"]))} • Baki: ${Fmt.rs(due)}",
                color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            FLabel("Raqam")
            FField(amt, { amt = it.filter { c -> c.isDigit() || c == '.' } }, "0", number = true, prefix = "₹")
            Spacer(Modifier.height(10.dp))
            FLabel("Kaise mila")
            FChips(listOf("Cash", "UPI / Bank"), if (mode == "Cash") "Cash" else "UPI / Bank") { mode = if (it == "Cash") "Cash" else "Bank" }
            Spacer(Modifier.height(10.dp))
            DateBtn("Tareekh", day, { if (!it.isAfter(LocalDate.now())) day = it })
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton(if (busy) "Jama ho raha hai…" else "Jama karo", busy = busy) { if (!busy) start() }
        }
    }
}
