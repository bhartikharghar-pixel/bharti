package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.StaffWriter
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

/** esalary.html "Add Staff Member" / "Edit Profile" */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffFormSheet(edit: Doc?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(edit?.str("name") ?: "") }
    var phone by remember { mutableStateOf(edit?.str("phone") ?: "") }
    var role by remember { mutableStateOf(edit?.str("role") ?: "") }
    var join by remember { mutableStateOf(edit?.str("joinDate")?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: LocalDate.now()) }
    var salary by remember { mutableStateOf(edit?.num("salary")?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var active by remember { mutableStateOf(edit?.str("status") != "inactive") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text(if (edit == null) "Naya staff" else "Staff ki details badlo", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            FField(name, { name = it }, "Naam")
            Spacer(Modifier.height(8.dp))
            FField(phone, { phone = it.filter { c -> c.isDigit() }.take(10) }, "Mobile", digitsOnly = true)
            Spacer(Modifier.height(8.dp))
            FField(role, { role = it }, "Kaam (jaise Manager)")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Mahine ki salary"); FField(salary, { salary = it }, "₹", number = true, prefix = "₹") }
                Column(Modifier.weight(1f)) { DateBtn("Join kiya", join, { join = it }) }
            }
            Spacer(Modifier.height(8.dp))
            FChips(listOf("Chalu", "Band (inactive)"), if (active) "Chalu" else "Band (inactive)") { active = it == "Chalu" }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Save karo", busy = busy) {
                err = null; busy = true
                scope.launch {
                    try {
                        StaffWriter.save(edit?.str("_docId")?.ifEmpty { null } ?: edit?.str("id"), name, phone, role, join, salary.toDoubleOrNull() ?: 0.0, if (active) "active" else "inactive")
                        android.widget.Toast.makeText(ctx, if (edit == null) "Naya staff jud gaya" else "Details badal gayi", android.widget.Toast.LENGTH_SHORT).show()
                        onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** Staff dabao: salary / advance do, chhutti katao, details badlo */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffActionsSheet(e: Doc, onPay: () -> Unit, onEdit: () -> Unit, onClose: () -> Unit, onKhata: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val salary = e.num("salary")
    var leave by remember { mutableStateOf(false) }
    var days by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text(e.str("name"), color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Salary ${Fmt.rs(salary)}" + (if (e.str("role").isNotBlank()) " • ${e.str("role")}" else "") + (if (e.str("phone").isNotBlank()) " • ${e.str("phone")}" else ""),
                color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            FButton("Salary / advance do") { onPay() }
            Spacer(Modifier.height(8.dp))
            FButton("Chhutti / penalty katao", brush = SolidColor(C.Field), textColor = C.Ink) { leave = true }
            Spacer(Modifier.height(8.dp))
            FButton("Details badlo", brush = SolidColor(C.Field), textColor = C.Ink) { onEdit() }
            if (onKhata != null) { Spacer(Modifier.height(8.dp)); FButton("📒 T-khaata / salary chadhao / staff jama", brush = SolidColor(C.Field), textColor = C.Ink) { onKhata() } }
            if (leave) {
                Spacer(Modifier.height(12.dp))
                Text("Chhutti ki katauti khaate me NAMA hoti hai, cash book par asar nahi.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        FLabel("Kitne din")
                        FField(days, { v -> days = v; v.toDoubleOrNull()?.takeIf { it > 0 && salary > 0 }?.let { amt = Math.round(salary / 30 * it).toString(); note = "Chhutti $v din" } }, "din", number = true)
                    }
                    Column(Modifier.weight(1f)) { FLabel("Rakam"); FField(amt, { amt = it }, "₹", number = true, prefix = "₹") }
                }
                Spacer(Modifier.height(8.dp))
                DateBtn("Tareekh", day, { day = it })
                Spacer(Modifier.height(8.dp))
                FField(note, { note = it }, "Note")
                Spacer(Modifier.height(8.dp))
                FButton("Katauti save karo", busy = busy) {
                    err = null; busy = true
                    scope.launch {
                        try {
                            StaffWriter.leaveDeduction(e.str("_docId").ifEmpty { e.str("id") }, amt.toDoubleOrNull() ?: 0.0, day, note.trim())
                            android.widget.Toast.makeText(ctx, "Katauti jud gayi", android.widget.Toast.LENGTH_SHORT).show()
                            onClose()
                        } catch (x: Exception) { err = if (x is IllegalStateException) x.message else "Save nahi hua: " + Repo.friendly(x) } finally { busy = false }
                    }
                }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(20.dp))
        }
    }
}
