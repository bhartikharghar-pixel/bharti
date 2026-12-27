package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.RateCutCalc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.dk
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Rate Cut (ratecut.html): vyapari ke khaate ka sona paise me (ya paisa sone me) bhav kaat kar badalna + history */
@Composable
fun RateCutScreen(nav: Nav) {
    val cuts by remember { Repo.live("rate_cuts") }.collectAsStateWithLifecycle()
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    var preset by rememberSaveable { mutableStateOf("Is mahine") }
    var from by rememberSaveable { mutableStateOf(presetRange("Is mahine").first.toString()) }
    var to by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var q by rememberSaveable { mutableStateOf("") }
    var add by remember { mutableStateOf(false) }
    val names = remember(ms.docs) { ms.docs.associate { it.str("id") to it.str("name") } }
    val liab = ms.docs.sumOf { it.num("goldBalance") }
    val f = LocalDate.parse(from); val t = LocalDate.parse(to)
    val list = remember(cuts.docs, names, from, to, q) {
        val qq = q.trim().lowercase()
        cuts.docs.filter { c ->
            val d = dk(c["date"])
            d >= from && d <= to && (qq.isEmpty() || (names[c.str("merchantId")] ?: "").lowercase().contains(qq))
        }.sortedByDescending { Fmt.parse(it["date"])?.toString() ?: "" }
    }
    if (add) RateCutSheet(ms.docs) { add = false }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Rate Cuts", "Vyapari ka sona ⇄ paisa", onBack = nav::back) { if (!Repo.isSalesman) HeaderBtn(label = "+ Rate Cut") { add = true } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "KUL SONA (VYAPARI)", gram3(liab), if (liab >= 0) C.Red else C.Green)
                    Stat(Modifier.weight(1f), "KATA (CASH)", Fmt.rs(list.sumOf { abs(it.num("amount")) }), C.Text)
                    Stat(Modifier.weight(1f), "KATA (SONA)", gram3(list.sumOf { abs(it.num("weight")) }), C.GoldDeep)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateBtn("Se", f, { d -> from = d.toString(); if (d > t) to = d.toString(); preset = "" }, Modifier.weight(1f))
                    DateBtn("Tak", t, { d -> to = d.toString(); if (d < f) from = d.toString(); preset = "" }, Modifier.weight(1f))
                }
                SearchBox(q, { q = it }, "Vyapari ka naam")
            }
            Spacer(Modifier.height(8.dp))
            FilterChips(PRESETS, preset, { p -> preset = p; presetRange(p).let { from = it.first.toString(); to = it.second.toString() } })
            Spacer(Modifier.height(6.dp))
            if (!cuts.loading && (cuts.fromCache || cuts.error != null)) OfflineBanner(cuts.fromCache, cuts.error)
            if (cuts.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.AutoMirrored.Rounded.TrendingDown, "Is samay me koi rate cut nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { c ->
                    val c2g = c.str("cutMode") == "cash_to_gold"
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(names[c.str("merchantId")]?.ifBlank { null } ?: c.str("merchantName").ifBlank { c.str("partyName") }.ifBlank { "Unknown" }, color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("${Fmt.date(c["date"])} ${Fmt.time(c["date"])} • ${c.str("purity")} • ₹${c.str("rate")}/g" +
                                    if (c.str("rateBasis") == "99.5" && c.str("enteredRate").isNotEmpty()) " (99.5: ₹${c.str("enteredRate")})" else "",
                                    color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                Spacer(Modifier.height(3.dp))
                                when {
                                    c2g -> Pill(if (c.str("metal") == "Silver") "Paisa → Chandi" else "Paisa → Sona", C.Blue)
                                    c.num("weight") >= 0 -> Pill("Dukaan ko dena tha", C.Red)
                                    else -> Pill("Karigar ko dena tha", C.Green)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Fmt.rs(abs(c.num("amount"))), color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text(gram3(abs(c.num("weight"))), color = C.GoldDeep, style = MaterialTheme.typography.bodySmall)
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
private fun RateCutSheet(merchants: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    val purities = remember(rates) {
        listOf("24K", "22K", "18K") + ((rates["customPurities"] as? List<*>)?.filter { com.bharti.pro.data.CatSetup.shown(it) }?.mapNotNull { (it as? Map<*, *>)?.get("name")?.toString() } ?: emptyList())
    }
    var mode by remember { mutableStateOf("Sona → Paisa") }
    val cash = mode == "Paisa → Sona"
    var m by remember { mutableStateOf<Doc?>(null) }
    var mq by remember { mutableStateOf("") }
    var purity by remember { mutableStateOf("24K") }
    var b995 by remember { mutableStateOf(true) }
    var rate by remember { mutableStateOf("") }
    var wt by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Pair<String, OfficeWriter.DayLock?>?>(null) }

    // Bhav apne aap (autoFillRate)
    LaunchedEffect(purity, b995, rates) { RateCutCalc.autoRate(purity, b995, rates).let { rate = if (it > 0) it.toString() else "" } }
    // Vyapari chunte hi baaki khaata bhar do (updateMerchantBalance)
    LaunchedEffect(m?.str("_docId"), mode) {
        val x = m ?: return@LaunchedEffect
        if (cash) { val a = abs(x.num("balance")); amt = if (a > 0) a.roundToLong().toString() else "" }
        else { val g = abs(x.num("goldBalance")); wt = if (g > 0) String.format(Locale.US, "%.3f", g) else "" }
    }
    val entered = rate.toDoubleOrNull() ?: 0.0
    val pure = RateCutCalc.pureRate(entered, b995)
    val total = (wt.toDoubleOrNull() ?: 0.0) * pure
    val fine = if (pure > 0) (amt.toDoubleOrNull() ?: 0.0) / pure else 0.0

    fun doSave(lock: OfficeWriter.DayLock?) {
        val x = m ?: return
        busy = true
        scope.launch {
            try {
                val msg = if (cash) {
                    val fn = OfficeWriter.rateCutCash(x.str("_docId"), amt.toDouble(), entered, b995, purity, lock)
                    "Rate Cut ho gaya: ${Fmt.rs(amt.toDouble())} = ${String.format(Locale.US, "%.3f", fn)} g"
                } else {
                    val tt = OfficeWriter.rateCutGold(x.str("_docId"), wt.toDouble(), entered, b995, purity, lock)
                    "Rate Cut ho gaya: ${wt} g = ${Fmt.rs(tt.toDouble())}"
                }
                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                onClose()
            } catch (e: Exception) {
                err = if (e is IllegalStateException) e.message else Repo.friendly(e)
            } finally { busy = false }
        }
    }

    fun ask() {
        err = null
        val x = m ?: run { err = "Vyapari chuniye"; return }
        if (entered <= 0) { err = "Bhav daaliye"; return }
        val rateTxt = if (b995) "99.5 Bhav: ₹${rate}/g ➔ Pure: ₹${String.format(Locale.US, "%.2f", pure)}/g" else "Pure Rate: ₹${String.format(Locale.US, "%.2f", pure)}/g"
        val text = if (cash) {
            val a = (amt.toDoubleOrNull() ?: 0.0).roundToLong()
            if (a <= 0) { err = "Raqam daaliye"; return }
            val bal = x.num("balance")
            if (a > abs(bal).roundToLong()) { err = "Is vyapari ka paise ka balance sirf ${Fmt.rs(abs(bal))} hai"; return }
            "${Fmt.rs(a.toDouble())} ➔ ${String.format(Locale.US, "%.3f", a / pure)} g fine (99.9)\n$rateTxt\n" +
                if (bal < 0) "Vyapari aapko itna sona dega." else "Aapko vyapari ko itna sona dena hoga."
        } else {
            val w = wt.toDoubleOrNull() ?: 0.0
            if (w <= 0) { err = "Wazan daaliye"; return }
            val g = x.num("goldBalance")
            if (w > Math.round(abs(g) * 1000.0) / 1000.0) { err = "Khaate me sirf ${String.format(Locale.US, "%.3f", abs(g))} g kaatne layak sona hai"; return }
            "$w g sona (${if (g >= 0) "Dukaan ko dena" else "Vyapari ko dena"})\n$rateTxt\n= ${Fmt.rs((w * pure).roundToLong().toDouble())} paise me badlega"
        }
        busy = true
        scope.launch {
            val lock = try { OfficeWriter.recordLock() } catch (_: Exception) { null }
            busy = false
            confirm = text to lock
        }
    }

    confirm?.let { (txt, lock) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            confirmButton = { TextButton({ confirm = null; doSave(lock) }) { Text(if (lock != null) "Haan, agle din par" else "Haan, kaato", color = C.Ink) } },
            dismissButton = { TextButton({ confirm = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Rate Cut pakka?") },
            text = { Text(txt + (lock?.let { "\n\n${it.why}\nYe ${it.target.dayOfMonth}/${it.target.monthValue}/${it.target.year} ki date par darj hoga." } ?: "")) },
            containerColor = C.Card,
        )
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Rate Cut", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            FChips(listOf("Sona → Paisa", "Paisa → Sona"), mode) { mode = it }
            Spacer(Modifier.height(12.dp))
            FLabel("Vyapari")
            val x = m
            if (x != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(x.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall)
                        if (cash) {
                            val b = x.num("balance")
                            Text("Paisa: ${Fmt.rs(abs(b))} " + if (b < 0) "(vyapari ke paas aapka)" else "(aapko dena hai)", color = if (b < 0) C.Green else C.Red, style = MaterialTheme.typography.bodySmall)
                        } else {
                            val g = x.num("goldBalance")
                            Text("Sona: ${gram3(abs(g))} " + if (g >= 0) "(dukaan ko dena)" else "(karigar ko dena)", color = if (g >= 0) C.Red else C.Green, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { m = null })
                }
            } else {
                SearchBox(mq, { mq = it }, "Vyapari ka naam")
                val qq = mq.trim().lowercase()
                merchants.filter { qq.isEmpty() || it.str("name").lowercase().contains(qq) }
                    .sortedByDescending { abs(if (cash) it.num("balance") else it.num("goldBalance")) }.take(6).forEach { r ->
                        Row(Modifier.fillMaxWidth().press { m = r; mq = "" }.padding(vertical = 8.dp)) {
                            Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(if (cash) Fmt.rs(r.num("balance")) else gram3(r.num("goldBalance")), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                    }
            }
            Spacer(Modifier.height(12.dp))
            FLabel("Purity")
            FChips(purities, purity, scroll = true) { purity = it }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Bhav kis ka"); FChips(listOf("99.5", "Pure 99.9"), if (b995) "99.5" else "Pure 99.9") { b995 = it == "99.5" } }
            }
            Spacer(Modifier.height(12.dp))
            FLabel("Bhav (₹ / gram)")
            FField(rate, { rate = it }, "Rate", number = true, prefix = "₹")
            if (b995 && entered > 0) Text("Pure (99.9) Rate: ₹${String.format(Locale.US, "%.2f", pure)}/g  (₹$rate ÷ 0.995)", color = C.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            if (cash) {
                FLabel("Kitne rupaye ka bhav kaatna hai")
                FField(amt, { amt = it }, "Raqam", number = true, prefix = "₹")
                Spacer(Modifier.height(8.dp))
                Text("Itna fine sona (99.9) khaate me chadhega: ${String.format(Locale.US, "%.3f", fine)} g" +
                    if (b995 && entered > 0) " (= ${String.format(Locale.US, "%.3f", (amt.toDoubleOrNull() ?: 0.0) / entered)} g @ 99.5)" else "",
                    color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
            } else {
                FLabel("Kitna sona kaatna hai (gram)")
                FField(wt, { wt = it }, "Wazan", number = true)
                Spacer(Modifier.height(8.dp))
                Text("Paise me: ${Fmt.rs(total.roundToLong().toDouble())}", color = C.GoldDeep, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(16.dp))
            FButton("Rate Cut karo", busy = busy) { ask() }
            Spacer(Modifier.height(16.dp))
        }
    }
}
