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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.OpenInNew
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
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.SectionTitle
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import java.time.LocalDateTime

private fun loanName(l: Doc) = l.str("custName").ifBlank { l.str("customerName") }.ifBlank { "Grahak" }
private fun loanNo(l: Doc) = l.str("loanNo").ifBlank { l.str("id").takeLast(4) }

@Composable
fun LoansScreen(nav: Nav, bottomPad: PaddingValues) {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var f by rememberSaveable { mutableStateOf("Chalu") }
    val now = remember { LocalDateTime.now() }
    // Har loan ka abhi ka hisaab ek baar
    val calc = remember(loans.docs) { loans.docs.associate { it.str("_docId") to Calc.loan(it, now) } }
    val sorted = remember(loans.docs) { loans.docs.sortedByDescending { anyNo(it) } }
    val shown = remember(sorted, q, f, calc) {
        val qq = q.trim().lowercase()
        sorted.filter { l ->
            val st = calc[l.str("_docId")]
            val active = l["status"] == "active" && st?.closed != true
            val okF = when (f) {
                "Chalu" -> active
                "Due nikal gaya" -> active && (Fmt.parse(l["dueDate"])?.isBefore(now) == true)
                "Band" -> !active
                else -> true
            }
            okF && (qq.isEmpty() || loanName(l).lowercase().contains(qq) || loanNo(l).contains(qq) || l.str("custMobile").contains(qq) || l.str("description").lowercase().contains(qq))
        }
    }
    val activeAll = sorted.filter { it["status"] == "active" && calc[it.str("_docId")]?.closed != true }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Girvi", "${activeAll.size} chalu loan") { RoundBtn(Icons.Rounded.Add) { nav.web("loans.html", "Naya Girvi") } }
            if (!loans.loading && activeAll.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat(Modifier.weight(1f), "Mool baahar", Fmt.short(activeAll.sumOf { calc[it.str("_docId")]?.principalLeft ?: 0.0 }), C.Gold)
                    Stat(Modifier.weight(1f), "Byaaj baaki", Fmt.short(activeAll.sumOf { calc[it.str("_docId")]?.interestDue ?: 0.0 }), C.Amber)
                    Stat(Modifier.weight(1f), "Sona girvi", String.format(java.util.Locale.US, "%.1f g", activeAll.filter { !it.str("purity").lowercase().contains("silver") }.sumOf { it.num("weight") }), C.GoldLight)
                }
            }
            SearchBox(q, { q = it }, "Naam, loan no., mobile ya saaman", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            FilterChips(listOf("Chalu", "Due nikal gaya", "Band", "Sab"), f, { f = it })
            Spacer(Modifier.height(6.dp))
            OfflineBanner(!loans.loading && loans.fromCache, loans.error)
            if (loans.loading) { ShimmerList(); return@Column }
            if (shown.isEmpty()) { Empty(Icons.Rounded.Savings, "Koi girvi nahi", "Doosra filter chuniye"); return@Column }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad.calculateBottomPadding() + 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown, key = { it.str("_docId") }) { l ->
                    LoanCard(l, calc[l.str("_docId")], Modifier.animateItem(), inset = false) { nav.go("loan/${l.str("_docId")}") }
                }
            }
        }
    }
}

private fun anyNo(l: Doc): Double = l.num("loanNo").let { if (it > 0) it else l.num("id") / 1e13 }

@Composable
fun LoanCard(l: Doc, st0: Calc.LoanState? = null, modifier: Modifier = Modifier, inset: Boolean = true, onClick: () -> Unit) {
    val st = st0 ?: remember(l) { Calc.loan(l) }
    val closed = l["status"] != "active" || st.closed
    val overdue = !closed && Fmt.parse(l["dueDate"])?.isBefore(LocalDateTime.now()) == true
    Glass(modifier.fillMaxWidth().padding(horizontal = if (inset) 16.dp else 0.dp, vertical = if (inset) 4.dp else 0.dp),
        padding = PaddingValues(14.dp), radius = 18.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background((if (closed) C.Text3 else C.Amber).copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Text("#" + loanNo(l), color = if (closed) C.Text3 else C.Amber, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(loanName(l), color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(l.str("description").ifBlank { "Gahna" }, if (l.num("weight") > 0) Fmt.wt(l.num("weight")) else "", Fmt.date(l["date"]))
                    .filter { it.isNotBlank() }.joinToString("  •  "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.rs(if (closed) l.num("amount") else st.net), color = if (closed) C.Text3 else C.Gold, style = MaterialTheme.typography.titleMedium)
                when {
                    closed -> Pill("Band", C.Text3)
                    overdue -> Pill("Due nikla", C.Red)
                    else -> Pill("${l.num("ratePercent").let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }}% / mahina", C.Green)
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
                if (l != null) RoundBtn(Icons.Rounded.OpenInNew) { nav.web("loans.html", "Girvi (website)") }
            }
            if (l == null) { if (loans.loading) ShimmerList() else Empty(Icons.Rounded.Savings, "Loan nahi mila"); return@Column }
            val st = remember(l) { Calc.loan(l) }
            val closed = l["status"] != "active" || st.closed
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Glass(Modifier.padding(16.dp).fillMaxWidth(), highlight = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (closed) "LOAN BAND HO CHUKA" else "AAJ KUL LENA HAI", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                                Text(Fmt.rs(if (closed) 0.0 else st.net), style = MaterialTheme.typography.displaySmall.copy(brush = C.goldBrush))
                            }
                            Pill(if (closed) "BAND" else "CHALU", if (closed) C.Text3 else C.Green)
                        }
                        if (!closed) {
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Stat(Modifier.weight(1f), "Mool baaki", Fmt.rs(st.principalLeft), C.Text)
                                Stat(Modifier.weight(1f), "Byaaj baaki", Fmt.rs(st.interestDue), C.Amber)
                            }
                        }
                    }
                }
                item {
                    Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        KV("Grahak", loanName(l)); if (l.str("custMobile").isNotBlank()) KV("Mobile", l.str("custMobile"))
                        KV("Saaman", l.str("description").ifBlank { "Gahna" })
                        if (l.num("weight") > 0) KV("Wazan", Fmt.wt(l.num("weight")) + if (l.str("purity").isNotBlank()) "  (${l.str("purity")})" else "")
                        KV("Loan raqam", Fmt.rs(l.num("amount")), C.Gold, bold = true)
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
                    item { SectionTitle("Top-up (aur paisa diya)") }
                    item { Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { tops.forEach { KV(Fmt.date(it["date"]), "+" + Fmt.rs(it.num("amount")), C.Amber) } } }
                }
                val pays = l.list("payments")
                if (pays.isNotEmpty()) {
                    item { SectionTitle("Jama (${pays.size})") }
                    item {
                        Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                            pays.sortedBy { it.str("date") }.forEach { p -> KV("${Fmt.date(p["date"])}  •  ${p.str("mode").ifBlank { "Cash" }}", Fmt.rs(p.num("totalAmount")), C.Green) }
                        }
                    }
                }
                item { SectionTitle("Mahine ka hisaab") }
                item {
                    Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            listOf("Mahina" to 1.3f, "Mool" to 1f, "Byaaj" to 1f, "Diya" to 1f).forEach { (h, w) ->
                                Text(h, color = C.Text3, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(w))
                            }
                        }
                        Divider()
                        st.ledger.forEach { r ->
                            val paid = r.paidInterest >= r.interestCharged - 0.5
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Text(r.month, color = C.Text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.3f))
                                Text(Fmt.short(r.openPrincipal), color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(Fmt.rs(r.interestCharged), color = C.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(Fmt.rs(r.paidInterest), color = if (paid) C.Green else C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                item {
                    Text("Byaaj ka hisaab website wale tareeke se hi lagaya gaya hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(20.dp))
                }
            }
        }
    }
}
