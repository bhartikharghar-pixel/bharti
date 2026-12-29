package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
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
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.VolunteerActivism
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
import kotlinx.coroutines.launch
import com.bharti.pro.ui.components.press
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Avatar
import com.bharti.pro.ui.components.Empty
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
import java.time.LocalDate

// ============================ BC SCHEME (11+1) ============================
@Composable
fun SchemesScreen(nav: Nav) {
    val sc by remember { Repo.live("schemes") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Chalu") }
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(sc.docs, tab, q) {
        val t = q.trim().lowercase()
        sc.docs.filter {
            val st = it.str("status")
            (when (tab) { "Chalu" -> st == "active"; "Matured" -> st == "completed"; else -> st == "redeemed" }) &&
                (t.isEmpty() || it.str("custName").lowercase().contains(t) || it.str("schemeNo").contains(t))
        }.sortedByDescending { Fmt.parse(it["startDate"])?.toString() ?: "" }
    }
    val active = sc.docs.filter { it.str("status") == "active" }
    var kist by remember { mutableStateOf<Doc?>(null) }
    kist?.let { s -> KistSheet(s) { kist = null } }
    var manage by remember { mutableStateOf<Doc?>(null) }; var newBc by remember { mutableStateOf(false) }
    manage?.let { s -> SchemeManageSheet(s, onKist = { kist = s; manage = null }, onClose = { manage = null }) }
    if (newBc) NewSchemeSheet { newBc = false }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("BC Schemes (11+1)", "${active.size} chalu", onBack = nav::back) { HeaderBtn(label = "+ Nayi") { newBc = true } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "CHALU", "${active.size}", C.Text)
                    Stat(Modifier.weight(1f), "HAR MAHINE", Fmt.short(active.sumOf { it.num("amount") }), C.GoldDeep)
                    Stat(Modifier.weight(1f), "JAMA HUA", Fmt.short(active.sumOf { it.num("amount") * paidOf(it) }), C.Green)
                }
                Seg(listOf("Chalu", "Matured", "Band"), tab, { tab = it })
                SearchBox(q, { q = it }, "Grahak ya BC number")
            }
            Spacer(Modifier.height(6.dp))
            if (!sc.loading && (sc.fromCache || sc.error != null)) OfflineBanner(sc.fromCache, sc.error)
            if (sc.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.VolunteerActivism, "Is tab me koi scheme nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { s -> SchemeCard(s) { manage = s } }
                if (tab == "Chalu") item { Text("Scheme par dabaiye = kist jama, undo, redeem, paisa wapas", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
            }
        }
    }
}

@Composable
private fun SchemeCard(s: Doc, onClick: (() -> Unit)? = null) {
    val paidReq = s.num("paidMonthsRequired").toInt().let { if (it <= 0) 11 else it }
    val bonusReq = s.num("bonusMonthsRequired").toInt().let { if (it <= 0) 1 else it }
    val total = paidReq + bonusReq
    val ledger = s.list("ledger")
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(rememberNames().cust(s.str("customerId")).ifBlank { s.str("custName") }.ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("BC-${s.str("schemeNo").ifBlank { s.str("id").takeLast(4) }} • ${Fmt.rs(s.num("amount"))}/mahina • Shuru ${Fmt.date(s["startDate"])}", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            when (s.str("status")) {
                "active" -> Pill("${paidOf(s)}/$total Paid", C.Amber)
                "completed" -> Pill("Matured - Ready", C.Purple)
                else -> Pill("Band", C.Green)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 1..total) {
                val bonus = i > paidReq
                val st = ledger.getOrNull(i - 1)?.str("status") ?: ""
                val paid = st == "paid" || st == "bonus_applied"
                Box(
                    Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (paid) (if (bonus) C.Purple else C.Green) else C.Field),
                    contentAlignment = Alignment.Center,
                ) { Text(if (bonus) "B" else "$i", color = if (paid) Color.White else C.Text3, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Text("Maturity: ${Fmt.rs(s.num("amount") * total)}", color = C.GoldDeep, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

// ============================ STAFF ============================
@Composable
fun StaffScreen(nav: Nav) {
    val emps by remember { Repo.live("employees") }.collectAsStateWithLifecycle()
    val sal by remember { Repo.live("salary_payments") }.collectAsStateWithLifecycle()
    var pay by remember { mutableStateOf<Doc?>(null) }
    pay?.let { e -> MoneySheet(false, nav, preCust = e, forStaff = true) { pay = null } }
    var act by remember { mutableStateOf<Doc?>(null) }; var form by remember { mutableStateOf<Pair<Doc?, Boolean>?>(null) }
    var khataE by remember { mutableStateOf<Doc?>(null) }
    khataE?.let { e -> StaffKhataSheet(e) { khataE = null } }
    act?.let { e -> StaffActionsSheet(e, onPay = { pay = e; act = null }, onEdit = { form = e to true; act = null }, onClose = { act = null }, onKhata = { khataE = e; act = null }) }
    form?.let { (e, _) -> StaffFormSheet(e) { form = null } }
    val today = LocalDate.now()
    val paidThisMonth = remember(sal.docs) {
        val m = HashMap<String, Double>()
        sal.docs.forEach { p ->
            val d = Fmt.day(p["date"]) ?: return@forEach
            if (d.year == today.year && d.month == today.month) { val k = p.str("employeeId"); m[k] = (m[k] ?: 0.0) + p.num("amount") }
        }
        m
    }
    val list = emps.docs.filter { it["active"] != false && it.str("status") != "left" }.sortedBy { it.str("name").lowercase() }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Employees", "${list.size} staff • is mahine ka hisaab", onBack = nav::back) { HeaderBtn(label = "+ Naya") { form = null to true } }
            if (!emps.loading && (emps.fromCache || emps.error != null)) OfflineBanner(emps.fromCache, emps.error)
            if (emps.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.Badge, "Koi staff nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { e ->
                    val salary = e.num("salary"); val paid = (paidThisMonth[e.str("id")] ?: 0.0) + (paidThisMonth[e.str("name")] ?: 0.0)
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp), onClick = { act = e }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(e.str("name"))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("Salary ${Fmt.rs(salary)}" + if (e.str("phone").isNotBlank()) " • ${e.str("phone")}" else "", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Diya ${Fmt.rs(paid)}", color = C.Green, style = MaterialTheme.typography.titleSmall)
                                if (salary > 0) Text(if (salary - paid > 0.5) "Baaki ${Fmt.rs(salary - paid)}" else "Poora", color = if (salary - paid > 0.5) C.Red else C.Green, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                item { Text("Kisi staff par dabaiye = salary / advance, chhutti, details", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
            }
        }
    }
}

// ============================ DUES & DEPOSIT ============================
@Composable
fun DuesScreen(nav: Nav) {
    val dep by remember { Repo.live("deposits") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Udhari Diya") }
    val udh = remember(dep.docs) { dep.docs.filter { it.str("type") == "DUE_CORRECTION" && it.str("source") == "udhari_given" && it.num("amount") > 0.5 } }
    val adv = remember(dep.docs) {
        // Advance: IN - OUT har grahak ka
        val m = LinkedHashMap<String, Pair<String, Double>>()
        dep.docs.filter { it.str("type") == "IN" || it.str("type") == "OUT" }.forEach { d ->
            val k = d.str("customerId"); val cur = m[k]?.second ?: 0.0
            m[k] = d.str("custName").ifBlank { m[k]?.first ?: "" } to cur + if (d.str("type") == "IN") d.num("amount") else -d.num("amount")
        }
        m.filter { it.value.second > 0.5 }.map { Triple(it.key, it.value.first, it.value.second) }.sortedByDescending { it.third }
    }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Dues & Deposit", null, onBack = nav::back) { HeaderBtn(label = "Poora khata") { nav.go("custkhata") } }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "UDHARI DIYA (LENA)", Fmt.rs(udh.sumOf { it.num("amount") }), C.Red)
                    Stat(Modifier.weight(1f), "ADVANCE (DENA)", Fmt.rs(adv.sumOf { it.third }), C.Green)
                }
                Seg(listOf("Udhari Diya", "Advance"), tab, { tab = it })
            }
            if (dep.loading) { ShimmerList(); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                if (tab == "Udhari Diya") {
                    if (udh.isEmpty()) item { Empty(Icons.Rounded.CurrencyRupee, "Koi udhari baaki nahi") }
                    items(udh.sortedBy { Fmt.parse(it["date"])?.toString() ?: "" }, key = { it.str("_docId") }) { d ->
                        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(rememberNames().of(d).ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall) // v95
                                    Text("${Fmt.date(d["date"])} • Diya ${Fmt.rs(d.num("origAmount"))}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(Fmt.rs(d.num("amount")), color = C.Red, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                } else {
                    if (adv.isEmpty()) item { Empty(Icons.Rounded.CurrencyRupee, "Koi advance nahi") }
                    items(adv, key = { it.first }) { (cid, name, amt) ->
                        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(rememberNames().cust(cid).ifBlank { name }.ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)) // v95
                                Text(Fmt.rs(amt), color = C.Green, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
                item { Text("Advance ka hisaab IN − OUT se. Barabar milan / payment / refund ke liye 'Poora khata' dabao.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
            }
        }
    }
}


// ============================ JANGAD (Approval) ============================
@Composable
fun JangadScreen(nav: Nav) {
    val jg by remember { Repo.live("jangads") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Bahar") }
    var q by rememberSaveable { mutableStateOf("") }
    var openId by remember { mutableStateOf<String?>(null) }
    val list = remember(jg.docs, tab, q) {
        val t = q.trim().lowercase()
        jg.docs.filter { val st = it.str("status"); if (tab == "Bahar") st != "closed" else st == "closed" }
            .filter { j -> t.isEmpty() || j.str("party").lowercase().contains(t) || j.str("no").lowercase().contains(t) || j.list("items").any { it.str("barcode").lowercase().contains(t) || it.str("name").lowercase().contains(t) } }
            .sortedWith(compareByDescending<Doc> { it.str("date") }.thenByDescending { it.str("id") })
    }
    val openJ = jg.docs.filter { it.str("status") != "closed" }
    var newJ by remember { mutableStateOf(false) }
    if (newJ) NewJangadSheet(jg.docs) { newJ = false }
    openId?.let { id -> jg.docs.firstOrNull { it.str("_docId") == id }?.let { JangadSheet(it, nav) { openId = null } } ?: run { openId = null } }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Jangad (Approval)", "${openJ.size} khule", onBack = nav::back) { if (!Repo.isSalesman) HeaderBtn(label = "+ Naya") { newJ = true } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "HUMARA BAHAR", com.bharti.pro.data.JangadWriter.wtTxt(openJ.filter { it.str("dir") == "diya" }.flatMap { j -> j.list("items").filter { it.str("status") == "out" } }), Color(0xFF6A1B9A))
                    Stat(Modifier.weight(1f), "UNKA HUMARE PAAS", com.bharti.pro.data.JangadWriter.wtTxt(openJ.filter { it.str("dir") == "liya" }.flatMap { j -> j.list("items").filter { it.str("status") == "out" } }), C.Blue)
                }
                Seg(listOf("Bahar", "Band"), tab, { tab = it })
                SearchBox(q, { q = it }, "Party, jangad no, barcode")
            }
            Spacer(Modifier.height(6.dp))
            if (jg.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.AssignmentTurnedIn, if (tab == "Bahar") "Koi khula jangad nahi" else "Koi band jangad nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { j ->
                    val items = j.list("items"); val out = items.filter { it.str("status") == "out" }
                    val isL = j.str("dir") == "liya"
                    val days = try { java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(j.str("date")), LocalDate.now()).coerceAtLeast(0) } catch (_: Exception) { 0L }
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = { openId = j.str("_docId") }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text((if (isL) "← LIYA " else "DIYA → ") + j.str("no"), color = if (isL) C.Blue else Color(0xFF6A1B9A), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(j.str("party").ifBlank { rememberNames().of(j) }.ifBlank { "Party" }, color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("${Fmt.date(j["date"])} • " + (if (j.str("status") == "closed") "Band ${Fmt.date(j["closedDate"])}" else "$days din se") + " • ${items.size} item", color = if (j.str("status") != "closed" && days >= 7) C.Red else C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(com.bharti.pro.data.JangadWriter.wtTxt(if (j.str("status") == "closed") items else out), color = C.GoldDeep, style = MaterialTheme.typography.labelLarge)
                                Pill(if (j.str("status") == "closed") "Band" else "${out.size} ${if (isL) "paas" else "bahar"}", if (j.str("status") == "closed") C.Green else C.Amber)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun JangadSheet(j: Doc, nav: Nav, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val isL = j.str("dir") == "liya"
    val canEdit = !Repo.isSalesman
    var ask by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var sellK by remember { mutableStateOf<Int?>(null) }
    sellK?.let { kk -> JangadSellSheet(j, kk) { sellK = null } }
    var busy by remember { mutableStateOf(false) }
    ask?.let { (k, how) ->
        val it0 = j.list("items")[k]
        val minD = try { LocalDate.parse(j.str("date")) } catch (_: Exception) { LocalDate.now().minusYears(5) }
        var d by remember { mutableStateOf(LocalDate.now().let { if (it < minD) minD else it }) }
        val label = if (how == "returned") (if (isL) "Wapas diya" else "Wapas aaya") else (if (isL) "Humne rakh liya" else "Unhone rakh liya")
        androidx.compose.material3.AlertDialog(onDismissRequest = { if (!busy) ask = null },
            confirmButton = { androidx.compose.material3.TextButton({
                busy = true
                scope.launch {
                    try {
                        com.bharti.pro.data.JangadWriter.closeItem(j.str("_docId"), k, how, d.toString())
                        ask = null
                        android.widget.Toast.makeText(ctx, if (how == "kept") "Ab Purchases me \"${it0.str("name")}\" (${com.bharti.pro.data.JangadWriter.f3(it0.num("wt"))} g) ki khareedi ki entry kar dein." else "$label ✓", android.widget.Toast.LENGTH_LONG).show()
                    } catch (e: Exception) { android.widget.Toast.makeText(ctx, if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() } finally { busy = false }
                }
            }, enabled = !busy) { Text(if (busy) "..." else label, color = C.Ink) } },
            dismissButton = { androidx.compose.material3.TextButton({ ask = null }, enabled = !busy) { Text("Nahi", color = C.Text2) } },
            title = { Text(label) },
            text = { Column { Text("${it0.str("name")} ${it0.str("barcode")} (${com.bharti.pro.data.JangadWriter.f3(it0.num("wt"))} g)", color = C.Text2); Spacer(Modifier.height(10.dp)); DateBtn("Tareekh", d, { x -> d = if (x < minD) minD else x }) } },
            containerColor = C.Card)
    }
    AppSheet(onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Text((if (isL) "← LIYA " else "DIYA → ") + j.str("no") + "  " + j.str("party"), color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${Fmt.date(j["date"])}${if (j.str("mobile").isNotBlank()) " • " + j.str("mobile") else ""} • Kul ${com.bharti.pro.data.JangadWriter.wtTxt(j.list("items"))}${if (j.str("note").isNotBlank()) " • " + j.str("note") else ""}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            j.list("items").forEachIndexed { k, i ->
                val st = i.str("status")
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(i.str("name") + (if (i.num("pcs") > 1) " (${i.num("pcs").toInt()} pcs)" else ""), color = C.Text, style = MaterialTheme.typography.titleSmall)
                            Text(listOf(i.str("barcode"), i.str("purity"), if (com.bharti.pro.data.JangadWriter.isSilv(i)) "Chaandi" else "", if (i.str("huid").isNotBlank()) "HUID " + i.str("huid") else "").filter { it.isNotBlank() }.joinToString(" • "), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("${com.bharti.pro.data.JangadWriter.f3(i.num("wt"))} g", color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
                    }
                    when (st) {
                        "out" -> if (canEdit) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (isL) "Wapas diya" else "Wapas aaya", color = C.Green, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Field).press { ask = k to "returned" }.padding(horizontal = 12.dp, vertical = 7.dp))
                            Text(if (isL) "Humne rakh liya" else "Unhone rakh liya", color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Field).press { if (isL) ask = k to "kept" else sellK = k }.padding(horizontal = 12.dp, vertical = 7.dp))
                        } else Pill(if (isL) "Humare paas" else "Bahar", C.Amber)
                        "returned" -> Pill("Wapas ${Fmt.date(i["closedDate"])}", C.Green)
                        else -> Pill((if (isL) "Humne rakh liya " else "Unhone rakh liya ") + Fmt.date(i["closedDate"]), C.Blue)
                    }
                }
            }
            if (canEdit) JangadPrintRow(j)
        }
    }
}

// ============================ PURCHASE ============================
@Composable
fun PurchasesScreen(nav: Nav) {
    val pu by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Is mahine") }
    val names = remember(ms.docs) { ms.docs.associate { it.str("id") to it.str("name") } }
    val today = LocalDate.now()
    var openP by remember { mutableStateOf<String?>(null) }
    openP?.let { id -> pu.docs.firstOrNull { it.str("_docId") == id }?.let { PurchaseSheet(it, names[it.str("merchantId")]?.ifBlank { null } ?: it.str("merchantName").ifBlank { it.str("partyName") }.ifBlank { "Vyapari" }, nav) { openP = null } } ?: run { openP = null } }
    val list = remember(pu.docs, tab) {
        pu.docs.filter { val d = Fmt.day(it["date"]); tab == "Sab" || (d != null && d.year == today.year && d.month == today.month) }
            .sortedByDescending { Fmt.parse(it["date"])?.toString() ?: "" }
    }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Purchase", "Vyapari se khareeda maal", onBack = nav::back) { if (!Repo.isSalesman) HeaderBtn(label = "+ Nayi Purchase") { nav.go("newpurchase") } }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "KUL RAQAM", Fmt.short(list.sumOf { it.num("totalAmount") }), C.Text)
                    Stat(Modifier.weight(1f), "FINE", String.format(java.util.Locale.US, "%.3f g", list.sumOf { it.num("totalFineWeight") }), C.GoldDeep)
                    Stat(Modifier.weight(1f), "PIECES", "${list.sumOf { it.num("totalPieces") }.toLong()}", C.Text2)
                }
                Seg(listOf("Is mahine", "Sab"), tab, { tab = it })
            }
            if (pu.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.CurrencyRupee, "Koi purchase nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(com.bharti.pro.data.ParchiGroup.groups(list), key = { it.first().str("_docId") }) { grp -> // v113: ek parchi ek line
                    if (grp.size > 1) { ParchiRow(grp, names) { openP = it }; return@items }
                    val p = grp.first()
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = { openP = p.str("_docId") }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(names[p.str("merchantId")]?.ifBlank { null } ?: p.str("merchantName").ifBlank { p.str("partyName") }.ifBlank { "Vyapari" }, color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("#${p.str("purchaseNo")} • ${Fmt.date(p["date"])} • ${p.str("metal")} • ${p.num("totalPieces").toLong()} pcs", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Fmt.rs(p.num("totalAmount")), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                if (p.num("totalFineWeight") > 0) Text(String.format(java.util.Locale.US, "Fine %.3f g", p.num("totalFineWeight")), color = C.GoldDeep, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PurchaseSheet(p: Doc, mName: String, nav: Nav, onClose: () -> Unit) {
    var purTags by remember { mutableStateOf<List<String>?>(null) }
    purTags?.let { TagPrintSheet(it, nav) { purTags = null } }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    var ask by remember { mutableStateOf(false) }
    var delWarn by remember { mutableStateOf<String?>(null) } // v125: maal bik chuka ho to chetawani
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    if (ask) androidx.compose.material3.AlertDialog(onDismissRequest = { ask = false },
        confirmButton = { androidx.compose.material3.TextButton({
            ask = false; busy = true
            scope.launch {
                try { com.bharti.pro.data.PurchaseWriter.delete(p, rates); android.widget.Toast.makeText(ctx, "Purchase hata di, stock aur khaata ulta ho gaya", android.widget.Toast.LENGTH_LONG).show(); onClose() }
                catch (e: Exception) { err = "Delete nahi hua: " + Repo.friendly(e) } finally { busy = false }
            }
        }) { Text(if (delWarn != null) "Phir bhi delete karo" else "Haan, hatao", color = C.Red) } },
        dismissButton = { androidx.compose.material3.TextButton({ ask = false }) { Text(if (delWarn != null) "Ruko" else "Nahi", color = C.Text2) } },
        title = { Text("Purchase hatayein?") }, text = { Text((delWarn?.let { it + "\n\n" } ?: "") + "Is purchase ka stock, cashbook entry aur vyapari ka khaata ulta ho jayega. Ye wapas nahi hoga.") }, containerColor = C.Card)
    AppSheet(onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Text("PUR-${p.str("purchaseNo").ifEmpty { p.str("id") }} • $mName", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${Fmt.date(p["date"])} • ${p.str("type")} • ${p.str("metal")} • ${p.str("category")} ${p.str("purity")}" + if (p.str("billNo").isNotBlank()) " • Bill ${p.str("billNo")}" else "", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            val f3 = { v: Double -> String.format(java.util.Locale.US, "%.3f g", v) }
            listOf("Gross" to f3(p.num("totalWeight")), "Net" to f3(p.num("totalNetWeight")), "Fine" to f3(p.num("totalFineWeight")),
                "Kul" to Fmt.rs(p.num("totalAmount")), "Diya" to Fmt.rs(p.num("paidAmount")), "Baaki" to Fmt.rs(p.num("dueAmount"))).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) { Text(k, color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f)); Text(v, color = C.Text, style = MaterialTheme.typography.bodyMedium) }
            }
            Spacer(Modifier.height(8.dp))
            p.list("itemDetails").forEach { i ->
                val st = inv.docs.firstOrNull { it.str("id") == i.str("id") }?.str("status") ?: "—"
                Text("${i.str("barcode")} • ${i.str("name")} • ${f3(i.num("netWt"))} • $st", color = if (st == "stock") C.Text else C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            if (!Repo.isSalesman) {
                Spacer(Modifier.height(12.dp))
                FButton("Purchase hatao (stock + khaata ulta)", brush = androidx.compose.ui.graphics.SolidColor(C.Red), textColor = Color.White, busy = busy) {
                    err = null; busy = true
                    scope.launch {
                        val why = try { com.bharti.pro.data.PurchaseWriter.deleteBlock(p, inv.docs) } catch (e: Exception) { "Jaanch nahi ho payi: " + Repo.friendly(e) }
                        busy = false
                        if (why != null) err = why else { delWarn = com.bharti.pro.data.PurchaseWriter.deleteWarn(p, inv.docs); ask = true } // v125
                    }
                }
                Text("✏️ Purchase badlo", color = C.Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).press {
                        err = null
                        scope.launch {
                            val why = try { com.bharti.pro.data.PurchaseWriter.deleteBlock(p, inv.docs) } catch (e: Exception) { "Jaanch nahi ho payi: " + Repo.friendly(e) }
                            if (why != null) err = why.replace("Delete nahi ho sakta", "Edit nahi ho sakta").replace("hatane se", "badalne se") else { onClose(); nav.go("editpurchase/${p.str("_docId")}") }
                        }
                    }.padding(12.dp))
                PurchasePhotoBox(p)
                Text("🖨 Tag print", color = C.Blue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 10.dp).press { purTags = p.list("itemDetails").map { it.str("barcode") }.filter { it.isNotBlank() } })
            }
        }
    }
}

/** Kitni kist bhari (ledger se: paid + bonus) */
private fun paidOf(s: Doc): Int = s.list("ledger").count { it.str("status") == "paid" || it.str("status") == "bonus_applied" }.let { if (it == 0) s.num("paidMonths").toInt() else it }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun KistSheet(s: Doc, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val base = s.num("amount")
    var amt by remember { mutableStateOf(if (base % 1.0 == 0.0) base.toLong().toString() else base.toString()) }
    var mode by remember { mutableStateOf("Cash") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<String, com.bharti.pro.data.Writer.Lock?>?>(null) }
    val a = amt.toDoubleOrNull() ?: 0.0
    val months = if (base > 0) Math.floor(a / base).toInt() else 0
    val pending = s.list("ledger").count { it.str("status") == "pending" }
    fun doSave(l: com.bharti.pro.data.Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try {
                val r = com.bharti.pro.data.SchemeWriter.payKist(s.str("_docId"), a, mode, l)
                android.widget.Toast.makeText(ctx, "${r.months} kist jama ho gayi ($mode)" + if (r.matured) " 🎉 Bonus mila, scheme Matured" else "", android.widget.Toast.LENGTH_LONG).show()
                onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { (t, l) ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { androidx.compose.material3.TextButton({ ask = null; doSave(l) }) { Text("Haan, jama karo", color = C.Ink) } },
            dismissButton = { androidx.compose.material3.TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Kist jama karein?") }, text = { Text(t) }, containerColor = C.Card)
    }
    AppSheet(onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text("Kist jama • BC-${s.str("schemeNo").ifBlank { s.str("id").takeLast(4) }}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${rememberNames().cust(s.str("customerId")).ifBlank { s.str("custName") }} • ${Fmt.rs(base)}/mahina • $pending kist baaki", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            FField(amt, { amt = it }, "Raqam", number = true, prefix = "₹")
            Text(if (months > 0 && pending > 0) { val mm = months.coerceAtMost(pending); val b = a - mm * base; "$mm kist jama hogi = ${Fmt.rs(mm * base)}" + if (b > 0.005) " + ${Fmt.rs(b)} khaate me" else "" } else "Kam se kam ${Fmt.rs(base)} (1 kist)", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            FChips(listOf("Cash", "UPI", "Bank"), mode) { mode = it }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Kist jama karo", busy = busy) {
                err = null
                if (a < base) { err = "Kam se kam ${Fmt.rs(base)} (1 kist) daaliye"; return@FButton }
                if (pending == 0) { err = "Koi kist baaki nahi hai!"; return@FButton }
                busy = true
                scope.launch {
                    val l = try { com.bharti.pro.data.Writer.checkLock() } catch (_: Exception) { null }
                    busy = false
                    val mm = months.coerceAtMost(pending); val bacha = Math.round((a - mm * base) * 100) / 100.0 // v182
                    val t = "$mm kist = ${Fmt.rs(mm * base)} ($mode)" + (if (bacha > 0) "\n+ ${Fmt.rs(bacha)} bacha, grahak ke khaate me jama hoga.\n\nRakam galat hai to Nahi dabao." else "") +
                        (l?.let { "\n\n${it.why}\nCashbook entry agle khule din par." } ?: "")
                    ask = t to l
                }
            }
        }
    }
}
