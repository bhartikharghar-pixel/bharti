package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.MerchantStatement
import com.bharti.pro.data.MerchantStatement.Tx
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val DENA = Color(0xFFB91C1C); private val LENA = Color(0xFF047857); private val SAAF = Color(0xFF94A3B8)
private fun col(d: String) = when (d) { "Dena" -> DENA; "Lena" -> LENA; else -> SAAF }
private fun ds(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.ENGLISH))

/** Vyapari ka Poora khaata (merchants.html generateReport + khRender): baaki, Jama / Nama, har entry ke baad ka baaki */
@Composable
fun MerchantKhataScreen(nav: Nav, id: String) {
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val pur by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val pay by remember { Repo.live("merchant_payments") }.collectAsStateWithLifecycle()
    val ord by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var showAll by remember { mutableStateOf(false) }
    var khPrint by remember { mutableStateOf(false) }
    var delT by remember { mutableStateOf<Tx?>(null) }
    var look by remember { mutableStateOf("") }
    val ctxK = androidx.compose.ui.platform.LocalContext.current
    val m = ms.docs.firstOrNull { it.str("id") == id || it.str("_docId") == id }
    val loading = listOf(ms, pur, pay, ord, inv).any { it.loading }
    val rep by produceState<MerchantStatement.Report?>(null, m, pur.docs, pay.docs, ord.docs, inv.docs, loading) {
        value = if (m == null || loading) null else withContext(Dispatchers.Default) { MerchantStatement.build(m, pur.docs, pay.docs, ord.docs, inv.docs) }
    }
    delT?.let { t -> if (m != null) KhataDeleteDialog(m.str("id").ifEmpty { m.str("_docId") }, t) { delT = null } }
    if (m != null && khPrint) MerchantKhataPrintSheet(m.str("id"), m.str("name")) { khPrint = false }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(m?.str("name") ?: "Vyapari", "Poora khaata" + (m?.str("mobile")?.takeIf { it.isNotBlank() && it != "0" }?.let { " • $it" } ?: ""), onBack = nav::back) {
                if (m != null && !Repo.isSalesman) HeaderBtn(label = "🖨") { khPrint = true }
            }
            val r = rep
            if (r == null) { ShimmerList(); return@Column }
            val v = MerchantStatement.view(r, showAll)
            val showG = r.category != "Silver"; val showS = r.category != "Gold"
            val last = v.rows.lastOrNull()
            val fC = last?.runCash ?: v.openC; val fG = last?.runGold ?: v.openG; val fS = last?.runSilver ?: v.openS
            var jC = 0.0; var nC = 0.0; var jG = 0.0; var nG = 0.0; var jS = 0.0; var nS = 0.0
            v.rows.forEach { t -> if (t.isClear) return@forEach; if (t.cash > 0) jC += t.cash else nC -= t.cash; if (t.gold > 0) jG += t.gold else nG -= t.gold; if (t.silver > 0) jS += t.silver else nS -= t.silver }
            fun tot(c: Double, g: Double, s: Double) = listOf(if (c >= 0.5) "₹" + MerchantStatement.inr(c) else "", if (showG && g >= 0.0005) MerchantStatement.w3(g) + " g Sona" else "", if (showS && s >= 0.0005) MerchantStatement.w3(s) + " g Chandi" else "").filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "—" }
            fun balTxt(c: Double, g: Double, s: Double) = listOf(MerchantStatement.fmt(c, true).let { "${it.first} ${it.second}" }, if (showG) MerchantStatement.fmt(g, false).let { "Sona ${it.first} ${it.second}" } else "",
                if (showS) MerchantStatement.fmt(s, false).let { "Chandi ${it.first} ${it.second}" } else "").filter { it.isNotEmpty() }.joinToString(" · ")
            // v139: do layout, Card ya bahi jaisa Khata
            val lk = look.ifEmpty { GirviLook.get(ctxK, "bj_vyapari_look") }
            com.bharti.pro.ui.components.Seg(listOf("Card", "Khata"), lk, { look = it; GirviLook.set(ctxK, it, "bj_vyapari_look") }, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
            if (lk == "Khata") {
                val k = remember(r) { com.bharti.pro.data.MerchantKhata.build(r) }
                if (k.oldCount > 0) OffGirviBtn(k.oldCount, showAll, Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp), "purana hisaab") { showAll = !showAll }
                val chalu = remember(k) { (k.now.jama + k.now.nama).map { it.t }.toSet() }
                val pend = listOf(if (r.pendingGold > 0) MerchantStatement.w3(r.pendingGold) + " g sona" else "", if (r.pendingSilver > 0) MerchantStatement.w3(r.pendingSilver) + " g chandi" else "").filter { it.isNotEmpty() }
                MerchantBahiView(k, m?.str("name") ?: "", m?.str("mobile")?.takeIf { it != "0" } ?: "", showAll, if (pend.isEmpty()) "" else "Karigar ke paas chalu order ka maal: " + pend.joinToString(" + "),
                    { t -> balTxt(t.runCash, t.runGold, t.runSilver) },
                    { t -> !Repo.isSalesman && (t.payId != null || t.oldId != null) && t in chalu }) { t ->
                    val why = com.bharti.pro.data.KhataDelete.blockedWhy(t)
                    if (why != null) android.widget.Toast.makeText(ctxK, why, android.widget.Toast.LENGTH_LONG).show() else delT = t
                }
                return@Column
            }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BalTile(Modifier.weight(1f), "Paisa", fC, true, Color(0xFF1D4ED8))
                        if (showG) BalTile(Modifier.weight(1f), "Sona", fG, false, Color(0xFFB45309))
                        if (showS) BalTile(Modifier.weight(1f), "Chandi", fS, false, Color(0xFF475569))
                    }
                }
                if (r.hasClear) item {
                    Text(if (showAll) "🙈 Purana Hisaab Chhupao" else "🕘 Purana Hisaab Dekho", color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.Field).press { showAll = !showAll }.padding(10.dp))
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFFECFDF5)).padding(8.dp)) {
                            Text("⬇ JAMA (Aaya)", color = LENA, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(tot(jC, jG, jS), color = C.Text2, style = MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFFFEF2F2)).padding(8.dp)) {
                            Text("⬆ NAMA (Gaya)", color = DENA, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(tot(nC, nG, nS), color = C.Text2, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (v.rows.isNotEmpty() && v.rows.none { it.isClear }) {
                        fun cw(x: Double) = if (Math.abs(x) < 0.5) "₹0 Saaf" else "₹${MerchantStatement.inr(Math.abs(x))} ${if (x > 0) "Dena" else "Lena"}"
                        fun mw(x: Double) = if (Math.abs(x) < 0.0005) "0 Saaf" else "${MerchantStatement.w3(Math.abs(x))} g ${if (x > 0) "Dena" else "Lena"}"
                        val lines = arrayListOf("Paisa: Opening ${cw(v.openC)} + Jama ₹${MerchantStatement.inr(jC)} − Nama ₹${MerchantStatement.inr(nC)} = ${cw(fC)}")
                        if (showG) lines.add("Sona: Opening ${mw(v.openG)} + Jama ${MerchantStatement.w3(jG)} g − Nama ${MerchantStatement.w3(nG)} g = ${mw(fG)}")
                        if (showS) lines.add("Chandi: Opening ${mw(v.openS)} + Jama ${MerchantStatement.w3(jS)} g − Nama ${MerchantStatement.w3(nS)} g = ${mw(fS)}")
                        Text(lines.joinToString("\n"), color = C.Text2, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                if (v.rows.isEmpty()) item {
                    Text(if (r.hasClear && !showAll) "Hisaab saaf (clear) ho chuka hai. Pehle ki entries dekhne ke liye upar \"🕘 Purana Hisaab Dekho\" dabao." else "Abhi koi entry nahi.",
                        color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                }
                val lastClrIdx = v.rows.indexOfLast { it.isClear }
                items(v.rows.asReversed()) { t ->
                    if (t.isClear) Sep("— ${ds(t.date)} ko hisaab saaf (Neel) — upar naya, neeche purana —")
                    else {
                        // saaf ho chuke hisaab ki entry delete nahi (khLockedSet)
                        val canDel = !Repo.isSalesman && (t.payId != null || t.oldId != null) && v.rows.indexOf(t) > lastClrIdx
                        Entry(t, showG, showS, balTxt(t.runCash, t.runGold, t.runSilver), if (canDel) ({
                            val why = com.bharti.pro.data.KhataDelete.blockedWhy(t)
                            if (why != null) android.widget.Toast.makeText(ctxK, why, android.widget.Toast.LENGTH_LONG).show() else delT = t
                        }) else null)
                    }
                }
                if (v.rows.isNotEmpty()) item { Sep("${if (v.fresh) "Opening (saaf hone ke baad)" else "Opening"}: ${balTxt(v.openC, v.openG, v.openS)}") }
                if (r.pendingGold > 0 || r.pendingSilver > 0) item {
                    Text("Karigar ke paas chalu order ka maal: " + listOf(if (r.pendingGold > 0) MerchantStatement.w3(r.pendingGold) + " g sona" else "", if (r.pendingSilver > 0) MerchantStatement.w3(r.pendingSilver) + " g chandi" else "").filter { it.isNotEmpty() }.joinToString(" + "),
                        color = C.Text3, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun BalTile(m: Modifier, label: String, v: Double, cash: Boolean, c: Color) {
    val (n, d) = MerchantStatement.fmt(v, cash)
    Glass(m) {
        Text(label, color = c, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text(n, color = col(d), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(d, color = col(d), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Sep(t: String) = Text(t, color = C.Text3, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(C.Field).padding(8.dp))

@Composable
private fun Chip(t: String, jama: Boolean?) {
    val (fg, bg) = when (jama) { true -> LENA to Color(0xFFECFDF5); false -> DENA to Color(0xFFFEF2F2); null -> Color(0xFF475569) to Color(0xFFF1F5F9) }
    Text(t, color = fg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(end = 4.dp, top = 3.dp).clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp))
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Entry(t: Tx, showG: Boolean, showS: Boolean, bal: String, onDel: (() -> Unit)? = null) {
    val anyJ = t.gold > 0 || t.silver > 0 || t.cash > 0; val anyN = t.gold < 0 || t.silver < 0 || t.cash < 0
    val edge = if (t.isRateCut || (anyJ && anyN)) Color(0xFF7C3AED) else if (anyJ) LENA else if (anyN) DENA else SAAF
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(if (t.isRateCut) "Bhav Kata" else t.desc, color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(if (t.isRateCut) "Bhav Kata" else t.type, color = edge, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            Text(ds(t.date), color = C.Text3, style = MaterialTheme.typography.labelSmall)
        }
        androidx.compose.foundation.layout.FlowRow {
            if (t.isRateCut) {
                val isS = t.rcSilver || (Math.abs(t.silver) > 0.0005 && Math.abs(t.gold) < 0.0005)
                val mv = if (isS) t.silver else t.gold; val mN = if (isS) "Chandi" else "Sona"
                val toCash = mv < 0 || (mv == 0.0 && t.cash > 0)
                val amtTxt = "₹" + MerchantStatement.inr(Math.abs(t.cash)); val wtTxt = "${MerchantStatement.w3(Math.abs(mv))} g $mN"
                val rate = if (t.rcRate > 0) " @ ₹" + MerchantStatement.inr(t.rcRate) + (if (t.rcBasis.isNotEmpty()) " (${t.rcBasis})" else "") else ""
                Chip("$wtTxt$rate = $amtTxt", null)
                Chip("JAMA ${if (toCash) amtTxt else wtTxt}", true); Chip("NAMA ${if (toCash) wtTxt else amtTxt}", false)
            } else {
                if (showG && Math.abs(t.gold) >= 0.0005) Chip("${if (t.gold > 0) "Jama" else "Nama"} ${MerchantStatement.w3(Math.abs(t.gold))} g Sona", t.gold > 0)
                if (showS && Math.abs(t.silver) >= 0.0005) Chip("${if (t.silver > 0) "Jama" else "Nama"} ${MerchantStatement.w3(Math.abs(t.silver))} g Chandi", t.silver > 0)
                if (Math.abs(t.cash) >= 0.5) Chip("${if (t.cash > 0) "Jama" else "Nama"} ₹${MerchantStatement.inr(Math.abs(t.cash))}", t.cash > 0)
            }
            if (t.pendingGross > 0) Chip("${MerchantStatement.w3(t.pendingGross)} g purity baaki", false)
            t.fx.filter { it.wt > 0 }.forEach { f -> Chip("(${MerchantStatement.w3(f.wt)} g ${if (f.metal == "Silver") "Chandi" else "Sona"} ${if (f.side == "J") "liya" else "diya"}, bhav ₹${MerchantStatement.inr(f.rate)})", null) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text("Iske baad: $bal", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            if (onDel != null) Text("🗑", style = MaterialTheme.typography.titleSmall, modifier = Modifier.press { onDel() }.padding(horizontal = 6.dp))
        }
    }
}
