package com.bharti.pro.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.DayCash
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StockDay
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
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

/**
 * Daybook / Rojmel (daybook.html): ek din ka bahi-khata.
 *  - Rojmel: Jama (aavak) / Nama (javak) har khaane ke hisaab se, opening + closing (cash / bank)
 *  - Sona / Chaandi stock: category ka opening, aaya, gaya, closing (Inventory Match)
 *  - Aamne-samne: DayBahiTab (renderDaybook bahi + sone ka wazan). Print → website
 */
@Composable
fun DaybookScreen(nav: Nav) {
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val pur by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val og by remember { Repo.live("old_gold") }.collectAsStateWithLifecycle()
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var dayS by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var tab by rememberSaveable { mutableStateOf("Rojmel") }
    val day = LocalDate.parse(dayS)
    var printOpen by remember { mutableStateOf(false) }
    if (printOpen) DaybookPrintSheet(dayS) { printOpen = false }
    val loading = cf.loading || sales.loading || pur.loading || og.loading || loans.loading

    val shopOp = rememberShopOpening() // v152 offline: dukaan ka opening
    val cash by produceState<DayCash.Out?>(null, cf.docs, sales.docs, pur.docs, og.docs, loans.docs, dayS, shopOp) {
        value = withContext(Dispatchers.Default) { DayCash.compute(cf.docs, sales.docs, pur.docs, og.docs, loans.docs, dayS, shopOp) }
    }
    val stock by produceState<Pair<List<StockDay.Row>, List<StockDay.Row>>?>(null, inv.docs, sales.docs, dayS) {
        value = withContext(Dispatchers.Default) {
            val g = StockDay.compute(inv.docs, sales.docs, dayS, "GOLD", bills = emptyMap(), dup = null).values.filter { it.any }.sortedBy { it.cat }
            val s = StockDay.compute(inv.docs, sales.docs, dayS, "SILVER", bills = emptyMap(), dup = null).values.filter { it.any }.sortedBy { it.cat }
            g to s
        }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Daybook (Rojmel)", day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy", java.util.Locale.ENGLISH)), onBack = nav::back) {
                HeaderBtn(label = "🖨 Print") { printOpen = true }
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DayBar(day, { dayS = it.toString() })
                Seg(listOf("Rojmel", "Aamne-samne", "Sona stock", "Chaandi stock"), tab, { tab = it }, scroll = true)
            }
            Spacer(Modifier.height(6.dp))
            if (!cf.loading && (cf.fromCache || cf.error != null)) OfflineBanner(cf.fromCache, cf.error)
            when (tab) {
                "Rojmel" -> { val c = cash; if (loading || c == null) ShimmerList() else Rojmel(c) }
                "Aamne-samne" -> DayBahiTab(dayS)
                else -> {
                    val s = stock
                    if (inv.loading || s == null) ShimmerList() else StockTab(if (tab == "Sona stock") s.first else s.second, tab == "Chaandi stock")
                }
            }
        }
    }
}

@Composable
private fun Rojmel(c: DayCash.Out) {
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BalCard(Modifier.weight(1f), "OPENING (kal ka baaki)", c.openCash, c.openBank, C.Text)
                BalCard(Modifier.weight(1f), "CLOSING (aaj ka baaki)", c.closeCash, c.closeBank, C.Blue)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BalCard(Modifier.weight(1f), "JAMA (aavak)", c.inCash, c.inBank, C.Green)
                BalCard(Modifier.weight(1f), "NAMA (javak)", c.outCash, c.outBank, C.Red)
            }
        }
        if (c.jama.isEmpty() && c.nama.isEmpty()) item { Empty(Icons.Rounded.Inventory2, "Is din koi paise ki entry nahi") }
        if (c.jama.isNotEmpty()) item { SideTitle("JAMA — Aavak (Money IN)", C.Green, c.jama.sumOf { it.total }) }
        items(c.jama, key = { "in-" + it.title }) { b -> BucketCard(b) }
        if (c.nama.isNotEmpty()) item { SideTitle("NAMA — Javak (Money OUT)", C.Red, c.nama.sumOf { it.total }) }
        items(c.nama, key = { "out-" + it.title }) { b -> BucketCard(b) }
        item {
            Text("Bill, girvi aur kharidi ka sona-chaandi wala aamne-samne hisaab, purana sona ke liye upar 'Poora' dabaiye. Print ke liye '🖨 Print'.",
                color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
        }
    }
}

@Composable
private fun BalCard(m: Modifier, label: String, cash: Double, bank: Double, tint: Color) {
    Glass(m, padding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(Fmt.rs(cash + bank), color = tint, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("Cash ${Fmt.rs(cash)} • Bank ${Fmt.rs(bank)}", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SideTitle(t: String, tint: Color, total: Double) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = tint, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(Fmt.rs(total), color = tint, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun BucketCard(b: DayCash.Bucket) {
    var open by remember { mutableStateOf(false) }
    val tint = if (b.isIn) C.Green else C.Red
    Glass(Modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(if (b.isIn) C.GreenSoft else C.RedSoft), contentAlignment = Alignment.Center) {
                Icon(if (b.isIn) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null, tint = tint, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(b.title, color = C.Text, style = MaterialTheme.typography.titleSmall)
                Text("${b.items.size} entry • dabao = dekho", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            }
            Text(Fmt.rs(b.total), color = tint, style = MaterialTheme.typography.titleSmall)
        }
        if (open) {
            Spacer(Modifier.height(6.dp)); Divider()
            b.items.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.desc.ifBlank { "Entry" }, color = C.Text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOf(Fmt.time(e.doc["date"]), e.party.ifBlank { rememberNames().of(e.doc) }, if (e.bank > 0 && e.cash > 0) "Cash + Bank" else if (e.bank > 0) "Bank" else "Cash")
                            .filter { it.isNotBlank() }.joinToString(" • "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    Text(Fmt.rs(e.amount), color = tint, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun StockTab(rows: List<StockDay.Row>, silver: Boolean) {
    val t = StockDay.total(rows)
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Triple("OPENING", t.oQ to t.oW, C.Text), Triple("AAYA", t.aQ to t.aW, C.Green), Triple("GAYA", t.gQ to t.gW, C.Red), Triple("CLOSING", t.cQ to t.cW, C.Blue))
                    .forEach { (l, qw, tint) ->
                        Glass(Modifier.weight(1f), padding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                            Text(l, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            Text("${qw.first} pcs", color = tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(gram3(qw.second), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
            }
        }
        if (rows.isEmpty()) item { Empty(Icons.Rounded.Inventory2, if (silver) "Chaandi ka koi stock nahi" else "Sone ka koi stock nahi") }
        items(rows, key = { it.cat }) { r ->
            Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.cat, color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    if (r.moved) Pill("Aaj hilchal", C.Amber)
                }
                Spacer(Modifier.height(4.dp))
                Row {
                    Mini(Modifier.weight(1f), "Opening", r.oQ, r.oW, C.Text2)
                    Mini(Modifier.weight(1f), "+ Aaya", r.aQ, r.aW, C.Green)
                    Mini(Modifier.weight(1f), "− Gaya", r.gQ, r.gW, C.Red)
                    Mini(Modifier.weight(1f), "= Closing", r.cQ, r.cW, C.Blue)
                }
            }
        }
        item {
            Text("Sirf tag wala + loose maal (status ke hisaab se). Order / fine / melt ke alag khaane website ke Daybook me.",
                color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
        }
    }
}

@Composable
private fun Mini(m: Modifier, l: String, q: Int, w: Double, tint: Color) {
    Column(m) {
        Text(l, color = C.Text3, style = MaterialTheme.typography.labelSmall)
        Text("$q pcs", color = tint, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(String.format(java.util.Locale.US, "%.3f g", w), color = C.Text3, style = MaterialTheme.typography.labelSmall)
    }
}
