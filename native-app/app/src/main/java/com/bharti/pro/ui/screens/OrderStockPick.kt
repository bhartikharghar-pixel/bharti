package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderStock
import com.bharti.pro.data.OrderWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** Naya Order me "📦 Stock se item" (orders.html searchStockForOrderIntake + selectStockItemForOrder) */
@Composable
fun OrderStockPick(rates: Map<String, Any?>, added: List<String>, onAdd: (LinkedHashMap<String, Any?>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Text("📦 Stock ka bana item order me lo", color = C.Blue, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.fillMaxWidth().press { open = true }.padding(vertical = 10.dp))
    if (open) OrderStockSheet(rates, added, { onAdd(it); open = false }) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderStockSheet(rates: Map<String, Any?>, added: List<String>, onAdd: (LinkedHashMap<String, Any?>) -> Unit, onClose: () -> Unit) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf<Doc?>(null) }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            val s = sel
            if (s == null) {
                Text("Stock se item", color = C.Ink, style = MaterialTheme.typography.titleLarge)
                Text("Barcode, naam ya wazan likho. Item order ke liye rakh diya jayega (Order Box).", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                SearchBox(q, { q = it }, "Barcode / naam / wazan")
                val list = OrderStock.candidates(inv.docs, added, q).take(30)
                if (q.isNotBlank() && list.isEmpty()) Text("Stock me aisa item nahi mila", color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                list.forEach { i ->
                    Column(Modifier.fillMaxWidth().press {
                        // trailing exact barcode: website triggerExactBarcodeMatch jaisa seedha chuno
                        sel = i
                    }.padding(vertical = 8.dp)) {
                        Text("[${i.str("barcode")}] ${i.str("category").ifBlank { i.str("name").ifBlank { "Item" } }}", color = C.Text, style = MaterialTheme.typography.titleSmall)
                        Text("${Fmt.wt(OrderStock.invNet(i))} • ${i.str("purity").ifBlank { "22K" }}" + if (OrderStock.invIsSilver(i)) " • Chandi" else "", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else StockItemForm(s, rates, onBack = { sel = null }, onAdd = onAdd)
        }
    }
}

@Composable
private fun StockItemForm(inv: Doc, rates: Map<String, Any?>, onBack: () -> Unit, onAdd: (LinkedHashMap<String, Any?>) -> Unit) {
    val silver = OrderStock.invIsSilver(inv)
    val g0 = anyNum(inv["grossWt"]).takeIf { it != 0.0 } ?: anyNum(inv["weight"]).takeIf { it != 0.0 } ?: anyNum(inv["netWt"])
    val s0 = anyNum(inv["stoneWt"])
    val purity = inv.str("purity").ifBlank { "22K" }
    fun num(v: Double) = OrderWriter.jsNum(v).toString()
    var gross by remember { mutableStateOf(num(g0)) }
    var stone by remember { mutableStateOf(num(s0)) }
    var rate by remember { mutableStateOf(OrderWriter.ratePerGram(purity, rates).let { if (it > 0) num(it) else "" }) }
    val mk0 = anyNum(inv["makingVal"]).takeIf { it != 0.0 } ?: anyNum(inv["makingPct"])
    var mkType by remember { mutableStateOf(if (mk0 != 0.0) inv.str("makingType").ifBlank { "pct" } else "pct") }
    var mkVal by remember { mutableStateOf(if (mk0 != 0.0) num(mk0) else if (silver) "25" else "12") }
    var err by remember { mutableStateOf<String?>(null) }
    val loose = OrderStock.isLoose(inv)
    val g = gross.toDoubleOrNull() ?: 0.0; val st = stone.toDoubleOrNull() ?: 0.0
    val net = Math.max(0.0, g - st); val rt = rate.toDoubleOrNull() ?: 0.0
    val mk = if (mkType == "pct") net * rt * ((mkVal.toDoubleOrNull() ?: 0.0) / 100) else net * (mkVal.toDoubleOrNull() ?: 0.0)

    var warn by remember { mutableStateOf<List<String>>(emptyList()) } // v159
    fun jodo() = onAdd(OrderStock.makeStockItem(inv, OrderWriter.ItemIn(
        category = inv.str("category").ifBlank { "Other" },
        description = "${inv.str("name").ifBlank { inv.str("category").ifBlank { "Stock Item" } }} [${inv.str("barcode")}]",
        purity = purity, metal = if (silver) "Silver" else "Gold", size = "",
        gross = g, stone = st, rate = rt, makingType = mkType, makingVal = mkVal.toDoubleOrNull() ?: 0.0,
        stoneOwner = "shop", custStonePcs = 0, custStoneDesc = "", stoneAmt = 0.0, gstOn = true,
    )))
    if (warn.isNotEmpty()) OrderWarnDialog(warn, { warn = emptyList(); jodo() }) { warn = emptyList() }

    Text("← Doosra item", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press(onBack).padding(vertical = 4.dp))
    Text("[${inv.str("barcode")}] ${inv.str("name").ifBlank { inv.str("category") }}", color = C.Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text("✓ Ye item order ke liye rakh diya jayega (stock me \"order ke liye\" dikhega). Net ${Fmt.wt(OrderStock.invNet(inv))} ($purity)",
        color = C.Green, style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) { FLabel("Gross wazan (g)"); FField(gross, { gross = it }, "0", number = true, enabled = loose) }
        Column(Modifier.weight(1f)) { FLabel("Stone (g)"); FField(stone, { stone = it }, "0", number = true, enabled = loose) }
    }
    if (loose) Text("Loose / bulk maal hai: jitna order me dena hai utna wazan likho, baaki stock me rahega.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) { FLabel("Bhav / g"); FField(rate, { rate = it }, "0", number = true) }
        Column(Modifier.weight(1f)) { FLabel(if (mkType == "pct") "Making %" else "Making / g"); FField(mkVal, { mkVal = it }, "0", number = true) }
    }
    FChips(listOf("% me", "₹ / g"), if (mkType == "pct") "% me" else "₹ / g") { mkType = if (it == "% me") "pct" else "per_gram" }
    Text("Is item ka andaaz: ${Fmt.rs(net * rt + mk)}", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
    Spacer(Modifier.height(10.dp))
    FButton("Order me jodo") {
        if (g <= 0) { err = "Gross wazan likho"; return@FButton }
        if (g > g0 + 0.0005) { err = "Stock me itna wazan nahi hai (${Fmt.wt(g0)})"; return@FButton }
        val w = com.bharti.pro.data.OrderWarn.check(inv.str("name"), purity, silver, net * rt, mk, mkType, mkVal.toDoubleOrNull() ?: 0.0)
        if (w.isEmpty()) jodo() else warn = w
    }
}
