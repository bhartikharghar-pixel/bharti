package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.LoanTools
import com.bharti.pro.data.Repo
import com.bharti.pro.data.num
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/**
 * v179 (malik ki haan 28 Dec): grahak ki Sale udhari Girvi page par upar aur Jama / Chhudao me.
 * Sirf dikhana: girvi ka hisaab / Record payment wahi, udhari kahin nahi judti.
 * Rakam wahi jo neeche "Sale udhari (Due)" (LoanToolsUi CustDueBox) me hai: LoanTools.dueBills.
 */
class SaleDue(val total: Double, val bills: Int) { val shown get() = Math.round(total) > 0 }

@Composable
fun rememberSaleDue(custId: String): SaleDue {
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    return remember(sales.docs, custId) {
        if (custId.isEmpty()) SaleDue(0.0, 0)
        else LoanTools.dueBills(custId, sales.docs).let { b -> SaleDue(b.sumOf { it.num("pendingAmount") }, b.size) }
    }
}

/** Dues & Deposit khulte hi is grahak ka khata (Girvi page ka "Dekho →") */
object KhataOpen { val id = mutableStateOf<String?>(null) }

private val Edge = RoundedCornerShape(16.dp)

/** Girvi page: "AAJ KUL LENA HAI" ke neeche laal dabba */
@Composable
fun GirviDueBanner(due: SaleDue, onDekho: () -> Unit) {
    if (!due.shown) return
    Row(
        Modifier.fillMaxWidth().clip(Edge).background(C.RedSoft).border(1.dp, C.Red.copy(alpha = 0.22f), Edge)
            .press(onDekho).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(C.Red.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.WarningAmber, null, tint = C.Red, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("SALE UDHARI BAAKI", color = C.Red.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Text(Fmt.rs(Math.round(due.total).toDouble()), color = C.Red, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${due.bills} bill baaki • girvi me nahi juda", color = C.Text2, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        Text("Dekho →", color = C.Red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).border(1.dp, C.Red.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .press(onDekho).padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

/** Jama / Chhudao: "Kul baaki • Byaaj baaki" ke neeche chhoti yaad */
@Composable
fun GirviDueNote(custId: String) {
    val due = rememberSaleDue(custId)
    if (!due.shown) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.RedSoft).border(1.dp, C.Red.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.WarningAmber, null, tint = C.Red, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Is grahak ki ${Fmt.rs(Math.round(due.total).toDouble())} Sale Udhari bhi baaki hai", color = C.Red,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 1.dp))
    }
}
