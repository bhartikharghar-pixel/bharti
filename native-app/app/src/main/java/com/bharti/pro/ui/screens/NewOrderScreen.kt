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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderSlip
import com.bharti.pro.data.OrderWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.str
import com.bharti.pro.data.list
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

private val GOLD_CATS = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra")
private val SILVER_CATS = listOf("Payal", "Bichhiya", "Kada", "Chain", "Ring", "Bracelet", "Glass / Thali", "Murti")

/** Naya Order (orders.html saveJob): grahak, item(s), purana sona, GST, advance. Stock se item / design photo → website */
@Composable
fun NewOrderScreen(nav: Nav, editId: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()

    // grahak
    var cust by remember { mutableStateOf<Doc?>(null) }
    var cq by remember { mutableStateOf("") }
    var newCust by remember { mutableStateOf(false) }
    var ncName by remember { mutableStateOf("") }; var ncMob by remember { mutableStateOf("") }
    // tareekh (date input jaisa: UTC ka din)
    val todayUtc = LocalDate.now(ZoneOffset.UTC)
    var oDay by remember { mutableStateOf(todayUtc) }
    var dueDay by remember { mutableStateOf(todayUtc.plusDays(10)) }
    val items = remember { mutableStateListOf<LinkedHashMap<String, Any?>>() }
    val ogs = remember { mutableStateListOf<LinkedHashMap<String, Any?>>() }
    val pays = remember { mutableStateListOf<Pair<Double, String>>() }
    var mkAdj by remember { mutableStateOf("") }; var roundOff by remember { mutableStateOf("") }
    var rateLock by remember { mutableStateOf("locked") }
    var advAmt by remember { mutableStateOf("") }; var advMode by remember { mutableStateOf("Cash") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockAsk by remember { mutableStateOf<OrderWriter.Locks?>(null) }
    // v154: har item ki apni photo (item id → data:image...), order ke saath hi save. Alag design photo ka dabba hata.
    val itemPhotos = remember { mutableStateMapOf<String, String>() }
    var savedMsg by remember { mutableStateOf<Pair<String, String>?>(null) }
    // ✏️ Order badlo (orders.html openEditOrder / saveOrderEdit)
    var editOrig by remember { mutableStateOf<Doc?>(null) }
    var ogEditable by remember { mutableStateOf(true) }
    var editItem by remember { mutableStateOf<Pair<Int, Map<String, Any?>>?>(null) }
    var metalAsk by remember { mutableStateOf(false) }
    val editing = editId != null
    LaunchedEffect(editId) {
        val id = editId ?: return@LaunchedEffect
        try {
            val d = Repo.db.collection("orders").document(id).get().await()
            val o = HashMap<String, Any?>(d.data ?: emptyMap()).also { it["_docId"] = d.id; if (it["id"] == null) it["id"] = d.id }
            com.bharti.pro.data.OrderEdit.blockReason(o)?.let { err = "🔒 $it"; return@LaunchedEffect }
            items.clear(); items.addAll(com.bharti.pro.data.OrderEdit.loadItems(o))
            ogs.clear(); ogs.addAll(o.list("oldGoldItems").map { LinkedHashMap(it) })
            Fmt.parse(o["dueDate"])?.atZone(java.time.ZoneId.systemDefault())?.toLocalDate()?.let { dueDay = it }
            Fmt.parse(o["orderDate"])?.atZone(java.time.ZoneId.systemDefault())?.toLocalDate()?.let { oDay = it }
            roundOff = if (anyNum(o["roundOff"]) != 0.0) OrderWriter.jsNum(anyNum(o["roundOff"])).toString() else ""
            rateLock = if (o["rateLock"] == "delivery") "delivery" else "locked"
            ogEditable = com.bharti.pro.data.OrderEdit.canEditOldGold(o)
            editOrig = o
        } catch (e: Exception) { err = "Order nahi khula: " + Repo.friendly(e) }
    }
    LaunchedEffect(editOrig, custs.docs.size) {
        val o = editOrig ?: return@LaunchedEffect
        if (cust == null) cust = custs.docs.firstOrNull { it.str("id") == o.str("customerId") }
    }
    // 📷 Order Book ki parchi se bhara (photo-slip.js createOrderHere)
    val slip = remember { OrderSlip.pending.also { OrderSlip.pending = null } }
    var slipWarns by remember { mutableStateOf<List<String>>(emptyList()) }
    var slipDone by remember { mutableStateOf(false) }
    LaunchedEffect(rates, custs.docs.size) {
        val p = slip ?: return@LaunchedEffect
        if (slipDone || rates.isEmpty() || (p.custId.isNotEmpty() && custs.docs.isEmpty())) return@LaunchedEffect
        slipDone = true; OrderSlip.pending = null
        val known = if (p.custId.isNotEmpty()) custs.docs.firstOrNull { it.str("id") == p.custId } else null
        if (known != null) cust = known else { newCust = true; ncName = p.name; ncMob = p.mobile }
        p.delivery?.let { dueDay = it }
        val b = OrderSlip.build(p, rates, GOLD_CATS, SILVER_CATS)
        items.addAll(b.items)
        if (b.mkAdj != 0.0) mkAdj = OrderWriter.jsNum(b.mkAdj).toString()
        if (p.advance > 0) { pays.add(p.advance to p.advMode) }
        val w = b.warns.toMutableList()
        if (known == null && (p.name.isBlank() || p.mobile.length != 10)) w.add("Grahak ka naam aur 10 ank ka mobile daalo")
        if (p.advance > 0 && p.advGuess) w.add("Parchi par advance ka mode nahi mila, Cash maana hai")
        if (p.delivery == null) w.add("Delivery date nahi likhi thi: aaj se 10 din baad rakhi hai")
        if (p.total > 0 && b.items.isNotEmpty() && b.warns.isEmpty()) {
            val got = OrderWriter.totals(b.items, emptyList(), b.mkAdj, 0.0, 0.0).grand
            if (Math.abs(got - p.total) > 1) w.add("Total ${Fmt.rs(got)} bana, parchi par ${Fmt.rs(p.total)} tha")
        }
        slipWarns = w
    }

    val typedAdv = Math.round(advAmt.toDoubleOrNull() ?: 0.0).toDouble()
    val allPays = pays.toList() + if (typedAdv > 0) listOf(typedAdv to advMode) else emptyList()
    val tot = OrderWriter.totals(items, ogs, mkAdj.toDoubleOrNull() ?: 0.0, roundOff.toDoubleOrNull() ?: 0.0, if (editId != null) anyNum(editOrig?.get("advancePaid")) else allPays.sumOf { it.first })

    fun doSave(l: OrderWriter.Locks) {
        busy = true; err = null
        val cats = items.map { it["category"]?.toString() ?: "" }; val gt = tot.grand; val adv = allPays.sumOf { it.first }
        scope.launch {
            try {
                val cid = cust?.str("id") ?: OrderWriter.newCustomer(ncName, ncMob)
                val sp = slip
                val inv = OrderWriter.saveOrder(cid, items.toList(), ogs.toList(), rates, mkAdj.toDoubleOrNull() ?: 0.0, roundOff.toDoubleOrNull() ?: 0.0,
                    allPays, oDay, dueDay, rateLock, l,
                    extra = if (sp != null) linkedMapOf("bookNo" to sp.bookNo, "viaPhoto" to true) else emptyMap(), photo = sp?.photo ?: "", itemPhotos = itemPhotos.toMap())
                android.widget.Toast.makeText(ctx, "Order save ho gaya: $inv", android.widget.Toast.LENGTH_LONG).show()
                // v129: website jaisa "customer ko WhatsApp?" (number na ho to seedha peeche)
                val mob = (cust?.str("mobile") ?: ncMob).filter { it.isDigit() }
                if (mob.length >= 10) savedMsg = mob to com.bharti.pro.data.OrderMsg.intake(cust?.str("name") ?: ncName, inv, cats, gt, adv) else nav.back()
            } catch (e: Exception) {
                err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e)
            } finally { busy = false }
        }
    }
    fun doEdit() {
        val o = editOrig ?: return
        busy = true; err = null
        scope.launch {
            try {
                val cid = cust?.str("id") ?: OrderWriter.newCustomer(ncName, ncMob)
                val ch = com.bharti.pro.data.OrderEdit.save(o.str("_docId"), cid, dueDay, items.toList(), ogs.toList(), mkAdj.toDoubleOrNull() ?: 0.0,
                    roundOff.toDoubleOrNull() ?: 0.0, ogEditable, rates, custs.docs, itemPhotos.toMap())
                if (ch.isEmpty()) err = "Kuch nahi badla"
                else { android.widget.Toast.makeText(ctx, "Order badal gaya ✅", android.widget.Toast.LENGTH_LONG).show(); nav.back() }
            } catch (e: Exception) {
                err = if (e is IllegalStateException) e.message else "ERROR: " + Repo.friendly(e)
            } finally { busy = false }
        }
    }
    fun save() {
        err = null
        if (editing) {
            if (editOrig == null) return
            if (items.isEmpty()) { err = "Kam se kam ek item rakhein"; return }
            if (cust == null && !newCust) { err = "Customer chunein"; return }
            if (cust == null && (ncName.isBlank() || ncMob.isBlank())) { err = "Naye customer ka naam aur mobile bharein"; return }
            val o = editOrig!!
            if (com.bharti.pro.data.OrderEdit.withKarigar(o) && com.bharti.pro.data.OrderEdit.metalChanged(o.list("orderItems"), items.toList())) { metalAsk = true; return }
            doEdit(); return
        }
        if (items.isEmpty()) { err = "Kam se kam ek order item jodiye"; return }
        if (cust == null && !newCust) { err = "Grahak chuniye"; return }
        if (cust == null && (ncName.isBlank() || ncMob.isBlank())) { err = "Naye grahak ka naam aur mobile daaliye"; return }
        busy = true
        scope.launch {
            val l = try { OrderWriter.locks(oDay, allPays.isNotEmpty()) } catch (_: Exception) { OrderWriter.Locks(null, null) }
            busy = false
            if (l.order != null || l.cash != null) lockAsk = l else doSave(l)
        }
    }

    savedMsg?.let { (mob, msg) ->
        AlertDialog(onDismissRequest = { savedMsg = null; nav.back() }, containerColor = C.Card,
            title = { Text("Order save ho gaya ✅") }, text = { Text("Customer ko WhatsApp par order ki jaankari bhejni hai? Send aap dabayenge.") },
            confirmButton = { TextButton({ savedMsg = null; openWhatsApp(ctx, mob, msg); nav.back() }) { Text("Haan, WhatsApp kholo", color = C.Jama) } },
            dismissButton = { TextButton({ savedMsg = null; nav.back() }) { Text("Abhi nahi", color = C.Text2) } })
    }
    if (metalAsk) AlertDialog(onDismissRequest = { metalAsk = false }, containerColor = C.Card,
        text = { Text("⚠️ Ye order karigar ke paas hai aur item ka purity / wazan badal raha hai.\n\nKarigar ko bhi batana hoga (karigar khate me jo sona diya wo nahi badlega).\n\nSave karein?") },
        confirmButton = { TextButton({ metalAsk = false; doEdit() }) { Text("Haan, save", color = C.Ink) } },
        dismissButton = { TextButton({ metalAsk = false }) { Text("Nahi", color = C.Red) } })

    lockAsk?.let { l ->
        AlertDialog(
            onDismissRequest = { lockAsk = null },
            confirmButton = { TextButton({ lockAsk = null; doSave(l) }) { Text("Haan, agle din par", color = C.Ink) } },
            dismissButton = { TextButton({ lockAsk = null }) { Text("Entry mat karo", color = C.Red) } },
            title = { Text("Din lock hai") },
            text = {
                Text(listOfNotNull(l.order?.let { "${it.why}\nOrder ${it.target.dayOfMonth}/${it.target.monthValue}/${it.target.year} ki date par darj hoga." },
                    l.cash?.let { "${it.why}\nAdvance ki cashbook entry ${it.target.dayOfMonth}/${it.target.monthValue}/${it.target.year} par darj hogi." }).joinToString("\n\n"))
            },
            containerColor = C.Card,
        )
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(if (editing) "Order badlo" else "Naya Order", if (editing) (editOrig?.str("invoiceNo") ?: "") else "Grahak ka custom kaam", onBack = nav::back)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                slip?.let { p ->
                    Glass(Modifier.fillMaxWidth()) {
                        CardTitle("📷 Parchi se bhara")
                        Text(listOfNotNull(p.name.takeIf { it.isNotBlank() }, p.bookNo.takeIf { it.isNotBlank() }?.let { "OD $it" },
                            p.total.takeIf { it > 0 }?.let { Fmt.rs(it) }, p.advance.takeIf { it > 0 }?.let { "advance ${Fmt.rs(it)}" }).joinToString(" · "),
                            color = C.Text, style = MaterialTheme.typography.titleSmall)
                        slipWarns.forEach { Text("• $it", color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp)) }
                        Text("Aaj ka bhav laga hai, making itni rakhi hai ki total parchi ke barabar aaye. Parchi ki photo order ke saath lagegi. Sab dekh kar neeche Order save karo dabao.",
                            color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                // ---------- grahak ----------
                Glass(Modifier.fillMaxWidth()) {
                    CardTitle("Grahak") {
                        Text(if (newCust) "Purana chuno" else "+ Naya grahak", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { newCust = !newCust; cust = null })
                    }
                    val c = cust
                    when {
                        c != null -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text(c.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
                        }
                        newCust -> {
                            FField(ncName, { ncName = it }, "Naam")
                            Spacer(Modifier.height(8.dp))
                            FField(ncMob, { ncMob = it.take(10) }, "Mobile (10 ank)", digitsOnly = true)
                        }
                        else -> {
                            SearchBox(cq, { cq = it }, "Naam ya mobile")
                            val qq = cq.trim().lowercase(); val dg = qq.filter { it.isDigit() }
                            if (qq.length >= 2) custs.docs.filter { it.str("name").lowercase().contains(qq) || (dg.length >= 3 && it.str("mobile").contains(dg)) }.take(6).forEach { r ->
                                Row(Modifier.fillMaxWidth().press { cust = r; cq = "" }.padding(vertical = 8.dp)) {
                                    Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Text(r.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (editing) Column(Modifier.weight(1f)) { FLabel("Order date (nahi badlegi)"); Text("${oDay.dayOfMonth}/${oDay.monthValue}/${oDay.year}", color = C.Text2, style = MaterialTheme.typography.titleSmall) }
                        else DateBtn("Order date", oDay, { oDay = it }, Modifier.weight(1f))
                        DateBtn("Delivery date", dueDay, { dueDay = it }, Modifier.weight(1f))
                    }
                }

                // ---------- items ----------
                if (items.isNotEmpty()) Glass(Modifier.fillMaxWidth()) {
                    CardTitle("Order items (${items.size})")
                    items.forEachIndexed { idx, i ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            ItemThumb(i, itemPhotos[i["id"]?.toString()]) // v154
                            Column(Modifier.weight(1f)) {
                                Text("${i["category"]} • ${i["description"]}", color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${gram3(anyNum(i["netWt"]))} ${i["purity"]} • ₹${OrderWriter.jsNum(anyNum(i["rate"]))}/g • Mk ${Fmt.rs(anyNum(i["makingTotal"]))}" +
                                    (if (i["metal"] == "Silver") " • Chandi" else ""), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(Fmt.rs(anyNum(i["baseTotal"]) + anyNum(i["stoneAmt"])), color = C.Text, style = MaterialTheme.typography.titleSmall)
                            // GST dabao = is item ka GST chalu / band (orders.html toggleItemGst)
                            val gOn = OrderWriter.itemGstOn(i, false)
                            Text("GST", color = if (gOn) C.GoldDeep else C.Text3, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                textDecoration = if (gOn) null else TextDecoration.LineThrough,
                                modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(if (gOn) C.GoldSoft else C.Field)
                                    .press { items[idx] = LinkedHashMap(i).also { m -> m["gstOn"] = !gOn } }.padding(horizontal = 9.dp, vertical = 3.dp))
                            if (editing && i["fromStock"] != true && i["stockId"] == null)
                                Text("✏️", modifier = Modifier.padding(start = 8.dp).press { editItem = idx to i; items.removeAt(idx) })
                            Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.padding(start = 8.dp).size(20.dp).press { items.removeAt(idx) })
                        }
                    }
                }
                if (editing) editOrig?.let { o ->
                    Text((if (com.bharti.pro.data.OrderEdit.withKarigar(o)) "⚠️ Ye order karigar ke paas hai — item ka sona/chandi, purity ya wazan badla to karigar ko bhi batana hoga.\n" else "") +
                        "Item badalne ke liye ✏️ dabayein — wo neeche box me aa jayega, badal kar \"+ Item jodo\" dabayein. Fixed bhav aur order date yahan nahi badlenge.",
                        color = C.Text3, style = MaterialTheme.typography.bodySmall)
                }
                ItemForm(rates, editItem, editItem?.second?.get("id")?.let { itemPhotos[it.toString()] } ?: "") { itm, ph ->
                    items.add(itm); if (ph.isNotEmpty()) itemPhotos[itm["id"].toString()] = ph; editItem = null
                }
                if (!editing) OrderStockPick(rates, items.mapNotNull { it["stockId"]?.toString() }) { items.add(it) }

                // ---------- purana maal ----------
                if (editing && !ogEditable) Glass(Modifier.fillMaxWidth()) {
                    CardTitle("Purana maal (exchange)")
                    ogs.forEach { o -> Text("${o["description"]} • ${gram3(anyNum(o["netWt"]))} × ${o["purity"]} = ${Fmt.rs(anyNum(o["value"]))}", color = C.Text, style = MaterialTheme.typography.bodySmall) }
                    Text("🔒 Purana sona/chandi order ke din (${Fmt.date(editOrig?.get("orderDate"))}) ke hisaab me chadh chuka hai, yahan nahi badlega. Badalna ho to \"Bill banao\" karte waqt badlein.",
                        color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                } else OldGoldForm(rates, ogs, defaultSilver = items.isNotEmpty() && items.all { it["metal"] == "Silver" })

                // ---------- hisaab ----------
                Glass(Modifier.fillMaxWidth()) {
                    CardTitle("Bhav aur hisaab")
                    if (editing) Text(if (rateLock == "delivery") "Delivery ke din ka bhav (nahi badlega)" else "Bhav fix (nahi badlega)", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    else FChips(listOf("Bhav fix (aaj ka)", "Delivery ke din ka bhav"), if (rateLock == "delivery") "Delivery ke din ka bhav" else "Bhav fix (aaj ka)") {
                        rateLock = if (it.startsWith("Delivery")) "delivery" else "locked"
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("GST har item par alag chuna jata hai (item jodte waqt, ya list me GST dabakar)", color = C.GoldDeep, style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { FLabel("Making kam/zyada (₹)"); FField(mkAdj, { v -> mkAdj = v.filter { it.isDigit() || it == '.' || it == '-' } }, "-500 / 200") }
                        Column(Modifier.weight(1f)) { FLabel("Round off (₹)"); FField(roundOff, { v -> roundOff = v.filter { it.isDigit() || it == '.' || it == '-' } }, "0") }
                    }
                    Spacer(Modifier.height(10.dp))
                    Line2("Order ki raqam", Fmt.rs(tot.base))
                    if (tot.gst > 0) Line2("+ GST", Fmt.rs(tot.gst))
                    Line2("Kul", Fmt.rs(tot.grand), bold = true)
                    if (tot.og > 0) Line2("− Purana maal", Fmt.rs(tot.og), C.Purple)
                    if (tot.adv > 0) Line2("− Advance", Fmt.rs(tot.adv), C.Green)
                    Line2(if (tot.pending < 0) "Refund dena (andaaz)" else "Baaki (andaaz)", Fmt.rs(Math.abs(tot.pending)), if (tot.pending < 0) C.Purple else C.Red, bold = true)
                }

                // ---------- advance ----------
                if (editing) Glass(Modifier.fillMaxWidth()) {
                    CardTitle("🔒 Advance jama (badlega nahi)")
                    val ps = editOrig?.list("payments") ?: emptyList()
                    if (ps.isEmpty()) Text("Abhi koi advance nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    ps.forEach { p -> Line2("${Fmt.date(p["date"])} ${p.str("mode")}", Fmt.rs(anyNum(p["amount"])), C.Green) }
                    Line2("Kul", Fmt.rs(anyNum(editOrig?.get("advancePaid"))), C.Green, bold = true)
                    Text("Naya advance order kholkar \"+ Advance / payment jama\" se jodein.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                } else Glass(Modifier.fillMaxWidth()) {
                    CardTitle("Advance")
                    pays.forEachIndexed { k, (a, m) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${Fmt.rs(a)}  $m", color = C.Green, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.size(20.dp).press { pays.removeAt(k) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FField(advAmt, { advAmt = it }, "Raqam", Modifier.weight(1f), digitsOnly = true, prefix = "₹")
                        Text("+ Jodo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                            if (typedAdv > 0) { pays.add(typedAdv to advMode); advAmt = "" }
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                    FChips(listOf("Cash", "UPI"), advMode) { advMode = it }
                    Text("🔒 Order save hone ke baad payment badli ya hatayi nahi ja sakti. Har mode ki alag cashbook entry banegi.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }

                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
                FButton(if (editing) "Save Changes" else "Order save karo", busy = busy) { save() }
                if (editing) Text("Order ki design photo badalni ho to order kholkar wahin badlein. Item ki photo ✏️ se.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                Spacer(Modifier.height(20.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun ItemForm(rates: Map<String, Any?>, prefill: Pair<Int, Map<String, Any?>>? = null, prefillPhoto: String = "", onAdd: (LinkedHashMap<String, Any?>, String) -> Unit) {
    var metal by remember { mutableStateOf("Gold") }
    val silver = metal == "Silver"
    var cat by remember { mutableStateOf(GOLD_CATS.first()) }
    var desc by remember { mutableStateOf("") }; var size by remember { mutableStateOf("") }
    var purity by remember { mutableStateOf("22K") }
    var rate by remember { mutableStateOf("") }
    var gross by remember { mutableStateOf("") }; var stone by remember { mutableStateOf("") }
    var mkType by remember { mutableStateOf("pct") }; var mkVal by remember { mutableStateOf("12") }
    var owner by remember { mutableStateOf("customer") }
    var gstOn by remember { mutableStateOf(true) }
    var sPcs by remember { mutableStateOf("") }; var sDesc by remember { mutableStateOf("") }; var sAmt by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    val purities = if (silver) OrderWriter.silverPurities(rates) else OrderWriter.goldPurities(rates)
    // v154: category / purity dropdown + nayi; har item ki photo
    // ✏️ editOrderItemRow: item wapas box me (apne aap bhav / making na badle)
    val hold = remember { booleanArrayOf(false) }
    val ccV by remember { Repo.setting(com.bharti.pro.data.OrderCats.KEY) }.collectAsStateWithLifecycle()
    val baseCats = if (silver) SILVER_CATS else GOLD_CATS
    val hidV by remember { Repo.setting(com.bharti.pro.data.CatHide.KEY) }.collectAsStateWithLifecycle() // v175
    val cats = com.bharti.pro.data.CatHide.shown(metal, com.bharti.pro.data.OrderCats.list(baseCats, ccV, metal), hidV)
    LaunchedEffect(cats.size) { if (!hold[0] && cat !in cats && cat == baseCats.first()) cat = cats.first() }
    var addCat by remember { mutableStateOf(false) }; var addPur by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf("") }                       // nayi photo
    var keep by remember { mutableStateOf<Pair<String, String>?>(null) } // order badlo: pehle se judi (photoId, photoThumb)
    LaunchedEffect(prefill) {
        val i = prefill?.second ?: return@LaunchedEffect
        hold[0] = true
        photo = prefillPhoto
        keep = if (prefillPhoto.isEmpty() && com.bharti.pro.data.OrderItemPhoto.has(i)) (i["photoId"]?.toString().orEmpty() to i["photoThumb"]?.toString().orEmpty()) else null
        metal = if (if (i["metal"] != null && i["metal"] != "") i["metal"] == "Silver" else OrderWriter.isSilverPurity(i["purity"]?.toString() ?: "")) "Silver" else "Gold"
        cat = i["category"]?.toString() ?: cat
        desc = i["description"]?.toString() ?: ""; size = i["size"]?.toString() ?: ""
        i["purity"]?.toString()?.takeIf { it.isNotEmpty() }?.let { purity = it }
        rate = OrderWriter.jsNum(anyNum(i["rate"])).toString()
        val net = anyNum(i["netWt"]); val st = anyNum(i["stoneWt"])
        gross = OrderWriter.jsNum(anyNum(i["grossWt"]).takeIf { it != 0.0 } ?: (net + st)).toString()
        stone = OrderWriter.jsNum(st).toString()
        val (t, v) = com.bharti.pro.data.OrderEdit.makingOf(i)
        mkType = t; mkVal = OrderWriter.jsNum(v).toString()
        owner = i["stoneOwner"]?.toString()?.ifEmpty { null } ?: "customer"
        sPcs = i["custStonePcs"]?.let { OrderWriter.jsNum(anyNum(it)).toString() } ?: ""
        sDesc = i["custStoneDesc"]?.toString() ?: ""
        sAmt = OrderWriter.jsNum(anyNum(i["stoneAmt"])).toString()
        gstOn = OrderWriter.itemGstOn(i, true)
    }
    LaunchedEffect(metal) {
        if (hold[0]) return@LaunchedEffect
        cat = cats.first()
        purity = if (silver) "Silver 92.5" else "22K"
        mkVal = if (silver) "25" else "12"
    }
    LaunchedEffect(purity, rates) { if (hold[0]) return@LaunchedEffect; val r = OrderWriter.ratePerGram(purity, rates); rate = if (r > 0) OrderWriter.jsNum(r).toString() else "" }

    val g = gross.toDoubleOrNull() ?: 0.0; val s = stone.toDoubleOrNull() ?: 0.0
    val net = Math.max(0.0, g - s); val rt = rate.toDoubleOrNull() ?: 0.0
    val goldVal = net * rt
    val mk = if (mkType == "pct") goldVal * ((mkVal.toDoubleOrNull() ?: 0.0) / 100) else net * (mkVal.toDoubleOrNull() ?: 0.0)
    val stAmt = if (s > 0 && owner == "shop") (sAmt.toDoubleOrNull() ?: 0.0) else 0.0

    var warn by remember { mutableStateOf<List<String>>(emptyList()) } // v159
    fun jodo() {
        val made = OrderWriter.makeItem(OrderWriter.ItemIn(cat, desc, purity, metal, size, g, s, rt, mkType, mkVal.toDoubleOrNull() ?: 0.0,
            owner, sPcs.toIntOrNull() ?: 0, sDesc, sAmt.toDoubleOrNull() ?: 0.0, gstOn))
        keep?.let { (id, th) -> if (id.isNotEmpty()) made["photoId"] = id; if (th.isNotEmpty()) made["photoThumb"] = th }
        onAdd(made, photo)
        photo = ""; keep = null
        desc = ""; size = ""; gross = ""; stone = ""; sPcs = ""; sDesc = ""; sAmt = ""; owner = "customer"; mkType = "pct"; mkVal = if (silver) "25" else "12"; hold[0] = false
    }
    if (warn.isNotEmpty()) OrderWarnDialog(warn, { warn = emptyList(); jodo() }) { warn = emptyList() }
    if (addCat) NewOrderCatDialog(metal, baseCats, { cat = it; addCat = false }) { addCat = false }
    if (addPur) NewOrderPurityDialog(metal, { hold[0] = false; purity = it; addPur = false }) { addPur = false }
    Glass(Modifier.fillMaxWidth()) {
        CardTitle("Item jodo")
        Seg(listOf("Sona", "Chandi"), if (silver) "Chandi" else "Sona", { hold[0] = false; metal = if (it == "Chandi") "Silver" else "Gold" })
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1.2f)) {
                FLabel("Item")
                OrderDrop(cat, cats.let { l -> if (cat in l) l else l + cat }, "+ Nayi category", onSel = { cat = it }) { addCat = true }
            }
            Column(Modifier.weight(1f)) {
                FLabel("Purity")
                OrderDrop(purity, purities.let { l -> if (purity in l) l else l + purity }, "+ Nayi purity", onSel = { hold[0] = false; purity = it }) { addPur = true }
            }
        }
        Spacer(Modifier.height(8.dp))
        FField(desc, { desc = it }, if (silver) "Design (jaise Payal jodi, Kada)" else "Design (jaise Mens Gold Ring)")
        Spacer(Modifier.height(8.dp))
        FField(size, { size = it }, "Size / naap (jaise 14 / 20 inch)")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { FLabel("Gross (g)"); FField(gross, { gross = it }, "0.000", number = true) }
            Column(Modifier.weight(1f)) { FLabel("Stone (g)"); FField(stone, { stone = it }, "0", number = true) }
            Column(Modifier.weight(1f)) { FLabel("Bhav ₹/g"); FField(rate, { rate = it }, "Rate", number = true) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) { FLabel("Making"); FChips(listOf("%", "₹/g"), if (mkType == "pct") "%" else "₹/g") { mkType = if (it == "%") "pct" else "per_gram" } }
            Column(Modifier.weight(1f)) { FField(mkVal, { mkVal = it }, "12", number = true) }
        }
        if (s > 0) {
            Spacer(Modifier.height(8.dp))
            FLabel("Stone kiska?")
            FChips(listOf("Customer ka", "Dukan ka"), if (owner == "customer") "Customer ka" else "Dukan ka") { owner = if (it == "Customer ka") "customer" else "shop" }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(sPcs, { sPcs = it }, "Pcs", Modifier.weight(0.6f), digitsOnly = true)
                FField(sDesc, { sDesc = it }, "Stone kaisa", Modifier.weight(1.4f))
            }
            if (owner != "customer") { Spacer(Modifier.height(6.dp)); FField(sAmt, { sAmt = it }, "Stone ka paisa", number = true, prefix = "₹") }
            Text("Sona (iska bill): ${gram3(net)} | Stone: ${gram3(s)} | Kul: ${gram3(g)}", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("GST 3% lagao", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(gstOn, { gstOn = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.Ink, checkedThumbColor = C.Gold))
        }
        val itB = goldVal + mk + stAmt
        val itG = if (gstOn) Math.round(itB * 0.03).toDouble() else 0.0
        Text("Item andaaz: ${Fmt.rs(Math.round(itB + itG).toDouble())}" + if (itG > 0) " (GST ${Fmt.rs(itG)} ke saath)" else " (bina GST)",
            color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
        err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(8.dp))
        ItemPhotoRow(photo, keep?.second.orEmpty(), { photo = it; if (it.isNotEmpty()) keep = null }) { keep = null }
        Spacer(Modifier.height(8.dp))
        FButton("+ Item jodo", brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) {
            err = null
            if (desc.isBlank() || g <= 0) { err = "Design aur Gross wazan bharein"; return@FButton }
            val w = com.bharti.pro.data.OrderWarn.check(desc, purity, silver, goldVal, mk, mkType, mkVal.toDoubleOrNull() ?: 0.0)
            if (w.isEmpty()) jodo() else warn = w
        }
    }
}

@Composable
private fun OldGoldForm(rates: Map<String, Any?>, ogs: MutableList<LinkedHashMap<String, Any?>>, defaultSilver: Boolean) {
    var metal by remember { mutableStateOf(if (defaultSilver) "Silver" else "Gold") }
    val silver = metal == "Silver"
    var desc by remember { mutableStateOf("") }; var gross by remember { mutableStateOf("") }; var stone by remember { mutableStateOf("") }
    var pp by remember { mutableStateOf("") }; var rate by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(metal, rates) {
        val r = if (silver) Math.round(anyNum(rates["rateSilver"]) / 1000).toDouble() else Math.round(anyNum(rates["rate24k"]) / 10).toDouble()
        rate = OrderWriter.jsNum(r).toString()
    }
    val g = gross.toDoubleOrNull() ?: 0.0; val s = stone.toDoubleOrNull() ?: 0.0; val p = pp.toDoubleOrNull() ?: 0.0; val r = rate.toDoubleOrNull() ?: 0.0
    val net = Math.max(0.0, g - s); val fine = Math.round(net * p / 100 * 1000) / 1000.0
    Glass(Modifier.fillMaxWidth()) {
        CardTitle("Purana maal (exchange)") { if (ogs.isNotEmpty()) Text(Fmt.rs(ogs.sumOf { anyNum(it["value"]) }), color = C.Purple, style = MaterialTheme.typography.titleSmall) }
        ogs.forEachIndexed { k, o ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${o["description"]}" + if (o["metal"] == "Silver") " (Chandi)" else "", color = C.Text, style = MaterialTheme.typography.titleSmall)
                    Text("${gram3(anyNum(o["netWt"]))} × ${o["purity"]} = ${gram3(anyNum(o["fineWt"]))} pure", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                }
                Text(Fmt.rs(anyNum(o["value"])), color = C.Purple, style = MaterialTheme.typography.titleSmall)
                Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.padding(start = 8.dp).size(20.dp).press { ogs.removeAt(k) })
            }
        }
        Seg(listOf("Purana sona", "Purani chandi"), if (silver) "Purani chandi" else "Purana sona", { metal = if (it == "Purani chandi") "Silver" else "Gold" })
        Spacer(Modifier.height(8.dp))
        FField(desc, { desc = it }, if (silver) "Purani chandi (jaise tooti payal)" else "Purana item (jaise 2 tooti ring)")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { FLabel("Wazan (g)"); FField(gross, { gross = it }, "0.000", number = true) }
            Column(Modifier.weight(1f)) { FLabel("Kam (g)"); FField(stone, { stone = it }, "0", number = true) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { FLabel("Purity %"); FField(pp, { pp = it }, if (silver) "70" else "75", number = true) }
            Column(Modifier.weight(1f)) { FLabel(if (silver) "Bhav chandi /g" else "Bhav 24K /g"); FField(rate, { rate = it }, "Rate", number = true) }
        }
        if (g > 0) Text("${String.format(Locale.US, "%.3f", g)} − ${String.format(Locale.US, "%.3f", s)} = ${gram3(net)} × ${pp}% = ${gram3(fine)} pure × ₹$rate = ${Fmt.rs(Math.round(fine * r).toDouble())}",
            color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(8.dp))
        FButton(if (silver) "+ Purani chandi jodo" else "+ Purana sona jodo", brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) {
            err = null
            when {
                g <= 0 -> err = (if (silver) "Purani chandi" else "Old Gold") + " ka wazan bharein"
                p <= 0 || p > 100 -> err = "Purity % sahi bharein (jaise 75)"
                s >= g -> err = "Kam (stone/mitti) wazan se zyada nahi ho sakta"
                else -> { ogs.add(OrderWriter.makeOldGold(desc, metal, p, r, g, s)); desc = ""; gross = ""; stone = ""; pp = "" }
            }
        }
    }
}

