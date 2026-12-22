package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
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
import java.time.LocalDate

fun invNo(s: Doc): String = s.str("invoiceNo").ifBlank { "INV-" + s.str("id").takeLast(5) }

/** Sales: website jaisa "Bill | History · Baaki" */
@Composable
fun SalesScreen(nav: Nav, bottomPad: PaddingValues) {
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var f by rememberSaveable { mutableStateOf("Aaj") }
    val names = remember(cust.docs) { cust.docs.associate { it.str("id") to it.str("name") } }
    val sorted = remember(sales.docs) { sales.docs.map { it to Fmt.parse(it["date"]) }.sortedByDescending { it.second?.toString() ?: "" } }
    val today = LocalDate.now()
    val shown = remember(sorted, q, f, names) {
        val qq = q.trim().lowercase()
        sorted.filter { (s, at) ->
            if (Repo.isSalesman && !com.bharti.pro.data.SaleRules.salesmanSees(s, today)) return@filter false // v131: website renderHistory — salesman sirf apni aaj ki sale
            val d = at?.toLocalDate()
            val okF = when (f) {
                "Aaj" -> d == today
                "Hafta" -> d != null && !d.isBefore(today.minusDays(6))
                "Mahina" -> d != null && d.year == today.year && d.month == today.month
                "Baaki" -> s["status"] != "cancelled" && s.num("pendingAmount") > 0.5
                else -> true
            }
            okF && (qq.isEmpty() || invNo(s).lowercase().contains(qq) || (names[s.str("customerId")] ?: "").lowercase().contains(qq))
        }.map { it.first }
    }
    val live = shown.filter { it["status"] != "cancelled" }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            val goTab = billTabGo(nav) // v93
            com.bharti.pro.ui.components.SlimBar { Seg(listOf("Bill", "History · Baaki"), "History · Baaki", { if (it == "Bill") goTab("newbill") }, dark = true) }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchBox(q, { q = it }, "Bill number ya grahak")
            }
            Spacer(Modifier.height(8.dp))
            FilterChips(listOf("Aaj", "Hafta", "Mahina", "Baaki", "Sab"), f, { f = it })
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text("${shown.size} bill", color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("Kul ${Fmt.rs(live.sumOf { it.num("grandTotal") })}", color = C.Text, style = MaterialTheme.typography.labelLarge)
                if (live.any { it.num("pendingAmount") > 0.5 }) Text("  •  Baaki ${Fmt.rs(live.sumOf { it.num("pendingAmount") })}", color = C.Red, style = MaterialTheme.typography.labelLarge)
            }
            if (!sales.loading && (sales.fromCache || sales.error != null)) OfflineBanner(sales.fromCache, sales.error)
            if (sales.loading) { ShimmerList(); return@Column }
            if (shown.isEmpty()) { Empty(Icons.AutoMirrored.Rounded.ReceiptLong, "Koi bill nahi", "Doosra filter chuniye"); return@Column }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = bottomPad.calculateBottomPadding() + 64.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(shown, key = { it.str("_docId") }) { s ->
                    SaleCard(s, names[s.str("customerId")]?.ifBlank { null } ?: s.str("customerName").ifBlank { s.str("custName") }, Modifier.animateItem()) { nav.go("sale/${s.str("_docId")}") } // v95
                }
            }
        }
    }
}

@Composable
fun SaleCard(s: Doc, custName: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cancelled = s["status"] == "cancelled"
    val due = s.num("pendingAmount")
    Glass(modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(custName?.ifBlank { null } ?: invNo(s), color = if (cancelled) C.Text3 else C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(if (!custName.isNullOrBlank()) invNo(s) else null, Fmt.dateNoYear(s["date"]) + " " + Fmt.time(s["date"]), "${s.list("items").count { it["isOldGold"] != true }} item")
                    .filterNotNull().joinToString(" • "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.rs(s.num("grandTotal")), color = if (cancelled) C.Text3 else C.Text, style = MaterialTheme.typography.titleSmall)
                when {
                    cancelled -> Pill("Cancel", C.Text3)
                    due > 0.5 -> Pill("Baaki ${Fmt.rs(due)}", C.Red)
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
    var dueOpen by remember { mutableStateOf(false) }
    var cancelOpen by remember { mutableStateOf(false) }
    if (cancelOpen && s != null) SaleCancelSheet(s, nav) { cancelOpen = false }
    if (dueOpen && s != null) SaleDueSheet(s, cust.docs.firstOrNull { it.str("id") == s.str("customerId") }?.str("name") ?: s.str("customerName")) { dueOpen = false }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(s?.let { invNo(it) } ?: "Bill", s?.let { Fmt.date(it["date"]) + "  " + Fmt.time(it["date"]) }, onBack = nav::back) {
                if (s != null) {
                    HeaderBtn(label = "Print") { nav.go("billprint/$docId") }
                    androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                    if (!Repo.isSalesman && com.bharti.pro.data.anyNum(s["pendingAmount"]) > 0.5 && s.str("status") != "cancelled") HeaderBtn(label = "Jama") { dueOpen = true }
                    if (!Repo.isSalesman) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                        HeaderBtn(label = "Edit") {
                            val why = com.bharti.pro.data.BillEdit.blockReason(s)
                            if (why != null) android.widget.Toast.makeText(ctx, why, android.widget.Toast.LENGTH_LONG).show()
                            else { com.bharti.pro.data.BillEdit.pending = s; nav.go("newbill") }
                        }
                    }
                }
            }
            if (s == null) { if (sales.loading) ShimmerList() else Empty(Icons.AutoMirrored.Rounded.ReceiptLong, "Bill nahi mila"); return@Column }
            val c = cust.docs.firstOrNull { it.str("id") == s.str("customerId") }
            val itemsList = s.list("items")
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Glass(Modifier.fillMaxWidth(), onClick = c?.let { { nav.go("customer/${it.str("_docId")}") } }) {
                        Text("CUSTOMER", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                        Text(c?.str("name") ?: "—", color = C.Text, style = MaterialTheme.typography.titleMedium)
                        if (c != null && c.str("mobile").isNotBlank()) Text(c.str("mobile"), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    }
                }
                item {
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                        Row(Modifier.fillMaxWidth().background(C.Ink2).padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text("Cart Items (${itemsList.size})", color = C.Card, style = MaterialTheme.typography.titleSmall)
                        }
                        itemsList.forEachIndexed { i, d -> if (i > 0) Divider(); ItemLine(d) }
                    }
                }
                item {
                    Glass(Modifier.fillMaxWidth(), highlight = true) {
                        KV("Items Value (Inc. Making)", Fmt.rs(s.num("subTotal")))
                        if (s.num("gst") > 0) KV("GST", Fmt.rs(s.num("gst")))
                        if (s.num("oldGoldDeduction") > 0) KV("Less: Exchanged Metal", "−" + Fmt.rs(s.num("oldGoldDeduction")), C.Purple)
                        if (s.num("discount") > 0) KV("Bill Discount", "−" + Fmt.rs(s.num("discount")), C.Red)
                        if (s.num("bcWalletDeduction") > 0) KV("BC se", "−" + Fmt.rs(s.num("bcWalletDeduction")), C.Amber)
                        if (s.num("roundOff") != 0.0) KV("Round-Off", Fmt.rs(s.num("roundOff"), true))
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.GoldSoft).padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Grand Total", color = C.GoldDeep, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(Fmt.rs(s.num("grandTotal")), color = C.Text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        KV("Mila", Fmt.rs(s.num("paidAmount")), C.Green, bold = true)
                        when {
                            s["status"] == "cancelled" -> KV("Status", "Cancel", C.Text3, bold = true)
                            s.num("pendingAmount") > 0.5 -> KV("Baaki", Fmt.rs(s.num("pendingAmount")), C.Red, bold = true)
                        }
                    }
                }
                val pays = s.list("payments")
                if (pays.isNotEmpty()) {
                    item { SectionTitle("Received Payment") }
                    item {
                        Glass(Modifier.fillMaxWidth()) {
                            pays.forEach { p -> KV("${p.str("mode").ifBlank { "Cash" }} • ${Fmt.date(p["date"])}", Fmt.rs(p.num("amount"))) }
                        }
                    }
                }
                if (!Repo.isSalesman && s.str("status") != "cancelled") item {
                    Spacer(Modifier.height(6.dp))
                    FButton("Bill cancel karo", brush = androidx.compose.ui.graphics.SolidColor(C.RedSoft), textColor = C.Red) { cancelOpen = true }
                }
            }
        }
    }
}

@Composable
private fun ItemLine(d: Doc) {
    val old = d["isOldGold"] == true
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.str("category").ifBlank { d.str("name") }.ifBlank { "Item" }, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (old) { Spacer(Modifier.width(6.dp)); Pill("OLD", C.Purple) }
            }
            val wt = d.num("netWt").let { w -> if (w > 0) w else d.num("weight") }
            Text(listOf(d.str("purity"), if (wt > 0) Fmt.wt(wt) else null, d.str("huid").ifBlank { null }?.let { h -> "HUID $h" }, d.str("barcode").takeIf { b -> b.isNotBlank() && b != "CUSTOM" })
                .filterNotNull().filter { x -> x.isNotBlank() }.joinToString(" • "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val amt = d.num("total").let { t -> if (t != 0.0) kotlin.math.abs(t) else d.num("amount") }
        Text((if (old) "−" else "") + Fmt.rs(amt), color = if (old) C.Purple else C.Text, style = MaterialTheme.typography.titleSmall)
    }
}

