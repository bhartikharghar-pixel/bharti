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
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.num
import com.bharti.pro.data.map
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import java.util.Locale

private val Silver = Color(0xFFD9DEE6)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(nav: Nav) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var metal by rememberSaveable { mutableStateOf("Sab") }
    var cat by rememberSaveable { mutableStateOf("Sab saaman") }
    var open by remember { mutableStateOf<Doc?>(null) }

    val stock = remember(inv.docs) { inv.docs.filter { Calc.inStock(it) } }
    val byMetal = remember(stock, metal) {
        stock.filter { when (metal) { "Sona" -> !Calc.isSilver(it); "Chandi" -> Calc.isSilver(it); else -> true } }
    }
    val cats = remember(byMetal) {
        listOf("Sab saaman") + byMetal.groupingBy { it.str("category").ifBlank { "Other" } }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val shown = remember(byMetal, q, cat) {
        val qq = q.trim().lowercase()
        byMetal.filter {
            (cat == "Sab saaman" || it.str("category").ifBlank { "Other" } == cat) &&
                (qq.isEmpty() || it.str("barcode").lowercase().contains(qq) || it.str("category").lowercase().contains(qq) ||
                    it.str("name").lowercase().contains(qq) || it.str("huid").lowercase().contains(qq))
        }.sortedByDescending { it.str("addedDate") }
    }
    val gold = stock.filter { !Calc.isSilver(it) }; val silver = stock.filter { Calc.isSilver(it) }

    open?.let { item ->
        ModalBottomSheet(onDismissRequest = { open = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Surface) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding()) {
                Text(item.str("name").ifBlank { item.str("category") }, color = C.Text, style = MaterialTheme.typography.titleLarge)
                Text(item.str("barcode"), color = C.Gold, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                KV("Category", item.str("category").ifBlank { "—" })
                KV("Purity", item.str("purity").ifBlank { "—" })
                if (item.str("metal").isNotBlank()) KV("Dhaatu", item.str("metal"))
                KV("Gross wazan", Fmt.wt(item.num("grossWt")))
                if (item.num("stoneWt") > 0) KV("Stone wazan", Fmt.wt(item.num("stoneWt")))
                KV("Net wazan", Fmt.wt(Calc.itemWt(item)), C.Gold, bold = true)
                if (item.num("pieces") > 1) KV("Pieces", item.str("pieces"))
                if (item.str("huid").isNotBlank()) KV("HUID", item.str("huid"))
                if (item.num("makingRate") > 0) KV("Making", item.str("makingRate") + " " + item.str("makingType"))
                KV("Stock me aaya", Fmt.date(item["addedDate"]))
                item.map("onJangad")?.let { j -> KV("Jangad par", j.str("party") + "  (" + j.str("no") + ")", C.Amber) }
            }
        }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Stock", "${stock.size} item dukaan me", onBack = nav::back)
            if (!inv.loading) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(Modifier.weight(1f), "Sona (${gold.size})", String.format(Locale.US, "%.2f g", gold.sumOf { Calc.itemWt(it) }), C.Gold)
                Stat(Modifier.weight(1f), "Chandi (${silver.size})", String.format(Locale.US, "%.2f kg", silver.sumOf { Calc.itemWt(it) } / 1000), Silver)
            }
            SearchBox(q, { q = it }, "Barcode, naam ya HUID", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            FilterChips(listOf("Sab", "Sona", "Chandi"), metal, { metal = it; cat = "Sab saaman" })
            Spacer(Modifier.height(8.dp))
            if (cats.size > 2) FilterChips(cats.take(14), cat, { cat = it })
            Spacer(Modifier.height(6.dp))
            OfflineBanner(!inv.loading && inv.fromCache, inv.error)
            if (inv.loading) { ShimmerList(); return@Column }
            if (shown.isEmpty()) { Empty(Icons.Rounded.Inventory2, "Koi item nahi mila"); return@Column }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding(),
            ) {
                items(shown, key = { it.str("_docId") }) { it ->
                    val sil = Calc.isSilver(it)
                    Glass(Modifier.fillMaxWidth().animateItem(), padding = PaddingValues(12.dp), radius = 18.dp, onClick = { open = it }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background((if (sil) Silver else C.Gold).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Diamond, null, tint = if (sil) Silver else C.Gold, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it.str("name").ifBlank { it.str("category") }.ifBlank { "Item" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(it.str("barcode"), it.str("purity")).filter { s -> s.isNotBlank() }.joinToString("  •  "), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Fmt.wt(Calc.itemWt(it)), color = if (sil) Silver else C.Gold, style = MaterialTheme.typography.titleSmall)
                                if (it.str("huid").isNotBlank()) Pill("HUID", C.Green)
                            }
                        }
                    }
                }
            }
        }
    }
}
