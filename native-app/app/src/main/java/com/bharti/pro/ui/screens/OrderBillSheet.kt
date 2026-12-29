package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderBillWriter
import com.bharti.pro.data.OrderWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun nstr(v: Double) = OrderWriter.jsNum(v).toString()
private fun ogFields(g: Map<String, Any?>, rates: Map<String, Any?>) = listOf(g["description"]?.toString() ?: "",
    nstr(com.bharti.pro.data.jsFixed(OrderWriter.purityFactor(g["purity"]?.toString() ?: "", rates) * 100, 2)), nstr(anyNum(g["netWt"])), nstr(anyNum(g["rate"])), nstr(anyNum(g["exchangePct"])))

/** Tayyar order ka bill (orders.html billingModal + confirmFinalBill) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderBillSheet(o0: Doc, custName: String, nav: Nav, onClose: () -> Unit, orders: List<Doc> = emptyList()) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    // Hissa khola ho aur main order tayyar ho to main order se ek saath bill
    val o = remember { OrderBillWriter.billRoot(o0, orders) }
    val sibs = remember { OrderBillWriter.sibs(o, orders) }
    val notReady = remember { OrderBillWriter.notReady(o, orders) }
    val sibOn = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>().also { m -> sibs.forEach { m[it.str("_docId")] = true } } }
    val allItems = remember(rates.isEmpty()) { mutableStateListOf<OrderBillWriter.Item>().also { l ->
        o.list("orderItems").forEach { l.add(OrderBillWriter.editItem(it, o, rates)) }
        sibs.forEach { x -> x.list("orderItems").forEach { l.add(OrderBillWriter.editItem(it, x, rates).also { e -> e.fromOrder = x }) } }
    } }
    val items = allItems.filter { it.fromOrder == null || sibOn[it.fromOrder!!.str("_docId")] == true }
    val onSibs = sibs.filter { sibOn[it.str("_docId")] == true }
    val sibAdv = run { val seen = hashSetOf((o["id"] ?: o.str("_docId")).toString()); onSibs.sumOf { x -> if (seen.add((x["id"] ?: x.str("_docId")).toString())) anyNum(x["advancePaid"]) else 0.0 } }
    val ogs = remember(rates.isEmpty()) { mutableStateListOf<LinkedHashMap<String, Any?>>().also { it.addAll(OrderBillWriter.oldGold(o, rates)) } }
    val ogEdits = remember(rates.isEmpty()) { mutableStateListOf<List<String>>().also { l -> ogs.forEach { g -> l.add(ogFields(g, rates)) } } }
    var tick by remember { mutableIntStateOf(0) }
    val edits = remember(rates.isEmpty()) { mutableStateListOf<Triple<String, String, String>>().also { l -> allItems.forEach { l.add(Triple(nstr(it.net), nstr(it.rate), nstr(it.mkVal))) } } }
    var mkAdj by remember { mutableStateOf("") }
    var other by remember { mutableStateOf(nstr(anyNum(o["otherCharge"]))) }
    var discount by remember { mutableStateOf(nstr(anyNum(o["discount"]))) }
    var roundOff by remember { mutableStateOf(nstr(anyNum(o["roundOff"]))) }
    var gstOn by remember { mutableStateOf(anyNum(o["gstAmount"]) > 0) }
    val pays = remember { mutableStateListOf<OrderBillWriter.Pay>() }
    val invLive by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val extras = remember { mutableStateListOf<OrderBillWriter.Extra>() }
    var exQ by remember { mutableStateOf("") }
    val extraTot = extras.sumOf { OrderBillWriter.extraTotal(it, rates) }
    var payAmt by remember { mutableStateOf("") }; var payMode by remember { mutableStateOf("Cash") }
    var finalAmt by remember { mutableStateOf("") }; var finalMode by remember { mutableStateOf("Cash") }
    var refCash by remember { mutableStateOf("") }; var refUpi by remember { mutableStateOf("") } // v182: abhi kitna diya; baaki khaate me jama
    val ref = OrderBillWriter.Refund(Math.max(0.0, refCash.toDoubleOrNull() ?: 0.0), Math.max(0.0, refUpi.toDoubleOrNull() ?: 0.0))
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Pair<String, OrderBillWriter.Locks>?>(null) }

    val tickRead = tick // item badalne par dobara hisaab
    val fin = finalAmt.trim().toDoubleOrNull()
    val c = if (tickRead < 0) error("") else OrderBillWriter.calc(o, items, ogs, mkAdj.toDoubleOrNull() ?: 0.0, other.toDoubleOrNull() ?: 0.0, discount.toDoubleOrNull() ?: 0.0, gstOn, pays, fin, roundOff.toDoubleOrNull() ?: 0.0, sibAdv, extraTot)
    val finLiya: Double? = null // v181: "Final bill" paisa nahi; paisa sirf Payment lines se
    val excess = OrderBillWriter.excessOf(o, c, finLiya)
    val inv = o.str("invoiceNo").ifEmpty { "ORD-INV" + o.str("id").padStart(3, '0') }

    fun doSave(l: OrderBillWriter.Locks) {
        busy = true; err = null
        scope.launch {
            try {
                val cid = o.str("customerId")
                val r = OrderBillWriter.bill(o, cid, custName, items.toList(), ogs.map { LinkedHashMap(it) }, rates, mkAdj.toDoubleOrNull() ?: 0.0, other.toDoubleOrNull() ?: 0.0,
                    discount.toDoubleOrNull() ?: 0.0, gstOn, pays.toList(), fin, finalMode, roundOff.toDoubleOrNull() ?: 0.0, ref, l, onSibs, extras.toList())
                android.widget.Toast.makeText(ctx, "Order ka bill ban gaya ✓", android.widget.Toast.LENGTH_LONG).show()
                onClose()
                nav.go("sale/${r.saleDocId}")
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Bill nahi bana: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    fun save() {
        err = null
        if (o.str("customerId").isEmpty()) { err = "Order me grahak nahi hai — website se bill banayein"; return }
        if (items.any { it.net <= 0 }) { err = "Har item ka wazan bharein"; return }
        if ((payAmt.toDoubleOrNull() ?: 0.0) > 0) { err = "Payment me ${Fmt.rs(payAmt.toDouble())} likha hai par \"+ Jodo\" nahi dabaya. Jodo dabao ya khaana khaali karo."; return }
        OrderBillWriter.payError(c, fin, excess, ref)?.let { err = it; return }
        busy = true
        scope.launch {
            val l = try { OrderBillWriter.locks() } catch (_: Exception) { OrderBillWriter.Locks(null, null) }
            busy = false
            val t = buildString {
                append("Bill: ${Fmt.rs(c.grand)}")
                if (c.roundOff != 0.0) append("\nRound off: " + (if (c.roundOff > 0) "+" else "−") + Fmt.rs(Math.abs(c.roundOff), decimals = true))
                if (c.og > 0) append("\nPurana sona: −${Fmt.rs(c.og)}")
                if (c.adv > 0) append("\nAdvance: −${Fmt.rs(c.adv)}")
                val paidNow = c.paid + (finLiya ?: 0.0)
                if (paidNow > 0) append("\nAbhi liya: ${Fmt.rs(paidNow)}")
                if (excess > 0) append("\n\nGrahak ko ${Fmt.rs(excess)} dena hai:" + ref.parts(excess).joinToString("") { (m, a) -> "\n- " + if (m == "ADV") "${Fmt.rs(a)} abhi NAHI diya, khaate me jama rahega" else "${Fmt.rs(a)} ${if (m == "Cash") "Cash (Galla)" else "UPI / GPay"} se diya" })
                else { val rem = Math.max(0.0, c.grand - c.og - c.adv - paidNow); if (rem > 0) append("\nUdhaar baaki: ${Fmt.rs(rem)}") }
                l.rec?.let { append("\n\n${it.why}\nBill agle khule din ki date par darj hoga.") }
                l.cash?.let { append("\n${it.why}\nCashbook entry agle khule din par.") }
            }
            ask = t to l
        }
    }

    ask?.let { (t, l) ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; doSave(l) }) { Text("Haan, bill banao", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("$inv ka bill") }, text = { Text(t) }, containerColor = C.Card)
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Order ka bill • $inv", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(custName.ifBlank { "Grahak" } + if (o["rateLock"] == "delivery") " • Bhav: aaj ka (delivery)" else " • Bhav: order ke din ka", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            if (o !== o0) Text("Main order ${o.str("invoiceNo")} se ek saath bill", color = C.Purple, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            if (sibs.isNotEmpty() || notReady.isNotEmpty()) Glass(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Isi order ke hisse - ek saath bill", color = C.Purple, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                sibs.forEach { x ->
                    val k = x.str("_docId")
                    val amt = Math.round(x.list("orderItems").sumOf { i -> (if (i["finalNet"] != null) anyNum(i["finalNet"]) else anyNum(i["netWt"])) * anyNum(i["rate"]) + (if (i["finalMaking"] != null) anyNum(i["finalMaking"]) else anyNum(i["makingTotal"])) }).toDouble()
                    Row(Modifier.fillMaxWidth().press { sibOn[k] = sibOn[k] != true; tick++ }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(sibOn[k] == true, null)
                        Column(Modifier.weight(1f)) {
                            Text(x.str("invoiceNo"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                            Text(x.list("orderItems").joinToString(", ") { it.str("category") } + " · Tayyar" + (if (anyNum(x["advancePaid"]) > 0) " · Adv " + Fmt.rs(anyNum(x["advancePaid"])) else ""),
                                color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(Fmt.rs(amt), color = C.Text, style = MaterialTheme.typography.titleSmall)
                    }
                }
                notReady.forEach { x -> Text("${x.str("invoiceNo")} - abhi tayyar nahi, uska bill baad me alag banega", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 3.dp)) }
            }
            Spacer(Modifier.height(10.dp))
            allItems.forEachIndexed { idx, it ->
                if (it.fromOrder != null && sibOn[it.fromOrder!!.str("_docId")] != true) return@forEachIndexed
                val e = edits[idx]
                Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((it.fromOrder?.let { f -> "[" + f.str("invoiceNo") + "] " } ?: "") + "${it.src.str("category")} – ${it.src.str("description")} (${it.src.str("purity")})", color = C.Blue, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(Fmt.rs(it.rowTotal), color = C.Text, style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { FLabel("Net (g)"); FField(e.first, { v -> edits[idx] = Triple(v, e.second, e.third); it.net = v.toDoubleOrNull() ?: 0.0; it.recalc(); tick++ }, "0.000", number = true) }
                        Column(Modifier.weight(1f)) { FLabel("Bhav ₹/g"); FField(e.second, { v -> edits[idx] = Triple(e.first, v, e.third); it.rate = v.toDoubleOrNull() ?: 0.0; it.recalc(); tick++ }, "0", number = true) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.width(110.dp)) { FLabel("Making"); FChips(listOf("%", "₹/g"), if (it.mkType == "pct") "%" else "₹/g") { s -> it.mkType = if (s == "%") "pct" else "per_gram"; it.recalc(); tick++ } }
                        Column(Modifier.weight(1f)) { FField(e.third, { v -> edits[idx] = Triple(e.first, e.second, v); it.mkVal = v.toDoubleOrNull() ?: 0.0; it.recalc(); tick++ }, "0", number = true) }
                    }
                    Text("${if (OrderWriter.isSilverPurity(it.src.str("purity")) || it.src["metal"] == "Silver") "Chandi" else "Sona"}: ${Fmt.rs(it.net * it.rate)} • Making: ${Fmt.rs(it.mkAmt)}",
                        color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                CardTitle("Stock se extra item (optional)") { if (extraTot > 0) Text(Fmt.rs(extraTot), color = C.Green, style = MaterialTheme.typography.titleSmall) }
                extras.forEachIndexed { k, e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("[${e.barcode}] ${e.category} (${e.weight}g)", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("~" + Fmt.rs(OrderBillWriter.extraTotal(e, rates)), color = C.Text, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.size(20.dp).press { extras.removeAt(k) })
                    }
                }
                FField(exQ, { exQ = it }, "Barcode, category ya naam dhoondho")
                OrderBillWriter.extraSearch(invLive.docs, exQ.trim()).forEach { i ->
                    Text("[${i.str("barcode")}] ${i.str("category")} - ${i["netWt"]}g (${i.str("purity")})", color = C.Blue, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().press {
                            val e = OrderBillWriter.extraOf(i)
                            if (extras.any { it.id.toString() == e.id.toString() }) err = "Item already added" else { extras.add(e); exQ = ""; err = null }
                        }.padding(vertical = 6.dp))
                }
            }
            val silverOnly = if (o.list("orderItems").any { com.bharti.pro.data.truthy(it["metal"]) }) com.bharti.pro.data.KarigarWriter.metalOfItems(o.list("orderItems")) == "Silver" else com.bharti.pro.data.KarigarWriter.isSilverOrder(o)
            if (!(silverOnly && o.list("oldGoldItems").isEmpty())) Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                CardTitle("Purana maal (exchange)") { if (c.og > 0) Text("−" + Fmt.rs(c.og), color = C.Purple, style = MaterialTheme.typography.titleSmall) }
                if (ogs.isEmpty()) Text("Purana sona nahi juda. Grahak purana sona de raha ho to \"+ Purana sona jodo\" dabao.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                ogs.forEachIndexed { k, g ->
                    val e = ogEdits[k]
                    fun upd(fi: Int, field: String, v: String) { ogEdits[k] = e.toMutableList().also { it[fi] = v }; OrderBillWriter.updateOldGold(g, field, v, rates); tick++ }
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FField(e[0], { upd(0, "desc", it) }, "Old Gold", Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text(Fmt.rs(anyNum(g["value"])), color = C.Purple, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.size(20.dp).press { ogs.removeAt(k); ogEdits.removeAt(k); tick++ })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(Modifier.weight(1f)) { FLabel("Purity %"); FField(e[1], { upd(1, "purity", it) }, "91.6", number = true) }
                            Column(Modifier.weight(1f)) { FLabel("Net (g)"); FField(e[2], { upd(2, "netWt", it) }, "0.000", number = true) }
                            Column(Modifier.weight(1f)) { FLabel("Pure bhav"); FField(e[3], { upd(3, "rate", it) }, "0", number = true) }
                            Column(Modifier.weight(0.8f)) { FLabel("Exch %"); FField(e[4], { upd(4, "pct", it) }, "100", number = true) }
                        }
                    }
                }
                Text("+ Purana sona jodo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                    val g = OrderBillWriter.newOldGold(rates); ogs.add(g); ogEdits.add(ogFields(g, rates)); tick++
                }.padding(vertical = 8.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Making kam/zyada"); FField(mkAdj, { v -> mkAdj = v.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' } }, "0") }
                Column(Modifier.weight(1f)) { FLabel("Doosra kharcha"); FField(other, { other = it }, "0", number = true) }
                Column(Modifier.weight(1f)) { FLabel("Discount"); FField(discount, { discount = it }, "0", number = true) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("GST 3% (GST wale item par)", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(gstOn, { gstOn = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.Ink, checkedThumbColor = C.Gold))
            }
            Glass(Modifier.fillMaxWidth()) {
                Line2("Items", Fmt.rs(c.mainBase))
                if (extraTot > 0) Line2("+ Extra item", Fmt.rs(extraTot))
                Line2("Taxable", Fmt.rs(c.pure))
                if (c.gst > 0) Line2("+ GST", Fmt.rs(c.gst))
                if (c.roundOff != 0.0) Line2("Round off", (if (c.roundOff > 0) "+" else "") + Fmt.rs(c.roundOff, decimals = true))
                Line2("Bill (kul)", Fmt.rs(c.grand), bold = true)
                if (c.og > 0) Line2("− Purana maal", Fmt.rs(c.og), C.Purple)
                if (c.adv > 0) Line2("− Advance mila", Fmt.rs(c.adv), C.Green)
                Line2(if (c.netDue < 0) "Refund dena" else "Abhi lena", Fmt.rs(Math.abs(c.netDue)), if (c.netDue < 0) C.Purple else C.Red, bold = true)
            }
            Spacer(Modifier.height(10.dp))
            FLabel(if (c.side == "diya") "Dena tay hua ₹ (grahak ko)" else "Final bill ₹ (grahak se kitna lena tay hua)")
            FField(finalAmt, { finalAmt = it }, "Hisaab se ${Fmt.rs(if (c.side == "diya") c.need else Math.max(0.0, c.due0))}", number = true, prefix = "₹")
            Text(if (c.side == "diya") "Hisaab se customer ko ${Fmt.rs(c.need)} dena banta hai. Jitna dena tay hua wo likho (khaali = poora), farak round off banega. Ye paisa diya nahi maana jaata: jo abhi diya wo neeche Cash / UPI me likho, baaki khaate me jama rahega."
                else "Advance aur purana maal ke baad hisaab se ${Fmt.rs(Math.max(0.0, c.due0))} banta hai. Jitna tay hua wo likho (jaise ₹4,000), farak round off banega. Ye paisa liya nahi maana jaata: jo liya wo neeche Payment me jodo, baaki udhaar rahega.",
                color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            if (fin == null) { Spacer(Modifier.height(6.dp)); FLabel("Round off (₹)"); FField(roundOff, { v -> roundOff = v.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' } }, "0") }
            if (c.side == "liya" || pays.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FLabel("Payment liya (Cash / UPI, jitni lines chaho)")
                pays.forEachIndexed { k, p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${Fmt.rs(p.amount)}  ${p.mode}", color = C.Green, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.size(20.dp).press { pays.removeAt(k) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FField(payAmt, { payAmt = it }, "Raqam", Modifier.weight(1f), number = true, prefix = "₹")
                    Column(Modifier.width(120.dp)) { FChips(listOf("Cash", "UPI"), payMode) { payMode = it } }
                    Text("+ Jodo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                        val a = payAmt.toDoubleOrNull() ?: 0.0
                        if (a <= 0) err = "Sahi raqam likhein"
                        else if (c.side == "diya") err = "Is bill me customer ko paisa DENA hai. Jo diya wo 'Cash diya / UPI diya' me likho."
                        else { pays.add(OrderBillWriter.Pay(payMode, a)); payAmt = ""; err = null }
                    })
                }
                Text("Baaki udhaar: ${Fmt.rs(Math.max(0.0, c.netDue - c.paid))}", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            }
            if (excess > 0) {
                Spacer(Modifier.height(10.dp))
                FLabel(if (c.side == "diya") "Grahak ko ${Fmt.rs(excess)} dena hai. Abhi kitna diya?" else "${Fmt.rs(excess)} zyada hai. Abhi kitna wapas diya?")
                RefundSplitBox(excess, ref, refCash, { refCash = it }, refUpi, { refUpi = it })
                if (fin == null) Text("Bill me jodo (round off)", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                    roundOff = OrderWriter.jsNum(Math.round(((roundOff.toDoubleOrNull() ?: 0.0) + excess) * 100) / 100.0).toString(); refCash = ""; refUpi = ""
                }.padding(vertical = 8.dp))
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Bill banao", brush = C.greenBrush, textColor = Color.White, busy = busy) { save() }
            Spacer(Modifier.height(18.dp))
        }
    }
}
