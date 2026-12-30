package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.BillWriter
import com.bharti.pro.data.Calc
import com.bharti.pro.data.CartLine
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Payment
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Avatar
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.util.Locale

private val MODES = listOf("Cash", "UPI", "Bank Transfer", "Card")

/** Naya Bill (website ke Sales > Bill jaisa): Customer → Barcode se item → Cart → Payment → Save */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewBillScreen(nav: Nav) {
    val sm = Repo.isSalesman
    val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val ratesRaw by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val defaults by remember { Repo.setting("billing_defaults") }.collectAsStateWithLifecycle()
    val modesRaw by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val rates = ratesRaw as? Map<*, *>
    val modes = modesRaw as? Map<*, *>
    val gstDefault = anyNum((defaults as? Map<*, *>)?.get("gst")).let { if (it > 0) it else 3.0 }

    var cust by remember { mutableStateOf<Doc?>(null) }
    var custQ by remember { mutableStateOf("") }
    var cnName by remember { mutableStateOf("") }   // v93 Naam khaana
    var cnMob by remember { mutableStateOf("") }    // v93 Mobile khaana
    var newCust by remember { mutableStateOf(false) }
    var ncName by remember { mutableStateOf("") }
    var ncMob by remember { mutableStateOf("") }
    var itemQ by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf<Doc?>(null) }
    val cart = remember { mutableStateListOf<CartLine>() }
    val olds = remember { mutableStateListOf<com.bharti.pro.data.OldLine>() }
    var oldSheet by remember { mutableStateOf(false) }
    var customSheet by remember { mutableStateOf(false) }
    var applyGst by remember { mutableStateOf(true) }
    var disc by remember { mutableStateOf("") }
    val pays = remember { mutableStateListOf<Payment>() }
    // v90: bhara bill swipe se na chhoote (SwipeTabs.kt)
    androidx.compose.runtime.SideEffect { SwipeTabs.block = cart.isNotEmpty() || olds.isNotEmpty() || pays.isNotEmpty() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { SwipeTabs.block = false } }
    var payMode by remember { mutableStateOf("Cash") }
    var payAmt by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var askDue by remember { mutableStateOf(false) }
    var askLock by remember { mutableStateOf<Writer.Lock?>(null) }
    var done by remember { mutableStateOf<BillWriter.Result?>(null) }
    // 📷 Sale ki parchi se bhara (SaleSlip.kt)
    var slip by remember { mutableStateOf(com.bharti.pro.data.SaleSlip.pending.also { com.bharti.pro.data.SaleSlip.pending = null }) }
    var slipWarns by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(com.bharti.pro.data.SaleSlip.seq) { // v189: bol kar bana bill, Naya Bill pehle se khula (khaali) ho tab bhi
        val p = com.bharti.pro.data.SaleSlip.pending ?: return@LaunchedEffect
        if (cart.isNotEmpty() || olds.isNotEmpty() || pays.isNotEmpty()) return@LaunchedEffect
        com.bharti.pro.data.SaleSlip.pending = null; cust = null; cnName = ""; cnMob = ""; disc = ""; payAmt = ""; slipWarns = null; slip = p
    }
    LaunchedEffect(rates, inv.docs.size, custs.docs.size, slip) {
        val slip = slip // is chaal ka
        if (slip == null || slipWarns != null || rates.isNullOrEmpty() || inv.docs.isEmpty() || custs.docs.isEmpty()) return@LaunchedEffect
        val b = com.bharti.pro.data.SaleSlip.build(slip, inv.docs, custs.docs, rates, modes, gstDefault, applyGst)
        if (b.cust != null) cust = b.cust else if (slip.voice) { newCust = false; cnName = b.name; cnMob = b.mobile } else { newCust = true; ncName = b.name; ncMob = b.mobile }
        cart.addAll(b.lines); olds.addAll(b.olds); pays.addAll(b.pays)
        if (b.discount > 0 && !sm) disc = com.bharti.pro.data.OrderWriter.jsNum(b.discount).toString()
        slipWarns = b.warns + (if (b.discount > 0 && sm) listOf("Parchi par discount hai, salesman discount nahi de sakta") else emptyList())
    }

    // Bill edit (BillEdit.kt): Sales ke bill se purana bill bhara khulta hai
    val edit = remember { com.bharti.pro.data.BillEdit.pending.also { com.bharti.pro.data.BillEdit.pending = null }?.let { com.bharti.pro.data.BillEdit.Session(it) } }
    var askOver by remember { mutableStateOf(false) }
    var roundOff by remember { mutableStateOf(0.0) } // v131: website round-off (likha total)
    var roundTarget by remember { mutableStateOf("") }
    var askRound by remember { mutableStateOf<Double?>(null) }
    var saveAgain by remember { mutableStateOf(false) } // v131: likha paisa judne ke baad taaza hisaab se save
    var huidAsk by remember { mutableStateOf<List<Int>?>(null) } // v131: bina HUID wale sone ke item (askMissingHuid)
    var askNewOver by remember { mutableStateOf(false) }
    var askDena by remember { mutableStateOf(false) } // v182
    var smOver by remember { mutableStateOf(false) }
    var newOverAdv by remember { mutableStateOf(false) }
    LaunchedEffect(custs.docs.size) {
        val e = edit ?: return@LaunchedEffect
        if (e.loaded || custs.docs.isEmpty()) return@LaunchedEffect
        e.loaded = true
        cust = custs.docs.firstOrNull { it.str("id") == e.custId }
        cart.addAll(e.lines); olds.addAll(e.olds); applyGst = e.applyGst
        if (e.discount > 0) disc = com.bharti.pro.data.OrderWriter.jsNum(e.discount).toString()
        roundOff = e.roundOff // v131: editSale billRoundOff = sale.roundOff
    }

    val sub = cart.sumOf { it.baseAmount }
    val gst = if (applyGst) cart.sumOf { it.gstAmount } else 0.0
    val discount = if (sm) 0.0 else (disc.toDoubleOrNull() ?: 0.0)
    val oldTot = olds.sumOf { it.value }
    // BC wallet (BcWallet.kt): grahak chunte hi wallet + poori hui BC padho
    var bc by remember { mutableStateOf<com.bharti.pro.data.BcWallet.Info?>(null) }
    var useBc by remember { mutableStateOf(false) }
    LaunchedEffect(cust?.str("id")) { bc = null; useBc = false; cust?.str("id")?.let { id -> bc = runCatching { com.bharti.pro.data.BcWallet.load(id) }.getOrNull()?.let { edit?.bcFor(it) ?: it }; useBc = edit?.bcOnFor(id) ?: false } }
    val bcAmt = com.bharti.pro.data.BcWallet.applied(bc, useBc, sub + gst - oldTot - discount, edit?.lockedFor(cust?.str("id")) ?: 0.0)
    val preRound = sub + gst - oldTot - discount - bcAmt
    val grand = com.bharti.pro.data.SaleRules.grand(preRound, roundOff)
    val paid = pays.sumOf { it.amount } + (edit?.oldPaid() ?: 0.0)
    val due = grand - paid

    val inCart = cart.map { it.invId }.toSet()
    val itemResults = remember(inv.docs, itemQ, inCart) {
        val t = itemQ.trim().uppercase()
        if (t.length < 2) emptyList() else inv.docs.filter { it.str("status") == "stock" && it.str("id") !in inCart }.filter {
            it.str("barcode").uppercase().contains(t) || it.str("huid").uppercase().contains(t) || it.str("category").uppercase().contains(t) || it.str("name").uppercase().contains(t)
        }.take(12)
    }
    val custResults = remember(custs.docs, custQ, cnName, cnMob) {
        val n = cnName.trim().lowercase(); val d = cnMob.filter { it.isDigit() }
        val q = custQ.trim().lowercase(); val qd = q.filter { it.isDigit() }
        when {
            n.length >= 2 || d.length >= 3 -> custs.docs.filter {
                (n.length < 2 || it.str("name").lowercase().contains(n)) && (d.length < 3 || it.str("mobile").contains(d))
            }.take(6)
            q.length >= 2 -> custs.docs.filter { it.str("name").lowercase().contains(q) || (qd.length >= 3 && it.str("mobile").contains(qd)) }.take(6)
            else -> emptyList()
        }
    }

    fun doSave(lock: Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try {
                done = if (edit != null) com.bharti.pro.data.BillEdit.save(edit, cust!!.str("id"), cart.toList(), applyGst, discount, pays.toList(), modes, rates, lock?.target, olds.toList(), bc, bcAmt, roundOff)
                    else BillWriter.save(cust!!.str("id"), cart.toList(), applyGst, discount, pays.toList(), modes, rates, lock?.target, olds.toList(), bc, bcAmt, newOverAdv, roundOff)
            } catch (e: Exception) { err = "Bill save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    fun lockThenSave() {
        busy = true
        scope.launch { val l = BillWriter.lockFor(); busy = false; if (l != null) askLock = l else doSave(null) }
    }
    fun afterDue() { // v131: website saveSale me askMissingHuid pehle (Settings me HUID column chalu ho tab)
        busy = true
        scope.launch {
            val miss = if (com.bharti.pro.data.SaleRules.huidColOn()) cart.indices.filter { com.bharti.pro.data.SaleRules.huidNeeded(cart[it]) } else emptyList()
            busy = false
            if (miss.isNotEmpty()) huidAsk = miss else lockThenSave()
        }
    }
    fun save() {
        err = null
        // v131: website saveSale — payment khaane me likha paisa (+ Jodo na dabaya ho) bhi jud jaye
        payAmt.toDoubleOrNull()?.takeIf { it != 0.0 && cust != null }?.let { a -> pays.add(Payment(payMode, if (grand < 0) -Math.abs(a) else Math.abs(a))); payAmt = ""; saveAgain = true; return }
        when {
            cust == null && cnName.isNotBlank() -> { // v93: Naam / Mobile khaane se naya grahak (same mobile ho to wahi grahak)
                busy = true
                scope.launch {
                    try {
                        val d = cnMob.filter { it.isDigit() }.takeLast(10)
                        val ex = if (d.length == 10) custs.docs.firstOrNull { it.str("mobile").filter { c -> c.isDigit() }.takeLast(10) == d } else null
                        cust = ex ?: BillWriter.newCustomer(cnName, cnMob, custs.docs).let { id -> mapOf("id" to id, "name" to cnName.trim(), "mobile" to d, "_docId" to id) }
                        cnName = ""; cnMob = ""
                    } catch (e: Exception) { err = e.message } finally { busy = false }
                    if (cust != null) save()
                }
            }
            cust == null -> err = "Pehle customer chuniye"
            cart.isEmpty() && olds.isEmpty() -> err = "Cart khaali hai"
            grand < 0 && paid < grand - 0.5 -> err = "Wapas (${Fmt.rs(-paid)}) dene ki rakam ${Fmt.rs(-grand)} se zyada hai"
            edit != null && grand >= 0 && paid > grand + 0.5 -> askOver = true
            grand >= 0 && paid > grand + 0.5 -> if (sm) smOver = true else askNewOver = true
            sm && due > 0.5 -> err = "Abhi ${Fmt.rs(due)} baaki hai. Salesman udhaar bill nahi bana sakta - pura paisa lo."
            grand < 0 && due < -0.5 -> askDena = true // v182: pehle minus baaki chupchap save hota tha
            due > 0.5 -> askDue = true
            else -> afterDue()
        }
    }

    LaunchedEffect(Unit) { Repo.setting("gold_categories"); Repo.setting("silver_categories") } // sona / chaandi pehchaan category se (SaleRules.catMetal)
    LaunchedEffect(saveAgain) { if (saveAgain) { saveAgain = false; save() } }
    huidAsk?.let { miss ->
        HuidAskDialog(miss.map { cart[it] }, onDone = { vals ->
            huidAsk = null
            if (vals != null) miss.forEachIndexed { k, i -> val h = vals[k]; if (h.isNotEmpty()) { val l = cart[i]; cart[i] = l.copy(huid = h); scope.launch { com.bharti.pro.data.SaleRules.saveHuidToStock(l, h) } } }
            lockThenSave()
        }, onClose = { huidAsk = null })
    }
    askRound?.let { t ->
        AlertDialog(onDismissRequest = { askRound = null }, containerColor = C.Card,
            confirmButton = { TextButton({ roundOff = com.bharti.pro.data.SaleRules.roundOffFor(t, preRound); askRound = null; roundTarget = "" }) { Text("Haan", color = C.Ink) } },
            dismissButton = { TextButton({ askRound = null; roundTarget = "" }) { Text("Nahi", color = C.Text2) } },
            text = { val d = com.bharti.pro.data.SaleRules.roundOffFor(t, preRound); Text("${Fmt.rs(Math.abs(d))} ka round-off (${if (d < 0) "kam" else "zyada"}) karna hai?\n\nBill ${Fmt.rs(Math.round(preRound).toDouble())} se ${Fmt.rs(Math.round(t).toDouble())} ho jayega.") })
    }
    if (askNewOver) BillEditOverDialog(paid - grand, onPick = { a -> askNewOver = false; newOverAdv = a; afterDue() }, onClose = { askNewOver = false })
    if (smOver) AlertDialog(onDismissRequest = { smOver = false }, containerColor = C.Card,
        confirmButton = { TextButton({ smOver = false; newOverAdv = false; afterDue() }) { Text("Theek hai, save karo", color = C.Ink) } },
        dismissButton = { TextButton({ smOver = false }) { Text("Nahi", color = C.Text2) } },
        text = { Text("Customer ne ${Fmt.rs(Math.round((paid - grand) * 100) / 100.0)} zyada diya hai - itna Cash wapas karein (Cashbook OUT).") })
    if (askOver) BillEditOverDialog(paid - grand, onPick = { a -> askOver = false; edit?.overAdv = a; afterDue() }, onClose = { askOver = false })
    if (askDena) DenaDialog(Math.round(-due * 100) / 100.0, canAdv = !sm, onPick = { w ->
        askDena = false
        newOverAdv = w == "ADV"; edit?.overAdv = w == "ADV"
        if (w != "ADV") pays.add(Payment(w, Math.round(due * 100) / 100.0))
        afterDue()
    }, onClose = { askDena = false })
    if (askDue) AlertDialog(
        onDismissRequest = { askDue = false },
        confirmButton = { TextButton({ askDue = false; afterDue() }) { Text("Haan, udhaar me", color = C.Ink) } },
        dismissButton = { TextButton({ askDue = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("Baaki rahega") },
        text = { Text("Customer ka ${Fmt.rs(due)} baaki rahega aur unke khate me judega. Bill save karein?") },
        containerColor = C.Card,
    )
    askLock?.let { l ->
        AlertDialog(
            onDismissRequest = { askLock = null },
            confirmButton = { TextButton({ askLock = null; doSave(l) }) { Text("Haan, agle din par", color = C.Ink) } },
            dismissButton = { TextButton({ askLock = null }) { Text("Mat karo", color = C.Red) } },
            title = { Text("Din lock hai") },
            text = { Text("${l.why}\n\nBill ${l.target.dayOfMonth}/${l.target.monthValue}/${l.target.year} ki date par banega.") },
            containerColor = C.Card,
        )
    }
    done?.let { r ->
        AlertDialog(
            onDismissRequest = {},
            confirmButton = { TextButton({ done = null; nav.back(); nav.go("sale/${r.docId}") }) { Text("Bill dekhein", color = C.Ink) } },
            dismissButton = { TextButton({ done = null; nav.back(); nav.go("billprint/${r.docId}") }) { Text("Print", color = C.Blue) } },
            title = { Text("✓ Bill #${r.invoiceNo} " + if (edit != null) "badal gaya" else "ban gaya") },
            text = { Text("Stock ghat gaya aur payment passbook me chadh gaya.") },
            containerColor = C.Card,
        )
    }

    if (customSheet) CustomItemSheet(rates, gstDefault, sm, onAdd = { cart.add(it); customSheet = false }, onClose = { customSheet = false })
    if (oldSheet) OldGoldSheet(rates, onAdd = { olds.add(it); oldSheet = false }, onClose = { oldSheet = false })
    picking?.let { item -> ItemSheet(item, rates, modes, gstDefault, sm, onAdd = { cart.add(SilverSale.tag(it, item)); picking = null; itemQ = "" }, onClose = { picking = null }) } // v132: chaandi product ka naam

    // v122: neeche ki patti yahan bhi (bill edit me nahi)
    val barOn = edit == null
    androidx.compose.runtime.DisposableEffect(barOn) { BarHide.off = !barOn; onDispose { BarHide.off = false } }
    val barH = if (barOn) barHeight() else 0.dp
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            // v93: website jaisa upar ka hissa (BillTopTabs.kt); bill edit me purana header
            if (edit != null) TopBar("Bill edit #${edit?.invNo}", cust?.str("name"), onBack = nav::back)
            else {
                val goTab = billTabGo(nav)
                com.bharti.pro.ui.components.SlimBar { Seg(listOf("Bill", "History · Baaki"), "Bill", { if (it != "Bill") goTab("sales") }, dark = true) }
            }
            LazyColumn(
                Modifier.imePadding(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 146.dp + barH),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                slipWarns?.let { w -> item { SaleSlipBanner(w, slip?.voice == true) } }
                // ---- Customer ----
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Customer Details", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (cust == null) Text(if (newCust) "Khojo" else "+ New", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, C.Stroke, RoundedCornerShape(8.dp)).press { newCust = !newCust }.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        val c = cust
                        if (c != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(c.str("name"), 36.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                    Text(c.str("mobile").ifBlank { "—" }, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                                Icon(Icons.Rounded.Close, "Badlo", tint = C.Text2, modifier = Modifier.size(22.dp).press { cust = null })
                            }
                            bc?.takeIf { it.available > 0 }?.let { b -> BcWalletRow(b, useBc) { useBc = !useBc; edit?.bcLocked = 0.0 } }
                        } else if (newCust) {
                            Field("Naam", ncName, { ncName = it }, KeyboardType.Text)
                            Spacer(Modifier.height(6.dp))
                            Field("Mobile", ncMob, { ncMob = it.filter { ch -> ch.isDigit() }.take(10) }, KeyboardType.Phone)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp)).background(C.Ink).press {
                                    if (ncName.isBlank()) { err = "Naam likhiye"; return@press }
                                    busy = true
                                    scope.launch {
                                        try {
                                            val id = BillWriter.newCustomer(ncName, ncMob, custs.docs)
                                            cust = mapOf("id" to id, "name" to ncName.trim(), "mobile" to ncMob, "_docId" to id)
                                            newCust = false; ncName = ""; ncMob = ""
                                        } catch (e: Exception) { err = e.message } finally { busy = false }
                                    }
                                },
                                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.PersonAdd, null, tint = C.Gold, modifier = Modifier.size(18.dp))
                                Text("  Customer jodo", color = C.Gold, style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            // v93: Naam aur Mobile alag khaane (website jaisa); na mile to save par naya grahak
                            Row {
                                Box(Modifier.weight(1.3f)) { Field("Naam", cnName, { cnName = it }, KeyboardType.Text) }
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.weight(1f)) { Field("Mobile", cnMob, { cnMob = it.filter { ch -> ch.isDigit() }.take(10) }, KeyboardType.Phone) }
                            }
                            if (cnName.isNotBlank() && custResults.isEmpty()) Text("Ye naya grahak hai: bill save karte hi isi naam aur mobile se ban jayega", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                            custResults.forEach { r ->
                                Row(Modifier.fillMaxWidth().press { cust = r; custQ = ""; cnName = ""; cnMob = "" }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(r.str("name"), 30.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(r.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                // ---- Item ----
                item {
                    Seg(listOf("Barcode", "Custom", "Old Gold"), "Barcode", { if (it == "Old Gold") oldSheet = true else if (it == "Custom") customSheet = true })
                }
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        SearchBox(itemQ, { itemQ = it }, "Scan Barcode or Search Category...")
                        val silverGroups = SilverSale.matches(itemQ, inv.docs, inCart) // v132: chaandi product se
                        SilverSaleList(silverGroups) { picking = it }
                        if (itemQ.trim().length >= 2 && itemResults.isEmpty() && silverGroups.isEmpty()) Text("Stock me nahi mila", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                        itemResults.filter { r -> silverGroups.none { g -> g.second.any { it.str("id") == r.str("id") } } }.forEach { it2 ->
                            Row(Modifier.fillMaxWidth().press { picking = it2 }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(it2.str("barcode"), color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(listOf(it2.str("category"), it2.str("purity")).filter { s -> s.isNotBlank() }.joinToString(" • "), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(Fmt.wt(Calc.itemWt(it2)), color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }

                // ---- Cart ----
                item {
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                        Row(Modifier.fillMaxWidth().background(C.Ink2).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Cart Items (${cart.size + olds.size})", color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("🗑 Clear", color = Color(0xFFFF8A65), style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cart.clear(); olds.clear() })
                        }
                        olds.forEachIndexed { i, o ->
                            if (i > 0 || cart.isNotEmpty()) Divider()
                            Row(Modifier.fillMaxWidth().background(Color(0xFFFAF2FC)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("[Exch] ${o.title} (${if (o.purityPct % 1.0 == 0.0) o.purityPct.toLong() else o.purityPct}%)", color = Color(0xFF8E24AA), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Net ${Fmt.wt(o.netWt)} • Fine ${Fmt.wt(o.fineWt)} • ₹${o.rate}/g", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                                Text("-" + Fmt.rs(o.value), color = Color(0xFF8E24AA), style = MaterialTheme.typography.titleSmall)
                                Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.padding(start = 6.dp).size(20.dp).press { olds.removeAt(i) })
                            }
                        }
                        if (cart.isEmpty() && olds.isEmpty()) Text("Cart khaali hai", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                        cart.forEachIndexed { i, l ->
                            if (i > 0) Divider()
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${SilverSale.label(l)} • ${l.category}", color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${l.purity} • ${Fmt.wt(l.netWt)} • ₹${l.rate}/g • Making ${Fmt.rs(l.makingAmount)}", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                                Text(Fmt.rs(if (applyGst) l.total else l.baseAmount), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.padding(start = 6.dp).size(20.dp).press { cart.removeAt(i) })
                            }
                        }
                    }
                }

                // ---- Hisaab + payment ----
                item {
                    Glass(Modifier.fillMaxWidth(), highlight = true) {
                        KV("Items Value (Inc. Making)", Fmt.rs(sub))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(applyGst, { if (!sm) applyGst = it }, enabled = !sm, colors = CheckboxDefaults.colors(checkedColor = C.GoldDeep), modifier = Modifier.size(32.dp))
                            Text("Apply GST", color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(Fmt.rs(cart.sumOf { it.gstAmount }), color = if (applyGst) C.Text else C.Text3, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!sm) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            Text("Bill Discount (₹)", color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            SmallNum(disc, { disc = it }, Modifier.width(110.dp))
                        }
                        if (olds.isNotEmpty()) KV("Less: Purana maal (exchange)", "-" + Fmt.rs(oldTot), Color(0xFF8E24AA))
                        if (bcAmt > 0) KV("Less: BC wallet", "-" + Fmt.rs(bcAmt), Color(0xFF8E24AA))
                        // v131: Round-off (applyAutoRoundOff): likha total laane ke liye sirf alag roundOff, salesman nahi
                        if (!sm) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            Text("Total kitna karein (round)", color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            SmallNum(roundTarget, { roundTarget = it }, Modifier.width(96.dp), hint = "₹")
                            Spacer(Modifier.width(6.dp))
                            Text("Lagao", color = C.Gold, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.Ink).press {
                                val t = roundTarget.toDoubleOrNull() ?: 0.0
                                when {
                                    t <= 0 -> { roundTarget = ""; roundOff = 0.0 }
                                    cart.isEmpty() && olds.isEmpty() -> err = "Cart khaali hai"
                                    preRound <= 0 -> { roundTarget = ""; err = "Bill minus / zero hai - round-off nahi lagega." }
                                    Math.abs(com.bharti.pro.data.SaleRules.roundOffFor(t, preRound)) > 2000 -> askRound = t
                                    else -> { roundOff = com.bharti.pro.data.SaleRules.roundOffFor(t, preRound); roundTarget = "" }
                                }
                            }.padding(horizontal = 12.dp, vertical = 10.dp))
                        }
                        if (roundOff != 0.0) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Round-Off", color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text((if (roundOff < 0) "-" else "+") + Fmt.rs(Math.abs(roundOff)), color = C.Text, style = MaterialTheme.typography.bodyMedium)
                            if (!sm) Icon(Icons.Rounded.Close, "Hatao", tint = C.Red, modifier = Modifier.padding(start = 6.dp).size(18.dp).press { roundOff = 0.0 })
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.GoldSoft).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Grand Total", color = C.GoldDeep, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(Fmt.rs(grand), color = C.Text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(if (grand < 0) "REFUND TO CUSTOMER (PAYOUT)" else "RECEIVED PAYMENT", color = if (grand < 0) Color(0xFFB45309) else C.Text3, style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MODES.forEach { m ->
                                val on = m == payMode
                                Text(m, color = if (on) C.Gold else C.Text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) C.Ink else C.Field).press { payMode = m }.padding(horizontal = 11.dp, vertical = 7.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SmallNum(payAmt, { payAmt = it }, Modifier.weight(1f), hint = if (due > 0) "${due.toLong()}" else if (grand < 0 && due < 0) "${(-due).toLong()}" else "Amount")
                            Spacer(Modifier.width(8.dp))
                            Text("+ Jodo", color = C.Gold, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.Ink).press {
                                val a = payAmt.toDoubleOrNull() ?: (if (due > 0) due else if (grand < 0 && due < 0) -due else 0.0)
                                if (a != 0.0) { pays.add(Payment(payMode, if (grand < 0) -Math.abs(a) else Math.abs(a))); payAmt = "" }
                            }.padding(horizontal = 14.dp, vertical = 11.dp))
                        }
                        edit?.let { BillEditOldPays(it) }
                        pays.forEachIndexed { i, p ->
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(p.mode, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text((if (p.amount < 0) "Wapas " else "") + Fmt.rs(kotlin.math.abs(p.amount)), color = if (p.amount < 0) Color(0xFFB45309) else C.Green, style = MaterialTheme.typography.titleSmall)
                                Icon(Icons.Rounded.Close, null, tint = C.Red, modifier = Modifier.padding(start = 6.dp).size(18.dp).press { pays.removeAt(i) })
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        KV(if (grand < 0 && due < 0) "Grahak ko dena" else if (due >= 0) "Baaki" else "Zyada", Fmt.rs(kotlin.math.abs(due)), if (due > 0.5) C.Red else if (grand < 0 && due < -0.5) Color(0xFF7B1FA2) else C.Green, bold = true)
                    }
                }
                err?.let { e -> item { Text(e, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.RedSoft).padding(10.dp)) } }
            }
        }
        // Save patti neeche
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(C.Card).navigationBarsPadding().padding(bottom = barH).padding(horizontal = 12.dp, vertical = 7.dp)) {
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(C.Ink).press { if (!busy) save() },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                if (busy) CircularProgressIndicator(color = C.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                else Text("Save Bill  •  ${if (grand < 0) "-" else ""}${Fmt.rs(kotlin.math.abs(grand))}", color = C.Gold, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Item chunne ke baad: wajan, rate, making, GST (website ka calcItemLive) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemSheet(item: Doc, rates: Map<*, *>?, modes: Map<*, *>?, gstDefault: Double, sm: Boolean, onAdd: (CartLine) -> Unit, onClose: () -> Unit) {
    val lot = BillWriter.isLot(item, modes, rates) // v131: website checkIsSilver
    val sil = com.bharti.pro.data.SaleRules.silver(item, rates)
    val availPcs = item.num("pieces").toInt().let { if (it <= 0) 1 else it }
    val availWt = item.num("grossWt").let { if (it > 0) it else item.num("netWt").let { n -> if (n > 0) n else item.num("weight") } }
    var qty by remember { mutableStateOf(if (lot) "1" else availPcs.toString()) }
    var wt by remember { mutableStateOf(if (!lot || (availPcs == 1 && !sil && !(com.bharti.pro.data.SaleRules.bulkCat(item.str("category"), modes) || item.str("barcode").startsWith("LOOSE")))) fmt3(availWt) else "") }
    var stoneTouched by remember { mutableStateOf(false) } // v131: lot ka stone apne aap (calcItemLive)
    var stone by remember { mutableStateOf(if (lot) "0" else fmt3(item.num("stoneWt"))) }
    var rate by remember { mutableStateOf(BillWriter.rateFor(item, rates).toString()) }
    var mkType by remember { mutableStateOf("pct") }
    var mkVal by remember { mutableStateOf(if (sil) "25" else "12") }
    var gst by remember { mutableStateOf(trimNum(gstDefault)) }
    var err by remember { mutableStateOf<String?>(null) }

    val g = wt.toDoubleOrNull() ?: 0.0
    val stoneShown = if (lot && !stoneTouched) fmt3(com.bharti.pro.data.SaleRules.autoStone(item, g)).let { if (it == "0.000") "0" else it } else stone
    val st = stoneShown.toDoubleOrNull() ?: 0.0
    val line = CartLine.make(item, g, st, qty.toIntOrNull() ?: 1, rate.toDoubleOrNull() ?: 0.0, mkType, mkVal.toDoubleOrNull() ?: 0.0, gst.toDoubleOrNull() ?: 0.0)

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("${item.str("barcode")}  |  ${item.str("category")}", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Text("${item.str("purity")} • Stock: $availPcs pcs, ${fmt3(availWt)} g" + if (item.str("huid").isNotBlank()) " • HUID ${item.str("huid")}" else "", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledNum("Qty", qty, { qty = it }, Modifier.weight(1f), enabled = lot)
                LabeledNum("Gross Wt (g)", wt, { wt = it }, Modifier.weight(1.4f), enabled = lot)
                LabeledNum("Stone (g)" + if (lot && item.num("stoneWt") > 0) " lot ${fmt3(item.num("stoneWt"))}" else "", stoneShown, { stone = it; stoneTouched = true }, Modifier.weight(1.2f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledNum("Rate (₹/g)", rate, { rate = it }, Modifier.weight(1.3f), enabled = !sm)
                LabeledNum("GST %", gst, { gst = it }, Modifier.weight(1f), enabled = !sm)
            }
            Spacer(Modifier.height(8.dp))
            Text("Making", color = C.Text2, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("pct" to "%", "gm" to "₹/g", "flat" to "₹ Kul").forEach { (k, l) ->
                    val on = k == mkType
                    Text(l, color = if (on) C.Gold else C.Text, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) C.Ink else C.Field).press { mkType = k }.padding(horizontal = 12.dp, vertical = 9.dp))
                }
                SmallNum(mkVal, { mkVal = it }, Modifier.weight(1f)) // v131: salesman bhi badal sakta (kam se kam 12% / 25%, website smMakingOk)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
                KV("Net wazan", Fmt.wt(line.netWt))
                KV("Sona / Chandi", Fmt.rs(line.goldValue))
                KV("Making", Fmt.rs(line.makingAmount))
                KV("GST", Fmt.rs(line.gstAmount))
                KV("Total", Fmt.rs(line.total), C.GoldDeep, bold = true)
                if (lot) {
                    val remP = availPcs - (qty.toIntOrNull() ?: 0); val remW = availWt - g
                    Text(if (remP < 0 || remW < -0.0005) "Stock se zyada!" else "Bachega: $remP pcs | ${fmt3(remW)} g",
                        color = if (remP < 0 || remW < -0.0005) C.Red else C.Blue, style = MaterialTheme.typography.bodySmall)
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(C.Ink).press {
                    val q = qty.toIntOrNull() ?: 1
                    err = when {
                        g <= 0 -> "Wajan daaliye"
                        q > availPcs -> "Stock me sirf $availPcs pcs hain"
                        g > availWt + 0.0005 -> "Wajan stock (${fmt3(availWt)} g) se zyada hai"
                        st > 0 && st >= g -> "Stone wajan Gross se kam hona chahiye"
                        lot && st > item.num("stoneWt") + 0.0005 -> "Is lot me sirf ${fmt3(item.num("stoneWt"))} g stone hai. Is hisse ka stone sahi daalein."
                        sm && CustomItem.salesmanMakingMsg(line.netWt, rate.toDoubleOrNull() ?: 0.0, mkVal.toDoubleOrNull() ?: 0.0, mkType, item.str("purity"), com.bharti.pro.data.SaleRules.smSilver(item)) != null ->
                            CustomItem.salesmanMakingMsg(line.netWt, rate.toDoubleOrNull() ?: 0.0, mkVal.toDoubleOrNull() ?: 0.0, mkType, item.str("purity"), com.bharti.pro.data.SaleRules.smSilver(item))
                        (rate.toDoubleOrNull() ?: 0.0) <= 0 -> "Rate daaliye (Settings me bhav check karein)"
                        else -> null
                    }
                    if (err == null) onAdd(line)
                },
                contentAlignment = Alignment.Center,
            ) { Text("Bill me daalo  •  ${Fmt.rs(line.total)}", color = C.Gold, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun fmt3(v: Double) = String.format(Locale.US, "%.3f", v)
private fun trimNum(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

@Composable
private fun Field(hint: String, v: String, on: (String) -> Unit, kb: KeyboardType) {
    Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
        if (v.isEmpty()) Text(hint, color = C.Text3, style = MaterialTheme.typography.bodyMedium)
        BasicTextField(v, on, singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = C.Text), cursorBrush = SolidColor(C.Gold),
            keyboardOptions = KeyboardOptions(keyboardType = kb), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SmallNum(v: String, on: (String) -> Unit, m: Modifier, hint: String = "0") {
    Box(m.height(42.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
        if (v.isEmpty()) Text(hint, color = C.Text3, style = MaterialTheme.typography.bodyMedium)
        BasicTextField(v, { s -> on(s.filter { it.isDigit() || it == '.' }.take(12)) }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = C.Text, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(C.Gold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun LabeledNum(label: String, v: String, on: (String) -> Unit, m: Modifier, enabled: Boolean = true) {
    Column(m) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(3.dp))
        if (enabled) SmallNum(v, on, Modifier.fillMaxWidth())
        else Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFE8E9EE)).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
            Text(v, color = C.Text2, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}


/** Purana sona / chaandi exchange (sales.html Old Gold tab) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OldGoldSheet(rates: Map<*, *>?, onAdd: (com.bharti.pro.data.OldLine) -> Unit, onClose: () -> Unit) {
    var metal by remember { mutableStateOf("Gold") }
    var name by remember { mutableStateOf("") }
    var gross by remember { mutableStateOf("") }
    var stone by remember { mutableStateOf("") }
    var pur by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf(com.bharti.pro.data.OldLine.todayRate("Gold", rates).let { if (it > 0) (if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()) else "" }) }
    var minus by remember { mutableStateOf("") }
    var byPur by remember { mutableStateOf(true) }
    var e by remember { mutableStateOf<String?>(null) }
    fun ns(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
    val g = gross.toDoubleOrNull() ?: 0.0; val st = stone.toDoubleOrNull() ?: 0.0
    val net = Math.max(0.0, g - st)
    val mv = minus.toDoubleOrNull() ?: 0.0
    val (pE, rE) = com.bharti.pro.data.OldLine.adjust(mv, net, pur.toDoubleOrNull() ?: 0.0, rate.toDoubleOrNull() ?: 0.0, byPur)
    val fine = com.bharti.pro.data.jsFixed(net * (pE / 100), 3)
    val v = com.bharti.pro.data.OldLine.value(net, pE, rE)
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding()) {
            Text("Purana maal (Exchange)", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Seg(listOf("Gold", "Silver"), metal, { metal = it; rate = com.bharti.pro.data.OldLine.todayRate(it, rates).let { r -> if (r > 0) ns(r) else "" } })
            Spacer(Modifier.height(8.dp))
            FField(name, { name = it }, "Naam (jaise Purani chain) — optional")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(gross, { gross = it }, "Gross g", Modifier.weight(1f), number = true)
                FField(stone, { stone = it }, "Stone g", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(if (mv > 0 && byPur && net > 0) ns(pE) else pur, { pur = it; minus = "" }, "Purity % (91.6)", Modifier.weight(1f), number = true)
                FField(if (mv > 0 && !byPur && net > 0) ns(rE) else rate, { rate = it; minus = "" }, if (metal == "Silver") "Bhav 999 ₹/g" else "Bhav 24K ₹/g", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(minus, { minus = it }, "Minus round figure ₹ (optional)", Modifier.weight(1f), number = true)
                Column(Modifier.width(130.dp)) { FChips(listOf("P", "R"), if (byPur) "P" else "R") { byPur = it == "P" } }
            }
            Text("Round figure likho to P = purity, R = bhav apne aap badlega", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            KV("Net / Fine", "${String.format(Locale.US, "%.3f", net)} g / ${String.format(Locale.US, "%.3f", fine)} g")
            KV("Bill me minus", "-" + Fmt.rs(if (mv > 0 && Math.abs(mv - v) <= Math.max(50.0, v * 0.005)) mv else v), Color(0xFF8E24AA), bold = true)
            e?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(12.dp))
            FButton("Cart me jodo") {
                e = null
                when {
                    net <= 0 -> e = "Net wazan 0 se zyada hona chahiye"
                    pE <= 0 || pE > 100 -> e = "Sahi purity % likho (jaise 91.6, 75, 85)"
                    rE <= 0 -> e = "Sahi 24K / shuddh bhav likho"
                    else -> onAdd(com.bharti.pro.data.OldLine.make(metal, name.trim(), g, st, pE, rE, if (mv > 0) mv else null))
                }
            }
        }
    }
}


/** v131: bill-print.js askMissingHuid — sone ke item (2 g+) me HUID nahi to bill se pehle yahin bharo */
@Composable
private fun HuidAskDialog(lines: List<CartLine>, onDone: (List<String>?) -> Unit, onClose: () -> Unit) {
    val vals = remember { mutableStateListOf<String>().apply { repeat(lines.size) { add("") } } }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose, containerColor = C.Card,
        title = { Text("🏷️ HUID bhar do", color = C.Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("In sone ke item me HUID nahi hai. Yahin bhar do (6 akshar/ank, jaise A1B2C3). Khali chhodoge to bina HUID ke jayega.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                lines.forEachIndexed { k, l ->
                    Spacer(Modifier.height(8.dp))
                    Text("${l.category}" + (if (l.barcode.isNotBlank() && l.barcode != "CUSTOM") " (${l.barcode})" else "") + "  ${fmt3(l.netWt)} g", color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    FField(vals[k], { v -> vals[k] = v.uppercase().filter { it in 'A'..'Z' || it.isDigit() }.take(6); bad = false }, "HUID")
                }
                if (bad) Text("HUID 6 akshar/ank ka hota hai", color = C.Red, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton({ if (vals.all { com.bharti.pro.data.SaleRules.huidOk(it) }) onDone(vals.toList()) else bad = true }) { Text("HUID ke saath save karo", color = C.Ink) } },
        dismissButton = { TextButton({ onDone(null) }) { Text("Bina HUID ke save karo", color = C.Text2) } },
    )
}
