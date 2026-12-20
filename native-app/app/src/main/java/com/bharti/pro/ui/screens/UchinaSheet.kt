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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.UchinaWriter
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** Uchina: galle se kisi ko diya paisa (quick.html). Dena = seedha, wapas = Security PIN ke baad */
@Suppress("UNCHECKED_CAST")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UchinaSheet(day: String, locked: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val raw by remember { Repo.setting("rokad_uchina_list") }.collectAsStateWithLifecycle()
    val list = (raw as? List<*>)?.mapNotNull { it as? Map<String, Any?> }
    val active = UchinaWriter.activeOn(list, day)
    var name by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var back by remember { mutableStateOf<UchinaWriter.Active?>(null) }
    var pin by remember { mutableStateOf("") }
    var pinOk by remember { mutableStateOf(false) }
    var retAmt by remember { mutableStateOf("") }
    var dErr by remember { mutableStateOf<String?>(null) }

    back?.let { a ->
        val r = retAmt.toDoubleOrNull() ?: 0.0
        AlertDialog(onDismissRequest = { back = null },
            confirmButton = { TextButton({
                dErr = null
                scope.launch {
                    try {
                        if (!pinOk) { UchinaWriter.checkPin(pin.trim()); pinOk = true; retAmt = if (a.amount % 1.0 == 0.0) a.amount.toLong().toString() else a.amount.toString() }
                        else {
                            val left = UchinaWriter.giveBack(day, a.id, r, a.amount)
                            android.widget.Toast.makeText(ctx, if (left > 0) "${Fmt.rs(r)} galle me aaya, ${Fmt.rs(left)} ${a.name} ke paas baaki" else "${Fmt.rs(r)} galle me aaya", android.widget.Toast.LENGTH_LONG).show()
                            back = null
                        }
                    } catch (e: Exception) { dErr = if (e is IllegalStateException) e.message else Repo.friendly(e); if (!pinOk) pin = "" }
                }
            }) { Text(if (pinOk) "Confirm" else "Aage", color = C.Ink) } },
            dismissButton = { TextButton({ back = null }) { Text("Cancel", color = C.Text2) } },
            title = { Text("💰 ${a.name} se uchina wapas") },
            text = {
                Column {
                    Text("Kul uchina: ${Fmt.rs(a.amount)}", color = C.Text2)
                    Spacer(Modifier.height(8.dp))
                    if (!pinOk) FField(pin, { pin = it }, "Security PIN", digitsOnly = true, password = true)
                    else {
                        FField(retAmt, { retAmt = it }, "Kitna wapas aaya (galle me)", number = true, prefix = "₹")
                        val left = Math.round((a.amount - r) * 100) / 100.0
                        Text(if (r <= 0 || r > a.amount) "Sahi rakam daalo (${Fmt.rs(a.amount)} tak)" else if (left > 0) "${Fmt.rs(r)} galle me aayega, ${Fmt.rs(left)} ${a.name} ke paas rahega" else "Poora ${Fmt.rs(r)} galle me aayega, uchina khatam",
                            color = if (r <= 0 || r > a.amount) C.Red else C.Green, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                    }
                    dErr?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                }
            }, containerColor = C.Card)
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Uchina • ${Fmt.date(day)}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Galle se kisi ko diya paisa (galla ginte waqt jod kar dekha jata hai)", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            if (active.isEmpty()) Text("Kisi ke paas uchina nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            active.forEach { a ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, color = C.Text, style = MaterialTheme.typography.titleSmall)
                        Text("${Fmt.date(a.givenDate)} se", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(Fmt.rs(a.amount), color = C.Amber, style = MaterialTheme.typography.titleSmall)
                    if (!locked) Text("  Wapas", color = C.Green, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.press { back = a; pin = ""; pinOk = false; retAmt = ""; dErr = null }.padding(6.dp))
                }
            }
            Text("Kul: ${Fmt.rs(active.sumOf { it.amount })}", color = C.Ink, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            if (locked) Text("Ye din lock hai. Uchina badalne ke liye pehle Unlock karein.", color = C.Red, style = MaterialTheme.typography.bodySmall)
            else {
                FLabel("Naya uchina do")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(name, { name = it }, "Kisko (naam)", Modifier.weight(1.3f))
                    FField(amt, { amt = it }, "Rakam", Modifier.weight(1f), number = true, prefix = "₹")
                }
                val q = name.trim().lowercase()
                if (q.isNotEmpty()) (list ?: emptyList()).map { (it["name"] ?: "").toString().trim() }.distinct().filter { it.lowercase().startsWith(q) && it.lowercase() != q }.take(4).forEach { n ->
                    Text(n, color = C.Blue, style = MaterialTheme.typography.bodySmall, modifier = Modifier.press { name = n }.padding(vertical = 4.dp))
                }
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(8.dp))
                FButton("Uchina do", busy = busy) {
                    err = null; busy = true
                    scope.launch {
                        try { UchinaWriter.add(day, name, amt.toDoubleOrNull() ?: 0.0); name = ""; amt = "" }
                        catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
