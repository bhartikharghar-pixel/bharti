package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.OldMetalWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.jsFixed
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun t3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
private fun nm(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
private fun toast(ctx: android.content.Context, m: String) = android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show()

@Composable
private fun LockAsk2(rl: OfficeWriter.DayLock?, cl: Writer.Lock?, onNo: () -> Unit, onYes: () -> Unit) {
    AlertDialog(onDismissRequest = onNo,
        confirmButton = { TextButton(onYes) { Text("Haan, agle din", color = C.Ink) } },
        dismissButton = { TextButton(onNo) { Text("Nahi", color = C.Red) } },
        title = { Text("Din lock hai") },
        text = { Text(listOfNotNull(rl?.let { "${it.why}\nEntry ${Fmt.date(it.target.toString())} par." }, cl?.let { "${it.why}\nCashbook entry ${Fmt.date(it.target.toString())} par." }).joinToString("\n\n")) },
        containerColor = C.Card)
}

/** Grahak se seedha purana sona / chaandi kharido (oldgold.html Buy) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OldBuySheet(metal0: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    var metal by remember { mutableStateOf(metal0) }
    var cust by remember { mutableStateOf<Doc?>(null) }
    var cq by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    val pl = OldMetalWriter.purities(metal, rates)
    var purity by remember { mutableStateOf(if (metal0 == "Gold") "22K" else "Silver") }
    var touch by remember { mutableStateOf("") }
    var gross by remember { mutableStateOf("") }
    var stone by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var rateEdited by remember { mutableStateOf(false) }
    var exch by remember { mutableStateOf("100") }
    var amt by remember { mutableStateOf("") }
    var amtEdited by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf("Cash") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<OfficeWriter.DayLock?, Writer.Lock?>?>(null) }
    val pct = pl.firstOrNull { it.first == purity }?.second
    val tv = touch.toDoubleOrNull() ?: 0.0
    val auto = OldMetalWriter.buyRate(metal, purity, pct, tv, rates)
    val rv = if (rateEdited) rate.toDoubleOrNull() ?: 0.0 else auto
    val net = Math.max(0.0, (gross.toDoubleOrNull() ?: 0.0) - (stone.toDoubleOrNull() ?: 0.0))
    val calc = Math.round(jsFixed(net, 3) * rv * ((exch.toDoubleOrNull() ?: 100.0) / 100)).toDouble()
    val total = if (amtEdited) amt.toDoubleOrNull() ?: 0.0 else calc

    fun save(rl: OfficeWriter.DayLock?, cl: Writer.Lock?) {
        val c = cust ?: return
        busy = true; err = null
        scope.launch {
            try {
                var pv = purity
                if (metal == "Silver") { val preset = if (purity.contains("92.5")) 92.5 else (pct ?: 0.0); if (preset != tv) pv = "Silver ${nm(tv)}%" }
                val cid: Any = c.str("id").toLongOrNull() ?: c.str("id")
                OldMetalWriter.buy(metal, cid, c.str("name"), desc.trim(), pv, if (metal == "Silver") tv else 0.0, gross.toDoubleOrNull() ?: 0.0, stone.toDoubleOrNull() ?: 0.0, rv, total, mode, cl, rl)
                toast(ctx, "Kharid darj ho gayi"); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { (rl, cl) -> LockAsk2(rl, cl, { ask = null }) { ask = null; save(rl, cl) } }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Purana ${if (metal == "Silver") "chaandi" else "sona"} kharido", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Seg(listOf("Gold", "Silver"), metal, { metal = it; purity = if (it == "Gold") "22K" else "Silver"; touch = ""; rateEdited = false; amtEdited = false })
            Spacer(Modifier.height(8.dp))
            val c = cust
            if (c != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("✓ ${c.str("name")}  ${c.str("mobile")}", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
            } else {
                SearchBox(cq, { cq = it }, "Grahak ka naam ya mobile")
                val q = cq.trim().lowercase()
                if (q.length >= 2) custs.docs.filter { it.str("name").lowercase().contains(q) || it.str("mobile").contains(q) }.take(6).forEach { r ->
                    Text("${r.str("name")}  ${r.str("mobile")}", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { cust = r; cq = "" }.padding(vertical = 7.dp))
                }
                Text("Naya grahak → Customers page", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(8.dp))
            FField(desc, { desc = it }, "Saaman (jaise Purani chain)")
            Spacer(Modifier.height(8.dp))
            FChips(pl.map { it.first }, purity, scroll = true) { p ->
                purity = p; rateEdited = false; amtEdited = false
                if (metal == "Silver") touch = if (p.contains("92.5")) "92.5" else pl.firstOrNull { it.first == p }?.second?.let { nm(it) } ?: ""
            }
            if (metal == "Silver") { Spacer(Modifier.height(6.dp)); FField(touch, { touch = it; rateEdited = false; amtEdited = false }, "Touch % (zaroori)", number = true) }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(gross, { gross = it; amtEdited = false }, "Gross g", Modifier.weight(1f), number = true)
                FField(stone, { stone = it; amtEdited = false }, "Stone g", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(if (rateEdited) rate else nm(auto), { rate = it; rateEdited = true; amtEdited = false }, "Bhav ₹/g (5% kam)", Modifier.weight(1f), number = true, prefix = "₹")
                FField(exch, { exch = it; amtEdited = false }, "Exchange %", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(6.dp))
            Text("Net ${t3(net)} g", color = C.Text2, style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FField(if (amtEdited) amt else nm(calc), { amt = it; amtEdited = true }, "Kul rakam ₹", Modifier.weight(1f), number = true, prefix = "₹")
                Column(Modifier.weight(1f)) { FChips(listOf("Cash", "UPI", "Bank Transfer"), mode, scroll = true) { mode = it } }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Kharid save karo  •  ${Fmt.rs(total)}", busy = busy) {
                err = null
                when {
                    cust == null -> err = "Pehle grahak chuniye"
                    metal == "Silver" && (tv <= 0 || tv > 100) -> err = "Chaandi ki shuddhta (touch %) daalein"
                    desc.isBlank() || jsFixed(net, 3) <= 0 || total <= 0 -> err = "Saaman, wazan aur rakam bhariye"
                    else -> {
                        busy = true
                        scope.launch {
                            val rl = try { OfficeWriter.recordLock() } catch (_: Exception) { null }
                            val cl = try { Writer.checkLock() } catch (_: Exception) { null }
                            busy = false
                            if (rl != null || cl != null) ask = rl to cl else save(null, null)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/** Refinery: box se bhejo, bar aaya, tounch report (oldgold.html melt pipeline) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeltSheet(metal0: String, box: OldMetalWriter.Box, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val og by remember { Repo.live("old_gold") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var metal by remember { mutableStateOf(metal0) }
    var tab by remember { mutableStateOf("Bhejo") }
    var sendWt by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Doc?>(null) }
    var gross by remember { mutableStateOf("") }; var cut by remember { mutableStateOf("0") }
    var charges by remember { mutableStateOf("0") }; var instant by remember { mutableStateOf(false) }; var pur by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<OfficeWriter.DayLock?, Writer.Lock?>?>(null) }
    var pending by remember { mutableStateOf<(suspend (OfficeWriter.DayLock?, Writer.Lock?) -> String)?>(null) }
    val avail = if (metal == "Silver") box.silver else box.gold
    val jobs = og.docs.filter { it.str("type") == "MELT" && it.str("metal") == metal && it.str("status") != "COMPLETED" }

    fun run(rl: OfficeWriter.DayLock?, cl: Writer.Lock?, f: suspend (OfficeWriter.DayLock?, Writer.Lock?) -> String) {
        busy = true; err = null
        scope.launch {
            try { toast(ctx, f(rl, cl)); job = null; gross = ""; cut = "0"; charges = "0"; pur = ""; instant = false; sendWt = "" }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    fun go(needRec: Boolean, needCash: Boolean, f: suspend (OfficeWriter.DayLock?, Writer.Lock?) -> String) {
        busy = true
        scope.launch {
            val rl = if (needRec) try { OfficeWriter.recordLock() } catch (_: Exception) { null } else null
            val cl = if (needCash) try { Writer.checkLock() } catch (_: Exception) { null } else null
            busy = false
            if (rl != null || cl != null) { pending = f; ask = rl to cl } else run(null, null, f)
        }
    }
    ask?.let { (rl, cl) -> LockAsk2(rl, cl, { ask = null }) { ask = null; pending?.let { run(rl, cl, it) } } }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Refinery (Tighal)", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Seg(listOf("Gold", "Silver"), metal, { metal = it; job = null })
            Spacer(Modifier.height(8.dp))
            Seg(listOf("Bhejo", "Chalu kaam (${jobs.size})"), if (tab == "Bhejo") "Bhejo" else "Chalu kaam (${jobs.size})", { tab = if (it == "Bhejo") "Bhejo" else "Chalu"; job = null })
            Spacer(Modifier.height(10.dp))
            if (tab == "Bhejo") {
                Text("Box me abhi: ${t3(avail)} g", color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FField(sendWt, { sendWt = it }, "Refinery bhejna g", number = true)
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(10.dp))
                FButton("Refinery bhejo (box se nikalega)", busy = busy) {
                    err = null
                    val w = sendWt.toDoubleOrNull() ?: 0.0
                    if (w <= 0) err = "Sahi wazan bhariye" else if (w > avail) err = "Box me itna maal nahi hai"
                    else go(true, false) { rl, _ -> OldMetalWriter.meltSend(metal, w, avail, rl); "${t3(w)} g refinery bheja" }
                }
            } else {
                val j = job
                if (j == null) {
                    if (jobs.isEmpty()) Text("Refinery me koi chalu kaam nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    jobs.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Batch #${r.str("batchNo").ifEmpty { r.str("id") }} (${Fmt.date(r["date"])})", color = C.Text, style = MaterialTheme.typography.bodyMedium)
                                Text("Bheja ${nm(QuickDay.pf(r["sentWt"]))} g • ${r.str("status")}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(if (r.str("status") == "SENT") "Bar aaya" else "Tounch bharo", color = Color.White, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (r.str("status") == "SENT") Color(0xFFEF6C00) else Color(0xFF0288D1)).press { job = r; err = null }.padding(horizontal = 10.dp, vertical = 7.dp))
                        }
                    }
                } else if (j.str("status") == "SENT") {
                    val sent = QuickDay.pf(j["sentWt"])
                    Text("Bar aaya: Batch #${j.str("batchNo").ifEmpty { j.str("id") }} (bheja ${nm(sent)} g)", color = Color(0xFFEF6C00), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FField(gross, { gross = it }, "Kul bar aaya g", Modifier.weight(1f), number = true)
                        FField(cut, { cut = it }, "Lab ke liye kata g", Modifier.weight(1f), number = true)
                    }
                    val g = gross.toDoubleOrNull() ?: 0.0; val ct = cut.toDoubleOrNull() ?: 0.0
                    if (g > 0) Text("Ghaat ${t3(sent - g)} g • Stock me bar ${t3(Math.max(0.0, g - ct))} g", color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(6.dp))
                    FField(charges, { charges = it }, "Refinery kharcha ₹ (Cash)", number = true, prefix = "₹")
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(instant, { instant = it }); Text("Tounch report aa gayi?", color = C.Text, style = MaterialTheme.typography.bodyMedium) }
                    if (instant) FField(pur, { pur = it }, "Purity / Touch %", number = true)
                    err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                    Spacer(Modifier.height(10.dp))
                    FButton("Bar stock me daalo", busy = busy) {
                        err = null
                        val ch = charges.toDoubleOrNull() ?: 0.0
                        val p = if (instant) (pur.toDoubleOrNull() ?: 0.0) else null
                        when {
                            g <= 0 -> err = "Kul aaya wazan bhariye"
                            ct >= g -> err = "Kata tukda aaye wazan ke barabar ya zyada nahi ho sakta"
                            g > sent -> err = "Aaya wazan bheje se zyada nahi ho sakta"
                            p != null && (p <= 0 || p > 100) -> err = "Sahi purity % bhariye"
                            else -> go(false, ch > 0) { _, cl -> "Bar ${OldMetalWriter.meltReceive(j, g, ct, ch, p, cl)} stock me aa gaya" }
                        }
                    }
                    Text("← Wapas", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp).press { job = null })
                } else {
                    Text("Tounch report: Batch #${j.str("batchNo").ifEmpty { j.str("id") }}", color = Color(0xFF0288D1), style = MaterialTheme.typography.titleSmall)
                    Text("Bar ${t3(QuickDay.pf(j["returnWt"]) - QuickDay.pf(j["cutWt"]))} g stock me hai, purity bharo", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    FField(pur, { pur = it }, "Final touch / purity %", number = true)
                    err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                    Spacer(Modifier.height(10.dp))
                    FButton("Purity lagao", busy = busy) {
                        err = null
                        val p = pur.toDoubleOrNull() ?: 0.0
                        if (p <= 0 || p > 100) err = "Sahi purity % bhariye"
                        else go(false, false) { _, _ -> OldMetalWriter.tounch(j, p, inv.docs); "Purity lag gayi" }
                    }
                    Text("← Wapas", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp).press { job = null })
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
