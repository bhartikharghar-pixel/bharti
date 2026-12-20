package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SalesmanWriter
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** Naya salesman (settings.html smAdd): naam, mobile, password — malik khud bharta hai */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSalesmanSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var mob by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var askReuse by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    fun go(reuse: Boolean) {
        busy = true; err = null
        scope.launch {
            try { SalesmanWriter.add(ctx.applicationContext, name, mob, pass, reuse); done = "✅ Salesman ban gaya: ${name.trim()}\n\nLogin: mobile ${mob.filter { it.isDigit() }}\nPassword: jo aapne likha" + if (reuse) " (purana password hi chalega)" else "" + "\n\nYe salesman ko bata do." }
            catch (e: SalesmanWriter.Exists) { askReuse = true }
            catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Salesman nahi bana: " + Repo.friendly(e) } finally { busy = false }
        }
    }
    if (askReuse) AlertDialog(onDismissRequest = { askReuse = false },
        confirmButton = { TextButton({ askReuse = false; go(true) }) { Text("Haan, chalu karo", color = C.Ink) } },
        dismissButton = { TextButton({ askReuse = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("Login pehle se bana hai") },
        text = { Text("Is mobile ka login pehle se bana hua hai (shayad pehle hataya tha).\n\nIse dobara CHALU kar dein? Password wahi purana rahega, naya password nahi lagega.") }, containerColor = C.Card)
    done?.let { m -> AlertDialog(onDismissRequest = { done = null; onClose() }, confirmButton = { TextButton({ done = null; onClose() }) { Text("Theek hai", color = C.Ink) } }, text = { Text(m) }, containerColor = C.Card) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding()) {
            Text("Naya salesman", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Salesman sirf Bill aur Girvi kar sakta hai", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            FField(name, { name = it }, "Naam")
            Spacer(Modifier.height(8.dp))
            FField(mob, { mob = it.filter { c -> c.isDigit() }.take(10) }, "Mobile (10 ank) — yahi login hoga", digitsOnly = true)
            Spacer(Modifier.height(8.dp))
            FField(pass, { pass = it }, "Password (kam se kam 6 akshar)", password = true)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Salesman banao", busy = busy) { go(false) }
        }
    }
}
