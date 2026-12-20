package com.bharti.pro.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Huid
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/**
 * HUID (huid.html + huid-box.js): karat ke hisaab se kitne item me HUID hai / baaki,
 * tag / naam / HUID se dhoondho aur HUID bharo. Salesman sirf khaali HUID bhar sakta hai.
 * Photo lagana → website.
 */
@Composable
fun HuidScreen(nav: Nav) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var onlyMissing by rememberSaveable { mutableStateOf(false) }
    var pick by remember { mutableStateOf<String?>(null) }
    val sum = remember(inv.docs) { Huid.summary(inv.docs) }
    val t = q.trim().uppercase()
    val rows = remember(inv.docs, t, onlyMissing) {
        val base = inv.docs.filter { Huid.inStock(it) }.let { l -> if (onlyMissing) l.filter { Huid.needsHuid(it) } else l }
        val f = if (t.isEmpty()) (if (onlyMissing) base else emptyList()) else base.filter {
            Huid.cleanBc(it.str("barcode")).uppercase().contains(t) || it.str("name").uppercase().contains(t) ||
                it.str("category").uppercase().contains(t) || it.str("huid").uppercase().contains(t)
        }
        f.sortedByDescending { Huid.cleanBc(it.str("barcode")).uppercase() == t }
    }
    pick?.let { id -> inv.docs.firstOrNull { it.str("_docId") == id }?.let { HuidSheet(it, nav) { pick = null } } }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("HUID & Photo", "Sone ke tag wale maal ka HUID", onBack = nav::back) { HeaderBtn(label = "Photo") { nav.web("huid.html?open=photo") } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchBox(q, { q = it }, "Tag / barcode, naam ya HUID")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sirf bina HUID wale sone ke item (2 g se upar)", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(onlyMissing, { onlyMissing = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.Ink, checkedThumbColor = C.Gold))
                }
            }
            if (!inv.loading && (inv.fromCache || inv.error != null)) OfflineBanner(inv.fromCache, inv.error)
            if (inv.loading) { ShimmerList(); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                if (t.isEmpty() && !onlyMissing) item { Summary(sum) }
                if (t.isEmpty() && !onlyMissing) item { Text("Tag likho ya scan karo (kam se kam 2 akshar), ya upar 'Sirf bina HUID wale' chalu karo.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
                else if (t.length in 1..1 && !onlyMissing) item { Text("Kam se kam 2 akshar likho", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
                else if (rows.isEmpty()) item { Empty(Icons.Rounded.VerifiedUser, if (onlyMissing && t.isEmpty()) "Sab sone ke item me HUID bhara hai 👍" else "Ye tag stock me nahi mila") }
                if (t.length >= 2 || onlyMissing) {
                    items(rows.take(60), key = { it.str("_docId") }) { i -> ItemCard(i) { pick = i.str("_docId") } }
                    if (rows.size > 60) item { Text("${rows.size} me se 60 dikhaye. Aur likh kar dhoondho.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Summary(s: Pair<List<Huid.K>, Pair<Int, Double>>) {
    val (keys, small) = s
    Glass(Modifier.fillMaxWidth()) {
        CardTitle("Karat ke hisaab se HUID")
        if (keys.isEmpty()) { Text("Stock me 2 g se upar ka sone ka koi tag wala item nahi mila.", color = C.Text3, style = MaterialTheme.typography.bodySmall); return@Glass }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("Karat", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.7f))
            Text("✅ Ho gaya", color = C.Green, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text("⏳ Baaki", color = C.Red, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        }
        val all = if (keys.size > 1) keys + Huid.K("Kul", keys.sumOf { it.dn }, keys.sumOf { it.dw }, keys.sumOf { it.bn }, keys.sumOf { it.bw }) else keys
        all.forEach { k ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(k.k, color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = if (k.k == "Kul") FontWeight.Bold else FontWeight.SemiBold, modifier = Modifier.weight(0.7f))
                Column(Modifier.weight(1f)) {
                    Text("${k.dn} item", color = C.Green, style = MaterialTheme.typography.labelLarge)
                    Text(gram3(k.dw), color = C.Text3, style = MaterialTheme.typography.labelSmall)
                }
                Column(Modifier.weight(1f)) {
                    Text("${k.bn} item", color = C.Red, style = MaterialTheme.typography.labelLarge)
                    Text(gram3(k.bw), color = C.Text3, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Sirf dukaan me pada sone ka tag wala maal (order me rakha bhi), 2 g ya upar, net wajan." +
            if (small.first > 0) " 2 g se kam ke ${small.first} item (${gram3(small.second)}) alag hain, unka HUID zaroori nahi." else "",
            color = C.Text3, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ItemCard(i: Doc, onClick: () -> Unit) {
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Huid.cleanBc(i.str("barcode")) + (if (Huid.hasPhoto(i)) "  📷" else "") + " – " + i.str("name").ifBlank { i.str("category") },
                    color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${i.str("purity")} • ${gram3(Huid.wtOf(i))}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            }
            when {
                Huid.hasHuid(i) -> Pill("HUID ${i.str("huid")}", C.Green)
                Huid.isSilver(i) -> Pill("Chaandi", C.Silver)
                else -> Pill("No HUID", C.Red)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HuidSheet(i: Doc, nav: Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var v by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val locked = Repo.isSalesman && Huid.hasHuid(i)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding()) {
            Text("🏷️ HUID bharo", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Glass(Modifier.fillMaxWidth()) {
                Line2("Tag", Huid.cleanBc(i.str("barcode")), bold = true)
                Line2("Naam", i.str("name").ifBlank { i.str("category") })
                Line2("Purity • Wazan", "${i.str("purity")} • ${gram3(Huid.wtOf(i))}")
                Line2("Abhi ka HUID", i.str("huid").ifBlank { "—" }, if (Huid.hasHuid(i)) C.Green else C.Red, bold = true,
                    sub = if (i.str("huidBy").isNotBlank()) "${i.str("huidBy")} ne bhara" else null)
            }
            Spacer(Modifier.height(12.dp))
            if (locked) {
                Text("HUID pehle se bhara hai. Badalna ho to malik se kaho.", color = C.Red, style = MaterialTheme.typography.bodyMedium)
            } else {
                FLabel(if (Huid.hasHuid(i)) "Naya HUID (purana badlega)" else "HUID (6 akshar / ank)")
                FField(v, { s -> v = s.uppercase().filter { it.isLetterOrDigit() }.take(6) }, "Jaise A1B2C3")
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(14.dp))
                FButton("Save karo", busy = busy) {
                    err = null
                    if (!Regex("^[A-Z0-9]{6}$").matches(v)) { err = "HUID 6 akshar/ank ka hota hai (jaise A1B2C3)"; return@FButton }
                    busy = true
                    scope.launch {
                        try {
                            val saved = OfficeWriter.saveHuid(i.str("_docId"), v)
                            android.widget.Toast.makeText(ctx, "HUID save ho gaya: $saved", android.widget.Toast.LENGTH_SHORT).show()
                            onClose()
                        } catch (e: Exception) {
                            err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e)
                        } finally { busy = false }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            StockPhotoBox(i)
            Text("Photo ko crop karke saaf (background hatana) karna ho to website wala HUID page.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            FButton("Crop + saaf (website)", brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) { onClose(); nav.web("huid.html?open=photo") }
            Spacer(Modifier.height(16.dp))
        }
    }
}
