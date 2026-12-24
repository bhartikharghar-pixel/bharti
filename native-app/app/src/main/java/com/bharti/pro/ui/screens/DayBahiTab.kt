package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.DayBahi
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val BASE_GOLD = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra")
private val BASE_SILV = listOf("Payal", "Bracelet", "Ring", "Chain", "Coin", "Idol/Murti", "Utensils")
private fun g3(v: Double) = String.format(java.util.Locale.US, "%.3f g", v)

/** Daybook ka aamne-samne bahi-khata (daybook.html renderDaybook): Jama | Nama, har entry me paisa + sone ka wazan, purana sona box */
@Composable
fun DayBahiTab(day: String) {
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val pur by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val og by remember { Repo.live("old_gold") }.collectAsStateWithLifecycle()
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val mp by remember { Repo.live("merchant_payments") }.collectAsStateWithLifecycle()
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val sch by remember { Repo.live("schemes") }.collectAsStateWithLifecycle()
    val dep by remember { Repo.live("deposits") }.collectAsStateWithLifecycle()
    val ord by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val loading = listOf(cf, sales, pur, og, loans, cust).any { it.loading }
    @Suppress("UNCHECKED_CAST") val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val gc = (gcV as? List<*>)?.map { it.toString() } ?: BASE_GOLD
    val sc = (scV as? List<*>)?.map { it.toString() } ?: BASE_SILV
    val shopOp = rememberShopOpening() // v152 offline: dukaan ka opening
    val out by produceState<DayBahi.Out?>(null, cf.docs, sales.docs, pur.docs, og.docs, loans.docs, mp.docs, cust.docs, mer.docs, sch.docs, dep.docs, ord.docs, day, rates, gc, sc, shopOp) {
        value = withContext(Dispatchers.Default) {
            DayBahi.compute(cf.docs, sales.docs, pur.docs, og.docs, loans.docs, mp.docs, cust.docs, mer.docs, sch.docs, dep.docs, ord.docs, day, rates, gc, sc, shopOp)
        }
    }
    val o = out
    if (loading || o == null) { ShimmerList(); return }
    val metalIn = o.jama.sumOf { it.metal }; val metalOut = o.nama.sumOf { it.metal }
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glass(Modifier.weight(1f)) {
                    Text("KAL KA BAAKI", color = C.Text3, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text(Fmt.rs(o.openCash + o.openBank), color = C.Text, style = MaterialTheme.typography.titleMedium)
                    Text("Cash ${Fmt.rs(o.openCash)} • Bank ${Fmt.rs(o.openBank)}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Text("Purana sona ${g3(o.openOld)}", color = C.Purple, style = MaterialTheme.typography.labelSmall)
                }
                Glass(Modifier.weight(1f)) {
                    Text("AAJ KA BAAKI", color = C.Text3, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text(Fmt.rs(o.closeCash + o.closeBank), color = C.Text, style = MaterialTheme.typography.titleMedium)
                    Text("Cash ${Fmt.rs(o.closeCash)} • Bank ${Fmt.rs(o.closeBank)}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Text("Purana sona ${g3(o.closeOld)}", color = C.Purple, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                Line2("Purana sona box: kal", g3(o.openOld))
                Line2("+ Aaj aaya", g3(o.oldIn), C.Green)
                Line2("− Aaj gaya (melt / karigar)", g3(o.oldOut), C.Red)
                Line2("= Aaj ka", g3(o.closeOld), bold = true)
                Spacer(Modifier.height(4.dp))
                Line2("Bazaar me udhari (aaj tak)", Fmt.rs(o.marketUdhari), C.Red)
                Line2("Vyapari ko dena (Fixed)", Fmt.rs(o.merchantDues), C.Amber)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("JAMA (aavak) • ${o.jama.size}", color = C.Green, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text("${Fmt.rs(o.totIn)}" + if (metalIn != 0.0) " • sona ${if (metalIn > 0) "+" else "−"}${g3(Math.abs(metalIn))}" else "", color = C.Text2, style = MaterialTheme.typography.labelSmall)
                }
                Column(Modifier.weight(1f)) {
                    Text("NAMA (javak) • ${o.nama.size}", color = C.Red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text("${Fmt.rs(o.totOut)}" + if (metalOut != 0.0) " • sona ${if (metalOut > 0) "+" else "−"}${g3(Math.abs(metalOut))}" else "", color = C.Text2, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        val rows = Math.max(o.jama.size, o.nama.size)
        if (rows == 0) item { Text("Aaj Jama / Nama me koi entry nahi hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall) }
        items(rows) { i ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box2(o.jama.getOrNull(i), false, Modifier.weight(1f))
                Box2(o.nama.getOrNull(i), true, Modifier.weight(1f))
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                Line2("Kal ka baaki + Jama", Fmt.rs(o.openCash + o.openBank + o.totIn), C.Green, bold = true)
                Line2("Nama + Aaj ka baaki", Fmt.rs(o.totOut + o.closeCash + o.closeBank), C.Red, bold = true)
                Text("Jama / Nama me udhari, purana sona aur poora bill bhi aata hai, isliye dono barabar na hon to bhi theek hai. Aaj ka baaki asli cashbook se.", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun Box2(t: DayBahi.Tx?, isOut: Boolean, m: Modifier) {
    if (t == null) { Text("— khaali —", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = m.padding(8.dp)); return }
    Column(m.clip(RoundedCornerShape(10.dp)).background(if (isOut) Color(0xFFFFF1F2) else Color(0xFFF0FDF4)).padding(8.dp)) {
        Text(t.bucketTitle, color = C.Text3, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(t.party, color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        val cashStr = if (t.cash > 0) (if (isOut) "-" else "+") + Fmt.rs(t.cash) else ""
        Text(cashStr.ifEmpty { if (t.metal != 0.0) (if (t.metal > 0) "+" else "-") + g3(Math.abs(t.metal)) else "-" },
            color = if (isOut) C.Red else C.Green, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (cashStr.isNotEmpty() && t.metal != 0.0) Text("Sona: ${if (t.metal > 0) "+" else "-"}${g3(Math.abs(t.metal))}", color = C.GoldDeep, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text(t.desc, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 3)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.time, color = C.Text3, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(6.dp))
            Text(t.ref, color = C.Text3, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        if (t.mode.isNotEmpty() && t.mode != "-" && t.mode != "undefined") Text(t.mode, color = C.Blue, style = MaterialTheme.typography.labelSmall)
    }
}
