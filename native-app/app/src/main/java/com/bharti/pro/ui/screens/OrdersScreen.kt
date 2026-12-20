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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.RoomService
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.bharti.pro.ui.components.BrandHeader
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.time.LocalDate

private val ACTIVE = setOf("pending", "in_progress", "with_karigar", "completed", "ready")

private fun stLabel(o: Doc): Pair<String, androidx.compose.ui.graphics.Color> = when (o.str("status")) {
    "pending" -> "Pending" to C.Amber
    "in_progress", "with_karigar" -> "Karigar" to C.Purple
    "completed", "ready" -> "Ready" to C.Green
    "billed", "delivered" -> "Billed" to C.Blue
    else -> "Cancel" to C.Text3
}

/** Order: website jaisa - tab (Sab, Pending, Karigar, Ready, Billed, Cancel) aur list */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersScreen(nav: Nav, bottomPad: PaddingValues, repairOnly: Boolean = false) {
    val orders by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Sab") }
    var q by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<Doc?>(null) }
    val today = LocalDate.now()
    val shown = remember(orders.docs, tab, q, repairOnly) {
        val t = q.trim().lowercase()
        orders.docs.filter { o -> !repairOnly || o.str("jobType") == "Repair" }.filter { o ->
            val st = o.str("status"); val del = o["isDeleted"] == true
            val okTab = when (tab) {
                "Pending" -> st == "pending" && !del
                "Karigar" -> (st == "in_progress" || st == "with_karigar") && !del
                "Ready" -> (st == "completed" || st == "ready") && !del
                "Billed" -> (st == "billed" || st == "delivered") && !del
                "Cancel" -> st == "cancelled" || st == "deleted" || del
                else -> (st in ACTIVE && !del) || (t.isNotEmpty() && st != "deleted" && !del)
            }
            okTab && (t.isEmpty() || o.str("custName").lowercase().contains(t) || o.str("custMobile").contains(t) ||
                o.str("description").lowercase().contains(t) || o.str("invoiceNo").lowercase().contains(t) || o.str("bookNo").lowercase().contains(t))
        }.sortedWith(compareBy<Doc> { Fmt.day(it["dueDate"]) ?: LocalDate.MAX }.thenByDescending { it.str("id") })
    }

    open?.let { o ->
        ModalBottomSheet(onDismissRequest = { open = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(o.str("custName").ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    stLabel(o).let { (l, c) -> Pill(l, c) }
                }
                Text(listOf(o.str("invoiceNo"), o.str("custMobile")).filter { it.isNotBlank() }.joinToString(" • "), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                KV("Kaam", o.str("description").ifBlank { o.str("category") }.ifBlank { "—" })
                o.list("orderItems").forEach { i -> KV("• " + i.str("category").ifBlank { i.str("name") }, listOf(i.str("purity"), if (i.num("weight") > 0) Fmt.wt(i.num("weight")) else "").filter { it.isNotBlank() }.joinToString(" ")) }
                if (o.num("grossWt") > 0) KV("Wazan", Fmt.wt(o.num("grossWt")))
                if (o.str("bookNo").isNotBlank()) KV("Kitaab OD No", o.str("bookNo"))
                KV("Order date", Fmt.date(o["orderDate"]))
                if (o["dueDate"] != null) KV("Dene ki date", Fmt.date(o["dueDate"]), if ((Fmt.day(o["dueDate"]) ?: today) < today && o.str("status") in ACTIVE) C.Red else C.Text)
                if (o.num("estAmount") > 0) KV("Andaaz raqam", Fmt.rs(o.num("estAmount")))
                if (o.num("advancePaid") > 0) KV("Advance mila", Fmt.rs(o.num("advancePaid")), C.Green, bold = true)
                if (o.num("grandTotal") > 0) KV("Bill", Fmt.rs(o.num("grandTotal")), C.GoldDeep, bold = true)
                Spacer(Modifier.height(12.dp))
                Text("Karigar / Ready / Bill karne ke liye order page kholein →", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.fillMaxWidth().press { open = null; nav.web("orders.html") }.padding(vertical = 8.dp))
            }
        }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            if (repairOnly) com.bharti.pro.ui.components.TopBar("Repair", "Grahak ka repair kaam", onBack = nav::back) { HeaderBtn(Icons.Rounded.Add, "Naya Repair") { nav.web("repairs.html") } }
            else BrandHeader { HeaderBtn(Icons.Rounded.Add, "Naya Order") { nav.web("orders.html") } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Seg(listOf("Sab", "Pending", "Karigar", "Ready", "Billed", "Cancel"), tab, { tab = it }, scroll = true)
                SearchBox(q, { q = it }, "Naam, mobile, OD no ya kaam...")
                Text("${shown.size} order", color = C.Text2, style = MaterialTheme.typography.labelMedium)
            }
            if (!orders.loading && (orders.fromCache || orders.error != null)) OfflineBanner(orders.fromCache, orders.error)
            if (orders.loading) { ShimmerList(); return@Column }
            if (shown.isEmpty()) { Empty(Icons.Rounded.RoomService, "Is tab me koi order nahi"); return@Column }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = bottomPad.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(shown, key = { it.str("_docId") }) { o ->
                    val due = Fmt.day(o["dueDate"])
                    val late = due != null && due < today && o.str("status") in ACTIVE
                    Glass(Modifier.fillMaxWidth().animateItem(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = { open = o }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(o.str("custName").ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(o.str("description").ifBlank { o.str("category") }, o.str("invoiceNo")).filter { it.isNotBlank() }.joinToString(" • "),
                                    color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                stLabel(o).let { (l, c) -> Pill(l, c) }
                                if (due != null) Text(if (late) "Late: ${Fmt.dateNoYear(o["dueDate"])}" else Fmt.dateNoYear(o["dueDate"]),
                                    color = if (late) C.Red else C.Text2, style = MaterialTheme.typography.bodySmall, fontWeight = if (late) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}
