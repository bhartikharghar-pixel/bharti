package com.bharti.pro.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.KhataDelete
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.data.MerchantKhata
import com.bharti.pro.data.MerchantStatement
import com.bharti.pro.data.MerchantStatement.Tx
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun dt(ms: Long) = Fmt.date(java.time.Instant.ofEpochMilli(ms).toString())
private fun rs(v: Double) = "₹" + MerchantStatement.inr(v)
private fun wt(v: Double) = MerchantStatement.w3(v) + " g"

/** v139: vyapari ka Jama | Nama khata, bahi jaisa (purani upar). Entry dabao = poori detail; [canDel] wali wahin se delete (PIN) */
@Composable
fun MerchantBahiView(o: MerchantKhata.Out, name: String, mobile: String, showOld: Boolean, foot: String, balTxt: (Tx) -> String, canDel: (Tx) -> Boolean, onDel: (Tx) -> Unit) {
    var open by remember { mutableStateOf<Tx?>(null) }
    open?.let { t -> BahiEntryDialog(t, balTxt(t), if (canDel(t)) ({ onDel(t) }) else null) { open = null } }
    LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp), modifier = Modifier.navigationBarsPadding()) {
        merchantBahi(o, name, mobile, showOld, foot) { open = it }
    }
}

/** Ek entry ki poori detail; [onDel] diya ho to "Hatao" */
@Composable
private fun BahiEntryDialog(t: Tx, bal: String, onDel: (() -> Unit)?, onClose: () -> Unit) {
        AlertDialog(onDismissRequest = onClose,
            title = { Text(if (t.isRateCut) "Bhav Kata" else t.type, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BahiSmall(dt(t.date))
                    listOf(t.gold to "Sona", t.silver to "Chandi").forEach { (v, n) -> if (Math.abs(v) >= 0.0005) BahiBold("${if (v > 0) "Jama" else "Nama"}: $n ${wt(Math.abs(v))}", if (v > 0) C.Jama else C.Naame) }
                    if (Math.abs(t.cash) >= 0.5) BahiBold("${if (t.cash > 0) "Jama" else "Nama"}: ${rs(Math.abs(t.cash))}", if (t.cash > 0) C.Jama else C.Naame)
                    Text(t.desc, color = C.Text, style = MaterialTheme.typography.bodyMedium)
                    BahiSmall("Iske baad: $bal")
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text("Theek hai") } },
            dismissButton = if (onDel != null) ({ TextButton(onClick = { onClose(); onDel() }) { Text("🗑 Hatao", color = C.Red) } }) else null)
}

/** Vyapari page ki list ka ek hissa, niche 8dp jagah (Khata ki line aapas me chipki rahe, isliye list me spacing nahi) */
internal fun LazyListScope.gapItem(content: @Composable () -> Unit) = item { Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) { content() } }

/** v142: vyapari page (Card / Khata switch) ke liye taiyar khata; dialog bhi yahin */
class BahiState(val k: MerchantKhata.Out?, val foot: String, val onOpen: (Tx) -> Unit)

@Composable
fun rememberBahi(m: Doc): BahiState {
    val pur by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val pay by remember { Repo.live("merchant_payments") }.collectAsStateWithLifecycle()
    val ord by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val loading = listOf(pur, pay, ord, inv).any { it.loading }
    var open by remember { mutableStateOf<Tx?>(null) }
    var delT by remember { mutableStateOf<Tx?>(null) }
    val ctx = LocalContext.current
    val rep by produceState<Pair<MerchantStatement.Report, MerchantKhata.Out>?>(null, m, pur.docs, pay.docs, ord.docs, inv.docs, loading) {
        value = if (loading) null else withContext(Dispatchers.Default) { MerchantStatement.build(m, pur.docs, pay.docs, ord.docs, inv.docs).let { it to MerchantKhata.build(it) } }
    }
    val r = rep?.first; val k = rep?.second
    delT?.let { t -> KhataDeleteDialog(m.str("id").ifEmpty { m.str("_docId") }, t) { delT = null } }
    if (k != null) open?.let { t ->
        val bal = listOf(MerchantStatement.fmt(t.runCash, true).let { "${it.first} ${it.second}" }, if (k.showG) MerchantStatement.fmt(t.runGold, false).let { "Sona ${it.first} ${it.second}" } else "",
            if (k.showS) MerchantStatement.fmt(t.runSilver, false).let { "Chandi ${it.first} ${it.second}" } else "").filter { it.isNotEmpty() }.joinToString(" · ")
        // saaf ho chuke hisaab ki entry delete nahi
        val can = !Repo.isSalesman && (t.payId != null || t.oldId != null) && (k.now.jama + k.now.nama).any { it.t === t }
        BahiEntryDialog(t, bal, if (can) ({
            val why = KhataDelete.blockedWhy(t)
            if (why != null) Toast.makeText(ctx, why, Toast.LENGTH_LONG).show() else delT = t
        }) else null) { open = null }
    }
    val pend = if (r == null) emptyList() else listOf(if (r.pendingGold > 0) wt(r.pendingGold) + " sona" else "", if (r.pendingSilver > 0) wt(r.pendingSilver) + " chandi" else "").filter { it.isNotEmpty() }
    return BahiState(k, if (pend.isEmpty()) "" else "Karigar ke paas chalu order ka maal: " + pend.joinToString(" + ")) { open = it }
}

/** Khata ki saari line, kisi bhi LazyColumn me (bina spacing wali) */
fun LazyListScope.merchantBahi(o: MerchantKhata.Out, name: String, mobile: String, showOld: Boolean, foot: String, onOpen: (Tx) -> Unit) {
        item {
            Column(Modifier.fillMaxWidth().background(C.Card).border(1.dp, BahiNavy).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name + if (mobile.isNotBlank()) " ($mobile)" else "", color = BahiNavy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                BahiSmall("Hisab Date: ${Fmt.date(java.time.LocalDate.now())}")
                Text("व्यापारी जमा-नामा खाता", color = BahiNavy, style = MaterialTheme.typography.labelLarge)
            }
            BahiRow(jw = 1f, jama = { BahiHead("JAMA", "Aaya") }, nama = { BahiHead("NAMA", "Gaya") })
            Box(Modifier.fillMaxWidth().height(1.5.dp).background(BahiLal))
        }
        if (showOld) o.old.forEach { p ->
            part(p, o, true, onOpen)
            item { Sep("${dt(p.clear ?: 0L)} ko hisaab saaf (Neel)") }
        }
        val op = o.open
        if (Math.abs(op.cash) >= 0.5 || Math.abs(op.gold) >= 0.0005 || Math.abs(op.silver) >= 0.0005) item {
            // Dena = Jama taraf, Lena = Nama taraf
            BahiRow(jw = 1f, jama = { Side("Opening baaki", op.gold, op.silver, op.cash, true) }, nama = { Side("Opening baaki", -op.gold, -op.silver, -op.cash, false) })
        }
        if (o.now.lines == 0) item {
            Text("Abhi koi chalu entry nahi." + if (o.old.isNotEmpty() && !showOld) " Purani dekhne ke liye upar \"Show purana hisaab\" dabao." else "", color = C.Text2, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(C.Card).border(0.5.dp, BahiNavy).padding(14.dp))
        }
        part(o.now, o, false, onOpen)
        item {
            Box(Modifier.fillMaxWidth().height(1.5.dp).background(BahiLal))
            BahiRow(jw = 1f, jama = { Tot("Kul Jama", o.jama, o, C.Jama) }, nama = { Tot("Kul Nama", o.nama, o, C.Naame) })
            Column(Modifier.fillMaxWidth().padding(top = 10.dp).background(C.Card).border(1.5.dp, BahiLal).padding(3.dp).border(1.dp, BahiNavy).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("KUL BAAKI", color = BahiNavy, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Baaki("Paisa", o.baaki.cash, true)
                if (o.showG) Baaki("Sona (fine)", o.baaki.gold, false)
                if (o.showS) Baaki("Chandi (fine)", o.baaki.silver, false)
            }
            if (foot.isNotEmpty()) Text(foot, color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
        }
}

private fun LazyListScope.part(p: MerchantKhata.Part, o: MerchantKhata.Out, kata: Boolean, onOpen: (Tx) -> Unit) {
    items(p.lines) { i ->
        BahiRow(jw = 1f, jama = { Cell(p.jama.getOrNull(i), true, kata, onOpen) }, nama = { Cell(p.nama.getOrNull(i), false, kata, onOpen) })
    }
}

@Composable
private fun Cell(e: MerchantKhata.Ent?, jama: Boolean, kata: Boolean, onOpen: (Tx) -> Unit) {
    if (e == null) return
    val body: @Composable () -> Unit = {
        Side(dt(e.t.date), e.gold, e.silver, e.cash, jama)
        if (!jama && e.t.pendingGross > 0) BahiBold("${wt(e.t.pendingGross)} purity baaki", C.Amber)
        BahiSmall(e.small, lines = 4)
    }
    Column(Modifier.fillMaxWidth().press { onOpen(e.t) }) { if (kata) BahiKata(body) else body() }
}

/** Date + wajan + rakam; sirf + wale */
@Composable
private fun Side(top: String, g: Double, s: Double, c: Double, jama: Boolean) {
    val col = if (jama) C.Jama else C.Naame
    if (g < 0.0005 && s < 0.0005 && c < 0.5 && top.startsWith("Opening")) return
    BahiSmall(top)
    if (g >= 0.0005) BahiBold("Sona ${wt(g)}", col)
    if (s >= 0.0005) BahiBold("Chandi ${wt(s)}", col)
    if (c >= 0.5) BahiBold(rs(c), col)
}

@Composable
private fun Tot(t: String, s: MerchantKhata.Sum, o: MerchantKhata.Out, col: androidx.compose.ui.graphics.Color) {
    BahiBold(t); BahiBold(rs(s.cash), col)
    if (o.showG) BahiBold("Sona ${wt(s.gold)}", col)
    if (o.showS) BahiBold("Chandi ${wt(s.silver)}", col)
}

@Composable
private fun Baaki(k: String, v: Double, cash: Boolean) {
    val (n, d) = MerchantStatement.fmt(v, cash)
    BahiLine(k, "$n $d", when (d) { "Dena" -> C.Naame; "Lena" -> C.Jama; else -> C.Text3 }, true)
}

@Composable
private fun Sep(t: String) = Row(Modifier.fillMaxWidth().background(C.GoldSoft).border(0.5.dp, BahiNavy).padding(6.dp), horizontalArrangement = Arrangement.Center) {
    Text("— $t —", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge)
}
