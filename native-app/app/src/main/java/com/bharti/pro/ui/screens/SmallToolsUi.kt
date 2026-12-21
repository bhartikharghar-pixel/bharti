package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SmallTools
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private fun tst(ctx: android.content.Context, m: String) = android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show()

/** merchants.html deleteMerchant: "Party Delete" */
@Composable
fun MerchantDeleteLink(m: Doc, orders: List<Doc>, onDeleted: () -> Unit) {
    if (Repo.isSalesman) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    Text("🗑 Party Delete", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp).press {
        val b = SmallTools.merchantBlock(m, orders)
        if (b != null) tst(ctx, b) else ask = true
    })
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card,
        text = { Text("DANGER: \"${m.str("name")}\" party ko hamesha ke liye delete karna hai?\n\n(Iski purani purchase / payment entry waise hi rahengi.)") },
        confirmButton = { TextButton({
            ask = false
            scope.launch { try { SmallTools.deleteMerchant(m); tst(ctx, "Vyapari delete ho gaya"); onDeleted() } catch (e: Exception) { tst(ctx, "Delete nahi hua: " + Repo.friendly(e)) } }
        }) { Text("Haan, delete", color = C.Red) } },
        dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Text2) } })
}

/** index.html roj subah bhav: aaj ka bhav nahi bhara to ek baar puchho ("Kal wala hi" = aaj nahi puchhna) */
@Composable
fun RateAskDialog() {
    if (Repo.isSalesman) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val r = (ratesV as? Map<String, Any?>) ?: return
    val prefs = remember { ctx.getSharedPreferences("bj_prefs", android.content.Context.MODE_PRIVATE) }
    val today = LocalDate.now().toString()
    var hidden by remember { mutableStateOf(prefs.getString("bj_rate_skip_day", "") == today) }
    if (hidden || !SmallTools.needRate(r)) return
    fun v(x: Any?) = anyNum(x).let { if (it == 0.0) "" else com.bharti.pro.data.QuickDay.js(it) }
    var r24 by remember { mutableStateOf(v(r["rate24k"])) }; var sil by remember { mutableStateOf(v(r["rateSilver"])) }
    var r22 by remember { mutableStateOf(v(r["rate22k"])) }; var r18 by remember { mutableStateOf(v(r["rate18k"])) }
    var t22 by remember { mutableStateOf(false) }; var t18 by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun on24(x: String) {
        r24 = x; val a = x.toDoubleOrNull() ?: 0.0
        if (a > 0) { if (!t22) r22 = com.bharti.pro.data.QuickDay.js(SmallTools.auto22(a, r)); if (!t18) r18 = com.bharti.pro.data.QuickDay.js(SmallTools.auto18(a, r)) }
    }
    fun save() {
        busy = true
        scope.launch {
            try { SmallTools.saveRate(r, r24.toDoubleOrNull() ?: 0.0, r22.toDoubleOrNull() ?: 0.0, r18.toDoubleOrNull() ?: 0.0, sil.toDoubleOrNull() ?: 0.0); tst(ctx, "Aaj ka bhav save ho gaya!"); hidden = true }
            catch (e: Exception) { tst(ctx, if (e is IllegalStateException) e.message ?: "" else "Bhav save nahi hua: " + Repo.friendly(e)) } finally { busy = false }
        }
    }
    jump?.let { q ->
        AlertDialog(onDismissRequest = { jump = null }, containerColor = C.Card, text = { Text(q) },
            confirmButton = { TextButton({ jump = null; save() }) { Text("Haan, sahi hai", color = C.Ink) } },
            dismissButton = { TextButton({ jump = null }) { Text("Nahi", color = C.Red) } })
    }
    AlertDialog(onDismissRequest = {}, containerColor = C.Card,
        title = { Text("☀️ Aaj ka bhav") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (r["updatedAt"] != null) "Aakhri baar ${Fmt.date(r["updatedAt"])} ko bhara tha: 24K ${Fmt.rs(anyNum(r["rate24k"]))}, Chaandi ${Fmt.rs(anyNum(r["rateSilver"]))}. Aaj ka bhav bharo."
                    else "Aaj ka bhav bharo. Ye bill, order aur purane sone me apne-aap lagega.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { FLabel("24K (10 g)"); FField(r24, { on24(it) }, "0", number = true) }
                    Column(Modifier.weight(1f)) { FLabel("Chaandi (1 kg)"); FField(sil, { sil = it }, "0", number = true) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { FLabel("22K"); FField(r22, { r22 = it; t22 = true }, "0", number = true) }
                    Column(Modifier.weight(1f)) { FLabel("18K"); FField(r18, { r18 = it; t18 = true }, "0", number = true) }
                }
            }
        },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            val a = r24.toDoubleOrNull() ?: 0.0; val s = sil.toDoubleOrNull() ?: 0.0
            if (a <= 0 || s <= 0) { tst(ctx, "24K aur Chaandi dono ka bhav bharein."); return@TextButton }
            val q = SmallTools.bigJump(a, s, r); if (q != null) jump = q else save()
        }) { Text(if (busy) "..." else "Aaj ka bhav Save", color = C.Green, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ prefs.edit().putString("bj_rate_skip_day", today).apply(); hidden = true }) { Text("Kal wala hi", color = C.Text2) } })
}

/** repairs.html Karigar Diary: kisko kitna diya, kitna wapas aaya, farak, zyada ghaat (lena) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarigarDiarySheet(orders: List<Doc>, onOpen: (Doc) -> Unit, onClose: () -> Unit) {
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val withJobs = remember(orders) { orders.mapNotNull { SmallTools.karigarOf(it) }.toSet() }
    val list = ms.docs.filter { it.str("id") in withJobs || ms.docs.size <= 6 }.ifEmpty { ms.docs }
    var kid by remember { mutableStateOf(list.firstOrNull()?.str("id") ?: "") }
    var filt by remember { mutableStateOf("Sab") }
    val all = SmallTools.jobs(orders, kid)
    val calcs = all.map { it to SmallTools.farak(it) }
    val pending = calcs.filter { !it.second.returned }.sumOf { it.second.diya }
    val diya = calcs.sumOf { it.second.diya }
    val wapas = calcs.filter { it.second.returned }.sumOf { it.second.wapas ?: 0.0 }
    val farak = calcs.filter { it.second.returned }.sumOf { it.second.farak ?: 0.0 }
    val ex = calcs.filter { it.second.returned && it.second.excess > 0.0005 }
    val shown = calcs.filter { (o, c) -> when (filt) { "Pending" -> !c.returned; "Wapas" -> c.returned; "Zyada ghaat" -> c.returned && c.excess > 0.0005; else -> true } }
        .sortedByDescending { (o, _) -> Fmt.parse((o["repairMeta"] as? Map<*, *>)?.get("issuedDate") ?: o["orderDate"]) }
    fun g(v: Double) = String.format(Locale.US, "%.3fg", v)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("📒 Karigar Diary (Repair)", color = C.Text, style = MaterialTheme.typography.titleMedium)
            FChips(list.map { it.str("name") }, list.firstOrNull { it.str("id") == kid }?.str("name") ?: "", scroll = true) { nm -> list.firstOrNull { it.str("name") == nm }?.let { kid = it.str("id") } }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Abhi paas" to g(pending), "Kul diya" to g(diya), "Wapas" to g(wapas), "Farak" to g(farak)).forEach { (k, v) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(C.Field).padding(6.dp)) {
                        Text(k, color = C.Text3, style = MaterialTheme.typography.labelSmall); Text(v, color = C.Text, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (ex.isNotEmpty()) Text("⚠️ Zyada ghaat (karigar se lena): ${g(ex.sumOf { it.second.excess })} · Fine ${g(ex.sumOf { it.second.excessFine })}", color = C.Red, style = MaterialTheme.typography.labelLarge)
            FChips(listOf("Sab", "Pending", "Wapas", "Zyada ghaat"), filt) { filt = it }
            if (shown.isEmpty()) Text("Is karigar ke paas koi entry nahi hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            shown.forEach { (o, c) ->
                val meta = o["repairMeta"] as? Map<*, *>
                val cn = custs.docs.firstOrNull { it.str("id") == o.str("customerId") }?.str("name") ?: o.str("customerName").ifBlank { "Unknown" }
                Row(Modifier.fillMaxWidth().press { onOpen(o) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${o.str("description")} [${if (meta?.get("metal") == "Silver") "Silver" else "Gold"}]", color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("$cn • ${Fmt.date(meta?.get("issuedDate") ?: o["orderDate"])}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Diya ${g(c.diya)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                        if (c.returned) {
                            Text("Wapas ${g(c.wapas ?: 0.0)}", color = C.Green, style = MaterialTheme.typography.bodySmall)
                            val f = c.farak ?: 0.0
                            Text("Farak ${g(f)}", color = if (f > 0.0005) C.Red else if (f < -0.0005) C.Blue else C.Green, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        } else Text("Pending", color = C.Amber, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
