package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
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
import androidx.compose.foundation.layout.imePadding
import kotlinx.coroutines.launch
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderView
import com.bharti.pro.data.Repo
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.map
import com.bharti.pro.data.str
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

private fun inTab(o: Doc, tab: String): Boolean {
    val st = o.str("status"); val del = o["isDeleted"] == true
    return when (tab) {
        "Pending" -> st == "pending" && !del
        "Karigar" -> (st == "in_progress" || st == "with_karigar") && !del
        "Ready" -> (st == "completed" || st == "ready") && !del
        "Billed" -> (st == "billed" || st == "delivered") && !del
        "Cancel" -> st == "cancelled" || st == "deleted" || del
        else -> st in ACTIVE && !del
    }
}

private val ORDER_TABS = listOf("Sab", "Pending", "Karigar", "Ready", "Billed", "Cancel")

/** Order: website jaisa - tab (Sab, Pending, Karigar, Ready, Billed, Cancel) aur list */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersScreen(nav: Nav, bottomPad: PaddingValues, repairOnly: Boolean = false) {
    val orders by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val cmap = remember(custs.docs) { custs.docs.associateBy { it.str("id") } }
    fun cname(o: Doc) = cmap[o.str("customerId")]?.str("name")?.ifBlank { null } ?: o.str("custName") // v95: website jaisa pehle list
    fun cmob(o: Doc) = o.str("custMobile").ifBlank { cmap[o.str("customerId")]?.str("mobile") ?: "" }
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    // Karigar ka naam (website badge jaisa); repair me merchantId repairMeta me hota hai
    val merch by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val kmap = remember(merch.docs) { merch.docs.associate { it.str("id") to it.str("name") } }
    fun kname(o: Doc): String = kmap[o.str("merchantId").ifBlank { o.map("repairMeta")?.str("merchantId") ?: "" }].orEmpty().trim()
    fun label(o: Doc) = stLabel(o).let { (l, c) -> (if (l == "Karigar") kname(o).let { k -> if (k.isEmpty()) l else if (k.length > 14) k.take(13).trim() + "…" else k } else l) to c }
    var payFor by remember { mutableStateOf<Doc?>(null) }
    var assignFor by remember { mutableStateOf<Doc?>(null) }
    var recvFor by remember { mutableStateOf<Doc?>(null) }
    var billFor by remember { mutableStateOf<Doc?>(null) }
    var repAssign by remember { mutableStateOf<Doc?>(null) }
    var repRecv by remember { mutableStateOf<Doc?>(null) }
    var repBill by remember { mutableStateOf<Doc?>(null) }
    var cancelFor by remember { mutableStateOf<Doc?>(null) }
    var swapFor by remember { mutableStateOf<Doc?>(null) }
    var histFor by remember { mutableStateOf<Doc?>(null) }
    var diary by remember { mutableStateOf(false) }
    var delFor by remember { mutableStateOf<Doc?>(null) }
    var tab by rememberSaveable { mutableStateOf("Sab") }
    var q by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<Doc?>(null) }
    // v114: Quick Book ki line se seedha wahi order
    androidx.compose.runtime.LaunchedEffect(orders.docs, OrderOpen.id.value) {
        val id = OrderOpen.id.value
        if (id != null && orders.docs.isNotEmpty()) { open = orders.docs.firstOrNull { it.str("id") == id || it.str("_docId") == id }; OrderOpen.id.value = null }
    }
    if (diary) KarigarDiarySheet(orders.docs.filter { it.str("jobType") == "Repair" }, { o -> diary = false; open = o }) { diary = false }
    val today = LocalDate.now()
    // v129: Order page par sirf order, Repair page par sirf repair (website jaisa; dono ek hi collection me hain)
    val mine = remember(orders.docs, repairOnly) { orders.docs.filter { OrderView.isRepair(it) == repairOnly } }
    var metal by rememberSaveable { mutableStateOf("Sab") }
    val byMetal = remember(mine, metal) { if (metal == "Sab") mine else mine.filter { OrderView.metal(it).let { m -> m == "Mix" || (m == "Silver") == (metal == "Chandi") } } }
    val hasSilver = remember(mine) { mine.any { !OrderView.gone(it) && OrderView.metal(it) != "Gold" } }
    val counts = remember(byMetal) { ORDER_TABS.associateWith { t -> byMetal.count { inTab(it, t) } } }
    val shown = remember(byMetal, cmap, kmap, tab, q) {
        val t = q.trim().lowercase()
        byMetal.filter { o ->
            val okTab = inTab(o, tab) || (tab == "Sab" && t.isNotEmpty() && o.str("status") != "deleted" && o["isDeleted"] != true)
            okTab && (t.isEmpty() || cname(o).lowercase().contains(t) || cmob(o).contains(t) || kname(o).lowercase().contains(t) ||
                o.str("description").lowercase().contains(t) || o.str("invoiceNo").lowercase().contains(t) || o.str("bookNo").lowercase().contains(t))
        }.sortedWith(compareByDescending<Doc> { Fmt.day(it["orderDate"]) ?: LocalDate.MIN }.thenByDescending { it.str("id") }) // v91: naye order upar
    }

    open?.let { o ->
        AppSheet(onDismissRequest = { open = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(cname(o).ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    label(o).let { (l, c) -> Pill(l, c) }
                }
                Text(listOf(o.str("invoiceNo"), cmob(o)).filter { it.isNotBlank() }.joinToString(" • "), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                if (o.str("jobType") == "Repair") RepairPhotoBox(o)
                if (o.str("jobType") != "Repair") OrderDesignBox(orders.docs.firstOrNull { it.str("_docId") == o.str("_docId") } ?: o, orders.docs, !Repo.isSalesman && o["isDeleted"] != true)
                KV("Kaam", o.str("description").ifBlank { o.str("category") }.ifBlank { "—" })
                OrderStatusInfo(o, orders.docs) { p -> label(p).first }
                if (o.num("grossWt") > 0) KV("Wazan", Fmt.wt(o.num("grossWt")))
                if (o.str("bookNo").isNotBlank()) KV("Kitaab OD No", o.str("bookNo"))
                KV("Order date", Fmt.date(o["orderDate"]))
                if (OrderView.isRepair(o) && kname(o).isNotEmpty()) KV("Karigar", kname(o), C.Purple, bold = true)
                if (o["dueDate"] != null) KV("Dene ki date", Fmt.date(o["dueDate"]), if ((Fmt.day(o["dueDate"]) ?: today) < today && o.str("status") in ACTIVE) C.Red else C.Text)
                if (!OrderView.isRepair(o)) {
                    OrderItemsBox(o)
                    OrderKarigarBox(o) { kmap[it].orEmpty() }
                    OrderOldGoldBox(o, rates)
                    Spacer(Modifier.height(6.dp))
                }
                if (o.num("estAmount") > 0) KV("Andaaz raqam", Fmt.rs(o.num("estAmount")))
                if (o.num("advancePaid") > 0) KV("Advance mila", Fmt.rs(o.num("advancePaid")), C.Green, bold = true)
                if (o.num("grandTotal") > 0) KV("Bill", Fmt.rs(o.num("grandTotal")), C.GoldDeep, bold = true)
                o.list("payments").forEach { p -> KV("   ${Fmt.date(p["date"])} ${p.str("mode")}", Fmt.rs(p.num("amount")), C.Green) }
                if (o.num("oldGoldValue") > 0) KV("Purana sona", "−" + Fmt.rs(o.num("oldGoldValue")), C.Purple)
                if (o.num("grandTotal") > 0 && !OrderView.done(o) && !OrderView.gone(o)) KV("Baaki (andaaz)", Fmt.rs(o.num("grandTotal") - o.num("oldGoldValue") - o.num("advancePaid")), C.Red, bold = true)
                if (o["isDeleted"] != true) OrderPrintButtons(o, orders.docs, cname(o), cmob(o)) { nav.go("billprint/$it") }
                if (!Repo.isSalesman && o.str("jobType") != "Repair") OrderEditHooks(orders.docs.firstOrNull { it.str("_docId") == o.str("_docId") } ?: o, nav, { histFor = it }, { delFor = it; open = null })
                val canPay = !Repo.isSalesman && o.str("status") !in setOf("billed", "delivered", "cancelled", "deleted") && o["isDeleted"] != true
                if (canPay) {
                    Spacer(Modifier.height(12.dp))
                    FButton("+ Advance / payment jama", brush = C.greenBrush, textColor = androidx.compose.ui.graphics.Color.White) { payFor = o; open = null }
                }
                if (!Repo.isSalesman && o.str("jobType") != "Repair" && o["isDeleted"] != true) {
                    val st = o.str("status")
                    if (st in setOf("pending", "in_progress", "with_karigar", "completed", "ready") && com.bharti.pro.data.SwapWriter.customIdx(o).isNotEmpty())
                        Text("🔄 Stock se badlo (ready item)", color = androidx.compose.ui.graphics.Color(0xFF6A1B9A), style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.fillMaxWidth().press { swapFor = o; open = null }.padding(vertical = 8.dp))
                    if (st == "pending") {
                        val why = com.bharti.pro.data.KarigarWriter.canAssignHere(o)
                        Spacer(Modifier.height(8.dp))
                        if (why == null) FButton("Karigar ko do") { assignFor = o; open = null }
                        else Text(why, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                    if (st == "in_progress" || st == "with_karigar") {
                        Spacer(Modifier.height(8.dp))
                        FButton("Maal aaya (Ready)") { recvFor = o; open = null }
                        Text("Karigar badlo / aur ${if (com.bharti.pro.data.KarigarWriter.isSilverOrder(o)) "chandi" else "sona"} do", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.fillMaxWidth().press { assignFor = o; open = null }.padding(vertical = 10.dp))
                    }
                    if (st == "completed" || st == "ready") {
                        val why = com.bharti.pro.data.OrderBillWriter.canBillHere(o, orders.docs)
                        Spacer(Modifier.height(8.dp))
                        if (why == null) FButton("Bill banao", brush = C.greenBrush, textColor = androidx.compose.ui.graphics.Color.White) { billFor = o; open = null }
                        else Text(why, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!Repo.isSalesman && o.str("jobType") == "Repair" && o["isDeleted"] != true) {
                    val st = o.str("status")
                    Spacer(Modifier.height(8.dp))
                    when (st) {
                        "pending" -> FButton("Karigar ko do") { repAssign = o; open = null }
                        "in_progress", "with_karigar" -> FButton("Maal aaya (Ready)") { repRecv = o; open = null }
                        "ready", "completed" -> FButton("Bill karo", brush = C.greenBrush, textColor = androidx.compose.ui.graphics.Color.White) { repBill = o; open = null }
                        else -> {}
                    }
                }
                if (!Repo.isSalesman && (if (o.str("jobType") == "Repair") com.bharti.pro.data.CancelWriter.canCancelRepair(o) && o["isDeleted"] != true else com.bharti.pro.data.CancelWriter.canCancelOrder(o))) {
                    Spacer(Modifier.height(8.dp))
                    Text(if (o.str("jobType") == "Repair") "Repair cancel karo, paise wapas" else "Order cancel karo, paise wapas", color = C.Red, style = MaterialTheme.typography.labelLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(C.RedSoft).press { cancelFor = o; open = null }.padding(12.dp))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    var newRep by remember { mutableStateOf(false) }
    repAssign?.let { o -> RepAssignSheet(o) { repAssign = null } }
    repRecv?.let { o -> RepReceiveSheet(o) { repRecv = null } }
    repBill?.let { o -> RepBillSheet(o, cname(o)) { repBill = null } }
    cancelFor?.let { o -> CancelSheet(o, orders.docs) { cancelFor = null } }
    swapFor?.let { o -> SwapSheet(o, cname(o)) { swapFor = null } }
    histFor?.let { o -> EditHistoryDialog(o) { histFor = null } }
    delFor?.let { o -> OrderDeleteFlowLive(o, orders.docs) { delFor = null } }
    if (newRep) NewRepairSheet { newRep = false }
    payFor?.let { o -> OrderPaySheet(o) { payFor = null } }
    assignFor?.let { o -> AssignSheet(o) { assignFor = null } }
    if (assignFor == null) KarigarWaAsk(orders.docs)
    recvFor?.let { o -> ReceiveSheet(o) { recvFor = null } }
    billFor?.let { o -> OrderBillSheet(o, cname(o), nav, { billFor = null }, orders.docs) }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            if (repairOnly) com.bharti.pro.ui.components.TopBar("Repair", "Grahak ka repair kaam", onBack = nav::back) { HeaderBtn(label = "📒 Diary") { diary = true }; if (!Repo.isSalesman) { androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 6.dp)); HeaderBtn(Icons.Rounded.Add, "Naya Repair") { newRep = true } } }
            else com.bharti.pro.ui.components.SlimBar {
                Seg(ORDER_TABS, tab, { tab = it }, Modifier.weight(1f), scroll = true, dark = true, counts = counts)
                if (!Repo.isSalesman) HeaderBtn(Icons.Rounded.Add, "Naya Order") { nav.go("neworder") }
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (repairOnly) Seg(ORDER_TABS, tab, { tab = it }, scroll = true, counts = counts)
                SearchBox(q, { q = it }, "Naam, mobile, OD no, kaam ya karigar...")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${shown.size} ${if (repairOnly) "repair" else "order"}", color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    if (hasSilver || metal != "Sab") listOf("Sab", "Sona", "Chandi").forEach { m ->
                        Text(com.bharti.pro.data.tr(m), color = if (metal == m) C.Ink else C.Text2, style = MaterialTheme.typography.labelMedium, fontWeight = if (metal == m) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(if (metal == m) C.GoldLight else androidx.compose.ui.graphics.Color.Transparent).press { metal = m }.padding(horizontal = 10.dp, vertical = 3.dp))
                    }
                }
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
                    Glass(Modifier.fillMaxWidth().animateItem(), padding = PaddingValues(horizontal = 10.dp, vertical = 7.dp), onClick = { open = o }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OrderListPhoto(o, orders.docs); androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp)) // v91
                            Column(Modifier.weight(1f)) {
                                Text(cname(o).ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                // Order number hamesha poora; jagah kam ho to item ka naam kate
                                Row {
                                    val what = o.str("description").ifBlank { o.str("category") }.trim(); val inv = o.str("invoiceNo")
                                    if (what.isNotEmpty()) Text(what, color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    if (inv.isNotEmpty()) Text((if (what.isNotEmpty()) " • " else "") + inv, color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
                                }
                                // v129: wazan, advance / refund, chandi
                                val adv = o.num("advancePaid"); val mt = OrderView.metal(o); val w = OrderView.weight(o)
                                val info = listOf(if (w > 0) Fmt.wt(w) else "", if (o.str("status") == "cancelled") "Refund: ${refundText(o)}" else if (adv > 0 && !OrderView.done(o) && !OrderView.gone(o)) "Adv ${Fmt.rs(adv)}" else "",
                                    if (mt == "Silver") "Chandi" else if (mt == "Mix") "Sona + Chandi" else "").filter { it.isNotEmpty() }.joinToString(" • ")
                                if (info.isNotEmpty()) Text(info, color = C.Text2, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                OrderView.lastNote(o).takeIf { it.isNotEmpty() }?.let { Text("📝 $it", color = C.Amber, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                            Column(Modifier.padding(start = 6.dp), horizontalAlignment = Alignment.End) {
                                label(o).let { (l, c) -> Pill(l, c) }
                                OrderView.due(o)?.let { d -> Text(if (d < 0) "−" + Fmt.rs(-d) else Fmt.rs(d), color = if (d < 0) C.Green else C.Text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                                if (due != null) Text(if (late) "Late: ${Fmt.dateNoYear(o["dueDate"])}" else Fmt.dateNoYear(o["dueDate"]),
                                    color = if (late) C.Red else C.Text2, style = MaterialTheme.typography.labelMedium, fontWeight = if (late) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** addAdvance: order me advance / payment jama (pehle cashbook, phir order) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderPaySheet(o: Doc, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var amt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<com.bharti.pro.data.Writer.Lock?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val a = Math.round(amt.toDoubleOrNull() ?: 0.0).toDouble()
    fun doSave(l: com.bharti.pro.data.Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try {
                com.bharti.pro.data.OrderWriter.addPayment(o.str("_docId"), a, mode, l)
                android.widget.Toast.makeText(ctx, "${Fmt.rs(a)} $mode jama ho gaya", android.widget.Toast.LENGTH_SHORT).show()
                onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Payment nahi judi: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        confirmButton = { androidx.compose.material3.TextButton({
            confirm = false; busy = true
            scope.launch { val l = try { com.bharti.pro.data.Writer.checkLock() } catch (_: Exception) { null }; busy = false; if (l != null) ask = l else doSave(null) }
        }) { Text("Haan, jama karo", color = C.Ink) } },
        dismissButton = { androidx.compose.material3.TextButton({ confirm = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("${Fmt.rs(a)} $mode jama karein?") }, text = { Text("Jama hone ke baad ye payment badli ya hatayi nahi ja sakti.") }, containerColor = C.Card,
    )
    ask?.let { l -> androidx.compose.material3.AlertDialog(
        onDismissRequest = { ask = null },
        confirmButton = { androidx.compose.material3.TextButton({ ask = null; doSave(l) }) { Text("Haan, agle din par", color = C.Ink) } },
        dismissButton = { androidx.compose.material3.TextButton({ ask = null }) { Text("Entry mat karo", color = C.Red) } },
        title = { Text("Din lock hai") }, text = { Text("${l.why}\n\nCashbook entry ${l.target.dayOfMonth}/${l.target.monthValue}/${l.target.year} ki date par darj hogi.") }, containerColor = C.Card,
    ) }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding()) {
            Text("Advance / payment jama", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(o.str("invoiceNo") + " • abhi tak ${Fmt.rs(o.num("advancePaid"))}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            FField(amt, { amt = it }, "Raqam", digitsOnly = true, prefix = "₹")
            Spacer(Modifier.height(10.dp))
            FChips(listOf("Cash", "UPI"), mode) { mode = it }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Jama karo", busy = busy) { if (a <= 0) err = "Sahi rakam likhein" else confirm = true }
        }
    }
}
