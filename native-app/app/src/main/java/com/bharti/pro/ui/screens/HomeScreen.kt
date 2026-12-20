package com.bharti.pro.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Tx
import com.bharti.pro.data.num
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.GoldText
import com.bharti.pro.ui.components.IconBadge
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.SectionTitle
import com.bharti.pro.ui.components.Shimmer
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun HomeScreen(nav: Nav, bottomPad: PaddingValues) {
    val sm = Repo.isSalesman
    val cf by remember { if (sm) kotlinx.coroutines.flow.MutableStateFlow(com.bharti.pro.data.Live(loading = false)) else Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val ratesRaw by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()

    val book = remember(cf.docs) { Calc.cashbook(cf.docs) }
    val rates = remember(ratesRaw) { Calc.rates(ratesRaw) }
    val today = LocalDate.now()
    val todaySales = remember(sales.docs) {
        sales.docs.filter { it["status"] != "cancelled" && Fmt.day(it["date"]) == today }
    }
    val activeLoans = remember(loans.docs) { loans.docs.filter { it["status"] == "active" } }
    val todayTx = remember(book) { book.dayOf(today).txs.reversed() }
    var askLogout by remember { mutableStateOf(false) }
    if (askLogout) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askLogout = false },
        confirmButton = { androidx.compose.material3.TextButton({ askLogout = false; Repo.logout() }) { Text("Logout", color = C.Red) } },
        dismissButton = { androidx.compose.material3.TextButton({ askLogout = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("Logout karein?") },
        text = { Text("Dobara kholne par password daalna hoga.") },
        containerColor = C.Surface,
    )

    LazyColumn(contentPadding = PaddingValues(bottom = bottomPad.calculateBottomPadding() + 24.dp)) {
        item { Header(onLogout = { askLogout = true }) }
        item { OfflineBanner(show = !cf.loading && cf.fromCache && !sm, error = cf.error) }

        if (!sm) item {
            Hero(book.total, book.cash, book.bank, book.todayIn, book.todayOut, loading = cf.loading, onClick = { nav.go("passbook") })
        }
        item { RatesStrip(rates) }

        item { SectionTitle("Jaldi kaam") }
        item {
            val acts = buildList {
                add(Act("Naya Bill", Icons.Rounded.PostAdd, C.Gold) { nav.web("sales.html", "Naya Bill") })
                add(Act("Girvi", Icons.Rounded.Savings, C.Amber) { nav.go("loans") })
                add(Act("Grahak", Icons.Rounded.People, C.Blue) { nav.go("customers") })
                if (!sm) add(Act("Stock", Icons.Rounded.Inventory2, C.Green) { nav.go("stock") })
                if (!sm) add(Act("Passbook", Icons.AutoMirrored.Rounded.ReceiptLong, Color(0xFFC7A2FF)) { nav.go("passbook") })
                if (!sm) add(Act("Paisa In/Out", Icons.Rounded.Payments, C.Red) { nav.web("index.html", "Paisa In / Out") })
            }
            ActionGrid(acts)
        }

        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat(
                    Modifier.weight(1f), Icons.Rounded.ShoppingBag, C.Gold, "Aaj ki bikri",
                    Fmt.short(todaySales.sumOf { it.num("grandTotal") }), "${todaySales.size} bill", sales.loading,
                ) { nav.go("sales") }
                MiniStat(
                    Modifier.weight(1f), Icons.Rounded.Savings, C.Amber, "Chalu girvi",
                    Fmt.short(activeLoans.sumOf { it.num("amount") }), "${activeLoans.size} loan", loans.loading,
                ) { nav.go("loans") }
            }
        }

        if (!sm) {
            item {
                SectionTitle("Aaj ki passbook") {
                    Text("Sab dekhein", color = C.Gold, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { nav.go("passbook") })
                }
            }
            if (cf.loading) item { Column(Modifier.padding(horizontal = 16.dp)) { repeat(3) { Shimmer(Modifier.fillMaxWidth().height(64.dp)); Spacer(Modifier.height(8.dp)) } } }
            else if (todayTx.isEmpty()) item {
                Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Text("Aaj abhi koi len-den nahi hua", color = C.Text3, style = MaterialTheme.typography.bodyMedium)
                }
            }
            else {
                item {
                    Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
                        todayTx.take(6).forEach { TxRow(it) }
                        if (todayTx.size > 6) {
                            Row(Modifier.fillMaxWidth().press { nav.go("passbook") }.padding(14.dp), horizontalArrangement = Arrangement.Center) {
                                Text("Aur ${todayTx.size - 6} entry dekhein", color = C.Gold, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(onLogout: () -> Unit) {
    val h = LocalTime.now().hour
    val greet = when { h < 12 -> "Suprabhat"; h < 17 -> "Namaste"; else -> "Shubh sandhya" }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$greet 🙏", color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            GoldText("Bharti Jewellers", MaterialTheme.typography.headlineMedium)
            Text(Fmt.fullToday() + if (Repo.isSalesman) "  •  Salesman" else "", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x14FFFFFF)).press(onLogout), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.Logout, "Logout", tint = C.Text2, modifier = Modifier.size(20.dp))
        }
    }
}

/** Number ginti karte hue upar chadhta hai */
@Composable
fun CountUp(value: Double, style: androidx.compose.ui.text.TextStyle, color: Color? = null, gold: Boolean = false, short: Boolean = false) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(value) { a.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    val s = if (short) Fmt.short(a.value.toDouble()) else Fmt.rs(a.value.toDouble())
    if (gold) GoldText(s, style) else Text(s, style = style, color = color ?: C.Text, maxLines = 1)
}

@Composable
private fun Hero(total: Double, cash: Double, bank: Double, tin: Double, tout: Double, loading: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(C.heroBrush).border(1.dp, Brush.linearGradient(listOf(C.Gold.copy(alpha = 0.55f), Color.Transparent, C.Gold.copy(alpha = 0.25f))), RoundedCornerShape(28.dp))
            .press(onClick).padding(22.dp),
    ) {
        Icon(Icons.Rounded.Diamond, null, tint = Color.White.copy(alpha = 0.05f), modifier = Modifier.size(150.dp).align(Alignment.TopEnd).padding(start = 30.dp))
        Column {
            Text("KUL BALANCE", color = C.GoldLight.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(4.dp))
            if (loading) Shimmer(Modifier.width(200.dp).height(42.dp))
            else CountUp(total, MaterialTheme.typography.displaySmall, gold = true)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Split(Modifier.weight(1f), Icons.Rounded.AccountBalanceWallet, "Galla (Cash)", cash, loading)
                Split(Modifier.weight(1f), Icons.Rounded.AccountBalance, "Bank / UPI", bank, loading)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Flow(Icons.Rounded.ArrowDownward, C.Green, "Aaj aaya", tin, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.12f)))
                Flow(Icons.Rounded.ArrowUpward, C.Red, "Aaj gaya", tout, Modifier.weight(1f).padding(start = 14.dp))
            }
        }
    }
}

@Composable
private fun Split(m: Modifier, icon: ImageVector, label: String, v: Double, loading: Boolean) {
    Column(m.clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.22f)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = C.GoldLight.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = C.Text2, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        if (loading) Shimmer(Modifier.width(90.dp).height(22.dp))
        else CountUp(v, MaterialTheme.typography.titleLarge, color = C.Text)
    }
}

@Composable
private fun Flow(icon: ImageVector, tint: Color, label: String, v: Double, m: Modifier) {
    Row(m, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, color = C.Text3, style = MaterialTheme.typography.labelMedium)
            Text(Fmt.rs(v), color = tint, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun RatesStrip(r: Calc.Rates) {
    Glass(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), padding = PaddingValues(horizontal = 6.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("24K" to r.r24, "22K" to r.r22, "18K" to r.r18, "Chandi" to r.silver).forEachIndexed { i, (k, v) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(k, color = if (i == 3) Color(0xFFD9DEE6) else C.Gold, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(if (v > 0) Fmt.rs(v) else "—", color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(if (i == 3) "/kg" else "/10g", color = C.Text3, fontSize = 10.sp)
                }
            }
        }
    }
}

private data class Act(val label: String, val icon: ImageVector, val tint: Color, val go: () -> Unit)

@Composable
private fun ActionGrid(acts: List<Act>) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        acts.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { a ->
                    Glass(Modifier.weight(1f), padding = PaddingValues(vertical = 16.dp, horizontal = 8.dp), onClick = a.go) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            IconBadge(a.icon, a.tint, 46.dp)
                            Spacer(Modifier.height(9.dp))
                            Text(a.label, color = C.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MiniStat(m: Modifier, icon: ImageVector, tint: Color, label: String, value: String, sub: String, loading: Boolean, onClick: () -> Unit) {
    Glass(m, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint, 36.dp)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronRight, null, tint = C.Text3)
        }
        Spacer(Modifier.height(12.dp))
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelMedium)
        if (loading) Shimmer(Modifier.width(80.dp).height(26.dp)) else Text(value, color = C.Text, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        Text(sub, color = C.Text3, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun TxRow(t: Tx, showBal: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background((if (t.isIn) C.Green else C.Red).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(if (t.isIn) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null, tint = if (t.isIn) C.Green else C.Red, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(Fmt.time(t.doc["date"]), t.category, if (t.isCash) "Cash" else t.mode).filter { it.isNotBlank() }.joinToString("  •  "),
                color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text((if (t.isIn) "+" else "−") + Fmt.rs(t.amount), color = if (t.isIn) C.Green else C.Red, style = MaterialTheme.typography.titleSmall)
            if (showBal) Text("Galla ${Fmt.short(t.cashBal)} • Bank ${Fmt.short(t.bankBal)}", color = C.Text3, fontSize = 10.sp)
        }
    }
}
