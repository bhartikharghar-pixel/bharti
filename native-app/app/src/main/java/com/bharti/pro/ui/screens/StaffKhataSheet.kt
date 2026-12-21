package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StaffKhata
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private fun dShow(v: Any?): String { val d = Fmt.parse(v) ?: return v?.toString() ?: "N/A"; return d.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.ENGLISH)) }

/** Staff ka T-khaata (esalary.html openLedger) + Jama / Nama entry (saveTransaction) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffKhataSheet(e0: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val emps by remember { Repo.live("employees") }.collectAsStateWithLifecycle()
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val sp by remember { Repo.live("salary_payments") }.collectAsStateWithLifecycle()
    val e = emps.docs.firstOrNull { it.str("_docId") == e0.str("_docId") } ?: e0
    val k = StaffKhata.ledger(e, emps.docs, cf.docs, sp.docs)
    var dir by remember { mutableStateOf<String?>(null) }
    var cat by remember { mutableStateOf(StaffKhata.JAMA[0]) }
    var amt by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var note by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var days by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val salary = com.bharti.pro.data.anyNum(e["salary"])
    fun calc() { val d = days.toDoubleOrNull(); amt = if (d != null && d > 0) Math.round(salary / 30 * d).toString() else com.bharti.pro.data.OrderWriter.jsNum(salary).toString(); note = StaffKhata.salaryNote(month, d) }
    fun open(d: String) { dir = d; cat = if (d == "JAMA") StaffKhata.JAMA[0] else StaffKhata.NAMA[0]; amt = ""; note = ""; day = LocalDate.now(); days = ""; month = YearMonth.now(); err = null; if (cat.id == "Salary Accrued") note = StaffKhata.salaryNote(month, null) }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text(e.str("name"), color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${e.str("role").ifEmpty { "Staff" }} • ${e.str("phone").ifEmpty { "No Contact" }} • Joined: ${dShow(e["joinDate"])} • Salary ${Fmt.rs(salary)}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            val net = k.net
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (net >= 0) Color(0xFFFEF2F2) else Color(0xFFECFDF5)).padding(12.dp)) {
                Text(if (net >= 0) "Dena Hai (Payable)" else "Lena Hai (Advance)", color = C.Text2, style = MaterialTheme.typography.labelMedium)
                Text(Fmt.rs(Math.abs(net)), color = if (net >= 0) C.Red else C.Green, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Jama ${Fmt.rs(k.jama)} − Nama ${Fmt.rs(k.nama)}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            }
            if (!Repo.isSalesman) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FButton("+ Jama", Modifier.weight(1f), brush = C.greenBrush, textColor = Color.White) { open("JAMA") }
                FButton("− Nama", Modifier.weight(1f), brush = C.redBrush, textColor = Color.White) { open("NAMA") }
            }
            dir?.let { d ->
                Spacer(Modifier.height(10.dp))
                val cats = if (d == "JAMA") StaffKhata.JAMA else StaffKhata.NAMA
                cats.forEach { c ->
                    Row(Modifier.fillMaxWidth().press { cat = c; if (c.id == "Salary Accrued") note = StaffKhata.salaryNote(month, days.toDoubleOrNull()) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (cat == c) "● " else "○ ", color = C.Ink); Text(c.name, color = C.Text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (d == "JAMA" && cat.id == "Salary Accrued") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("◀", modifier = Modifier.press { month = month.minusMonths(1); note = StaffKhata.salaryNote(month, days.toDoubleOrNull()) }.padding(8.dp))
                        Text(month.atDay(1).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.ENGLISH)), color = C.Text, style = MaterialTheme.typography.titleSmall)
                        Text("▶", modifier = Modifier.press { month = month.plusMonths(1); note = StaffKhata.salaryNote(month, days.toDoubleOrNull()) }.padding(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) { FLabel("Kitne din (khaali = poora mahina)"); FField(days, { days = it; calc() }, "din", number = true) }
                        Text("Poori salary", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { days = ""; calc() }.padding(10.dp))
                    }
                }
                FLabel("Rakam"); FField(amt, { amt = it }, "₹", number = true, prefix = "₹")
                Spacer(Modifier.height(6.dp)); DateBtn("Tareekh", day, { day = it })
                if (cat.isCash) { Spacer(Modifier.height(6.dp)); FChips(listOf("Cash", "Bank/UPI"), mode) { mode = it }
                    Text("Ye cash book me bhi jayega.", color = C.Amber, style = MaterialTheme.typography.labelSmall) }
                Spacer(Modifier.height(6.dp)); FField(note, { note = it }, "Note")
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(8.dp))
                FButton("Save karo", busy = busy) {
                    busy = true; err = null
                    scope.launch {
                        try { StaffKhata.save(e, d, cat, amt.toDoubleOrNull() ?: 0.0, day, note.trim(), mode); android.widget.Toast.makeText(ctx, "Save ho gaya", android.widget.Toast.LENGTH_SHORT).show(); dir = null }
                        catch (x: Exception) { err = if (x is IllegalStateException) x.message else "Save nahi hua: " + Repo.friendly(x) } finally { busy = false }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("JAMA (salary chadhi / staff ne diya)", color = C.Green, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val jRows = k.rows.filter { it.jama > 0 }
            if (jRows.isEmpty()) Text("Koi Jama entry nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            jRows.forEach { r -> KRow(r, true) }
            Text("Total Jama: ${Fmt.rs(k.jama)}", color = C.Green, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
            Spacer(Modifier.height(8.dp))
            Text("NAMA (salary di / katauti)", color = C.Red, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val nRows = k.rows.filter { it.jama <= 0 && it.nama > 0 }
            if (nRows.isEmpty()) Text("Koi Nama entry nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            nRows.forEach { r -> KRow(r, false) }
            Text("Total Nama: ${Fmt.rs(k.nama)}", color = C.Red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun KRow(r: StaffKhata.Row, jama: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(r.desc, color = C.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text("${dShow(r.date)} • ${r.cat}", color = C.Text3, style = MaterialTheme.typography.labelSmall)
            Text(if (r.isCash) "Cashbook: ${r.mode}" else "Journal (cash nahi)", color = if (r.isCash) Color(0xFF0284C7) else Color(0xFFB45309), style = MaterialTheme.typography.labelSmall)
        }
        Text((if (jama) "+ " else "- ") + Fmt.rs(if (jama) r.jama else r.nama), color = if (jama) C.Green else C.Red, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}
