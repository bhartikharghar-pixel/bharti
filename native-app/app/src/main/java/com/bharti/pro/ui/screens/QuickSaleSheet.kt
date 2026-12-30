package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.QuickSaleWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.jsFixed
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun n2(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** Quick Sale (quick.html): stock se ya haath se, bhav × wazan + making + GST, ya seedhi rakam (making ulta), purana maal (URD), Cash/UPI */
@Suppress("UNCHECKED_CAST")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSaleSheet(day: String, nav: Nav, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()

    var src by remember { mutableStateOf("Stock se") } // v188: kholte hi Stock se (malik)
    var iq by remember { mutableStateOf("") }
    var item by remember { mutableStateOf<Doc?>(null) }
    var sellWt by remember { mutableStateOf("") }
    var metal by remember { mutableStateOf("Gold") }
    var purity by remember { mutableStateOf("22K") }
    var wt by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var rateTouched by remember { mutableStateOf(false) }
    var mkPct by remember { mutableStateOf("10") }
    var gstOn by remember { mutableStateOf(false) }
    var gstPct by remember { mutableStateOf("3") }
    var amt by remember { mutableStateOf("") }
    var cust by remember { mutableStateOf<Doc?>(null) }
    var cq by remember { mutableStateOf("") }
    var ncMob by remember { mutableStateOf("") }
    var urdOn by remember { mutableStateOf(false) }
    var uMetal by remember { mutableStateOf("Gold") }
    var uWt by remember { mutableStateOf("") }
    var uAmt by remember { mutableStateOf("") }
    var uPur by remember { mutableStateOf("") }
    var uPurTouched by remember { mutableStateOf(false) }
    var uName by remember { mutableStateOf("") }
    var cash by remember { mutableStateOf("") }
    var upi by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<Pair<String, String>?>(null) }

    // context (getActiveQSContext)
    val it0 = item
    val ctxSilver = if (it0 != null) QuickSaleWriter.isSilver(it0.str("purity"), rates) || it0.str("barcode").uppercase().startsWith("SIL") else metal == "Silver"
    val ctxMetal = if (ctxSilver) "Silver" else "Gold"
    val ctxPurity = if (it0 != null) it0.str("purity").ifEmpty { if (ctxSilver) "Silver" else "22K" } else purity
    val w = if (it0 != null) sellWt.toDoubleOrNull() ?: 0.0 else wt.toDoubleOrNull() ?: 0.0
    val autoRate = QuickSaleWriter.rate(ctxMetal, ctxPurity, rates)
    val r = if (rateTouched) rate.toDoubleOrNull() ?: 0.0 else autoRate
    val gp = if (gstOn) gstPct.toDoubleOrNull() ?: 0.0 else 0.0
    val metalValue = w * r
    // URD
    val uw = uWt.toDoubleOrNull() ?: 0.0; val ua = uAmt.toDoubleOrNull() ?: 0.0
    val pureR = if (uMetal == "Silver") QuickSaleWriter.pureSilver(rates) else QuickSaleWriter.pure24(rates)
    val uAuto = if (uw > 0 && pureR > 0) jsFixed((ua / pureR) / uw * 100, 2) else 0.0
    val up = if (uPurTouched) uPur.toDoubleOrNull() ?: 0.0 else uAuto
    val urdAmt = if (urdOn) Math.max(0.0, ua) else 0.0
    val fw = QuickSaleWriter.forward(metalValue, mkPct.toDoubleOrNull() ?: 0.0, gp, urdAmt)
    val suggest = if (w > 0 && r > 0) fw.net else 0.0
    val typed = amt.trim().isNotEmpty()
    val net = if (typed) Math.max(0.0, amt.toDoubleOrNull() ?: 0.0) else suggest
    val (mkA, mkP) = if (typed) QuickSaleWriter.reverse(net, metalValue, gstOn, gp, urdAmt) else fw.mk to (mkPct.toDoubleOrNull() ?: 0.0)

    done?.let { (sid, inv0) ->
        AlertDialog(onDismissRequest = { done = null; onClose() },
            confirmButton = { TextButton({ done = null; onClose(); nav.go("billprint/$sid") }) { Text("Bill print", color = C.Ink) } },
            dismissButton = { TextButton({ done = null; onClose() }) { Text("Band karo", color = C.Text2) } },
            title = { Text("✓ Quick Sale #$inv0") }, text = { Text("Bill ban gaya aur paisa Quick Book me chadh gaya.") }, containerColor = C.Card)
    }

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Quick Sale • ${Fmt.date(day)}", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Seg(listOf("Stock se", "Haath se"), src, { src = it; item = null; rateTouched = false }) // v187: Stock se left, Haath se right (malik)
            Spacer(Modifier.height(8.dp))
            if (src == "Stock se") {
                val sel = item
                if (sel != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val selP = sel.str("product").trim().takeIf { it.isNotBlank() && sel.str("barcode").uppercase().startsWith("LOOSE") } // v188
                        Text(if (selP != null) "✓ $selP • ${sel.str("category")} • ${sel.str("purity")} • bacha ${n2(com.bharti.pro.data.Calc.itemWt(sel))} g" else "✓ ${sel.str("barcode")} • ${sel.str("category")} • ${sel.str("purity")}", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { item = null })
                    }
                    Spacer(Modifier.height(6.dp))
                    FField(sellWt, { sellWt = it }, "Kitna wazan bech rahe g", number = true)
                } else {
                    SearchBox(iq, { iq = it }, "Barcode / category")
                    val t = iq.trim().uppercase()
                    // v188: chaandi product se (Naya Bill jaisa): "payal" = har box me Payal kitna bacha; wazan khaali, khud likho
                    val pGroups = SilverSale.matches(iq, inv.docs, emptySet())
                    val pIds = pGroups.flatMap { g -> g.second.map { it.str("id") } }.toSet()
                    SilverSaleList(pGroups) { d -> item = d; sellWt = ""; iq = ""; rateTouched = false }
                    if (t.length >= 2) inv.docs.filter { it.str("id") !in pIds && it.str("status") == "stock" && (it.str("barcode").uppercase().contains(t) || it.str("category").uppercase().contains(t) || it.str("huid").uppercase().contains(t)) }.take(10).forEach { d ->
                        val aw = QuickDay.pf(d["netWt"].takeIf { com.bharti.pro.data.truthy(it) } ?: d["grossWt"].takeIf { com.bharti.pro.data.truthy(it) } ?: d["weight"])
                        Text("${d.str("barcode")} • ${d.str("category")} • ${d.str("purity")} • ${n2(aw)} g", color = C.Text, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().press { item = d; sellWt = n2(aw); iq = ""; rateTouched = false }.padding(vertical = 6.dp))
                    }
                }
            } else {
                FChips(listOf("Sona", "Chaandi"), if (metal == "Gold") "Sona" else "Chaandi") { metal = if (it == "Sona") "Gold" else "Silver"; purity = if (metal == "Gold") "22K" else "Silver"; mkPct = "10"; rateTouched = false }
                Spacer(Modifier.height(6.dp))
                val pl = if (metal == "Gold") listOf("22K", "24K", "18K", "20K") + ((rates["customPurities"] as? List<*>) ?: emptyList<Any>()).filter { com.bharti.pro.data.CatSetup.shown(it) }.mapNotNull { (it as? Map<*, *>)?.get("name")?.toString() }
                    else listOf("Silver", "Silver 92.5%") + ((rates["customSilverPurities"] as? List<*>) ?: emptyList<Any>()).filter { com.bharti.pro.data.CatSetup.shown(it) }.mapNotNull { (it as? Map<*, *>)?.get("name")?.toString() }
                FChips(pl.distinct(), purity, scroll = true) { purity = it; rateTouched = false }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(name, { name = it }, "Saaman (jaise Payal)", Modifier.weight(1.3f))
                    FField(wt, { wt = it }, "Wazan g", Modifier.weight(1f), number = true)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(if (rateTouched) rate else n2(autoRate), { rate = it; rateTouched = true }, "Bhav ₹/g", Modifier.weight(1f), number = true, prefix = "₹")
                FField(if (typed) n2(mkP) else mkPct, { if (!typed) mkPct = it }, "Making %", Modifier.weight(1f), number = true, enabled = !typed)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(gstOn, { gstOn = it }); Text("GST bill", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (gstOn) FField(gstPct, { gstPct = it }, "GST %", Modifier.width(90.dp), number = true)
            }
            Text("${String.format(java.util.Locale.US, "%.3f", w)} g × ₹${n2(r)} = ${Fmt.rs(Math.round(metalValue).toDouble())} • Making ${Fmt.rs(mkA)}" + (if (gstOn) " • GST" else "") +
                (if (urdOn && urdAmt > 0) " • Purana −${Fmt.rs(urdAmt)}" else ""), color = C.Text2, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FField(amt, { amt = it }, "Customer se kitna liya ₹", Modifier.weight(1f), number = true, prefix = "₹")
                if (!typed && suggest > 0) Text("Ye rakam lo\n${Fmt.rs(suggest)}", color = C.Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.GoldSoft).press { amt = n2(suggest) }.padding(horizontal = 10.dp, vertical = 6.dp))
            }
            if (typed) Text("Rakam aapki: making iske hisaab se ${Fmt.rs(mkA)} (${n2(mkP)}%)", color = C.Text3, style = MaterialTheme.typography.labelSmall)

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(urdOn, { urdOn = it; if (it) uMetal = ctxMetal }); Text("Purana sona/chaandi bhi liya (URD)", color = C.Text, style = MaterialTheme.typography.bodyMedium)
            }
            if (urdOn) {
                FChips(listOf("Gold", "Silver"), uMetal) { uMetal = it; uPurTouched = false }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(uWt, { uWt = it; uPurTouched = false }, "Wazan g", Modifier.weight(1f), number = true)
                    FField(uAmt, { uAmt = it; uPurTouched = false }, "Kitne ka liya ₹", Modifier.weight(1f), number = true, prefix = "₹")
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(if (uPurTouched) uPur else n2(uAuto), { uPur = it; uPurTouched = true }, "Purity % (apne aap)", Modifier.weight(1f), number = true)
                    FField(uName, { uName = it }, "Naam (optional)", Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(10.dp))
            FLabel("Grahak (khaali = Walk-in)")
            val c0 = cust
            if (c0 != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("✓ ${c0.str("name")} ${c0.str("mobile")}", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null })
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(cq, { cq = it }, "Naam", Modifier.weight(1.2f))
                    FField(ncMob, { ncMob = it.filter { ch -> ch.isDigit() }.take(10) }, "Mobile", Modifier.weight(1f), digitsOnly = true)
                }
                val q = cq.trim().lowercase(); val mq = ncMob
                if (q.length >= 2 || mq.length >= 3) custs.docs.filter { (q.length >= 2 && it.str("name").lowercase().contains(q)) || (mq.length >= 3 && it.str("mobile").contains(mq)) }.take(5).forEach { d ->
                    Text("${d.str("name")} ${d.str("mobile")}", color = C.Blue, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().press { cust = d; cq = ""; ncMob = "" }.padding(vertical = 5.dp))
                }
                if (q.isNotEmpty()) Text("Purana na chuna to naya grahak ban jayega", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(cash, { cash = it }, "Cash ₹", Modifier.weight(1f), number = true, prefix = "₹")
                FField(upi, { upi = it }, "UPI / Bank ₹", Modifier.weight(1f), number = true, prefix = "₹")
            }
            Text("Dono khaali = poori rakam Cash", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Quick Sale save  •  ${Fmt.rs(net)}", busy = busy) {
                err = null
                if (!typed) { err = "'Customer se kitna liya' khali hai. Rakam likho ya 'Ye rakam lo' dabao."; return@FButton }
                if (src == "Stock se" && item == null) { err = "Stock se item chuno"; return@FButton }
                if (src == "Stock se" && (sellWt.toDoubleOrNull() ?: 0.0) <= 0.0 && item?.str("product")?.isNotBlank() == true && item?.str("barcode")?.uppercase()?.startsWith("LOOSE") == true) { err = "Kitna wazan becha, likho"; return@FButton } // v188
                busy = true
                scope.launch {
                    try {
                        done = QuickSaleWriter.save(QuickSaleWriter.In(day, "", net, cash.toDoubleOrNull() ?: 0.0, upi.toDoubleOrNull() ?: 0.0, gstOn, gstPct.toDoubleOrNull() ?: 3.0,
                            r, mkP, mkA, item, w, metal, purity, if (item == null) w else 0.0, if (item == null) name.trim() else "",
                            cust, cq.trim(), ncMob, if (urdOn) QuickSaleWriter.Urd(uMetal, Math.max(0.0, uw), Math.max(0.0, up), Math.max(0.0, ua), uName.trim().ifEmpty { if (uMetal == "Silver") "Old Silver" else "Old Gold" }) else null),
                            rates, custs.docs)
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
