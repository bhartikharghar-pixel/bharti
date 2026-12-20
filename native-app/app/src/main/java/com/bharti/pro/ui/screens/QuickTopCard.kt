package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.QuickCash
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.anyNum
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.theme.C

/**
 * Quick Book ka upar wala dabba, quick.html jaisa: Closing Rokad (galla + uchina) aur Bank,
 * phir uchina ke naam aur "Galle me", aur Cash Milan ka farak sirf galle wale hisse se (website ka h.diff).
 */
@Composable
fun QuickTopCard(r: QuickCash.Out, fd: QuickDay.Out?) {
    val rokad = fd?.closingCash ?: r.closeCash
    val bank = fd?.closingBank ?: r.closeBank
    Glass(Modifier.fillMaxWidth(), highlight = true) {
        Text("CLOSING (din ke ant me)", color = C.Text2, style = MaterialTheme.typography.labelSmall)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Fmt.rs(rokad), color = C.Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("  Rokad", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 4.dp))
        }
        Text("Bank / UPI: ${Fmt.rs(bank)} • Kul ${Fmt.rs(rokad + bank)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
        if (fd != null) {
            Spacer(Modifier.height(4.dp))
            if (fd.closeUchinaSum > 0) {
                Text("Uchina (bahar diya): " + fd.closeUchina.joinToString(" | ") { "${it["name"]} ${Fmt.rs(anyNum(it["amount"]))}" },
                    color = C.Amber, style = MaterialTheme.typography.bodySmall)
                Text("Galle me: ${Fmt.rs(fd.closeGalla)}", color = C.Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            } else Text("Poori rokad galle me: ${Fmt.rs(fd.closeGalla)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            // Gina gaya: lock hua din = lock ke waqt gina galla; khula din = abhi tak gine note
            val actual = if (fd.locked) fd.closeGalla else r.counted
            if (actual != null) {
                val diff = actual - fd.expectedGalla
                Spacer(Modifier.height(4.dp))
                Text("Gina gaya: ${Fmt.rs(actual)} • " + when { Math.abs(diff) < 0.5 -> "barabar ✓"; diff < 0 -> "${Fmt.rs(-diff)} kam"; else -> "${Fmt.rs(diff)} zyada" },
                    color = if (Math.abs(diff) < 0.5) C.Green else C.Red, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
