package com.bharti.pro.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RoomService
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Cashbook
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Live
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Tx
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.data.tr
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Shimmer
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(nav: Nav, bottomPad: PaddingValues) {
    val sm = Repo.isSalesman
    val cfFlow: StateFlow<Live> = remember { if (sm) MutableStateFlow(Live(loading = false)) else Repo.live("cashflow") }
    val cf by cfFlow.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val ratesRaw by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()

    var show by rememberSaveable { mutableStateOf(false) }
    var monthOff by rememberSaveable { mutableIntStateOf(0) }
    RateAskDialog()
    var collect by remember { mutableStateOf<com.bharti.pro.data.Doc?>(null) }
    collect?.let { s ->
        val c = cust.docs.firstOrNull { it.str("id") == s.str("customerId") }
        MoneySheet(true, nav, preCust = c, preSaleId = s.str("_docId"), preAmt = s.num("pendingAmount")) { collect = null }
    }

    val shopOp = rememberShopOpening() // v152 offline: dukaan ka opening
    val book = remember(cf.docs, shopOp) { Calc.cashbook(cf.docs, opening = shopOp) }
    val rates = remember(ratesRaw) { Calc.rates(ratesRaw) }
    val mDate = LocalDate.now().withDayOfMonth(1).plusMonths(monthOff.toLong())
    val exp = remember(cf.docs, monthOff) { Calc.monthExpense(cf.docs, mDate.year, mDate.monthValue) }
    val names = remember(cust.docs) { cust.docs.associate { it.str("id") to it.str("name") } }
    val udhari = remember(sales.docs) {
        sales.docs.filter { it.num("pendingAmount") > 0 && it["status"] != "cancelled" }.sortedBy { Fmt.parse(it["date"])?.toString() ?: "" }
    }
    val todayTx = remember(book) { book.dayOf(LocalDate.now()).txs.reversed() }
    fun m(v: Double) = if (show) Fmt.rs(v) else "₹ •••••"

    var slipOpen by remember { mutableStateOf(false) }
    var voiceOpen by remember { mutableStateOf(false) }
    val vctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        if (slipOpen) PhotoSlipSheet(nav) { slipOpen = false }
        if (voiceOpen) VoiceSheet(nav) { voiceOpen = false }
        // v120: naam aur button hamesha upar; kul paisa wala hissa scroll hota hai. Logout Menu me hai.
        Row(Modifier.fillMaxWidth().background(C.Ink).statusBarsPadding().height(50.dp).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(com.bharti.pro.data.Shop.name, color = C.GoldLight, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!sm) {
                TopIcon(Icons.Rounded.PhotoCamera, "Parchi ki photo") { slipOpen = true }
                if (!BarPrefs.micOff.value) TopIcon(Icons.Rounded.Mic, "Bol kar entry") { if (com.bharti.pro.voice.VoicePrefs.on(vctx)) com.bharti.pro.voice.VoiceBrain.tap(vctx) else voiceOpen = true } // v184: Voice mode chalu = naya bina-net voice
                TopIcon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Rakam chhupao" else "Rakam dikhao") { show = !show }
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomPad.calculateBottomPadding() + 40.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!sm) item { Balance(book, show, cf.loading, { m(it) }) { nav.go("passbook") } }
            if (!sm && !cf.loading && (cf.fromCache || cf.error != null)) item { Box(side) { OfflineBanner(cf.fromCache, cf.error) } }

            item { RatesBar(rates) }

            item {
                Row(side, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Work(Modifier.weight(1f), Icons.AutoMirrored.Rounded.ReceiptLong, "Naya bill", true) { nav.go("newbill") }
                    Work(Modifier.weight(1f), Icons.Rounded.Savings, "Girvi") { nav.go("loans") }
                    Work(Modifier.weight(1f), Icons.Rounded.RoomService, "Order") { nav.go("order") }
                    Work(Modifier.weight(1f), Icons.Rounded.People, "Grahak") { nav.go("customers") }
                    Work(Modifier.weight(1f), Icons.Rounded.Diamond, "Stock") { nav.go("stock") }
                }
            }

            item {
                Glass(side) {
                    CardTitle("Udhari baaki") { Text(if (sm) "" else "Naam dabao, paisa lo", color = C.Text3, style = MaterialTheme.typography.labelMedium) }
                    if (sales.loading) Shimmer(Modifier.fillMaxWidth().height(40.dp))
                    else if (udhari.isEmpty()) Text("Koi udhari baaki nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp))
                    else {
                        udhari.take(8).forEachIndexed { i, s ->
                            if (i > 0) Divider()
                            Row(Modifier.fillMaxWidth().press { if (sm) nav.go("sale/${s.str("_docId")}") else collect = s }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(names[s.str("customerId")]?.ifBlank { null } ?: s.str("customerName").ifBlank { "Walk-in" }, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${Fmt.dateNoYear(s["date"])} • ${invNo(s)}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(Fmt.rs(s.num("pendingAmount")), color = C.Amber, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        if (udhari.size > 8) Text("Aur ${udhari.size - 8} • Sab dekhein", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.fillMaxWidth().press { nav.go("sales") }.padding(top = 6.dp))
                    }
                }
            }

            if (!sm) item {
                Glass(side) {
                    CardTitle("Mahine ka Kharcha") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SmallArrow(Icons.Rounded.ChevronLeft) { monthOff -= 1 }
                            Text(mDate.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale("en", "IN"))), color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp))
                            SmallArrow(Icons.Rounded.ChevronRight, enabled = monthOff < 0) { if (monthOff < 0) monthOff += 1 }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Kul Kharcha", color = C.Text2, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(Fmt.rs(exp.total), color = C.Red, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    exp.byCat.take(6).forEach { (c, v) ->
                        Row(Modifier.padding(top = 4.dp)) {
                            Text(c, color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(Fmt.rs(v), color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (!sm) item {
                Glass(side, padding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 0.dp)) {
                    CardTitle("Aaj ka passbook") {
                        Text("Kholo", color = C.Gold, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Ink).press { nav.go("passbook") }.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                    if (cf.loading) Shimmer(Modifier.fillMaxWidth().height(50.dp))
                    else if (todayTx.isEmpty()) Text("Aaj abhi koi entry nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp))
                    else todayTx.take(12).forEachIndexed { i, t -> if (i > 0) Divider(); TxRow(t, hide = !show) }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().background(C.Field).press { nav.go("passbook") }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text("Pichhle dino ka hisaab dekho", color = C.Blue, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Card ke dono taraf ki jagah */
private val side = Modifier.fillMaxWidth().padding(horizontal = 12.dp)

@Composable
private fun TopIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.padding(start = 6.dp).size(34.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Color(0xFF3A3B42), RoundedCornerShape(10.dp)).press(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = C.GoldLight, modifier = Modifier.size(18.dp))
    }
}

/** v120: kaale hisse me kul paisa bada, neeche galla aur bank */
@Composable
private fun Balance(book: Cashbook, show: Boolean, loading: Boolean, m: (Double) -> String, onClick: () -> Unit) {
    val dim = Color(0xFFC9CCD4)
    Column(Modifier.fillMaxWidth().background(C.Ink).press(onClick).padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 10.dp)) {
        Text(tr("Kul paisa"), color = dim, style = MaterialTheme.typography.bodyMedium)
        if (loading) Shimmer(Modifier.padding(vertical = 8.dp).width(180.dp).height(30.dp))
        else AnimatedContent(m(book.total), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "bal") { v ->
            Text(v, color = Color.White, style = MaterialTheme.typography.displaySmall.copy(fontSize = 25.sp, lineHeight = 32.sp), maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.height(5.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Galla (rokad)" to book.cash, "Bank / UPI" to book.bank).forEach { (l, v) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(Color(0xFF1D1E23)).padding(horizontal = 11.dp, vertical = 5.dp)) {
                    Text(tr(l), color = dim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    Text(if (loading) "…" else m(v), color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false)
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Aaj aaya") + " " + (if (show) Fmt.rs(book.todayIn) else "₹ •••"), color = Color(0xFF7FD6A4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(tr("Aaj gaya") + " " + (if (show) Fmt.rs(book.todayOut) else "₹ •••"), color = Color(0xFFFF9C94), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun RatesBar(r: Calc.Rates) {
    val sh = RoundedCornerShape(16.dp)
    Row(side.padding(top = if (Repo.isSalesman) 12.dp else 0.dp).clip(sh).background(C.Card).border(1.dp, C.Stroke, sh).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("24K 10g" to r.r24, "22K 10g" to r.r22, "18K 10g" to r.r18, "Chandi 1kg" to r.silver).forEachIndexed { i, (k, v) ->
            if (i > 0) Box(Modifier.width(1.dp).height(26.dp).background(C.Stroke))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr(k), color = C.Text2, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                Text(if (v > 0) Fmt.rs(v) else "₹0", color = if (i == 3) C.Text else C.GoldDeep, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Kaam ke 5 bade icon */
@Composable
private fun Work(m: Modifier, icon: ImageVector, label: String, dark: Boolean = false, onClick: () -> Unit) {
    val sh = RoundedCornerShape(16.dp)
    Column(m.press(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(sh).background(if (dark) C.Ink else C.Card).border(1.dp, if (dark) C.Ink else C.Stroke, sh), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (dark) C.GoldLight else C.GoldDeep, modifier = Modifier.size(21.dp))
        }
        Text(tr(label), color = C.Text, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun SmallArrow(icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).border(1.dp, C.Stroke, RoundedCornerShape(7.dp)).press(if (enabled) onClick else null),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) C.Text else C.Text3, modifier = Modifier.size(18.dp)) }
}

@Composable
fun TxRow(t: Tx, showBal: Boolean = false, hide: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(if (t.isIn) C.GreenSoft else C.RedSoft), contentAlignment = Alignment.Center) {
            Icon(if (t.isIn) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null, tint = if (t.isIn) C.Green else C.Red, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(Fmt.time(t.doc["date"]), t.category, if (t.isCash) "Cash" else t.mode).filter { it.isNotBlank() }.joinToString(" • "),
                color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(if (hide) "₹ •••" else (if (t.isIn) "+" else "−") + Fmt.rs(t.amount), color = if (t.isIn) C.Green else C.Red, style = MaterialTheme.typography.titleSmall)
            if (showBal) Text("Galla ${Fmt.short(t.cashBal)} • Bank ${Fmt.short(t.bankBal)}", color = C.Text3, style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.5.sp))
        }
    }
}
