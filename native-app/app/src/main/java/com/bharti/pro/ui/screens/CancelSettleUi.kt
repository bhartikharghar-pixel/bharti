package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.CancelWriter
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.KarigarWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.bGet
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/* v183 (malik ki haan 30 Dec 2026): order cancel ka hisaab. Website orders.html cOgBox / cSettleCalc hubahu. */

private const val W_RET = "Grahak ko wapas diya"
private const val W_KEEP = "Dukaan ne rakha, paisa denge"

@Composable
fun CancelSettleBox(st: CancelWriter.Settle, way: String, onWay: (String) -> Unit, price: String, onPrice: (String) -> Unit, showGiven: Boolean, given: String, onGiven: (String) -> Unit,
                    charge: String, onCharge: (String) -> Unit, chargeHint: String, cash: String, onCash: (String) -> Unit, upi: String, onUpi: (String) -> Unit) {
    if (st.ogOrder > 0) {
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF3E0)).padding(12.dp)) {
            Text("Purane maal ka kya kiya?", color = C.Ink, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            FChips(listOf(W_RET, W_KEEP), when (way) { "return" -> W_RET; "keep" -> W_KEEP; else -> "" }) { onWay(if (it == W_KEEP) "keep" else "return") }
            if (way == "keep") {
                Spacer(Modifier.height(6.dp))
                Text("Order ke din: ${Fmt.rs(st.ogOrder)} · Aaj ke bhav se: ${if (st.ogToday > 0) Fmt.rs(st.ogToday) else "bhav nahi mila"}\nKam wala bhara hai, badal sakte ho.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                FLabel("Purane maal ka daam"); FField(price, onPrice, "0", number = true, prefix = "₹")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Field).padding(12.dp)) {
        if (showGiven) {
            FLabel("Grahak ko pehle diya"); FField(given, onGiven, "0", number = true, prefix = "₹")
            Text("Bill ke waqt diya tha. Grahak ne lauta diya ho to 0 karo.", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(6.dp))
        }
        FLabel("Cancel charge"); FField(charge, onCharge, "0", number = true, prefix = "₹")
        if (chargeHint.isNotEmpty()) Text(chargeHint, color = C.Text3, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(6.dp))
        if (st.ogPrice > 0) L("Purane maal ka", "+" + Fmt.rs(st.ogPrice))
        if (st.adv > 0) L("Advance mila tha", "+" + Fmt.rs(st.adv))
        if (st.given > 0) L("Pehle diya", "−" + Fmt.rs(st.given))
        if (st.charge > 0) L("Cancel charge", "−" + Fmt.rs(st.charge))
        if (way == "") { Text("Pehle upar chuno: purane maal ka kya kiya?", color = C.Red, style = MaterialTheme.typography.bodySmall); return@Column }
        L(if (st.net == 0.0) "Hisaab barabar" else if (st.dena) "Grahak ko DENA" else "Grahak se LENA", Fmt.rs(Math.abs(st.net)), if (st.dena) C.Red else C.Green)
        if (st.net != 0.0) {
            val full = Math.round(Math.abs(st.net)).toString(); val w = if (st.dena) "diya" else "liya"
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Cash $w"); FField(cash, onCash, "0", number = true, prefix = "₹")
                    Text("Poora Cash", color = C.Blue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { onCash(full); onUpi("") }.padding(vertical = 6.dp)) }
                Column(Modifier.weight(1f)) { FLabel("UPI $w"); FField(upi, onUpi, "0", number = true, prefix = "₹")
                    Text("Poora UPI", color = C.Blue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.press { onUpi(full); onCash("") }.padding(vertical = 6.dp)) }
            }
            Text(if (st.rest < 0) "${Fmt.rs(-st.rest)} zyada likha hai" else if (st.rest == 0.0) "✓ Poora ho gaya" else if (st.dena) "Khaate me jama rahega: ${Fmt.rs(st.rest)}" else "Udhari me jayega: ${Fmt.rs(st.rest)}",
                color = if (st.rest < 0) C.Red else if (st.rest == 0.0) C.Green else C.Blue, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun L(l: String, r: String, color: Color? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(l, color = color ?: C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(r, color = color ?: C.Ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** Cancel se pehle ka sawaal; sona gal chuka ho (box me kam) to chetavani bhi */
suspend fun cancelSummary(o: Doc, s: CancelWriter.Settle, rates: Map<String, Any?>): String {
    val l = ArrayList<String>()
    if (s.ogOrder > 0) l += if (s.way == "keep") "Purana maal dukaan ne ${Fmt.rs(s.ogPrice)} me rakha" else "Purana maal grahak ko wapas"
    if (s.charge > 0) l += "Cancel charge ${Fmt.rs(s.charge)}"
    val w = if (s.dena) "diya" else "liya"
    if (s.cash > 0) l += "${Fmt.rs(s.cash)} Cash $w"
    if (s.upi > 0) l += "${Fmt.rs(s.upi)} UPI $w"
    if (s.rest > 0) l += if (s.dena) "${Fmt.rs(s.rest)} abhi NAHI diya, khaate me jama rahega" else "${Fmt.rs(s.rest)} grahak ki udhari me"
    var warn = ""
    if (s.way == "return" && o.list("oldGoldItems").none { it.str("metal") == "Silver" }) try {
        suspend fun all(c: String) = Repo.db.collection(c).bGet().documents.mapNotNull { it.data }
        val have = KarigarWriter.oldGoldBox(all("sales"), all("orders"), all("old_gold"), rates); val need = QuickDay.pf(o["oldGoldNet"])
        if (need - have > 0.005) warn = "⚠️ Purane sone ke box me abhi sirf ${String.format(java.util.Locale.US, "%.3f", have)} g hai, is grahak ka ${String.format(java.util.Locale.US, "%.3f", need)} g tha. Shayad gal chuka hai. Paisa dena hai to Nahi dabao aur \"$W_KEEP\" chuno.\n\n"
    } catch (_: Exception) {}
    return warn + if (l.isEmpty()) "Koi paisa len-den nahi." else l.joinToString("\n") { "• $it" }
}
