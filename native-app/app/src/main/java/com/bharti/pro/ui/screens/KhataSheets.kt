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
import androidx.compose.runtime.mutableStateListOf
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
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.KhataWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun f3k(v: Double) = String.format(java.util.Locale.US, "%.3f", v)

/** Mismatch: khaate ka balance chupchaap aage-peeche karna (date ke saath) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MismatchSheet(m: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cat = m.str("category").ifEmpty { "Both" }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var cash by remember { mutableStateOf("") }; var gold by remember { mutableStateOf("") }; var silver by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding()) {
            Text("Mismatch • ${m.str("name")}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Abhi: Cash ${Fmt.rs(QuickDay.pf(m["balance"]))} | Sona ${f3k(QuickDay.pf(m["goldBalance"]))} g | Chaandi ${f3k(QuickDay.pf(m["silverBalance"]))} g", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Text("+ = vyapari ko dena badhega, − = vyapari se lena", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(10.dp))
            DateBtn("Tareekh", day, { day = it }, Modifier.width(180.dp))
            Spacer(Modifier.height(8.dp))
            FField(cash, { cash = it }, "Cash ₹ (− bhi likh sakte ho)", number = true)
            if (cat != "Silver") { Spacer(Modifier.height(6.dp)); FField(gold, { gold = it }, "Sona g (fine)", number = true) }
            if (cat != "Gold") { Spacer(Modifier.height(6.dp)); FField(silver, { silver = it }, "Chaandi g (fine)", number = true) }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Mismatch balance update karo", busy = busy) {
                err = null; busy = true
                scope.launch {
                    try { KhataWriter.mismatch(m, day.toString(), cash.toDoubleOrNull() ?: 0.0, gold.toDoubleOrNull() ?: 0.0, silver.toDoubleOrNull() ?: 0.0)
                        android.widget.Toast.makeText(ctx, "✅ Mismatch balance updated (${day})", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
        }
    }
}

/** Purani entry (kaagaz ke khaate se): Liya / Diya, sona-chaandi wazan × (purity + wastage), rate kata, amount */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OldEntrySheet(m: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cat = m.str("category").ifEmpty { "Both" }
    var side by remember { mutableStateOf("LIYA") }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var metal by remember { mutableStateOf(if (cat == "Silver") "Silver" else "Gold") }
    var item by remember { mutableStateOf("") }
    var wt by remember { mutableStateOf("") }; var pur by remember { mutableStateOf("") }; var wst by remember { mutableStateOf("") }
    var fine by remember { mutableStateOf("") }; var fineManual by remember { mutableStateOf(false) }
    var rate by remember { mutableStateOf("") }; var basis by remember { mutableStateOf("99.5") }
    var cash by remember { mutableStateOf("") }
    val pending = remember { mutableStateListOf<KhataWriter.Old>() }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var askClear by remember { mutableStateOf(0) }
    var delId by remember { mutableStateOf<String?>(null) }
    val autoF = KhataWriter.autoFine(wt.toDoubleOrNull() ?: 0.0, pur.toDoubleOrNull() ?: 0.0, wst.toDoubleOrNull() ?: 0.0)
    val fv = if (fineManual) fine.toDoubleOrNull() ?: 0.0 else autoF
    fun cur() = KhataWriter.Old(side, day?.toString() ?: "", metal, item.trim(), wt.toDoubleOrNull() ?: 0.0, pur.toDoubleOrNull() ?: 0.0, wst.toDoubleOrNull() ?: 0.0,
        fv, rate.toDoubleOrNull() ?: 0.0, basis, cash.toDoubleOrNull() ?: 0.0)
    fun descr(e: KhataWriter.Old): String {
        val mN = if (e.metal == "Silver") "Chandi" else "Sona"; val p = mutableListOf<String>()
        if (e.fine > 0) p += "$mN${if (e.item.isNotEmpty()) " " + e.item else ""}: ${if (e.wt != 0.0) "${f3k(e.wt)}g × (${RepairFlowN(e.purity)} + ${RepairFlowN(e.wastage)}) = " else ""}${f3k(e.fine)} g fine"
        else if (e.item.isNotEmpty()) p += e.item
        if (e.rateCut) p += "Rate kata @ ₹${RepairFlowN(e.rate)} (${if (e.basis == "99.5") "99.5" else "pure"}) = ${Fmt.rs(e.cutAmount)}"
        if (e.cash > 0) p += "Amount ${Fmt.rs(Math.round(e.cash).toDouble())}"
        return p.joinToString(" · ")
    }
    fun clearForm() { item = ""; wt = ""; pur = ""; wst = ""; fine = ""; fineManual = false; rate = ""; cash = "" }
    fun save() {
        busy = true; err = null
        scope.launch {
            try { KhataWriter.addOld(m, pending.toList()); android.widget.Toast.makeText(ctx, "✅ ${pending.size} purani entry khaate me jud gayi", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    if (askClear > 0) AlertDialog(onDismissRequest = { askClear = 0 },
        confirmButton = { TextButton({ askClear = 0; save() }) { Text("Fir bhi save", color = C.Ink) } },
        dismissButton = { TextButton({ askClear = 0 }) { Text("Nahi", color = C.Red) } },
        text = { Text("⚠️ Is vyapari ka ${Fmt.date(m["lastClearDate"])} ko \"Hisab Clear\" hua tha.\n$askClear entry uss se pehle ki date ki hai — wo khaate me dikhegi, par abhi ke balance me NAHI judegi.") }, containerColor = C.Card)
    delId?.let { id ->
        AlertDialog(onDismissRequest = { delId = null },
            confirmButton = { TextButton({ delId = null; scope.launch { try { KhataWriter.deleteOld(m, id); android.widget.Toast.makeText(ctx, "Purani entry hata di", android.widget.Toast.LENGTH_SHORT).show() } catch (e: Exception) { err = Repo.friendly(e) } } }) { Text("Haan, hatao", color = C.Red) } },
            dismissButton = { TextButton({ delId = null }) { Text("Nahi", color = C.Text2) } }, text = { Text("Ye purani entry hata dein?") }, containerColor = C.Card)
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Purani entry • ${m.str("name")}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Kaagaz ke khaate ki purani len-den (sirf khaate me, cashbook / stock me nahi)", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Seg(listOf("⬇ Liya (Jama)", "⬆ Diya (Nama)"), if (side == "LIYA") "⬇ Liya (Jama)" else "⬆ Diya (Nama)", { side = if (it.startsWith("⬇")) "LIYA" else "DIYA" })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (day == null) Text("📅 Tareekh chuno", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.Field).press { day = LocalDate.now() }.padding(12.dp))
                else DateBtn("Tareekh", day!!, { day = it }, Modifier.width(170.dp))
                if (cat == "Both") Column(Modifier.weight(1f)) { FChips(listOf("Sona", "Chaandi"), if (metal == "Gold") "Sona" else "Chaandi") { metal = if (it == "Sona") "Gold" else "Silver" } }
            }
            Spacer(Modifier.height(6.dp))
            FField(item, { item = it }, "Maal (jaise Chain) — optional")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(wt, { wt = it }, "Wazan g", Modifier.weight(1f), number = true)
                FField(pur, { pur = it }, "Purity %", Modifier.weight(1f), number = true)
                FField(wst, { wst = it }, "Wastage %", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(if (fineManual) fine else if (autoF > 0) f3k(autoF) else "", { fine = it; fineManual = it.isNotEmpty() }, "Fine g", Modifier.weight(1f), number = true)
                FField(rate, { rate = it }, "Rate kata ₹/g", Modifier.weight(1f), number = true)
                Column(Modifier.weight(1f)) { FChips(listOf("99.5", "pure"), basis) { basis = it } }
            }
            Spacer(Modifier.height(6.dp))
            FField(cash, { cash = it }, "Amount ₹ (paisa liya / diya)", number = true, prefix = "₹")
            val ce = cur()
            if (ce.fine > 0 || ce.cash > 0) Text((if (side == "LIYA") "⬇ Liya: " else "⬆ Diya: ") + descr(ce), color = C.Ink, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            Text("+ Entry jodo", color = C.Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.GoldSoft).press {
                    err = null
                    if (day == null) err = "Date daalo" else if (!(ce.fine > 0) && !(ce.cash > 0)) err = "Wazan/Fine ya Amount daalo" else { pending.add(ce); clearForm() }
                }.padding(horizontal = 16.dp, vertical = 10.dp))
            if (pending.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Judi hui entries (${pending.size}) — abhi save nahi hui", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                pending.forEachIndexed { i, e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((if (e.side == "LIYA") "⬇ Liya" else "⬆ Diya") + " · ${Fmt.date(e.date)} · " + descr(e), color = if (e.side == "LIYA") Color(0xFF059669) else C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text("✕", color = C.Red, modifier = Modifier.press { pending.removeAt(i) }.padding(6.dp))
                    }
                }
                var g = 0.0; var s = 0.0; var c = 0.0
                pending.forEach { e -> val sg = if (e.side == "LIYA") 1 else -1; if (!e.rateCut) { if (e.metal == "Silver") s += sg * e.fine else g += sg * e.fine }; c += sg * (e.cutAmount + e.cash) }
                Text("Khaate par kul asar → " + listOfNotNull(if (cat != "Silver") "Sona ${f3k(g)} g" else null, if (cat != "Gold") "Chandi ${f3k(s)} g" else null, "Paisa ${Fmt.rs(c)}").joinToString(" | ") + " (+ = vyapari ko dena)",
                    color = C.Ink, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("✔ Sab save karein" + if (pending.isNotEmpty()) " (${pending.size})" else "", busy = busy) {
                err = null
                val c0 = cur()
                if (day != null && (c0.fine > 0 || c0.cash > 0)) { pending.add(c0); clearForm() }
                if (pending.isEmpty()) { err = "Koi entry nahi judi. Date aur Wazan/Fine ya Amount bhar ke \"+ Entry jodo\" dabao."; return@FButton }
                val cd = com.bharti.pro.data.Fmt.parse(m["lastClearDate"])
                val before = if (cd != null) pending.count { LocalDate.parse(it.date).atTime(12, 0) <= cd } else 0
                if (before > 0) askClear = before else save()
            }
            val olds = m.list("oldEntries")
            if (olds.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("Pehle ki purani entries (${olds.size})", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                olds.sortedByDescending { it.str("date") }.forEach { e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val oe = KhataWriter.Old(e.str("side"), e.str("date"), e.str("metal"), e.str("item"), QuickDay.pf(e["wt"]), QuickDay.pf(e["purity"]), QuickDay.pf(e["wastage"]),
                            QuickDay.pf(e["fine"]), if (e["rateCut"] == true) QuickDay.pf(e["rate"]) else 0.0, e.str("basis"), QuickDay.pf(e["cash"]))
                        Text((if (oe.side == "LIYA") "⬇ Liya" else "⬆ Diya") + " · ${Fmt.date(oe.date)} · " + descr(oe), color = C.Text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text("🗑", modifier = Modifier.press { delId = e.str("id") }.padding(6.dp))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

private fun RepairFlowN(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
