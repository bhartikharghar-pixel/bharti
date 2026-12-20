package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.BillEdit
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** Bill edit: purane bill ki payment (hatane par ulti entry banegi) */
@Composable
fun BillEditOldPays(e: BillEdit.Session) {
    e.oldPays.forEachIndexed { i, p ->
        val a = p.num("amount")
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${p.str("mode").ifBlank { "Cash" }} • pehle mila ${Fmt.date(p["date"])}", color = C.Text3, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text((if (a < 0) "Wapas " else "") + Fmt.rs(kotlin.math.abs(a)), color = if (a < 0) Color(0xFFB45309) else C.Green, style = MaterialTheme.typography.titleSmall)
            Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.padding(start = 6.dp).size(18.dp).press { e.remove(i) })
        }
    }
}

/** saveBill: total se zyada jama -> advance me rakho ya wapas karo */
@Composable
fun BillEditOverDialog(over: Double, onPick: (Boolean) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton({ onPick(true) }) { Text("Advance me rakho", color = C.Ink) } },
        dismissButton = { TextButton({ onPick(false) }) { Text("Cash wapas karo", color = C.Red) } },
        title = { Text("Grahak ne ${Fmt.rs(over)} zyada diya hai") },
        text = { Text("Advance me rakhne par ye paisa grahak ke khaate me jama rahega. Wapas karne par cashbook me Cash OUT entry banegi.") },
        containerColor = C.Card,
    )
}
