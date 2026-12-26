package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.AppSheet
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** "S box 2" pehle, "S box 10" baad me */
fun naturalKey(s: String): String = Regex("\\d+").replace(s.lowercase()) { it.value.padStart(8, '0') }

/** v166: dabba jo dabane par search wali list kholta hai (side me khisakne wali patti ki jagah) */
@Composable
fun DropBox(text: String, hint: String, right: String = "", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(12.dp))
            .press(onClick).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text.ifEmpty { hint }, color = if (text.isEmpty()) C.Text3 else C.Text, style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (text.isEmpty()) FontWeight.Normal else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (right.isNotEmpty()) Text(right, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp))
        Text("▾", color = C.Text2, style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * v166: search wali list. rows ko sub() ka chhota naam daayein. Zyada use wale 5 upar (use = ginti), baaki A-Z.
 * none = "kuch nahi" wali line (khaali = nahi dikhegi). onNew = list me na mile to "+ Naya".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickListSheet(title: String, searchHint: String, list: List<String>, sel: String, use: Map<String, Int>, name: (String) -> String = { it }, sub: (String) -> String = { "" },
                  first: List<String> = emptyList(), none: String = "", newWord: String = "", onNew: ((String) -> Unit)? = null, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val t = q.trim().lowercase()
    val rows = remember(list, use, t, first) {
        val all = list.filter { it.isNotBlank() }.distinct()
        if (t.isNotEmpty()) all.filter { name(it).lowercase().contains(t) || sub(it).lowercase().contains(t) }
            .sortedWith(compareBy({ !name(it).lowercase().startsWith(t) }, { !name(it).lowercase().contains(t) }, { naturalKey(name(it)) })).map { "" to it }
        else {
            val fix = first.filter { it in all }
            val top = all.filter { it !in fix && (use[it] ?: 0) > 0 }.sortedByDescending { use[it] ?: 0 }.take(5)
            fix.map { "" to it } + top.mapIndexed { i, c -> (if (i == 0) "Zyada use" else "") to c } +
                (all - top.toSet() - fix.toSet()).sortedBy { naturalKey(name(it)) }.mapIndexed { i, c -> (if (i == 0 && top.isNotEmpty()) "Baaki" else "") to c }
        }
    }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding()) {
            Text(title, color = C.Text, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            SearchBox(q, { q = it }, searchHint)
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                if (none.isNotEmpty() && t.isEmpty()) item(key = "~none") {
                    Text((if (sel.isEmpty()) "✓ " else "") + none, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().press { onPick("") }.padding(vertical = 10.dp))
                }
                items(rows, key = { it.second }) { (h, c) ->
                    Column {
                        if (h.isNotEmpty()) Text(h, color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                        Row(Modifier.fillMaxWidth().press { onPick(c) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((if (c == sel) "✓ " else "") + name(c), color = if (c == sel) C.GoldDeep else C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            val s = sub(c)
                            if (s.isNotEmpty()) Text(s, color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                val exact = list.any { it.trim().equals(q.trim(), true) }
                if (rows.isEmpty() && onNew == null) item(key = "~khaali") { Text("\"${q.trim()}\" nahi mila.", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 16.dp)) }
                if (onNew != null && !exact) item(key = "~naya") {
                    if (t.isEmpty()) Text("+ $newWord: upar naam likho", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 12.dp))
                    else Text("+ $newWord \"${q.trim()}\"", color = C.Blue, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().press { onNew(q.trim()) }.padding(vertical = 12.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/** v166: Purchase ki category (box) ka dropdown */
@Composable
fun PurchaseCatDrop(cats: List<String>, sel: String, inv: List<Doc>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = { c: String -> if (c == "MIX") "MIX maal" else c }
    DropBox(if (sel.isEmpty()) "" else name(sel), "Category chuno") { open = true }
    if (open) {
        val use = remember(inv) { inv.groupingBy { it.str("category") }.eachCount() }
        PickListSheet("Category chuno", "Category dhoondho", cats, sel, use, name, first = listOf("MIX"), onPick = { open = false; onPick(it) }, onClose = { open = false })
    }
}
