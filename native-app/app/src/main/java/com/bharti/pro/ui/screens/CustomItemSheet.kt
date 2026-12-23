package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.BillWriter
import com.bharti.pro.data.CartLine
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.jsFixed
import com.bharti.pro.ui.theme.C
import org.json.JSONArray
import org.json.JSONObject

/** sales.html "Custom item" (stock me nahi wala maal): addManualToCart / autoFillManualRate hubahu */
object CustomItem {
    const val CUSTOM_PCT = "Custom %"

    fun purities(metal: String, rates: Map<*, *>?): List<String> {
        val base = if (metal == "Gold") listOf("22K", "18K", "24K") else listOf("Silver", "Silver 92.5%")
        val cp = (rates?.get(if (metal == "Gold") "customPurities" else "customSilverPurities") as? List<*>)
            ?.filter { com.bharti.pro.data.CatSetup.shown(it) }?.mapNotNull { (it as? Map<*, *>)?.get("name")?.toString() } ?: emptyList()
        return (base + cp + CUSTOM_PCT).distinct()
    }

    /** autoFillManualRate: ₹/g, toFixed(2) */
    fun rate(metal: String, purity: String, customPct: Double, rates: Map<*, *>?): Double {
        val r24 = anyNum(rates?.get("rate24k")); val r22 = anyNum(rates?.get("rate22k")); val r18 = anyNum(rates?.get("rate18k"))
        val pureGold = r24 / 10; val pureSilver = anyNum(rates?.get("rateSilver")) / 1000
        val pure = if (metal == "Silver") pureSilver else pureGold
        val r = when {
            purity == CUSTOM_PCT -> if (customPct > 0) pure * (customPct / 100) else 0.0
            purity == "22K" -> r22 / 10
            purity == "24K" -> pureGold
            purity == "18K" -> (if (r18 != 0.0) r18 else r22 * 0.82) / 10
            purity == "Silver" -> pureSilver
            else -> {
                val cp = (rates?.get(if (metal == "Silver") "customSilverPurities" else "customPurities") as? List<*>)
                    ?.mapNotNull { it as? Map<*, *> }?.firstOrNull { it["name"]?.toString() == purity }
                if (cp != null) pure * (anyNum(cp["pct"]) / 100) else pure * BillWriter.purityFactor(purity, rates)
            }
        }
        return if (r > 0) jsFixed(r, 2) else 0.0
    }

    /** smMakingOk: salesman 12% (chaandi 25%) se kam making nahi */
    fun salesmanMakingMsg(net: Double, rate: Double, mkVal: Double, mkType: String, purity: String, silver: Boolean): String? {
        val p = purity.uppercase()
        if (Regex("24K|99\\.?[0-9]|FINE|999").containsMatchIn(p)) return null
        val minPct = if (silver) 25 else 12
        val metal = net * rate
        val amt = when (mkType) { "pct" -> metal * mkVal / 100; "gm" -> net * mkVal; else -> mkVal }
        if (amt + 1 >= metal * minPct / 100) return null
        return "Making $minPct% se kam nahi kar sakte (kam se kam ${Fmt.rs(Math.round(metal * minPct / 100).toDouble())}). Kam karni ho to malik se bill banwayein."
    }

    // rememberCustomItem: pichhle custom item ke naam (is phone par)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("bj_custom_items", Context.MODE_PRIVATE)
    fun recent(ctx: Context): List<Triple<String, String, String>> = try {
        val a = JSONArray(prefs(ctx).getString("recent", "[]"))
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Triple(it.optString("name"), it.optString("metal"), it.optString("purity")) }.filter { it.first.isNotBlank() }
    } catch (_: Exception) { emptyList() }
    fun save(ctx: Context, name: String, metal: String, purity: String) {
        val l = recent(ctx).filter { !it.first.equals(name, true) }
        val a = JSONArray().put(JSONObject().put("name", name).put("metal", metal).put("purity", purity))
        l.take(39).forEach { a.put(JSONObject().put("name", it.first).put("metal", it.second).put("purity", it.third)) }
        prefs(ctx).edit().putString("recent", a.toString()).apply()
    }

    fun line(metal: String, name: String, purity: String, gross: Double, stone: Double, rate: Double, mkType: String, mkVal: Double, gstPct: Double): CartLine {
        val id = "manual_" + System.currentTimeMillis() + "_" + (Math.random() * 1000).toInt()
        val item: Map<String, Any?> = mapOf("id" to id, "barcode" to "CUSTOM", "category" to name, "purity" to purity, "metal" to metal, "huid" to "")
        return CartLine.make(item, gross, stone, 1, rate, mkType, mkVal, gstPct)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomItemSheet(rates: Map<*, *>?, gstDefault: Double, sm: Boolean, onAdd: (CartLine) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var metal by remember { mutableStateOf("") } // pehle Sona ya Chaandi chunna hai
    var name by remember { mutableStateOf("") }
    var purity by remember { mutableStateOf("22K") }
    var customPct by remember { mutableStateOf("") }
    var gross by remember { mutableStateOf("") }; var stone by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var mkType by remember { mutableStateOf("pct") }; var mkVal by remember { mutableStateOf("12") }
    var gst by remember { mutableStateOf(if (gstDefault % 1.0 == 0.0) gstDefault.toLong().toString() else gstDefault.toString()) }
    var err by remember { mutableStateOf<String?>(null) }
    val recent = remember { CustomItem.recent(ctx) }

    LaunchedEffect(metal) {
        if (metal.isEmpty()) return@LaunchedEffect
        purity = if (metal == "Gold") "22K" else "Silver"; customPct = ""; mkType = "pct"; mkVal = if (metal == "Silver") "25" else "12"
    }
    LaunchedEffect(metal, purity, customPct, rates) {
        if (metal.isEmpty()) return@LaunchedEffect
        val r = CustomItem.rate(metal, purity, customPct.toDoubleOrNull() ?: 0.0, rates)
        rate = if (r > 0) (if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()) else ""
    }

    val g = gross.toDoubleOrNull() ?: 0.0; val st = stone.toDoubleOrNull() ?: 0.0
    val net = Math.max(0.0, g - st)
    val rt = rate.toDoubleOrNull() ?: 0.0; val mv = mkVal.toDoubleOrNull() ?: 0.0; val gp = gst.toDoubleOrNull() ?: 0.0
    val pur = if (purity == CustomItem.CUSTOM_PCT) (customPct.toDoubleOrNull()?.let { (if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()) + "%" } ?: "") else purity
    val line = CustomItem.line(metal.ifEmpty { "Gold" }, name.trim(), pur, g, st, rt, mkType, mv, gp)

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Custom item", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Text("Jo maal stock me chadha nahi hai, seedha bill me", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            FChips(listOf("Sona", "Chaandi"), when (metal) { "Gold" -> "Sona"; "Silver" -> "Chaandi"; else -> "" }) { metal = if (it == "Sona") "Gold" else "Silver" }
            if (metal.isEmpty()) {
                Text("Pehle Sona ya Chaandi chuno", color = C.GoldDeep, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 10.dp))
                Spacer(Modifier.height(16.dp)); return@Column
            }
            Spacer(Modifier.height(10.dp))
            val mine = recent.filter { it.second == metal }.take(8)
            if (mine.isNotEmpty()) {
                FChips(mine.map { it.first }, mine.firstOrNull { it.first.equals(name.trim(), true) }?.first ?: "", scroll = true) { nm ->
                    name = nm
                    mine.firstOrNull { it.first == nm }?.third?.let { p ->
                        if (p in CustomItem.purities(metal, rates)) purity = p
                        else p.removeSuffix("%").toDoubleOrNull()?.let { pct -> purity = CustomItem.CUSTOM_PCT; customPct = if (pct % 1.0 == 0.0) pct.toLong().toString() else pct.toString() }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            FField(name, { name = it }, if (metal == "Silver") "Naam (jaise Payal, Bichhiya)" else "Naam (jaise Ring, Tops)")
            Spacer(Modifier.height(8.dp))
            FChips(CustomItem.purities(metal, rates), purity, scroll = true) { purity = it }
            if (purity == CustomItem.CUSTOM_PCT) {
                Spacer(Modifier.height(8.dp))
                FField(customPct, { customPct = it }, "Purity % (jaise 85, 91.6, 70)", number = true)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Gross (g)"); FField(gross, { gross = it }, "0.000", number = true) }
                Column(Modifier.weight(1f)) { FLabel("Stone (g)"); FField(stone, { stone = it }, "0", number = true) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Bhav ₹/g"); FField(rate, { rate = it }, "Rate", number = true, enabled = !sm) }
                Column(Modifier.weight(1f)) { FLabel("GST %"); FField(gst, { gst = it }, "3", number = true, enabled = !sm) }
            }
            Spacer(Modifier.height(8.dp))
            FLabel("Making")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1.3f)) {
                    FChips(listOf("%", "₹/g", "₹ Kul"), when (mkType) { "pct" -> "%"; "gm" -> "₹/g"; else -> "₹ Kul" }) { mkType = when (it) { "%" -> "pct"; "₹/g" -> "gm"; else -> "flat" } }
                }
                Column(Modifier.weight(1f)) { FField(mkVal, { mkVal = it }, "12", number = true) }
            }
            Spacer(Modifier.height(10.dp))
            Line2("Net wazan", gram3(net))
            Line2(if (metal == "Silver") "Chaandi" else "Sona", Fmt.rs(line.goldValue))
            Line2("Making", Fmt.rs(line.makingAmount))
            Line2("GST", Fmt.rs(line.gstAmount))
            Line2("Total", Fmt.rs(line.total), C.GoldDeep, bold = true)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(10.dp))
            FButton("Bill me daalo  •  ${Fmt.rs(line.total)}") {
                val pct = customPct.toDoubleOrNull() ?: 0.0
                err = when {
                    name.isBlank() -> "Custom item ka naam likho"
                    net <= 0 -> "Net wazan 0 se zyada chahiye"
                    purity == CustomItem.CUSTOM_PCT && (pct <= 0 || pct > 100) -> "Custom purity % sahi daalo (1 se 100)"
                    rt <= 0 -> "Sahi bhav daalo"
                    sm -> CustomItem.salesmanMakingMsg(net, rt, mv, mkType, pur, metal == "Silver")
                    else -> null
                }
                if (err == null) { CustomItem.save(ctx, name.trim(), metal, pur); onAdd(line) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
