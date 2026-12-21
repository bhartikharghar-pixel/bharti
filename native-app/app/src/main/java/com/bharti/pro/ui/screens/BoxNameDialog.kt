package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.BoxNames
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/**
 * v105: Naya box banao (old = null) ya box ka naam badlo. Naam + number = "SBOX 5", plastic wazan optional.
 * onDone(naya naam) save hone ke baad.
 */
@Composable
fun BoxNameDialog(old: String?, oldTare: Double, onClose: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val m = old?.let { Regex("^(.*?)[\\s-]*(\\d+)\\s*$").find(it.trim()) }
    var naam by remember { mutableStateOf(m?.groupValues?.get(1)?.trim() ?: old ?: "SBOX") }
    var num by remember { mutableStateOf(m?.groupValues?.get(2) ?: "") }
    var tare by remember { mutableStateOf(if (oldTare > 0) QuickDay.js(oldTare) else "") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val full = (naam.trim() + " " + num.trim()).trim()
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, containerColor = C.Card,
        title = { Text(if (old == null) "Naya box" else "Box ka naam badlo") },
        text = {
            Column {
                if (old != null) Text("Abhi: $old", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.padding(top = 8.dp)) {
                    FField(naam, { naam = it }, "Naam, jaise SBOX", Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    FField(num, { num = it }, "No.", Modifier.width(80.dp), digitsOnly = true)
                }
                Text("Naya naam: $full", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                FLabel("Plastic ka wazan (g, pata na ho to khaali)", Modifier.padding(top = 8.dp))
                FField(tare, { tare = it }, "0.000", number = true)
                if (old != null) Text("Purane bill aur purchase me purana naam hi rahega. Abhi is box ka maal naye naam me dikhega.",
                    color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            TextButton({
                if (full.isEmpty()) { err = "Box ka naam likho"; return@TextButton }
                busy = true; err = null
                scope.launch {
                    try {
                        val t = tare.toDoubleOrNull()
                        if (old == null) BoxNames.create(full, t) else BoxNames.rename(old, full, t)
                        onDone(full)
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }) { Text(if (busy) "Ho raha hai…" else "Save karo", color = C.Ink) }
        },
        dismissButton = { TextButton({ if (!busy) onClose() }) { Text("Rehne do", color = C.Text2) } })
}
