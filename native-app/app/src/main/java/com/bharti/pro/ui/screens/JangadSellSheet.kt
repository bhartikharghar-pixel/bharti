package com.bharti.pro.ui.screens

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.JangadWriter
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.jsFixed
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun nx(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** Jangad: party ne maal rakh liya → vyapari ke khaate me (jangad.html saveSell) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JangadSellSheet(j: Doc, k: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val it0 = j.list("items")[k]
    val silver = JangadWriter.isSilv(it0)
    val wt = QuickDay.pf(it0["wt"])
    var m by remember { mutableStateOf<Doc?>(null) }
    var mq by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(false) }
    if (!picked && mer.docs.isNotEmpty()) {
        picked = true
        m = mer.docs.firstOrNull { it.str("id") == j.str("merchantId") && j.str("merchantId").isNotEmpty() } ?: mer.docs.firstOrNull { it.str("name").trim().lowercase() == j.str("party").trim().lowercase() }
    }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var touch by remember { mutableStateOf(nx(JangadWriter.purPct(it0.str("purity"), silver))) }
    var bhav by remember { mutableStateOf(false) }
    val r0 = (ratesV as? Map<*, *>)?.let { if (silver) QuickDay.pf(it["rateSilver"]) / 1000 else QuickDay.pf(it["rate24k"]) / 10 } ?: 0.0
    var rate by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("") }
    var amtManual by remember { mutableStateOf(false) }
    var cash by remember { mutableStateOf("") }; var upi by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<OfficeWriter.DayLock?, Writer.Lock?>?>(null) }
    if (rate.isEmpty() && r0 > 0) rate = nx(jsFixed(r0, 2))
    val t = touch.toDoubleOrNull() ?: 0.0
    val fine = jsFixed(wt * t / 100, 3)
    val rv = rate.toDoubleOrNull() ?: 0.0
    val amount = if (amtManual) amt.toDoubleOrNull() ?: 0.0 else if (fine > 0 && rv > 0) Math.round(fine * rv).toDouble() else 0.0
    val paid = (cash.toDoubleOrNull() ?: 0.0) + (upi.toDoubleOrNull() ?: 0.0)
    val mN = if (silver) "chandi" else "sona"

    fun save(rl: OfficeWriter.DayLock?, cl: Writer.Lock?) {
        val mm = m ?: return
        busy = true; err = null
        scope.launch {
            try {
                JangadWriter.sell(j, k, JangadWriter.Sell(mm, day.toString(), t, bhav, rv, amount, cash.toDoubleOrNull() ?: 0.0, upi.toDoubleOrNull() ?: 0.0), rl, cl)
                android.widget.Toast.makeText(ctx, "${mm.str("name")} ke khaate me chala gaya", android.widget.Toast.LENGTH_LONG).show(); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Pura save nahi hua: " + Repo.friendly(e) + ". Vyapari ka khaata dekh lo, dobara mat dabao." } finally { busy = false }
        }
    }
    ask?.let { (rl, cl) ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; save(rl, cl) }) { Text("Haan, pakka", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Pakka?") },
            text = { Text("${it0.str("name")} ${it0.str("barcode")} — ${m?.str("name")}\n${String.format(java.util.Locale.US, "%.3f", wt)} g × ${nx(t)}% = ${String.format(java.util.Locale.US, "%.3f", fine)} g fine $mN\n" +
                (if (bhav) "Bhav kata: ${Fmt.rs(amount)}" else "Khaate me ${String.format(java.util.Locale.US, "%.3f", fine)} g fine lena") + (if (paid > 0) "\nAbhi mila: ${Fmt.rs(paid)}" else "") +
                listOfNotNull(rl?.let { "\n\n${it.why}\nKhaata entry ${Fmt.date(it.target.toString())} par." }, cl?.let { "\n${it.why}\nCashbook entry ${Fmt.date(it.target.toString())} par." }).joinToString("")) },
            containerColor = C.Card)
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Unhone rakh liya → khaate me", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${it0.str("name")} ${it0.str("barcode")} • ${it0.str("purity")} • ${String.format(java.util.Locale.US, "%.3f", wt)} g (${if (silver) "Chaandi" else "Sona"}) • ${j.str("no")}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            FLabel("Vyapari")
            val sel = m
            if (sel != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("✓ ${sel.str("name")}", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { m = null })
            } else {
                SearchBox(mq, { mq = it }, "Vyapari ka naam")
                val q = mq.trim().lowercase()
                mer.docs.filter { q.isEmpty() || it.str("name").lowercase().contains(q) }.sortedBy { it.str("name").lowercase() }.take(10).forEach { r ->
                    Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { m = r; mq = "" }.padding(vertical = 6.dp))
                }
                Text("Party vyapari list me nahi hai? Pehle Vyapari page par jodo.", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DateBtn("Tareekh", day, { day = it }, Modifier.width(160.dp))
                FField(touch, { touch = it }, "Touch %", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(8.dp))
            Seg(listOf("Fine khaate me", "Bhav kaat do"), if (bhav) "Bhav kaat do" else "Fine khaate me", { bhav = it == "Bhav kaat do"; amtManual = false })
            if (bhav) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(rate, { rate = it; amtManual = false }, if (silver) "Bhav ₹/g (999)" else "Bhav ₹/g (24K)", Modifier.weight(1f), number = true, prefix = "₹")
                    FField(if (amtManual) amt else nx(amount), { amt = it; amtManual = true }, "Kul rakam", Modifier.weight(1f), number = true, prefix = "₹")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(cash, { cash = it }, "Abhi mila Cash", Modifier.weight(1f), number = true, prefix = "₹")
                FField(upi, { upi = it }, "Abhi mila UPI", Modifier.weight(1f), number = true, prefix = "₹")
            }
            Spacer(Modifier.height(8.dp))
            val left = amount - paid
            Text("${String.format(java.util.Locale.US, "%.3f", wt)} g × ${nx(t)}% = ${String.format(java.util.Locale.US, "%.3f", fine)} g fine $mN\n" +
                (if (bhav) "Bhav kata ${Fmt.rs(amount)}" + (if (paid > 0) " − abhi mila ${Fmt.rs(paid)}" else "") + " → " + (if (left > 0) "vyapari se lena ${Fmt.rs(left)}" else if (left < 0) "vyapari ko dena ${Fmt.rs(-left)}" else "hisaab barabar")
                else "Vyapari ke khaate me ${String.format(java.util.Locale.US, "%.3f", fine)} g fine $mN lena (baad me Rate Cut se bhav kaat sakte ho)" + if (paid > 0) "\nAbhi mila ${Fmt.rs(paid)} — khaate me jama hoga" else ""),
                color = C.Ink, style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFF8E1)).padding(10.dp))
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Khaate me daalo", busy = busy) {
                err = null
                when {
                    m == null -> err = "Vyapari chuno"
                    !(t > 0 && t <= 100.5) -> err = "Touch % sahi daalo (jaise 92)"
                    fine <= 0 -> err = "Fine wazan 0 hai"
                    bhav && amount <= 0 -> err = "Bhav aur kul rakam daalo"
                    day.toString() < j.str("date") -> err = "Jangad ki tareekh se pehle ki tareekh nahi ho sakti"
                    else -> {
                        busy = true
                        scope.launch {
                            val rl = try { OfficeWriter.recordLock(day) } catch (_: Exception) { null }
                            val cl = if (paid > 0) try { Writer.checkLock(day) } catch (_: Exception) { null } else null
                            busy = false
                            ask = rl to cl
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
