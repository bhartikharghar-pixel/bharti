package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Lang
import com.bharti.pro.data.QuickCash
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.QuickKhaane
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.tr
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/**
 * v96: Quick Book ki saaf dikhawat (sirf UI; hisaab QuickCash / QuickDay / QuickKhaane wahi).
 * Upar sirf Closing + Gina gaya, baaki "Aur dekho" me. Khaali khaane chhupe, ek shaant rang,
 * ek bhasha ki heading, har entry ek saaf line, rakam poore number me.
 */

private val HL = mapOf(
    "Sale" to "Bikri", "Girvi Chhudaya" to "Girvi jama (byaaj + muddal)", "Order In" to "Order advance / jama", "SaleDueRecv" to "Purani udhari aayi",
    "Repair In" to "Repair jama", "BC In" to "BC kist jama", "Vyapari Aaya" to "Vyapari / karigar se aaya", "Other In" to "Anya jama",
    "PurchaseDue" to "Vyapari udhari", "MeltIn" to "Refinery se aaya", "KarigarIn" to "Karigar se maal aaya", "JangadIn" to "Jangad aaya",
    "Purchase" to "Kharidi", "SaleDueGiven" to "Grahak udhari diya", "Girvi Diya" to "Girvi diya / naya loan", "Vyapari Diya" to "Vyapari / karigar ko diya",
    "Repair Out" to "Repair naame", "BC Out" to "BC naame", "Other Out" to "Dukaan kharch / anya", "OldGold" to "Purana sona",
    "KarigarOut" to "Karigar ko sona", "JangadOut" to "Jangad gaya", "MeltOut" to "Refinery gaya",
)
private val EN = mapOf(
    "Sale" to "Sales", "Girvi Chhudaya" to "Girvi received (interest + principal)", "Order In" to "Order advance", "SaleDueRecv" to "Old dues received",
    "Repair In" to "Repair received", "BC In" to "BC instalment", "Vyapari Aaya" to "From merchant / karigar", "Other In" to "Other in",
    "PurchaseDue" to "Merchant credit", "MeltIn" to "From refinery", "KarigarIn" to "Goods from karigar", "JangadIn" to "Jangad in",
    "Purchase" to "Purchase", "SaleDueGiven" to "Customer dues", "Girvi Diya" to "Girvi given / new loan", "Vyapari Diya" to "To merchant / karigar",
    "Repair Out" to "Repair out", "BC Out" to "BC out", "Other Out" to "Shop expense / other", "OldGold" to "Old gold",
    "KarigarOut" to "Gold to karigar", "JangadOut" to "Jangad out", "MeltOut" to "To refinery",
)

/** Khaane ka naam ek hi bhasha me (Settings ki bhasha; Hinglish default) */
fun khaanaTitle(key: String, title: String): String = when (Lang.code) {
    "hi" -> title.substringBefore(" (").trim()
    "en" -> EN[key] ?: title
    else -> HL[key] ?: title
}

/** "(₹20,000*)" ya "(₹5,000* + ₹2,000#)" → "Cash" / "Bank" / "Cash ₹5,000 + Bank ₹2,000" (* = cash, # = bank) */
fun splitLabel(split: String): String {
    val parts = split.trim().removePrefix("(").removeSuffix(")").split("+").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return ""
    val c = parts.firstOrNull { it.endsWith("*") }?.removeSuffix("*")?.trim()
    val b = parts.firstOrNull { it.endsWith("#") }?.removeSuffix("#")?.trim()
    fun rs(x: String) = if (x.startsWith("₹")) x else "₹$x"
    return when {
        c != null && b != null -> "Cash ${rs(c)} + Bank ${rs(b)}"
        c != null -> "Cash"
        b != null -> "Bank"
        else -> ""
    }
}

/** Upar ka chhota dabba: Closing + Gina gaya; "Aur dekho" se baaki */
@Composable
fun QuickTopClean(r: QuickCash.Out, fd: QuickDay.Out?, more: Boolean, onMore: () -> Unit, onLock: () -> Unit) {
    val rokad = fd?.closingCash ?: r.closeCash
    val bank = fd?.closingBank ?: r.closeBank
    Glass(Modifier.fillMaxWidth(), highlight = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Closing rokad"), color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(if (r.locked) "🔒 " + tr("Lock") else tr("Khula din"), color = if (r.locked) C.Green else C.Text3, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).press(onLock).padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Text(Fmt.rs(rokad), color = C.Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("${tr("Bank / UPI")} ${Fmt.rs(bank)}  •  ${tr("Kul")} ${Fmt.rs(rokad + bank)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
        if (fd != null) {
            val actual = if (fd.locked) fd.closeGalla else r.counted
            Spacer(Modifier.height(6.dp))
            if (actual != null) {
                val diff = actual - fd.expectedGalla
                val ok = Math.abs(diff) < 0.5
                Text("${tr("Gina gaya")} ${Fmt.rs(actual)}  •  " + when { ok -> tr("barabar") + " ✓"; diff < 0 -> "${Fmt.rs(-diff)} ${tr("kam")}"; else -> "${Fmt.rs(diff)} ${tr("zyada")}" },
                    color = if (ok) C.Green else C.Red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            } else Text("${tr("Galle me hona chahiye")} ${Fmt.rs(fd.expectedGalla)}", color = C.Text, style = MaterialTheme.typography.labelLarge)
        }
        Text(if (more) tr("Kam dikhao") + " ▴" else tr("Aur dekho") + " ▾", color = C.GoldDeep, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).press(onMore).padding(vertical = 2.dp))
    }
}

/** "Aur dekho" ka hissa: opening / jama / naame, uchina, galla, sona */
@Composable
fun QuickMoreClean(r: QuickCash.Out, fd: QuickDay.Out?) {
    Glass(Modifier.fillMaxWidth()) {
        Row3(tr("Opening"), r.openCash, r.openBank, C.Text, if (r.prevLock != null) "${tr("Lock")} ${Fmt.dateNoYear(r.prevLock)} ${tr("se")}" else null)
        Row3(tr("Jama"), r.inCash, r.inBank, C.Green, null)
        Row3(tr("Naame"), r.outCash, r.outBank, C.Red, null)
        if (fd != null) {
            Spacer(Modifier.height(6.dp))
            if (fd.closeUchinaSum > 0) {
                Text("${tr("Uchina (bahar diya)")} ${Fmt.rs(fd.closeUchinaSum)}", color = C.Text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                fd.closeUchina.forEach { u ->
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                        Text("${u["name"] ?: ""}", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Fmt.rs(anyNum(u["amount"])), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(tr("Galle me"), color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(Fmt.rs(fd.closeGalla), color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(tr("Sona (gram): opening → closing"), color = C.Text2, style = MaterialTheme.typography.labelMedium)
            Line2(tr("Net (dukaan ka stock)"), "${gram3(fd.openNet)} → ${gram3(fd.closingNet)}")
            Line2(tr("Purana sona"), "${gram3(fd.openOld)} → ${gram3(fd.closingOld)}")
            Line2(tr("Mix (langadi / fine)"), "${gram3(fd.openMix)} → ${gram3(fd.closingMix)}")
        }
    }
}

@Composable
private fun Row3(label: String, cash: Double, bank: Double, tint: Color, sub: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = C.Text, style = MaterialTheme.typography.bodyMedium)
            Text("Cash ${Fmt.rs(cash)}  •  Bank ${Fmt.rs(bank)}" + (sub?.let { "  •  $it" } ?: ""), color = C.Text3, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(Fmt.rs(cash + bank), color = tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** Jama aur Naame ke khaane: sirf entry wale, ek rang, ek saaf line */
fun LazyListScope.khaaneItemsClean(o: QuickKhaane.Out) {
    item {
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
            Row {
                Column(Modifier.weight(1f)) {
                    Text(tr("Kul Jama"), color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Text(Fmt.rs(o.sumJama), color = C.Green, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(tr("Kul Naame"), color = C.Text3, style = MaterialTheme.typography.labelSmall)
                    Text(Fmt.rs(o.sumNama), color = C.Red, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            Text(tr("Opening aur closing ke saath"), color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp))
        }
    }
    if (Math.abs(o.diff) >= 1) item {
        Text("⚠ ${tr("Jama aur Naame me")} ${Fmt.rs(Math.abs(o.diff))} ${tr("ka farak hai")} (${if (o.diff > 0) tr("Jama zyada") else tr("Naame zyada")}). ${tr("Koi entry chhooti hai ya do baar chadhi hai.")}",
            color = C.Red, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFF1F2)).padding(10.dp))
    }
    for ((side, defs) in listOf(true to QuickKhaane.JAMA, false to QuickKhaane.NAMA)) {
        val filled = defs.filter { (k, _) -> !o.logs[k].isNullOrEmpty() }
        if (filled.isEmpty()) continue
        item {
            Text(if (side) tr("Jama") else tr("Naame"), color = if (side) C.Green else C.Red, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        }
        for ((key, title) in filled) {
            val lines = o.logs[key] ?: continue
            item(key = "khc_$key") { KhaanaClean(khaanaTitle(key, title), lines, o.totals[key] ?: 0.0, side) }
        }
    }
}

@Composable
private fun KhaanaClean(title: String, lines: List<QuickKhaane.Line>, total: Double, isIn: Boolean) {
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(if (total > 0) "${lines.size} • ${Fmt.rs(total)}" else "${lines.size}", color = C.Text2, style = MaterialTheme.typography.labelLarge)
        }
        lines.forEachIndexed { i, l ->
            if (i > 0) Spacer(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(1.dp).background(C.Stroke))
            else Spacer(Modifier.height(6.dp))
            KhLineClean(l, isIn)
        }
    }
}

@Composable
private fun KhLineClean(l: QuickKhaane.Line, isIn: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(l.mid.ifBlank { l.right }, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = listOf(if (l.mid.isNotBlank()) l.right else "", l.time).filter { it.isNotBlank() }.joinToString("  •  ")
            if (sub.isNotBlank()) Text(sub, color = C.Text3, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (l.metal.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 3.dp)) {
                l.metal.forEach { m ->
                    Text(m.text.trim(), color = C.Text2, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(C.Field).padding(horizontal = 6.dp, vertical = 1.dp))
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(l.amtText, color = if (isIn) C.Green else C.Red, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val sp = splitLabel(l.split)
            if (sp.isNotBlank()) Text(sp, color = C.Text3, style = MaterialTheme.typography.labelSmall)
        }
    }
}
