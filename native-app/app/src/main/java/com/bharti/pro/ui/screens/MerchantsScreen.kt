package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import com.bharti.pro.ui.components.press
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Avatar
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.SectionTitle
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import java.util.Locale
import kotlin.math.abs

private fun g3(v: Double) = String.format(Locale.US, "%.3f", abs(v))

/** Vyapari (Merchant): website wahi balance rakhti hai - balance >0 = humein dena, <0 = lena */
@Composable
fun MerchantsScreen(nav: Nav) {
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var f by rememberSaveable { mutableStateOf("Baaki wale") }
    var newM by remember { mutableStateOf(false) }
    val list = remember(ms.docs, q, f) {
        val t = q.trim().lowercase()
        ms.docs.filter { it["isDeleted"] != true && it.str("status") != "deleted" }.filter { m ->
            val open = abs(m.num("balance")) >= 0.5 || abs(m.num("goldBalance")) >= 0.0005 || abs(m.num("silverBalance")) >= 0.0005
            (f == "Sab" || (f == "Baaki wale" && open) || (f == "Dena" && m.num("balance") > 0.5) || (f == "Lena" && m.num("balance") < -0.5)) &&
                (t.isEmpty() || m.str("name").lowercase().contains(t) || m.str("mobile").contains(t))
        }.sortedByDescending { abs(it.num("balance")) }
    }
    val dena = ms.docs.sumOf { it.num("balance").let { b -> if (b > 0) b else 0.0 } }
    val lena = ms.docs.sumOf { it.num("balance").let { b -> if (b < 0) -b else 0.0 } }
    val gold = ms.docs.sumOf { it.num("goldBalance") }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            if (newM) NewMerchantSheet(nav, onClose = { newM = false })
            TopBar("Merchant (Vyapari)", "${ms.docs.size} vyapari", onBack = nav::back) { if (!Repo.isSalesman) HeaderBtn(label = "+ Naya") { newM = true } }
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(Modifier.weight(1f), "KUL DENA", Fmt.rs(dena), C.Red)
                Stat(Modifier.weight(1f), "KUL LENA", Fmt.rs(lena), C.Green)
                Stat(Modifier.weight(1f), "SONA " + if (gold >= 0) "DENA" else "LENA", g3(gold) + " g", C.GoldDeep)
            }
            SearchBox(q, { q = it }, "Vyapari ka naam ya mobile", Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            FilterChips(listOf("Baaki wale", "Dena", "Lena", "Sab"), f, { f = it })
            Spacer(Modifier.height(6.dp))
            if (!ms.loading && (ms.fromCache || ms.error != null)) OfflineBanner(ms.fromCache, ms.error)
            if (ms.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.LocalShipping, "Koi vyapari nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { m ->
                    Glass(Modifier.fillMaxWidth().animateItem(), padding = PaddingValues(10.dp), onClick = { nav.go("merchant/${m.str("_docId")}") }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(m.str("name"))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(m.str("mobile").ifBlank { "—" }, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            BalCol(m)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalCol(m: Doc) {
    val c = m.num("balance"); val g = m.num("goldBalance"); val s = m.num("silverBalance")
    Column(horizontalAlignment = Alignment.End) {
        if (abs(c) >= 0.5) Text(Fmt.rs(abs(c)) + if (c > 0) " Dena" else " Lena", color = if (c > 0) C.Red else C.Green, style = MaterialTheme.typography.titleSmall)
        if (abs(g) >= 0.0005) Text("Sona ${g3(g)} g " + if (g > 0) "Dena" else "Lena", color = C.GoldDeep, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        if (abs(s) >= 0.0005) Text("Chandi ${g3(s)} g " + if (s > 0) "Dena" else "Lena", color = C.Silver, style = MaterialTheme.typography.bodySmall)
        if (abs(c) < 0.5 && abs(g) < 0.0005 && abs(s) < 0.0005) Pill("Hisab Zero", C.Green)
    }
}

@Composable
fun MerchantDetailScreen(nav: Nav, docId: String) {
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val pays by remember { Repo.live("merchant_payments") }.collectAsStateWithLifecycle()
    val purch by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val m = ms.docs.firstOrNull { it.str("_docId") == docId }
    var money by remember { mutableStateOf<Boolean?>(null) }
    var settle by remember { mutableStateOf(false) }
    if (m != null && settle) SettleSheet(m) { settle = false }
    var tool by remember { mutableStateOf<String?>(null) }
    val ordersL by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val scopeK = androidx.compose.runtime.rememberCoroutineScope()
    val ctxK = androidx.compose.ui.platform.LocalContext.current
    if (m != null) when (tool) {
        "old" -> OldEntrySheet(m) { tool = null }
        "mm" -> MismatchSheet(m) { tool = null }
        "edit" -> EditMerchantSheet(m) { tool = null }
        "clear" -> {
            val block = com.bharti.pro.data.KhataWriter.clearBlock(m, ordersL.docs)
            val cb = m.num("balance"); val gb = m.num("goldBalance"); val sb = m.num("silverBalance")
            val zero = Math.abs(cb) < 0.5 && Math.abs(gb) < 0.0005 && Math.abs(sb) < 0.0005
            androidx.compose.material3.AlertDialog(onDismissRequest = { tool = null },
                confirmButton = { if (block == null) androidx.compose.material3.TextButton({
                    tool = null
                    scopeK.launch {
                        try { com.bharti.pro.data.KhataWriter.clear(m); android.widget.Toast.makeText(ctxK, "✅ ${m.str("name")} ka hisab fresh Zero ho gaya!", android.widget.Toast.LENGTH_LONG).show() }
                        catch (e: Exception) { android.widget.Toast.makeText(ctxK, "Hisab clear nahi hua: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() }
                    }
                }) { Text("Haan, Zero karo", color = C.Red) } },
                dismissButton = { androidx.compose.material3.TextButton({ tool = null }) { Text(if (block == null) "Nahi" else "Theek hai", color = C.Text2) } },
                title = { Text("🧹 Hisab Clear / Neel (Zero)") },
                text = { Text(block ?: ("Party: ${m.str("name")}\n\n" + if (zero) "Hisab pehle se hi Zero (0) hai. Kya aap is history ko band karke ek naya (fresh) page shuru karna chahte hain?"
                    else "Abhi ka baaki hisab:\n" + listOfNotNull(if (Math.abs(cb) >= 0.5) "• Cash: ${Fmt.rs(Math.abs(cb))} (${if (cb > 0) "Dena" else "Lena"})" else null,
                        if (Math.abs(gb) >= 0.0005) "• Sona: ${g3(Math.abs(gb))} g (${if (gb > 0) "Dena" else "Lena"})" else null,
                        if (Math.abs(sb) >= 0.0005) "• Chaandi: ${g3(Math.abs(sb))} g (${if (sb > 0) "Dena" else "Lena"})" else null).joinToString("\n") +
                        "\n\nKya aap is hisab ko poora CLEAR (ZERO) karke naye sire se shuru karna chahte hain?")) },
                containerColor = C.Card)
        }
    }
    if (m != null) money?.let { d -> MoneySheet(d, nav, preCust = m, forVyapari = true) { money = null } }
    var khPrint by remember { mutableStateOf(false) }
    if (m != null && khPrint) MerchantKhataPrintSheet(m.str("id"), m.str("name")) { khPrint = false }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(m?.str("name") ?: "Vyapari", m?.str("mobile")?.ifBlank { null }, onBack = nav::back) {
                if (m != null && !Repo.isSalesman) HeaderBtn(label = "🖨") { khPrint = true }
                if (m != null) HeaderBtn(label = "Poora khaata") { nav.go("merchantkhata/" + m.str("id").ifEmpty { m.str("_docId") }) }
            }
            if (m == null) { if (ms.loading) ShimmerList() else Empty(Icons.Rounded.LocalShipping, "Vyapari nahi mila"); return@Column }
            val id = m.str("id")
            data class Row2(val at: String, val title: String, val sub: String, val amt: Double, val inn: Boolean)
            val rows = remember(pays.docs, purch.docs, id) {
                (pays.docs.filter { it.str("merchantId") == id }.map {
                    Row2(it.str("date"), if (it.str("paymentType") == "IN") "Paisa mila" else "Paisa diya", listOf(it.str("mode"), it.str("note")).filter { s -> s.isNotBlank() }.joinToString(" • ") +
                        if (it.num("gold") != 0.0) " • ${if (it.str("metal") == "Silver") "Chaandi" else "Sona"} ${g3(it.num("gold"))} g" else "", it.num("cash").let { c -> if (c != 0.0) c else it.num("amount") }, it.str("paymentType") == "IN")
                } + purch.docs.filter { it.str("merchantId") == id }.map {
                    Row2(it.str("date"), "Purchase #${it.str("purchaseNo").ifBlank { it.str("id").takeLast(4) }}", listOf(it.str("metal"), it.str("paymentMode")).filter { s -> s.isNotBlank() }.joinToString(" • "), it.num("totalAmount"), false)
                }).sortedByDescending { Fmt.parse(it.at)?.toString() ?: "" }.take(80)
            }
            // v142: isi page par Card / Khata; jo chuna wahi agli baar (sab vyapari, Poora khaata bhi)
            var look by remember { mutableStateOf(GirviLook.get(ctxK, "bj_vyapari_look")) }
            var showOld by rememberSaveable { mutableStateOf(false) }
            val bahi = if (look == "Khata") rememberBahi(m) else null
            LazyColumn(contentPadding = PaddingValues(12.dp), modifier = Modifier.navigationBarsPadding()) {
                gapItem { Glass(Modifier.fillMaxWidth(), highlight = true) { Row(verticalAlignment = Alignment.CenterVertically) { Text("Abhi ka hisaab", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f)); BalCol(m) } } }
                gapItem {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActBtn(Modifier.weight(1f), Icons.Rounded.LocalShipping, "Paisa Diya", C.Red) { money = false }
                        ActBtn(Modifier.weight(1f), Icons.Rounded.LocalShipping, "Paisa Mila", C.Green) { money = true }
                    }
                }
                if (!Repo.isSalesman) gapItem {
                    ActBtn(Modifier.fillMaxWidth(), Icons.Rounded.LocalShipping, "Sona / Chaandi hisaab (aaya / gaya)", C.GoldDeep) { settle = true }
                }
                if (!Repo.isSalesman) gapItem {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("edit" to "✏️ Badlo", "old" to "📜 Purani", "mm" to "⚖️ Mismatch", "clear" to "🧹 Clear").forEach { (k, l) ->
                            Text(l, color = if (k == "clear") C.Red else C.Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(C.Field).press { tool = k }.padding(vertical = 10.dp, horizontal = 6.dp))
                        }
                    }
                }
                if (!Repo.isSalesman) gapItem { MerchantDeleteLink(m, ordersL.docs) { nav.back() } }
                gapItem { com.bharti.pro.ui.components.Seg(listOf("Card", "Khata"), look, { look = it; GirviLook.set(ctxK, it, "bj_vyapari_look") }) }
                if (bahi != null) {
                    val k = bahi.k
                    if (k == null) item { Text("Khaata ban raha hai…", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
                    else {
                        if (k.oldCount > 0) gapItem { OffGirviBtn(k.oldCount, showOld, what = "purana hisaab") { showOld = !showOld } }
                        merchantBahi(k, m.str("name"), m.str("mobile").takeIf { it != "0" } ?: "", showOld, bahi.foot, bahi.onOpen)
                    }
                    return@LazyColumn
                }
                gapItem { SectionTitle("Len-den (${rows.size})", Modifier.padding(top = 2.dp)) }
                item {
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        if (rows.isEmpty()) Text("Koi len-den nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                        rows.forEachIndexed { i, r ->
                            if (i > 0) Divider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.title, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(Fmt.date(r.at) + if (r.sub.isNotBlank()) " • ${r.sub}" else "", color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(Fmt.rs(r.amt), color = if (r.inn) C.Green else C.Red, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
