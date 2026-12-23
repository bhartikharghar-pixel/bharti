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
import com.bharti.pro.data.KaiLine
import com.bharti.pro.data.LooseKey
import com.bharti.pro.data.ParchiTag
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
import java.util.Locale

/**
 * v112: Ek parchi, kai line. Har line: product / box, wazan, purity, touch, wastage %, making ₹/g.
 * Bhav fix: (fine × bhav) + making = ₹ ; bhav fix nahi: fine gram + making.
 * GST aur paisa diya poori parchi par, line me baant kar (KaiLine.plan). Andar har line ki alag purchase, ek parchiId ke saath.
 * Photo parchi (📷) bhi yahin khulti hai (PurchaseSlip.pending).
 */
@Suppress("UNCHECKED_CAST")
@Composable
fun KaiLineScreen(nav: Nav) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val pre = remember { PurchaseSlip.pending.also { PurchaseSlip.pending = null } }
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val cmV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val prodV by remember { Repo.setting("silver_products") }.collectAsStateWithLifecycle()
    val pbV by remember { Repo.setting("product_box") }.collectAsStateWithLifecycle()
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val gc = (gcV as? List<*>)?.map { it.toString() }; val sc = (scV as? List<*>)?.map { it.toString() }
    val cm = cmV as? Map<String, Any?>
    val products = (prodV as? List<*>).orEmpty().map { it.toString() }

    var merch by remember { mutableStateOf<Doc?>(null) }
    var mq by remember { mutableStateOf("") }
    var matched by remember { mutableStateOf(false) }
    var newM by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(pre?.date ?: LocalDate.now()) }
    var metal by remember { mutableStateOf(if (pre?.silver != false) "Silver" else "Gold") }
    var fixed by remember { mutableStateOf(true) }
    var rate by remember { mutableStateOf(if ((pre?.ratePerG ?: 0.0) > 0) QuickDay.js(pre!!.ratePerG) else "") }
    var billNo by remember { mutableStateOf("") }
    var gstOn by remember { mutableStateOf(false) }
    var gstPct by remember { mutableStateOf("3") }
    var cash by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf(true) }

    class L {
        var prod by mutableStateOf(""); var cat by mutableStateOf<String?>(null); var purity by mutableStateOf("")
        var touch by mutableStateOf(""); var wast by mutableStateOf(""); var wt by mutableStateOf(""); var mpg by mutableStateOf("")
        var pcs by mutableStateOf("1"); var saved by mutableStateOf<String?>(null)
        var pw by mutableStateOf("") // v140: tag wale box me har piece ka wazan
        val w get() = wt.toDoubleOrNull() ?: 0.0
    }
    val lines = remember { mutableStateListOf<L>() }
    var frozen by remember { mutableStateOf<Pair<String, List<KaiLine.Out>>?>(null) } // pehli baar dabane par: parchiId + baanta hua hisaab (v140: iske baad hisaab ke khaane band)
    val cats = PurchaseWriter.categories(metal, gc, sc)
    val purs = PurchaseWriter.purities(metal, rates)
    fun blank(from: L? = null) = L().also { n ->
        n.purity = from?.purity ?: purs.firstOrNull().orEmpty(); n.touch = from?.touch ?: ""; n.wast = from?.wast ?: ""; n.mpg = from?.mpg ?: ""
    }
    LaunchedEffect(purs.size) {
        if (lines.isEmpty()) {
            if (pre != null && pre.lines.isNotEmpty()) pre.lines.forEach { s ->
                lines.add(blank().also { n ->
                    n.wt = if (s.weight > 0) QuickDay.js(s.weight) else ""; n.mpg = if (s.makingPerG > 0) QuickDay.js(s.makingPerG) else ""
                    n.pcs = if (s.pieces > 0) s.pieces.toString() else "1"; n.touch = "100"
                    n.prod = products.firstOrNull { p -> s.name.contains(p, true) }.orEmpty()
                    n.cat = PurchaseSlip.categoryFor(s.box, cats)
                })
            }
            lines.add(blank(lines.lastOrNull()))
        }
    }
    LaunchedEffect(mer.docs.size) { if (pre != null && !matched && mer.docs.isNotEmpty()) { matched = true; merch = PurchaseSlip.matchMerchant(pre, mer.docs) } }
    // Aakhri line bharte hi neeche nayi khaali line
    LaunchedEffect(lines.lastOrNull()?.wt, frozen == null) { val l = lines.lastOrNull(); if (frozen == null && l != null && l.wt.isNotBlank() && l.saved == null) lines.add(blank(l)) } // v140: pehle Save ke baad nayi line nahi

    val silver = metal == "Silver"
    val r = rate.toDoubleOrNull() ?: 0.0
    val touchOf = { l: L -> l.touch.toDoubleOrNull()?.takeIf { it > 0 } ?: PurchaseWriter.defaultTouch(l.purity, rates) }
    val boxOf = { l: L -> l.cat ?: if (silver && l.prod.isNotBlank()) SilverPick.boxFor(l.prod, inv.docs, pbV as? Map<*, *>) else null }
    val tagged = { l: L -> boxOf(l)?.let { PurchaseWriter.categoryMode(it, cm, gc, sc) != "bulk" } == true } // v140: alag tag wala box
    val pcsOf = { l: L -> (l.pcs.toIntOrNull() ?: 1).coerceAtLeast(1) }
    val filled = lines.filter { it.w > 0 }
    val plan = KaiLine.plan(filled.map { KaiLine.In(it.w, touchOf(it), it.wast.toDoubleOrNull() ?: 0.0, it.mpg.toDoubleOrNull() ?: 0.0, silver) },
        !fixed, r, gstOn, gstPct.toDoubleOrNull() ?: 0.0, cash.toDoubleOrNull() ?: 0.0, bank.toDoubleOrNull() ?: 0.0)
    var mkSaved by remember { mutableStateOf<String?>(null) } // v124: Bhav fix nahi ka making line
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockAsk by remember { mutableStateOf<PurchaseWriter.Locks?>(null) }
    val wheres = remember { mutableStateListOf<LooseKey.Where>() }
    var showWhere by remember { mutableStateOf(false) }
    if (showWhere) PurchaseWhereDialog(wheres.toList(), silver, nav) { showWhere = false; nav.back() }
    val g3 = { v: Double -> String.format(Locale.US, "%.3f", v) }

    fun saveAll(lk: PurchaseWriter.Locks) {
        val m = merch ?: return
        val todo = lines.filter { it.w > 0 }
        val (pid, outs) = frozen ?: (ParchiTag.newId() to plan).also { frozen = it }
        busy = true; err = null
        scope.launch {
            try {
                todo.forEachIndexed { i, l ->
                    if (l.saved != null) return@forEachIndexed
                    val o = outs.getOrNull(i) ?: return@forEachIndexed
                    val cat = boxOf(l) ?: "MIX"
                    val mode = PurchaseWriter.categoryMode(cat, cm, gc, sc)
                    // v140: tag wale box me har piece ka alag tag (har piece ka wazan)
                    val pws = if (mode != "bulk" && pcsOf(l) > 1 && stock) com.bharti.pro.data.PurchaseEditGuard.pieces(l.pw) else listOf(l.w)
                    val n = if (mode == "bulk" || !stock) pcsOf(l) else pws.size // v141: sirf parchi me stock nahi, piece ka wazan nahi chahiye
                    LooseKey.last = null
                    LooseKey.product = if (silver) l.prod else ""
                    ParchiTag.next = ParchiTag.Tag(pid, pid.takeLast(6), !stock, if (fixed && gstOn) o.gst else null)
                    l.saved = PurchaseWriter.save(PurchaseWriter.In(m, metal, if (fixed) "Fixed" else "Unfixed", date.toString(), billNo.trim(), cat,
                        l.prod, l.purity, QuickDay.js(touchOf(l)), "", n, l.w, 0.0, pws, pws.map { 0.0 }, l.wast.toDoubleOrNull() ?: 0.0, "pct",
                        r, false, o.making, 0.0, fixed && gstOn, gstPct.toDoubleOrNull() ?: 0.0, 0.0, if (fixed) o.bill else 0.0,
                        o.cash, o.bank, 0.0, mode), rates, lk)
                    LooseKey.last?.let { wheres += it }
                    if (silver && l.prod.isNotBlank() && stock) SilverPick.remember(l.prod, cat)
                }
                // v124: Bhav fix nahi: making ka paisa ek alag line (Fixed, bina wazan / stock) se vyapari ke paise khaate me
                val mk = Math.round(outs.sumOf { it.making }).toDouble()
                if (!fixed && mk > 0 && mkSaved == null) {
                    LooseKey.last = null; LooseKey.product = ""
                    ParchiTag.next = ParchiTag.Tag(pid, pid.takeLast(6), true, null, makingOnly = true)
                    mkSaved = PurchaseWriter.save(PurchaseWriter.In(m, metal, "Fixed", date.toString(), billNo.trim(), "Making (Bhav fix nahi)",
                        "", todo.firstOrNull()?.purity ?: "", "", "", 1, 0.0, 0.0, listOf(0.0), listOf(0.0), 0.0, "pct",
                        0.0, false, mk, 0.0, false, 0.0, 0.0, mk, 0.0, 0.0, 0.0, "bulk"), rates, lk)
                }
                android.widget.Toast.makeText(ctx, "✅ Parchi save: ${todo.size} line (${todo.joinToString { it.saved ?: "" }})", android.widget.Toast.LENGTH_LONG).show()
                if (stock && wheres.isNotEmpty()) showWhere = true else nav.back()
            } catch (e: Exception) {
                ParchiTag.next = null
                err = (if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e)) +
                    (if (todo.any { it.saved != null }) "\n\nJo ✓ line ho gayi wo save hain; dobara dabane par sirf bachi line save hongi (isi parchi me)." else "")
            } finally { busy = false }
        }
    }

    lockAsk?.let { l ->
        AlertDialog(onDismissRequest = { lockAsk = null }, containerColor = C.Card, title = { Text("Din lock hai") },
            text = { Text("${l.rec?.why ?: l.cash?.let { "Cash ka din lock hai" } ?: ""}\nParchi ${l.rec?.target?.let { Fmt.date(it.toString()) } ?: "agle din"} ki date par darj hogi.") },
            confirmButton = { TextButton({ lockAsk = null; saveAll(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ lockAsk = null }) { Text("Nahi", color = C.Red) } })
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Nayi Parchi", "Ek parchi, kai line", onBack = nav::back)
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Glass(Modifier.fillMaxWidth()) {
                    if (pre != null) Text("Parchi par: ${pre.vendor.ifBlank { "?" }}" + (if (pre.mobile.isNotBlank()) " • ${pre.mobile}" else ""), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    FLabel("Vyapari")
                    val m = merch
                    if (m != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("✓ " + m.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (frozen == null) Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { merch = null })
                    } else {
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
                        if (frozen == null) DateBtn("Tareekh", date, { date = it }, Modifier.weight(1f))
                        else Column(Modifier.weight(1f)) { FLabel("Tareekh"); Text(Fmt.date(date.toString()), color = C.Text, style = MaterialTheme.typography.bodyMedium) }
                        Column(Modifier.weight(1f)) { FLabel("Bill no (parchi)"); FField(billNo, { billNo = it }, "—", enabled = frozen == null) }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (frozen == null) FChips(listOf("Chaandi", "Sona"), if (silver) "Chaandi" else "Sona") {
                        metal = if (it == "Chaandi") "Silver" else "Gold"
                        val ps = PurchaseWriter.purities(metal, rates)
                        lines.forEach { l -> l.purity = ps.firstOrNull().orEmpty(); l.cat = null; l.prod = "" }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (frozen == null) FChips(listOf("Bhav fix", "Bhav fix nahi"), if (fixed) "Bhav fix" else "Bhav fix nahi") { fixed = it == "Bhav fix" }
                    else Text(if (fixed) "Bhav fix" else "Bhav fix nahi", color = C.Text, style = MaterialTheme.typography.titleSmall)
                    if (fixed) {
                        Spacer(Modifier.height(6.dp))
                        FLabel(if (silver) "Bhav ₹ / gram (fine)" else "Bhav ₹ / gram (24K fine)")
                        FField(rate, { rate = it }, QuickDay.js(PurchaseWriter.autoRate(purs.firstOrNull().orEmpty(), false, rates)), number = true, enabled = frozen == null)
                    }
                }

                if (frozen != null && lines.any { it.w > 0 && it.saved == null }) Text("Hisaab pakka ho gaya hai: ab sirf bachi line ka product / box badal sakte ho, phir dobara save dabao. Wazan ya bhav badalna ho to jo line ✓ ho gayi unhe Purchase list se hatao aur nayi parchi banao.",
                    color = C.Orange, style = MaterialTheme.typography.bodySmall) // v140
                lines.forEachIndexed { i, l ->
                    val last = i == lines.lastIndex && l.wt.isBlank()
                    if (frozen != null && l.w <= 0) return@forEachIndexed // v140
                    Glass(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (l.saved != null) "✓ Line ${i + 1} • ${l.saved}" else if (last) "Nayi line" else "Line ${i + 1}",
                                color = if (l.saved != null) C.Green else C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (l.saved == null && !last && frozen == null) Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { lines.removeAt(i) })
                        }
                        if (l.saved == null) {
                            if (silver && products.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                FChips(listOf("—") + products, l.prod.ifBlank { "—" }, scroll = true) { p -> l.prod = if (p == "—") "" else p; l.cat = null }
                            }
                            Spacer(Modifier.height(4.dp))
                            val auto = boxOf(l)
                            FChips(cats, l.cat ?: auto ?: "", scroll = true) { l.cat = it }
                            if (silver && l.prod.isNotBlank() && l.cat == null) Text(if (auto != null) "Box na chuno to \"$auto\" (sabse kam maal wala)" else "\"${l.prod}\" naya product: ek baar box chuno",
                                color = if (auto != null) C.Text3 else C.Orange, style = MaterialTheme.typography.labelSmall)
                            if (frozen == null) {
                            Spacer(Modifier.height(4.dp))
                            FChips(purs, l.purity, scroll = true) { l.purity = it; l.touch = "" }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FField(l.wt, { l.wt = it }, "Wazan g", Modifier.weight(1.2f), number = true)
                                FField(l.touch, { l.touch = it }, "Touch " + QuickDay.js(PurchaseWriter.defaultTouch(l.purity, rates)), Modifier.weight(1f), number = true)
                                FField(l.wast, { l.wast = it }, "Wastage %", Modifier.weight(1f), number = true)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FField(l.mpg, { l.mpg = it }, "Making ₹/g", Modifier.weight(1f), number = true)
                                FField(l.pcs, { l.pcs = it }, "Piece", Modifier.weight(1f), digitsOnly = true)
                            }
                            } else Text("${l.purity} • ${g3(l.w)} g • touch ${QuickDay.js(touchOf(l))} • wastage ${l.wast.ifBlank { "0" }}% • making ₹${l.mpg.ifBlank { "0" }}/g • ${pcsOf(l)} piece",
                                color = C.Text2, style = MaterialTheme.typography.bodySmall)
                            if (tagged(l) && pcsOf(l) > 1 && stock) { // v140: har piece ka alag tag (v141: sirf parchi me nahi)
                                Spacer(Modifier.height(6.dp))
                                FField(l.pw, { l.pw = it }, "Har piece ka wazan (jaise 4.1, 3.9)", number = false)
                                val sum = com.bharti.pro.data.PurchaseEditGuard.pieces(l.pw).sum()
                                Text("Is box me har piece ka alag tag banega. Jod ${g3(sum)} g, line ${g3(l.w)} g", color = if (Math.abs(sum - l.w) > 0.0015) C.Orange else C.Text3, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        val k = filled.indexOf(l)
                        plan.getOrNull(k)?.let { o ->
                            Spacer(Modifier.height(6.dp))
                            Text("Fine ${g3(o.fine)} g • making ${Fmt.rs(o.making)}" + if (fixed) " • ${Fmt.rs(o.bill)}" else "",
                                color = C.Text2, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Glass(Modifier.fillMaxWidth()) {
                    Text("Kul", color = C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Line2("Line", "${filled.size}")
                    Line2("Kul wazan", g3(plan.sumOf { it.net }) + " g")
                    Line2("Kul fine", g3(plan.sumOf { it.fine }) + " g")
                    Line2("Kul making", Fmt.rs(plan.sumOf { it.making }))
                    if (!fixed && plan.sumOf { it.making } > 0) Text("Making ka paisa vyapari ke paise khaate me alag line se judega (sona fine me).",
                        color = C.Text2, style = MaterialTheme.typography.labelSmall)
                    if (fixed) {
                        Spacer(Modifier.height(4.dp))
                        if (frozen == null) FChips(listOf("GST nahi", "GST"), if (gstOn) "GST" else "GST nahi") { gstOn = it == "GST" }
                        if (gstOn) { Spacer(Modifier.height(4.dp)); FField(gstPct, { gstPct = it }, "GST %", number = true, enabled = frozen == null) }
                        if (gstOn) Line2("GST", Fmt.rs(plan.sumOf { it.gst }))
                        Line2("Kul paisa", Fmt.rs(plan.sumOf { it.bill }), bold = true)
                    }
                    Spacer(Modifier.height(6.dp))
                    FLabel(if (fixed) "Paisa diya" else "Advance diya (zaroori nahi)")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FField(cash, { cash = it }, "Cash ₹", Modifier.weight(1f), number = true, enabled = frozen == null)
                        FField(bank, { bank = it }, "Bank ₹", Modifier.weight(1f), number = true, enabled = frozen == null)
                    }
                    if (fixed) Line2("Udhari (baaki)", Fmt.rs(plan.sumOf { it.bill } - (cash.toDoubleOrNull() ?: 0.0) - (bank.toDoubleOrNull() ?: 0.0)), C.Red)
                    Spacer(Modifier.height(6.dp))
                    FChips(listOf("📦 Stock me jama", "🧾 Sirf parchi"), if (stock) "📦 Stock me jama" else "🧾 Sirf parchi") { if (frozen == null) stock = it.startsWith("📦") }
                    if (!stock) Text("Maal pehle se stock me hai: sirf vyapari ka hisaab judega, stock nahi badhega.", color = C.Orange, style = MaterialTheme.typography.labelSmall)
                }

                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
                FButton("Parchi save karo (${filled.count { it.saved == null }} line)", busy = busy) {
                    err = null
                    val todo = lines.filter { it.w > 0 && it.saved == null }
                    when {
                        merch == null -> err = "Vyapari chuno"
                        fixed && r <= 0 -> err = "Bhav daalo"
                        todo.isEmpty() && filled.isEmpty() -> err = "Kam se kam ek line ka wazan daalo"
                        todo.any { boxOf(it) == null } -> err = "Har line ka box (category) chuno"
                        todo.any { it.purity.isBlank() } -> err = "Har line ki purity chuno"
                        stock && todo.any { tagged(it) && pcsOf(it) > 1 && com.bharti.pro.data.PurchaseEditGuard.piecesErr(lines.indexOf(it) + 1, pcsOf(it), it.w, it.pw) != null } -> // v140
                            err = todo.firstNotNullOf { if (tagged(it) && pcsOf(it) > 1) com.bharti.pro.data.PurchaseEditGuard.piecesErr(lines.indexOf(it) + 1, pcsOf(it), it.w, it.pw) else null }
                        else -> {
                            busy = true
                            scope.launch {
                                val paid = (cash.toDoubleOrNull() ?: 0.0) + (bank.toDoubleOrNull() ?: 0.0)
                                val lk = try { PurchaseWriter.locks(date, paid > 0) } catch (_: Exception) { PurchaseWriter.Locks(null, null) }
                                busy = false
                                if (lk.rec != null || lk.cash != null) lockAsk = lk else saveAll(lk)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
