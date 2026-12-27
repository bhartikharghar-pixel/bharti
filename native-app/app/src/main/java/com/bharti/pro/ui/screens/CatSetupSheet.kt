package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.CatSetup
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.AppSheet
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** v148: Naya item ka category dabba. Dabane par search wali list. */
@Composable
fun CatDrop(cat: String, modes: Map<*, *>?, types: Map<*, *>?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(12.dp))
            .press(onClick).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (cat.isEmpty()) "Category chuno" else catName(cat), color = if (cat.isEmpty()) C.Text3 else C.Text, style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (cat.isEmpty()) FontWeight.Normal else FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
        if (cat.isNotEmpty() && !CatSetup.free(cat)) { val t = CatSetup.ty(CatSetup.typeOf(cat, modes, types)); Text(t.icon + " " + t.title, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1); Spacer(Modifier.padding(start = 8.dp)) }
        Text("▾", color = C.Text2, style = MaterialTheme.typography.titleSmall)
    }
}

private fun catName(c: String) = if (c == "MIX") "Mixed / Untagged" else c

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatPickSheet(cats: List<String>, sel: String, inv: List<Doc>, modes: Map<*, *>?, types: Map<*, *>?, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val count = remember(inv) { inv.groupingBy { it.str("category") }.eachCount() }
    val rows = remember(cats, q, count) {
        val t = q.trim().lowercase()
        val own = cats.filter { !CatSetup.free(it) }.distinct(); val app = cats.filter { CatSetup.free(it) }
        if (t.isNotEmpty()) (own + app).filter { catName(it).lowercase().contains(t) }.sortedWith(compareBy({ !catName(it).lowercase().startsWith(t) }, { it.lowercase() })).map { "" to it }
        else {
            val top = own.filter { (count[it] ?: 0) > 0 }.sortedByDescending { count[it] ?: 0 }.take(5)
            top.mapIndexed { i, c -> (if (i == 0) "Zyada use" else "") to c } + (own - top.toSet()).sortedBy { it.lowercase() }.mapIndexed { i, c -> (if (i == 0 && top.isNotEmpty()) "Baaki" else "") to c } +
                app.mapIndexed { i, c -> (if (i == 0) "Bina category" else "") to c }
        }
    }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding()) {
            Text("Category chuno", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            SearchBox(q, { q = it }, "Category dhoondho")
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                items(rows, key = { it.second }) { (h, c) ->
                    Column {
                        if (h.isNotEmpty()) Text(h, color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                        Row(Modifier.fillMaxWidth().press { onPick(c) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((if (c == sel) "✓ " else "") + catName(c), color = if (c == sel) C.GoldDeep else C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (!CatSetup.free(c)) { val t = CatSetup.ty(CatSetup.typeOf(c, modes, types)); Text(t.icon + " " + t.title, color = C.Text3, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
                if (rows.isEmpty()) item { Text("\"${q.trim()}\" nahi mili. ⚙ Category set karo se bana sakte ho.", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 16.dp)) }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/**
 * v148: ⚙ Category set karo. Nayi category, type (tag / wazan + piece / sirf wazan), purity, hatana. Maal chadhte hi type par lock.
 * onlyMetal: Naya item se khula ho to usi dhaatu ki category; onMade = nayi bani category wahin chun lo.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CatSetupSheet(inv: List<Doc>, onlyMetal: String?, startMetal: String = "Gold", onMade: (String) -> Unit = {}, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val cmV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    val ctV by remember { Repo.setting("category_types") }.collectAsStateWithLifecycle()
    val cpV by remember { Repo.setting("category_purity") }.collectAsStateWithLifecycle()
    val rtV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val hidV by remember { Repo.setting(com.bharti.pro.data.CatHide.KEY) }.collectAsStateWithLifecycle() // v175
    var askHide by remember { mutableStateOf<String?>(null) }
    val ccV by remember { Repo.setting(com.bharti.pro.data.CatCode.KEY) }.collectAsStateWithLifecycle(); val codes = ccV as? Map<*, *> // v174
    var code by remember { mutableStateOf("") }; var codeOwn by remember { mutableStateOf(false) }
    val modes = cmV as? Map<*, *>; val types = ctV as? Map<*, *>; val conf = cpV as? Map<*, *>; val rates = rtV as? Map<*, *>

    var metal by remember { mutableStateOf(onlyMetal ?: startMetal) }
    var edit by remember { mutableStateOf<String?>(null) } // null = list, "" = nayi, warna us category ka naam
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }
    val purs = remember { mutableStateListOf<String>() }
    var def by remember { mutableStateOf("") }
    var pOpen by remember { mutableStateOf(false) }
    var pName by remember { mutableStateOf("") }; var pPct by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf<String?>(null) }

    val cats = CatSetup.catList(metal, if (metal == "Silver") scV else gcV)
    val all = CatSetup.purities(metal, rates)
    val live = all.filter { !it.hidden }

    fun toast(t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_LONG).show()
    fun work(f: suspend () -> Unit) {
        if (busy) return
        busy = true; err = null
        scope.launch { try { f() } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Nahi hua: " + Repo.friendly(e) } finally { busy = false } }
    }
    fun open(c: String) {
        val (l, d) = CatSetup.pursOf(metal, c, rates, conf)
        edit = c; name = c; err = null; pOpen = false; pName = ""; pPct = ""
        type = if (c.isEmpty()) "" else CatSetup.typeOf(c, modes, types)
        codeOwn = false; code = com.bharti.pro.data.CatCode.saved(c, codes)
        purs.clear(); purs.addAll((if (c.isEmpty()) l.filter { it.std || it.name == "20K" } else l).map { it.key }); def = d
    }
    fun addPur() = work {
        val k = CatSetup.addPurity(metal, pName, pPct.toDoubleOrNull() ?: 0.0)
        if (k !in purs) purs.add(k)
        pName = ""; pPct = ""; pOpen = false
    }

    askHide?.let { c ->
        AlertDialog(onDismissRequest = { askHide = null }, containerColor = C.Card, text = { Text(com.bharti.pro.data.CatHide.hideMsg(c)) },
            confirmButton = { TextButton({ askHide = null; work { com.bharti.pro.data.CatHide.set(metal, c, true); edit = null; toast("\"$c\" chhup gayi") } }) { Text("Haan, chhupao", color = C.Ink) } },
            dismissButton = { TextButton({ askHide = null }) { Text("Nahi", color = C.Text2) } })
    }
    askDel?.let { c ->
        AlertDialog(onDismissRequest = { askDel = null }, containerColor = C.Card, text = { Text("\"$c\" category hata dein?") },
            confirmButton = { TextButton({ askDel = null; work { CatSetup.delete(metal, c); edit = null; toast("\"$c\" hata di") } }) { Text("Haan, hatao", color = C.Red) } },
            dismissButton = { TextButton({ askDel = null }) { Text("Nahi", color = C.Text2) } })
    }

    AppSheet(onDismissRequest = { if (!busy) { if (edit != null) { edit = null; err = null } else onClose() } }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            val e = edit
            if (e == null) {
                Text("⚙ Category set karo", color = C.Text, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                if (onlyMetal == null) { FChips(listOf("Sona", "Chaandi"), if (metal == "Silver") "Chaandi" else "Sona") { metal = if (it == "Chaandi") "Silver" else "Gold"; err = null }; Spacer(Modifier.height(10.dp)) }
                FButton("Nayi category banao") { open("") }
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(12.dp)); FLabel(if (metal == "Silver") "Chaandi ki category" else "Sone ki category")
                com.bharti.pro.data.CatHide.shown(metal, cats, hidV).forEach { c ->
                    val t = CatSetup.ty(CatSetup.typeOf(c, modes, types))
                    val lock = CatSetup.fixedBulk(c) || CatSetup.itemsOf(c, inv).isNotEmpty()
                    Row(Modifier.fillMaxWidth().press { open(c) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(t.icon + " " + t.title + " • " + (if (CatSetup.allPurs(metal, c, conf)) "Saari purity" else CatSetup.pursOf(metal, c, rates, conf).first.joinToString(", ") { it.label }), color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Text(if (lock) "🔒" else "›", color = C.Text3, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                val hid = cats.filter { com.bharti.pro.data.CatHide.isHidden(metal, it, hidV) }
                if (hid.isNotEmpty()) {
                Spacer(Modifier.height(10.dp)); FLabel("Chhupi hui")
                hid.forEach { c -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c, color = C.Text3, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("Wapas dikhao", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { work { com.bharti.pro.data.CatHide.set(metal, c, false); toast("\"$c\" wapas dikhegi") } }.padding(horizontal = 8.dp, vertical = 6.dp))
                } }
                }
                Spacer(Modifier.height(14.dp)); FLabel("Purity")
                all.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.label + (if (p.name == "20K") "  ${p.pct}%" else "") + if (p.hidden) "  (chhupi hui)" else "", color = if (p.hidden) C.Text3 else C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        if (p.std) Text("🔒", color = C.Text3, style = MaterialTheme.typography.labelMedium)
                        else Text(if (p.hidden) "Dikhao" else "Hatao", color = if (p.hidden) C.Blue else C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                            work { if (p.hidden) CatSetup.showPurity(metal, p) else if (CatSetup.removePurity(metal, p)) toast("${p.name} hata di") else toast("${p.name} use ho chuki hai, isliye sirf chhupayi hai. Purana hisaab waisa hi rahega.") }
                        }.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
                PurAdd(pOpen, { pOpen = it }, pName, { pName = it }, pPct, { pPct = it }) { addPur() }
            } else {
                Text(if (e.isEmpty()) "Nayi category (${if (metal == "Silver") "Chaandi" else "Sona"})" else e, color = C.Text, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                if (e.isEmpty()) { FLabel("Naam"); FField(name, { name = it; if (it.isBlank()) codeOwn = false; if (!codeOwn) code = com.bharti.pro.data.CatCode.clean(it) }, "Jaise Bichhiya"); Spacer(Modifier.height(12.dp)) }
                FLabel("Yeh maal kaise bikta hai?")
                val can = when { e.isEmpty() -> CatSetup.TYPES.map { it.key }.toSet(); CatSetup.fixedBulk(e) -> setOf(type); else -> CatSetup.allowed(e, CatSetup.typeOf(e, modes, types), inv) }
                CatSetup.TYPES.forEach { t ->
                    val on = type == t.key; val yes = t.key in can
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (on) C.GoldSoft else C.Field)
                            .border(1.dp, if (on) C.Gold else C.Stroke, RoundedCornerShape(12.dp))
                            .press { if (yes) type = t.key else err = if (CatSetup.fixedBulk(e)) "\"$e\" ka type app ka apna hai" else "\"$e\" me maal chadh chuka hai, isliye type nahi badlega" }
                            .padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(t.icon, style = MaterialTheme.typography.titleSmall); Spacer(Modifier.padding(start = 8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = if (yes) C.Text else C.Text3, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(t.eg, color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(if (on) (if (can.size == 1) "🔒" else "✓") else "", color = C.GoldDeep, style = MaterialTheme.typography.titleSmall)
                    }
                }
                Text(if (can.size == 1) "Isme maal chadh chuka hai, isliye type nahi badlega." else "Pehla item chadhne ke baad type nahi badlega.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                // v174: tag ke akshar. Purani category (jiske akshar yahan set nahi) aur maal chadhi hui: sirf dikhte hain
                val codeEdit = metal != "Silver" && type == CatSetup.TAG && (e.isEmpty() || (com.bharti.pro.data.CatCode.saved(e, codes).isNotEmpty() && CatSetup.itemsOf(e, inv).isEmpty()))
                Spacer(Modifier.height(12.dp))
                if (codeEdit) CatCodeField(if (e.isEmpty()) name else e, code, cats + CatSetup.catList("Silver", scV), codes, inv) { code = it; codeOwn = it.isNotEmpty() }
                else if (metal != "Silver" && type == CatSetup.TAG && e.isNotEmpty()) { FLabel("Tag ke akshar"); Text("🔒 " + com.bharti.pro.data.CatCode.of(e, codes), color = C.Text2, style = MaterialTheme.typography.bodyMedium); Spacer(Modifier.height(12.dp)) }
                FLabel("Isme kaunsi purity aati hai?")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    live.forEach { p -> OneChip((if (p.key in purs) "✓ " else "") + p.label, p.key in purs) { if (p.key in purs) { purs.remove(p.key); if (def == p.key) def = purs.firstOrNull().orEmpty() } else { purs.add(p.key); if (def.isEmpty()) def = p.key } } }
                }
                PurAdd(pOpen, { pOpen = it }, pName, { pName = it }, pPct, { pPct = it }) { addPur() }
                val chosen = live.filter { it.key in purs }
                if (chosen.size > 1) {
                    Spacer(Modifier.height(10.dp)); FLabel("Pehle se chuni hui rahe")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { chosen.forEach { p -> OneChip(p.label, def == p.key) { def = p.key } } }
                }
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(14.dp))
                FButton("Category save karo", busy = busy) {
                    if (e.isEmpty() && name.isBlank()) { err = "Category ka naam likho"; return@FButton }
                    if (type.isEmpty()) { err = "Chuno ki yeh maal kaise bikta hai"; return@FButton }
                    work {
                        val c = CatSetup.save(metal, e, name, type, live.filter { it.key in purs }.map { it.key }, def, live.all { it.key in purs }, if (codeEdit) code else "")
                        toast("\"$c\" save ho gayi"); edit = null
                        if (e.isEmpty()) onMade(c)
                    }
                }
                if (e.isNotEmpty() && !CatSetup.fixedBulk(e)) Text("Category hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.CenterHorizontally).press { work {
                    val l = CatSetup.look(metal, e)
                    when (l.kind) { com.bharti.pro.data.CatHide.Kind.LIVE -> err = com.bharti.pro.data.CatHide.liveMsg(e, l.n); com.bharti.pro.data.CatHide.Kind.HIDE -> askHide = e; com.bharti.pro.data.CatHide.Kind.DELETE -> askDel = e }
                } }.padding(12.dp))
            }
        }
    }
}

@Composable
private fun OneChip(t: String, on: Boolean, onClick: () -> Unit) {
    Text(t, color = if (on) C.Gold else C.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) C.Ink else C.Field).border(1.dp, if (on) C.Ink else C.Stroke, RoundedCornerShape(10.dp)).press(onClick).padding(horizontal = 12.dp, vertical = 9.dp))
}

@Composable
private fun PurAdd(open: Boolean, onOpen: (Boolean) -> Unit, name: String, onName: (String) -> Unit, pct: String, onPct: (String) -> Unit, onAdd: () -> Unit) {
    if (!open) Text("+ Nayi purity", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { onOpen(true) }.padding(vertical = 8.dp))
    else Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FField(name, { onName(it.uppercase()) }, "Naam (jaise 14K)", Modifier.weight(1.2f))
        FField(pct, onPct, "%", Modifier.weight(0.8f), number = true)
        Text("Jodo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press(onAdd).padding(8.dp))
    }
}
