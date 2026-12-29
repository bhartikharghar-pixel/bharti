package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SaleCancel
import com.bharti.pro.data.Writer
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** sales.html cancelModal: bill cancel, refund Cash / UPI / Bank, maal stock me wapas (order bill = order wapas Ready) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleCancelSheet(s: Doc, nav: Nav, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ratesRaw by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val modesRaw by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val rates = ratesRaw as? Map<*, *>; val modes = modesRaw as? Map<*, *>
    val isOrd = SaleCancel.isOrdBill(s)
    var amt by remember { mutableStateOf(SaleCancel.defaultRefund(s).let { if (it > 0) (if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()) else "0" }) }
    var mode by remember { mutableStateOf("Cash") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var askMelt by remember { mutableStateOf<String?>(null) }
    var askLock by remember { mutableStateOf<Writer.Lock?>(null) }
    var done by remember { mutableStateOf<SaleCancel.Done?>(null) }
    var tags by remember { mutableStateOf<List<String>?>(null) }
    val inv = s.str("invoiceNo").ifBlank { s.str("id") }
    val refund = amt.toDoubleOrNull() ?: 0.0
    // v115: is bill ka advance (zyada diya paisa jo grahak ke khaate me gaya)
    var adv by remember { mutableStateOf<SaleCancel.Adv?>(null) }
    val noCash = SaleCancel.advNoCash(s); val given = SaleCancel.givenBack(s) // v182
    val backTxt = if (noCash) "Khaate se hatao (paisa nahi dena)" else "Advance bhi wapas do"
    var advWay by remember { mutableStateOf(backTxt) }
    LaunchedEffect(s.str("id")) { adv = try { SaleCancel.billAdvance(s) } catch (_: Exception) { null } }
    val advBack = if (advWay == backTxt) (adv?.canBack ?: 0.0) else 0.0
    val needsCash = refund > 0 || advBack > 0.5 || (anyNum(s["oldGoldDeduction"]) > 0 && !isOrd)

    fun go(lock: Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try { done = SaleCancel.cancel(s.str("_docId").ifBlank { s.str("id") }, refund, mode, lock, modes, rates, advBack) }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Bill cancel nahi hua. Internet check karke dobara try karein. (" + Repo.friendly(e) + ")" }
            finally { busy = false }
        }
    }
    fun afterMelt() {
        if (!needsCash) { go(null); return }
        busy = true
        scope.launch {
            val l = try { Writer.checkLock() } catch (_: Exception) { null }
            busy = false
            if (l != null) askLock = l else go(null)
        }
    }
    fun start() {
        if (refund < 0) { err = "Sahi raqam daalein."; return }
        busy = true; err = null
        scope.launch {
            val w = try { SaleCancel.meltWarning(s, rates) } catch (_: Exception) { null }
            busy = false
            if (w != null) askMelt = w else afterMelt()
        }
    }

    tags?.let { ids -> TagPrintSheet(ids, nav) { tags = null; onClose() } }
    askMelt?.let { w ->
        AlertDialog(onDismissRequest = { askMelt = null }, containerColor = C.Card, text = { Text(w) },
            confirmButton = { TextButton({ askMelt = null; afterMelt() }) { Text("Haan, cancel karo", color = C.Red) } },
            dismissButton = { TextButton({ askMelt = null }) { Text("Nahi", color = C.Text2) } })
    }
    askLock?.let { l ->
        AlertDialog(onDismissRequest = { askLock = null }, containerColor = C.Card,
            confirmButton = { TextButton({ askLock = null; go(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ askLock = null }) { Text("Cancel mat karo", color = C.Text2) } },
            text = { Text("${l.why}\n\nCashbook me cancel ki entry ${Fmt.date(l.target.toString())} (agle khule din) ki date par darj hogi.") })
    }
    done?.let { d ->
        AlertDialog(onDismissRequest = { done = null; onClose() }, containerColor = C.Card,
            text = { Text("✅ ${d.msg}" + if (d.tagIds.isNotEmpty()) "\n\n🖨️ Wapas aaye ${d.tagIds.size} tag wale item ka barcode print karna hai?" else "") },
            confirmButton = {
                if (d.tagIds.isNotEmpty()) TextButton({ val ids = d.tagIds; done = null; tags = ids }) { Text("Tag print karo", color = C.Ink) }
                else TextButton({ done = null; onClose() }) { Text("OK", color = C.Ink) }
            },
            dismissButton = { if (d.tagIds.isNotEmpty()) TextButton({ done = null; onClose() }) { Text("Nahi", color = C.Text2) } })
    }

    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 22.dp).navigationBarsPadding()) {
            Text("Bill cancel karo", color = C.Red, style = MaterialTheme.typography.titleLarge)
            Text("Bill $inv\nBill total: ${Fmt.rs(anyNum(s["grandTotal"]))} • Mila: ${Fmt.rs(anyNum(s["paidAmount"]))}" +
                (if (anyNum(s["oldGoldDeduction"]) > 0) "\nPurana sona (exchange): ${Fmt.rs(anyNum(s["oldGoldDeduction"]))}" else ""),
                color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            if (isOrd) {
                Spacer(Modifier.height(10.dp))
                Text("🔨 Ye Order ka bill hai. Cancel karne par order wapas Ready ho jayega aur maal Order tab me aa jayega. Customer ka diya paisa order me jama rahega.\nPaisa lautana ho to Refund 0 rehne do aur baad me Order page se order Cancel karo (wahan refund aur naya tag dono hote hain).",
                    color = Color(0xFF4527A0), style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFFEDE7F6)).padding(10.dp))
            }
            Spacer(Modifier.height(12.dp))
            FLabel("Grahak ko wapas (Refund)")
            FField(amt, { amt = it.filter { c -> c.isDigit() || c == '.' } }, "0", number = true, prefix = "₹")
            Spacer(Modifier.height(10.dp))
            FLabel("Kaise wapas diya")
            FChips(listOf("Cash", "UPI", "Bank Transfer"), mode) { mode = it }
            adv?.takeIf { it.canBack > 0.5 }?.let { a ->
                Spacer(Modifier.height(10.dp))
                Text("💰 Is bill ka ${Fmt.rs(a.canBack)} advance grahak ke khaate me hai (zyada diya paisa).", color = C.Text, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                FChips(listOf(backTxt, "Khaate me rehne do"), advWay) { advWay = it }
                if (advBack > 0.5 && !noCash) Text("Grahak ko kul ${Fmt.rs(refund + advBack)} (${mode}) wapas: bill ka ${Fmt.rs(refund)} + advance ${Fmt.rs(advBack)}.",
                    color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
            if (given > 0.5) Text("⚠️ Is bill par grahak ko ${Fmt.rs(given)} diya gaya tha. Cancel karne se wo galle me apne aap nahi aata: grahak se wapas lo to \"Paisa aaya\" me likhna.",
                color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(10.dp))
            Text("☑ Maal apne aap stock me wapas aayega.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton(if (busy) "Cancel ho raha hai…" else "Cancel karo aur maal wapas", busy = busy,
                brush = androidx.compose.ui.graphics.SolidColor(C.Red), textColor = Color.White) { if (!busy) start() }
        }
    }
}
