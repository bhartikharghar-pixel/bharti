package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OldBook
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

/** v171: "+ Purana jama" ki ek line */
class OldJamaRow { var day by mutableStateOf<LocalDate?>(null); var amt by mutableStateOf("") }

/** null = sab theek (khaali line chhod kar), warna kya kami hai */
fun oldJamaErr(l: List<OldJamaRow>): String? = when {
    l.any { it.day == null && it.amt.isNotBlank() } -> "Purane jama ki tareekh chuno"
    l.any { it.day != null && (it.amt.toDoubleOrNull() ?: 0.0) <= 0 } -> "Purane jama ki raqam daalo"
    else -> null
}
fun oldJamaList(l: List<OldJamaRow>) = l.mapNotNull { r -> r.day?.let { OldBook.Jama(it, r.amt.toDoubleOrNull() ?: 0.0) } }

@Composable
fun OldJamaRows(list: SnapshotStateList<OldJamaRow>, hint: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEachIndexed { k, r ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DateBtn(if (r.day == null) "Tareekh chuno" else "Jama ki tareekh", r.day ?: LocalDate.now(), { r.day = it }, Modifier.weight(1.1f))
                FField(r.amt, { r.amt = it }, "Jama ₹", Modifier.weight(1f), number = true, prefix = "₹")
                Text("✕", color = C.Red, style = MaterialTheme.typography.titleSmall, modifier = Modifier.press { list.removeAt(k) }.padding(8.dp))
            }
        }
        Text("+ Purana jama ($hint)", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { list.add(OldJamaRow()) }.padding(vertical = 4.dp))
    }
}

/** Purani book ka ek jama: tareekh, raqam, 🗑 (hatane se pehle puchho) */
@Composable
fun OldJamaLine(p: Map<String, Any?>, amt: Double, del: suspend () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card, title = { Text("Purana jama hata dein?") },
        text = { Text("${Fmt.date(p["date"])} ka ${Fmt.rs(amt)}. Grahak ka baaki utna wapas badh jayega. Daybook me kuch nahi badlega.") },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            busy = true
            scope.launch {
                try { del(); ask = false } catch (e: Exception) { android.widget.Toast.makeText(ctx, if (e is IllegalStateException) e.message else Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() } finally { busy = false }
            }
        }) { Text("Hatao", color = C.Red) } },
        dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Ink) } })
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${Fmt.date(p["date"])} • 📒 Purani book", color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(Fmt.rs(amt), color = C.Green, style = MaterialTheme.typography.bodyMedium)
        if (!Repo.isSalesman) Text("🗑", modifier = Modifier.press { ask = true }.padding(start = 10.dp, top = 4.dp, bottom = 4.dp))
    }
}
