package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SilverBox
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.util.Locale

/** v102: Chaandi maal - product se ya box se */
@Composable
fun SilverBoxScreen(nav: Nav) {
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tareV by remember { Repo.setting("box_tare") }.collectAsStateWithLifecycle()
    val tares = tareV as? Map<*, *>
    var view by rememberSaveable { mutableStateOf("Product") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val g3 = { v: Double -> String.format(Locale.US, "%.3f g", v) }
    val prods = remember(inv.docs, tareV) { SilverBox.products(inv.docs, tares) }
    val boxes = remember(inv.docs, tareV) { SilverBox.boxes(inv.docs, tares) }
    val noProd = prods.firstOrNull { it.product.isEmpty() }
    var nameFor by remember { mutableStateOf<Pair<String?, Double>?>(null) } // v105: (purana naam ya null = naya box, plastic)
    nameFor?.let { (o, t) -> BoxNameDialog(o, t, { nameFor = null }) { n ->
        nameFor = null; android.widget.Toast.makeText(ctx, if (o == null) "Box \"$n\" ban gaya" else "Naam badla: $o → $n", android.widget.Toast.LENGTH_LONG).show(); open = null } }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Chaandi maal", "Product ya box se", onBack = nav::back) {
                if (!Repo.isSalesman) HeaderBtn(label = "Purane box jodo") { nav.go("silverlink") }
            }
            Seg(listOf("Product", "Box"), view, { view = it; open = null }, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            if (noProd != null) Text("${noProd.boxes.size} box me maal ka product abhi chuna nahi hai. Upar \"Purane box jodo\" dabao.",
                color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                if (view == "Product") items(prods.filter { it.product.isNotEmpty() }, key = { "p" + it.product }) { p ->
                    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { open = if (open == p.product) null else p.product }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.product, color = C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${p.boxes.size} box" + (if (p.mixBoxes > 0) " (${p.mixBoxes} mix)" else "") + " • box ke saath ${g3(p.withBox)}",
                                    color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(g3(p.net), color = C.Silver, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        if (open == p.product) {
                            Spacer(Modifier.height(6.dp))
                            p.boxes.forEach { (c, w) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    Text(c + if ((boxes.firstOrNull { it.cat == c }?.items?.map { it.str("product") }?.distinct()?.size ?: 1) > 1) " (mix)" else "",
                                        color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(g3(w), color = C.Text, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                if (view == "Box" && !Repo.isSalesman) item {
                    Text("+ Naya box", color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 6.dp).press { nameFor = Pair(null, 0.0) })
                }
                if (view == "Box") items(boxes, key = { "b" + it.cat }) { b ->
                    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { open = if (open == b.cat) null else b.cat }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(b.cat, color = C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(if (b.tare > 0) "Plastic ${g3(b.tare)} • taraazu par ${g3(b.net + b.tare)}" else "Plastic ka wazan nahi likha",
                                    color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(g3(b.net), color = C.Silver, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        if (open == b.cat) {
                            Spacer(Modifier.height(6.dp))
                            if (!Repo.isSalesman) Text("✏️ Naam / plastic badlo", color = C.Blue, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(bottom = 4.dp).press { nameFor = Pair(b.cat, b.tare) })
                            b.items.forEach { i ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    Text(i.str("product").ifBlank { "(product nahi) " + i.str("name") }, color = if (i.str("product").isBlank()) C.Red else C.Text2,
                                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(g3(Calc.itemWt(i)), color = C.Text, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(90.dp)) }
            }
        }
    }
}
