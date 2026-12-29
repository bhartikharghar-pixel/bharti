package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.KarigarWriter
import com.bharti.pro.data.OrderMsg
import com.bharti.pro.data.OrderView
import com.bharti.pro.data.OrderWriter
import com.bharti.pro.data.list
import com.bharti.pro.data.map
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.data.tr
import com.bharti.pro.ui.theme.C

/** v129: order kholne par website (openViewModal) jaisi poori jaankari. Sirf dikhata hai. */
@Composable
private fun Box0(title: String, col: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(C.Field).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(tr(title), color = col, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        content()
    }
}

/** Lambi baat bhi poori dikhe: naam chhota, value baaki jagah me */
@Composable
private fun Ln(k: String, v: String, col: Color = C.Text) {
    Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
        Text(tr(k), color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.42f))
        Text(v, color = col, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, textAlign = TextAlign.End, modifier = Modifier.weight(0.58f))
    }
}

/** Item: size, stone, bhav, making; upar bhav fix / delivery */
@Composable
fun OrderItemsBox(o: Doc) {
    val its = o.list("orderItems")
    if (its.isEmpty()) return
    val fin = OrderView.ready(o) || OrderView.done(o)
    Box0(if (fin) "Item (final)" else "Item (andaaz)", C.GoldDeep) {
        its.forEach { i ->
            val x = OrderView.item(i, fin)
            Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
                ItemThumb(i, size = 44) // v154: item ki apni photo
                Column(Modifier.weight(1f)) {
                    Text(i.str("category").ifBlank { i.str("name") } + (if (i.str("description").isNotBlank()) " – " + i.str("description") else ""), color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(listOf(i.str("purity"), if (KarigarWriter.itemIsSilver(i)) "Chandi" else "", if (i.str("size").isNotBlank()) "Size " + i.str("size") else "",
                        if (x.stone > 0) "Stone ${Fmt.wt(x.stone)}, kul ${Fmt.wt(x.gross)}" else "", if (i["customStock"] == true) "Custom stock" else if (!KarigarWriter.isCustom(i)) "Stock ${i.str("barcode")}".trim() else "")
                        .filter { it.isNotBlank() }.joinToString(" • "), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    val own = i.str("stoneOwner")
                    if (x.stone > 0 && own.isNotEmpty()) Text((if (own == "customer") "Customer ka stone" else "Dukan ka stone") + (if (i.num("custStonePcs") > 0) ", ${OrderWriter.jsNum(i.num("custStonePcs"))} pcs" else "") +
                        (if (i.str("custStoneDesc").isNotBlank()) " (${i.str("custStoneDesc")})" else "") + (if (i.num("stoneAmt") > 0) " = ${Fmt.rs(i.num("stoneAmt"))}" else ""), color = C.Purple, style = MaterialTheme.typography.bodySmall)
                    if (i.num("rate") > 0) Text("₹${OrderWriter.jsNum(i.num("rate"))}/g • Making ${Fmt.rs(x.making)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                }
                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    Text(if (x.net > 0) Fmt.wt(x.net) else "", color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    if (x.amount > 0) Text(Fmt.rs(x.amount), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val open = o.str("rateLock") == "delivery" && !OrderView.done(o)
        val rt = its.filter { KarigarWriter.isCustom(it) && it.num("rate") > 0 }.map { "${it.str("purity")} ₹${OrderWriter.jsNum(it.num("rate"))}/g" }.distinct().joinToString(", ")
        Ln("Bhav", if (open) "Delivery ke din ka" + (if (rt.isNotEmpty()) " (order ke din: $rt)" else "") else "Fix" + (if (rt.isNotEmpty()) ": $rt" else ""), if (open) C.Amber else C.Green)
    }
}

/** Customer se liya purana sona / chandi */
@Composable
fun OrderOldGoldBox(o: Doc, rates: Map<String, Any?>) {
    val og = o.list("oldGoldItems")
    if (og.isEmpty() || o.num("oldGoldValue") <= 0) return
    Box0("Purana sona liya: ${Fmt.rs(o.num("oldGoldValue"))}", C.Purple) {
        og.forEach { x ->
            val z = OrderView.old(x) { OrderWriter.purityFactor(it, rates) }
            Ln((if (x.str("metal") == "Silver") "Chandi: " else "") + x.str("description").ifBlank { "Old Gold" }, Fmt.rs(x.num("value")))
            Text("${OrderView.f3(z.gross)} − ${OrderView.f3(z.less)} = ${OrderView.f3(z.net)} g × ${z.pct}% = ${OrderView.f3(z.fine)} g × ₹${OrderWriter.jsNum(x.num("rate"))}/g", color = C.Text2, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Karigar ko kya-kya diya, kahan se, pehle kaun tha */
@Composable
fun OrderKarigarBox(o: Doc, name: (String) -> String) {
    val mid = o.str("merchantId"); val st = o.str("status")
    if (mid.isBlank() || st == "pending") return
    val now = st == "in_progress" || st == "with_karigar"
    val silver = KarigarWriter.isSilverOrder(o); val dh = if (silver) "Chandi" else "Sona"
    val gross = o.num("issuedGrossWt"); val pend = o["issuedPurityPending"] == true; val est = o.num("issuedEstPurity")
    Box0((if (now) "Karigar ke paas: " else "Karigar ko diya tha: ") + name(mid).ifBlank { "Karigar" }, C.Purple) {
        if (o["assignedDate"] != null) Ln("Kab diya", Fmt.date(o["assignedDate"]))
        if (gross > 0) {
            Ln("$dh diya", Fmt.wt(gross) + " @ " + if (pend) "purity baaki" + (if (est > 0) " (andaaz ${OrderWriter.jsNum(est)}%)" else "") else o.str("issuedPurity").ifBlank { "-" })
            Ln("Fine (karigar ke khaate)", if (pend) (if (est > 0) "≈ " + Fmt.wt(gross * est / 100) else "-") else Fmt.wt(o.num("issuedFineWt")))
            Ln("Kahan se diya", OrderView.source(o))
            o.list("metalIssues").filter { it.str("merchantId").isBlank() || it.str("merchantId") == mid }.takeIf { it.size > 1 }?.forEach {
                Ln("  " + Fmt.date(it["date"]), "${Fmt.wt(it.num("gross"))} @ ${it.str("purity")}" + if (it.str("source").isNotBlank()) " (${it.str("source")})" else "") }
        } else Ln("$dh diya", "Nahi (sirf majdoori / karigar ka)")
        OrderMsg.stones(o.map("issuedStones")).takeIf { it.isNotEmpty() }?.let { Ln("Stone diye", it) }
        o.list("karigarHistory").forEach { h -> Ln("Pehle karigar", name(h.str("merchantId")).ifBlank { "Karigar" } + if (h.num("issuedGrossWt") > 0) ", ${Fmt.wt(h.num("issuedGrossWt"))} diya" else "") }
        if (o.str("karigarNote").isNotBlank()) Ln("Note", o.str("karigarNote"))
    }
}

/** Cancel hua to paisa / purana sona; aur isi order ke baaki hisse */
@Composable
fun OrderStatusInfo(o: Doc, all: List<Doc>, label: (Doc) -> String) {
    if (o.str("status") == "cancelled") Box0("Order cancel ho gaya" + if (o["cancelledAt"] != null) " • ${Fmt.date(o["cancelledAt"])}" else "", C.Red) {
        Ln("Customer ko wapas", refundText(o))
        val adv = o.num("advancePaid") + o.num("partsAdvancePaid")
        if (adv > 0) Ln("Advance mila tha", Fmt.rs(adv))
        if (o.num("oldGoldValue") > 0) Ln("Purana sona", if (o["oldGoldReturned"] == true) "Customer ko wapas" else "Dukaan me rakha")
        o.map("cancelSettle")?.let { c -> // v183
            if (c.num("charge") > 0) Ln("Cancel charge", Fmt.rs(c.num("charge")))
            if (c.num("rest") > 0) Ln(if (c.num("net") >= 0) "Khaate me jama" else "Udhari me", Fmt.rs(c.num("rest")))
        }
    }
    OrderView.parts(o, all).filter { !OrderView.isRepair(it) }.takeIf { it.isNotEmpty() }?.let { l ->
        Box0("Isi order ke aur hisse", C.Blue) { l.forEach { p -> Ln(p.str("invoiceNo"), p.list("orderItems").joinToString(", ") { it.str("category") } + " • " + label(p)) } }
    }
}

fun refundText(o: Doc): String = if (o.num("refundedAmount") > 0) Fmt.rs(o.num("refundedAmount")) + (if (o.str("refundMode").isNotBlank()) if (o.str("refundMode").contains("cash", true)) " Cash" else " Bank" else "") else "Kuch nahi"
