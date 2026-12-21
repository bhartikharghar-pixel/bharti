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
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.ui.components.press
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.EditWriter
import com.bharti.pro.data.OrderWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

private fun ns(v: Any?): String = if (v == null) "0" else OrderWriter.jsNum(anyNum(v)).toString()

/** Vyapari ki jaankari / opening badlo (merchants.html editMerchant + saveMerchant edit) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditMerchantSheet(m: Doc, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(m.str("name")) }
    var nameHi by remember { mutableStateOf(m.str("nameHi")) }
    var mobile by remember { mutableStateOf(m.str("mobile")) }
    var gstin by remember { mutableStateOf(m.str("gstin")) }
    var cat by remember { mutableStateOf(m.str("category").ifEmpty { "Both" }) }
    var bal by remember { mutableStateOf(ns(m["openingBalance"])) }
    var gold by remember { mutableStateOf(ns(m["openingGold"])) }
    var silv by remember { mutableStateOf(ns(m["openingSilver"])) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Vyapari ki jaankari badlo", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            FLabel("Naam *"); FField(name, { name = it }, "Naam")
            Spacer(Modifier.height(6.dp)); FLabel("Hindi naam"); FField(nameHi, { nameHi = it }, "हिंदी में नाम")
            Spacer(Modifier.height(6.dp)); FLabel("Mobile"); FField(mobile, { mobile = it }, "Mobile", digitsOnly = true)
            Spacer(Modifier.height(6.dp)); FLabel("GSTIN"); FField(gstin, { gstin = it.uppercase() }, "27ABCDE1234F1Z5")
            Spacer(Modifier.height(6.dp)); FLabel("Kis cheez ka vyapari")
            FChips(listOf("Gold", "Silver", "Both"), cat) { cat = it }
            Spacer(Modifier.height(10.dp))
            Text("Opening (shuru ka baaki): + = humein dena, − = unse lena. Badla to utna hi farak abhi ke baaki me judega.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(6.dp))
            FLabel("Opening paisa (₹)"); FField(bal, { bal = it.filter { c -> c.isDigit() || c == '.' || c == '-' } }, "0")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cat != "Silver") Column(Modifier.weight(1f)) { FLabel("Opening sona (g)"); FField(gold, { gold = it.filter { c -> c.isDigit() || c == '.' || c == '-' } }, "0") }
                if (cat != "Gold") Column(Modifier.weight(1f)) { FLabel("Opening chaandi (g)"); FField(silv, { silv = it.filter { c -> c.isDigit() || c == '.' || c == '-' } }, "0") }
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Save karo", busy = busy) {
                busy = true; err = null
                scope.launch {
                    try {
                        EditWriter.merchant(m, name, nameHi, mobile, gstin, cat, bal.toDoubleOrNull() ?: 0.0, gold.toDoubleOrNull() ?: 0.0, silv.toDoubleOrNull() ?: 0.0)
                        android.widget.Toast.makeText(ctx, "Jaankari badal di", android.widget.Toast.LENGTH_SHORT).show(); onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/** Grahak ki jaankari badlo (customers.html editCustomer + saveCustomer edit). Photo / tags → website */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EditCustomerSheet(c: Doc, onClose: () -> Unit, onDeleted: () -> Unit = {}) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(c.str("name")) }
    var nameHi by remember { mutableStateOf(c.str("nameHi")) }
    var mobile by remember { mutableStateOf(c.str("mobile")) }
    var city by remember { mutableStateOf(c.str("city")) }
    var aadhar by remember { mutableStateOf(c.str("aadhar")) }
    var pan by remember { mutableStateOf(c.str("pan")) }
    var gstin by remember { mutableStateOf(c.str("gstin")) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val tags = remember { androidx.compose.runtime.mutableStateListOf<String>().also { l -> ((c["tags"] as? List<*>) ?: emptyList<Any>()).forEach { t -> t?.toString()?.let { l.add(it) } } } }
    var newTag by remember { mutableStateOf("") }
    var askDel by remember { mutableStateOf(false) }
    val salesL by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val loansL by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val depL by remember { Repo.live("deposits") }.collectAsStateWithLifecycle()
    val ordL by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val schL by remember { Repo.live("schemes") }.collectAsStateWithLifecycle()
    if (askDel) androidx.compose.material3.AlertDialog(onDismissRequest = { askDel = false }, containerColor = C.Card,
        text = { Text("${c.str("name")} ko hamesha ke liye delete karein? Ye wapas nahi aayega.") },
        confirmButton = { androidx.compose.material3.TextButton({ askDel = false; scope.launch {
            try { EditWriter.deleteCustomer(c); android.widget.Toast.makeText(ctx, "Grahak delete ho gaya", android.widget.Toast.LENGTH_SHORT).show(); onClose(); onDeleted() }
            catch (e: Exception) { err = "Delete nahi hua: " + Repo.friendly(e) }
        } }) { Text("Haan, delete", color = C.Red) } },
        dismissButton = { androidx.compose.material3.TextButton({ askDel = false }) { Text("Nahi", color = C.Text2) } })
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Grahak ki jaankari badlo", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            FLabel("Naam *"); FField(name, { name = it }, "Naam")
            Spacer(Modifier.height(6.dp)); FLabel("Hindi naam"); FField(nameHi, { nameHi = it }, "हिंदी में नाम")
            Spacer(Modifier.height(6.dp)); FLabel("Mobile *"); FField(mobile, { mobile = it }, "Mobile", digitsOnly = true)
            Spacer(Modifier.height(6.dp)); FLabel("Shahar / gaon"); FField(city, { city = it }, "City")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Aadhar"); FField(aadhar, { aadhar = it.filter { ch -> ch.isDigit() }.take(12) }, "12 ank", digitsOnly = true) }
                Column(Modifier.weight(1f)) { FLabel("PAN"); FField(pan, { pan = it.uppercase().take(10) }, "ABCDE1234F") }
            }
            Spacer(Modifier.height(6.dp)); FLabel("GSTIN"); FField(gstin, { gstin = it.uppercase() }, "27ABCDE1234F1Z5")
            Spacer(Modifier.height(10.dp)); FLabel("Tag (grahak ki pehchaan)")
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (EditWriter.PRESET_TAGS + tags.filter { it !in EditWriter.PRESET_TAGS }).distinct().forEach { t ->
                    val on = t in tags
                    Text((if (on) "✓ " else "") + t, color = if (on) androidx.compose.ui.graphics.Color.White else C.Text2, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 3.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(if (on) C.Ink else C.Field)
                            .press { if (on) tags.remove(t) else tags.add(t) }.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { FField(newTag, { newTag = it }, "Apna tag likho") }
                Text("+ Jodo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { val v = newTag.trim(); if (v.isNotEmpty() && v !in tags) tags.add(v); newTag = "" }.padding(10.dp))
            }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Save karo", busy = busy) {
                busy = true; err = null
                scope.launch {
                    try {
                        EditWriter.customer(c, name, nameHi, mobile, aadhar, pan, gstin, city, tags.toList())
                        android.widget.Toast.makeText(ctx, "Jaankari badal di", android.widget.Toast.LENGTH_SHORT).show(); onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Text("🗑 Grahak delete karo", color = C.Red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 12.dp).press {
                    val why = EditWriter.deleteBlock(c, salesL.docs, loansL.docs, depL.docs, ordL.docs, schL.docs)
                    if (salesL.loading || loansL.loading || depL.loading || ordL.loading || schL.loading) err = "Ruko, len-den check ho raha hai..."
                    else if (why != null) err = why else askDel = true
                }.padding(vertical = 6.dp))
            Spacer(Modifier.height(18.dp))
        }
    }
}
