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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.JangadWriter
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.RepairWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Writer
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun toast(ctx: android.content.Context, m: String, long: Boolean = false) =
    android.widget.Toast.makeText(ctx, m, if (long) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT).show()

// ============================ NAYA JANGAD (jangad.html saveNew) ============================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewJangadSheet(allJ: List<Doc>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val mer by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    var dir by remember { mutableStateOf("diya") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var party by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var sq by remember { mutableStateOf("") }
    val rows = remember { mutableStateListOf<LinkedHashMap<String, Any?>>() }
    var lItem by remember { mutableStateOf("") }; var lWt by remember { mutableStateOf("") }; var lPcs by remember { mutableStateOf("1") }
    var lPur by remember { mutableStateOf("") }; var lMetal by remember { mutableStateOf("Gold") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<OfficeWriter.DayLock?>(null) }

    fun doSave(l: OfficeWriter.DayLock?) {
        busy = true; err = null
        scope.launch {
            try {
                val no = JangadWriter.saveNew(dir, party, mobile, date.toString(), note, rows.toList(), allJ, mer.docs, l)
                toast(ctx, "$no save ho gaya"); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { l ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; doSave(l) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") }, text = { Text("${l.why}\n\nYe jangad ${Fmt.date(l.target.toString())} (agle din) ki date par darj hoga.") }, containerColor = C.Card)
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Naya Jangad", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Seg(listOf("DIYA → (humara maal gaya)", "← LIYA (unka maal aaya)"), if (dir == "diya") "DIYA → (humara maal gaya)" else "← LIYA (unka maal aaya)", { dir = if (it.startsWith("DIYA")) "diya" else "liya"; rows.clear() })
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DateBtn("Tareekh", date, { date = it }, Modifier.width(160.dp))
                FField(mobile, { mobile = it }, "Mobile (optional)", Modifier.weight(1f), digitsOnly = true)
            }
            Spacer(Modifier.height(8.dp))
            FField(party, { party = it }, "Party (jeweller / dalal)")
            val pq = party.trim().lowercase()
            if (pq.length >= 2) {
                val names = (mer.docs.map { it.str("name") } + allJ.map { it.str("party") }).filter { it.isNotBlank() }.distinct()
                    .filter { it.lowercase().contains(pq) && it.lowercase() != pq }.take(5)
                names.forEach { nm -> Text(nm, color = C.Blue, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { party = nm }.padding(vertical = 6.dp)) }
            }
            Spacer(Modifier.height(10.dp))
            if (dir == "diya") {
                FLabel("Stock se maal chuno (barcode / naam)")
                SearchBox(sq, { sq = it }, "jaise CH102 ya Chain")
                val q = sq.trim().lowercase()
                if (q.length >= 2) {
                    val picked = rows.mapNotNull { it["invId"]?.toString() }.toSet()
                    val hits = inv.docs.filter { i ->
                        i.str("status") == "stock" && !com.bharti.pro.data.truthy(i["onJangad"]) && i.str("id") !in picked &&
                            (i.str("barcode").lowercase().contains(q) || i.str("category").lowercase().contains(q) || i.str("name").lowercase().contains(q) || i.str("huid").lowercase().contains(q))
                    }.take(30)
                    if (hits.isEmpty()) Text("Stock me nahi mila (ya pehle se jangad pe hai)", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp))
                    hits.forEach { i ->
                        Row(Modifier.fillMaxWidth().press { rows.add(JangadWriter.rowFromInv(i)); sq = "" }.padding(vertical = 7.dp)) {
                            Text("${i.str("barcode")} — ${i.str("category")} ${i.str("name")}", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("${i.str("purity")} • ${JangadWriter.f3(if (com.bharti.pro.data.truthy(i["netWt"])) QuickDay.pf(i["netWt"]) else QuickDay.pf(i["grossWt"]))} g", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Stock me nahi hai? Haath se likho:", color = C.Text2, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(lItem, { lItem = it }, "Maal (jaise Haar)", Modifier.weight(1.4f))
                FField(lPcs, { lPcs = it }, "Pcs", Modifier.weight(0.6f), digitsOnly = true)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FField(lWt, { lWt = it }, "Wazan g", Modifier.weight(1f), number = true)
                FField(lPur, { lPur = it }, "22K / 92.5", Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { FChips(listOf("Sona", "Chaandi"), if (lMetal == "Gold") "Sona" else "Chaandi") { lMetal = if (it == "Sona") "Gold" else "Silver" } }
                Text("+ Jodo", color = C.Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.Field).press {
                        val w = lWt.toDoubleOrNull() ?: 0.0
                        if (lItem.isBlank() || w <= 0) toast(ctx, "Maal ka naam aur wazan bharein")
                        else { rows.add(JangadWriter.manualRow(lItem.trim(), w, lPcs.toIntOrNull() ?: 1, lPur.trim(), lMetal)); lItem = ""; lWt = ""; lPur = ""; lPcs = "1" }
                    }.padding(horizontal = 14.dp, vertical = 10.dp))
            }
            Spacer(Modifier.height(10.dp))
            if (rows.isEmpty()) Text("Abhi koi maal nahi chuna", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            rows.forEachIndexed { k, r ->
                val d = r as Map<String, Any?>
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.str("name") + (if (d.str("barcode").isNotEmpty()) "  " + d.str("barcode") else "") + (if ((d["pcs"] as? Number)?.toInt() ?: 1 > 1) " (${d["pcs"]} pcs)" else ""), color = C.Text, style = MaterialTheme.typography.bodyMedium)
                        Text(d.str("purity") + (if (JangadWriter.isSilv(d)) " (Chaandi)" else ""), color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("${JangadWriter.f3(QuickDay.pf(d["wt"]))} g", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge)
                    Text("  ✕", color = C.Red, style = MaterialTheme.typography.titleSmall, modifier = Modifier.press { rows.removeAt(k) }.padding(6.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            FField(note, { note = it }, "Note (optional)")
            Spacer(Modifier.height(8.dp))
            Text("Kul: " + JangadWriter.wtTxt(rows.map { it as Map<String, Any?> }), color = C.Ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Jangad Save", busy = busy) {
                err = null
                if (party.isBlank()) { err = "Party ka naam bharein"; return@FButton }
                if (rows.isEmpty()) { err = "Kam se kam ek maal jodein"; return@FButton }
                busy = true
                scope.launch {
                    val l = try { OfficeWriter.recordLock(date) } catch (_: Exception) { null }
                    busy = false
                    if (l != null) ask = l else doSave(null)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

// ============================ NAYA REPAIR (repairs.html saveJob) ============================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRepairSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val custs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val rates = ratesV as? Map<String, Any?>
    var cust by remember { mutableStateOf<Doc?>(null) }
    var name by remember { mutableStateOf("") }; var mob by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var metal by remember { mutableStateOf("Gold") }
    var purity by remember { mutableStateOf("22") }
    var custWt by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var rateTouched by remember { mutableStateOf(false) }
    var labour by remember { mutableStateOf("0") }
    var adv by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }
    var due by remember { mutableStateOf(LocalDate.now().plusDays(10)) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Pair<OfficeWriter.DayLock?, Writer.Lock?>?>(null) }
    val repPhoto = remember { RepairNewPhoto() }
    if (!rateTouched && rate.isEmpty() && rates != null) rate = RepairWriter.defaultRate(metal, rates)

    val total = (extra.toDoubleOrNull() ?: 0.0) * (rate.toDoubleOrNull() ?: 0.0) + (labour.toDoubleOrNull() ?: 0.0)
    val pend = total - (adv.toDoubleOrNull() ?: 0.0)

    fun doSave(ol: OfficeWriter.DayLock?, cl: Writer.Lock?) {
        busy = true; err = null
        scope.launch {
            try {
                val inv = RepairWriter.save(RepairWriter.In(cust?.str("id")?.ifEmpty { null } ?: cust?.str("_docId"), name.trim(), mob.trim(), desc.trim(), metal,
                    custWt.toDoubleOrNull() ?: 0.0, purity, extra.toDoubleOrNull() ?: 0.0, rate.toDoubleOrNull() ?: 0.0, labour.toDoubleOrNull() ?: 0.0,
                    adv.toDoubleOrNull() ?: 0.0, mode, due), cust?.str("name"), ol, cl)
                attachRepairPhoto(inv, repPhoto.data)
                toast(ctx, "Repair $inv darj ho gaya"); onClose()
            } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    ask?.let { (ol, cl) ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; doSave(ol, cl) }) { Text("Haan, agle din", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Red) } },
            title = { Text("Din lock hai") },
            text = { Text(listOfNotNull(ol?.let { "${it.why}\nRepair ${Fmt.date(it.target.toString())} ki date par darj hoga." }, cl?.let { "${it.why}\nAdvance ki cashbook entry ${Fmt.date(it.target.toString())} par." }).joinToString("\n\n")) },
            containerColor = C.Card)
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Naya Repair", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            val c = cust
            if (c != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("✓ " + c.str("name"), color = C.Text, style = MaterialTheme.typography.titleSmall); Text(c.str("mobile"), color = C.Text3, style = MaterialTheme.typography.bodySmall) }
                    Text("Badlo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cust = null; name = ""; mob = "" })
                }
            } else {
                FField(name, { name = it }, "Grahak ka naam")
                Spacer(Modifier.height(6.dp))
                FField(mob, { mob = it.take(10) }, "Mobile", digitsOnly = true)
                val nt = name.trim().lowercase(); val mt = mob.trim()
                if (nt.isNotEmpty() || mt.length >= 2) {
                    custs.docs.filter { (nt.isNotEmpty() && it.str("name").lowercase().contains(nt)) || (mt.length >= 2 && mt != "1234" && it.str("mobile").contains(mt)) }.take(6).forEach { r ->
                        Row(Modifier.fillMaxWidth().press { cust = r; name = r.str("name"); mob = r.str("mobile") }.padding(vertical = 7.dp)) {
                            Text(r.str("name"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(r.str("mobile").ifBlank { "(No Mobile)" }, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (name.isNotBlank()) Text("Purana grahak na chuna to naya grahak ban jayega", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(10.dp))
            FField(desc, { desc = it }, "Repair me kya karna hai (jaise: chain jodna, polish)")
            RepairNewPhotoPick(repPhoto)
            Spacer(Modifier.height(10.dp))
            FLabel("Dhatu aur purity")
            FChips(listOf("Sona", "Chaandi"), if (metal == "Gold") "Sona" else "Chaandi") {
                metal = if (it == "Sona") "Gold" else "Silver"; purity = if (metal == "Gold") "22" else "92.5"
                rate = RepairWriter.defaultRate(metal, rates); rateTouched = false
            }
            Spacer(Modifier.height(6.dp))
            val plist = if (metal == "Gold") RepairWriter.GOLD else RepairWriter.SILVER
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FChips(plist.map { it.second }, plist.firstOrNull { it.first == purity }?.second ?: "") { s -> purity = plist.first { it.second == s }.first } }
                FField(if (plist.any { it.first == purity }) "" else purity, { purity = it.ifBlank { if (metal == "Gold") "22" else "92.5" } }, "Custom", Modifier.width(90.dp), number = true)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(custWt, { custWt = it }, "Grahak ka maal g", Modifier.weight(1f), number = true)
                FField(extra, { extra = it }, "Extra sona/chaandi g", Modifier.weight(1f), number = true)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(rate, { rate = it; rateTouched = true }, "Bhav / g", Modifier.weight(1f), number = true, prefix = "₹")
                FField(labour, { labour = it }, "Majduri", Modifier.weight(1f), number = true, prefix = "₹")
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(adv, { adv = it }, "Advance", Modifier.weight(1f), number = true, prefix = "₹")
                Column(Modifier.width(150.dp)) { FChips(listOf("Cash", "UPI"), mode) { mode = it } }
            }
            Spacer(Modifier.height(8.dp))
            DateBtn("Kab tak (due)", due, { due = it }, Modifier.width(200.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
                Column(Modifier.weight(1f)) { Text("Andaazan kul", color = C.Text3, style = MaterialTheme.typography.labelSmall); Text(Fmt.rs(Math.round(total).toDouble()), color = C.Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (pend < 0) "Wapas dena (andaaz)" else "Baaki (andaaz)", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Text(Fmt.rs(Math.abs(pend)), color = if (pend < 0) C.Blue else C.Orange, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Repair darj karo", busy = busy) {
                err = null
                if (cust == null && name.isBlank()) { err = "Grahak ka naam likhiye"; return@FButton }
                if (desc.isBlank()) { err = "Repair me kya karna hai, likhiye"; return@FButton }
                busy = true
                scope.launch {
                    val ol = try { OfficeWriter.recordLock() } catch (_: Exception) { null }
                    val cl = if ((adv.toDoubleOrNull() ?: 0.0) > 0) try { Writer.checkLock() } catch (_: Exception) { null } else null
                    busy = false
                    if (ol != null || cl != null) ask = ol to cl else doSave(null, null)
                }
            }
            Text("Photo aur receipt: save ke baad is repair ko kholkar.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
        }
    }
}
