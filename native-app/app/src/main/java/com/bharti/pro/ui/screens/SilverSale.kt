package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Calc
import com.bharti.pro.data.CartLine
import com.bharti.pro.data.Doc
import com.bharti.pro.data.SilverBox
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/**
 * v132: Chaandi product se bikri (Naya Bill). "payal" likho to Payal product, har box me Payal kitna bacha.
 * Product dabao = sabse kam Payal wala box apne aap; box ki line dabao = wahi box. Wazan usi box ke Payal item se ghatta hai
 * (BillWriter lot niyam), box me utna na ho to StockCheck bill rok deta hai. Bill par box code ki jagah product ka naam.
 */
object SilverSale {
    /** product naam -> uske loose item (box), sabse kam wazan pehle */
    fun matches(q: String, inv: List<Doc>, inCart: Set<String>): List<Pair<String, List<Doc>>> {
        val t = q.trim()
        if (t.length < 2) return emptyList()
        return inv.filter { SilverBox.isBoxItem(it) && it.str("product").isNotBlank() && it.str("product").contains(t, ignoreCase = true) &&
                Calc.itemWt(it) > 0.0005 && it.str("id") !in inCart }
            .groupBy { it.str("product").trim() }
            .map { (p, l) -> p to l.sortedBy { Calc.itemWt(it) } }
            .sortedBy { it.first.lowercase() }
    }

    /** cart line par product ka naam (bill-print.js isse dikhata hai, box code nahi) */
    fun tag(l: CartLine, item: Doc): CartLine {
        val p = item.str("product").trim()
        if (p.isBlank() || !item.str("barcode").uppercase().startsWith("LOOSE")) return l
        return l.copy(extra = l.extra + mapOf("product" to p, "itemName" to p))
    }

    fun label(l: CartLine): String = (l.extra["product"] as? String)?.takeIf { it.isNotBlank() } ?: l.barcode
}

@Composable
fun SilverSaleList(groups: List<Pair<String, List<Doc>>>, onPick: (Doc) -> Unit) {
    val g3 = { v: Double -> String.format(java.util.Locale.US, "%.3f g", v) }
    groups.forEach { (prod, items) ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).padding(10.dp)) {
            Row(Modifier.fillMaxWidth().press { onPick(items.first()) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🥈 $prod", color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("${items.size} box • kul ${g3(items.sumOf { Calc.itemWt(it) })}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                }
                Text("Chuno →", color = C.Blue, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(4.dp))
            items.forEachIndexed { i, it ->
                Row(Modifier.fillMaxWidth().press { onPick(it) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(it.str("category") + " • " + it.str("purity") + if (i == 0) "  (apne aap)" else "", color = C.Text2,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(g3(Calc.itemWt(it)), color = C.GoldDeep, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
