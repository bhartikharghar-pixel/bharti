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
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.MerchantWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** Naya vyapari (merchants.html Add Party): naam, Hindi naam, mobile, GSTIN, prakar, opening paisa / sona / chaandi */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMerchantSheet(nav: Nav, onClose: () -> Unit, onCreated: ((id: String, name: String) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }; var nameHi by remember { mutableStateOf("") }
    var mob by remember { mutableStateOf("") }; var gstin by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Both") }
    var bal by remember { mutableStateOf("") }; var balSide by remember { mutableStateOf("Dena") }
    var gold by remember { mutableStateOf("") }; var goldSide by remember { mutableStateOf("Dena") }
    var silver by remember { mutableStateOf("") }; var silverSide by remember { mutableStateOf("Dena") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<String?>(null) }

    fun sv(v: String, side: String) = (v.toDoubleOrNull() ?: 0.0).let { if (side == "Lena") -it else it }
    fun go(force: Boolean) {
        busy = true; err = null
        scope.launch {
            try {
                val id = MerchantWriter.save(MerchantWriter.In(name, nameHi, mob, gstin, cat, sv(bal, balSide), sv(gold, goldSide), sv(silver, silverSide)), force)
                android.widget.Toast.makeText(ctx, "Vyapari ban gaya: ${name.trim()}", android.widget.Toast.LENGTH_SHORT).show()
                onClose(); if (onCreated != null) onCreated(id, name.trim()) else nav.go("merchant/$id")
            } catch (d: MerchantWriter.Dup) {
                if (d.kind == "ask") ask = "\"${name.trim()}\" naam ka vyapari pehle se hai, par uska mobile alag hai.\nKya ye koi doosra vyapari hai?"
                else if (d.names.size == 1 && d.docId != null) {
                    android.widget.Toast.makeText(ctx, "\"${d.names[0]}\" pehle se hai, naya khata nahi banaya. Usi ka khata khol rahe hain.", android.widget.Toast.LENGTH_LONG).show()
                    onClose(); nav.go("merchant/${d.docId}")
                } else err = "\"${name.trim()}\" naam ke ${d.names.size} vyapari pehle se hain, naya nahi banaya. List me se sahi wala chuno."
            } catch (e: Exception) {
                err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e)
            } finally { busy = false }
        }
    }
    ask?.let { q ->
        AlertDialog(onDismissRequest = { ask = null },
            confirmButton = { TextButton({ ask = null; go(true) }) { Text("Haan, naya khata", color = C.Ink) } },
            dismissButton = { TextButton({ ask = null }) { Text("Ruko", color = C.Red) } },
            title = { Text("Pakka?") }, text = { Text(q) }, containerColor = C.Card)
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Naya vyapari / karigar", color = C.Text, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            FLabel("Naam"); FField(name, { name = it }, "Vyapari / karigar ka poora naam")
            Spacer(Modifier.height(8.dp))
            FLabel("Hindi naam (Quick ke print me yahi chhapega)"); FField(nameHi, { nameHi = it }, "Zaroori nahi")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Mobile"); FField(mob, { mob = it }, "Mobile number", digitsOnly = true) }
                Column(Modifier.weight(1f)) { FLabel("GSTIN (zaroori nahi)"); FField(gstin, { gstin = it.uppercase().take(15) }, "27ABCDE1234F1Z5") }
            }
            Spacer(Modifier.height(10.dp))
            FLabel("Prakar")
            FChips(listOf("Dono", "Sirf Sona", "Sirf Chaandi"), when (cat) { "Gold" -> "Sirf Sona"; "Silver" -> "Sirf Chaandi"; else -> "Dono" }) {
                cat = when (it) { "Sirf Sona" -> "Gold"; "Sirf Chaandi" -> "Silver"; else -> "Both" }
            }
            Spacer(Modifier.height(12.dp))
            Text("Purana baaki (opening)", color = C.Text2, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            FLabel("Paisa (₹)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField(bal, { bal = it }, "0", Modifier.weight(1f), number = true, prefix = "₹")
                Column(Modifier.weight(1f)) { FChips(listOf("Dena", "Lena"), balSide) { balSide = it } }
            }
            if (cat != "Silver") {
                Spacer(Modifier.height(8.dp)); FLabel("Sona (g)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(gold, { gold = it }, "0.000", Modifier.weight(1f), number = true)
                    Column(Modifier.weight(1f)) { FChips(listOf("Dena", "Lena"), goldSide) { goldSide = it } }
                }
            }
            if (cat != "Gold") {
                Spacer(Modifier.height(8.dp)); FLabel("Chaandi (g)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(silver, { silver = it }, "0.000", Modifier.weight(1f), number = true)
                    Column(Modifier.weight(1f)) { FChips(listOf("Dena", "Lena"), silverSide) { silverSide = it } }
                }
            }
            Text("Dena = humein vyapari ko dena hai. Lena = vyapari se lena hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Vyapari save karo", busy = busy) {
                err = null
                if (name.isBlank()) { err = "Vyapari ka naam likhiye"; return@FButton }
                go(false)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
