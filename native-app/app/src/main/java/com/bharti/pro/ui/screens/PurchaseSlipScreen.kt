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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.PurchaseSlip
import com.bharti.pro.data.PurchaseWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 📷 Vyapari ki parchi → har box (category) ki alag Fixed purchase, PurchaseWriter.save (savePurchase hubahu) se */
@Suppress("UNCHECKED_CAST")
@Composable
fun PurchaseSlipScreen(nav: Nav) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val pre = remember { PurchaseSlip.pending.also { PurchaseSlip.pending = null } }
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val invP by remember { Repo.live("inventory") }.collectAsStateWithLifecycle() // v103
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val cmV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val gc = (gcV as? List<*>)?.map { it.toString() }; val sc = (scV as? List<*>)?.map { it.toString() }
    val cm = cmV as? Map<String, Any?>
    if (pre == null) { ScreenBg { Column(Modifier.fillMaxSize()) { TopBar("Parchi se Purchase", null, onBack = nav::back); Text("Parchi nahi mili. 📷 Slip se dobara photo lo.", color = C.Text2, modifier = Modifier.padding(16.dp)) } }; return }

    var merch by remember { mutableStateOf<Doc?>(null) }
    var mq by remember { mutableStateOf("") }
    var matched by remember { mutableStateOf(false) }
    var newM by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(pre.date ?: LocalDate.now()) }
    var metal by remember { mutableStateOf(if (pre.silver) "Silver" else "Gold") }
    var purity by remember { mutableStateOf(if (pre.silver) "Silver" else "24K") }
    var touch by remember { mutableStateOf("100") }
    var rate by remember { mutableStateOf(if (pre.ratePerG > 0) QuickDay.js(pre.ratePerG) else "") }
    class L(src: PurchaseSlip.Line) {
        var name by mutableStateOf(src.name); var wt by mutableStateOf(if (src.weight > 0) QuickDay.js(src.weight) else "")
        var mpg by mutableStateOf(if (src.makingPerG > 0) QuickDay.js(src.makingPerG) else ""); var cat by mutableStateOf<String?>(null); var prod by mutableStateOf("")
        var pcs by mutableStateOf(if (src.pieces > 0) src.pieces.toString() else "1"); val box = src.box; val code = src.code
        var saved by mutableStateOf<String?>(null)
        val w get() = wt.toDoubleOrNull() ?: 0.0
        val making get() = Math.round(w * (mpg.toDoubleOrNull() ?: 0.0) * 100) / 100.0
    }
    val lines = remember { mutableStateListOf<L>().also { l -> pre.lines.forEach { l.add(L(it)) } } }
    val hidV by remember { Repo.setting(com.bharti.pro.data.CatHide.KEY) }.collectAsStateWithLifecycle() // v175
    val cats = com.bharti.pro.data.CatHide.shown(metal, PurchaseWriter.categories(metal, gc, sc), hidV)
    LaunchedEffect(mer.docs.size) { if (!matched && mer.docs.isNotEmpty()) { matched = true; merch = PurchaseSlip.matchMerchant(pre, mer.docs) } }
    LaunchedEffect(cats.size, metal) { lines.forEach { l -> if (l.cat == null || l.cat !in cats) l.cat = PurchaseSlip.categoryFor(l.box, cats) } }

    val r = rate.toDoubleOrNull() ?: 0.0
    val tv = touch.toDoubleOrNull() ?: 100.0
    val tot = lines.filter { it.saved == null }.sumOf { PurchaseWriter.calc(it.w, 0.0, tv, 0.0, true, 0.0, false, r, false, metal == "Silver", it.making, 0.0, false, 0.0, 0.0).bill }
    val savedTot = lines.filter { it.saved != null }.sumOf { PurchaseWriter.calc(it.w, 0.0, tv, 0.0, true, 0.0, false, r, false, metal == "Silver", it.making, 0.0, false, 0.0, 0.0).bill }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockAsk by remember { mutableStateOf<PurchaseWriter.Locks?>(null) }
    val wheres = remember { mutableStateListOf<com.bharti.pro.data.LooseKey.Where>() } // v101
    var showWhere by remember { mutableStateOf(false) }
    if (showWhere) PurchaseWhereDialog(wheres.toList(), metal == "Silver", nav) { showWhere = false; nav.back() }

    fun saveAll(lk: PurchaseWriter.Locks) {
        val m = merch ?: return
        busy = true; err = null
        scope.launch {
            try {
                for (l in lines) {
                    if (l.saved != null) continue
                    val cat = l.cat ?: "MIX"
                    val mode = PurchaseWriter.categoryMode(cat, cm, gc, sc)
                    val n = if (mode == "bulk") (l.pcs.toIntOrNull() ?: 1).coerceAtLeast(1) else 1
                    com.bharti.pro.data.LooseKey.last = null
                    com.bharti.pro.data.LooseKey.product = if (metal == "Silver") l.prod else "" // v103
                    l.saved = PurchaseWriter.save(PurchaseWriter.In(m, metal, "Fixed", date.toString(), "", cat, l.name.trim(), purity, touch, l.code, n,
                        l.w, 0.0, listOf(l.w), listOf(0.0), 0.0, "pct", r, false, l.making, 0.0, false, 3.0, 0.0, 0.0, 0.0, 0.0, 0.0, mode), rates, lk)
                    com.bharti.pro.data.LooseKey.last?.let { wheres += it }
                    if (metal == "Silver") SilverPick.remember(l.prod, cat) // v103
                }
                android.widget.Toast.makeText(ctx, "✅ ${lines.size} purchase save ho gayi: ${lines.joinToString { it.saved ?: "" }}", android.widget.Toast.LENGTH_LONG).show()
                showWhere = true
            } catch (e: Exception) {
                err = (if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e)) +
                    (if (lines.any { it.saved != null }) "\n\nJo ✓ ho gayi wo save hain; dobara dabane par sirf bachi hui save hongi." else "")
            } finally { busy = false }
        }
    }

    lockAsk?.let { l ->
        AlertDialog(onDismissRequest = { lockAsk = null }, containerColor = C.Card, title = { Text("Din lock hai") },
            text = { Text("${l.rec?.why}\nPurchase ${l.rec?.target?.let { Fmt.date(it.toString()) }} ki date par darj hongi.") },
            confirmButton = { TextButton({ lockAsk = null; saveAll(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ lockAsk = null }) { Text("Nahi", color = C.Red) } })
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Parchi se Purchase", "Har box ki alag purchase banegi", onBack = nav::back)
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Glass(Modifier.fillMaxWidth()) {
                    Text("Parchi par: ${pre.vendor.ifBlank { "?" }}" + (if (pre.mobile.isNotBlank()) " • ${pre.mobile}" else ""), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    FLabel("Vyapari")
                    val m = merch
                    if (m != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("✓ " + m.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { merch = null })
                    } else {
                        Text("Vyapari apne aap nahi mila — chuno ya naya banao", color = C.Red, style = MaterialTheme.typography.bodySmall)
                        SearchBox(mq, { mq = it }, "Vyapari ka naam")
                        val q = mq.trim().lowercase()
                        mer.docs.filter { q.isEmpty() || it.str("name").lowercase().contains(q) || it.str("mobile").contains(q) }.sortedBy { it.str("name").lowercase() }.take(if (q.isEmpty()) 6 else 15).forEach { x ->
                            Text(x.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { merch = x; mq = "" }.padding(vertical = 7.dp))
                        }
                        Text("+ Naya vyapari", color = C.Blue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { newM = true }.padding(vertical = 4.dp))
                        if (newM) NewMerchantSheet(nav, { newM = false }) { _, nm -> mq = nm }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        DateBtn("Tareekh", date, { date = it }, Modifier.weight(1f))
                        Column(Modifier.weight(1f)) { FLabel(if (metal == "Silver") "Bhav ₹ / gram" else "Bhav ₹ / gram (24K)"); FField(rate, { rate = it }, "0", number = true) }
                    }
                    Spacer(Modifier.height(8.dp))
                    FChips(listOf("Chaandi", "Sona"), if (metal == "Silver") "Chaandi" else "Sona") { metal = if (it == "Chaandi") "Silver" else "Gold"; purity = if (metal == "Silver") "Silver" else "24K" }
                    Spacer(Modifier.height(6.dp))
                    FChips(PurchaseWriter.purities(metal, rates), purity, scroll = true) { purity = it }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        FField(touch, { touch = it }, "Touch %", Modifier.weight(1f), number = true)
                        Text("Parchi me wazan × bhav seedha laga hai, isliye touch 100 rakha hai", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(2f))
                    }
                }

                lines.forEachIndexed { k, l ->
                    Glass(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${k + 1}. " + l.name.ifBlank { "Item" } + (if (l.box.isNotEmpty()) "  • Box ${l.box}" else ""), color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (l.saved != null) Text("✓ ${l.saved}", color = C.Green, style = MaterialTheme.typography.labelLarge)
                            else Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { lines.removeAt(k) })
                        }
                        if (l.saved == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                FField(l.name, { l.name = it }, "Naam", Modifier.weight(1.2f))
                                FField(l.wt, { l.wt = it }, "Wazan g", Modifier.weight(1f), number = true)
                                FField(l.mpg, { l.mpg = it }, "Majduri ₹/g", Modifier.weight(1f), number = true)
                            }
                            Spacer(Modifier.height(6.dp))
                            if (metal == "Silver") { SilverProductChips(l.prod, invP.docs) { p, box -> l.prod = p; if (box != null) l.cat = box }; Spacer(Modifier.height(4.dp)) } // v103
                            val cur = l.cat
                            if (cur == null) Text(if (l.box.isNotEmpty()) "\"Box ${l.box}\" wali category nahi mili — neeche chuno" else "Category (box) chuno", color = C.Red, style = MaterialTheme.typography.bodySmall)
                            PurchaseCatDrop(cats, cur ?: "", invP.docs) { l.cat = it } // v166
                            val mode = PurchaseWriter.categoryMode(cur ?: "MIX", cm, gc, sc)
                            if (mode == "bulk") Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                                Text("Nag (pata ho to)", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                FField(l.pcs, { l.pcs = it }, "1", Modifier.weight(1f), digitsOnly = true)
                            } else Text("Is category me har piece ka alag barcode banta hai: ye poora wazan ek tag par jayega", color = C.Orange, style = MaterialTheme.typography.labelSmall)
                        }
                        val c = PurchaseWriter.calc(l.w, 0.0, tv, 0.0, true, 0.0, false, r, false, metal == "Silver", l.making, 0.0, false, 0.0, 0.0)
                        Text("${QuickDay.js(l.w)} g × ₹${QuickDay.js(r)} = ${Fmt.rs(Math.round(c.fine * r).toDouble())}  + majduri ${Fmt.rs(l.making)}  = ${Fmt.rs(c.bill)}",
                            color = C.GoldDeep, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    }
                }

                Glass(Modifier.fillMaxWidth()) {
                    val all = tot + savedTot
                    Line2("Kul wazan", "${QuickDay.js(Math.round(lines.sumOf { it.w } * 1000) / 1000.0)} g")
                    Line2("Kul majduri", Fmt.rs(lines.sumOf { it.making }))
                    Line2("Kul (sab purchase)", Fmt.rs(all), bold = true)
                    if (pre.grand > 0) {
                        val diff = all - pre.grand
                        Text(if (Math.abs(diff) < 1.5) "✓ Parchi ke total ${Fmt.rs(pre.grand)} se milta hai" else "⚠️ Parchi par ${Fmt.rs(pre.grand)} likha hai — farak ${Fmt.rs(Math.abs(diff))}. Wazan / majduri / bhav dekh lo.",
                            color = if (Math.abs(diff) < 1.5) C.Green else C.Red, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Paisa abhi nahi kata: poori rakam vyapari ke khaate me 'Dena' ho jayegi. Abhi diya ho to Vyapari page se \"Paisa Diya\" karo.", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                }
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
                FButton("Sab save karo (${lines.count { it.saved == null }} purchase)", busy = busy) {
                    err = null
                    when {
                        merch == null -> err = "Vyapari chuno"
                        r <= 0 -> err = "Bhav daalo"
                        lines.isEmpty() -> err = "Koi line nahi"
                        lines.any { it.saved == null && it.w <= 0 } -> err = "Har line ka wazan daalo"
                        lines.any { it.saved == null && it.cat == null } -> err = "Har line ki category (box) chuno"
                        else -> {
                            busy = true
                            scope.launch {
                                val lk = try { PurchaseWriter.locks(date, false) } catch (_: Exception) { PurchaseWriter.Locks(null, null) }
                                busy = false
                                if (lk.rec != null) lockAsk = lk else saveAll(lk)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
