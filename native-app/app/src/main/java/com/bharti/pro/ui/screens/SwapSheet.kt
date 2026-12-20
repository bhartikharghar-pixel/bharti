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

/** Order: banwane wale item ki jagah ready stock ka item (orders.html "Stock se badlo", barcode wala) */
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
    val p = pick
    val c = if (p != null && old != null) SwapWriter.calc(o, oldIdx, p, rates) else null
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
            if (c != null && old != null) {
                Spacer(Modifier.height(10.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFF3E5F5)).padding(10.dp)) {
                    Text("Purana: ${old.str("category")} ${g3s(QuickDay.pf(old["netWt"]))}g (banwana) — ${Fmt.rs(c.oldBase)}", color = C.Text, style = MaterialTheme.typography.bodySmall)
                    Text("Naya: ${p!!.str("barcode")} ${p.str("category")} ${g3s(c.w.n)}g ${p.str("purity")} — ${Fmt.rs(c.newBase)}", color = C.Text, style = MaterialTheme.typography.bodySmall)
                    Text((if (o["rateLock"] == "delivery") "aaj ka bhav ₹${RepairFlow0.n(c.rate)}/g (order me bhav delivery ka hai)" else "order ka fix bhav ₹${RepairFlow0.n(c.rate)}/g") +
                        " · making " + (if (c.mkType == "per_gram") "₹${RepairFlow0.n(c.mkVal)}/g" else "${RepairFlow0.n(c.mkVal)}%") + " = ${Fmt.rs(c.mk)}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Text("Farak: ${if (c.diff > 0) "+" else "−"}${Fmt.rs(Math.abs(c.diff))} · Advance ${Fmt.rs(QuickDay.pf(o["advancePaid"]))} jaisa rahega",
                        color = if (c.diff > 0) C.Red else C.Green, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (withK) Text("⚠ Ye kaam karigar ke paas hai: karigar ko bolo \"${old.str("category")}\" banana band kare. Jo sona diya hai uska hisaab \"Maal aaya\" se hoga.", color = Color(0xFFE65100), style = MaterialTheme.typography.labelMedium)
                    if (recvd) Text("Karigar se aaya ${old.str("barcode")} dukaan ke stock me naye tag ke saath chala jayega.", color = C.Green, style = MaterialTheme.typography.labelMedium)
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            if (c != null) FButton("Save: stock item order me daalo", busy = busy) {
                err = null; busy = true
                scope.launch {
                    try {
                        val moved = SwapWriter.swap(o, oldIdx, p!!, custName, rates)
                        android.widget.Toast.makeText(ctx, "${old?.str("category")} ki jagah ${p.str("barcode")} order me aa gaya" + if (moved.isNotEmpty()) ". Naya tag: ${moved.joinToString()}" else "", android.widget.Toast.LENGTH_LONG).show()
                        onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Badal nahi paaye: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Text("Custom item (loose maal se) se badalna → website", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
        }
    }
}

private object RepairFlow0 { fun n(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }
