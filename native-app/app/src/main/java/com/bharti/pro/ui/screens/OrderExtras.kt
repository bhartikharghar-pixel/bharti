package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.CancelWriter
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderEdit
import com.bharti.pro.data.Repo
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NOTE_FMT = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)
private fun noteTime(at: Any?) = Fmt.parse(at)?.atZone(ZoneId.systemDefault())?.format(NOTE_FMT) ?: ""

/** orders.html Order notes: sirf dukaan ke liye, receipt / karigar slip par nahi chhapte */
@Composable
fun OrderNotesBox(o: Doc) {
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    var txt by remember(o.str("_docId")) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var delAsk by remember { mutableStateOf<String?>(null) }
    val notes = OrderEdit.notesOf(o).sortedByDescending { it.str("at") }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp)) {
        Text("📝 Order notes (sirf dukaan ke liye)", color = C.Text2, style = MaterialTheme.typography.labelLarge)
        notes.forEach { n ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(n.str("text"), color = C.Text, style = MaterialTheme.typography.bodyMedium)
                    Text(noteTime(n["at"]), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                }
                Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp).press { delAsk = n.str("id") })
            }
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FField(txt, { txt = it.take(500) }, "Note likho...", Modifier.weight(1f))
            Text(if (busy) "..." else "Save", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                if (busy) return@press
                if (txt.isBlank()) { android.widget.Toast.makeText(ctx, "Pehle note likho", android.widget.Toast.LENGTH_SHORT).show(); return@press }
                busy = true
                scope.launch {
                    try { OrderEdit.addNote(o, txt); txt = "" }
                    catch (e: Exception) { android.widget.Toast.makeText(ctx, "Note save nahi hua: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() }
                    finally { busy = false }
                }
            })
        }
    }
    delAsk?.let { id ->
        AlertDialog(onDismissRequest = { delAsk = null }, containerColor = C.Card, text = { Text("Ye note hata dein?") },
            confirmButton = { TextButton({
                delAsk = null
                scope.launch { try { OrderEdit.delNote(o, id) } catch (e: Exception) { android.widget.Toast.makeText(ctx, "Note hata nahi paaye: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() } }
            }) { Text("Hatao", color = C.Red) } },
            dismissButton = { TextButton({ delAsk = null }) { Text("Nahi", color = C.Text2) } })
    }
}

/** openEditHistory */
@Composable
fun EditHistoryDialog(o: Doc, onClose: () -> Unit) {
    val f = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    AlertDialog(onDismissRequest = onClose, containerColor = C.Card,
        title = { Text("Badlav ki history • ${o.str("invoiceNo")}") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val h = o.list("editHistory").reversed()
                if (h.isEmpty()) Text("Is order me abhi tak koi edit nahi hua.", color = C.Text3)
                h.forEach { e ->
                    Text("${Fmt.parse(e["date"])?.atZone(ZoneId.systemDefault())?.format(f) ?: ""} · ${e.str("by")}", color = C.Text, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                    @Suppress("UNCHECKED_CAST")
                    ((e["changes"] as? List<*>) ?: emptyList<Any>()).forEach { c -> Text("• $c", color = C.Text2, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Theek", color = C.Ink) } })
}

/** deleteOrderDirectly: chetawani → (karigar purity) → delete → aaya maal naye tag se → hisse bhi? */
@Composable
fun OrderDeleteFlow(o0: Doc, all: List<Doc>, rates: Map<String, Any?>, onDone: () -> Unit) {
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    var cur by remember { mutableStateOf(o0) }
    var plan by remember { mutableStateOf<OrderEdit.DelPlan?>(null) }
    var pct by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf("plan") } // plan | ask | recv | parts | info
    var info by remember { mutableStateOf("") }
    var parts by remember { mutableStateOf<List<Doc>>(emptyList()) }
    var queue by remember { mutableStateOf<List<Doc>>(emptyList()) }
    var tags by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(cur) {
        step = "plan"; plan = null; pct = ""
        plan = try { OrderEdit.plan(cur, rates) } catch (e: Exception) { info = "Hisaab nahi padh paaye: " + Repo.friendly(e); step = "info"; null }
        if (plan != null) { pct = plan!!.estPurity; step = "ask" }
    }
    fun next() {
        // hisse: sirf main order ke delete ke baad, ek baar puchho; phir queue ek-ek karke
        if (queue.isNotEmpty()) { val n = queue.first(); queue = queue.drop(1); cur = n; return }
        if (tags.isNotEmpty()) { info = "Naye tag: ${tags.joinToString(", ")}\nTag print Stock page se kar lo."; tags = emptyList(); step = "info"; return }
        onDone()
    }
    fun afterDelete() {
        if (cur === o0 && o0.str("parentOrderId").isEmpty()) {
            parts = CancelWriter.activeParts(o0, all)
            if (parts.isNotEmpty()) { step = "parts"; return }
        }
        next()
    }

    when (step) {
        "plan" -> AlertDialog(onDismissRequest = onDone, containerColor = C.Card, text = { Text("Hisaab dekh rahe hain...") }, confirmButton = {})
        "ask" -> plan?.let { p ->
            AlertDialog(onDismissRequest = { if (!busy) onDone() }, containerColor = C.Card,
                title = { Text("🗑 ${cur.str("invoiceNo")} delete?") },
                text = {
                    Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                        Text(p.message, style = MaterialTheme.typography.bodySmall)
                        if (p.needPurity) {
                            Spacer(Modifier.height(8.dp))
                            Text("${p.kName} ko diye purane sone (${String.format(Locale.US, "%.3f", p.issuedG)} g) ki purity % likho, taaki khaate me sahi fine jaaye. (Andaaz ho to wahi likh do. Khaali chhodoge to khaate me entry nahi jaayegi.)",
                                color = C.Text2, style = MaterialTheme.typography.bodySmall)
                            FField(pct, { pct = it }, "Purity %", number = true)
                        }
                    }
                },
                confirmButton = { TextButton({
                    if (busy) return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            val w = OrderEdit.delete(cur, p, pct.toDoubleOrNull() ?: 0.0)
                            android.widget.Toast.makeText(ctx, "Order delete ho gaya, stock wapas", android.widget.Toast.LENGTH_SHORT).show()
                            if (w != null) android.widget.Toast.makeText(ctx, w, android.widget.Toast.LENGTH_LONG).show()
                            if (p.recv.isNotEmpty()) step = "recv" else afterDelete()
                        } catch (e: Exception) { info = "Delete nahi hua: " + Repo.friendly(e); step = "info" } finally { busy = false }
                    }
                }) { Text(if (busy) "Ho raha hai..." else "Haan, delete", color = C.Red) } },
                dismissButton = { TextButton({ if (!busy) onDone() }) { Text("Nahi", color = C.Text2) } })
        }
        "recv" -> plan?.let { p ->
            AlertDialog(onDismissRequest = {}, containerColor = C.Card,
                text = { Text("Is order ka karigar se aaya maal dukaan me pada hai:\n" + p.recv.joinToString("\n") { i ->
                    "• ${i.str("category").ifEmpty { "Item" }} ${String.format(Locale.US, "%.3f", com.bharti.pro.data.anyNum(i["netWt"]).takeIf { it != 0.0 } ?: com.bharti.pro.data.anyNum(i["grossWt"]))} g ${i.str("purity")} (${i.str("barcode")})"
                } + "\n\nIse dukaan ke Tagged stock me NAYE TAG ke saath daalna hai?\n(Nahi dabao to Order tab me hi rahega)") },
                confirmButton = { TextButton({
                    if (busy) return@TextButton
                    busy = true
                    scope.launch {
                        try { tags = tags + CancelWriter.moveRecv(p.recv, cur) } catch (e: Exception) { android.widget.Toast.makeText(ctx, "Naya tag nahi bana: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() }
                        finally { busy = false; afterDelete() }
                    }
                }) { Text("Haan, naya tag", color = C.Ink) } },
                dismissButton = { TextButton({ afterDelete() }) { Text("Nahi", color = C.Text2) } })
        }
        "parts" -> AlertDialog(onDismissRequest = { next() }, containerColor = C.Card,
            text = { Text("Is order ke ${parts.size} aur hisse hain: ${parts.joinToString(", ") { it.str("invoiceNo") }}.\n\nUnhe bhi delete karna hai?") },
            confirmButton = { TextButton({ queue = parts; parts = emptyList(); next() }) { Text("Haan", color = C.Red) } },
            dismissButton = { TextButton({ parts = emptyList(); next() }) { Text("Nahi", color = C.Text2) } })
        "info" -> AlertDialog(onDismissRequest = { onDone() }, containerColor = C.Card, text = { Text(info) },
            confirmButton = { TextButton({ val q = queue.isNotEmpty(); if (q) next() else onDone() }) { Text("Theek", color = C.Ink) } })
    }
}

/** Order detail me: ✏️ Order badlo, badlav ki history, notes, delete (orders.html voActions jaisa) */
@Composable
fun OrderEditHooks(o: Doc, nav: Nav, onHist: (Doc) -> Unit, onDelete: (Doc) -> Unit) {
    if (o["isDeleted"] == true) return
    val canEdit = OrderEdit.blockReason(o) == null
    val nh = o.list("editHistory").size
    if (canEdit || nh > 0) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (canEdit) Text("✏️ Order badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { nav.go("editorder/" + android.net.Uri.encode(o.str("_docId").ifEmpty { o.str("id") })) })
        if (nh > 0) Text("🕘 Badlav ki history ($nh)", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { onHist(o) })
    }
    OrderNotesBox(o)
    if (OrderEdit.canDelete(o)) Text("🗑 Order delete karo (koi asar nahi)", color = C.Red, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).press { onDelete(o) }.padding(vertical = 6.dp))
}

@Composable
fun OrderDeleteFlowLive(o: Doc, all: List<Doc>, onDone: () -> Unit) {
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    OrderDeleteFlow(o, all, rates, onDone)
}
