package com.bharti.pro.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.KaamWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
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
import java.time.temporal.ChronoUnit

/** Kaam & Yaad (kaam.html): grahak ke kaam + dukaan ke kaam — Late / Aaj / Aage / Bina tarikh, Ho gaya, tarikh aage, note, naya */
@Composable
fun KaamScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val shop by remember { Repo.live("kaam") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Baaki") }
    var kind by rememberSaveable { mutableStateOf("Sab") }
    var q by rememberSaveable { mutableStateOf("") }
    var add by remember { mutableStateOf(false) }
    var noteFor by remember { mutableStateOf<KaamWriter.K?>(null) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    val all = remember(custs.docs, shop.docs) { KaamWriter.build(custs.docs, shop.docs) }
    val t = LocalDate.now().toString()
    val qq = q.trim().lowercase()
    val list = all.filter { (kind == "Sab" || (kind == "Grahak") == (it.src == "c")) && (qq.isEmpty() || "${it.name} ${it.mobile} ${it.title} ${it.task}".lowercase().contains(qq)) }
    val open = all.filter { it.status != "Done" }

    fun act(x: KaamWriter.K, msg: String?, block: suspend () -> Unit) {
        busyKey = x.key
        scope.launch {
            try { block(); msg?.let { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_SHORT).show() } }
            catch (e: Exception) { android.widget.Toast.makeText(ctx, "Save nahi hua: " + (e.message ?: Repo.friendly(e)), android.widget.Toast.LENGTH_LONG).show() }
            finally { busyKey = null }
        }
    }

    if (add) NewKaamSheet(custs.docs) { add = false }
    var editFor by remember { mutableStateOf<KaamWriter.K?>(null) }
    editFor?.let { x -> EditKaamSheet(x) { editFor = null } }
    noteFor?.let { x ->
        var txt by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { noteFor = null },
            confirmButton = { TextButton({ val n = txt.trim(); noteFor = null; if (n.isNotEmpty()) act(x, "Note jud gaya") { KaamWriter.note(x, n) } }) { Text("Jodo", color = C.Ink) } },
            dismissButton = { TextButton({ noteFor = null }) { Text("Nahi", color = C.Text2) } },
            title = { Text("Note") }, text = { FField(txt, { txt = it }, "Kya hua? (jaise: phone kiya, kal aayenge)") }, containerColor = C.Card)
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Kaam & Yaad", "${open.size} baaki", onBack = nav::back) { HeaderBtn(Icons.Rounded.Add, "Naya kaam") { add = true } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val late = open.count { it.due.isNotEmpty() && it.due < t }; val aaj = open.count { it.due == t }
                    Stat(Modifier.weight(1f), "LATE", "$late", C.Red); Stat(Modifier.weight(1f), "AAJ", "$aaj", C.Orange)
                    Stat(Modifier.weight(1f), "AAGE", "${open.count { it.due > t }}", C.Blue); Stat(Modifier.weight(1f), "BINA TARIKH", "${open.count { it.due.isEmpty() }}", C.Text2)
                }
                Seg(listOf("Baaki", "Ho gaya"), tab, { tab = it })
                SearchBox(q, { q = it }, "Naam, mobile ya kaam")
            }
            Spacer(Modifier.height(6.dp))
            FilterChips(listOf("Sab", "Grahak", "Dukaan"), kind, { kind = it })
            Spacer(Modifier.height(4.dp))
            if (!custs.loading && (custs.fromCache || custs.error != null)) OfflineBanner(custs.fromCache, custs.error)
            if (custs.loading || shop.loading) { ShimmerList(); return@Column }
            val rows: List<Pair<String?, KaamWriter.K>> = if (tab == "Ho gaya") {
                val lim = LocalDate.now().minusDays(30).toString()
                list.filter { it.status == "Done" && (it.doneAt.isEmpty() || it.doneAt.take(10) >= lim) }.sortedByDescending { it.doneAt }.map { null to it }
            } else {
                val L = list.filter { it.status != "Done" }
                val late = L.filter { it.due.isNotEmpty() && it.due < t }.sortedBy { it.due }
                val aaj = L.filter { it.due == t }
                val aage = L.filter { it.due > t }.sortedBy { it.due }
                val none = L.filter { it.due.isEmpty() }
                fun sec(title: String, l: List<KaamWriter.K>) = l.mapIndexed { i, x -> (if (i == 0) "$title (${l.size})" else null) to x }
                sec("🔴 LATE - tarikh nikal gayi", late) + sec("🟡 AAJ", aaj) + sec("🔵 AAGE", aage) + sec("⚪ BINA TARIKH", none)
            }
            if (rows.isEmpty()) { Empty(Icons.Rounded.AssignmentTurnedIn, if (tab == "Ho gaya") "Pichhle 30 din me koi kaam \"ho gaya\" nahi hua" else "Koi kaam baaki nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(rows, key = { it.second.key }) { (head, x) ->
                    Column {
                        if (head != null) Text(head, color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                        KaamCard(x, t, busyKey == x.key,
                            onDone = { act(x, "✓ Ho gaya") { KaamWriter.done(x) } },
                            onReopen = { act(x, null) { KaamWriter.reopen(x) } },
                            onShift = { n -> act(x, null) { val d = KaamWriter.shift(x, n); android.widget.Toast.makeText(ctx, "Tarikh: ${KaamWriter.fmtD(d)}", android.widget.Toast.LENGTH_SHORT).show() } },
                            onNote = { noteFor = x },
                            onCall = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + x.mobile.filter { it.isDigit() })).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                            onEdit = { editFor = x })
                    }
                }
                item { Text("✏️ = kaam badlo ya hatao", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
            }
        }
    }
}

@Composable
private fun KaamCard(x: KaamWriter.K, t: String, busy: Boolean, onDone: () -> Unit, onReopen: () -> Unit, onShift: (Long) -> Unit, onNote: () -> Unit, onCall: () -> Unit, onEdit: () -> Unit) {
    val reason = if (x.src == "s") "🏪 Dukaan ka kaam" else KaamWriter.REASONS.firstOrNull { it.first == x.reason }?.second ?: x.reason.ifEmpty { "Kaam" }
    val (dueTxt, dueCol) = when {
        x.status == "Done" -> ("✓ " + (if (x.doneAt.isNotEmpty()) KaamWriter.fmtD(x.doneAt.take(10)) else "Ho gaya")) to C.Green
        x.due.isNotEmpty() -> {
            val days = try { ChronoUnit.DAYS.between(LocalDate.parse(t), LocalDate.parse(x.due)) } catch (_: Exception) { 0L }
            when { days < 0 -> "⏰ ${-days} din late (${KaamWriter.fmtD(x.due)})" to C.Red; days == 0L -> "📌 Aaj" to C.Orange
                days == 1L -> "Kal (${KaamWriter.fmtD(x.due)})" to C.Blue; else -> KaamWriter.fmtD(x.due) to C.Blue }
        }
        else -> "Bina tarikh" to C.Text3
    }
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(x.name.ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (x.mobile.isNotBlank()) Text(x.mobile, color = C.Text3, style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(dueTxt, color = dueCol, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Pill(reason, if (x.src == "s") Color(0xFF0F766E) else C.Blue)
            }
        }
        Text(x.title, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        if (x.task.isNotBlank()) Text("📝 ${x.task}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
        if (x.price.isNotBlank()) Text("Budget: ₹${x.price}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
        x.history.take(3).forEach { Text(it, color = C.Text3, style = MaterialTheme.typography.labelSmall) }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (x.status != "Done") {
                MiniBtn("✓ Ho gaya", C.Green, !busy, onDone); MiniBtn("Kal pe", C.Text, !busy) { onShift(1) }; MiniBtn("+1 hafta", C.Text, !busy) { onShift(7) }
            } else MiniBtn("↩ Wapas kholo", C.Text, !busy, onReopen)
            MiniBtn("📝", C.Text, !busy, onNote)
            if (x.mobile.filter { it.isDigit() }.isNotEmpty()) MiniBtn("📞", C.Text, true, onCall)
            MiniBtn("✏️", C.Text, true, onEdit)
        }
    }
}

@Composable
private fun MiniBtn(t: String, col: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(t, color = if (enabled) col else C.Text3, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Field).press(if (enabled) onClick else null).padding(horizontal = 9.dp, vertical = 6.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewKaamSheet(custs: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf("Grahak") }
    var cust by remember { mutableStateOf<Doc?>(null) }
    var cq by remember { mutableStateOf("") }
    var newC by remember { mutableStateOf(false) }
    var ncName by remember { mutableStateOf("") }; var ncMob by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("Kaam (Yaad)") }
    var title by remember { mutableStateOf("") }; var price by remember { mutableStateOf("") }
    var party by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(LocalDate.now().plusDays(1).toString()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Naya kaam", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Seg(listOf("Grahak", "Dukaan"), kind, { kind = it })
            Spacer(Modifier.height(10.dp))
            if (kind == "Grahak") {
                val c = cust
                if (c != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(c.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall); Text(c.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall) }
                        Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
                    }
                } else if (newC) {
                    FField(ncName, { ncName = it }, "Naya grahak: naam"); Spacer(Modifier.height(6.dp)); FField(ncMob, { ncMob = it.take(10) }, "Mobile", digitsOnly = true)
                    Text("Purana grahak chuno", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp).press { newC = false })
                } else {
                    SearchBox(cq, { cq = it }, "Grahak ka naam ya mobile")
                    val v = cq.trim().lowercase()
                    if (v.replace(" ", "").length >= 3) custs.filter { it.str("name").lowercase().contains(v) || it.str("nameHi").contains(v) || it.str("mobile").contains(v) }.take(8).forEach { r ->
                        Row(Modifier.fillMaxWidth().press { cust = r; cq = "" }.padding(vertical = 8.dp)) {
                            Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Text(r.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("+ Naya grahak", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp).press { newC = true })
                }
                Spacer(Modifier.height(10.dp))
                FLabel("Kis liye?")
                FChips(KaamWriter.REASONS.map { it.second }, KaamWriter.REASONS.first { it.first == reason }.second, scroll = true) { s -> reason = KaamWriter.REASONS.first { it.second == s }.first }
            } else {
                FField(party, { party = it }, "Kiska / kahan (jaise karigar, bank) — zaroori nahi")
            }
            Spacer(Modifier.height(10.dp))
            FField(title, { title = it }, "Kaam kya hai (jaise: 22K chain 20g dikhana)")
            if (kind == "Grahak") { Spacer(Modifier.height(8.dp)); FField(price, { price = it }, "Budget ₹ (zaroori nahi)", digitsOnly = true) }
            Spacer(Modifier.height(10.dp))
            FLabel("Kab tak?")
            val opts = listOf("Aaj" to today.toString(), "Kal" to today.plusDays(1).toString(), "7 din" to today.plusDays(7).toString(), "Bina tarikh" to "")
            FChips(opts.map { it.first }, opts.firstOrNull { it.second == due }?.first ?: "", scroll = true) { s -> due = opts.first { it.first == s }.second }
            Spacer(Modifier.height(6.dp))
            if (due.isNotEmpty()) DateBtn("Tarikh", LocalDate.parse(due), { due = it.toString() }, Modifier.width(180.dp))
            Spacer(Modifier.height(10.dp))
            FField(note, { note = it }, "Note (zaroori nahi)")
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Kaam jodo", busy = busy) {
                err = null
                if (title.isBlank()) { err = "Kaam kya hai, likho"; return@FButton }
                if (kind == "Grahak" && cust == null && ncName.isBlank()) { err = "Customer chuno ya naya customer ka naam likho"; return@FButton }
                busy = true
                scope.launch {
                    try {
                        if (kind == "Dukaan") KaamWriter.addShop(title.trim(), party.trim(), due, note.trim())
                        else KaamWriter.addCustomer(cust?.str("_docId"), ncName, ncMob, title.trim(), reason, price, due, note.trim())
                        android.widget.Toast.makeText(ctx, "Kaam jud gaya", android.widget.Toast.LENGTH_SHORT).show()
                        onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditKaamSheet(x: KaamWriter.K, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(x.title) }
    var reason by remember { mutableStateOf(x.reason.ifEmpty { "Kaam (Yaad)" }) }
    var price by remember { mutableStateOf(x.price) }
    var party by remember { mutableStateOf(if (x.src == "s" && x.name != "Dukaan") x.name else "") }
    var due by remember { mutableStateOf(x.due) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var askDel by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    if (askDel) AlertDialog(onDismissRequest = { askDel = false },
        confirmButton = { TextButton({
            askDel = false; busy = true
            scope.launch {
                try { KaamWriter.delete(x); android.widget.Toast.makeText(ctx, "Hata diya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Nahi hua: " + Repo.friendly(e) } finally { busy = false }
            }
        }) { Text("Haan, hatao", color = C.Red) } },
        dismissButton = { TextButton({ askDel = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("Kaam hatayein?") }, text = { Text("\"${x.title}\" ko hamesha ke liye hatana hai?") }, containerColor = C.Card)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Kaam badlo", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(if (x.src == "c") "${x.name} ${x.mobile}" else "🏪 Dukaan ka kaam", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            if (x.src == "c") {
                FLabel("Kis liye?")
                val lbl = KaamWriter.REASONS.firstOrNull { it.first == reason }?.second
                FChips(KaamWriter.REASONS.map { it.second }, lbl ?: "", scroll = true) { sv -> reason = KaamWriter.REASONS.first { it.second == sv }.first }
                Spacer(Modifier.height(8.dp))
            } else { FField(party, { party = it }, "Kiska / kahan (zaroori nahi)"); Spacer(Modifier.height(8.dp)) }
            FField(title, { title = it }, "Kaam kya hai")
            if (x.src == "c") { Spacer(Modifier.height(8.dp)); FField(price, { price = it }, "Budget ₹ (zaroori nahi)", digitsOnly = true) }
            Spacer(Modifier.height(10.dp))
            FLabel("Kab tak?")
            val opts = listOf("Aaj" to today.toString(), "Kal" to today.plusDays(1).toString(), "7 din" to today.plusDays(7).toString(), "Bina tarikh" to "")
            FChips(opts.map { it.first }, opts.firstOrNull { it.second == due }?.first ?: "", scroll = true) { sv -> due = opts.first { it.first == sv }.second }
            Spacer(Modifier.height(6.dp))
            if (due.isNotEmpty()) DateBtn("Tarikh", try { LocalDate.parse(due) } catch (_: Exception) { today }, { due = it.toString() }, Modifier.width(180.dp))
            Spacer(Modifier.height(8.dp))
            FField(note, { note = it }, "Kya badla? (zaroori nahi)")
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Save", busy = busy) {
                err = null
                if (title.isBlank()) { err = "Kaam kya hai, likho"; return@FButton }
                busy = true
                scope.launch {
                    try { KaamWriter.edit(x, title.trim(), reason, price, party, due, note.trim()); android.widget.Toast.makeText(ctx, "Save ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose() }
                    catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Text("🗑 Kaam hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 12.dp).press { askDel = true })
            Spacer(Modifier.height(10.dp))
        }
    }
}
