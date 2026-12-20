package com.bharti.pro.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assessment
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Rep
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

private val monFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

/** Reports (reports.html): Saar · Mahina · Bikri Register · Paisa Kahan Hai. CA / GST Excel → website */
@Composable
fun ReportsScreen(nav: Nav) {
    val cols = listOf("sales", "orders", "purchases", "cashflow", "loans", "old_gold", "customers", "merchants", "deposits", "schemes")
    val lives = cols.map { c -> remember(c) { Repo.live(c) }.collectAsStateWithLifecycle().value }
    val milan by remember { Repo.setting("cash_milan_history") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Saar") }
    var preset by rememberSaveable { mutableStateOf("Is mahine") }
    var from by rememberSaveable { mutableStateOf(presetRange("Is mahine").first.toString()) }
    var to by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var q by rememberSaveable { mutableStateOf("") }
    var bf by rememberSaveable { mutableStateOf("Sab") }

    val loading = lives.any { it.loading }
    val data = remember(lives.map { it.docs }, milan) {
        Rep.Data(lives[0].docs, lives[1].docs, lives[2].docs, lives[3].docs, lives[4].docs, lives[5].docs, lives[6].docs, lives[7].docs, lives[8].docs, lives[9].docs, milan)
    }
    val f = LocalDate.parse(from); val t = LocalDate.parse(to)

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Reports", "Dukaan ka hisaab-kitaab", onBack = nav::back) { HeaderBtn(label = "CA / GST") { tab = "GST" } }
            Seg(listOf("Saar", "Mahina", "Bikri", "Paisa", "GST"), tab, { tab = it }, Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp))
            if (tab == "Saar" || tab == "Bikri") {
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateBtn("Se", f, { d -> from = d.toString(); if (d > t) to = d.toString(); preset = "" }, Modifier.weight(1f))
                    DateBtn("Tak", t, { d -> to = d.toString(); if (d < f) from = d.toString(); preset = "" }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                FilterChips(PRESETS, preset, { p -> preset = p; presetRange(p).let { from = it.first.toString(); to = it.second.toString() } })
            }
            if (tab == "Mahina") {
                val ym = YearMonth.parse(month)
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft) { month = ym.minusMonths(1).toString() }
                    Text(ym.format(monFmt), color = C.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    RoundIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, enabled = ym < YearMonth.now()) { month = ym.plusMonths(1).toString() }
                }
            }
            Spacer(Modifier.height(6.dp))
            val err = lives.firstOrNull { it.error != null }?.error
            if (!loading && (lives.any { it.fromCache } || err != null)) OfflineBanner(lives.any { it.fromCache }, err)
            if (loading) { ShimmerList(); return@Column }
            when (tab) {
                "Saar" -> SaarTab(data, f, t)
                "Mahina" -> MahinaTab(data, YearMonth.parse(month))
                "Bikri" -> BillsTab(data, f, t, q, { q = it }, bf, { bf = it }, nav)
                "GST" -> GstPanel(data)
                else -> PaisaTab(data, nav)
            }
        }
    }
}

@Composable
private fun <T> computed(vararg keys: Any?, block: () -> T): T? {
    val v by produceState<T?>(null, *keys) { value = withContext(Dispatchers.Default) { block() } }
    return v
}

private fun pct(a: Double, b: Double): Pair<String, Boolean>? {
    if (b == 0.0 && a == 0.0) return null
    if (b == 0.0) return "naya" to true
    val p = (a - b) / abs(b) * 100
    return ((if (p >= 0) "↑ " else "↓ ") + String.format(Locale.US, "%.0f%%", abs(p))) to (p >= 0)
}

@Composable
private fun Kpi(m: Modifier, label: String, value: String, tint: Color, sub: String? = null, cmp: Pair<Double, Double>? = null, goodUp: Boolean = true) {
    Glass(m, padding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = tint, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        if (cmp != null) pct(cmp.first, cmp.second)?.let { (s, up) ->
            val good = if (goodUp) up else !up
            Text(s + " pichhle se", color = if (s == "naya") C.Text3 else if (good) C.Green else C.Red, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        if (sub != null) Text(sub, color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun KpiRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

private fun LazyListScope.note(t: String) = item { Text(t, color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp)) }

// ============================ SAAR ============================
@Composable
private fun SaarTab(d: Rep.Data, f: LocalDate, t: LocalDate) {
    val fk = f.toString(); val tk = t.toString()
    val len = ChronoUnit.DAYS.between(f, t) + 1
    val pf = f.minusDays(len).toString(); val pt = f.minusDays(1).toString()
    val pair = computed(d, fk, tk) { Rep.calc(d) { it.isNotEmpty() && it >= fk && it <= tk } to Rep.calc(d) { it.isNotEmpty() && it >= pf && it <= pt } }
    if (pair == null) { ShimmerList(4); return }
    val (r, pr) = pair
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiRow {
                    Kpi(Modifier.weight(1f), "Bikri (maal ki keemat)", Fmt.rs(r.sale), C.Green, "${r.bills} bill", r.sale to pr.sale)
                    Kpi(Modifier.weight(1f), "Making ki kamai", Fmt.rs(r.making), C.Orange, null, r.making to pr.making)
                }
                KpiRow {
                    Kpi(Modifier.weight(1f), "Dukan ka kharcha", Fmt.rs(r.exp), C.Red, null, r.exp to pr.exp, goodUp = false)
                    Kpi(Modifier.weight(1f), "Munafa (andaaz)", Fmt.rs(r.profit), if (r.profit >= 0) C.Blue else C.Red, "Making + byaaj − kharcha")
                }
                KpiRow {
                    Kpi(Modifier.weight(1f), "Sona bika", gram3(r.goldWt), C.GoldDeep, "Chaandi: ${gram3(r.silWt)}")
                    Kpi(Modifier.weight(1f), "Purana sona aaya", gram3(r.ogWt), C.Purple, Fmt.rs(r.ogVal) + " ka")
                }
                KpiRow {
                    Kpi(Modifier.weight(1f), "Vyapari se aaya", gram3(r.purGold), Color(0xFF455A64), "Fine ${gram3(r.purGoldFine)} · Chaandi ${gram3(r.purSil)}")
                    Kpi(Modifier.weight(1f), "Bills ki udhari", Fmt.rs(r.udhariBaaki), Color(0xFFAD1457), "Purani udhari aayi: ${Fmt.rs(r.udhariAayi)}")
                }
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Bikri ka hisab")
                Line2("Maal ki keemat (GST ke saath)", Fmt.rs(r.sale))
                Line2("− Purana sona kata", Fmt.rs(r.ogDed))
                Line2("= Customer ka paisa banta", Fmt.rs(r.net), bold = true)
                Line2("Bill pe paisa mila", Fmt.rs(r.paid), C.Green)
                Line2("Udhari baaki (in bills ki)", Fmt.rs(r.udhariBaaki), C.Red)
                Line2("GST liya (${r.gstBills} bill)", Fmt.rs(r.gst))
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Orders / Girvi")
                Line2("Naye order liye", "${r.ordNew}  (${Fmt.rs(r.ordVal)})")
                Line2("Order advance / payment aaya", Fmt.rs(r.ordAdv))
                Line2("Order deliver (bill) hue", "${r.ordDone}")
                Line2("Naye girvi diye", Fmt.rs(r.loanGiven))
                Line2("Girvi ka mool wapas aaya", Fmt.rs(r.loanBack))
                Line2("Girvi ka byaaj aaya", Fmt.rs(r.byaaj), C.Green)
            }
        }
        item {
            val pts: List<Pair<String, Double>> = if (len <= 62) {
                (0 until len).map { i -> val k = f.plusDays(i); "${k.dayOfMonth}/${k.monthValue}" to (r.byDay[k.toString()] ?: 0.0) }
            } else {
                val mm = HashMap<String, Double>(); r.byDay.forEach { (k, v) -> mm[k.take(7)] = (mm[k.take(7)] ?: 0.0) + v }
                var ym = YearMonth.from(f); val end = YearMonth.from(t); val l = ArrayList<Pair<String, Double>>()
                while (!ym.isAfter(end)) { l.add(ym.format(monFmt) to (mm[ym.toString()] ?: 0.0)); ym = ym.plusMonths(1) }
                l
            }
            Glass(Modifier.fillMaxWidth()) {
                CardTitle(if (len <= 62) "Roz ki bikri" else "Mahine ki bikri") { Text(Fmt.short(pts.maxOfOrNull { it.second } ?: 0.0) + " max", color = C.Text3, style = MaterialTheme.typography.labelSmall) }
                Bars(pts, Color(0xFFFF8F00))
            }
        }
        item {
            val cats = r.cat.entries.sortedByDescending { it.value.amt }.take(12)
            val mx = (cats.maxOfOrNull { it.value.amt } ?: 1.0).coerceAtLeast(1.0)
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Kya bika")
                if (cats.isEmpty()) Text("Is samay me koi bikri nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                cats.forEach { (k, c) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(k, color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(110.dp))
                        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(C.Field)) {
                            Box(Modifier.fillMaxWidth((c.amt / mx).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(if (c.silver) C.Silver else C.Gold))
                        }
                        Column(Modifier.width(84.dp), horizontalAlignment = Alignment.End) {
                            Text(Fmt.rs(c.amt), color = C.Text, style = MaterialTheme.typography.labelMedium)
                            Text(gram3(c.wt), color = C.Text3, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        item {
            val ex = r.expCat.entries.sortedByDescending { it.value }
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Kharcha kis cheez me") { Text(Fmt.rs(r.exp), color = C.Red, style = MaterialTheme.typography.titleSmall) }
                if (ex.isEmpty()) Text("Koi kharcha nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                ex.forEach { (k, v) -> Line2(k, Fmt.rs(v), C.Red) }
            }
        }
        note("* Bikri = bill me maal ki keemat (GST ke saath), purana sona katne se pehle. Order lene ke din ki raqam bikri me nahi judti.\n* Purana sona ek hi baar gina: bill me liya + order me liya + seedha khareeda.\n* Munafa sirf andaaz hai: making + byaaj − kharcha. Sone ke bhav ka nafa-nuksaan isme nahi.")
    }
}

@Composable
private fun Bars(pts: List<Pair<String, Double>>, color: Color) {
    if (pts.isEmpty()) return
    val mx = (pts.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    Canvas(Modifier.fillMaxWidth().height(130.dp).padding(top = 4.dp)) {
        val bw = size.width / pts.size
        pts.forEachIndexed { i, (_, v) ->
            val h = (v / mx).toFloat() * size.height
            if (h > 0f) drawRoundRect(color, Offset(bw * i + bw * 0.15f, size.height - h), Size((bw * 0.7f).coerceAtLeast(2f), h), CornerRadius(4f, 4f))
        }
        drawLine(Color(0xFFDDDDDD), Offset(0f, size.height), Offset(size.width, size.height), 2f)
    }
    val every = (pts.size + 5) / 6
    Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        pts.forEachIndexed { i, (l, _) ->
            Text(if (i % every == 0) l else "", color = C.Text3, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
        }
    }
}

// ============================ MAHINA ============================
@Composable
private fun MahinaTab(d: Rep.Data, ym: YearMonth) {
    val m = ym.toString(); val pm = ym.minusMonths(1).toString()
    val res = computed(d, m) {
        val cur = Rep.calc(d) { it.take(7) == m }; val prev = Rep.calc(d) { it.take(7) == pm }
        val six = (5 downTo 0).map { k -> val y = ym.minusMonths(k.toLong()); y to Rep.calc(d) { it.take(7) == y.toString() } }
        Triple(cur, prev, six)
    }
    if (res == null) { ShimmerList(4); return }
    val (cur, prev, six) = res
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiRow {
                    Kpi(Modifier.weight(1f), "Bikri", Fmt.rs(cur.sale), C.Green, null, cur.sale to prev.sale)
                    Kpi(Modifier.weight(1f), "Making ki kamai", Fmt.rs(cur.making), C.Orange, null, cur.making to prev.making)
                }
                KpiRow {
                    Kpi(Modifier.weight(1f), "Kharcha", Fmt.rs(cur.exp), C.Red, null, cur.exp to prev.exp, goodUp = false)
                    Kpi(Modifier.weight(1f), "Munafa (andaaz)", Fmt.rs(cur.profit), if (cur.profit >= 0) C.Blue else C.Red, null, cur.profit to prev.profit)
                }
            }
        }
        item {
            val rs = { v: Double -> Fmt.rs(v) }; val cnt = { v: Double -> "${Math.round(v)}" }; val g = { v: Double -> gram3(v) }
            Glass(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Text("Hisab", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.6f))
                    Text(ym.format(monFmt), color = C.Text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    Text(ym.minusMonths(1).format(monFmt), color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                MHead("Bikri")
                MRow("Bikri (GST ke saath)", cur.sale, prev.sale, rs)
                MRow("Purana sona kata", cur.ogDed, prev.ogDed, rs)
                MRow("Kitne bill", cur.bills.toDouble(), prev.bills.toDouble(), cnt)
                MRow("Sona bika", cur.goldWt, prev.goldWt, g)
                MRow("Chaandi biki", cur.silWt, prev.silWt, g)
                MRow("GST liya", cur.gst, prev.gst, rs)
                MHead("Kamai / Kharcha")
                MRow("Making ki kamai", cur.making, prev.making, rs)
                MRow("Girvi ka byaaj aaya", cur.byaaj, prev.byaaj, rs)
                MRow("Dukan ka kharcha", cur.exp, prev.exp, rs, goodUp = false)
                MRow("MUNAFA (andaaz)", cur.profit, prev.profit, rs, bold = true)
                MHead("Sona aaya")
                MRow("Purana sona (wazan)", cur.ogWt, prev.ogWt, g)
                MRow("Purana sona (₹)", cur.ogVal, prev.ogVal, rs)
                MRow("Vyapari se sona", cur.purGold, prev.purGold, g)
                MRow("Vyapari se sona (fine)", cur.purGoldFine, prev.purGoldFine, g)
                MRow("Vyapari se chaandi", cur.purSil, prev.purSil, g)
                MRow("Khareedi (₹)", cur.purAmt, prev.purAmt, rs)
                MHead("Orders")
                MRow("Naye orders", cur.ordNew.toDouble(), prev.ordNew.toDouble(), cnt)
                MRow("Naye orders ki raqam", cur.ordVal, prev.ordVal, rs)
                MRow("Order advance aaya", cur.ordAdv, prev.ordAdv, rs)
                MRow("Orders bill hue", cur.ordDone.toDouble(), prev.ordDone.toDouble(), cnt)
                MHead("Udhari / Girvi")
                MRow("Is mahine ke bills ki udhari", cur.udhariBaaki, prev.udhariBaaki, rs, goodUp = false)
                MRow("Purani udhari aayi", cur.udhariAayi, prev.udhariAayi, rs)
                MRow("Naye girvi diye", cur.loanGiven, prev.loanGiven, rs)
                MRow("Girvi ka mool wapas", cur.loanBack, prev.loanBack, rs)
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Pichhle 6 mahine")
                six.forEach { (y, r) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(y.format(monFmt), color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1.4f)) {
                            Text("Bikri ${Fmt.short(r.sale)}", color = C.Green, style = MaterialTheme.typography.labelMedium)
                            Text("Making ${Fmt.short(r.making)} • Kharcha ${Fmt.short(r.exp)}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (cur.expCat.isNotEmpty()) item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Kharcha kis cheez me (${ym.format(monFmt)})")
                cur.expCat.entries.sortedByDescending { it.value }.forEach { (k, v) -> Line2(k, Fmt.rs(v), C.Red) }
            }
        }
        note("* Munafa sirf andaaz hai: making + byaaj − kharcha.\n* Kharcha me dukan ke kharche gine gaye (salary, chai, petrol...). Owner ka nikala paisa, vyapari payment, loan kharcha nahi gine.")
    }
}

@Composable
private fun MHead(t: String) {
    Text(t, color = C.GoldDeep, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
}

@Composable
private fun MRow(l: String, a: Double, b: Double, f: (Double) -> String, goodUp: Boolean = true, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1.6f)) {
            Text(l, color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
            pct(a, b)?.let { (s, up) -> Text(s, color = if (s == "naya") C.Text3 else if (if (goodUp) up else !up) C.Green else C.Red, style = MaterialTheme.typography.labelSmall) }
        }
        Text(f(a), color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Text(f(b), color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

// ============================ BIKRI REGISTER ============================
@Composable
private fun BillsTab(d: Rep.Data, f: LocalDate, t: LocalDate, q: String, onQ: (String) -> Unit, bf: String, onBf: (String) -> Unit, nav: Nav) {
    val fk = f.toString(); val tk = t.toString()
    val all = computed(d, fk, tk) { Rep.bills(d) { it.isNotEmpty() && it >= fk && it <= tk } }
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SearchBox(q, onQ, "Naam, bill no ya mobile")
        Seg(listOf("Sab", "Udhari", "Order", "Purana sona", "GST"), bf, onBf, scroll = true)
    }
    if (all == null) { ShimmerList(); return }
    val qq = q.trim().lowercase()
    val rows = all.filter { b ->
        (when (bf) { "Udhari" -> b.due > 0; "Order" -> b.ord; "Purana sona" -> b.og > 0; "GST" -> b.gst > 0; else -> true }) &&
            (qq.isEmpty() || "${b.name} ${b.inv} ${b.mobile}".lowercase().contains(qq))
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Stat(Modifier.weight(1f), "${rows.size} BILL", Fmt.short(rows.sumOf { it.gross }), C.Text)
        Stat(Modifier.weight(1f), "MILA", Fmt.short(rows.sumOf { it.paid }), C.Green)
        Stat(Modifier.weight(1f), "BAAKI", Fmt.short(rows.sumOf { it.due }), C.Red)
    }
    Text("Sona ${gram3(rows.sumOf { it.gw })} • Chaandi ${gram3(rows.sumOf { it.sw })} • Purana sona ${Fmt.rs(rows.sumOf { it.og })}",
        color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
    if (rows.isEmpty()) { Empty(Icons.Rounded.Assessment, "Is samay me koi bill nahi"); return }
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
        items(rows.take(500), key = { it.s["_docId"]?.toString() ?: it.inv }) { b ->
            Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = { b.s["_docId"]?.toString()?.let { nav.go("sale/$it") } }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(b.name, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (b.ord) { Spacer(Modifier.width(6.dp)); Pill("Order", C.Blue) }
                        }
                        Text("${b.inv} • ${Fmt.date(b.k)}" + (if (b.gw > 0) " • ${gram3(b.gw)}" else "") + (if (b.sw > 0) " • Ch ${gram3(b.sw)}" else ""),
                            color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Fmt.rs(b.gross), color = C.Text, style = MaterialTheme.typography.titleSmall)
                        if (b.due > 0) Pill("Baaki ${Fmt.rs(b.due)}", C.Red) else Pill("Clear", C.Green)
                    }
                }
            }
        }
        if (rows.size > 500) note("Pehle 500 bill dikh rahe hain - samay chhota karein")
    }
}

// ============================ PAISA KAHAN HAI ============================
@Composable
private fun PaisaTab(d: Rep.Data, nav: Nav) {
    val p = computed(d) { Rep.paisa(d) }
    if (p == null) { ShimmerList(); return }
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
        item { Text("Hamara paisa (hamare paas ya doosron pe)", color = C.Green, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiRow {
                    Kpi(Modifier.weight(1f), "Galla / Rokad", p.cash?.let { Fmt.rs(it) } ?: "—", C.Green, p.milanDay?.let { "Quick milan: ${Fmt.date(it)}" } ?: "Abhi tak milan nahi hua")
                    Kpi(Modifier.weight(1f), "Bank / UPI", p.bank?.let { Fmt.rs(it) } ?: "—", C.Blue, if (p.cash != null) "Kul haath me: ${Fmt.rs((p.cash) + (p.bank ?: 0.0))}" else null)
                }
                KpiRow {
                    Kpi(Modifier.weight(1f), "Girvi me diya (mool)", Fmt.rs(p.loanPrin), Color(0xFF00838F), "${p.loanCnt} chalu girvi")
                    Kpi(Modifier.weight(1f), "Customers pe udhari", Fmt.rs(p.udhari), Color(0xFFAD1457), "${p.dueList.size} customer")
                }
            }
        }
        item { Text("Doosron ka paisa (hume dena hai)", color = C.Red, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiRow {
                    Kpi(Modifier.weight(1f), "Customer deposit jama", Fmt.rs(p.dep), C.Red, "Wapas dena")
                    Kpi(Modifier.weight(1f), "BC scheme jama", Fmt.rs(p.sch), C.Purple, "${p.schCnt} chalu scheme")
                }
                KpiRow {
                    Kpi(Modifier.weight(1f), "Order advance jama", Fmt.rs(p.ordAdv), C.Orange, "${p.ordCnt} chalu order · purana sona ${Fmt.rs(p.ordOg)}")
                    Kpi(Modifier.weight(1f), "Vyapari ko dena (₹)", Fmt.rs(p.vDena), Color(0xFF455A64), if (p.vLena > 0) "Vyapari se lena: ${Fmt.rs(p.vLena)}" else null)
                }
            }
        }
        item { Text("Sona bahar", color = C.GoldDeep, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp)) }
        item {
            KpiRow {
                Kpi(Modifier.weight(1f), "Karigar ke paas (fine)", gram3(p.kGold), Color(0xFF8D6E63),
                    "${p.kCnt} order" + (if (p.kSil > 0) " · chaandi ${gram3(p.kSil)}" else "") + (if (p.kPend > 0) " · purity baaki ${gram3(p.kPend)}" else ""))
                Kpi(Modifier.weight(1f), "Vyapari ka sona dena", gram3(p.gDena), Color(0xFF455A64), if (p.gLena > 0) "Vyapari se lena: ${gram3(p.gLena)}" else "Fine wazan")
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Sabse zyada udhari")
                if (p.dueList.isEmpty()) Text("Kisi pe udhari nahi 👍", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                p.dueList.take(15).forEachIndexed { i, (name, mob, x) ->
                    Line2("${i + 1}. $name", Fmt.rs(x.first), C.Red, bold = true, sub = listOf(mob, "${x.second} bill").filter { it.isNotBlank() }.joinToString(" • "))
                }
            }
        }
        item { FButton("Saare customers dekho", onClick = { nav.go("customers") }) }
        note("* Galla aur Bank: Quick me aakhri milan ke din ka closing. Aaj ka milan baaki ho to Quick Book me kar lo.\n* Ye sab \"aaj tak\" ka hai, tareekh se nahi badalta.")
    }
}
