package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SwapWriter
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun g3s(v: Double) = String.format(java.util.Locale.US, "%.3f", v)

/** Order: banwane wale item ki jagah ready stock ka item ya custom item (orders.html "Stock se badlo": barcode / custom) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapSheet(o: Doc, custName: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val items = o.list("orderItems")
    val custom = SwapWriter.customIdx(o)
    var oldIdx by remember { mutableStateOf(custom.firstOrNull() ?: 0) }
    var q by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<Doc?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val old = items.getOrNull(oldIdx)
    val oldSilv = old?.let { SwapWriter.oldIsSilver(it) } ?: false
    var mode by remember { mutableStateOf("Barcode") }
    val isCu = mode == "Custom"
    // Custom form (swCFill)
    var cName by remember { mutableStateOf("") }; var cGross by remember { mutableStateOf("") }; var cStone by remember { mutableStateOf("0") }
    var cPur by remember { mutableStateOf("22K") }; var cMkType by remember { mutableStateOf("pct") }; var cMkVal by remember { mutableStateOf("") }
    var cRate by remember { mutableStateOf("") }; var rateTouched by remember { mutableStateOf(false) }
    var lot by remember { mutableStateOf<String?>(null) }   // inventory doc id, "__bahar", ya null
    var filledFor by remember { mutableStateOf(-1) }
    val lots = SwapWriter.looseLots(inv.docs, oldSilv)
    if (isCu && old != null && filledFor != oldIdx && rates.isNotEmpty()) {
        filledFor = oldIdx
        cName = old.str("category"); cGross = ""; cStone = "0"
        cPur = old.str("purity").ifEmpty { if (oldSilv) "Silver 99.9" else "22K" }
        val (mt, mv) = SwapWriter.oldMk(old); cMkType = if (mt == "per_gram") "per_gram" else "pct"; cMkVal = if (mv > 0) RepairFlow0.n(mv) else ""
        rateTouched = false
        val same = lots.filter { it.str("purity") == cPur }
        lot = if (same.size == 1) same[0].str("_docId") else null
        same.singleOrNull()?.let { cPur = it.str("purity") }
    }
    val lotDoc = lot?.takeIf { it != "__bahar" }?.let { id -> lots.firstOrNull { it.str("_docId") == id } }
    if (lotDoc != null && lotDoc.str("purity").isNotEmpty() && cPur != lotDoc.str("purity")) cPur = lotDoc.str("purity")
    val autoRate = if (old != null) SwapWriter.rateFor(o, old, cPur, rates) else 0.0
    val rateV = if (rateTouched) (cRate.toDoubleOrNull() ?: 0.0) else autoRate
    val cw = SwapWriter.cWt(cGross.toDoubleOrNull() ?: 0.0, cStone.toDoubleOrNull() ?: 0.0)
    if (isCu && lotDoc != null && SwapWriter.lotShort(lotDoc, cw)) lot = null
    val p = pick
    val c = if (old == null) null
        else if (isCu) (if (cw.n > 0 && cPur.isNotEmpty() && rateV > 0) SwapWriter.calcWith(o, oldIdx, cw, cPur, rateV, cMkType, cMkVal.toDoubleOrNull() ?: 0.0) else null)
        else if (p != null) SwapWriter.calc(o, oldIdx, p, rates) else null
    val withK = o.str("status") == "in_progress" || o.str("status") == "with_karigar"
    val recvd = old?.str("barcode")?.isNotEmpty() == true && (o.str("status") == "completed" || o.str("status") == "ready")

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Stock se badlo • ${o.str("invoiceNo")}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Banwane wale item ki jagah dukaan ka ready item, order ke bhav par", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            FLabel("Kaunsa item badalna hai")
            custom.forEach { k ->
                val it = items[k]
                Text((if (k == oldIdx) "● " else "○ ") + "${it.str("category")} ${it.str("description")} · ${g3s(QuickDay.pf(it["finalNet"]).takeIf { v -> v != 0.0 } ?: QuickDay.pf(it["netWt"]))}g ${it.str("purity")}" +
                    if (it.str("barcode").isNotEmpty()) " (karigar se aa gaya: ${it.str("barcode")})" else "",
                    color = if (k == oldIdx) C.Ink else C.Text2, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().press { oldIdx = k; pick = null }.padding(vertical = 6.dp))
            }
            Spacer(Modifier.height(8.dp))
            FChips(listOf("Barcode", "Custom"), mode) { mode = it; filledFor = -1 }
            Spacer(Modifier.height(8.dp))
            if (isCu && old != null) {
                FField(cName, { cName = it }, "Item ka naam")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { FLabel("Gross (g)"); FField(cGross, { cGross = it }, "Banwana tha ${g3s(QuickDay.pf(old["netWt"]))}g", number = true) }
                    Column(Modifier.weight(1f)) { FLabel("Stone (g)"); FField(cStone, { cStone = it }, "0", number = true) }
                }
                Spacer(Modifier.height(6.dp))
                FLabel("Purity" + if (lotDoc != null) " (loose maal ki)" else "")
                val purs = (if (oldSilv) com.bharti.pro.data.OrderWriter.silverList(rates).map { it.first } else com.bharti.pro.data.OrderWriter.goldPurities(rates)).let { l -> if (old.str("purity").isNotEmpty() && old.str("purity") !in l) listOf(old.str("purity")) + l else l }
                    .let { l -> if (lotDoc != null && lotDoc.str("purity").isNotEmpty() && lotDoc.str("purity") !in l) l + lotDoc.str("purity") else l }
                FChips(if (lotDoc != null) listOf(cPur) else purs, cPur, scroll = true) { if (lotDoc == null) cPur = it }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) { FLabel("Bhav ₹/g"); FField(if (rateTouched) cRate else (if (autoRate > 0) RepairFlow0.n(autoRate) else ""), { cRate = it; rateTouched = true }, "0", number = true) }
                    Column(Modifier.weight(1f)) { FLabel("Making"); FChips(listOf("%", "₹/g"), if (cMkType == "per_gram") "₹/g" else "%") { cMkType = if (it == "₹/g") "per_gram" else "pct" } }
                    Column(Modifier.weight(0.8f)) { FField(cMkVal, { cMkVal = it }, "0", number = true) }
                }
                Spacer(Modifier.height(8.dp))
                FLabel("Ye wajan kahan se ghatega?")
                if (lots.isEmpty()) Text("Loose stock me ${if (oldSilv) "chandi" else "sone"} ka koi maal nahi mila.", color = C.Red, style = MaterialTheme.typography.bodySmall)
                lots.sortedWith(compareByDescending<Doc> { if (it.str("purity") == cPur) 1 else 0 }.thenByDescending { SwapWriter.invWt(it).n }).forEach { l ->
                    val lw = SwapWriter.invWt(l); val short = SwapWriter.lotShort(l, cw); val id = l.str("_docId")
                    val pcs = com.bharti.pro.data.anyNum(l["pieces"]).toInt()
                    Row(Modifier.fillMaxWidth().press { if (!short) lot = id }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (lot == id) "● " else "○ ", color = if (short) C.Text3 else C.Ink)
                        Column {
                            Text("${SwapWriter.lotLabel(l)} · ${l.str("purity")}", color = if (short) C.Text3 else C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Bacha: ${g3s(lw.n)}g net" + (if (lw.st > 0) " (${g3s(lw.g)}g gross)" else "") + (if (pcs > 1) " · $pcs pc" else "") + if (short) " · itna wajan nahi bacha" else "",
                                color = C.Text3, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().press { lot = "__bahar" }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (lot == "__bahar") "● " else "○ ", color = C.Ink)
                    Column {
                        Text("Computer me chadha nahi tha (bahar ka / custom stock)", color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Stock se kuch nahi ghatega. Bill ke din Quick Book me \"computer stock ke bahar ka maal\" me alag dikhega.", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
            FLabel("Stock ka item (barcode)")
            if (p != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("✓ ${p.str("barcode")} · ${p.str("category")} · ${g3s(SwapWriter.invWt(p).n)}g ${p.str("purity")}", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { pick = null })
            } else {
                SearchBox(q, { q = it }, "Barcode likho / scan")
                val t = q.uppercase().replace(Regex("\\s+"), "")
                if (t.length >= 2) {
                    val hits = inv.docs.filter { it.str("status") == "stock" && it.str("barcode").isNotEmpty() && it.str("barcode").uppercase().replace(Regex("\\s+"), "").contains(t) && SwapWriter.isSilvInv(it) == oldSilv }.take(8)
                    val exact = hits.firstOrNull { it.str("barcode").uppercase().replace(Regex("\\s+"), "") == t }
                    if (exact != null) { pick = exact; q = "" }
                    if (hits.isEmpty()) Text("Stock me \"$t\" nahi mila" + if (oldSilv) " (chandi ka item chandi se hi badlega)" else " (sone ka item sone se hi badlega)", color = C.Red, style = MaterialTheme.typography.bodySmall)
                    hits.forEach { h -> Text("${h.str("barcode")} · ${h.str("category")} · ${g3s(SwapWriter.invWt(h).n)}g ${h.str("purity")}", color = C.Text, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().press { pick = h; q = "" }.padding(vertical = 6.dp)) }
                }
            }
            }
            if (c != null && old != null) {
                Spacer(Modifier.height(10.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFF3E5F5)).padding(10.dp)) {
                    Text("Purana: ${old.str("category")} ${g3s(QuickDay.pf(old["netWt"]))}g (banwana) — ${Fmt.rs(c.oldBase)}", color = C.Text, style = MaterialTheme.typography.bodySmall)
                    Text("Naya: " + (if (isCu) "${cName.trim().ifEmpty { "Custom item" }} ${g3s(c.w.n)}g ${c.purity} (custom)" else "${p!!.str("barcode")} ${p.str("category")} ${g3s(c.w.n)}g ${p.str("purity")}") + " — ${Fmt.rs(c.newBase)}", color = C.Text, style = MaterialTheme.typography.bodySmall)
                    Text((if (o["rateLock"] == "delivery") "aaj ka bhav ₹${RepairFlow0.n(c.rate)}/g (order me bhav delivery ka hai)" else if (isCu) "bhav ₹${RepairFlow0.n(c.rate)}/g" else "order ka fix bhav ₹${RepairFlow0.n(c.rate)}/g") +
                        " · making " + (if (c.mkType == "per_gram") "₹${RepairFlow0.n(c.mkVal)}/g" else "${RepairFlow0.n(c.mkVal)}%") + " = ${Fmt.rs(c.mk)}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Text("Farak: ${if (c.diff > 0) "+" else "−"}${Fmt.rs(Math.abs(c.diff))} · Advance ${Fmt.rs(QuickDay.pf(o["advancePaid"]))} jaisa rahega",
                        color = if (c.diff > 0) C.Red else C.Green, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (isCu) {
                        if (lotDoc != null) Text("${g3s(c.w.n)}g loose maal ${SwapWriter.lotLabel(lotDoc)} se ghatega (bacha ${g3s(Math.max(0.0, SwapWriter.invWt(lotDoc).n - c.w.n))}g rahega).", color = C.Blue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        else if (lot == "__bahar") Text("Bahar ka maal: stock se kuch nahi ghatega.", color = Color(0xFFE65100), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        else Text("Upar chuno ki ye wajan kahan se ghatega.", color = C.Red, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        if (cName.isBlank()) Text("Item ka naam likho.", color = C.Red, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    if (withK) Text("⚠ Ye kaam karigar ke paas hai: karigar ko bolo \"${old.str("category")}\" banana band kare. Jo sona diya hai uska hisaab \"Maal aaya\" se hoga.", color = Color(0xFFE65100), style = MaterialTheme.typography.labelMedium)
                    if (recvd) Text("Karigar se aaya ${old.str("barcode")} dukaan ke stock me naye tag ke saath chala jayega.", color = C.Green, style = MaterialTheme.typography.labelMedium)
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            val ready = c != null && (!isCu || (lot != null && cName.isNotBlank()))
            if (ready) FButton(if (isCu) "Save: custom item order me daalo" else "Save: stock item order me daalo", busy = busy) {
                err = null; busy = true
                scope.launch {
                    try {
                        val moved = if (isCu) SwapWriter.swapCustom(o, oldIdx, cName, c!!, lot?.takeIf { it != "__bahar" }, custName, rates)
                            else SwapWriter.swap(o, oldIdx, p!!, custName, rates)
                        android.widget.Toast.makeText(ctx, "${old?.str("category")} ki jagah ${if (isCu) cName.trim() + " (custom)" else p!!.str("barcode")} order me aa gaya" + if (moved.isNotEmpty()) ". Naya tag: ${moved.joinToString()}" else "", android.widget.Toast.LENGTH_LONG).show()
                        onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Badal nahi paaye: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

private object RepairFlow0 { fun n(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }
