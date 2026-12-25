package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.TapBtn
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** Is bill ka baaki yahan se liya ja sakta hai? (sirf malik, cancel nahi, baaki bacha ho) */
fun canTakeDue(s: Doc) = !Repo.isSalesman && s["status"] != "cancelled" && s.num("pendingAmount") > 0.005

/** v158: grahak page ka UDHARI dabba. Malik ko "💰 Baaki lo": ek bill ho to seedha CustDueDialog, 2+ ho to pehle bill chuno. */
@Composable
fun CustDueStat(m: Modifier, due: Double, sales: List<Doc>) {
    val bills = sales.filter(::canTakeDue)
    var choose by remember { mutableStateOf(false) }
    var bill by remember { mutableStateOf<Doc?>(null) }
    val open: () -> Unit = { if (bills.size == 1) bill = bills[0] else choose = true }
    if (bills.isEmpty()) Stat(m, "UDHARI", Fmt.rs(due), if (due > 0.5) C.Red else C.Green)
    else Glass(m, padding = PaddingValues(horizontal = 10.dp, vertical = 9.dp), onClick = open) {
        Text("UDHARI", color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(Fmt.rs(due), color = if (due > 0.5) C.Red else C.Green, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        TapBtn("💰 Baaki lo", C.Green, Modifier.fillMaxWidth(), tight = true, onClick = open)
    }
    if (choose) AlertDialog(onDismissRequest = { choose = false }, containerColor = C.Card, title = { Text("Kaun se bill ka baaki?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bills.forEach { s ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.Field).press { choose = false; bill = s }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Bill ${s.str("invoiceNo").ifBlank { s.str("id") }}", color = C.Text, style = MaterialTheme.typography.titleSmall)
                            Text(Fmt.date(s["date"]), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("${Fmt.rs(s.num("pendingAmount"))} ›", color = C.Red, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton({ choose = false }) { Text("Nahi", color = C.Text2) } })
    // baaki 0 hote hi bills khali ho jaata hai: dialog tab bhi khula rahe, warna uska save beech me ruk jaaye
    bill?.let { b -> CustDueDialog(b) { bill = null } }
}
