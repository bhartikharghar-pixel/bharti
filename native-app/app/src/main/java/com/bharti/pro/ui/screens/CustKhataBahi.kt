package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.CustKhata
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C

/** v178: Dues & Deposit "Jama-Nama" look — grahak ka khata Girvi ke Jama | Nama bahi jaisa (LoanKhataUi ke BahiRow / BahiHead).
 *  Baayein JAMA (paisa mila, advance, deposit), daayein NAMA (bill baaki, udhari diya), dono purane pehle; neeche KUL HISAB.
 *  [rows] = CustKhata.ledger, purani clear wali pehle hi hata kar. Sirf dikhana, koi likhai nahi. */
@Composable
fun CustKhataBahi(k: CustKhata.K, rows: List<CustKhata.Row>) {
    val jama = rows.filter { it.jama != 0.0 }
    val nama = rows.filter { it.nama != 0.0 }
    val tJ = jama.sumOf { it.jama }; val tN = nama.sumOf { it.nama }; val net = tJ - tN
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(C.Card).border(1.dp, BahiNavy).padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val mob = k.c.str("mobile")
            Text(k.c.str("name") + if (mob.isNotBlank()) " ($mob)" else "", color = BahiNavy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Hisab Date: ${Fmt.date(java.time.LocalDate.now())}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Text("जमा-नामा खाता", color = BahiNavy, style = MaterialTheme.typography.labelLarge)
        }
        if (rows.isEmpty()) {
            Text("Koi entry nahi hai.", color = C.Text2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp))
            return@Column
        }
        BahiRow(jama = { BahiHead("JAMA", "Paisa mila / advance") }, nama = { BahiHead("NAMA", "Bill baaki / udhari") }, jw = 1f)
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(BahiLal))
        for (i in 0 until maxOf(jama.size, nama.size)) {
            BahiRow(jama = { jama.getOrNull(i)?.let { Side(it, it.jama, C.Jama) } }, nama = { nama.getOrNull(i)?.let { Side(it, it.nama, BahiLal) } }, jw = 1f)
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(BahiLal))
        BahiRow(jama = { BahiBold("Kul jama"); BahiBold(Fmt.rs(tJ), C.Jama) }, nama = { BahiBold("Kul nama"); BahiBold(Fmt.rs(tN), BahiLal) }, jw = 1f)
        Column(Modifier.fillMaxWidth().padding(top = 10.dp).background(C.Card).border(1.5.dp, BahiLal).padding(3.dp).border(1.dp, BahiNavy).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("KUL HISAB", color = BahiNavy, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            BahiLine("Kul nama", Fmt.rs(tN)); BahiLine("Kul jama", "− " + Fmt.rs(tJ), C.Jama)
            if (net < -0.5) BahiLine("Kul lena", Fmt.rs(-net), BahiLal, true)
            else if (net > 0.5) BahiLine("Kul dena (advance)", Fmt.rs(net), C.Green, true)
            else BahiLine("Barabar", "₹0", C.Text, true)
        }
    }
}

@Composable
private fun Side(r: CustKhata.Row, amt: Double, c: androidx.compose.ui.graphics.Color) {
    BahiBold(Fmt.rs(amt), c)
    BahiSmall(r.text, lines = 2)
    BahiSmall((if (r.t > 0) Fmt.date(java.time.Instant.ofEpochMilli(r.t).toString()) else "-") + if (r.note.isNotBlank()) " • ${r.note}" else "", lines = 2)
}
