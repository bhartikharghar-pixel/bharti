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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.bharti.pro.data.CancelWriter
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun w3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
private fun ns(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** Order ya Repair cancel + paisa wapas (orders.html / repairs.html cancel modal) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CancelSheet(o: Doc, allOrders: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isRep = o.str("jobType") == "Repair"
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val maxRef = if (isRep) Math.max(0.0, QuickDay.pf(o["advancePaid"])) else CancelWriter.refundMax(o)
    var refund by remember { mutableStateOf(ns(maxRef)) }
    var mode by remember { mutableStateOf("Cash") }
    // v183: poora hisaab (CancelWriter.Settle)
    val ogVal = if (isRep) 0.0 else Math.round(QuickDay.pf(o["oldGoldValue"])).toDouble()
    val ogTod = if (ogVal > 0) CancelWriter.ogToday(o, rates) else 0.0
    var way by remember { mutableStateOf(if (ogVal > 0) "" else "none") }
    var price by remember(ogTod) { mutableStateOf(ns(if (ogTod > 0) Math.min(ogVal, ogTod) else ogVal)) }
    val flows by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val pehle = if (isRep) 0.0 else flows.docs.filter { it.str("category") == "Order Excess Refund" && it.str("type") == "OUT" && it.str("orderId") == o.str("id") }.sumOf { QuickDay.pf(it["amount"]) }
    var given by remember(pehle) { mutableStateOf(ns(Math.round(pehle).toDouble())) }
    var charge by remember { mutableStateOf("") }; var cashAmt by remember { mutableStateOf("") }; var upiAmt by remember { mutableStateOf("") }
    val st = CancelWriter.Settle(way, ogVal, ogTod, price.toDoubleOrNull() ?: 0.0, maxRef, if (pehle > 0) (given.toDoubleOrNull() ?: 0.0) else 0.0, charge.toDoubleOrNull() ?: 0.0, cashAmt.toDoubleOrNull() ?: 0.0, upiAmt.toDoubleOrNull() ?: 0.0)
    var askGo by remember { mutableStateOf<String?>(null) }
    // v185: cancel charge apne aap (order ki rakam ka %, Settings me), badal sakte ho
    var chargeHint by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(o.str("id")) {
        if (!isRep) try {
            val t = com.bharti.pro.data.OrderTerms.load(); val c = t.charge(o)
            if (c > 0 && charge.isEmpty()) { charge = ns(c); chargeHint = "Order ${Fmt.rs(com.bharti.pro.data.OrderTerms.value(o))} ka ${t.pctText}%. Kam kar sakte ho; galti dukaan ki ho to 0 karo." }
        } catch (_: Exception) {}
    }
    val withK = !isRep && CancelWriter.withKarigar(o) && o["karigarCancelSettle"] == null
    var kReturn by remember { mutableStateOf(false) }
    var kRet by remember { mutableStateOf(ns(QuickDay.pf(o["issuedGrossWt"]))) }
    var kPur by remember { mutableStateOf(if (o["issuedPurityPending"] == true) o.str("issuedEstPurity") else "") }
    val recv = if (isRep) emptyList() else CancelWriter.recvItems(o, inv.docs)
    val back = if (isRep) emptyList() else CancelWriter.stockBack(o, inv.docs)
    val pick = remember { mutableStateMapOf<String, Boolean>() }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<OfficeWriter.DayLock?, Writer.Lock?>?>(null) }
    var doneMsg by remember { mutableStateOf<String?>(null) }
    val parts = if (isRep) emptyList() else CancelWriter.activeParts(o, allOrders)

    fun save(rl: OfficeWriter.DayLock?, cl: Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try {
                val r = refund.toDoubleOrNull() ?: 0.0
                if (isRep) { CancelWriter.cancelRepair(o, r, mode, rl, cl); doneMsg = "Repair cancel ho gaya" + if (r > 0) ", ${Fmt.rs(r)} wapas ($mode)" else "" }
                else {
                    val moved = CancelWriter.cancelOrder(o, CancelWriter.OrderIn(st, kReturn, kRet.toDoubleOrNull() ?: 0.0, kPur.toDoubleOrNull() ?: 0.0,
                        recv.filter { pick[it.str("id")] != false }), rates, rl, cl)
                    doneMsg = "Order cancel ho gaya, stock wapas" + (if (st.cash + st.upi > 0) ", ${Fmt.rs(st.cash + st.upi)} ${if (st.dena) "diya" else "liya"}" else "") + (if (st.rest > 0) ", ${Fmt.rs(st.rest)} ${if (st.dena) "khaate me jama" else "udhari me"}" else "") +
                        (if (moved.isNotEmpty()) ".\n\n${moved.size} item naye tag ke saath stock me aaye: ${moved.joinToString()}. Tag print: Stock page." else "") +
                        (if (parts.isNotEmpty()) "\n\nIs order ke ${parts.size} aur hisse hain (${parts.joinToString { it.str("invoiceNo") }}). Unhe ek-ek karke cancel karo." else "")
                }
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Cancel nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    doneMsg?.let { m ->
        AlertDialog(onDismissRequest = { doneMsg = null; onClose() }, confirmButton = { TextButton({ doneMsg = null; onClose() }) { Text("Theek hai", color = C.Ink) } },
            title = { Text("✓ Cancel") }, text = { Text(m) }, containerColor = C.Card)
    }
    ask?.let { (rl, cl) ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; save(rl, cl) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") },
            text = { Text(listOfNotNull(rl?.let { "${it.why}\nKhaata entry ${Fmt.date(it.target.toString())} par." }, cl?.let { "${it.why}\nRefund ki cashbook entry ${Fmt.date(it.target.toString())} par." }).joinToString("\n\n")) },
            containerColor = C.Card)
    }

    askGo?.let { t ->
        AlertDialog(onDismissRequest = { askGo = null }, containerColor = C.Card, title = { Text("Order cancel karein?") }, text = { Text(t) },
            confirmButton = { TextButton({
                askGo = null; busy = true
                scope.launch {
                    val rl = if (withK) try { OfficeWriter.recordLock() } catch (_: Exception) { null } else null
                    val cl = if (st.cash + st.upi > 0 || st.rest > 0) try { Writer.checkLock() } catch (_: Exception) { null } else null
                    busy = false
                    if (rl != null || cl != null) ask = rl to cl else save(null, null)
                }
            }) { Text("Haan, cancel karo", color = C.Red) } },
            dismissButton = { TextButton({ askGo = null }) { Text("Nahi", color = C.Text2) } })
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text((if (isRep) "Repair cancel • " else "Order cancel • ") + o.str("invoiceNo"), color = C.Red, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
                Text("Advance mila", color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(Fmt.rs(maxRef), color = C.Ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            if (isRep && QuickDay.pf(com.bharti.pro.data.RepairFlow.meta(o)["custOldWt"]) > 0)
                Text("Grahak ka maal: ${ns(QuickDay.pf(com.bharti.pro.data.RepairFlow.meta(o)["custOldWt"]))} g (grahak ko wapas dena)", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            if (ogVal > 0) Text("Purana maal (order me): ${Fmt.rs(QuickDay.pf(o["oldGoldValue"]))}", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(10.dp))
            if (isRep) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FField(refund, { refund = it }, "Paisa wapas ₹", Modifier.weight(1f), number = true, prefix = "₹")
                Column(Modifier.width(150.dp)) { FChips(listOf("Cash", "UPI"), mode) { mode = it } }
            }
            if (isRep) Text("Max ${Fmt.rs(maxRef)} (jitna advance mila)", color = C.Text3, style = MaterialTheme.typography.labelSmall)

            if (withK) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF3E0)).padding(12.dp)) {
                    val km = mer.docs.firstOrNull { it.str("id") == o.str("merchantId") }
                    Text("Karigar ko diye sone ka kya karein?", color = C.Ink, style = MaterialTheme.typography.titleSmall)
                    Text("${km?.str("name") ?: "Karigar"} ko diya: ${w3(QuickDay.pf(o["issuedGrossWt"]))} g @ " +
                        (if (o["issuedPurityPending"] == true) "purity baaki" else o.str("issuedPurity")), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    FChips(listOf("Karigar ke paas rahega", "Wapas aaya"), if (kReturn) "Wapas aaya" else "Karigar ke paas rahega", scroll = true) { kReturn = it == "Wapas aaya" }
                    if (kReturn) { Spacer(Modifier.height(6.dp)); FField(kRet, { kRet = it }, "Kitna wapas aaya g", number = true) }
                    val c = CancelWriter.kCalc(o, kReturn, kRet.toDoubleOrNull() ?: 0.0, kPur.toDoubleOrNull() ?: 0.0, rates)
                    if (c.needPurity) { Spacer(Modifier.height(6.dp)); FField(kPur, { kPur = it }, "Karigar ke paas wale sone ki purity %", number = true) }
                    Spacer(Modifier.height(6.dp))
                    Text((if (kReturn) "Wapas stock me: ${w3(c.ret)} g. " else "") +
                        (if (c.short > 0.0005) (if (c.needPurity && c.pct <= 0) "${w3(c.short)} g karigar ke paas — purity bharo" else "Karigar ke khaate me naam: ${w3(c.naamFine)} g fine (${w3(c.short)} g × ${ns(com.bharti.pro.data.jsFixed(c.pct, 2))}%)") else "Karigar ka khaata saaf, kuch naam nahi."),
                        color = Color(0xFFE65100), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (recv.isNotEmpty() || back.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFE8F5E9)).padding(12.dp)) {
                    Text("📦 Order ka maal (dukaan me pada hai)", color = C.Ink, style = MaterialTheme.typography.titleSmall)
                    recv.forEach { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(pick[i.str("id")] != false, { v -> pick[i.str("id")] = v })
                            Text("${i.str("category").ifEmpty { "Item" }} ${w3(QuickDay.pf(i["netWt"]).takeIf { it != 0.0 } ?: QuickDay.pf(i["grossWt"]))} g ${i.str("purity")} (${i.str("barcode")}) — karigar se aaya",
                                color = C.Text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    back.forEach { i -> Text("↩️ ${i.str("category").ifEmpty { "Item" }} ${w3(QuickDay.pf(i["netWt"]).takeIf { it != 0.0 } ?: QuickDay.pf(i["grossWt"]))} g (${i.str("barcode")}) — ready stock se liya tha, purane tag ke saath wapas", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 3.dp)) }
                    if (recv.isNotEmpty()) Text("☑️ tick wala karigar ka maal dukaan ke Tagged stock me naye tag ke saath jayega", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                }
            }
            if (!isRep) CancelSettleBox(st, way, { way = it }, price, { price = it }, pehle > 0, given, { given = it }, charge, { charge = it }, chargeHint, cashAmt, { cashAmt = it }, upiAmt, { upiAmt = it })
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton(if (isRep) "Repair cancel karo" else "Order cancel karo", brush = androidx.compose.ui.graphics.SolidColor(C.Red), textColor = Color.White, busy = busy) {
                err = null
                if (!isRep) {
                    st.error()?.let { err = it; return@FButton }
                    busy = true
                    scope.launch { askGo = cancelSummary(o, st, rates); busy = false }
                    return@FButton
                }
                val r = refund.toDoubleOrNull() ?: 0.0
                if (r < 0) { err = "Refund minus me nahi ho sakta"; return@FButton }
                if (r > maxRef) { err = "Advance (${Fmt.rs(maxRef)}) se zyada wapas nahi kar sakte"; return@FButton }
                busy = true
                scope.launch {
                    val needRec = if (isRep) o.str("status") == "with_karigar" else withK
                    val rl = if (needRec) try { OfficeWriter.recordLock() } catch (_: Exception) { null } else null
                    val cl = if (r > 0) try { Writer.checkLock() } catch (_: Exception) { null } else null
                    busy = false
                    if (rl != null || cl != null) ask = rl to cl else save(null, null)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
