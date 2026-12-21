package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SilverHisaab
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import java.time.LocalDate
import java.util.Locale

/** v109: Chaandi product ka hisaab - Opening + Aaya − Bika ± Badlav = Closing (sirf wazan, bika piece bill se) */
@Composable
fun SilverHisaabScreen(nav: Nav) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val pur by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    var span by rememberSaveable { mutableStateOf("Aaj") }
    val today = LocalDate.now()
    val (from, to) = when (span) {
        "Kal" -> today.minusDays(1) to today.minusDays(1)
        "Is mahine" -> today.withDayOfMonth(1) to today
        "Pichhla mahina" -> today.minusMonths(1).withDayOfMonth(1) to today.withDayOfMonth(1).minusDays(1)
        else -> today to today
    }
    val rows = remember(inv.docs, sales.docs, pur.docs, from, to) { SilverHisaab.compute(inv.docs, sales.docs, pur.docs, from, to) }
    val g3 = { v: Double -> String.format(Locale.US, "%.3f", v) }
    val loading = inv.loading || sales.loading || pur.loading

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Chaandi ka hisaab", "Product se • sirf wazan", onBack = nav::back)
            Seg(listOf("Aaj", "Kal", "Is mahine", "Pichhla mahina"), span, { span = it }, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), scroll = true)
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                if (loading) item { Text("Load ho raha hai…", color = C.Text3, modifier = Modifier.padding(8.dp)) }
                else if (rows.isEmpty()) item { Text("Is samay me chaandi ka loose maal nahi mila", color = C.Text3, modifier = Modifier.padding(8.dp)) }
                items(rows, key = { "h" + it.product }) { r ->
                    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(r.product.ifBlank { "Bina product" }, color = if (r.product.isBlank()) C.Red else C.Text,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Line("Opening", g3(r.open) + " g", C.Text2)
                        Line("+ Aaya", g3(r.aaya) + " g", C.Green)
                        Line("− Bika", g3(r.bika) + " g" + if (r.bikaPcs != 0) "  (${r.bikaPcs} pc)" else "", C.Red)
                        if (Math.abs(r.badlav) > 0.0005) Line("± Badlav", (if (r.badlav > 0) "+" else "") + g3(r.badlav) + " g", C.Blue)
                        Line("Closing", g3(r.close) + " g", C.Text, true)
                    }
                }
                if (rows.isNotEmpty()) item {
                    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("Kul chaandi (loose)", color = C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Line("Opening", g3(rows.sumOf { it.open }) + " g", C.Text2)
                        Line("+ Aaya", g3(rows.sumOf { it.aaya }) + " g", C.Green)
                        Line("− Bika", g3(rows.sumOf { it.bika }) + " g  (${rows.sumOf { it.bikaPcs }} pc)", C.Red)
                        Line("Closing", g3(rows.sumOf { it.close }) + " g", C.Text, true)
                    }
                }
                item {
                    Text("Piece sirf wahi gine jate hain jo bill me likhe. Badlav = asli maal / plastic sudhaar aur mix box ka batwara. " +
                        "Stock item badlo se hua wazan ka badlav purane din me nahi dikhta.", color = C.Text3, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 8.dp))
                    Spacer(Modifier.height(80.dp))
                }
            }
        }
    }
}

@Composable
private fun Line(k: String, v: String, c: androidx.compose.ui.graphics.Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(k, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(v, color = c, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}
