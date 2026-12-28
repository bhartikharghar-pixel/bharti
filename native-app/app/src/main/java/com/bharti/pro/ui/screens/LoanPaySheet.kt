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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.LoanEngine
import com.bharti.pro.data.LoanPay
import com.bharti.pro.data.LoanTools
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.TapBtn
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

/** loans.html ka Jama box (processPayment) + Top-up (saveTopUp) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanPaySheet(l: Doc, title: String, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val sm = Repo.isSalesman
    val now = remember(l) { LoanEngine.copy(l).also { LoanEngine.recalc(it) } }
    val net = remember(now) { LoanEngine.net(now) }
    var tab by remember { mutableStateOf("Jama") }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var cash by remember { mutableStateOf("") }; var bank by remember { mutableStateOf("") }
    var disc by remember { mutableStateOf("") }; var relWt by remember { mutableStateOf("") }
    var tAmt by remember { mutableStateOf("") }; var tMode by remember { mutableStateOf("Cash") }
    var err by remember { mutableStateOf<String?>(null) }
    var oldBook by remember { mutableStateOf(false) } // v171
    var busy by remember { mutableStateOf(false) }
    // ek ke baad ek puchhne wale sawal; har "Haan" agla kadam
    var ask by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val c = cash.toDoubleOrNull() ?: 0.0; val b = if (sm) 0.0 else (bank.toDoubleOrNull() ?: 0.0)
    val dd = if (sm) 0 else Math.max(0, disc.toIntOrNull() ?: 0)
    val total = c + b
    val discInfo = remember(day, dd) { if (dd <= 0) null else try { LoanPay.settle(l, day, dd) } catch (_: Exception) { null } }

    fun finish(cc: Double, bb: Double, willClose: Boolean, lock: Writer.Lock?) {
        busy = true
        scope.launch {
            try {
                val closed = LoanPay.pay(l.str("_docId"), day, cc, bb, dd, if (sm) 0.0 else (relWt.toDoubleOrNull() ?: 0.0), willClose, lock, oldBook)
                android.widget.Toast.makeText(ctx, if (closed) "🎉 Loan A/C #${LoanTools.no(l)} poora Clear (Settled) ho gaya!" else if (oldBook) "✅ ${Fmt.rs(cc + bb)} purani book ka jama likh diya, daybook me nahi" else "✅ ${Fmt.rs(cc + bb)} Jama ho gaya, Cashbook me bhi", android.widget.Toast.LENGTH_LONG).show()
                onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Jama nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    fun withLock(cc: Double, bb: Double, willClose: Boolean) {
        if (oldBook) { finish(cc, bb, willClose, null); return } // cashbook me jaata hi nahi
        busy = true
        scope.launch {
            val lk = try { Writer.checkLock(day) } catch (_: Exception) { null }
            busy = false
            if (lk != null) ask = "${lk.why}\n\nCashbook entry ${lk.target.dayOfMonth}/${lk.target.monthValue}/${lk.target.year} (agle din) ki date par hogi." to { finish(cc, bb, willClose, lk) }
            else finish(cc, bb, willClose, null)
        }
    }
    fun saveJama() {
        err = null
        if (total <= 0) { err = "Cash ya Bank rakam sahi daalo."; return }
        if (oldBook && day.isAfter(LocalDate.now())) { err = "Purane jama ki tareekh aaj ke baad ki nahi ho sakti"; return }
        val start = Fmt.parse(l["date"])?.toLocalDate()
        if (start != null && day.isBefore(start)) { err = "Jama Date loan shuru hone ki date (${Fmt.date(l["date"])}) se pehle ki nahi ho sakti!"; return }
        if (sm) {
            if (LoanPay.wouldClose(l, day, c)) { err = "Itne paise se loan poora band ho jayega.\n\nLoan band karna (girvi wapas dena) sirf malik kar sakte hain. Thoda kam jama karo ya malik ko bulao."; return }
            withLock(c, 0.0, false); return
        }
        var p = LoanPay.probe(l, day, c, b, dd)
        var cc = c; var bb = b
        fun afterExtra() {
            val rw = relWt.toDoubleOrNull() ?: 0.0
            if (p.willClose && rw <= 0) ask = "Is jama se loan poora band ho jayega (girvi wapas).\n\nGirvi wapas dete waqt ka wajan nahi liya. Kante par tolkar wajan bharna achha rahega.\n\nBina wajan ke hi band karein? (Wajan baad me bhi daal sakte ho)" to { withLock(cc, bb, p.willClose) }
            else withLock(cc, bb, p.willClose)
        }
        if (p.extra >= 1) {
            ask = "${Fmt.rs(p.extra)} zyada hai. Wapas karna hai to Haan, amount theek karna hai to Nahi.\n\n(Haan par sirf ${Fmt.rs(p.applied)} jama hoga, zyada wala customer ko wapas)" to {
                val (x, y) = LoanPay.cutExtra(cc, bb, p.extra); cc = x; bb = y
                if (cc + bb <= 0) err = "Jama rakam 0 ho gayi. Rakam theek karo."
                else { p = LoanPay.probe(l, day, cc, bb, dd); afterExtra() }
            }
            return
        }
        afterExtra()
    }
    fun saveTop() {
        err = null
        val a = tAmt.toDoubleOrNull() ?: 0.0
        if (a <= 0) { err = "Top-up ki sahi rakam daalo"; return }
        busy = true
        scope.launch {
            val lk = try { Writer.checkLock(day) } catch (_: Exception) { null }
            busy = false
            val go = {
                busy = true
                scope.launch {
                    try { LoanPay.topUp(l.str("_docId"), day, a, tMode, lk); android.widget.Toast.makeText(ctx, "✅ Top-up ${Fmt.rs(a)} jud gaya", android.widget.Toast.LENGTH_LONG).show(); onClose() }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Top-up nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
                Unit
            }
            if (lk != null) ask = "${lk.why}\n\nCashbook entry ${lk.target.dayOfMonth}/${lk.target.monthValue}/${lk.target.year} (agle din) ki date par hogi." to go else go()
        }
    }

    ask?.let { (q, yes) ->
        AlertDialog(onDismissRequest = { ask = null }, containerColor = C.Card, text = { Text(q) },
            confirmButton = { TextButton({ ask = null; yes() }) { Text("Haan", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } })
    }
    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = C.Text, style = MaterialTheme.typography.titleMedium)
            Text("Kul baaki ${Fmt.rs(net.net)}  •  Byaaj baaki ${Fmt.rs(net.interest)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            GirviDueNote(l.str("customerId")) // v179: sirf dikhana, jama me nahi judta
            if (!sm) Seg(listOf("Jama", "Top-up"), tab, { tab = it; err = null })
            if (tab == "Jama") {
                if (sm) Text("Jama date: aaj (salesman sirf aaj ki date me, sirf Cash)", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                else DateBtn("Jama date", day, { day = it })
                if (!sm) { FChips(listOf("Abhi aaya paisa", "📒 Purani book"), if (oldBook) "📒 Purani book" else "Abhi aaya paisa") { oldBook = it.startsWith("📒") }
                    if (oldBook) Text("Ye paisa pehle aa chuka hai: sirf girvi ke khaate me likhega. Daybook, galla, bank me nahi jayega.", color = C.Orange, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { FLabel("Cash"); FField(cash, { cash = it }, "0", number = true, prefix = "₹") }
                    if (!sm) Column(Modifier.weight(1f)) { FLabel("Bank / UPI"); FField(bank, { bank = it }, "0", number = true, prefix = "₹") }
                }
                if (!sm) {
                    TapBtn("Poora chukao (rakam bharo)", C.Blue) {
                        val f = LoanPay.fillAmount(l, day, dd)
                        cash = com.bharti.pro.data.QuickDay.js(f); bank = ""
                        android.widget.Toast.makeText(ctx, if (dd > 0 && discInfo != null) "Chhoot $dd din (−${Fmt.rs(discInfo.disc)}) ke baad poora chukana: ${Fmt.rs(f)}" else "Poori rakam Cash me bhar di. Cash / Bank ya date badal sakte ho.", android.widget.Toast.LENGTH_LONG).show()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { FLabel("Byaaj chhoot (din)"); FField(disc, { disc = it.filter { ch -> ch.isDigit() }.take(2) }, "0", digitsOnly = true) }
                        Column(Modifier.weight(1f)) { FLabel("⚖️ Wapas wajan (g)"); FField(relWt, { relWt = it }, "sirf poora chukane par", number = true) }
                    }
                    discInfo?.let { Text(if (it.disc > 0) "Chhoot −${Fmt.rs(it.disc)} · Poora chukana ${Fmt.rs(it.settle)}" else "Is mahine me chhoot nahi banti", color = C.GoldDeep, style = MaterialTheme.typography.bodySmall) }
                    val rw = relWt.toDoubleOrNull() ?: 0.0
                    if (rw > 0 && l.num("weight") > 0) {
                        val d = Math.round((rw - l.num("weight")) * 1000) / 1000.0
                        Text((if (Math.abs(d) > 0.02) "⚠️ " else "✓ ") + "Rakhte waqt ${LoanTools.wt3(l["weight"])}g tha · Ab ${LoanTools.wt3(rw)}g · Fark ${LoanTools.diffStr(d)}",
                            color = if (Math.abs(d) > 0.02) C.Red else C.Green, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (total > 0) {
                    val toInt = Math.min(total, net.interest); val toPrin = Math.max(0.0, total - net.interest)
                    Text("Total ${Fmt.rs(total)} (Byaaj ${Fmt.rs(toInt)} | Mool ${Fmt.rs(toPrin)})", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                }
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
                FButton("Record Jama", busy = busy) { saveJama() }
            } else {
                DateBtn("Top-up date", day, { day = it })
                FLabel("Rakam"); FField(tAmt, { tAmt = it }, "0", number = true, prefix = "₹")
                FChips(listOf("Cash", "UPI", "Bank"), tMode) { tMode = it }
                Text("Grahak ko aur paisa dena (iska byaaj alag lagega)", color = C.Orange, style = MaterialTheme.typography.bodySmall)
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium) }
                FButton("Top-up Save", busy = busy) { saveTop() }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
