package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.bharti.pro.data.map
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.util.Locale

private val TABS = listOf("Sab", "Tag", "Loose", "Kul", "Fine", "Order", "Chaandi", "Sab Dhatu")

private fun g3(v: Double) = String.format(Locale.US, "%.3f", v)

/** Stock: aapke inventory page jaisa - upar tab, phir category ki patti (shuru + aaya − gaya = abhi) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(nav: Nav) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Sab") }
    var q by rememberSaveable { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(Unit) { StockJump.take()?.let { (t, s) -> tab = t; q = s } } // v101
    var openCat by remember { mutableStateOf<Calc.CatRow?>(null) }
    var openItem by remember { mutableStateOf<Doc?>(null) }
    var editItem by remember { mutableStateOf<Doc?>(null) }
    var tagMake by remember { mutableStateOf<Doc?>(null) }
    var tagFor by remember { mutableStateOf<List<String>?>(null) }
    tagFor?.let { TagPrintSheet(it, nav) { tagFor = null } }
    var newItem by remember { mutableStateOf(false) }
    if (newItem) NewStockSheet(nav, inv.docs) { newItem = false }
    var tools by remember { mutableStateOf<Pair<String, String>?>(null) } // StockToolsSheet: tab + barcode
    tools?.let { (t, c) -> StockToolsSheet(inv.docs, t, c) { tools = null } }
    var tagPick by remember { mutableStateOf(false) }
    var histOpen by remember { mutableStateOf(false) }
    if (histOpen) StockHistorySheet(inv.docs) { histOpen = false }
    var catOpen by remember { mutableStateOf(false) }
    val stockCtx = androidx.compose.ui.platform.LocalContext.current
    if (tagPick) TagPickSheet(nav) { tagPick = false }

    // v150: From / To (inventory.html jaisa hisaab, StockRange)
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val today = java.time.LocalDate.now()
    var preset by rememberSaveable { mutableStateOf("Aaj") }
    var dFrom by rememberSaveable { mutableStateOf("") }; var dTo by rememberSaveable { mutableStateOf("") }
    val (from, to) = if (preset.isNotEmpty()) presetRange(preset, today) else java.time.LocalDate.parse(dFrom) to java.time.LocalDate.parse(dTo)
    fun setRange(a: java.time.LocalDate, b: java.time.LocalDate) { dFrom = a.toString(); dTo = b.toString(); preset = if (a == today && b == today) "Aaj" else "" }
    val rowsV by androidx.compose.runtime.produceState<List<Calc.CatRow>?>(null, inv.docs, sales.docs, tab, from, to) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.bharti.pro.data.StockRange.rows(inv.docs, sales.docs, tab, from, to) }
    }
    val rows = rowsV ?: emptyList()
    androidx.compose.runtime.LaunchedEffect(rowsV) { if (openCat != null && rowsV != null) openCat = rows.firstOrNull { it.cat == openCat?.cat } } // v153: item badla to khuli list bhi taaza
    val isNow = to >= today
    val search = remember(inv.docs, tab, q) {
        val t = q.trim().uppercase()
        if (t.isEmpty()) emptyList() else inv.docs.filter { Calc.inStock(it) }.filter { // v101: search har dhaatu me
            it.str("barcode").uppercase().contains(t) || it.str("category").uppercase().contains(t) || it.str("name").uppercase().contains(t) ||
                it.str("huid").uppercase().contains(t) || it.str("reservedCustName").uppercase().contains(t)
        }.take(200)
    }
    val silverTab = tab == "Chaandi"
    var silverView by rememberSaveable { mutableStateOf("Product") } // v109: Chaandi product se / box se
    val tareV by remember { Repo.setting("box_tare") }.collectAsStateWithLifecycle()
    val silverProds = remember(inv.docs, tareV) { if (silverTab) com.bharti.pro.data.SilverBox.products(inv.docs, tareV as? Map<*, *>) else emptyList() }
    if (catOpen && com.bharti.pro.data.CatSetup.on) CatSetupSheet(inv.docs, null, if (silverTab) "Silver" else "Gold") { catOpen = false } // v148
    else if (catOpen) CategorySheet(inv.docs, silverTab) { catOpen = false }

    openCat?.let { c ->
        AppSheet(onDismissRequest = { openCat = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Bg) {
            Column(Modifier.padding(horizontal = 12.dp).navigationBarsPadding()) {
                Text(c.cat, color = C.Text, style = MaterialTheme.typography.titleLarge)
                Text("${c.close} pcs • Net ${g3(c.net)} g • Fine ${g3(c.fine)} g", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.size(8.dp))
                var part by remember(c.cat) { mutableStateOf(0) } // v150: Abhi / Shuru / Aaya / Gaya ka maal
                val names = listOf((if (isNow) "Abhi " else "Closing ") + c.close, "Shuru ${c.open}", "Aaya ${c.add}", "Gaya ${c.out}")
                Seg(names, names[part], { part = names.indexOf(it).coerceAtLeast(0) })
                val list = when (part) { 1 -> c.opened; 2 -> c.added; 3 -> c.outs; else -> c.items }
                Text(rangeText(from, to, today) + " • " + g3(when (part) { 1 -> c.openW; 2 -> c.addW; 3 -> c.outW; else -> c.net }) + " g", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(vertical = 6.dp))
                if (list.isEmpty()) Text("Isme koi maal nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 14.dp))
                LazyColumn(Modifier.heightIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(if (part == 3) list else list.sortedByDescending { it.str("addedDate") }) { d -> ItemRow(d) { openItem = if (d["_out"] == true) inv.docs.firstOrNull { it.str("_docId") == d.str("_docId") } else d - "_note" } }
                }
            }
        }
    }
    editItem?.let { e -> StockEditSheet(e) { editItem = null } }
    tagMake?.let { e -> TagMakeSheet(e, nav) { tagMake = null } }
    var srcFor by remember { mutableStateOf<Doc?>(null) } // v101
    srcFor?.let { e -> LooseSourcesSheet(e) { srcFor = null } }
    openItem?.let { item ->
        AppSheet(onDismissRequest = { openItem = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
                Text(item.str("name").ifBlank { item.str("category") }, color = C.Text, style = MaterialTheme.typography.titleLarge)
                Text(item.str("barcode"), color = C.GoldDeep, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (!Repo.isSalesman && item.str("status") !in setOf("sold", "removed", "extracted", "cancelled")) Text("✏️ Item badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(vertical = 4.dp).press { editItem = item; openItem = null })
                if (!Repo.isSalesman && item.str("status") == "stock" && (item.str("barcode").startsWith("LOOSE") || item.str("category") == "MIX")) Text("🏷 Is maal me se tag banao", color = C.Blue,
                    style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 4.dp).press { tagMake = item; openItem = null })
                if (!Repo.isSalesman && item.str("barcode").startsWith("LOOSE")) Text("🔍 Is item me kaunsi purchase judi", color = C.Blue, // v101
                    style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 4.dp).press { srcFor = item; openItem = null })
                Spacer(Modifier.size(8.dp))
                KV("Category", item.str("category").ifBlank { "—" })
                KV("Purity", item.str("purity").ifBlank { "—" })
                KV("Gross wazan", Fmt.wt(item.num("grossWt")))
                if (item.num("stoneWt") > 0) KV("Stone wazan", Fmt.wt(item.num("stoneWt")))
                KV("Net wazan", Fmt.wt(Calc.itemWt(item)), C.GoldDeep, bold = true)
                if (item.num("pieces") > 1) KV("Pieces", item.str("pieces"))
                if (item.str("huid").isNotBlank()) KV("HUID", item.str("huid"))
                if (item.num("makingRate") > 0) KV("Making", item.str("makingRate") + " " + item.str("makingType"))
                if (item.str("status") == "order_reserved") KV("Order", item.str("reservedCustName").ifBlank { "Reserved" }, C.Purple)
                KV("Stock me aaya", Fmt.date(item["addedDate"]))
                if (!Calc.inStock(item)) KV("Bika / nikla", com.bharti.pro.data.StockRange.outDay(item, com.bharti.pro.data.StockRange.billDays(sales.docs))?.let { Fmt.date(it) } ?: "—", C.Red)
                StockPhotoBox(item)
                if (com.bharti.pro.data.Huid.inStock(item)) Text("📸 Model photo / sab photo", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(vertical = 6.dp).press { val c = com.bharti.pro.data.Huid.cleanBc(item.str("barcode")); openItem = null; nav.go("stockphoto/" + android.net.Uri.encode(c)) })
                if (!item.str("barcode").startsWith("LOOSE")) Text("Barcode ka safar dekho", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(vertical = 6.dp).press { val c = item.str("barcode"); openItem = null; tools = "Track" to c })
                item.map("onJangad")?.let { j -> KV("Jangad par", j.str("party") + "  (" + j.str("no") + ")", C.Amber) }
                val bc = item.str("barcode")
                if (item.str("status") == "stock" && item.str("category") != "MIX" && !bc.contains("MIX") && !bc.startsWith("LOOSE")) {
                    Spacer(Modifier.size(12.dp))
                    FButton("Tag print karo") { val id = item.str("id").ifBlank { item.str("_docId") }; openItem = null; tagFor = listOf(id) }
                }
            }
        }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Stock", "${rows.sumOf { it.close }} pcs " + if (isNow) "dukaan me" else Fmt.date(to) + " ko", onBack = nav::back) { if (!Repo.isSalesman) { HeaderBtn(label = "Nikalo / Track") { tools = "Nikalo" to "" }; Spacer(Modifier.size(6.dp)); HeaderBtn(label = "+ Naya item") { newItem = true } } }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding(),
            ) {
                item { Seg(TABS, tab, { tab = it }, scroll = true) }
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "Tracking" to Color(0xFF0284C7), "Restore" to Color(0xFF10B981), "Remove" to Color(0xFFDC2626),
                            "History" to Color(0xFF8E24AA), "Tag Print" to Color(0xFF334155), "Excel" to Color(0xFF10B981), "Category" to Color(0xFF6C1122),
                        ).let { if (tab == "Chaandi") listOf("📦 Product / Box" to Color(0xFF475569)) + it else it }.forEach { (l, c) -> // v102
                            Text(l, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(c).press { when { l == "📦 Product / Box" -> nav.go("silverbox"); l == "History" -> histOpen = true; l == "Excel" -> exportStockCsv(stockCtx, inv.docs); l == "Tag Print" -> tagPick = true; !Repo.isSalesman && l == "Category" -> catOpen = true; !Repo.isSalesman && l == "Tracking" -> tools = "Track" to ""; !Repo.isSalesman && l == "Restore" -> tools = "Wapas" to ""; !Repo.isSalesman && l == "Remove" -> tools = "Nikalo" to ""; else -> nav.web("inventory.html") } }.padding(horizontal = 13.dp, vertical = 7.dp))
                        }
                    }
                }
                item { SearchBox(q, { q = it }, "Barcode, HUID ya naam...") }
                if (q.isBlank()) item { // v150
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateBtn("From (kab se)", from, { d -> setRange(d, if (d > to) d else to) }, Modifier.weight(1f))
                            DateBtn("To (kab tak)", to, { d -> setRange(if (d < from) d else from, d) }, Modifier.weight(1f))
                        }
                        FilterChips(PRESETS.take(5), preset, { preset = it })
                    }
                }
                if (!inv.loading && (inv.fromCache || inv.error != null)) item { OfflineBanner(inv.fromCache, inv.error) }
                if (inv.loading || rowsV == null) item { ShimmerList() }
                else if (q.isNotBlank()) {
                    if (search.isEmpty()) item { Empty(Icons.Rounded.Inventory2, "Koi item nahi mila") }
                    items(search, key = { it.str("_docId") }) { d -> ItemRow(d, Modifier.animateItem()) { openItem = d } }
                } else {
                    if (silverTab) item { Seg(listOf("Product", "Box"), silverView, { silverView = it }) } // v109
                    if (silverTab && silverView == "Product") item {
                        SilverProductList(silverProds, onBox = { c -> rows.firstOrNull { it.cat == c }?.let { openCat = it } }, onHisaab = { nav.go("silverhisaab") }, from = from, to = to)
                    }
                    if (!(silverTab && silverView == "Product")) item {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Ink).padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Sum("PCS", "${rows.sumOf { it.close }}")
                            Sum("GROSS", g3(rows.sumOf { it.gross }))
                            Sum("NET", g3(rows.sumOf { it.net }))
                            if (!silverTab) Sum("FINE", g3(rows.sumOf { it.fine }))
                        }
                    }
                    val prodView = silverTab && silverView == "Product"
                    val listRows = if (prodView) rows.filter { r -> r.items.none { com.bharti.pro.data.SilverBox.isBoxItem(it) } } else rows // v109: product view me sirf tag wala maal neeche
                    if (!prodView && rows.isNotEmpty()) item {
                        Text(rangeText(from, to, today) + ":  ${rows.sumOf { it.open }} + ${rows.sumOf { it.add }} aaya − ${rows.sumOf { it.out }} gaya = ${rows.sumOf { it.close }} pcs", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                    }
                    if (prodView && listRows.isNotEmpty()) item { Text("Tag wala chaandi maal", color = C.Text2, style = MaterialTheme.typography.labelLarge) }
                    if (listRows.isEmpty()) { if (!prodView) item { Empty(Icons.Rounded.Inventory2, "Is tab me stock nahi") } }
                    else item {
                        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                            Row(Modifier.fillMaxWidth().background(C.Field).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text("Category", color = C.Text2, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                Text("Shuru + Aaya − Gaya = " + if (isNow) "Abhi" else "Closing", color = C.Text2, style = MaterialTheme.typography.labelSmall)
                            }
                            listRows.forEachIndexed { i, r ->
                                if (i > 0) Divider()
                                CatRowView(r, silverTab, from == today && to == today) { openCat = r }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Sum(k: String, v: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(k, color = Color(0xFFB7BCC8), style = MaterialTheme.typography.labelSmall)
        Text(v, style = MaterialTheme.typography.titleSmall.copy(brush = C.goldBrush), fontWeight = FontWeight.Bold)
    }
}

private fun rangeText(a: java.time.LocalDate, b: java.time.LocalDate, t: java.time.LocalDate) =
    if (a == b) (if (b == t) "Aaj" else Fmt.date(b)) else Fmt.date(a) + " se " + Fmt.date(b)

@Composable
private fun CatRowView(r: Calc.CatRow, silver: Boolean, aaj: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().press(onClick).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.cat, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Gross ${g3(r.gross)}" + if (silver) "" else " • Fine ${g3(r.fine)}", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${r.open}", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                Text(" +${r.add}", color = C.Green, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(" −${r.out}", color = C.Red, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(" = ${r.close}", color = C.Text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Text(g3(r.net) + " g", color = if (silver) C.Silver else C.GoldDeep, style = MaterialTheme.typography.titleSmall)
            val looseAdd = if (!aaj) 0.0 else r.items.sumOf { com.bharti.pro.data.LooseKey.addedOn(it, java.time.LocalDate.now()) } // v101
            if (looseAdd > 0.0005) Text("+${g3(looseAdd)} g aaj juda", color = C.Green, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = C.Text3, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ItemRow(d: Doc, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sil = Calc.isSilver(d)
    Glass(modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.str("name").ifBlank { d.str("category") }.ifBlank { "Item" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(d.str("barcode"), d.str("purity"), d.str("category")).filter { s -> s.isNotBlank() }.distinct().joinToString(" • "),
                    color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (d.str("_note").isNotEmpty()) Text(d.str("_note"), color = C.Red, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) // v150
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.wt(Calc.itemWt(d)), color = if (sil) C.Silver else C.GoldDeep, style = MaterialTheme.typography.titleSmall)
                Row {
                    if (d.str("status") == "order_reserved") Pill("ORDER", C.Purple)
                    if (d.str("huid").isNotBlank()) { Spacer(Modifier.width(4.dp)); Pill("HUID", C.Green) }
                }
            }
        }
    }
}
