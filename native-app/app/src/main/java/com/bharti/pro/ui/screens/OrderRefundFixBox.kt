package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderRefundFix
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.TapBtn
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** v165: bill hue order me galat "wapas diya" ho to theek karne ka dabba (OrderRefundFix) */
@Composable
fun OrderRefundFixBox(o: Doc) {
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    var x by remember(o["id"]) { mutableStateOf<OrderRefundFix.Info?>(null) }
    var open by remember { mutableStateOf(false) }
    var way by remember { mutableStateOf("Bill me jodo") }
    var mode by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(o["id"], o["excessRefund"]) { x = try { OrderRefundFix.find(o) } catch (_: Exception) { null } }
    val i = x ?: return
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF3E0)).padding(12.dp)) {
        Text("Is bill me grahak ko ${Fmt.rs(i.amount)} (${i.mode}) wapas likha hai. Wapas diya hi nahi tha?", color = Color(0xFF9A3412), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        TapBtn("Wapsi theek karo", C.Amber) { mode = i.inMode; err = null; open = true }
    }
    if (open) AlertDialog(onDismissRequest = { if (!busy) open = false }, containerColor = C.Card,
        title = { Text("${i.inv}: wapsi theek karo", style = MaterialTheme.typography.titleMedium) },
        text = { Column {
            FLabel("${Fmt.rs(i.amount)} ka kya karna hai?")
            FChips(listOf("Bill me jodo", "Khaate me jama"), way) { way = it }
            if (i.inId != null) { Spacer(Modifier.height(10.dp)); FLabel("Grahak ka ${Fmt.rs(i.inAmt)} kaise aaya tha?"); FChips(listOf("Cash", "UPI"), mode) { mode = it } }
            Spacer(Modifier.height(10.dp))
            Text(listOfNotNull("• ${Fmt.rs(i.amount)} wapsi ki entry cashbook se hategi",
                if (way == "Bill me jodo") "• Bill: ${Fmt.rs(i.bill)} → ${Fmt.rs(i.bill + i.amount)}" else "• ${Fmt.rs(i.amount)} grahak ke khaate me jama",
                if (i.inId != null && mode != i.inMode) "• ${Fmt.rs(i.inAmt)} aaya: ${i.inMode} → $mode" else null).joinToString("\n"), color = C.Text, style = MaterialTheme.typography.bodyMedium)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
        } },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            busy = true; err = null
            scope.launch {
                try { OrderRefundFix.fix(o, i, way == "Bill me jodo", mode); open = false; x = null; android.widget.Toast.makeText(ctx, "Theek ho gaya", android.widget.Toast.LENGTH_SHORT).show() }
                catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Nahi hua: " + Repo.friendly(e) } finally { busy = false }
            }
        }) { Text(if (busy) "Ho raha hai…" else "Haan, theek karo", color = C.Ink) } },
        dismissButton = { TextButton({ if (!busy) open = false }) { Text("Nahi", color = C.Red) } })
}
