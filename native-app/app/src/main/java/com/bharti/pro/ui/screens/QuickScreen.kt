package com.bharti.pro.ui.screens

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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Warning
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
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.MilanWriter
import com.bharti.pro.data.QuickCash
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Quick Book (quick.html): din ki rokad — pichhle LOCK din ke closing se opening, aaj ka IN / OUT, closing galla + bank.
 * Locked din par wahi snapshot dikhta hai jo Cash Milan ke waqt lock hua tha.
 * Paisa aaya / gaya = native entry. Cash Milan (note ginna + din lock), Uchina, Quick Sale → website.
 */
@Composable
fun QuickScreen(nav: Nav) {
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val milan by remember { Repo.setting("cash_milan_history") }.collectAsStateWithLifecycle()
    var dayS by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var dir by rememberSaveable { mutableStateOf("Sab") }
    var money by remember { mutableStateOf<Boolean?>(null) }
    money?.let { d -> MoneySheet(d, nav) { money = null } }
    val day = LocalDate.parse(dayS)
    val isToday = day == LocalDate.now()
    val q by produceState<QuickCash.Out?>(null, cf.docs, milan, dayS) {
        value = withContext(Dispatchers.Default) { QuickCash.compute(cf.docs, milan, dayS) }
    }
    // Cash Milan ke liye poora din (uchina + sona) — quick.html ka snapshot hisaab
    val others = listOf("sales", "purchases", "old_gold", "merchant_payments", "orders", "inventory", "customers")
        .map { c -> remember(c) { Repo.live(c) }.collectAsStateWithLifecycle().value }
    val rates by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val gCats by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val sCats by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val uchina by remember { Repo.setting("rokad_uchina_list") }.collectAsStateWithLifecycle()
    val fresh = !cf.loading && !cf.fromCache && others.all { !it.loading && !it.fromCache }
    val lists = MilanWriter.Lists(cf.docs, others[0].docs, others[1].docs, others[2].docs, others[3].docs, others[4].docs, others[5].docs, others[6].docs)
    @Suppress("UNCHECKED_CAST")
    val full by produceState<QuickDay.Out?>(null, lists.cashflow, others.map { it.docs }, milan, rates, gCats, sCats, uchina, dayS) {
        value = null
        if (others.any { it.loading }) return@produceState
        value = withContext(Dispatchers.Default) {
            QuickDay.compute(QuickDay.Data(lists.cashflow, lists.sales, lists.purchases, lists.oldGold, lists.mPayments, lists.orders, lists.inventory, lists.customers,
                (milan as? Map<String, Any?>) ?: emptyMap(), uchina, QuickDay.ctx(rates, gCats, sCats)), dayS)
        }
    }
    var milanOpen by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Website jaisa: Quick khulte hi pichhle bina-lock din (farak 0) apne aap lock — sirf taaza data par, ek baar
    androidx.compose.runtime.LaunchedEffect(fresh) {
        if (!fresh || AutoLockOnce.done) return@LaunchedEffect
        AutoLockOnce.done = true
        try {
            val done = MilanWriter.autoLock(lists)
            if (done.isNotEmpty()) android.widget.Toast.makeText(ctx, "🔒 Auto-lock: ${done.joinToString(", ")} apne-aap lock ho gaya.", android.widget.Toast.LENGTH_LONG).show()
        } catch (e: Exception) { AutoLockOnce.done = false }
    }
    val fd = full
    if (milanOpen && fd != null) MilanSheet(fd, lists, fresh) { milanOpen = false }
    var uchOpen by remember { mutableStateOf(false) }
    if (uchOpen) UchinaSheet(dayS, q?.locked == true) { uchOpen = false }
    var qsOpen by remember { mutableStateOf(false) }
    if (qsOpen) QuickSaleSheet(dayS, nav) { qsOpen = false }
    var printOpen by remember { mutableStateOf(false) }
    if (printOpen) QuickBookPrintSheet(dayS) { printOpen = false }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Quick Book", "Roz ki rokad aur Cash Milan", onBack = nav::back) { HeaderBtn(label = "🖨") { if (q?.locked == true) printOpen = true else android.widget.Toast.makeText(ctx, "Print sirf lock hue din ka hota hai. Pehle Cash Milan karke din lock karo.", android.widget.Toast.LENGTH_LONG).show() }; HeaderBtn(label = "+ Quick Sale") { if (q?.locked == true) android.widget.Toast.makeText(ctx, "Ye din lock hai. Pehle Unlock karein.", android.widget.Toast.LENGTH_LONG).show() else qsOpen = true } }
            DayBar(day, { dayS = it.toString() }, Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp))
            Spacer(Modifier.height(6.dp))
            if (!cf.loading && (cf.fromCache || cf.error != null)) OfflineBanner(cf.fromCache, cf.error)
            val r = q
            if (cf.loading || r == null) { ShimmerList(); return@Column }
            val lines = r.lines.filter { dir == "Sab" || (dir == "IN") == it.isIn }.reversed()
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                if (r.missedDays.isNotEmpty()) item {
                    Banner(Icons.Rounded.Warning, C.Amber,
                        "${r.missedDays.size} din ka Cash Milan baaki: " + r.missedDays.takeLast(4).joinToString(", ") { Fmt.dateNoYear(it) } + if (r.missedDays.size > 4) " …" else "",
                        "Dekho →") { dayS = r.missedDays.first() }
                }
                item {
                    if (r.locked) Banner(Icons.Rounded.Lock, C.Green, "Ye din LOCK hai (Cash Milan ho gaya). Hisaab ab nahi badlega.", "Dekho →") { milanOpen = true }
                    else Banner(Icons.Rounded.LockOpen, C.Text2, if (isToday) "Din khula hai. Dukaan band karte waqt Cash Milan karke lock karein." else "Ye din abhi lock nahi hua.",
                        "Cash Milan →") { milanOpen = true }
                }
                item {
                    Glass(Modifier.fillMaxWidth(), highlight = true) {
                        Text("GALLE ME HONA CHAHIYE", color = C.Text2, style = MaterialTheme.typography.labelSmall)
                        Text(Fmt.rs(fd?.closeGalla ?: r.closeCash), color = C.Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        if (fd != null && fd.closeUchinaSum > 0) Text("Uchina (bahar diya) ${Fmt.rs(fd.closeUchinaSum)}: " + fd.closeUchina.joinToString(" | ") { "${it["name"]} ${Fmt.rs(com.bharti.pro.data.anyNum(it["amount"]))}" },
                            color = C.Amber, style = MaterialTheme.typography.bodySmall)
                        Text("Bank / UPI: ${Fmt.rs(r.closeBank)} • Kul ${Fmt.rs(r.closeCash + r.closeBank)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                        r.counted?.let { c ->
                            val diff = c - r.closeCash
                            Spacer(Modifier.height(4.dp))
                            Text("Gina gaya: ${Fmt.rs(c)} • " + when { Math.abs(diff) < 0.5 -> "100% sahi ✓"; diff < 0 -> "${Fmt.rs(-diff)} kam"; else -> "${Fmt.rs(diff)} zyada" },
                                color = if (Math.abs(diff) < 0.5) C.Green else C.Red, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box3(Modifier.weight(1f), "OPENING", r.openCash, r.openBank, C.Text, if (r.prevLock != null) "Lock ${Fmt.dateNoYear(r.prevLock)} se" else null)
                        Box3(Modifier.weight(1f), "AAYA (IN)", r.inCash, r.inBank, C.Green, null)
                        Box3(Modifier.weight(1f), "GAYA (OUT)", r.outCash, r.outBank, C.Red, null)
                    }
                }
                if (!Repo.isSalesman) item {
                    FButton("💰 Uchina dena / wapas" + if (fd != null && fd.closeUchinaSum > 0) "  (${Fmt.rs(fd.closeUchinaSum)} bahar)" else "", brush = androidx.compose.ui.graphics.SolidColor(C.GoldSoft), textColor = C.Ink) { uchOpen = true }
                }
                item {
                    FButton(if (r.locked) "🔒 Cash Milan dekho" else "Cash Milan karo (note gin kar lock)", busy = fd == null) { milanOpen = true }
                }
                fd?.let { o ->
                    item {
                        Glass(Modifier.fillMaxWidth()) {
                            Text("SONA (gram) — opening → closing", color = C.Text2, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(4.dp))
                            Line2("Net (dukaan ka stock)", "${gram3(o.openNet)} → ${gram3(o.closingNet)}", C.GoldDeep)
                            Line2("Old (purana sona)", "${gram3(o.openOld)} → ${gram3(o.closingOld)}", C.Purple)
                            Line2("Mix (langadi / fine)", "${gram3(o.openMix)} → ${gram3(o.closingMix)}", C.Text)
                        }
                    }
                }
                if (isToday && !r.locked) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FButton("+ Paisa Aaya", Modifier.weight(1f), brush = C.greenBrush, textColor = Color.White) { money = true }
                        FButton("− Paisa Gaya", Modifier.weight(1f), brush = C.redBrush, textColor = Color.White) { money = false }
                    }
                }
                item { Seg(listOf("Sab", "IN", "OUT"), dir, { dir = it }) }
                if (lines.isEmpty()) item { Empty(Icons.Rounded.Bolt, "Is din koi entry nahi") }
                items(lines, key = { it.doc.str("_docId") }) { l -> QLine(l) }
                item {
                    Text("Print (🖨) lock hue din ka website jaisa Hindi rojmel chhapta hai. Metal / system wali entry yahan nahi gini jaati.",
                        color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
                }
            }
        }
    }
}

@Composable
private fun Banner(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, text: String, action: String?, onAction: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.09f)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = tint, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) Text(action, color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp).press(onAction))
    }
}

@Composable
private fun Box3(m: Modifier, label: String, cash: Double, bank: Double, tint: Color, sub: String?) {
    Glass(m, padding = PaddingValues(horizontal = 9.dp, vertical = 8.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(Fmt.short(cash + bank), color = tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("C ${Fmt.short(cash)}", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        Text("B ${Fmt.short(bank)}", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        if (sub != null) Text(sub, color = C.Text3, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun QLine(l: QuickCash.Line) {
    val d = l.doc
    val adj = QuickCash.isMilanAdj(d)
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(if (l.isIn) C.GreenSoft else C.RedSoft), contentAlignment = Alignment.Center) {
                Icon(if (l.isIn) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null, tint = if (l.isIn) C.Green else C.Red, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(d.str("note").ifBlank { d.str("partyName") }.ifBlank { d.str("category").ifBlank { "Entry" } }, color = C.Text, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(Fmt.time(d["date"]), d.str("category"), if (l.bank) d.str("mode").ifBlank { "Bank" } else "Cash", if (adj) "Milan adjust" else "")
                    .filter { it.isNotBlank() }.joinToString(" • "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text((if (l.isIn) "+" else "−") + Fmt.rs(l.amount), color = if (l.isIn) C.Green else C.Red, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** Ek app-session me auto-lock ek hi baar */
object AutoLockOnce { var done = false }
