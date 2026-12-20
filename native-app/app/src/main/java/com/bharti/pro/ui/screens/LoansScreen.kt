package com.bharti.pro.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Avatar
import com.bharti.pro.ui.components.BrandHeader
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.SectionTitle
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.time.LocalDateTime
import java.util.Locale

private fun loanName(l: Doc) = l.str("custName").ifBlank { l.str("customerName") }.ifBlank { "Grahak" }
private fun loanNo(l: Doc) = l.str("loanNo").ifBlank { l.str("id").takeLast(4) }

/** Girvi: website jaisa - upar 4 dabbe, phir grahak ke hisaab se list */
@Composable
fun LoansScreen(nav: Nav, bottomPad: PaddingValues) {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val ratesRaw by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf("Chalu") }
    var all by rememberSaveable { mutableStateOf(false) }
    val r22 = Calc.rates(ratesRaw).r22
    val now = remember { LocalDateTime.now() }
    val states = remember(loans.docs) { loans.docs.associate { it.str("_docId") to Calc.loan(it, now) } }
    val groups = remember(loans.docs, states, r22) { Calc.loanGroups(loans.docs, states, r22) }
    val act = groups.filter { it.active.isNotEmpty() }
    val tabGroups = if (tab == "Chalu") act else groups.filter { it.closed.isNotEmpty() }
    val term = q.trim().lowercase()
    val attention = tab == "Chalu" && !all && term.replace(" ", "").length < 4
    val shown = remember(tabGroups, term, attention) {
        if (attention) tabGroups.sortedWith(compareByDescending<Calc.LoanGroup> { it.risky }.thenByDescending { it.interest }).take(8)
        else tabGroups.filter { term.isEmpty() || it.name.lowercase().contains(term) || it.mobile.contains(term) }.sortedBy { it.name.lowercase() }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            BrandHeader { HeaderBtn(Icons.Rounded.Add, "Naya") { nav.web("loans.html") } }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = bottomPad.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    val p = act.sumOf { it.principal }; val i = act.sumOf { it.interest }
                    val gold = act.flatMap { it.active }.filter { !it.str("purity").lowercase().contains("silver") }.sumOf { it.num("weight") }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box4(Modifier.weight(1f), "MUDDAL BAAKI", Fmt.rs(p), C.Green)
                            Box4(Modifier.weight(1f), "BYAAJ SAHIT", Fmt.rs(p + i), C.Blue)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box4(Modifier.weight(1f), "CHALU CUSTOMER", "${act.size}", C.Text)
                            Box4(Modifier.weight(1f), "GIRVI SONA", String.format(Locale.US, "%.2f g", gold), C.Orange)
                        }
                    }
                }
                item { SearchBox(q, { q = it }, "Customer ka naam ya mobile...") }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Seg(listOf("Chalu", "Band"), tab, { tab = it; all = false }, Modifier.width(170.dp))
                        Spacer(Modifier.weight(1f))
                        Text("${tabGroups.size} customer", color = C.Text3, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (!loans.loading && (loans.fromCache || loans.error != null)) item { OfflineBanner(loans.fromCache, loans.error) }
                if (loans.loading) item { ShimmerList(5) }
                else {
                    if (attention && tabGroups.isNotEmpty()) item {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.GoldSoft).border(1.dp, C.GoldLight, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Dhyan dene wale ${shown.size} · risk aur sabse zyada byaaj", color = C.GoldDeep, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            Text("Sab ${tabGroups.size} dikhao", color = C.Ink, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { all = true })
                        }
                    }
                    if (!attention && tab == "Band" && term.isEmpty() && !all) item {
                        Empty(Icons.Rounded.Savings, "Band girvi wale ka naam likho", "Ya sab dekhne ke liye neeche dabao")
                        Text("Sab ${tabGroups.size} band dikhao", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.fillMaxWidth().press { all = true }.padding(8.dp))
                    } else if (shown.isEmpty()) item { Empty(Icons.Rounded.Savings, "Koi girvi nahi mili") }
                    else items(shown, key = { it.customerId }) { g -> GroupRow(g, tab == "Band", Modifier.animateItem()) { nav.go("girvi/${enc(g.customerId)}") } }
                }
            }
        }
    }
}

private fun enc(s: String) = android.net.Uri.encode(s)

@Composable
private fun Box4(m: Modifier, label: String, value: String, tint: Color) {
    Glass(m, padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelSmall)
        Text(value, color = tint, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun GroupRow(g: Calc.LoanGroup, closedTab: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Glass(modifier.fillMaxWidth(), padding = PaddingValues(10.dp), onClick = onClick, highlight = g.risky && !closedTab) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(g.name)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(g.name, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.mobile.ifBlank { "Mobile nahi" }, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(6.dp))
                    when {
                        closedTab -> Pill("${g.closed.size} band", C.Green)
                        g.risky -> Pill("⚠ Sone se zyada", C.Red)
                        else -> Pill("${g.active.size} chalu", C.GoldDeep)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (closedTab) {
                    Text(Fmt.rs(g.closedPrincipal), color = C.Green, style = MaterialTheme.typography.titleSmall)
                    Text("✓ Band", color = C.Green, style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(Fmt.rs(g.principal), color = C.Text, style = MaterialTheme.typography.titleSmall)
                    Text("+ ${Fmt.rs(g.interest)} byaaj", color = C.Amber, style = MaterialTheme.typography.bodySmall)
                }
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = C.Text3, modifier = Modifier.size(18.dp))
        }
    }
}

/** Ek grahak ki saari girvi */
@Composable
fun CustomerLoansScreen(nav: Nav, custKey: String) {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val mine = remember(loans.docs, custKey) {
        loans.docs.filter { it.str("customerId").ifBlank { it.str("custName") } == custKey }.sortedByDescending { it.num("loanNo") }
    }
    val name = mine.firstOrNull()?.let { loanName(it) } ?: "Girvi"
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(name, mine.firstOrNull()?.str("custMobile"), onBack = nav::back)
            if (loans.loading) { ShimmerList(); return@Column }
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                items(mine, key = { it.str("_docId") }) { l -> LoanCard(l, inset = false) { nav.go("loan/${l.str("_docId")}") } }
            }
        }
    }
}

@Composable
fun LoanCard(l: Doc, st0: Calc.LoanState? = null, modifier: Modifier = Modifier, inset: Boolean = true, onClick: () -> Unit) {
    val st = st0 ?: remember(l) { Calc.loan(l) }
    val closed = l["status"] != "active" || st.closed
    val overdue = !closed && Fmt.parse(l["dueDate"])?.isBefore(LocalDateTime.now()) == true
    Glass(modifier.fillMaxWidth().padding(horizontal = if (inset) 12.dp else 0.dp, vertical = if (inset) 4.dp else 0.dp),
        padding = PaddingValues(10.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (closed) C.Field else C.GoldSoft), contentAlignment = Alignment.Center) {
                Text("#" + loanNo(l), color = if (closed) C.Text3 else C.GoldDeep, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(l.str("description").ifBlank { "Gahna" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(if (l.num("weight") > 0) Fmt.wt(l.num("weight")) else "", l.str("purity"), Fmt.date(l["date"]))
                    .filter { it.isNotBlank() }.joinToString(" • "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.rs(if (closed) l.num("amount") else st.net), color = if (closed) C.Text3 else C.Text, style = MaterialTheme.typography.titleSmall)
                when {
                    closed -> Pill("Band", C.Green)
                    overdue -> Pill("Due nikla", C.Red)
                    else -> Pill("${l.num("ratePercent").let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }}% / mahina", C.GoldDeep)
                }
            }
        }
    }
}

@Composable
fun LoanDetailScreen(nav: Nav, docId: String) {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val l = loans.docs.firstOrNull { it.str("_docId") == docId }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(l?.let { "Girvi #" + loanNo(it) } ?: "Girvi", l?.let { loanName(it) }, onBack = nav::back) {
                if (l != null) HeaderBtn(Icons.AutoMirrored.Rounded.OpenInNew, "Jama / Band") { nav.web("loans.html") }
            }
            if (l == null) { if (loans.loading) ShimmerList() else Empty(Icons.Rounded.Savings, "Loan nahi mila"); return@Column }
            val st = remember(l) { Calc.loan(l) }
            val closed = l["status"] != "active" || st.closed
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Glass(Modifier.fillMaxWidth(), highlight = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (closed) "LOAN BAND HO CHUKA" else "AAJ KUL LENA HAI", color = C.Text2, style = MaterialTheme.typography.labelSmall)
                                Text(Fmt.rs(if (closed) 0.0 else st.net), color = C.Text, style = MaterialTheme.typography.displaySmall)
                            }
                            Pill(if (closed) "BAND" else "CHALU", if (closed) C.Text3 else C.Green)
                        }
                        if (!closed) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box4(Modifier.weight(1f), "MOOL BAAKI", Fmt.rs(st.principalLeft), C.Green)
                                Box4(Modifier.weight(1f), "BYAAJ BAAKI", Fmt.rs(st.interestDue), C.Amber)
                            }
                        }
                    }
                }
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        KV("Grahak", loanName(l)); if (l.str("custMobile").isNotBlank()) KV("Mobile", l.str("custMobile"))
                        KV("Saaman", l.str("description").ifBlank { "Gahna" })
                        if (l.num("weight") > 0) KV("Wazan", Fmt.wt(l.num("weight")) + if (l.str("purity").isNotBlank()) "  (${l.str("purity")})" else "")
                        KV("Loan raqam", Fmt.rs(l.num("amount")), C.GoldDeep, bold = true)
                        KV("Byaaj dar", "${l.num("ratePercent")}% / mahina")
                        KV("Shuru", Fmt.date(l["date"]))
                        if (l["dueDate"] != null) KV("Due date", Fmt.date(l["dueDate"]))
                        KV("Mahine", "${st.months}")
                        KV("Kul jama hua", Fmt.rs(st.totalPaid), C.Green)
                        if (closed && l["closeDate"] != null) KV("Band hua", Fmt.date(l["closeDate"]))
                    }
                }
                val tops = l.list("topUps")
                if (tops.isNotEmpty()) {
                    item { SectionTitle("Top-up (aur paisa diya)", Modifier.padding(top = 2.dp)) }
                    item { Glass(Modifier.fillMaxWidth()) { tops.forEach { KV(Fmt.date(it["date"]), "+" + Fmt.rs(it.num("amount")), C.Amber) } } }
                }
                val pays = l.list("payments")
                if (pays.isNotEmpty()) {
                    item { SectionTitle("Jama (${pays.size})") }
                    item {
                        Glass(Modifier.fillMaxWidth()) {
                            pays.sortedBy { it.str("date") }.forEach { p -> KV("${Fmt.date(p["date"])} • ${p.str("mode").ifBlank { "Cash" }}", Fmt.rs(p.num("totalAmount")), C.Green) }
                        }
                    }
                }
                item { SectionTitle("Mahine ka hisaab") }
                item {
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                        Row(Modifier.background(C.Ink).padding(horizontal = 12.dp, vertical = 7.dp)) {
                            listOf("Mahina" to 1.3f, "Mool" to 1f, "Byaaj" to 1f, "Diya" to 1f).forEach { (h, w) ->
                                Text(h, color = C.Gold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(w))
                            }
                        }
                        st.ledger.forEachIndexed { i, r ->
                            if (i > 0) Divider()
                            val paid = r.paidInterest >= r.interestCharged - 0.5
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                Text(r.month, color = C.Text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.3f))
                                Text(Fmt.short(r.openPrincipal), color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(Fmt.rs(r.interestCharged), color = C.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(Fmt.rs(r.paidInterest), color = if (paid) C.Green else C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
