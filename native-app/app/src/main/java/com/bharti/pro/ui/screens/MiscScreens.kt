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
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("BC Schemes (11+1)", "${active.size} chalu", onBack = nav::back) { HeaderBtn(label = "+ Nayi / Kist") { nav.web("schemes.html") } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "CHALU", "${active.size}", C.Text)
                    Stat(Modifier.weight(1f), "HAR MAHINE", Fmt.short(active.sumOf { it.num("amount") }), C.GoldDeep)
                    Stat(Modifier.weight(1f), "JAMA HUA", Fmt.short(active.sumOf { it.num("amount") * it.num("paidMonths") }), C.Green)
                }
                Seg(listOf("Chalu", "Matured", "Band"), tab, { tab = it })
                SearchBox(q, { q = it }, "Grahak ya BC number")
            }
            Spacer(Modifier.height(6.dp))
            if (!sc.loading && (sc.fromCache || sc.error != null)) OfflineBanner(sc.fromCache, sc.error)
            if (sc.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.VolunteerActivism, "Is tab me koi scheme nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { s -> SchemeCard(s) }
            }
        }
    }
}

@Composable
private fun SchemeCard(s: Doc) {
    val paidReq = s.num("paidMonthsRequired").toInt().let { if (it <= 0) 11 else it }
    val bonusReq = s.num("bonusMonthsRequired").toInt().let { if (it <= 0) 1 else it }
    val total = paidReq + bonusReq
    val ledger = s.list("ledger")
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.str("custName").ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("BC-${s.str("schemeNo").ifBlank { s.str("id").takeLast(4) }} • ${Fmt.rs(s.num("amount"))}/mahina • Shuru ${Fmt.date(s["startDate"])}", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            when (s.str("status")) {
                "active" -> Pill("${s.num("paidMonths").toInt()}/$total Paid", C.Amber)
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
            TopBar("Employees", "${list.size} staff • is mahine ka hisaab", onBack = nav::back) { HeaderBtn(label = "Chhutti / Naya") { nav.web("esalary.html") } }
            if (!emps.loading && (emps.fromCache || emps.error != null)) OfflineBanner(emps.fromCache, emps.error)
            if (emps.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.Badge, "Koi staff nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { e ->
                    val salary = e.num("salary"); val paid = (paidThisMonth[e.str("id")] ?: 0.0) + (paidThisMonth[e.str("name")] ?: 0.0)
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp), onClick = { pay = e }) {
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
                item { Text("Kisi staff par dabaiye = salary / advance do", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
            }
        }
    }
}

// ============================ KAAM & YAAD ============================
@Composable
fun KaamScreen(nav: Nav) {
    val kaam by remember { Repo.live("kaam") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Baaki") }
    val today = LocalDate.now()
    val list = remember(kaam.docs, tab) {
        kaam.docs.filter { (it.str("status") == "Done") == (tab == "Ho gaya") }
            .sortedWith(compareBy<Doc> { Fmt.day(it["dueDate"]) ?: LocalDate.MAX })
    }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Kaam & Yaad", "${kaam.docs.count { it.str("status") != "Done" }} baaki", onBack = nav::back) { HeaderBtn(label = "+ Naya / Done") { nav.web("kaam.html") } }
            Seg(listOf("Baaki", "Ho gaya"), tab, { tab = it }, Modifier.padding(12.dp))
            if (kaam.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.AssignmentTurnedIn, "Koi kaam nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { k ->
                    val due = Fmt.day(k["dueDate"]); val late = tab == "Baaki" && due != null && due < today
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(k.str("title"), color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (k.str("party").isNotBlank()) Text(k.str("party"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            if (due != null) Text(when { due == today -> "Aaj"; due == today.plusDays(1) -> "Kal"; else -> Fmt.dateNoYear(k["dueDate"]) },
                                color = if (late) C.Red else C.Text2, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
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
            TopBar("Dues & Deposit", null, onBack = nav::back) { HeaderBtn(label = "Poora page") { nav.web("deposits.html") } }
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
                                    Text(d.str("custName").ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall)
                                    Text("${Fmt.date(d["date"])} • Diya ${Fmt.rs(d.num("origAmount"))}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(Fmt.rs(d.num("amount")), color = C.Red, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                } else {
                    if (adv.isEmpty()) item { Empty(Icons.Rounded.CurrencyRupee, "Koi advance nahi") }
                    items(adv, key = { it.first }) { (_, name, amt) ->
                        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(name.ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Text(Fmt.rs(amt), color = C.Green, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
                item { Text("Advance ka hisaab IN − OUT se. Barabar milan ke liye 'Poora page' dekhein.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
            }
        }
    }
}


// ============================ JANGAD (Approval) ============================
@Composable
fun JangadScreen(nav: Nav) {
    val jg by remember { Repo.live("jangads") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Bahar") }
    val list = remember(jg.docs, tab) {
        jg.docs.filter { val st = it.str("status"); if (tab == "Bahar") st != "closed" else st == "closed" }
            .sortedByDescending { Fmt.parse(it["date"])?.toString() ?: "" }
    }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Jangad (Approval)", "${jg.docs.count { it.str("status") != "closed" }} bahar", onBack = nav::back) { HeaderBtn(label = "+ Naya / Wapas") { nav.web("jangad.html") } }
            Seg(listOf("Bahar", "Band"), tab, { tab = it }, Modifier.padding(12.dp))
            if (jg.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.AssignmentTurnedIn, "Koi jangad nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { j ->
                    val items = j.list("items"); val out = items.filter { it.str("status").ifBlank { "out" } == "out" }
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(j.str("party").ifBlank { "Party" }, color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("Jangad #${j.str("no")} • ${Fmt.date(j["date"])} • ${items.size} item", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(String.format(java.util.Locale.US, "%.3f g", out.sumOf { it.num("wt") }), color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
                                Pill(if (j.str("status") == "closed") "Band" else "${out.size} bahar", if (j.str("status") == "closed") C.Green else C.Amber)
                            }
                        }
                    }
                }
            }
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
    val list = remember(pu.docs, tab) {
        pu.docs.filter { val d = Fmt.day(it["date"]); tab == "Sab" || (d != null && d.year == today.year && d.month == today.month) }
            .sortedByDescending { Fmt.parse(it["date"])?.toString() ?: "" }
    }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Purchase", "Vyapari se khareeda maal", onBack = nav::back) { HeaderBtn(label = "+ Nayi Purchase") { nav.web("purchases.html") } }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "KUL RAQAM", Fmt.short(list.sumOf { it.num("totalAmount") }), C.Text)
                    Stat(Modifier.weight(1f), "FINE", String.format(java.util.Locale.US, "%.3f g", list.sumOf { it.num("totalFine") }), C.GoldDeep)
                    Stat(Modifier.weight(1f), "PIECES", "${list.sumOf { it.num("totalPieces") }.toLong()}", C.Text2)
                }
                Seg(listOf("Is mahine", "Sab"), tab, { tab = it })
            }
            if (pu.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.CurrencyRupee, "Koi purchase nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { p ->
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(names[p.str("merchantId")]?.ifBlank { null } ?: "Vyapari", color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("#${p.str("purchaseNo")} • ${Fmt.date(p["date"])} • ${p.str("metal")} • ${p.num("totalPieces").toLong()} pcs", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Fmt.rs(p.num("totalAmount")), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                if (p.num("totalFine") > 0) Text(String.format(java.util.Locale.US, "Fine %.3f g", p.num("totalFine")), color = C.GoldDeep, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
