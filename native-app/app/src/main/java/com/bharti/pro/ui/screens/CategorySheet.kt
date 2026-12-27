package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val CG = listOf("Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra")
private val CS = listOf("Payal", "Bracelet", "Ring", "Chain", "Coin", "Idol/Murti", "Utensils")

/** inventory.html catModal (openCatModal / renderCatList / addCategory / deleteCategory) hubahu */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorySheet(inv: List<Doc>, silverStart: Boolean, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val gcV by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val scV by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val cmV by remember { Repo.setting("category_modes") }.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(if (silverStart) "Silver" else "Gold") }
    var name by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("individual") }
    val hidV by remember { Repo.setting(com.bharti.pro.data.CatHide.KEY) }.collectAsStateWithLifecycle() // v175
    var askHide by remember { mutableStateOf<String?>(null) }
    val ccV by remember { Repo.setting(com.bharti.pro.data.CatCode.KEY) }.collectAsStateWithLifecycle(); val codes = ccV as? Map<*, *> // v174
    var code by remember { mutableStateOf("") }; var codeOwn by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf<Int?>(null) }
    fun gold(): MutableList<String> { val l = ((gcV as? List<*>)?.map { it.toString() } ?: CG).toMutableList(); if (l.none { it.lowercase() == "fine" }) l.add("Fine"); return l }
    fun silv(): MutableList<String> = ((scV as? List<*>)?.map { it.toString() } ?: CS).toMutableList()
    fun modes(): MutableMap<String, Any?> { val m = LinkedHashMap<String, Any?>(); (cmV as? Map<*, *>)?.forEach { (k, v) -> m[k.toString()] = v }; m["Fine"] = "bulk"; m["MIX"] = "bulk"; return m }
    fun modeOf(c: String): String { val u = c.uppercase(); if (u == "MIX" || u.contains("LOOSE") || u.contains("BULK")) return "bulk"; return modes()[c]?.toString() ?: "individual" }
    fun isDefault(c: String) = c.lowercase() in setOf("fine", "mix")
    val cats = if (tab == "Gold") gold() else silv()
    suspend fun put(key: String, v: Any) { Repo.db.collection("settings").document(key).set(mapOf("key" to key, "value" to v), SetOptions.merge()).await() }
    fun toast(t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_LONG).show()

    fun work(f: suspend () -> Unit) { if (busy) return; busy = true; scope.launch { try { f() } catch (e: Exception) { toast("Nahi hua: " + Repo.friendly(e)) } finally { busy = false } } }
    askHide?.let { c ->
        AlertDialog(onDismissRequest = { askHide = null }, containerColor = C.Card, text = { Text(com.bharti.pro.data.CatHide.hideMsg(c)) },
            confirmButton = { TextButton({ askHide = null; work { com.bharti.pro.data.CatHide.set(tab, c, true); toast("\"$c\" chhup gayi") } }) { Text("Haan, chhupao", color = C.Ink) } },
            dismissButton = { TextButton({ askHide = null }) { Text("Nahi", color = C.Text2) } })
    }
    askDel?.let { idx ->
        val c = cats.getOrNull(idx)
        if (c == null) askDel = null else AlertDialog(onDismissRequest = { askDel = null }, containerColor = C.Card, text = { Text("\"$c\" category hata dein?") },
            confirmButton = { TextButton({
                askDel = null; busy = true
                scope.launch {
                    try {
                        val l = if (tab == "Gold") gold() else silv(); l.removeAt(idx)
                        put(if (tab == "Gold") "gold_categories" else "silver_categories", l)
                        if (tab == "Gold" && c !in l && com.bharti.pro.data.CatCode.saved(c, codes).isNotEmpty()) com.bharti.pro.data.CatCode.put(c, "") // v174
                    } catch (e: Exception) { toast("Nahi hua: " + Repo.friendly(e)) } finally { busy = false }
                }
            }) { Text("Haan, hatao", color = C.Red) } },
            dismissButton = { TextButton({ askDel = null }) { Text("Nahi", color = C.Text2) } })
    }

    AppSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 22.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("Category", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            FChips(listOf("Gold", "Silver"), tab) { tab = it }
            Spacer(Modifier.height(10.dp))
            if (tab == "Gold") CatRow("MIX", "Default", "Kharida mix maal (tag baad me)", null)
            cats.forEachIndexed { idx, c ->
                if (com.bharti.pro.data.CatHide.isHidden(tab, c, hidV)) return@forEachIndexed
                if (tab == "Gold" && isDefault(c)) CatRow(c, "Default", "99.5 / 99.9 - Langadi khaane me", null)
                else CatRow(c, if (modeOf(c) == "bulk") "Bulk" else "Unique", null) {
                    if (busy) return@CatRow
                    work {
                        val l = com.bharti.pro.data.CatSetup.look(tab, c)
                        when (l.kind) { com.bharti.pro.data.CatHide.Kind.LIVE -> toast(com.bharti.pro.data.CatHide.liveMsg(c, l.n)); com.bharti.pro.data.CatHide.Kind.HIDE -> askHide = c; com.bharti.pro.data.CatHide.Kind.DELETE -> askDel = idx }
                    }
                }
            }
            val hid = cats.filter { com.bharti.pro.data.CatHide.isHidden(tab, it, hidV) }
            if (hid.isNotEmpty()) {
                Spacer(Modifier.height(10.dp)); FLabel("Chhupi hui")
                hid.forEach { c -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c, color = C.Text3, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("Wapas dikhao", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { work { com.bharti.pro.data.CatHide.set(tab, c, false); toast("\"$c\" wapas dikhegi") } }.padding(horizontal = 8.dp, vertical = 6.dp))
                } }
            }
            Spacer(Modifier.height(14.dp))
            FLabel("Nayi category")
            FField(name, { name = it; if (it.isBlank()) codeOwn = false; if (!codeOwn) code = com.bharti.pro.data.CatCode.clean(it) }, "Category ka naam")
            Spacer(Modifier.height(6.dp))
            FChips(listOf("Unique Item", "Bulk / Loose Item"), if (mode == "bulk") "Bulk / Loose Item" else "Unique Item") { mode = if (it.startsWith("Bulk")) "bulk" else "individual" }
            Spacer(Modifier.height(10.dp))
            if (tab == "Gold" && mode != "bulk") CatCodeField(name, code, gold() + silv(), codes, inv) { code = it; codeOwn = it.isNotEmpty() }
            FButton(if (busy) "Ho raha hai…" else "Add", busy = busy) {
                val v = name.trim(); if (v.isEmpty() || busy) return@FButton
                val f = v.substring(0, 1).uppercase() + v.substring(1).lowercase()
                if (cats.any { it.lowercase() == f.lowercase() }) { toast(if (cats.any { it.lowercase() == f.lowercase() && com.bharti.pro.data.CatHide.isHidden(tab, it, hidV) }) "\"$f\" pehle se hai par chhupi hui hai. Neeche \"Wapas dikhao\" dabao." else "Yeh category pehle se maujood hai! Dobara nahi bana sakte."); return@FButton }
                busy = true
                scope.launch {
                    try {
                        if (tab == "Gold") { // v174: taaza akshar dekh kar (doosre phone ne abhi banayi ho)
                            val now = com.bharti.pro.data.CatCode.read(); val every = gold() + silv()
                            val cc = if (mode == "bulk") com.bharti.pro.data.CatCode.suggest(f, every, now, inv) else code
                            if (mode != "bulk") com.bharti.pro.data.CatCode.why(cc, f, every, now, inv)?.let { toast(it); return@launch }
                            if (cc.isNotEmpty()) com.bharti.pro.data.CatCode.put(f, cc)
                        }
                        if (tab == "Gold") put("gold_categories", gold().apply { add(f) }) else put("silver_categories", silv().apply { add(f) })
                        put("category_modes", modes().apply { this[f] = mode })
                        name = ""; code = ""; codeOwn = false
                    } catch (e: Exception) { toast("Nahi hua: " + Repo.friendly(e)) } finally { busy = false }
                }
            }
        }
    }
}

@Composable
private fun CatRow(name: String, badge: String, note: String?, onDelete: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Pill(badge, when (badge) { "Bulk" -> C.Amber; "Unique" -> C.Green; else -> C.Blue })
            }
            if (note != null) Text(note, color = C.Text3, style = MaterialTheme.typography.bodySmall)
        }
        if (onDelete != null) Text("🗑", color = C.Red, style = MaterialTheme.typography.titleMedium, modifier = Modifier.press(onDelete).padding(6.dp))
        else Text("🔒", color = C.Text3, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(6.dp))
    }
}
