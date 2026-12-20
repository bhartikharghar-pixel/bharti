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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.MilanWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.QuickKhaane
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** quick.html BJ_SEC_COL jaisa rang (khaane ka naam) */
private val COL = mapOf(
    "Sale" to Color(0xFFB45309), "Girvi Chhudaya" to Color(0xFF7C3AED), "Girvi Diya" to Color(0xFF7C3AED), "Order In" to Color(0xFF1D4ED8),
    "SaleDueRecv" to Color(0xFF0F766E), "SaleDueGiven" to Color(0xFFC2410C), "Repair In" to Color(0xFF0E7490), "Repair Out" to Color(0xFF0E7490),
    "BC In" to Color(0xFFBE185D), "BC Out" to Color(0xFFBE185D), "Vyapari Aaya" to Color(0xFF4338CA), "Vyapari Diya" to Color(0xFF4338CA),
    "Purchase" to Color(0xFF9A3412), "OldGold" to Color(0xFF6B21A8), "Other In" to Color(0xFF15803D), "Other Out" to Color(0xFFB91C1C),
)

/** Khaane ka hisaab (QuickKhaane) — Quick Book ke saare collection padh kar */
@Composable
fun rememberQuickKhaane(dayS: String, full: QuickDay.Out?, lists: MilanWriter.Lists, rates: Any?, gCats: Any?, sCats: Any?): QuickKhaane.Out? {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val schemes by remember { Repo.live("schemes") }.collectAsStateWithLifecycle()
    val jangads by remember { Repo.live("jangads") }.collectAsStateWithLifecycle()
    val merchants by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val out by produceState<QuickKhaane.Out?>(null, full, loans.docs, schemes.docs, jangads.docs, merchants.docs, rates, gCats, sCats, dayS) {
        val f = full ?: run { value = null; return@produceState }
        if (loans.loading || merchants.loading) return@produceState
        value = withContext(Dispatchers.Default) {
            @Suppress("UNCHECKED_CAST")
            val cs = ((rates as? Map<String, Any?>)?.get("customSilverPurities") as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
            QuickKhaane.compute(QuickKhaane.In(lists.cashflow, lists.sales, lists.purchases, lists.oldGold, lists.mPayments, lists.orders, loans.docs, schemes.docs,
                jangads.docs, lists.customers, merchants.docs, QuickDay.ctx(rates, gCats, sCats), cs), dayS, f.openingTotal, f.closingCash + f.closingBank)
        }
    }
    return out
}

/** Jama aur Naame ke khaane, website ke kram me; khaali auto-khaane chhupe */
fun LazyListScope.khaaneItems(o: QuickKhaane.Out, open: MutableMap<String, Boolean>) {
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glass(Modifier.weight(1f)) {
                Text("KUL JAMA", color = C.Text3, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text("₹" + QuickDay.fmtNum(o.sumJama), color = C.Green, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("opening ke saath", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }
            Glass(Modifier.weight(1f)) {
                Text("KUL NAAME", color = C.Text3, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text("₹" + QuickDay.fmtNum(o.sumNama), color = C.Red, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("closing ke saath", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (Math.abs(o.diff) >= 1) item {
        Text("⚠ Jama aur Naame me ₹${QuickDay.fmtNum(Math.abs(o.diff))} ka farak hai (${if (o.diff > 0) "Jama zyada" else "Naame zyada"}) — koi entry chhooti hai ya do baar chadhi hai, jaanchein.",
            color = C.Red, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFF1F2)).padding(10.dp))
    }
    for ((side, defs) in listOf(true to QuickKhaane.JAMA, false to QuickKhaane.NAMA)) {
        item { Text(if (side) "जमा (JAMA)" else "नामे (NAAME)", color = if (side) C.Green else C.Red, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp)) }
        for ((key, title) in defs) {
            val lines = o.logs[key] ?: continue
            if (lines.isEmpty() && key in QuickKhaane.AUTO) continue
            item(key = "kh_$key") { KhaanaCard(key, title, lines, o.totals[key] ?: 0.0, side, open) }
        }
    }
}

@Composable
private fun KhaanaCard(key: String, title: String, lines: List<QuickKhaane.Line>, total: Double, isIn: Boolean, open: MutableMap<String, Boolean>) {
    val col = COL[key] ?: if (isIn) C.Green else C.Red
    val shown = open[key] ?: lines.isNotEmpty()
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().press { open[key] = !shown }, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = col, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (lines.isNotEmpty()) Text((if (total > 0) "${lines.size} · ₹${QuickDay.fmtNum(total)}" else "${lines.size}"), color = C.Text2, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            else Text("—", color = C.Text3, style = MaterialTheme.typography.labelLarge)
        }
        if (shown) {
            if (lines.isEmpty()) Text("Aaj koi entry nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            lines.forEach { l -> KhLine(l, isIn) }
        }
    }
}

@Composable
private fun KhLine(l: QuickKhaane.Line, isIn: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(110.dp)) {
            Text(l.amtText, color = if (isIn) C.Green else C.Red, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (l.split.isNotEmpty()) Text(l.split, color = C.Text3, style = MaterialTheme.typography.labelSmall)
            if (l.time.isNotEmpty()) Text(l.time, color = C.Text3, style = MaterialTheme.typography.labelSmall)
        }
        Column(Modifier.weight(1f)) {
            Text(l.mid, color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            if (l.right.isNotEmpty()) Text(l.right, color = C.Text2, style = MaterialTheme.typography.labelSmall)
            if (l.metal.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
                l.metal.forEach { m ->
                    Text(m.text.trim(), color = if (m.v > 0) Color(0xFF1565C0) else Color(0xFFC62828), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (m.v > 0) Color(0xFFE3F2FD) else Color(0xFFFFEBEE)).padding(horizontal = 5.dp, vertical = 1.dp))
                }
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}
