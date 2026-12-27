package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.PayCut
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** v172: vyapari payment me "Isi waqt bhav kaato" (website merchants.html payCutGroup jaisa) */
class PayCutState {
    var on by mutableStateOf(false)
    var rate by mutableStateOf("")
    var p995 by mutableStateOf(true)
    /** null = bhav nahi kaatna */
    fun cut(): PayCut.Cut? = if (on) PayCut.Cut(rate.toDoubleOrNull() ?: 0.0, p995) else null
    fun calc(amt: Double, silver: Boolean) = PayCut.calc(amt, rate.toDoubleOrNull() ?: 0.0, p995, silver)
}

private fun s3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)

@Composable
fun PayCutBox(st: PayCutState, amt: Double, silver: Boolean) {
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST")
    val rates = (ratesV as? Map<String, Any?>) ?: emptyMap()
    fun turn(v: Boolean) { st.on = v; if (v && st.rate.isBlank()) st.rate = PayCut.autoRate(silver, st.p995, rates) }
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color(0xFFFFFBEB)).border(1.dp, Color(0xFFFCD34D), shape).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(st.on, { turn(it) })
            Column(Modifier.weight(1f).press { turn(!st.on) }) {
                Text("🔄 Isi waqt bhav kaato", color = Color(0xFF92400E), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("ye paisa ${if (silver) "chaandi" else "sone"} me badlo", color = Color(0xFFA16207), style = MaterialTheme.typography.labelSmall)
            }
        }
        if (st.on) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FField(st.rate, { st.rate = it }, "Bhav ₹/g", Modifier.weight(1f), number = true, prefix = "₹")
                if (!silver) Column(Modifier.weight(1f)) { FChips(listOf("99.5", "Pure"), if (st.p995) "99.5" else "Pure") { st.p995 = it == "99.5" } }
            }
            val c = st.calc(amt, silver)
            Spacer(Modifier.height(6.dp))
            if (c.rate <= 0) Text("Bhav daalo", color = C.Red, style = MaterialTheme.typography.labelMedium)
            else {
                Text("${Fmt.rs(c.amt)} ÷ ₹${PayCut.js(c.rate)}${if (c.basis == "99.5") " (99.5)" else ""} = ${s3(c.fine)} g fine ${if (silver) "Chandi" else "Sona"}",
                    color = Color(0xFF92400E), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (c.basis == "99.5") Text("(= ${s3(c.at995)} g @ 99.5 · khaate me fine 99.9 me judta hai)", color = Color(0xFFA16207), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** "Iske baad" line (merchants.html payPreview jaisa): khaate ka saved baaki + ye entry. >0 = Dena, <0 = Lena */
fun payAfterLine(m: Doc, dir: String, cashAmt: Double, fixedCash: Double, metal: String, metalFine: Double, cutFine: Double): String {
    val mult = if (dir == "OUT") -1 else 1
    val c = QuickDay.pf(m["balance"]) + (cashAmt + fixedCash) * mult - (if (cutFine > 0) Math.round(cashAmt).toDouble() * mult else 0.0)
    var g = QuickDay.pf(m["goldBalance"]); var s = QuickDay.pf(m["silverBalance"])
    val dm = (metalFine + cutFine) * mult
    if (metal == "Silver") s += dm else g += dm
    fun cf(v: Double) = if (Math.abs(v) < 0.5) "₹0 Saaf" else "${Fmt.rs(Math.abs(v))} ${if (v > 0) "Dena" else "Lena"}"
    fun mf(v: Double) = if (Math.abs(v) < 0.0005) "0.000 g Saaf" else "${s3(Math.abs(v))} g ${if (v > 0) "Dena" else "Lena"}"
    val cat = m["category"]?.toString()?.ifEmpty { null } ?: "Both"
    return listOfNotNull(cf(c), if (cat != "Silver") "Sona ${mf(g)}" else null, if (cat != "Gold") "Chandi ${mf(s)}" else null).joinToString(" · ")
}
