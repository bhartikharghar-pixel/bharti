package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.CustKhata
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OldBook
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

private val MODES = listOf("Cash", "UPI", "Bank Transfer", "Card")

/** Grahak khata (deposits.html): har grahak ka Udhar / Jama, Jama-Nama khaata, payment, refund, advance, purana khata, correction */
@Composable
fun CustKhataScreen(nav: Nav) {
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val dep by remember { Repo.live("deposits") }.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    val ctx0 = LocalContext.current
    var look by remember { mutableStateOf(GirviLook.get(ctx0, "bj_khata_look")) } // v178: Card ya Jama-Nama (Khata), sab khaton par, phone yaad rakhe
    var openId by remember { mutableStateOf<String?>(null) }
    var newAdv by remember { mutableStateOf(false) }
    var oldKh by remember { mutableStateOf(false) }
    var corrDone by remember { mutableStateOf(false) }
    val loading = cust.loading || sales.loading || dep.loading
    // applyCorrectionsToBills: website har baar page khulne par karti hai
    LaunchedEffect(loading) {
        if (!loading && !corrDone && !Repo.isSalesman) { corrDone = true; try { CustKhata.applyCorrections(sales.docs, dep.docs) } catch (_: Exception) {} }
    }
    val all = remember(cust.docs, sales.docs, dep.docs) { CustKhata.calc(cust.docs, sales.docs, dep.docs) }
    val shown = remember(all, q) { val t = q.trim().lowercase(); all.filter { t.isEmpty() || it.c.str("name").lowercase().contains(t) || it.c.str("mobile").contains(t) } }
    // v179: Girvi page ke "Dekho →" se aaye to seedha usi grahak ka khata
    LaunchedEffect(all, loading) { KhataOpen.id.value?.let { w -> if (all.any { it.id == w }) { openId = w; KhataOpen.id.value = null } else if (!loading) KhataOpen.id.value = null } }
    val dues = all.sumOf { if (it.net < 0) -it.net else 0.0 }
    val advs = all.sumOf { if (it.net > 0) it.net else 0.0 }

    openId?.let { id -> all.firstOrNull { it.id == id }?.let { KhataSheet(it, look == "Khata") { openId = null } } ?: run { openId = null } }
    if (newAdv) AdvanceSheet(cust.docs, all) { newAdv = false }
    if (oldKh) OldKhataSheet(cust.docs) { oldKh = false }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Dues & Deposit", "Udhar / Jama ka poora milan", onBack = nav::back) {
                if (!Repo.isSalesman) { HeaderBtn(label = "+ Advance") { newAdv = true }; HeaderBtn(label = "Purana") { oldKh = true } }
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "UDHAR (LENA)", Fmt.rs(dues), C.Red)
                    Stat(Modifier.weight(1f), "ADVANCE (DENA)", Fmt.rs(advs), C.Green)
                }
                Seg(listOf("Card", "Jama-Nama"), if (look == "Khata") "Jama-Nama" else "Card", { look = if (it == "Jama-Nama") "Khata" else "Card"; GirviLook.set(ctx0, look, "bj_khata_look") })
                SearchBox(q, { q = it }, "Naam ya mobile")
            }
            if (loading) { ShimmerList(); return@Column }
            if (shown.isEmpty()) { Empty(Icons.Rounded.CurrencyRupee, "Koi khata nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(shown, key = { it.c.str("_docId") }) { k ->
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = { openId = k.id }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(k.c.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text(k.c.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            when {
                                k.net < -0.5 -> Pill("Udhar ${Fmt.rs(-k.net)}", C.Red)
                                k.net > 0.5 -> Pill("Jama ${Fmt.rs(k.net)}", C.Green)
                                else -> Pill("Clear", C.Text3)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KhataSheet(k: CustKhata.K, bahi: Boolean = false, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAll by remember { mutableStateOf(false) }
    var amt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var refund by remember { mutableStateOf(false) }
    var corr by remember { mutableStateOf(false) }
    val rows = remember(k) { CustKhata.ledger(k) }
    val cut = CustKhata.clearedCount(rows)
    val hide = if (showAll) 0 else cut
    val netDue = Math.max(0.0, -k.net)
    val billDue = k.bills.sumOf { com.bharti.pro.data.QuickDay.pf(it["pendingAmount"]) }

    if (refund) RefundDialog(k) { refund = false }
    if (corr) CorrectionDialog(k) { corr = false }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text(k.c.str("name"), color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(k.c.str("mobile"), color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Glass(Modifier.fillMaxWidth()) {
                Line2("Lena (net)", Fmt.rs(Math.round(netDue).toDouble()), if (netDue > 0.5) C.Red else C.Green, bold = true,
                    sub = if (Math.abs(netDue - billDue) > 0.5 && billDue > 0.5) "Bills me baaki: ${Fmt.rs(Math.round(billDue).toDouble())}" else null)
                Line2("Baaki bill", "${k.bills.size}")
                Line2(if (k.net > 0.5) "Jama (Advance)" else if (k.net < -0.5) "Udhar (Due)" else "Clear", Fmt.rs(Math.abs(k.net)), if (k.net > 0.5) C.Green else if (k.net < -0.5) C.Red else C.Text)
            }
            Spacer(Modifier.height(10.dp))
            if (!bahi) Text("Jama / Nama khaata", color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (rows.isEmpty()) Text("Koi entry nahi hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            if (cut > 0) Text(if (showAll) "Purani clear entries chhupao" else "$hide purani entries clear hain (₹0 ho chuka). Dikhao", color = C.Blue, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.press { showAll = !showAll }.padding(vertical = 6.dp))
            if (rows.isNotEmpty() && hide >= rows.size) Text("Hisab clear hai — ₹0 baki.", color = C.Green, style = MaterialTheme.typography.bodySmall)
            if (bahi) CustKhataBahi(k, rows.drop(hide)) // v178: Girvi jaisa Jama | Nama bahi
            var run = 0.0; var tJ = 0.0; var tN = 0.0
            if (!bahi) rows.forEachIndexed { i, r ->
                run += r.jama - r.nama
                if (i < hide) return@forEachIndexed
                tJ += r.jama; tN += r.nama
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(r.text, color = C.Text, style = MaterialTheme.typography.bodyMedium)
                        Text((if (r.t > 0) Fmt.date(java.time.Instant.ofEpochMilli(r.t).toString()) else "-") + if (r.note.isNotBlank()) " • ${r.note}" else "", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (r.jama != 0.0) Text("+" + Fmt.rs(r.jama), color = C.Green, style = MaterialTheme.typography.titleSmall)
                        if (r.nama != 0.0) Text("−" + Fmt.rs(r.nama), color = C.Red, style = MaterialTheme.typography.titleSmall)
                        Text(if (run > 0.5) "${Fmt.rs(run)} Jama" else if (run < -0.5) "${Fmt.rs(-run)} Baki" else "₹0", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (!bahi && rows.isNotEmpty()) {
                val net = tJ - tN
                Line2("Total Jama (+)", Fmt.rs(tJ), C.Green); Line2("Total Nama (−)", Fmt.rs(tN), C.Red)
                Line2("Net", if (net > 0.5) "Grahak ka ${Fmt.rs(net)} jama (dena hai)" else if (net < -0.5) "Grahak se ${Fmt.rs(-net)} lena hai" else "Barabar (₹0)", if (net > 0.5) C.Green else if (net < -0.5) C.Red else C.Text, bold = true)
            }
            if (!Repo.isSalesman) {
                Spacer(Modifier.height(12.dp))
                if (k.oldPays.isNotEmpty()) { // v171
                    Text("📒 Purani book me aaya paisa (daybook me nahi)", color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    k.oldPays.forEach { (id, p) -> OldJamaLine(p, com.bharti.pro.data.QuickDay.pf(p["amount"])) { OldBook.delBillPay(id, p) } }
                    Spacer(Modifier.height(10.dp))
                }
                Text("Paisa mila (purane bill pehle, bacha advance)", color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FField(amt, { amt = it }, "Raqam", number = true, prefix = "₹")
                Spacer(Modifier.height(6.dp))
                FChips(MODES + "📒 Purani book", mode, scroll = true) { mode = it }
                if (mode.startsWith("📒")) Text("Ye paisa pehle aa chuka hai: sirf purani udhari kam hogi. Daybook, galla, bank me nahi jayega.", color = C.Orange, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                DateBtn("Tareekh", day, { day = it })
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(8.dp))
                FButton("Payment save karo", brush = C.greenBrush, textColor = androidx.compose.ui.graphics.Color.White, busy = busy) {
                    val a = amt.toDoubleOrNull() ?: 0.0
                    if (a <= 0) { err = "Sahi raqam likhein"; return@FButton }
                    err = null; busy = true
                    scope.launch {
                        try { if (mode.startsWith("📒")) { if (day.isAfter(LocalDate.now())) throw IllegalStateException("Purane jama ki tareekh aaj ke baad ki nahi ho sakti"); OldBook.payBills(k.bills, a, day) } else CustKhata.payment(k, a, mode, day); android.widget.Toast.makeText(ctx, "₹${Fmt.rs(a).removePrefix("₹")} jama ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                        catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (k.net > 0.5) Text("↩ Advance wapas do", color = C.Purple, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { refund = true }.padding(4.dp))
                    else Spacer(Modifier.width(1.dp))
                    Text("✎ Correction (bina cashbook)", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { corr = true }.padding(4.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun RefundDialog(k: CustKhata.K, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var amt by remember { mutableStateOf(com.bharti.pro.data.OrderWriter.jsNum(k.net).toString()) }
    var mode by remember { mutableStateOf("Cash") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose, containerColor = C.Card, title = { Text("Advance wapas do") },
        text = { Column {
            Text("Zyada se zyada ${Fmt.rs(k.net)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            FField(amt, { amt = it }, "Raqam", number = true, prefix = "₹"); Spacer(Modifier.height(6.dp))
            FChips(MODES, mode, scroll = true) { mode = it }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
        } },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            busy = true
            scope.launch {
                try { CustKhata.refund(k, amt.toDoubleOrNull() ?: 0.0, mode); android.widget.Toast.makeText(ctx, "Refund ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                catch (e: Exception) { err = if (e is IllegalStateException) e.message else Repo.friendly(e) } finally { busy = false }
            }
        }) { Text("Wapas do", color = C.Ink) } },
        dismissButton = { TextButton(onClose) { Text("Nahi", color = C.Text2) } })
}

@Composable
private fun CorrectionDialog(k: CustKhata.K, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf("Lena badhao") }
    var amt by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val t = if (type == "Lena badhao") "DUE" else "ADV"
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card,
        text = { Text("${Fmt.rs(amt.toDoubleOrNull() ?: 0.0)} ${if (t == "DUE") "Lena Hai (Dues)" else "Dena Hai (Advance)"} me jodein? Cashbook me kuch nahi judega.") },
        confirmButton = { TextButton({ ask = false; scope.launch {
            try { CustKhata.correction(k.c, t, amt.toDoubleOrNull() ?: 0.0, note.trim()); android.widget.Toast.makeText(ctx, "Khata theek ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else Repo.friendly(e) }
        } }) { Text("Haan", color = C.Ink) } },
        dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Text2) } })
    AlertDialog(onDismissRequest = onClose, containerColor = C.Card, title = { Text("Correction (bina cashbook)") },
        text = { Column {
            FChips(listOf("Lena badhao", "Dena badhao"), type) { type = it }; Spacer(Modifier.height(6.dp))
            FField(amt, { amt = it }, "Raqam", number = true, prefix = "₹"); Spacer(Modifier.height(6.dp))
            FField(note, { note = it }, "Kyun (note)")
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
        } },
        confirmButton = { TextButton({ if ((amt.toDoubleOrNull() ?: 0.0) <= 0) err = "Sahi raqam likhein" else ask = true }) { Text("Save", color = C.Ink) } },
        dismissButton = { TextButton(onClose) { Text("Nahi", color = C.Text2) } })
}

@Composable
private fun CustPick(custs: List<Doc>, sel: Doc?, onSel: (Doc?) -> Unit) {
    var q by remember { mutableStateOf("") }
    if (sel != null) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${sel.str("name")} (${sel.str("mobile")})", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { onSel(null) })
        }
    } else {
        SearchBox(q, { q = it }, "Grahak: naam ya mobile")
        val t = q.trim().lowercase()
        if (t.isNotEmpty()) custs.filter { it.str("name").lowercase().contains(t) || it.str("mobile").contains(t) }.take(5).forEach { c ->
            Text("${c.str("name")}  (${c.str("mobile")})", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { onSel(c); q = "" }.padding(vertical = 8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdvanceSheet(custs: List<Doc>, all: List<CustKhata.K>, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var c by remember { mutableStateOf<Doc?>(null) }
    var type by remember { mutableStateOf("Jama (IN)") }
    var amt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Advance jama / wapas", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            CustPick(custs, c) { c = it }
            c?.let { cc -> all.firstOrNull { it.id == cc.str("id") }?.let { k -> if (k.net > 0.5) Text("Abhi jama: ${Fmt.rs(k.net)}", color = C.Green, style = MaterialTheme.typography.bodySmall) } }
            Spacer(Modifier.height(8.dp))
            FChips(listOf("Jama (IN)", "Wapas (OUT)"), type) { type = it }
            Spacer(Modifier.height(6.dp))
            FField(amt, { amt = it }, "Raqam", number = true, prefix = "₹"); Spacer(Modifier.height(6.dp))
            FChips(MODES.take(3), mode) { mode = it }; Spacer(Modifier.height(6.dp))
            FField(note, { note = it }, "Note (optional)")
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(10.dp))
            FButton(if (type.startsWith("Jama")) "Deposit save karo (IN)" else "Deposit wapas karo (OUT)", busy = busy) {
                val cc = c ?: run { err = "Grahak chuniye"; return@FButton }
                busy = true; err = null
                scope.launch {
                    try { CustKhata.advance(cc, all.firstOrNull { it.id == cc.str("id") }, if (type.startsWith("Jama")) "IN" else "OUT", amt.toDoubleOrNull() ?: 0.0, mode, note)
                        android.widget.Toast.makeText(ctx, "Save ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OldKhataSheet(custs: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var c by remember { mutableStateOf<Doc?>(null) }
    var type by remember { mutableStateOf("Purana baaki (lena)") }
    var amt by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var note by remember { mutableStateOf("") }
    val jama = remember { androidx.compose.runtime.mutableStateListOf<OldJamaRow>() } // v171
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Purana khata chadhao", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Paper wale khaate ka baaki / jama. Cashbook me kuch nahi judta.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            CustPick(custs, c) { c = it }
            Spacer(Modifier.height(8.dp))
            FChips(listOf("Purana baaki (lena)", "Purana jama (dena)"), type) { type = it }
            Spacer(Modifier.height(6.dp))
            FField(amt, { amt = it }, "Raqam", number = true, prefix = "₹"); Spacer(Modifier.height(6.dp))
            DateBtn("Tareekh", day, { day = it }); Spacer(Modifier.height(6.dp))
            FField(note, { note = it }, "Note (jaise: purani diary se)")
            if (type.startsWith("Purana baaki")) { Spacer(Modifier.height(8.dp)); OldJamaRows(jama, "is udhari me jo paisa aa chuka hai")
                val s = jama.sumOf { it.amt.toDoubleOrNull() ?: 0.0 }; val t = amt.toDoubleOrNull() ?: 0.0
                if (s > 0) Text("Kul ${Fmt.rs(t)} − jama ${Fmt.rs(s)} = baaki ${Fmt.rs(t - s)}", color = if (s > t) C.Red else C.GoldDeep, style = MaterialTheme.typography.titleSmall) }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(10.dp))
            FButton("Purana khata save karo", busy = busy) {
                val cc = c ?: run { err = "Grahak chuniye"; return@FButton }
                val due = type.startsWith("Purana baaki")
                if (due) oldJamaErr(jama)?.let { e -> err = e; return@FButton }
                busy = true; err = null
                scope.launch {
                    try { CustKhata.oldBalance(cc, if (type.startsWith("Purana baaki")) "DUE" else "ADV", amt.toDoubleOrNull() ?: 0.0, day, note, if (due) oldJamaList(jama) else emptyList())
                        android.widget.Toast.makeText(ctx, "Purana khata save ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
