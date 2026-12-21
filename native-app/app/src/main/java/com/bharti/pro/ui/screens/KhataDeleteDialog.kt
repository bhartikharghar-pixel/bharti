package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.KhataDelete
import com.bharti.pro.data.MerchantStatement
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** Khaate ki galat entry delete (merchants.html khDelModal): Security PIN, phir sab ulta */
@Composable
fun KhataDeleteDialog(merchantId: String, t: MerchantStatement.Tx, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<String?>(null) }
    val amt = listOf(if (t.cash != 0.0) "₹" + MerchantStatement.inr(Math.abs(t.cash)) else "", if (t.gold != 0.0) MerchantStatement.w3(Math.abs(t.gold)) + " g Sona" else "",
        if (t.silver != 0.0) MerchantStatement.w3(Math.abs(t.silver)) + " g Chandi" else "").filter { it.isNotEmpty() }.joinToString(" + ").ifEmpty { "—" }
    val first = listOf(t.cash, t.gold, t.silver).firstOrNull { it != 0.0 } ?: 0.0
    val side = if (first > 0) "AAYA (Jama)" else "GAYA (Nama)"
    fun run(ok: Boolean) {
        if (busy) return
        busy = true; err = null
        scope.launch {
            try {
                KhataDelete.delete(merchantId, t, pin, ok)
                android.widget.Toast.makeText(ctx, if (t.oldId != null) "Purani entry delete ho gayi" else "Entry delete ho gayi", android.widget.Toast.LENGTH_SHORT).show(); onClose()
            } catch (e: KhataDelete.NeedConfirm) { ask = e.message }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Delete nahi hua: " + Repo.friendly(e); if (err?.contains("PIN") == true) pin = "" }
            finally { busy = false }
        }
    }
    ask?.let { msg ->
        AlertDialog(onDismissRequest = { ask = null }, containerColor = C.Card, text = { Text(msg) },
            confirmButton = { TextButton({ ask = null; run(true) }) { Text("Haan, sirf khaate se", color = C.Red) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Text2) } })
    }
    AlertDialog(onDismissRequest = onClose, containerColor = C.Card, title = { Text("Entry delete karein?") },
        text = {
            Column {
                Text("${java.time.Instant.ofEpochMilli(t.date).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.ENGLISH))} · $side: $amt",
                    color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("Delete karne par party ka balance, Cashflow/Rojmel, purchase bill aur stock — sab wapas pehle jaisa ho jayega.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                FField(pin, { pin = it.filter { c -> c.isDigit() }.take(8) }, "Security PIN", digitsOnly = true)
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton({ run(false) }, enabled = !busy) { Text(if (busy) "Delete ho raha hai..." else "Haan, Delete karo", color = C.Red) } },
        dismissButton = { TextButton(onClose) { Text("Nahi", color = C.Text2) } })
}
