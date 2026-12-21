package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.LooseKey
import com.bharti.pro.ui.theme.C
import java.util.Locale

/** v101: Stock page ko bahar se tab + search de kar kholna */
object StockJump {
    @Volatile private var pending: Pair<String, String>? = null
    fun set(tab: String, q: String) { pending = tab to q }
    fun take(): Pair<String, String>? = pending.also { pending = null }
}

/** v101: Parchi save ke baad - har box ka maal kis item me gaya */
@Composable
fun PurchaseWhereDialog(list: List<LooseKey.Where>, silver: Boolean, nav: Nav, onClose: () -> Unit) {
    val g3 = { v: Double -> String.format(Locale.US, "%.3f g", v) }
    AlertDialog(onDismissRequest = onClose, containerColor = C.Card,
        title = { Text("Maal kahan gaya") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                list.forEach { w ->
                    Text(w.cat, color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    Text(
                        if (w.merged) "${g3(w.net)} purane item \"${w.name}\" me juda • ${w.barcode}"
                        else "Naya item \"${w.name}\" • ${g3(w.net)} • ${w.barcode}",
                        color = C.Text2, style = MaterialTheme.typography.bodySmall)
                }
                if (list.isEmpty()) Text("Purchase save ho gayi.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton({
                val first = list.firstOrNull()?.barcode?.substringBefore(",")?.trim().orEmpty()
                StockJump.set(if (silver) "Chaandi" else "Sab Dhatu", first)
                onClose(); nav.go("stock")
            }) { Text("Stock me dekho", color = C.Ink) }
        },
        dismissButton = { TextButton(onClose) { Text("Theek hai", color = C.Text2) } })
}
