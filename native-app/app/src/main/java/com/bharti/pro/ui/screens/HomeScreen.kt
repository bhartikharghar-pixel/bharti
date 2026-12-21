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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Live
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Tx
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.BrandHeader
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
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
    var askLogout by remember { mutableStateOf(false) }
    var money by remember { mutableStateOf<Boolean?>(null) }
    money?.let { d -> MoneySheet(d, nav) { money = null } }
    RateAskDialog()
    var collect by remember { mutableStateOf<com.bharti.pro.data.Doc?>(null) }
    collect?.let { s ->
        val c = cust.docs.firstOrNull { it.str("id") == s.str("customerId") }
        MoneySheet(true, nav, preCust = c, preSaleId = s.str("_docId"), preAmt = s.num("pendingAmount")) { collect = null }
    }

    val book = remember(cf.docs) { Calc.cashbook(cf.docs) }
    val rates = remember(ratesRaw) { Calc.rates(ratesRaw) }
    val mDate = LocalDate.now().withDayOfMonth(1).plusMonths(monthOff.toLong())
    val exp = remember(cf.docs, monthOff) { Calc.monthExpense(cf.docs, mDate.year, mDate.monthValue) }
    val names = remember(cust.docs) { cust.docs.associate { it.str("id") to it.str("name") } }
    val udhari = remember(sales.docs) {
        sales.docs.filter { it.num("pendingAmount") > 0 && it["status"] != "cancelled" }.sortedBy { Fmt.parse(it["date"])?.toString() ?: "" }
    }
    val todayTx = remember(book) { book.dayOf(LocalDate.now()).txs.reversed() }
    fun m(v: Double) = if (show) Fmt.rs(v) else "₹ •••••"

    if (askLogout) AlertDialog(
        onDismissRequest = { askLogout = false },
        confirmButton = { TextButton({ askLogout = false; Repo.logout() }) { Text("Logout", color = C.Red) } },
        dismissButton = { TextButton({ askLogout = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("Logout karein?") }, text = { Text("Dobara kholne par password daalna hoga.") },
        containerColor = C.Card,
    )

    var slipOpen by remember { mutableStateOf(false) }
    var voiceOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        if (slipOpen) PhotoSlipSheet(nav) { slipOpen = false }
        if (voiceOpen) VoiceSheet(nav) { voiceOpen = false }
        BrandHeader {
            if (!sm) { HeaderBtn(label = "📷") { slipOpen = true }; if (!BarPrefs.micOff.value) { Spacer(Modifier.width(6.dp)); HeaderBtn(label = "🎤") { voiceOpen = true } }; Spacer(Modifier.width(6.dp)) } // v99 mic band
            if (!sm) HeaderBtn(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Hide" else "Show") { show = !show }
            Spacer(Modifier.width(8.dp))
            HeaderBtn(Icons.AutoMirrored.Rounded.Logout) { askLogout = true }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = bottomPad.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!sm && !cf.loading && (cf.fromCache || cf.error != null)) item { OfflineBanner(cf.fromCache, cf.error) }

            item { RatesBar(rates) }

            if (!sm) item {
                Glass(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BalTile(Modifier.weight(1f), "Total Bal", m(book.total), dark = true, loading = cf.loading) { nav.go("passbook") }
                        BalTile(Modifier.weight(1f), "Galla (Cash)", m(book.cash), C.Green, loading = cf.loading) { nav.go("passbook") }
                        BalTile(Modifier.weight(1f), "Bank / UPI", m(book.bank), C.Blue, loading = cf.loading) { nav.go("passbook") }
                    }
                    Spacer(Modifier.height(8.dp))
                    DashedLine()
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Text("Today IN: ${if (show) Fmt.rs(book.todayIn) else "₹ •••"}", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text("Today OUT: ${if (show) Fmt.rs(book.todayOut) else "₹ •••"}", color = C.Red, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (!sm) item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyBtn(Modifier.weight(1f), "+ MONEY IN (जमा)", "Customer, Quick Sale, Vyapari, Bank", C.greenBrush) { money = true }
                    MoneyBtn(Modifier.weight(1f), "− MONEY OUT (नामे)", "Expense, Vyapari, Staff, Customer, Bank", C.redBrush) { money = false }
                }
            }

            item {
                val chips: List<Pair<String, () -> Unit>> = listOf(
                    "New Bill" to { nav.go("newbill") },
                    "Loans" to { nav.go("loans") },
                    "Orders" to { nav.go("order") },
                    "Customers" to { nav.go("customers") },
                    "Stock" to { nav.go("stock") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.forEach { (l, go) ->
                        Box(
                            Modifier.weight(1f).height(36.dp).shadow(1.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))
                                .background(C.Card).border(1.dp, C.Stroke, RoundedCornerShape(10.dp)).press(go),
                            contentAlignment = Alignment.Center,
                        ) { Text(l, color = C.Text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Clip) }
                    }
                }
            }

            if (!sm) item {
                Glass(Modifier.fillMaxWidth()) {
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

            item {
                Glass(Modifier.fillMaxWidth()) {
                    CardTitle("Pending Udhari") { Text("Tap to Collect", color = C.Text3, style = MaterialTheme.typography.labelMedium) }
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
                                Text(Fmt.rs(s.num("pendingAmount")), color = C.Amber, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        if (udhari.size > 8) Text("Aur ${udhari.size - 8} • Sab dekhein", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.fillMaxWidth().press { nav.go("sales") }.padding(top = 6.dp))
                    }
                }
            }

            if (!sm) item {
                Glass(Modifier.fillMaxWidth(), padding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 0.dp)) {
                    CardTitle("Today's Passbook") {
                        Text("Today", color = C.Gold, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Ink).press { nav.go("passbook") }.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                    if (cf.loading) Shimmer(Modifier.fillMaxWidth().height(50.dp))
                    else if (todayTx.isEmpty()) Text("Aaj abhi koi entry nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp))
                    else todayTx.take(12).forEachIndexed { i, t -> if (i > 0) Divider(); TxRow(t, hide = !show) }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().background(C.Field).press { nav.go("passbook") }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text("Pichhle Dino Ka Statement Dekhein", color = C.Blue, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun RatesBar(r: Calc.Rates) {
    Row(
        Modifier.fillMaxWidth().shadow(3.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(C.inkBrush)
            .border(1.dp, C.Gold.copy(alpha = 0.35f), RoundedCornerShape(14.dp)).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("24K (10g)" to r.r24, "22K (10g)" to r.r22, "18K (10g)" to r.r18, "Silver (1kg)" to r.silver).forEachIndexed { i, (k, v) ->
            if (i > 0) Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.1f)))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(k.uppercase(), color = Color(0xFFB7BCC8), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Text(
                    if (v > 0) Fmt.rs(v) else "₹0",
                    style = MaterialTheme.typography.titleSmall.copy(brush = if (i == 3) Brush.linearGradient(listOf(Color.White, Color(0xFFCBD2DC))) else C.goldBrush),
                    fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BalTile(m: Modifier, label: String, value: String, tint: Color = C.Gold, dark: Boolean = false, loading: Boolean, onClick: () -> Unit) {
    Column(
        m.clip(RoundedCornerShape(11.dp)).background(if (dark) C.Ink else C.Field)
            .border(1.dp, if (dark) C.Gold.copy(alpha = 0.7f) else C.Stroke, RoundedCornerShape(11.dp))
            .press(onClick).padding(vertical = 9.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = if (dark) Color(0xFFD5D8E0) else C.Text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        if (loading) Shimmer(Modifier.width(60.dp).height(16.dp))
        else AnimatedContent(value, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "bal") { v ->
            Text(v, color = if (dark) C.Gold else tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp)
        }
    }
}

@Composable
private fun DashedLine() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(50) { Box(Modifier.weight(1f).height(1.dp).background(C.Stroke)) }
    }
}

@Composable
private fun MoneyBtn(m: Modifier, title: String, sub: String, brush: Brush, onClick: () -> Unit) {
    Column(
        m.shadow(4.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(brush).press(onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(sub, color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp), maxLines = 2)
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
