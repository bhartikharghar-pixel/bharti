package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.launch
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Avatar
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

// Naam / mobile pehle grahak ki list se (loans.html jaisa: customerId se customer), na mile to girvi par likha hua
private fun loanCust(l: Doc, cm: Map<String, Doc>) = cm[l.str("customerId")]
private fun loanName(l: Doc, cm: Map<String, Doc> = emptyMap()) =
    loanCust(l, cm)?.str("name")?.takeIf { it.isNotBlank() } ?: l.str("custName").ifBlank { l.str("customerName") }.ifBlank { "Grahak" }
private fun loanMobile(l: Doc, cm: Map<String, Doc> = emptyMap()) =
    loanCust(l, cm)?.str("mobile")?.takeIf { it.isNotBlank() } ?: l.str("custMobile")

/** customers khaata: id -> customer */
@Composable
private fun rememberCustMap(): Map<String, Doc> {
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    return remember(custs.docs) { custs.docs.associateBy { it.str("id") } }
}
private fun loanNo(l: Doc) = l.str("loanNo").ifBlank { l.str("id").takeLast(4) }

/** Girvi: website jaisa - upar 4 dabbe, phir grahak ke hisaab se list */
@Composable
fun LoansScreen(nav: Nav, bottomPad: PaddingValues) {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val cmap = rememberCustMap()
    val ratesRaw by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf("Chalu") }
    var all by rememberSaveable { mutableStateOf(false) }
    var newLoan by remember { mutableStateOf(false) }
    if (newLoan) NewGirviSheet(nav) { newLoan = false }
    var oldLoans by remember { mutableStateOf(false) }
    if (oldLoans) OldLoansSheet { oldLoans = false }
    val r22 = Calc.rates(ratesRaw).r22
    val now = remember { LocalDateTime.now() }
    val states = remember(loans.docs) { loans.docs.associate { it.str("_docId") to Calc.loan(it, now) } }
    val groups = remember(loans.docs, states, r22, cmap) { Calc.loanGroups(loans.docs, states, r22, cmap) }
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
            com.bharti.pro.ui.components.SlimBar {
                Seg(listOf("Chalu", "Band"), tab, { tab = it; all = false }, Modifier.weight(1f), dark = true)
                if (!Repo.isSalesman) { HeaderBtn(label = "📒 Purani") { oldLoans = true }; HeaderBtn(Icons.Rounded.Add, "Naya Girvi") { newLoan = true } }
            }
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
                        Text("${tabGroups.size} customer", color = C.Text3, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        ClearAuditLink(loans.docs)
                    }
                }
                if (!loans.loading && (loans.fromCache || loans.error != null)) item { OfflineBanner(loans.fromCache, loans.error) }
                if (loans.loading) item { ShimmerList(5) }
                else {
                    // website jaisa: 1-3 akshar par abhi dhyan dene wale hi, naam 4 akshar se dhoondha jaata hai
                    val typed = term.replace(" ", "").length
                    if (attention && typed in 1..3) item {
                        Text("Naam ya mobile ke kam se kam 4 akshar likho ($typed/4)", color = C.Text2, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
                    }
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
                Text(g.mobile.ifBlank { "Mobile nahi" }, color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                // dabba alag line par, taaki poora likha dikhe (jagah kam ho to kat jaata tha)
                Spacer(Modifier.height(3.dp))
                when {
                    closedTab -> Pill("${g.closed.size} band", C.Green)
                    g.risky -> Pill("⚠ Sone se zyada", C.Red)
                    else -> Pill("${g.active.size} chalu", C.GoldDeep)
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
            CustAuditTick(g.active, g.closed, closedTab)
            Icon(Icons.Rounded.ChevronRight, null, tint = C.Text3, modifier = Modifier.size(18.dp))
        }
    }
}

/** Ek grahak ki saari girvi */
@Composable
fun CustomerLoansScreen(nav: Nav, custKey: String) {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val cmap = rememberCustMap()
    val mine = remember(loans.docs, custKey) {
        loans.docs.filter { it.str("customerId").ifBlank { it.str("custName") } == custKey }.sortedByDescending { it.num("loanNo") }
    }
    val name = mine.firstOrNull()?.let { loanName(it, cmap) } ?: "Girvi"
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var look by remember { mutableStateOf(GirviLook.get(ctx)) }
    var showOff by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) } // detail se wapas aane par bhi khula rahe
    val kh = remember(mine) { com.bharti.pro.data.LoanKhata.build(mine) }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(name, mine.firstOrNull()?.let { loanMobile(it, cmap) }, onBack = nav::back)
            if (loans.loading) { ShimmerList(); return@Column }
            // v136: do layout, Card ya Jama-Nama Khata
            Seg(listOf("Card", "Khata"), look, { look = it; GirviLook.set(ctx, it) }, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
            if (kh.off.isNotEmpty()) OffGirviBtn(kh.off.size, showOff, Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp)) { showOff = !showOff }
            if (look == "Khata") LoanKhataView(kh, showOff, name, mine.firstOrNull()?.let { loanMobile(it, cmap) } ?: "") { nav.go("loan/$it") }
            else LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                val (off, chalu) = mine.partition { it.str("_docId") in kh.offIds }
                if (chalu.isEmpty()) item { Text("Is grahak ki koi chalu girvi nahi hai.", color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp)) }
                items(chalu, key = { it.str("_docId") }) { l -> LoanCard(l, inset = false) { nav.go("loan/${l.str("_docId")}") } }
                if (showOff) items(off, key = { it.str("_docId") }) { l ->
                    LoanCard(l, inset = false, kata = offLabel(kh.off.firstOrNull { it.docId == l.str("_docId") }?.offDate)) { nav.go("loan/${l.str("_docId")}") }
                }
            }
        }
    }
}

/** [kata] = off girvi ka label ("OFF • date"); diya ho to likhai kati hui dikhti hai */
@Composable
fun LoanCard(l: Doc, st0: Calc.LoanState? = null, modifier: Modifier = Modifier, inset: Boolean = true, kata: String? = null, onClick: () -> Unit) {
    val st = st0 ?: remember(l) { Calc.loan(l) }
    val closed = l["status"] != "active" || st.closed
    val overdue = !closed && Fmt.parse(l["dueDate"])?.isBefore(LocalDateTime.now()) == true
    val cut = if (kata != null) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
    Glass(modifier.fillMaxWidth().padding(horizontal = if (inset) 12.dp else 0.dp, vertical = if (inset) 4.dp else 0.dp),
        padding = PaddingValues(10.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (closed) C.Field else C.GoldSoft), contentAlignment = Alignment.Center) {
                Text("#" + loanNo(l), color = if (closed) C.Text3 else C.GoldDeep, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(l.str("description").ifBlank { "Gahna" }, color = if (kata != null) C.Text3 else C.Text, textDecoration = cut, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(if (l.num("weight") > 0) Fmt.wt(l.num("weight")) else "", l.str("purity"), Fmt.date(l["date"]))
                    .filter { it.isNotBlank() }.joinToString(" • "), color = C.Text3, textDecoration = cut, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.rs(if (closed) l.num("amount") else st.net), color = if (closed) C.Text3 else C.Text, textDecoration = cut, style = MaterialTheme.typography.titleSmall)
                when {
                    closed -> Pill(kata ?: "Band", C.Green)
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
    val cmap = rememberCustMap()
    var jama by remember { mutableStateOf(false) }
    if (jama && l != null) LoanPaySheet(l, "Girvi #${loanNo(l)} • ${loanName(l, cmap)}") { jama = false }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(l?.let { "Girvi #" + loanNo(it) } ?: "Girvi", l?.let { loanName(it, cmap) }, onBack = nav::back) {
                if (l != null && l["status"] == "active") HeaderBtn(label = "Jama / Chhudao") { jama = true }
            }
            if (l == null) { if (loans.loading) ShimmerList() else Empty(Icons.Rounded.Savings, "Loan nahi mila"); return@Column }
            val st = remember(l) { Calc.loan(l) }
            val closed = l["status"] != "active" || st.closed
            val due = rememberSaleDue(l.str("customerId")) // v179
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
                if (due.shown) item { GirviDueBanner(due) { KhataOpen.id.value = l.str("customerId"); nav.go("custkhata") } } // v179: grahak ki Sale udhari upar
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        KV("Grahak", loanName(l, cmap)); loanMobile(l, cmap).takeIf { it.isNotBlank() }?.let { KV("Mobile", it) }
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
                item { LoanToolsCard(l, loanName(l, cmap)) { nav.back() } }
                item { Glass(Modifier.fillMaxWidth()) { GirviPhotoCard(l, loanCust(l, cmap)) } }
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
                            pays.sortedBy { it.str("date") }.forEach { p -> if (com.bharti.pro.data.OldBook.isOld(p)) OldJamaLine(p, p.num("totalAmount")) { com.bharti.pro.data.OldBook.delLoanPay(l.str("_docId"), p) } else KV("${Fmt.date(p["date"])} • ${com.bharti.pro.data.LoanEngine.payMode(p)}", Fmt.rs(p.num("totalAmount")), C.Green) }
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


/** Girvi me jama ya poora chhudana (website ke Dashboard > Girvi jama jaisa) */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun GirviJamaSheet(l: Doc, onClose: () -> Unit) {
    val jamaCm = rememberCustMap()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val net = remember(l) { com.bharti.pro.data.LoanEngine.copy(l).also { com.bharti.pro.data.LoanEngine.recalc(it) }.let { com.bharti.pro.data.LoanEngine.net(it) } }
    var close by remember { mutableStateOf(false) }
    var topup by remember { mutableStateOf(false) }
    var amt by remember { mutableStateOf(net.interest.toLong().toString()) }
    var cash by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<String?>(null) }
    var lock by remember { mutableStateOf<com.bharti.pro.data.Writer.Lock?>(null) }

    fun go(lk: com.bharti.pro.data.Writer.Lock?) {
        val a = amt.toDoubleOrNull() ?: 0.0
        busy = true
        scope.launch {
            try {
                if (topup) {
                    com.bharti.pro.data.Writer.girviTopUp(l.str("_docId"), a, cash, "", lk)
                    android.widget.Toast.makeText(ctx, "✅ Loan #${loanNo(l)} me ${Fmt.rs(a)} jud gaye", android.widget.Toast.LENGTH_LONG).show()
                    onClose(); return@launch
                }
                val closed = com.bharti.pro.data.Writer.girviJama(l.str("_docId"), a, cash, lk)
                android.widget.Toast.makeText(ctx, if (closed) "🎉 Loan #${loanNo(l)} poora chhud gaya" else "✅ Loan #${loanNo(l)} me ${Fmt.rs(a)} jama", android.widget.Toast.LENGTH_LONG).show()
                onClose()
            } catch (e: Exception) { err = Repo.friendly(e) } finally { busy = false }
        }
    }
    fun check() {
        err = null
        val a = amt.toDoubleOrNull() ?: 0.0
        if (a <= 0) { err = "Sahi raqam daaliye"; return }
        busy = true
        scope.launch {
            val lk = com.bharti.pro.data.Writer.checkLock(); busy = false
            lock = lk
            when {
                !topup && close && a < net.net -> ask = "Poora chhudane ke liye ${Fmt.rs(net.net)} chahiye. Aap ${Fmt.rs(a)} le rahe hain, loan chalu rahega. Phir bhi itna jama karein?"
                lk != null -> ask = "${lk.why}\n\nCashbook entry ${lk.target.dayOfMonth}/${lk.target.monthValue}/${lk.target.year} ki date par hogi."
                else -> go(null)
            }
        }
    }
    ask?.let { q ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ask = null },
            confirmButton = { androidx.compose.material3.TextButton({ ask = null; go(lock) }) { Text("Haan", color = C.Ink) } },
            dismissButton = { androidx.compose.material3.TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Pakka?") }, text = { Text(q) }, containerColor = C.Card,
        )
    }
    AppSheet(onDismissRequest = onClose, containerColor = C.Card,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding()) {
            Text("Girvi #${loanNo(l)} • ${loanName(l, jamaCm)}", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Text("Kul baaki ${Fmt.rs(net.net)}  •  Byaaj ${Fmt.rs(net.interest)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            Seg(listOf("Byaaj / Jama", "Poora Chhudao", "Top-up"), if (topup) "Top-up" else if (close) "Poora Chhudao" else "Byaaj / Jama", {
                topup = it == "Top-up"; close = it == "Poora Chhudao"
                amt = if (topup) "" else (if (close) net.net else net.interest).toLong().toString()
            })
            if (topup) Text("Grahak ko aur paisa dena (iska byaaj alag lagega)", color = C.Orange, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(12.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("₹ ", color = C.GoldDeep, style = MaterialTheme.typography.headlineSmall)
                androidx.compose.foundation.text.BasicTextField(amt, { v -> amt = v.filter { it.isDigit() || it == '.' }.take(10) }, singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(color = C.Text),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(C.Gold), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Seg(listOf("Cash", "Bank / UPI"), if (cash) "Cash" else "Bank / UPI", { cash = it == "Cash" })
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(C.Ink).press { if (!busy) check() }, contentAlignment = Alignment.Center) {
                if (busy) androidx.compose.material3.CircularProgressIndicator(color = C.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                else Text(if (topup) "Top-up Save" else if (close) "Chhudao & Save" else "Jama Save", color = C.Gold, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}


/** Naya girvi (website ke Dashboard > Girvi naya jaisa). Photo baad me website ke Girvi page par. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NewGirviSheet(nav: Nav, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    var cust by remember { mutableStateOf<Doc?>(null) }
    var cq by remember { mutableStateOf("") }
    var newCust by remember { mutableStateOf(false) }
    if (newCust) NewCustomerSheet(true, { newCust = false }) { id, nm, mob ->
        cust = custs.docs.firstOrNull { it.str("_docId") == id } ?: linkedMapOf<String, Any?>("id" to id, "_docId" to id, "name" to nm, "mobile" to mob)
    }
    var amt by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var wt by remember { mutableStateOf("") }
    var purity by remember { mutableStateOf("22") }
    var rate by remember { mutableStateOf("2.0") }
    var months by remember { mutableStateOf("6") }
    var cash by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var lockAsk by remember { mutableStateOf<com.bharti.pro.data.Writer.Lock?>(null) }

    fun go(lk: com.bharti.pro.data.Writer.Lock?) {
        busy = true
        scope.launch {
            try {
                val c = cust!!
                val no = com.bharti.pro.data.Writer.girviNew(c.str("id"), c.str("name"), c.str("mobile"), amt.toDouble(), cash, desc.trim(),
                    wt.toDoubleOrNull() ?: 0.0, purity, rate.toDouble(), months.toIntOrNull() ?: 6, "", lk)
                android.widget.Toast.makeText(ctx, "✅ Loan #$no ban gaya (${c.str("name")})", android.widget.Toast.LENGTH_LONG).show()
                onClose()
            } catch (e: Exception) { err = Repo.friendly(e) } finally { busy = false }
        }
    }
    fun check() {
        err = when {
            cust == null -> "Customer chuniye (ya + Naya grahak)"
            (amt.toDoubleOrNull() ?: 0.0) <= 0 -> "Loan ki raqam daaliye"
            desc.isBlank() -> "Gehne ka naam daaliye"
            (rate.toDoubleOrNull() ?: -1.0) < 0 -> "Byaaj % daaliye"
            else -> null
        }
        if (err != null) return
        busy = true
        scope.launch { val lk = com.bharti.pro.data.Writer.checkLock(); busy = false; if (lk != null) lockAsk = lk else go(null) }
    }
    lockAsk?.let { lk ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { lockAsk = null },
            confirmButton = { androidx.compose.material3.TextButton({ lockAsk = null; go(lk) }) { Text("Haan, agle din par", color = C.Ink) } },
            dismissButton = { androidx.compose.material3.TextButton({ lockAsk = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") }, text = { Text(lk.why) }, containerColor = C.Card,
        )
    }
    AppSheet(onDismissRequest = onClose, containerColor = C.Card,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Text("Naya Girvi", color = C.Text, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            val c = cust
            if (c != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(c.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall); Text(c.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall) }
                    Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
                }
            } else {
                SearchBox(cq, { cq = it }, "Customer: naam ya mobile")
                val qq = cq.trim().lowercase(); val dg = qq.filter { it.isDigit() }
                if (qq.length >= 2) custs.docs.filter { it.str("name").lowercase().contains(qq) || (dg.length >= 3 && it.str("mobile").contains(dg)) }.take(5).forEach { r ->
                    Row(Modifier.fillMaxWidth().press { cust = r; cq = "" }.padding(vertical = 8.dp)) {
                        Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Text(r.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("+ Naya grahak", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { newCust = true }.padding(vertical = 8.dp))
            }
            Spacer(Modifier.height(10.dp))
            GField("Loan raqam (₹) *", amt, { amt = it.filter { ch -> ch.isDigit() || ch == '.' } }, true)
            GField("Gehna * (jaise: Mangalsutra)", desc, { desc = it }, false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { GField("Wazan (g)", wt, { wt = it.filter { ch -> ch.isDigit() || ch == '.' } }, true) }
                Box(Modifier.weight(1f)) {
                    Column { Text("Purity", color = C.Text2, style = MaterialTheme.typography.labelMedium); Spacer(Modifier.height(3.dp))
                        Seg(listOf("22", "18", "24"), purity, { purity = it }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { GField("Byaaj % (mahina)", rate, { rate = it.filter { ch -> ch.isDigit() || ch == '.' } }, true) }
                Box(Modifier.weight(1f)) { GField("Kitne mahine", months, { months = it.filter { ch -> ch.isDigit() } }, true) }
            }
            Seg(listOf("Cash", "Bank / UPI"), if (cash) "Cash" else "Bank / UPI", { cash = it == "Cash" })
            Text("Gahne ki photo girvi save hone ke baad usi girvi ko kholkar laga sakte hain.", color = C.Orange, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(C.Ink).press { if (!busy) check() }, contentAlignment = Alignment.Center) {
                if (busy) androidx.compose.material3.CircularProgressIndicator(color = C.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                else Text("Girvi Save", color = C.Gold, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun GField(label: String, v: String, on: (String) -> Unit, numeric: Boolean) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
            androidx.compose.foundation.text.BasicTextField(v, on, singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = C.Text),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (numeric) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(C.Gold), modifier = Modifier.fillMaxWidth())
        }
    }
}
