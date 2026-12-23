package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.PurchaseWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.bharti.pro.data.list

private fun f3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
private fun jsNumStr(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

@Composable
private fun PRow(k: String, v: String, col: Color = C.Text, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(v, color = col, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

/** purchases.html "New Purchase" (photo / edit → website) */
@Suppress("UNCHECKED_CAST")
@Composable
fun NewPurchaseScreen(nav: Nav, editId: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val cmV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val gc = (gcV as? List<*>)?.map { it.toString() }
    val sc = (scV as? List<*>)?.map { it.toString() }
    val cm = cmV as? Map<String, Any?>

    var merch by remember { mutableStateOf<Doc?>(null) }
    var newM by remember { mutableStateOf(false) }
    var mq by remember { mutableStateOf("") }
    var metal by remember { mutableStateOf("Gold") }
    var type by remember { mutableStateOf("Fixed") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var billNo by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("MIX") }
    var subCat by remember { mutableStateOf("") }
    var prod by remember { mutableStateOf("") } // v103: chaandi product
    var purity by remember { mutableStateOf("22K") }
    var touch by remember { mutableStateOf("91.66") }
    var mark by remember { mutableStateOf("") }
    var pieces by remember { mutableStateOf("1") }
    var gross by remember { mutableStateOf("") }
    var stone by remember { mutableStateOf("0") }
    val pg = remember { mutableStateListOf<String>() }
    val ps = remember { mutableStateListOf<String>() }
    var wast by remember { mutableStateOf("0") }
    var wastPct by remember { mutableStateOf(true) }
    var base995 by remember { mutableStateOf(false) }
    var rate by remember { mutableStateOf("") }
    var making by remember { mutableStateOf("0") }
    var other by remember { mutableStateOf("0") }
    var gstOn by remember { mutableStateOf(false) }
    var gstPct by remember { mutableStateOf("3") }
    var slipAmt by remember { mutableStateOf("") }
    var slipFine by remember { mutableStateOf("") }
    var cash by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var disc by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<PurchaseWriter.Locks?>(null) }
    var rateInit by remember { mutableStateOf(false) }
    var slipAuto by remember { mutableStateOf<String?>(null) } // v140: kai line ki line: parchi ₹ tabhi tak jab tak hisaab na badle
    var slipNote by remember { mutableStateOf(false) }
    var warnAsk by remember { mutableStateOf(false) } // v140: edit par loose chetawani
    var warnOk by remember { mutableStateOf(false) }

    fun refillRate() { rate = jsNumStr(PurchaseWriter.autoRate(purity, base995, rates)) }
    LaunchedEffect(ratesV) { if (!rateInit && ratesV != null && editId == null) { rateInit = true; refillRate() } }
    // ---- Edit: purani purchase se bharo (editPurchase jaisa) ----
    val purchL by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val editDoc = editId?.let { id -> purchL.docs.firstOrNull { it.str("_docId") == id } }
    var filled by remember { mutableStateOf(editId == null) }
    LaunchedEffect(editDoc != null, mer.docs.size, ratesV != null) {
        val p = editDoc
        if (!filled && p != null && mer.docs.isNotEmpty() && ratesV != null) {
            filled = true; rateInit = true
            val iv = p.list("itemDetails").firstOrNull() ?: emptyMap()
            val pur0 = iv.str("purity").ifEmpty { p.str("purity") }
            val sv = p["metal"] == "Silver" || PurchaseWriter.isSilver(pur0, rates)
            merch = mer.docs.firstOrNull { it.str("id") == p.str("merchantId") }
            date = com.bharti.pro.data.Fmt.day(p["date"]) ?: LocalDate.now()
            type = p.str("type").ifEmpty { "Fixed" }
            billNo = p.str("billNo")
            gstOn = p["isGstBill"] == true
            gstPct = jsNumStr(QuickDay.pf(p["gstPct"]).takeIf { it != 0.0 } ?: 3.0)
            metal = if (sv) "Silver" else "Gold"
            cat = p.str("category").ifEmpty { "MIX" }
            prod = inv.docs.firstOrNull { it.str("id") == iv.str("id") }?.str("product") ?: "" // v103
            if (iv.str("name").isNotEmpty() && iv.str("name") != iv.str("category")) subCat = iv.str("name").replace(Regex("\\s+\\d+$"), "").trim()
            pieces = (QuickDay.pf(p["totalPieces"]).toInt().takeIf { it > 0 } ?: 1).toString()
            purity = pur0
            touch = jsNumStr(QuickDay.pf(p["touchPct"]).takeIf { it != 0.0 } ?: QuickDay.pf(iv["touchPct"]).takeIf { it != 0.0 } ?: PurchaseWriter.defaultTouch(pur0, rates))
            gross = if (QuickDay.pf(p["totalWeight"]) != 0.0) jsNumStr(QuickDay.pf(p["totalWeight"])) else ""
            stone = jsNumStr(QuickDay.pf(p["totalStoneWeight"]))
            mark = iv.str("mark")
            wast = jsNumStr(QuickDay.pf(p["wastageVal"]))
            wastPct = p.str("wastageMode").ifEmpty { "pct" } == "pct"
            base995 = p.str("rateBase") == "99.5"
            rate = if (base995 && com.bharti.pro.data.truthy(p["rateEntered"])) jsNumStr(QuickDay.pf(p["rateEntered"])) else if (com.bharti.pro.data.truthy(iv["rate"])) jsNumStr(QuickDay.pf(iv["rate"])) else ""
            making = jsNumStr(QuickDay.pf(p["totalMaking"])); other = jsNumStr(QuickDay.pf(p["totalOther"]))
            cash = if (p.containsKey("paidCash") && p["paidCash"] != null) jsNumStr(QuickDay.pf(p["paidCash"])) else if (p.str("paymentMode") == "Cash") jsNumStr(QuickDay.pf(p["paidAmount"])) else ""
            bank = if (p.containsKey("paidBank") && p["paidBank"] != null) jsNumStr(QuickDay.pf(p["paidBank"])) else if (p.str("paymentMode") != "Cash") jsNumStr(QuickDay.pf(p["paidAmount"])) else ""
            if (QuickDay.pf(p["merchantSlipFineWt"]) > 0) slipFine = jsNumStr(QuickDay.pf(p["merchantSlipFineWt"]))
            disc = if (QuickDay.pf(p["discountAmount"]) > 0) jsNumStr(QuickDay.pf(p["discountAmount"])) else ""
            slipAmt = if (QuickDay.pf(p["merchantSlipAmount"]) > 0) jsNumStr(QuickDay.pf(p["merchantSlipAmount"])) else ""
            if (com.bharti.pro.data.PurchaseEditGuard.isParchiLine(p) && slipAmt.isNotEmpty()) slipAuto = "" // v140: neeche key bharegi
            val k = pieces.toInt(); pg.clear(); ps.clear()
            val det = p.list("itemDetails")
            for (i in 0 until k) { pg.add(if (k > 1 && det.size == k) jsNumStr(QuickDay.pf(det[i]["grossWt"])) else ""); ps.add(if (k > 1 && det.size == k) jsNumStr(QuickDay.pf(det[i]["stoneWt"])) else "0") }
        }
    }

    // v140: kai line ki line: wazan / bhav / making / touch / wastage / GST badle to parchi ka purana ₹ hatao, naya hisaab bane
    val sKey = com.bharti.pro.data.PurchaseEditGuard.slipKey(gross, stone, rate, making, other, touch, wast, wastPct, pieces, gstOn, gstPct, pg.joinToString(","), purity, type)
    LaunchedEffect(sKey, filled) {
        val a = slipAuto ?: return@LaunchedEffect
        if (!filled) return@LaunchedEffect
        if (a.isEmpty()) slipAuto = sKey else if (a != sKey) { slipAmt = ""; slipAuto = null; slipNote = true }
    }
    val editWarn = editDoc?.let { com.bharti.pro.data.PurchaseEditGuard.editWarn(it, inv.docs) }
    // vyapari ka metal (Gold / Silver / Both)
    val allowed = when (merch?.str("category")) { "Gold" -> listOf("Gold"); "Silver" -> listOf("Silver"); else -> listOf("Gold", "Silver") }
    fun setMetal(mt: String) {
        metal = mt; cat = "MIX"
        purity = if (mt == "Gold") "22K" else "Silver 92.5%"
        touch = jsNumStr(PurchaseWriter.defaultTouch(purity, rates)); refillRate()
    }
    val silver = PurchaseWriter.isSilver(purity, rates)
    val mode = PurchaseWriter.categoryMode(cat, cm, gc, sc)
    val n = (pieces.toIntOrNull() ?: 1).coerceIn(1, 200)
    val multi = mode != "bulk" && n > 1
    val gTot = if (multi) pg.take(n).sumOf { it.toDoubleOrNull() ?: 0.0 }.let { if (it > 0) com.bharti.pro.data.jsFixed(it, 3) else 0.0 } else gross.toDoubleOrNull() ?: 0.0
    val sTot = if (multi) ps.take(n).sumOf { it.toDoubleOrNull() ?: 0.0 }.let { if (it > 0) com.bharti.pro.data.jsFixed(it, 3) else 0.0 } else stone.toDoubleOrNull() ?: 0.0
    val touchV = touch.toDoubleOrNull()?.takeIf { it >= 0 } ?: PurchaseWriter.defaultTouch(purity, rates)
    val unfixed = type == "Unfixed"
    val c = PurchaseWriter.calc(gTot, sTot, touchV, wast.toDoubleOrNull() ?: 0.0, wastPct, slipFine.toDoubleOrNull() ?: 0.0, unfixed,
        rate.toDoubleOrNull() ?: 0.0, base995, silver, making.toDoubleOrNull() ?: 0.0, other.toDoubleOrNull() ?: 0.0, gstOn, gstPct.toDoubleOrNull() ?: 0.0, slipAmt.toDoubleOrNull() ?: 0.0)
    val paidT = (cash.toDoubleOrNull() ?: 0.0) + (bank.toDoubleOrNull() ?: 0.0)
    val due = c.bill - (paidT + Math.max(0.0, disc.toDoubleOrNull() ?: 0.0))

    fun save(l: PurchaseWriter.Locks) {
        val m = merch ?: return
        busy = true; err = null
        scope.launch {
            try {
                com.bharti.pro.data.LooseKey.product = if (metal == "Silver") prod else "" // v103
                val no = PurchaseWriter.save(PurchaseWriter.In(m, metal, type, date.toString(), billNo.trim(), cat, subCat.trim(), purity, touch, mark.trim(), n,
                    gTot, sTot, pg.map { it.toDoubleOrNull() ?: 0.0 }, ps.map { it.toDoubleOrNull() ?: 0.0 }, wast.toDoubleOrNull() ?: 0.0, if (wastPct) "pct" else "gm",
                    rate.toDoubleOrNull() ?: 0.0, base995, making.toDoubleOrNull() ?: 0.0, other.toDoubleOrNull() ?: 0.0, gstOn, gstPct.toDoubleOrNull() ?: 0.0,
                    slipFine.toDoubleOrNull() ?: 0.0, slipAmt.toDoubleOrNull() ?: 0.0, cash.toDoubleOrNull() ?: 0.0, bank.toDoubleOrNull() ?: 0.0, disc.toDoubleOrNull() ?: 0.0, mode), rates, l, editDoc)
                if (metal == "Silver") SilverPick.remember(prod, cat) // v103
                android.widget.Toast.makeText(ctx, "$no save ho gayi", android.widget.Toast.LENGTH_LONG).show()
                nav.back()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { l ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; save(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") },
            text = { Text(listOfNotNull(l.rec?.let { "${it.why}\nPurchase ${Fmt.date(it.target.toString())} ki date par." }, l.cash?.let { "${it.why}\nCashbook entry ${Fmt.date(it.target.toString())} par." }).joinToString("\n\n")) },
            containerColor = C.Card)
    }

    fun goSave() {
        busy = true
        scope.launch {
            val l = try { PurchaseWriter.locks(date, paidT > 0) } catch (_: Exception) { PurchaseWriter.Locks(null, null) }
            busy = false
            if (l.rec != null || l.cash != null) ask = l else save(l)
        }
    }
    if (warnAsk) AlertDialog(onDismissRequest = { warnAsk = false }, containerColor = C.Card, title = { Text("Dhyan do") },
        text = { Text(editWarn ?: "") },
        confirmButton = { TextButton({ warnAsk = false; warnOk = true; goSave() }) { Text("Phir bhi save karo", color = C.Red) } },
        dismissButton = { TextButton({ warnAsk = false }) { Text("Ruko", color = C.Ink) } })

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(if (editId != null) "Purchase badlo" else "Nayi Purchase", if (editId != null) "PUR-" + (editDoc?.str("purchaseNo")?.ifEmpty { null } ?: editDoc?.str("id") ?: "") else "Vyapari se maal", onBack = nav::back) { if (editId == null) HeaderBtn(label = "📋 Kai line") { nav.go("kailine") } } // v112
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                editWarn?.let { Text(it, color = C.Orange, style = MaterialTheme.typography.bodySmall) } // v140
                if (slipNote) Text("Ye kai line parchi ki line hai. Hisaab badla, isliye parchi ka purana ₹ hata diya: kul naye wazan / bhav se bana hai.", color = C.Orange, style = MaterialTheme.typography.bodySmall)
                Glass(Modifier.fillMaxWidth()) {
                    FLabel("Vyapari")
                    val m = merch
                    if (m != null) {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("✓ " + m.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                val rb = QuickDay.pf(m["balance"]); val gb = QuickDay.pf(m["goldBalance"]); val sb = QuickDay.pf(m["silverBalance"])
                                Text((if (rb > 0) "₹${Fmt.rs(rb).removePrefix("₹")} Dena" else if (rb < 0) "₹${Fmt.rs(-rb).removePrefix("₹")} Adv" else "₹0") + " | Sona ${f3(gb)}g" + (if (sb != 0.0) " | Chaandi ${f3(sb)}g" else ""),
                                    color = C.Text2, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { merch = null })
                        }
                    } else {
                        SearchBox(mq, { mq = it }, "Vyapari ka naam")
                        val q = mq.trim().lowercase()
                        mer.docs.filter { q.isEmpty() || it.str("name").lowercase().contains(q) || it.str("mobile").contains(q) }.sortedBy { it.str("name").lowercase() }.take(if (q.isEmpty()) 8 else 20).forEach { r ->
                            Row(Modifier.fillMaxWidth().press {
                                merch = r; mq = ""
                                val al = when (r.str("category")) { "Gold" -> listOf("Gold"); "Silver" -> listOf("Silver"); else -> listOf("Gold", "Silver") }
                                if (metal !in al) setMetal(al[0])
                            }.padding(vertical = 7.dp)) {
                                Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(r.str("category").ifBlank { "Both" }, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("+ Naya vyapari", color = C.Blue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { newM = true }.padding(vertical = 4.dp))
                        if (newM) NewMerchantSheet(nav, { newM = false }) { _, nm -> mq = nm }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DateBtn("Tareekh", date, { date = it }, Modifier.width(160.dp))
                        FField(billNo, { billNo = it }, "Bill no (optional)", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Seg(listOf("Fixed (₹)", "Unfixed (maal baaki)"), if (unfixed) "Unfixed (maal baaki)" else "Fixed (₹)", { type = if (it.startsWith("Fixed")) "Fixed" else "Unfixed" })
                }

                Glass(Modifier.fillMaxWidth()) {
                    if (allowed.size > 1) { FChips(listOf("Sona", "Chaandi"), if (metal == "Gold") "Sona" else "Chaandi") { setMetal(if (it == "Sona") "Gold" else "Silver") }; Spacer(Modifier.height(8.dp)) }
                    if (metal == "Silver") { SilverProductChips(prod, inv.docs) { p, box -> prod = p; if (box != null) cat = box }; Spacer(Modifier.height(8.dp)) } // v103
                    FLabel("Category")
                    val cats = PurchaseWriter.categories(metal, gc, sc)
                    FChips(cats.map { if (it == "MIX") "MIX maal" else it }, if (cat == "MIX") "MIX maal" else cat, scroll = true) { cat = if (it == "MIX maal") "MIX" else it }
                    Text(if (mode == "bulk") "Bulk / Loose stock (ek LOOSE tag me judega)" else "Har piece ka alag barcode", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.height(8.dp))
                    val names = remember(inv.docs, cat) {
                        inv.docs.filter { it.str("category") == cat && it.str("name").isNotEmpty() && !it.str("name").lowercase().contains("loose") && !it.str("name").lowercase().contains("mix") }
                            .map { it.str("name").replace(Regex("\\s+\\d+$"), "").trim() }.distinct()
                    }
                    FField(subCat, { subCat = it }, "Naam / design (optional)")
                    val sq = subCat.trim().lowercase()
                    if (sq.isNotEmpty()) names.filter { it.lowercase().contains(sq) && it.lowercase() != sq }.take(4).forEach { nm ->
                        Text(nm, color = C.Blue, style = MaterialTheme.typography.bodySmall, modifier = Modifier.press { subCat = nm }.padding(vertical = 4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    FLabel("Purity")
                    val pl = PurchaseWriter.purities(metal, rates)
                    FChips(pl, purity, scroll = true) { purity = it; touch = jsNumStr(PurchaseWriter.defaultTouch(it, rates)); refillRate() }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FField(touch, { touch = it }, "Touch %", Modifier.weight(1f), number = true)
                        FField(mark, { mark = it }, "Mark (optional)", Modifier.weight(1f))
                    }
                }

                Glass(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FField(pieces, { v -> pieces = v; val k = (v.toIntOrNull() ?: 1).coerceIn(1, 200); while (pg.size < k) { pg.add(""); ps.add("0") }; while (pg.size > k) { pg.removeAt(pg.size - 1); ps.removeAt(ps.size - 1) } }, "Pcs", Modifier.weight(0.6f), digitsOnly = true)
                        if (!multi) {
                            FField(gross, { gross = it }, "Gross wazan g", Modifier.weight(1.2f), number = true)
                            FField(stone, { stone = it }, "Stone g", Modifier.weight(1f), number = true)
                        } else Text("Kul: ${f3(gTot)} g (stone ${f3(sTot)})", color = C.Ink, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(2.2f).padding(top = 14.dp))
                    }
                    if (multi) {
                        Spacer(Modifier.height(6.dp))
                        Text("Har piece ka wazan:", color = C.Red, style = MaterialTheme.typography.labelMedium)
                        for (i in 0 until minOf(n, pg.size)) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Pc ${i + 1}", color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(44.dp))
                            FField(pg[i], { pg[i] = it }, "Gross", Modifier.weight(1f), number = true)
                            FField(ps[i], { ps[i] = it }, "Stone", Modifier.weight(1f), number = true)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FField(wast, { wast = it }, "Wastage", Modifier.weight(1f), number = true)
                        Column(Modifier.width(150.dp)) { FChips(listOf("% Net", "Gram"), if (wastPct) "% Net" else "Gram") { wastPct = it == "% Net" } }
                    }
                    Spacer(Modifier.height(8.dp))
                    PRow("Net", "${f3(c.net)} g"); PRow("Shuddh (touch ${jsNumStr(touchV)}%)", "${f3(c.pure)} g"); PRow("Fine (wastage ke saath)", "${f3(c.fine)} g", C.GoldDeep, true)
                    Spacer(Modifier.height(4.dp))
                    FField(slipFine, { slipFine = it }, "Vyapari ki parchi ka fine (alag ho to)", number = true)
                }

                if (!unfixed) Glass(Modifier.fillMaxWidth()) {
                    if (!silver) { Seg(listOf("100 ka bhav", "99.5 ka bhav"), if (base995) "99.5 ka bhav" else "100 ka bhav", {
                        val nb = it.startsWith("99.5")
                        if (nb != base995) {
                            val r = rate.toDoubleOrNull() ?: 0.0
                            val today = QuickDay.pf(rates["rate24k"]) / 10
                            if (r == 0.0 || (today != 0.0 && Math.abs(r - (if (base995) today * 0.995 else today)) < 0.6)) { if (today != 0.0) rate = jsNumStr(com.bharti.pro.data.jsFixed(if (nb) today * 0.995 else today, 2)) }
                            base995 = nb
                        }
                    }); Spacer(Modifier.height(6.dp)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FField(rate, { rate = it }, if (silver) "Chaandi bhav ₹/g" else "Sona bhav ₹/g", Modifier.weight(1f), number = true, prefix = "₹")
                        FField(making, { making = it }, "Making ₹", Modifier.weight(1f), number = true, prefix = "₹")
                    }
                    val rv = rate.toDoubleOrNull() ?: 0.0
                    if (!silver && rv > 0) Text(if (base995) "99.5 ka ₹${jsNumStr(rv)} = 100 ka ₹${Math.round(rv / 0.995)}" else "100 ka ₹${jsNumStr(rv)} = 99.5 ka ₹${Math.round(rv * 0.995)}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FField(other, { other = it }, "Other ₹", Modifier.weight(1f), number = true, prefix = "₹")
                        Column(Modifier.weight(1f)) { FChips(listOf("GST nahi", "GST"), if (gstOn) "GST" else "GST nahi") { gstOn = it == "GST" } }
                    }
                    if (gstOn) { Spacer(Modifier.height(6.dp)); FField(gstPct, { gstPct = it }, "GST %", number = true) }
                    Spacer(Modifier.height(6.dp))
                    FField(slipAmt, { slipAmt = it }, "Vyapari ki parchi ka total ₹ (alag ho to)", number = true, prefix = "₹")
                    val sa = Math.round(slipAmt.toDoubleOrNull() ?: 0.0)
                    if (sa > 0) { val d = sa - c.system; Text("App: ${Fmt.rs(c.system)} · Parchi: ${Fmt.rs(sa.toDouble())} · Farak ${if (d >= 0) "+" else "−"}${Fmt.rs(Math.abs(d))}", color = C.Text3, style = MaterialTheme.typography.labelSmall) }
                    Spacer(Modifier.height(6.dp))
                    if (gstOn) PRow("GST", Fmt.rs(c.gst))
                    PRow("Kul bill", Fmt.rs(c.bill), C.Ink, true)
                }

                Glass(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FField(cash, { cash = it }, if (unfixed) "Advance Cash ₹" else "Cash diya ₹", Modifier.weight(1f), number = true, prefix = "₹")
                        FField(bank, { bank = it }, if (unfixed) "Advance Bank/UPI ₹" else "Bank/UPI diya ₹", Modifier.weight(1f), number = true, prefix = "₹")
                    }
                    if (!unfixed) {
                        Spacer(Modifier.height(6.dp))
                        FField(disc, { disc = it }, "Vyapari ne chhoda (discount) ₹", number = true, prefix = "₹")
                        Spacer(Modifier.height(6.dp))
                        PRow("Baaki (vyapari ko dena)", Fmt.rs(due), if (due > 0) C.Red else C.Green, true)
                    } else PRow("Vyapari ke khaate me fine judega", "${f3(c.effFine)} g", C.GoldDeep, true)
                }

                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
                FButton("Purchase save karo", busy = busy) {
                    err = null
                    if (merch == null) { err = "Vyapari chuniye"; return@FButton }
                    if (gTot <= 0) { err = "Sahi wazan bhariye"; return@FButton }
                    if (!unfixed && (rate.toDoubleOrNull() ?: 0.0) <= 0) { err = "Fixed purchase ke liye sahi bhav bhariye"; return@FButton }
                    if (editWarn != null && !warnOk) { warnAsk = true; return@FButton } // v140
                    goSave()
                }
                Text("Photo, badlav aur tag print: save ke baad Purchase me parchi kholkar.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
