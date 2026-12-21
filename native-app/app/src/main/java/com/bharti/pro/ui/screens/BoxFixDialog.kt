package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.BoxFix
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.util.Locale

/** v110: Purane box jodo me "🧹 Bina product theek karo" - pehle list, haan par hi badlav */
@Composable
fun BoxFixButton(inv: List<Doc>) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val fixes = remember(inv) { BoxFix.list(inv) }
    val left = remember(inv) { BoxFix.leftBoxes(inv) }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (fixes.isEmpty() && left.isEmpty()) return
    Text("🧹 Bina product theek karo" + if (fixes.isNotEmpty()) " (${fixes.size})" else "", color = C.Blue,
        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(vertical = 6.dp).press { open = true })
    if (open) AlertDialog(onDismissRequest = { if (!busy) open = false }, containerColor = C.Card,
        title = { Text("Bina product theek karun?") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (fixes.isEmpty()) Text("Apne aap theek hone wala koi item nahi.", color = C.Text2)
                fixes.forEach { f ->
                    val w = String.format(Locale.US, "%.3f g", Calc.itemWt(f.item))
                    Text(if (f.close) "${f.cat}: khaali item (0 g) band hoga" else "${f.cat}: $w → ${f.product}",
                        color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
                }
                if (left.isNotEmpty()) Text("In box me ek se zyada product hain, inka product khud chuno: ${left.joinToString()}",
                    color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                Text("Kul wazan nahi badlega.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            if (fixes.isNotEmpty()) TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try { BoxFix.apply(fixes); android.widget.Toast.makeText(ctx, "✅ ${fixes.size} item theek ho gaye", android.widget.Toast.LENGTH_LONG).show(); open = false }
                    catch (e: Exception) { android.widget.Toast.makeText(ctx, "Nahi hua: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() }
                    finally { busy = false }
                }
            }) { Text(if (busy) "Ho raha hai…" else "Haan, theek karo") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { open = false }) { Text("Rehne do") } })
}
