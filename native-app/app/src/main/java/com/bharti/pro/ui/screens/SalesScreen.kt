package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.OpenInNew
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import java.time.LocalDate

fun invNo(s: Doc): String = s.str("invoiceNo").ifBlank { "INV-" + s.str("id").takeLast(5) }

@Composable
fun SalesScreen(nav: Nav, bottomPad: PaddingValues) {
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var f by rememberSaveable { mutableStateOf("Aaj") }
    val names = remember(cust.docs) { cust.docs.associate { it.str("id") to it.str("name") } }
    val sorted = remember(sales.docs) { sales.docs.map { it to (Fmt.parse(it["date"])) }.sortedByDescending { it.second?.toString() ?: "" } }
    val today = LocalDate.now()
    val shown = remember(sorted, q, f, names) {
        val qq = q.trim().lowercase()
        sorted.filter { (s, at) ->
            val d = at?.toLocalDate()
            val okF = when (f) {
                "Aaj" -> d == today
                "Is hafte" -> d != null && !d.isBefore(today.minusDays(6))
                "Is mahine" -> d != null && d.year == today.year && d.month == today.month
                "Udhari" -> s["status"] != "cancelled" && s.num("pendingAmount") > 0.5
                else -> true
            }
            okF && (qq.isEmpty() || invNo(s).lowercase().contains(qq) || (names[s.str("customerId")] ?: "").lowercase().contains(qq))
        }.map { it.first }
    }
    val live = shown.filter { it["status"] != "cancelled" }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Bill / Bikri", "${shown.size} bill  •  ${Fmt.rs(live.sumOf { it.num("grandTotal") })}") {
                RoundBtn(Icons.Rounded.Add) { nav.web("sales.html", "Naya Bill") }
            }
            SearchBox(q, { q = it }, "Bill number ya grahak", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            FilterChips(listOf("Aaj", "Is hafte", "Is mahine", "Udhari", "Sab"), f, { f = it })
            Spacer(Modifier.height(6.dp))
            OfflineBanner(!sales.loading && sales.fromCache, sales.error)
            if (sales.loading) { ShimmerList(); return@Column }
            if (shown.isEmpty()) { Empty(Icons.AutoMirrored.Rounded.ReceiptLong, "Koi bill nahi", "Doosra filter chuniye"); return@Column }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPad.calculateBottomPadding() + 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown, key = { it.str("_docId") }) { s ->
                    SaleCard(s, names[s.str("customerId")], Modifier.animateItem()) { nav.go("sale/${s.str("_docId")}") }
                }
            }
        }
    }
}

@Composable
fun SaleCard(s: Doc, custName: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cancelled = s["status"] == "cancelled"
    val due = s.num("pendingAmount")
    Glass(modifier.fillMaxWidth().padding(horizontal = if (custName == null) 16.dp else 0.dp, vertical = if (custName == null) 4.dp else 0.dp),
        padding = PaddingValues(14.dp), radius = 18.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(custName?.ifBlank { null } ?: invNo(s), color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(if (custName != null) invNo(s) else null, Fmt.date(s["date"]), "${s.list("items").count { it["isOldGold"] != true }} item")
                    .filterNotNull().joinToString("  •  "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.rs(s.num("grandTotal")), color = if (cancelled) C.Text3 else C.Gold, style = MaterialTheme.typography.titleMedium)
                when {
                    cancelled -> Pill("Cancel", C.Text3)
                    due > 0.5 -> Pill("Baaki ${Fmt.short(due)}", C.Red)
                    else -> Pill("Paid", C.Green)
                }
            }
        }
    }
}

@Composable
fun SaleDetailScreen(nav: Nav, docId: String) {
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val s = sales.docs.firstOrNull { it.str("_docId") == docId }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(s?.let { invNo(it) } ?: "Bill", s?.let { Fmt.date(it["date"]) + "  " + Fmt.time(it["date"]) }, onBack = nav::back) {
                if (s != null) RoundBtn(Icons.Rounded.OpenInNew) { nav.web("sales.html", "Bill (website)") }
            }
            if (s == null) { if (sales.loading) ShimmerList() else Empty(Icons.AutoMirrored.Rounded.ReceiptLong, "Bill nahi mila"); return@Column }
            val c = cust.docs.firstOrNull { it.str("id") == s.str("customerId") }
            val items = s.list("items")
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Glass(Modifier.padding(16.dp).fillMaxWidth(), highlight = true, onClick = c?.let { { nav.go("customer/${it.str("_docId")}") } }) {
                        Text("GRAHAK", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                        Text(c?.str("name") ?: "—", color = C.Text, style = MaterialTheme.typography.titleLarge)
                        if (c != null && c.str("mobile").isNotBlank()) Text(c.str("mobile"), color = C.Text2, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Fmt.rs(s.num("grandTotal")), style = MaterialTheme.typography.headlineMedium.copy(brush = C.goldBrush), modifier = Modifier.weight(1f))
                            when {
                                s["status"] == "cancelled" -> Pill("CANCEL", C.Text3)
                                s.num("pendingAmount") > 0.5 -> Pill("BAAKI ${Fmt.rs(s.num("pendingAmount"))}", C.Red)
                                else -> Pill("PAID", C.Green)
                            }
                        }
                    }
                }
                item { SectionTitle("Saaman") }
                item {
                    Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                        items.forEachIndexed { i, it -> if (i > 0) Divider(); ItemRow(it) }
                    }
                }
                item { SectionTitle("Hisaab") }
                item {
                    Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        KV("Saaman ka jod", Fmt.rs(s.num("subTotal")))
                        if (s.num("gst") > 0) KV("GST", Fmt.rs(s.num("gst")))
                        if (s.num("oldGoldDeduction") > 0) KV("Purana sona (ghata)", "−" + Fmt.rs(s.num("oldGoldDeduction")), C.Amber)
                        if (s.num("discount") > 0) KV("Chhoot", "−" + Fmt.rs(s.num("discount")), C.Amber)
                        if (s.num("bcWalletDeduction") > 0) KV("BC se", "−" + Fmt.rs(s.num("bcWalletDeduction")), C.Amber)
                        if (s.num("roundOff") != 0.0) KV("Round off", Fmt.rs(s.num("roundOff"), true))
                        Divider()
                        KV("Kul", Fmt.rs(s.num("grandTotal")), C.Gold, bold = true)
                        KV("Mila", Fmt.rs(s.num("paidAmount")), C.Green)
                        if (s.num("pendingAmount") > 0.5) KV("Baaki", Fmt.rs(s.num("pendingAmount")), C.Red, bold = true)
                    }
                }
                val pays = s.list("payments")
                if (pays.isNotEmpty()) {
                    item { SectionTitle("Payment") }
                    item {
                        Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                            pays.forEach { p -> KV("${p.str("mode").ifBlank { "Cash" }}  •  ${Fmt.date(p["date"])}", Fmt.rs(p.num("amount"))) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemRow(it: Doc) {
    val old = it["isOldGold"] == true
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(it.str("category").ifBlank { it.str("name") }.ifBlank { "Item" }, color = C.Text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (old) { Spacer(Modifier.width(6.dp)); Pill("PURANA", C.Amber) }
            }
            val wt = it.num("netWt").let { w -> if (w > 0) w else it.num("weight") }
            Text(listOf(it.str("purity"), if (wt > 0) Fmt.wt(wt) else null, it.str("huid").ifBlank { null }?.let { h -> "HUID $h" }, it.str("barcode").takeIf { b -> b.isNotBlank() && b != "CUSTOM" })
                .filterNotNull().filter { s -> s.isNotBlank() }.joinToString("  •  "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (it.num("makingAmount") > 0) Text("Making ${Fmt.rs(it.num("makingAmount"))}" + if (it.num("rate") > 0) "  •  Rate ${Fmt.rs(it.num("rate"))}/g" else "", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        }
        Text((if (old) "−" else "") + Fmt.rs(it.num("total").let { t -> if (t != 0.0) kotlin.math.abs(t) else it.num("amount") }), color = if (old) C.Amber else C.Text, style = MaterialTheme.typography.titleSmall)
    }
}
