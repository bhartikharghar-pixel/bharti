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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderBillWriter
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/* v182 (malik ki haan 30 Dec 2026): grahak ko paisa DENA ho to "abhi diya" (Cash / UPI) alag, baaki khaate me jama. */

/** Order bill: Cash diya / UPI diya + baaki khaate me (website billRefundBox) */
@Composable
fun RefundSplitBox(excess: Double, ref: OrderBillWriter.Refund, cash: String, onCash: (String) -> Unit, upi: String, onUpi: (String) -> Unit) {
    val full = Math.round(excess).toString()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            FLabel("Cash diya"); FField(cash, onCash, "0", number = true, prefix = "₹")
            Text("Poora Cash", color = C.Blue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { onCash(full); onUpi("") }.padding(vertical = 6.dp))
        }
        Column(Modifier.weight(1f)) {
            FLabel("UPI diya"); FField(upi, onUpi, "0", number = true, prefix = "₹")
            Text("Poora UPI", color = C.Blue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { onUpi(full); onCash("") }.padding(vertical = 6.dp))
        }
    }
    val rest = excess - ref.given
    Text(if (rest < -0.5) "${Fmt.rs(-rest)} zyada likha hai" else if (rest > 0.5) "Khaate me jama rahega: ${Fmt.rs(rest)}" else "✓ Poora de diya",
        color = if (rest < -0.5) C.Red else if (rest > 0.5) C.Blue else C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 2.dp))
}

/** Naya bill / bill edit: purana maal bill se zyada, dena baaki. pick = "Cash" | "UPI" | "ADV" (website bjChoose) */
@Composable
fun DenaDialog(dena: Double, canAdv: Boolean, onPick: (String) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose, containerColor = C.Card,
        title = { Text("Grahak ko ${Fmt.rs(dena)} dena baaki hai") },
        text = { Text("Purana maal bill se zyada ka hai. ${Fmt.rs(dena)} ka kya kiya?") },
        confirmButton = {
            Column {
                TextButton({ onPick("Cash") }) { Text("Abhi diya: Cash", color = C.Ink) }
                TextButton({ onPick("UPI") }) { Text("Abhi diya: UPI", color = C.Ink) }
                if (canAdv) TextButton({ onPick("ADV") }) { Text("Khaate me jama", color = C.Ink) }
                TextButton(onClose) { Text("Ruko, bill theek karna hai", color = C.Text2) }
            }
        },
    )
}
