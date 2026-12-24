package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.SilverBox
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.util.Locale

/** v109/v111: Stock → Chaandi me product ki line: aaj ka Shuru + Aaya − Bika = Abhi (gram); line dabao to box, box dabao to maal */
@Composable
fun SilverProductList(prods: List<SilverBox.ProdRow>, onBox: (String) -> Unit, onHisaab: () -> Unit, from: java.time.LocalDate = java.time.LocalDate.now(), to: java.time.LocalDate = java.time.LocalDate.now()) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val inv by remember { com.bharti.pro.data.Repo.live("inventory") }.collectAsStateWithLifecycle()
    val sales by remember { com.bharti.pro.data.Repo.live("sales") }.collectAsStateWithLifecycle()
    val pur by remember { com.bharti.pro.data.Repo.live("purchases") }.collectAsStateWithLifecycle()
    val today = java.time.LocalDate.now()
    val hisaab = remember(inv.docs, sales.docs, pur.docs, from, to) { com.bharti.pro.data.SilverHisaab.compute(inv.docs, sales.docs, pur.docs, from, to) } // v150: Stock ki From / To
    val g3 = { v: Double -> String.format(Locale.US, "%.3f", v) }
    val byProd = prods.associateBy { it.product }
    val names = (hisaab.map { it.product } + prods.map { it.product }).distinct()
        .sortedWith(compareBy({ it.isEmpty() }, { p -> -(hisaab.firstOrNull { it.product == p }?.close ?: byProd[p]?.net ?: 0.0) }))
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Product se", color = C.Text2, style = MaterialTheme.typography.labelLarge)
                Text("Shuru + Aaya − Bika = ${if (to == today) "Abhi" else "Us din ka"} (${if (from == to) (if (to == today) "aaj" else com.bharti.pro.data.Fmt.date(to)) else com.bharti.pro.data.Fmt.date(from) + " se " + com.bharti.pro.data.Fmt.date(to)}, gram)", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }
            Text("📊 Hisaab", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF475569)).press(onHisaab).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        if (names.isEmpty()) Text("Abhi kisi box ko product se nahi joda. Upar \"📦 Product / Box\" → \"Purane box jodo\" se jodo.",
            color = C.Text3, style = MaterialTheme.typography.bodySmall)
        names.forEach { p ->
            val name = p.ifBlank { "Bina product" }
            val h = hisaab.firstOrNull { it.product == p }
            val pr = byProd[p]
            val now = h?.close ?: if (to == today) pr?.net ?: 0.0 else 0.0
            Glass(Modifier.fillMaxWidth().padding(vertical = 3.dp), onClick = { open = if (open == name) null else name }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = if (p.isBlank()) C.Red else C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g3(h?.open ?: now), color = C.Text2, style = MaterialTheme.typography.labelMedium)
                            Text(" +${g3(h?.aaya ?: 0.0)}", color = C.Green, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(" −${g3(h?.bika ?: 0.0)}", color = C.Red, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            if (h != null && Math.abs(h.badlav) > 0.0005) Text(" ${if (h.badlav > 0) "+" else "−"}${g3(Math.abs(h.badlav))}", color = C.Blue,
                                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("= ${g3(now)} g", color = C.Silver, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if ((h?.bikaPcs ?: 0) != 0) Text("${h?.bikaPcs} pc bika", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (open == name) {
                    Spacer(Modifier.height(6.dp))
                    val bx = pr?.boxes.orEmpty()
                    if (bx.isEmpty()) Text("Abhi kisi box me maal nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    bx.forEach { (c, w) ->
                        Row(Modifier.fillMaxWidth().press { onBox(c) }.padding(vertical = 5.dp)) {
                            Text(c, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(g3(w) + " g", color = C.Text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (pr != null && pr.withBox > pr.net + 0.0005) Text("Box ke saath ${g3(pr.withBox)} g", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
