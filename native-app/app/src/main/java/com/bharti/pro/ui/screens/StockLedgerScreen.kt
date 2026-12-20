package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StockDay
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val DEF_CATS = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra", "Payal", "Bracelet", "Coin", "MIX", "Other")

/** Stock Ledger (stockledger.html): din-ba-din category ka opening / aaya / gaya / closing */
@Composable
fun StockLedgerScreen(nav: Nav) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val gCats by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val sCats by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    var preset by rememberSaveable { mutableStateOf("Is mahine") }
    var from by rememberSaveable { mutableStateOf(presetRange("Is mahine").first.toString()) }
    var to by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var metal by rememberSaveable { mutableStateOf("Sab") }
    var cat by rememberSaveable { mutableStateOf("Sab category") }
    val cats = remember(inv.docs, gCats, sCats) {
        val s = sortedSetOf<String>()
        s.addAll(DEF_CATS)
        (gCats as? List<*>)?.forEach { if (it != null) s.add(it.toString()) }
        (sCats as? List<*>)?.forEach { if (it != null) s.add(it.toString()) }
        inv.docs.forEach { val c = it.str("category"); if (c.isNotEmpty()) s.add(c) }
        listOf("Sab category") + s.toList()
    }
    val f = LocalDate.parse(from); val t = LocalDate.parse(to)
    val m = when (metal) { "Sona" -> "GOLD"; "Chaandi" -> "SILVER"; else -> "ALL" }
    val c = if (cat == "Sab category") "ALL" else cat
    val res by produceState<Pair<List<StockDay.DayOut>, StockDay.Tot?>?>(null, inv.docs, sales.docs, from, to, m, c) {
        value = null
        value = withContext(Dispatchers.Default) { StockDay.range(inv.docs, sales.docs, f, t, m, c) }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Stock Ledger", "Maal ka aana-jaana (pcs + net gram)", onBack = nav::back)
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Seg(listOf("Sab", "Sona", "Chaandi"), metal, { metal = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateBtn("Se", f, { d -> from = d.toString(); if (d > t) to = d.toString(); preset = "" }, Modifier.weight(1f))
                    DateBtn("Tak", t, { d -> to = d.toString(); if (d < f) from = d.toString(); preset = "" }, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            FilterChips(PRESETS.take(5), preset, { p -> preset = p; presetRange(p).let { from = it.first.toString(); to = it.second.toString() } })
            Spacer(Modifier.height(6.dp))
            FilterChips(cats, cat, { cat = it })
            Spacer(Modifier.height(6.dp))
            if (!inv.loading && (inv.fromCache || inv.error != null)) OfflineBanner(inv.fromCache, inv.error)
            val r = res
            if (inv.loading || sales.loading || r == null) { ShimmerList(); return@Column }
            val sum = r.second
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QW(Modifier.weight(1f), "OPENING", sum?.oQ ?: 0, sum?.oW ?: 0.0, C.Text)
                        QW(Modifier.weight(1f), "AAYA", sum?.aQ ?: 0, sum?.aW ?: 0.0, C.Green)
                        QW(Modifier.weight(1f), "GAYA", sum?.gQ ?: 0, sum?.gW ?: 0.0, C.Red)
                        QW(Modifier.weight(1f), "CLOSING", sum?.cQ ?: 0, sum?.cW ?: 0.0, C.Blue)
                    }
                }
                if (r.first.isEmpty()) item { Empty(Icons.Rounded.MenuBook, "Is samay me koi stock nahi") }
                items(r.first, key = { it.day }) { d -> DayCard(d) }
                if (r.first.size >= 400) item { Text("400 din tak hi dikhte hain - samay chhota karein", color = C.Text3, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun QW(m: Modifier, label: String, q: Int, w: Double, tint: Color) {
    Glass(m, padding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text("$q pcs", color = tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(gram3(w), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

@Composable
private fun DayCard(d: StockDay.DayOut) {
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Fmt.dayTitle(LocalDate.parse(d.day)) + " • " + LocalDate.parse(d.day).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH),
                color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("Closing ${d.tot.cQ} pcs • ${gram3(d.tot.cW)}", color = C.Blue, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(6.dp))
        Divider()
        HeadRow()
        if (d.rows.isEmpty()) Text("Is din koi maal aaya-gaya nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
        d.rows.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.3f)) {
                    Text(r.cat, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Pill(if (r.isSilver) "Silver" else "Gold", if (r.isSilver) C.Silver else C.GoldDeep)
                }
                Cell(r.oQ, r.oW, C.Text2); Cell(r.aQ, r.aW, C.Green); Cell(r.gQ, r.gW, C.Red); Cell(r.cQ, r.cW, C.Blue)
            }
        }
        Divider()
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Din ka kul", color = C.Text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1.3f))
            Cell(d.tot.oQ, d.tot.oW, C.Text); Cell(d.tot.aQ, d.tot.aW, C.Green); Cell(d.tot.gQ, d.tot.gW, C.Red); Cell(d.tot.cQ, d.tot.cW, C.Blue)
        }
    }
}

@Composable
private fun HeadRow() {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("Category", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.3f))
        listOf("Opening", "Aaya", "Gaya", "Closing").forEach {
            Text(it, color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(q: Int, w: Double, tint: Color) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
        Text("$q", color = tint, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(String.format(java.util.Locale.US, "%.3f", w), color = C.Text3, style = MaterialTheme.typography.labelSmall)
    }
    Spacer(Modifier.width(2.dp))
}
