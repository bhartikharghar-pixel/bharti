package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.tr
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/**
 * v97: website ke bottom-nav.js jaisa "Jama | Naame: har page par".
 * Neeche ki menu patti ke dono kono se nikalte tab (baayein hara Jama, daayein laal Naame);
 * dabane par chhoti list (MONEY.IN / MONEY.OUT hubahu), phir wahi Paisa aaya / gaya (MoneySheet).
 * Likhte waqt (keyboard khula) chhup jaate hain.
 */
private data class MItem(val id: String, val icon: String, val t: String, val s: String, val reason: String?)

private val MONEY_IN = listOf(
    MItem("customer_in", "👤", "Customer", "Udhari, advance", "Customer Udhari"),
    MItem("merchant_in", "🚚", "Vyapari", "Vyapari se aaya", "Vyapari se"),
    MItem("quick_sale", "⚡", "Quick Sale", "Bina bill ki bikri", null),
    MItem("girvi_jama", "💍", "Girvi jama", "Byaaj / muddal", null),
    MItem("bank_withdraw", "🏦", "Bank se nikala", "Galle me aaya", "Bank se nikala"),
    MItem("other_in", "🪙", "Other aamdani", "Dukaan ki kamai", "Others"),
    MItem("others_in", "✏️", "Kuch aur", "Amanat, narration", "Others"),
)
private val MONEY_OUT = listOf(
    MItem("expense_out", "🧾", "Kharcha", "Dukaan ka kharcha", "Kharcha"),
    MItem("merchant_out", "🚚", "Vyapari", "Vyapari ko diya", "Vyapari ko"),
    MItem("employee_out", "👔", "Staff / salary", "Karmchari", "Staff Salary"),
    MItem("customer_out", "🤲", "Customer", "Udhari / wapas", "Customer Udhari Diya"),
    MItem("bank_deposit", "🐷", "Bank me jama", "Galle se bank", "Bank me jama"),
    MItem("others_out", "✏️", "Kuch aur", "Amanat wapas, narration", "Others"),
)

/** v120: neeche ki patti ke theek upar do bade button (pehle kono se nikalte chhote tab the) */
@Composable
fun MoneyBar(nav: Nav, onGirvi: () -> Unit) {
    var sheetDir by remember { mutableStateOf<Boolean?>(null) }
    var form by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var quickSale by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    if (!typing) Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigBtn(Modifier.weight(1f), "+ " + tr("Jama"), C.Jama) { sheetDir = true }
        BigBtn(Modifier.weight(1f), "− " + tr("Naame"), C.Naame) { sheetDir = false }
    }
    if (quickSale) QuickSaleSheet(java.time.LocalDate.now().toString(), nav) { quickSale = false }
    sheetDir?.let { d ->
        MoneyChooser(d, onDir = { sheetDir = it }, onClose = { sheetDir = null }) { item ->
            sheetDir = null
            if (item.id == "quick_sale") scope.launch {
                val lk = try { com.bharti.pro.data.Writer.checkLock(java.time.LocalDate.now()) } catch (_: Exception) { null }
                if (lk != null) android.widget.Toast.makeText(ctx, "Aaj ka din lock hai. Quick Book me Unlock karke Quick Sale karein.", android.widget.Toast.LENGTH_LONG).show() else quickSale = true
            } else if (item.reason == null) {
                android.widget.Toast.makeText(ctx, tr("Girvi me grahak ki girvi kholo, phir Jama dabao"), android.widget.Toast.LENGTH_LONG).show()
                onGirvi()
            } else form = d to item.reason
        }
    }
    form?.let { (d, r) -> MoneySheet(d, nav, preReason = r) { form = null } }
}

@Composable
private fun BigBtn(m: Modifier, label: String, bg: Color, onClick: () -> Unit) {
    Box(m.height(48.dp).clip(RoundedCornerShape(14.dp)).background(bg).press(onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoneyChooser(dirIn: Boolean, onDir: (Boolean) -> Unit, onClose: () -> Unit, onPick: (MItem) -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 18.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (dirIn) tr("Paisa aaya (Jama)") else tr("Paisa gaya (Naame)"), color = C.Ink, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Seg2(tr("Jama"), dirIn, Color(0xFF15803D)) { onDir(true) }
                Spacer(Modifier.padding(start = 6.dp))
                Seg2(tr("Naame"), !dirIn, Color(0xFFB91C1C)) { onDir(false) }
            }
            Spacer(Modifier.height(12.dp))
            val list = if (dirIn) MONEY_IN else MONEY_OUT
            list.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { m ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(C.Field).border(1.dp, C.Stroke, RoundedCornerShape(14.dp))
                                .press { onPick(m) }.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(m.icon + "  " + tr(m.t), color = C.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(tr(m.s), color = C.Text3, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Seg2(label: String, on: Boolean, col: Color, onClick: () -> Unit) {
    Text(label, color = if (on) Color.White else col, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) col else col.copy(alpha = 0.1f)).press(onClick).padding(horizontal = 12.dp, vertical = 6.dp))
}
