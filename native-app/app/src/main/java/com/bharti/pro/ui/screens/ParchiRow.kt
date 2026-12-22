package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.PurchaseWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.util.Locale

/** v113: Purchase list me ek parchi ki ek line; dabao to andar ki line (har line alag khulti/hatti hai), "Poori parchi hatao" */
@Composable
fun ParchiRow(g: List<Doc>, names: Map<String, String>, onOpen: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val p = g.first()
    val g3 = { v: Double -> String.format(Locale.US, "%.3f g", v) }
    val name = names[p.str("merchantId")]?.ifBlank { null } ?: p.str("merchantName").ifBlank { "Vyapari" }
    val sirf = g.all { it["sirfParchi"] == true }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card,
        title = { Text("Poori parchi hatayein?") },
        text = { val w = g.mapNotNull { PurchaseWriter.deleteWarn(it, inv.docs) } // v125
            Text((if (w.isNotEmpty()) w.joinToString("\n\n") + "\n\n" else "") + "Is parchi ki ${g.size} purchase ek-ek karke hategi. Unka stock, cashbook entry aur vyapari ka khaata ulta ho jayega. Ye wapas nahi hoga.") },
        confirmButton = { TextButton({
            ask = false; busy = true; msg = null
            scope.launch {
                var done = 0; val left = ArrayList<String>()
                for (x in g) {
                    try {
                        val why = PurchaseWriter.deleteBlock(x, inv.docs)
                        if (why != null) { left += "PUR-${x.str("purchaseNo")}: $why"; continue }
                        PurchaseWriter.delete(x, rates); done++
                    } catch (e: Exception) { left += "PUR-${x.str("purchaseNo")}: " + Repo.friendly(e) }
                }
                busy = false
                if (left.isEmpty()) android.widget.Toast.makeText(ctx, "Parchi hat gayi ($done purchase)", android.widget.Toast.LENGTH_LONG).show()
                else msg = "$done hati. Ye baaki hain (dobara dabane par sirf ye):\n" + left.joinToString("\n")
            }
        }) { Text("Haan, hatao", color = C.Red) } },
        dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Text2) } })
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = C.Text, style = MaterialTheme.typography.titleSmall)
                Text("🧾 Parchi (${g.size} line)" + (if (sirf) " • sirf parchi" else "") + " • ${Fmt.date(p["date"])} • ${p.str("metal")}",
                    color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.rs(g.sumOf { it.num("totalAmount") }), color = C.Text, style = MaterialTheme.typography.titleSmall)
                val f = g.sumOf { it.num("totalFineWeight") }
                if (f > 0) Text("Fine " + g3(f), color = C.GoldDeep, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (open) {
            Spacer(Modifier.height(6.dp))
            g.forEach { x ->
                Row(Modifier.fillMaxWidth().press { onOpen(x.str("_docId")) }.padding(vertical = 5.dp)) {
                    Text("#${x.str("purchaseNo")} • ${x.str("category")} • ${x.str("purity")} • ${g3(x.num("totalNetWeight"))}",
                        color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(Fmt.rs(x.num("totalAmount")), color = C.Text, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text("Kul baaki ${Fmt.rs(g.sumOf { it.num("dueAmount") })} • diya ${Fmt.rs(g.sumOf { it.num("paidAmount") })}", color = C.Text3,
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            msg?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            if (!Repo.isSalesman) Text(if (busy) "Hat rahi hai…" else "🗑 Poori parchi hatao", color = C.Red, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp).press { if (!busy) ask = true })
        }
    }
}
