package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SilverBox
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * v102: "Purane box jodo" (ek baar ka kaam, sirf malik). Save dabane tak kuch nahi badalta.
 * Product list, har box ka plastic wazan, har loose item ka product, mix box ke hisse,
 * aur galat box me gaya maal (jaise Gents chain me S box 12 ka) wapas apne box me.
 */
private class SplitRow { var product by mutableStateOf(""); var wt by mutableStateOf(""); var pcs by mutableStateOf("1") }

@Composable
fun SilverLinkScreen(nav: Nav) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val pur by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val prodV by remember { Repo.setting("silver_products") }.collectAsStateWithLifecycle()
    val tareV by remember { Repo.setting("box_tare") }.collectAsStateWithLifecycle()
    val g3 = { v: Double -> String.format(Locale.US, "%.3f g", v) }

    val products = remember { mutableStateListOf<String>() }
    var loadedP by remember { mutableStateOf(false) }
    LaunchedEffect(prodV) { if (!loadedP && prodV != null) { products.clear(); products.addAll((prodV as? List<*>).orEmpty().map { it.toString() }); loadedP = true } }
    val boxes = remember(inv.docs) { SilverBox.boxes(inv.docs, tareV as? Map<*, *>) }
    val wrong = remember(inv.docs, pur.docs) { SilverBox.wrong(inv.docs, pur.docs) }
    val tares = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(tareV, boxes.size) { (tareV as? Map<*, *>)?.forEach { (k, v) -> if (tares[k.toString()] == null) tares[k.toString()] = com.bharti.pro.data.QuickDay.js(com.bharti.pro.data.anyNum(v)) } }
    val itemProd = remember { mutableStateMapOf<String, String>() }
    val splits = remember { mutableStateMapOf<String, List<SplitRow>>() }
    val moveOn = remember { mutableStateMapOf<String, Boolean>() }
    val moveProd = remember { mutableStateMapOf<String, String>() }
    var newP by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    fun prodOf(docId: String, i: com.bharti.pro.data.Doc) = itemProd[docId] ?: SilverBox.guess(i, products) ?: ""
    fun wKey(w: SilverBox.Wrong) = w.purchase.str("_docId") + "|" + w.detail.str("id") + "|" + w.net
    fun moveProdOf(w: SilverBox.Wrong) = moveProd[wKey(w)] ?: SilverBox.guess(w.detail, products) ?: prodOf(w.item.str("_docId"), w.item)

    if (ask) {
        val nItems = boxes.sumOf { b -> b.items.count { prodOf(it.str("_docId"), it).isNotEmpty() } }
        val nSplit = splits.values.sumOf { l -> l.count { (it.wt.toDoubleOrNull() ?: 0.0) > 0 } }
        val mv = wrong.filter { moveOn[wKey(it)] != false && moveProdOf(it).isNotEmpty() }
        AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card, title = { Text("Save karun?") },
            text = { Text("$nItems item ka product, $nSplit mix hissa, aur ${mv.size} galat box ka maal (${g3(mv.sumOf { it.net })}) apne box me jayega. Kul wazan wahi rahega.") },
            confirmButton = {
                TextButton({
                    ask = false; busy = true; err = null
                    scope.launch {
                        try {
                            val ip = LinkedHashMap<String, String>()
                            boxes.forEach { b -> b.items.forEach { i -> prodOf(i.str("_docId"), i).takeIf { it.isNotEmpty() }?.let { ip[i.str("_docId")] = it } } }
                            val sp = splits.mapValues { (_, l) -> l.mapNotNull { r -> r.wt.toDoubleOrNull()?.takeIf { it > 0 && r.product.isNotBlank() }?.let { SilverBox.Split(r.product, it, r.pcs.toIntOrNull() ?: 1) } } }
                            val tr = tares.mapNotNull { (k, v) -> v.toDoubleOrNull()?.let { k to it } }.toMap()
                            SilverBox.save(products.toList(), tr, ip, sp, mv.map { SilverBox.Move(it, moveProdOf(it)) }, inv.docs)
                            android.widget.Toast.makeText(ctx, "✅ Box jud gaye", android.widget.Toast.LENGTH_LONG).show()
                            nav.back()
                        } catch (e: Exception) { err = "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                    }
                }) { Text("Haan, save karo", color = C.Ink) }
            },
            dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Red) } })
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Purane box jodo", "Save dabane tak kuch nahi badlega", onBack = nav::back)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).imePadding()) {
                // ---- product list ----
                Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text("Product", color = C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    products.toList().forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p, color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("✕", color = C.Red, modifier = Modifier.press { products.remove(p) }.padding(6.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FField(newP, { newP = it }, "Naya product, jaise Payal", Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text("+ Jodo", color = C.Blue, fontWeight = FontWeight.SemiBold, modifier = Modifier.press {
                            val t = newP.trim(); if (t.isNotEmpty() && products.none { it.equals(t, true) }) products += t; newP = ""
                        }.padding(8.dp))
                    }
                    val sug = remember(inv.docs, products.size) { SilverBox.suggestNames(boxes.flatMap { it.items }).filter { s -> products.none { it.equals(s, true) } } }
                    if (sug.isNotEmpty()) {
                        Text("Purane naam se sujhav (dabao to judega):", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                        FChips(sug.take(20), "", scroll = true) { s -> if (products.none { it.equals(s, true) }) products += s }
                    }
                }

                // ---- galat box ka maal ----
                if (wrong.isNotEmpty()) Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text("Galat box me gaya maal", color = C.Red, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Ye purchase doosre box ki thi, par maal is item me jud gaya. Tick wali Save par apne box me jayengi.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    wrong.forEach { w ->
                        val k = wKey(w)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(moveOn[k] != false, { moveOn[k] = it })
                            Column(Modifier.weight(1f)) {
                                Text("PUR-${w.purchase.str("purchaseNo").ifEmpty { w.purchase.str("id") }} • ${g3(w.net)}", color = C.Text, style = MaterialTheme.typography.bodyMedium)
                                Text("${w.item.str("category")} (${w.item.str("name")}) → ${w.toCat}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (products.isNotEmpty()) FChips(products.toList(), moveProdOf(w), scroll = true) { moveProd[k] = it }
                    }
                }

                // ---- har box ----
                Text("Har box ke andar ka maal", color = C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                if (products.isEmpty()) Text("Pehle upar product jodo, phir har item ke saamne product chuno.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                boxes.forEach { b ->
                    Glass(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(b.cat, color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("Maal ${g3(b.net)}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            FField(tares[b.cat] ?: "", { tares[b.cat] = it }, "Plastic g", Modifier.width(110.dp), number = true)
                        }
                        b.items.forEach { i ->
                            val id = i.str("_docId")
                            val net = Calc.itemWt(i)
                            val rows = splits[id].orEmpty()
                            val splitW = rows.sumOf { it.wt.toDoubleOrNull() ?: 0.0 }
                            Text("${i.str("name")} • ${g3(net)}" + if (splitW > 0) " (isme bacha ${g3(net - splitW)})" else "",
                                color = if (splitW > net) C.Red else C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                            if (products.isNotEmpty()) FChips(products.toList(), prodOf(id, i), scroll = true) { itemProd[id] = it }
                            rows.forEach { r ->
                                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FField(r.wt, { r.wt = it }, "Wazan g", Modifier.width(100.dp), number = true)
                                    Spacer(Modifier.width(6.dp))
                                    FField(r.pcs, { r.pcs = it }, "Pcs", Modifier.width(64.dp), digitsOnly = true)
                                    Spacer(Modifier.width(6.dp))
                                    Text("✕", color = C.Red, modifier = Modifier.press { splits[id] = rows - r }.padding(6.dp))
                                }
                                if (products.isNotEmpty()) FChips(products.toList(), r.product, scroll = true) { r.product = it }
                            }
                            if (products.isNotEmpty()) Text("+ Is box me doosra product (mix)", color = C.Blue, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(top = 4.dp).press { splits[id] = rows + SplitRow() })
                        }
                    }
                }
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                val bad = boxes.any { b -> b.items.any { i -> (splits[i.str("_docId")].orEmpty().sumOf { it.wt.toDoubleOrNull() ?: 0.0 }) > Calc.itemWt(i) + 0.0005 } }
                if (bad) Text("Kisi item me mix ka wazan uske kul se zyada hai.", color = C.Red, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                FButton("Save karo", busy = busy) { if (!bad) ask = true }
                Spacer(Modifier.height(120.dp))
            }
        }
    }
}
