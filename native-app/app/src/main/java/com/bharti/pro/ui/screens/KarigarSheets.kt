package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.bharti.pro.data.KarigarWriter
import com.bharti.pro.data.OrderWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.util.Locale

private fun f3(v: Double) = String.format(Locale.US, "%.3f", v)

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.Ink, checkedThumbColor = C.Gold))
    }
}

// ============================ KARIGAR KO DO ============================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignSheet(o: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val ords by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val og by remember { Repo.live("old_gold") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val isChange0 = o.str("status") == "in_progress" || o.str("status") == "with_karigar"
    val its = o.list("orderItems")
    val cIdx = remember(o) { KarigarWriter.customIdx(o) }
    val showPick = !isChange0 && cIdx.size >= 2
    // renderAssignPick: pehle sona wale item tick (sona na ho to chandi)
    val picked = remember { mutableStateListOf<Int>().also { l -> val anyGold = cIdx.any { !KarigarWriter.itemIsSilver(its[it]) }; l.addAll(cIdx.filter { KarigarWriter.itemIsSilver(its[it]) == !anyGold }) } }
    val silver = if (isChange0) KarigarWriter.isSilverOrder(o)
        else if (showPick && picked.isNotEmpty()) KarigarWriter.itemIsSilver(its[picked[0]])
        else o.list("orderItems").firstOrNull { KarigarWriter.isCustom(it) }?.let { KarigarWriter.itemIsSilver(it) } ?: false
    val dh = if (silver) "chandi" else "sona"
    fun stonesNow() = KarigarWriter.defaultStones(o, if (showPick) picked.toList().sorted() else null)
    val st0 = remember { stonesNow() }

    val isChange = o.str("status") == "in_progress" || o.str("status") == "with_karigar"
    var k by remember { mutableStateOf<Doc?>(null) }
    var kPicked by remember { mutableStateOf(false) }
    if (isChange && !kPicked && ms.docs.isNotEmpty()) { kPicked = true; k = ms.docs.firstOrNull { it.str("id") == o.str("merchantId") } }
    var askChange by remember { mutableStateOf<KarigarWriter.Locks?>(null) }
    var kq by remember { mutableStateOf("") }
    var sGiven by remember { mutableStateOf(st0?.get("given") == true) }
    var sDesc by remember { mutableStateOf(st0?.get("desc")?.toString() ?: "") }
    var sPcs by remember { mutableStateOf(st0?.get("pcs")?.toString()?.takeIf { it != "0" } ?: "") }
    var sWt by remember { mutableStateOf(st0?.get("wt")?.let { anyNum(it) }?.takeIf { it > 0 }?.let { OrderWriter.jsNum(it).toString() } ?: "") }
    var sUnit by remember { mutableStateOf(st0?.get("unit")?.toString() ?: "g") }
    // v125: item ka chunaav badle to stone bhi badle (haath se badla ho to nahi)
    fun stoneBox() = listOf(sGiven, sDesc, sPcs, sWt, sUnit)
    var stAuto by remember { mutableStateOf(stoneBox()) }
    fun refillStones() {
        if (stoneBox() != stAuto) return
        val st = stonesNow()
        sGiven = st?.get("given") == true; sDesc = st?.get("desc")?.toString() ?: ""; sPcs = st?.get("pcs")?.toString()?.takeIf { it != "0" } ?: ""
        sWt = st?.get("wt")?.let { anyNum(it) }?.takeIf { it > 0 }?.let { OrderWriter.jsNum(it).toString() } ?: ""; sUnit = st?.get("unit")?.toString() ?: "g"
        stAuto = stoneBox()
    }
    var note by remember { mutableStateOf(o.str("karigarNote")) }
    var give by remember { mutableStateOf(false) }
    var src by remember { mutableStateOf("") }
    var gross by remember { mutableStateOf("") }
    var purity by remember { mutableStateOf(if (silver) "Silver 99.9" else "22K") }
    var customPct by remember { mutableStateOf("") }
    var lastSilver by remember { mutableStateOf(silver) }
    if (lastSilver != silver) { lastSilver = silver; purity = if (silver) "Silver 99.9" else "22K"; src = "" }
    var est by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockAsk by remember { mutableStateOf<KarigarWriter.Locks?>(null) }

    val box = remember(sales.docs, ords.docs, og.docs, rates) { KarigarWriter.oldGoldBox(sales.docs, ords.docs, og.docs, rates) }
    val srcs = remember(inv.docs, rates, silver) { KarigarWriter.sources(inv.docs, silver, rates) }
    val purs = (if (silver) OrderWriter.silverList(rates).map { it.first } else OrderWriter.goldPurities(rates)) + "Custom %"
    val pur = if (purity == "Custom %") customPct.toDoubleOrNull()?.takeIf { it > 0 }?.let { OrderWriter.jsNum(it).toString() + "%" } ?: "" else purity
    val g = gross.toDoubleOrNull() ?: 0.0
    val fine = if (pur.isNotEmpty()) g * OrderWriter.purityFactor(pur, rates) else 0.0

    fun doSave(l: KarigarWriter.Locks) {
        val kk = k ?: return
        busy = true; err = null
        scope.launch {
            try {
                val stn = KarigarWriter.Stones(sGiven, sDesc, sPcs.toIntOrNull() ?: 0, sWt.toDoubleOrNull() ?: 0.0, sUnit)
                val estV = if (give && src == "__oldgold") est.toDoubleOrNull()?.takeIf { it > 0 } else null
                if (isChange) KarigarWriter.change(o, rates, kk["id"] ?: kk.str("_docId"), stn, note, give, g, if (give) pur else "", if (give) src else "", estV, l)
                else {
                    val part = KarigarWriter.assign(o, rates, kk["id"] ?: kk.str("_docId"), stn, note, give, g, if (give) pur else "", if (give) src else "", estV, l,
                        if (showPick) picked.toList().sorted() else null, ords.docs)
                    OrderWa.ask.value = (part ?: o).let { d -> d.str("_docId").ifBlank { d.str("id") } } // v126: WhatsApp poocho
                    if (part != null) {
                        android.widget.Toast.makeText(ctx, "${part.str("invoiceNo")} karigar ko diya. Baaki item ${o.str("invoiceNo")} me hain - unhe bhi karigar ko dena.", android.widget.Toast.LENGTH_LONG).show()
                        onClose(); return@launch
                    }
                }
                val kch = isChange && o.str("merchantId").isNotEmpty() && (kk["id"] ?: kk.str("_docId")).toString() != o.str("merchantId")
                android.widget.Toast.makeText(ctx, if (!isChange) "Karigar ko de diya ✓" else if (give) "${dh.replaceFirstChar { it.uppercase() }} diya: ${gram3(g)}" else if (kch) (if (anyNum(o["issuedGrossWt"]) > 0) "Karigar badla. Purana diya maal purane karigar ke khaate me hai." else "Karigar badla!") else "Karigar / Stone updated!", android.widget.Toast.LENGTH_LONG).show()
                onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    fun save() {
        err = null
        if (k == null) { err = "Karigar chuniye"; return }
        if (showPick && picked.isEmpty()) { err = "Kam se kam ek item tick karo"; return }
        if (sGiven && (sPcs.toIntOrNull() ?: 0) <= 0 && (sWt.toDoubleOrNull() ?: 0.0) <= 0) { err = "Stone ke pieces ya wazan bharein (ya tick hata dein)"; return }
        if (give && g <= 0) { err = "Dene ka wazan bharein"; return }
        if (give && pur.isEmpty() && src != "__oldgold") { err = "Purity % bharein"; return }
        val si = srcs.firstOrNull { it.str("_docId") == src }
        if (give && si != null && g > anyNum(si["netWt"]) + 0.0005) { err = "Stock me sirf ${gram3(anyNum(si["netWt"]))} hai"; return }
        busy = true
        scope.launch {
            val l = try { KarigarWriter.locks(false) } catch (_: Exception) { KarigarWriter.Locks(null, null) }
            busy = false
            val kch = isChange && o.str("merchantId").isNotEmpty() && (k?.get("id") ?: k?.str("_docId")).toString() != o.str("merchantId")
            if (kch && anyNum(o["issuedGrossWt"]) > 0) askChange = l
            else if ((give && src == "__oldgold" && l.rec != null) || (kch && l.rec != null && anyNum(o["issuedGrossWt"]) > 0)) lockAsk = l else doSave(l)
        }
    }

    askChange?.let { l ->
        val oldK = ms.docs.firstOrNull { it.str("id") == o.str("merchantId") }
        AlertDialog(onDismissRequest = { askChange = null },
            confirmButton = { TextButton({ askChange = null; if (l.rec != null || (give && src == "__oldgold" && l.rec != null)) lockAsk = l else doSave(l) }) { Text("Haan, karigar badlo", color = C.Ink) } },
            dismissButton = { TextButton({ askChange = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Karigar badlein?") },
            text = { Text("${oldK?.str("name") ?: "Purane karigar"} ko ${gram3(anyNum(o["issuedGrossWt"]))} $dh (${gram3(anyNum(o["issuedFineWt"]))} fine) diya hua hai.\n\n- Ye $dh unke khaate me NAAM (unse lena) rahega, jab tak wapas na mile.\n- ${k?.str("name") ?: "Naye karigar"} ke khaate me sirf ab se diya $dh / maal / majdoori judegi.") },
            containerColor = C.Card)
    }
    lockAsk?.let { l ->
        AlertDialog(onDismissRequest = { lockAsk = null },
            confirmButton = { TextButton({ lockAsk = null; doSave(l) }) { Text("Haan, agle din par", color = C.Ink) } },
            dismissButton = { TextButton({ lockAsk = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") }, text = { Text("${l.rec?.why}\nKhaata / purane sone ki entry agle khule din par darj hogi.") }, containerColor = C.Card)
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text(if (isChange) "Karigar badlo / aur $dh do" else "Karigar ko do", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (isChange && anyNum(o["issuedGrossWt"]) > 0) Text("Abhi diya: ${gram3(anyNum(o["issuedGrossWt"]))} (${o.str("issuedPurity")})", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Text("${o.str("invoiceNo")} • ${o.str("description")}" + if (silver) " • Chandi" else "", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            if (showPick) {
                Spacer(Modifier.height(10.dp))
                FLabel("Kaun se item is karigar ko? (baaki alag hissa banega)")
                cIdx.forEach { kx ->
                    val it0 = its[kx]; val sv = KarigarWriter.itemIsSilver(it0)
                    Row(Modifier.fillMaxWidth().press {
                        if (picked.contains(kx)) picked.remove(kx)
                        else if (picked.any { KarigarWriter.itemIsSilver(its[it]) != sv }) android.widget.Toast.makeText(ctx, "Ek karigar ko ek baar me ek hi dhatu ke item. Sona aur chandi alag-alag do.", android.widget.Toast.LENGTH_SHORT).show()
                        else picked.add(kx)
                        refillStones()
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(picked.contains(kx), null)
                        Text((if (sv) "⚪ " else "🟡 ") + it0.str("category") + " — " + it0.str("description") + "  (" + gram3(anyNum(it0["netWt"])) + ", " + it0.str("purity") + ")",
                            color = C.Text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FLabel("Karigar")
            val kk = k
            if (kk != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(kk.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { k = null })
                }
            } else {
                SearchBox(kq, { kq = it }, "Karigar / vyapari ka naam")
                val qq = kq.trim().lowercase()
                ms.docs.filter { qq.isEmpty() || it.str("name").lowercase().contains(qq) }.sortedBy { it.str("name").lowercase() }.take(8).forEach { r ->
                    Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { k = r; kq = "" }.padding(vertical = 8.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            SwitchRow("Karigar ko stone diya", sGiven) { sGiven = it }
            if (sGiven) {
                FField(sDesc, { sDesc = it }, "Stone kaisa (jaise lal stone)")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FField(sPcs, { sPcs = it }, "Pcs", Modifier.weight(0.7f), digitsOnly = true)
                    FField(sWt, { sWt = it }, "Wazan", Modifier.weight(1f), number = true)
                    Column(Modifier.width(96.dp)) { FChips(listOf("g", "ct"), sUnit) { sUnit = it } }
                }
            }
            Spacer(Modifier.height(10.dp))
            FLabel("Karigar ke liye note")
            FField(note, { note = it }, "Jaise: size 14, halki design")
            Spacer(Modifier.height(10.dp))
            SwitchRow(if (isChange && anyNum(o["issuedGrossWt"]) > 0) "Aur $dh do" else "Karigar ko $dh do", give) { give = it }
            if (give) {
                FLabel("Kahan se?")
                val opts = listOf("" to "Bahar se") + (if (!silver) listOf("__oldgold" to "Old Gold Box (~${f3(box)} g)") else emptyList()) +
                    srcs.map { it.str("_docId") to "${if (it.str("barcode").uppercase().startsWith("BARGLD")) "Melt bar" else if (silver) "Chandi" else "Fine"} ${it.str("barcode")} ${it.str("purity")} • ${f3(anyNum(it["netWt"]))}g" }
                opts.forEach { (id, label) ->
                    val on = src == id
                    Text(label, color = if (on) C.Gold else C.Text, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp)).background(if (on) C.Ink else C.Field)
                            .press {
                                src = id
                                srcs.firstOrNull { it.str("_docId") == id }?.let { it2 ->
                                    val p = it2.str("purity").trim()
                                    if (p in purs) purity = p else { purity = "Custom %"; customPct = QuickDay_pf(p) }
                                }
                                if (id == "__oldgold") { purity = "Custom %"; customPct = "" }
                            }.padding(horizontal = 12.dp, vertical = 9.dp))
                }
                Spacer(Modifier.height(8.dp))
                FField(gross, { gross = it }, "Kitna diya (gram)", number = true)
                Spacer(Modifier.height(8.dp))
                FChips(purs, purity, scroll = true) { purity = it }
                if (purity == "Custom %") { Spacer(Modifier.height(6.dp)); FField(customPct, { customPct = it }, if (src == "__oldgold") "Purity % (pata na ho to khaali)" else "Purity %", number = true) }
                if (src == "__oldgold") { Spacer(Modifier.height(6.dp)); FField(est, { est = it }, "Andaaz purity % (hisaab me nahi judega)", number = true) }
                Text(if (pur.isEmpty() && src == "__oldgold") "Purity baad me bharni hogi (maal aane par)" else "Fine: ${f3(fine)} g", color = C.GoldDeep, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                if (src == "__oldgold" && g > box + 0.0005) Text("Old Gold Box me lagbhag ${f3(box)} g hi dikh raha hai.", color = C.Amber, style = MaterialTheme.typography.bodySmall)
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Karigar ko do", busy = busy) { save() }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/** JS parseFloat(p) || '' jaisa: "99.5" -> "99.5", "" -> "" */
private fun QuickDay_pf(p: String): String { val v = com.bharti.pro.data.QuickDay.pf(p); return if (v > 0) OrderWriter.jsNum(v).toString() else "" }

// ============================ MAAL AAYA ============================
private class RLine(gross: String, stone: String, touch: String, ghat: String, ghatMode: String) {
    var gross by mutableStateOf(gross); var stone by mutableStateOf(stone); var touch by mutableStateOf(touch)
    var ghat by mutableStateOf(ghat); var ghatMode by mutableStateOf(ghatMode)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiveSheet(o: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val items = o.list("orderItems")
    val st = o["issuedStones"] as? Map<*, *>
    val stGiven = st?.get("given") == true
    val silver = KarigarWriter.isSilverOrder(o)
    val dh = if (silver) "chandi" else "sona"
    val customIdx = items.indices.filter { KarigarWriter.isCustom(items[it]) }
    val lines = remember {
        val prefill = HashMap<Int, Double>()
        val wtG = anyNum(st?.get("wtG"))
        if (stGiven && wtG > 0 && customIdx.size == 1) { val it = items[customIdx[0]]; if (anyNum(it["finalStone"]) <= 0 && anyNum(it["stoneWt"]) <= 0) prefill[customIdx[0]] = wtG }
        val legacy = items.none { it["ghatVal"] != null } && anyNum(o["wastageVal"]) != 0.0
        val firstCustom = customIdx.firstOrNull()
        mutableStateListOf<RLine>().also { l ->
            items.forEachIndexed { idx, it ->
                val g = anyNum(it["finalGross"]).takeIf { v -> v != 0.0 } ?: anyNum(it["grossWt"])
                val s = prefill[idx] ?: (anyNum(it["finalStone"]).takeIf { v -> v != 0.0 } ?: anyNum(it["stoneWt"]))
                var gv = it["ghatVal"]?.let { v -> OrderWriter.jsNum(anyNum(v)).toString() } ?: ""
                var gm = if (it["ghatMode"] == "gm") "gm" else "pct"
                if (legacy && KarigarWriter.isCustom(it)) {
                    if (o["wastageMode"] != "gm") { gv = OrderWriter.jsNum(anyNum(o["wastageVal"])).toString(); gm = "pct" }
                    else if (idx == firstCustom) { gv = OrderWriter.jsNum(anyNum(o["wastageVal"])).toString(); gm = "gm" }
                }
                val t = anyNum(it["karigarTouch"])
                l.add(RLine(OrderWriter.jsNum(g).toString(), OrderWriter.jsNum(s).toString(), if (t > 0) OrderWriter.jsNum(t).toString() else "", gv, gm))
            }
        }
    }
    var lessStone by remember { mutableStateOf(o["stoneLess"] != false) }
    var pcsUsed by remember { mutableStateOf((o["stonePcsUsed"] ?: st?.get("pcs"))?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: "") }
    var other by remember { mutableStateOf(OrderWriter.jsNum(anyNum(o["otherCharge"])).toString()) }
    var gstOn by remember { mutableStateOf(anyNum(o["gstAmount"]) > 0) }
    var pend by remember { mutableStateOf("") }
    var fix by remember { mutableStateOf(false) }
    var bhav by remember { mutableStateOf("") }; var cash by remember { mutableStateOf("") }; var upi by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Pair<String, KarigarWriter.Locks>?>(null) }
    val hasK = o["merchantId"] != null && o.str("merchantId").isNotEmpty() && customIdx.isNotEmpty()

    val kl = lines.map { KarigarWriter.Line(it.gross.toDoubleOrNull() ?: 0.0, it.stone.toDoubleOrNull() ?: 0.0, it.touch, it.ghat.toDoubleOrNull() ?: 0.0, it.ghatMode) }
    val c = KarigarWriter.calc(o, kl, lessStone, other.toDoubleOrNull() ?: 0.0, gstOn, pend.toDoubleOrNull() ?: 0.0, rates)
    val d = Math.round(c.diff * 1000) / 1000.0
    val bh = bhav.toDoubleOrNull() ?: 0.0; val ca = cash.toDoubleOrNull() ?: 0.0; val up = upi.toDoubleOrNull() ?: 0.0
    val fixAmt = if (fix) Math.round(d * bh).toDouble() else 0.0
    val goldAfter = if (!fix) d else 0.0
    val rsAfter = Math.round(fixAmt - (ca + up)).toDouble()
    val settle = KarigarWriter.Settle(fix, bh, ca, up)

    fun doSave(l: KarigarWriter.Locks) {
        busy = true; err = null
        scope.launch {
            try {
                KarigarWriter.receive(o, kl, lessStone, pcsUsed.toIntOrNull(), other.toDoubleOrNull() ?: 0.0, gstOn, pend.toDoubleOrNull() ?: 0.0, settle, rates, l)
                android.widget.Toast.makeText(ctx, "Maal stock me aa gaya — order Ready ✓", android.widget.Toast.LENGTH_LONG).show()
                onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    fun save() {
        err = null
        items.forEachIndexed { i, it ->
            if (kl[i].gross <= 0) { err = "${it.str("category")} ka sahi Gross wazan bharein"; return }
            if (KarigarWriter.isCustom(it) && lines[i].touch.isNotBlank() && !(kl[i].touch > 0 && kl[i].touch <= 100)) { err = "${it.str("category")}: Touch % 0 se 100 ke beech likho"; return }
        }
        if (o["issuedPurityPending"] == true && !((pend.toDoubleOrNull() ?: 0.0) > 0 && (pend.toDoubleOrNull() ?: 0.0) <= 100)) { err = "Diye hue sone ki purity % bharein"; return }
        if (hasK && fix && bh <= 0) { err = "Fix chuna hai - bhav likho"; return }
        val mw = if (silver) "Chandi" else "Sona"
        val txt = if (!hasK) "Maal stock me jod dein?" else buildString {
            append("KARIGAR KA HISAAB\n\n")
            append("Maal me fine (ghat sahit) − diya tha: ${if (d >= 0) "+" else "−"}${f3(Math.abs(d))} g\n")
            if (fix) append("Fix @ ₹${bh.toLong()}: ${if (fixAmt >= 0) "aap denge" else "karigar dega"} ${Fmt.rs(Math.abs(fixAmt))}\n")
            else append("Unfix: ${f3(Math.abs(d))} g ${mw.lowercase()} khaate me (${if (d >= 0) "aap par" else "karigar par"})\n")
            if (ca > 0) append("Cash diya: ${Fmt.rs(ca)}\n")
            if (up > 0) append("UPI/Bank diya: ${Fmt.rs(up)}\n")
            append("\n$mw khaata: ${if (goldAfter == 0.0) "barabar" else f3(Math.abs(goldAfter)) + " g " + (if (goldAfter > 0) "aap par" else "karigar par")}")
            append("\nRupaye khaata: ${if (rsAfter == 0.0) "barabar" else Fmt.rs(Math.abs(rsAfter)) + " " + (if (rsAfter > 0) "aap par" else "karigar par")}")
            append("\n\nYe hisaab save karein?")
        }
        busy = true
        scope.launch {
            val l = try { KarigarWriter.locks(ca > 0 || up > 0) } catch (_: Exception) { KarigarWriter.Locks(null, null) }
            busy = false
            val lockTxt = listOfNotNull(l.rec?.let { "\n\n${it.why}\nKhaate ki entry agle khule din par darj hogi." }, l.cash?.let { "\n\n${it.why}\nCashbook entry agle khule din par." }).joinToString("")
            confirm = (txt + lockTxt) to l
        }
    }

    confirm?.let { (t, l) ->
        AlertDialog(onDismissRequest = { confirm = null },
            confirmButton = { TextButton({ confirm = null; doSave(l) }) { Text("Haan, save karo", color = C.Ink) } },
            dismissButton = { TextButton({ confirm = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Maal aaya") }, text = { Text(t) }, containerColor = C.Card)
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Maal aaya (Ready)", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${o.str("invoiceNo")} • Diya: ${f3(anyNum(o["issuedGrossWt"]))} g (${o.str("issuedPurity").ifBlank { "-" }}) = ${f3(c.issuedFine)} g fine", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            if (o["issuedPurityPending"] == true) {
                Spacer(Modifier.height(8.dp))
                FLabel("Diye hue purane sone ki purity % (baaki thi)" + (o["issuedEstPurity"]?.let { " • andaaz tha $it%" } ?: ""))
                FField(pend, { pend = it }, "Jaise 75", number = true)
            }
            if (o.str("karigarNote").isNotBlank()) Text("Note: ${o.str("karigarNote")}", color = C.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            items.forEachIndexed { idx, it ->
                val ln = lines[idx]; val cust = KarigarWriter.isCustom(it)
                Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${it.str("category")} – ${it.str("description")} (andaaz ${it.str("grossWt")}g, ${it.str("purity")})" + if (!cust) " • Order box me pehle se" else "",
                        color = C.Blue, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    val g = ln.gross.toDoubleOrNull() ?: 0.0; val s = ln.stone.toDoubleOrNull() ?: 0.0
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { FLabel("Gross (g)"); FField(ln.gross, { v -> ln.gross = v }, "0.000", number = true, enabled = cust) }
                        Column(Modifier.weight(1f)) { FLabel("Stone (g)"); FField(ln.stone, { v -> ln.stone = v }, "0", number = true, enabled = cust) }
                        Column(Modifier.weight(1f)) { FLabel("Net (g)"); Text(f3(Math.max(0.0, g - s)), color = C.Green, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)) }
                    }
                    if (cust) {
                        val std = KarigarWriter.stdTouch(it.str("purity"), rates)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                            Column(Modifier.weight(1f)) { FLabel("Touch %"); FField(ln.touch, { v -> ln.touch = v }, OrderWriter.jsNum(std).toString(), number = true) }
                            Column(Modifier.weight(1f)) { FLabel("Karigar ghat"); FField(ln.ghat, { v -> ln.ghat = v }, "0", number = true) }
                            Column(Modifier.width(100.dp)) { FChips(listOf("%", "+g"), if (ln.ghatMode == "gm") "+g" else "%") { ln.ghatMode = if (it == "+g") "gm" else "pct" } }
                        }
                        val t = ln.touch.toDoubleOrNull()?.takeIf { v -> v > 0 } ?: std
                        val fNet = if (lessStone) Math.max(0.0, g - s) else g
                        val gw = if (ln.ghatMode == "gm") (ln.ghat.toDoubleOrNull() ?: 0.0) else Math.max(0.0, g - s) * (ln.ghat.toDoubleOrNull() ?: 0.0) / 100
                        Text("Fine: ${f3(fNet)} × ${OrderWriter.jsNum(Math.round(t * 100) / 100.0)}% = ${f3(fNet * t / 100)} g" + (if (gw != 0.0) " + ghat ${f3(gw)} = ${f3(fNet * t / 100 + gw)} g" else ""),
                            color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        if (Math.abs(t - std) > 0.001) Text("${it.str("purity")} standard ${OrderWriter.jsNum(std)}% hai · karigar khaate me ${f3(Math.abs(fNet * (t - std) / 100))} g ${if (t > std) "zyada" else "kam"} judega",
                            color = C.Amber, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            SwitchRow("Stone ka wazan kam karo (net me)", lessStone) { lessStone = it }
            if (stGiven) {
                Text("Diya tha: " + listOfNotNull(st?.get("desc")?.toString()?.takeIf { it.isNotBlank() }, st?.get("pcs")?.toString()?.takeIf { it.isNotBlank() && it != "0" }?.let { "$it pcs" },
                    st?.get("wt")?.let { "${it} ${st["unit"] ?: "g"}" }).joinToString(" | "), color = C.Purple, style = MaterialTheme.typography.bodySmall)
                FField(pcsUsed, { pcsUsed = it }, "Kitne stone lage (pcs)", digitsOnly = true)
                val given = anyNum(st?.get("pcs")).toInt(); val used = pcsUsed.toIntOrNull()
                if (given > 0 && used != null) Text(when { given - used > 0 -> "${given - used} stone bache, karigar se wapas lein"; given - used < 0 -> "${used - given} stone karigar ne apne lagaye"; else -> "Sab stone lag gaye ✔" },
                    color = if (given == used) C.Green else C.Red, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { FLabel("Doosra kharcha (₹)"); FField(other, { other = it }, "0", number = true) }
                Column(Modifier.weight(1f)) { SwitchRow("GST 3% (GST wale item par)", gstOn) { gstOn = it } }
            }
            Spacer(Modifier.height(10.dp))
            Glass(Modifier.fillMaxWidth()) {
                Line2("Maal me fine (ghat ${f3(c.ghat)} g sahit)", "${f3(c.fineForDiff)} g")
                Line2("Diya tha (fine)", "${f3(c.issuedFine)} g")
                Line2(if (d > 0) "Karigar ne zyada joda (aap denge)" else if (d < 0) "Karigar ne bachaya (wo dega)" else "Farak", "${if (d > 0) "+" else ""}${f3(d)} g",
                    if (d > 0) C.Red else if (d < 0) C.Green else C.Text, bold = true)
                Line2("Naya bill (andaaz)", Fmt.rs(c.grand) + if (gstOn) " (GST sahit)" else "", C.GoldDeep, bold = true)
            }
            if (hasK) {
                Spacer(Modifier.height(10.dp))
                Glass(Modifier.fillMaxWidth()) {
                    CardTitle("Karigar ka hisaab")
                    FChips(listOf("Unfix ($dh khaate me)", "Fix (rupaye me)"), if (fix) "Fix (rupaye me)" else "Unfix ($dh khaate me)") { fix = it.startsWith("Fix") }
                    if (fix) { Spacer(Modifier.height(6.dp)); FField(bhav, { bhav = it }, "Bhav ₹/g", number = true, prefix = "₹") }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { FLabel("Cash diya"); FField(cash, { cash = it }, "0", digitsOnly = true, prefix = "₹") }
                        Column(Modifier.weight(1f)) { FLabel("UPI / Bank diya"); FField(upi, { upi = it }, "0", digitsOnly = true, prefix = "₹") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Line2("${if (silver) "Chandi" else "Sona"} khaata", if (goldAfter == 0.0) "barabar" else "${f3(Math.abs(goldAfter))} g ${if (goldAfter > 0) "aap par" else "karigar par"}",
                        if (goldAfter > 0) C.Red else if (goldAfter < 0) C.Green else C.Text)
                    Line2("Rupaye khaata", if (rsAfter == 0.0) "barabar" else "${Fmt.rs(Math.abs(rsAfter))} ${if (rsAfter > 0) "aap par" else "karigar par"}",
                        if (rsAfter > 0) C.Red else if (rsAfter < 0) C.Green else C.Text)
                    Text("Karigar ko stock se sona dena ho to website ke Order page se.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Maal stock me jodo (Ready)", brush = C.greenBrush, textColor = Color.White, busy = busy) { save() }
            Spacer(Modifier.height(18.dp))
        }
    }
}
