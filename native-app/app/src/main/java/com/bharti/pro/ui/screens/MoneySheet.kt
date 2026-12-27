package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import com.bharti.pro.ui.components.press
import kotlinx.coroutines.launch

private val DEFAULT_EXP = listOf("Tea & Snacks", "Petrol", "Shop Rent", "Electricity Bill", "Packaging", "Puja & Temple", "Salary")

/**
 * Money In / Money Out (website ke Jama / Naame jaisa).
 * Native me: Kharcha, Bank me jama, Bank se nikala, Others.
 * Customer / Vyapari / Staff / Girvi wali entry abhi "Baaki entry" se aapke page par.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneySheet(dirIn: Boolean, nav: Nav, preCust: com.bharti.pro.data.Doc? = null, preSaleId: String? = null, preAmt: Double? = null, forVyapari: Boolean = false, forStaff: Boolean = false, preReason: String? = null, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var quickSale by remember { mutableStateOf(false) }
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val reasons = if (dirIn) listOf("Customer Udhari", "Customer Deposit", "Vyapari se", "Bank se nikala", "Others")
        else listOf("Kharcha", "Vyapari ko", "Staff Salary", "Customer Udhari Diya", "Bank me jama", "Others")
    var reason by remember { mutableStateOf(if (forStaff) "Staff Salary" else if (forVyapari) (if (dirIn) "Vyapari se" else "Vyapari ko") else preReason?.takeIf { it in reasons } ?: reasons.first()) } // v97 preReason
    var amt by remember { mutableStateOf(preAmt?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val merchs by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val emps by remember { Repo.live("employees") }.collectAsStateWithLifecycle()
    var cust by remember { mutableStateOf(preCust) }
    var cq by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(reason) { cust = if ((!forVyapari && !forStaff && reason.startsWith("Customer")) || (forVyapari && reason.startsWith("Vyapari")) || (forStaff && reason == "Staff Salary")) preCust else null }
    var advAsk by remember { mutableStateOf<Pair<Writer.Lock?, Double>?>(null) }
    var cash by remember { mutableStateOf(true) }
    var cat by remember { mutableStateOf(DEFAULT_EXP.first()) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var lockAsk by remember { mutableStateOf<Writer.Lock?>(null) }
    val cutSt = remember { PayCutState() } // v172: vyapari ko paisa dete hi bhav kaato
    var cutMetal by remember { mutableStateOf("Gold") }
    val cutCat = cust?.str("category")?.ifEmpty { null } ?: "Both"
    val cutMetalNow = if (cutCat == "Silver") "Silver" else if (cutCat == "Gold") "Gold" else cutMetal
    val cutShow = reason.startsWith("Vyapari") && cust != null && !Repo.isSalesman && (amt.toDoubleOrNull() ?: 0.0) > 0
    val cutC = if (cutShow && cutSt.on) cutSt.calc(amt.toDoubleOrNull() ?: 0.0, cutMetalNow == "Silver") else null
    val cats = remember(cf.docs) {
        (DEFAULT_EXP + cf.docs.filter { Calc.isExpense(it) }.map { it.str("category").trim() }.filter { it.isNotBlank() })
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.distinct().take(14)
    }
    val tint = if (dirIn) C.Green else C.Red

    fun doSave(lock: Writer.Lock?) {
        val a = amt.toDoubleOrNull() ?: 0.0
        busy = true
        scope.launch {
            try {
                when (reason) {
                    "Customer Udhari", "Customer Deposit" -> {
                        val c = cust!!
                        val failed = Writer.customerIn(c.str("id"), c.str("name"), a, cash, reason == "Customer Deposit", note.trim(), preSaleId, lock, keepAdvance = true)
                        if (failed.isNotEmpty()) android.widget.Toast.makeText(ctx, "Cash entry ho gayi, par ${failed.joinToString()} me nahi chadha", android.widget.Toast.LENGTH_LONG).show()
                    }
                    "Vyapari se", "Vyapari ko" -> { val c = cust!!
                        if (cutC != null) com.bharti.pro.data.PayCut.vyapari(c, reason == "Vyapari se", a, cash, note.trim(), lock, cutMetalNow, cutSt.cut())
                        else Writer.vyapari(c.str("id"), c.str("name"), reason == "Vyapari se", a, cash, note.trim(), lock) }
                    "Staff Salary" -> { val c = cust!!; Writer.staff(c.str("id"), c.str("name"), a, cash, note.trim(), lock) }
                    "Customer Udhari Diya" -> { val c = cust!!; Writer.customerOut(c.str("id"), c.str("name"), a, cash, note.trim(), lock) }
                    "Kharcha" -> Writer.simple(false, a, cash, cat, note.trim(), lock)
                    "Bank me jama" -> Writer.contra(true, a, note.trim(), lock)
                    "Bank se nikala" -> Writer.contra(false, a, note.trim(), lock)
                    else -> Writer.simple(dirIn, a, cash, "Others", note.trim(), lock)
                }
                android.widget.Toast.makeText(ctx, "Entry save ho gayi ✓", android.widget.Toast.LENGTH_SHORT).show()
                onClose()
            } catch (e: Exception) {
                err = Repo.friendly(e)
            } finally { busy = false }
        }
    }

    fun save() {
        err = null
        val a = amt.toDoubleOrNull() ?: 0.0
        if (a <= 0) { err = "Sahi raqam daaliye"; return }
        if (reason == "Others" && note.isBlank()) { err = "Others ke liye Narration likhna zaroori hai"; return }
        if (needsParty(reason) && cust == null) { err = "${partyLabel(reason)} chuniye"; return }
        if (cutC != null && (cutC.rate <= 0 || cutC.fine <= 0)) { err = "Bhav kaatne ke liye bhav daalo"; return }
        busy = true
        scope.launch {
            val lock = Writer.checkLock()
            val adv = if (reason == "Customer Udhari") try { Writer.duePlan(cust!!.str("id"), a).advance } catch (_: Exception) { 0.0 } else 0.0
            busy = false
            when {
                adv > 0 -> advAsk = lock to adv
                lock != null -> lockAsk = lock
                else -> doSave(null)
            }
        }
    }

    advAsk?.let { (l, adv) ->
        AlertDialog(
            onDismissRequest = { advAsk = null },
            confirmButton = { TextButton({ advAsk = null; if (l != null) lockAsk = l else doSave(null) }) { Text("Haan, advance me", color = C.Ink) } },
            dismissButton = { TextButton({ advAsk = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Zyada paisa") },
            text = { Text("${com.bharti.pro.data.Fmt.rs(adv)} kul baaki se zyada hai. Ise customer ke advance (jama) me rakh doon?") },
            containerColor = C.Card,
        )
    }
    lockAsk?.let { l ->
        AlertDialog(
            onDismissRequest = { lockAsk = null },
            confirmButton = { TextButton({ lockAsk = null; doSave(l) }) { Text("Haan, agle din par", color = C.Ink) } },
            dismissButton = { TextButton({ lockAsk = null }) { Text("Entry mat karo", color = C.Red) } },
            title = { Text("Din lock hai") },
            text = { Text("${l.why}\n\nYe entry ${l.target.dayOfMonth}/${l.target.monthValue}/${l.target.year} (agle din) ki date par darj hogi.") },
            containerColor = C.Card,
        )
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text(if (dirIn) "+ MONEY IN (जमा)" else "− MONEY OUT (नामे)", color = tint, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))

            // Raqam
            Row(
                Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(C.Field)
                    .border(1.5.dp, tint.copy(alpha = 0.5f), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("₹", color = tint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.size(8.dp))
                Box(Modifier.weight(1f)) {
                    if (amt.isEmpty()) Text("Amount", color = C.Text3, fontSize = 22.sp)
                    BasicTextField(
                        amt, { v -> amt = v.filter { it.isDigit() || it == '.' }.take(10) }, singleLine = true,
                        textStyle = MaterialTheme.typography.headlineMedium.copy(color = C.Text, fontSize = 24.sp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), cursorBrush = SolidColor(tint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            Label("Kiske liye?")
            Chips(reasons, reason) { reason = it }

            if (needsParty(reason)) {
                val pool = when { reason.startsWith("Vyapari") -> merchs.docs; reason == "Staff Salary" -> emps.docs.filter { it["active"] != false }; else -> custs.docs }
                Spacer(Modifier.height(12.dp))
                Label(partyLabel(reason))
                val c = cust
                if (c != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                            Text(c.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
                    }
                } else {
                    com.bharti.pro.ui.components.SearchBox(cq, { cq = it }, "Naam ya mobile")
                    val qq = cq.trim().lowercase(); val dg = qq.filter { it.isDigit() }
                    if (qq.length >= (if (reason == "Staff Salary") 0 else 2)) pool.filter { it.str("name").lowercase().contains(qq) || (dg.length >= 3 && it.str("mobile").contains(dg)) }.take(5).forEach { r ->
                        Row(Modifier.fillMaxWidth().press { cust = r; cq = "" }.padding(vertical = 8.dp)) {
                            Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(r.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (reason == "Kharcha" || reason == "Others" || needsParty(reason)) {
                Spacer(Modifier.height(12.dp))
                Label("Payment Mode")
                Chips(listOf("Cash (Galla)", "Bank / UPI"), if (cash) "Cash (Galla)" else "Bank / UPI") { cash = it.startsWith("Cash") }
            }
            if (cutShow) {
                Spacer(Modifier.height(12.dp))
                if (cutCat == "Both" && cutSt.on) { FChips(listOf("Sona", "Chaandi"), if (cutMetal == "Gold") "Sona" else "Chaandi") { cutMetal = if (it == "Sona") "Gold" else "Silver" }; Spacer(Modifier.height(6.dp)) }
                PayCutBox(cutSt, amt.toDoubleOrNull() ?: 0.0, cutMetalNow == "Silver")
                cutC?.takeIf { it.fine > 0 }?.let { k -> cust?.let { c ->
                    Text("Iske baad: " + payAfterLine(c, if (dirIn) "IN" else "OUT", amt.toDoubleOrNull() ?: 0.0, 0.0, cutMetalNow, 0.0, k.fine),
                        color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                } }
            }
            if (reason == "Kharcha") {
                Spacer(Modifier.height(12.dp))
                Label("Expense Category")
                Chips(cats, cat, scroll = true) { cat = it }
            }
            if (reason.startsWith("Bank")) {
                Spacer(Modifier.height(8.dp))
                Text("Cash aur Bank dono ka balance apne aap badal jayega.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
            Label(if (reason == "Others") "Narration (zaroori)" else "Short Note (Optional)")
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(C.Field)
                    .border(1.dp, C.Stroke, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (note.isEmpty()) Text("Jaise: chai 4 cup", color = C.Text3, style = MaterialTheme.typography.bodyMedium)
                BasicTextField(note, { note = it.take(120) }, singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = C.Text),
                    cursorBrush = SolidColor(C.Gold), modifier = Modifier.fillMaxWidth())
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(if (dirIn) C.greenBrush else C.redBrush).press { if (!busy) save() },
                contentAlignment = Alignment.Center,
            ) {
                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                else Text("Save Entry", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (dirIn) "⚡ Quick Sale (bina bill ki bikri) →" else "Sona / Chaandi wala vyapari hisaab → Vyapari page",
                color = C.Blue, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.fillMaxWidth().press {
                    if (dirIn) scope.launch {
                        val lk = try { com.bharti.pro.data.Writer.checkLock(java.time.LocalDate.now()) } catch (_: Exception) { null }
                        if (lk != null) android.widget.Toast.makeText(ctx, "Aaj ka din lock hai. Quick Book me Unlock karke Quick Sale karein.", android.widget.Toast.LENGTH_LONG).show() else quickSale = true
                    } else { onClose(); nav.go("merchants") }
                }.padding(vertical = 14.dp),
            )
            if (quickSale) QuickSaleSheet(java.time.LocalDate.now().toString(), nav) { quickSale = false; onClose() }
        }
    }
}

@Composable
private fun Label(t: String) {
    Text(t, color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun Chips(opts: List<String>, sel: String, scroll: Boolean = false, onSel: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        opts.forEach { o ->
            val on = o == sel
            Text(
                o, color = if (on) C.Gold else C.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) C.Ink else C.Field)
                    .border(1.dp, if (on) C.Ink else C.Stroke, RoundedCornerShape(10.dp)).press { onSel(o) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}


private fun needsParty(r: String) = r.startsWith("Customer") || r.startsWith("Vyapari") || r == "Staff Salary"
private fun partyLabel(r: String) = when { r.startsWith("Vyapari") -> "Vyapari"; r == "Staff Salary" -> "Staff"; else -> "Customer" }
