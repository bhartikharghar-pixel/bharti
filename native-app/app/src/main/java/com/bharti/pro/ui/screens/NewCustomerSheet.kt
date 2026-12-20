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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.CustomerWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** Naya grahak (customers.html custModal / loans.html newCustPopup). forLoan = girvi wala. Photo / KYC photo → website */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewCustomerSheet(forLoan: Boolean, onClose: () -> Unit, onCreated: (docId: String, name: String, mobile: String) -> Unit = { _, _, _ -> }) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var nameHi by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var aadhar by remember { mutableStateOf("") }
    var pan by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Naya grahak", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            FLabel("Naam *"); FField(name, { name = it }, "Grahak ka naam")
            if (!forLoan) { Spacer(Modifier.height(6.dp)); FLabel("Hindi naam"); FField(nameHi, { nameHi = it }, "हिंदी में नाम (bill ke liye)") }
            Spacer(Modifier.height(6.dp))
            FLabel("Mobile *"); FField(mobile, { mobile = it.filter { c -> c.isDigit() }.take(10) }, "10 ank", digitsOnly = true)
            Spacer(Modifier.height(6.dp))
            FLabel("Shahar / gaon"); FField(city, { city = it }, "City")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { FLabel("Aadhar"); FField(aadhar, { aadhar = it.filter { c -> c.isDigit() }.take(12) }, "12 ank", digitsOnly = true) }
                Column(Modifier.weight(1f)) { FLabel("PAN"); FField(pan, { pan = it.uppercase().take(10) }, "ABCDE1234F") }
            }
            if (!forLoan) { Spacer(Modifier.height(6.dp)); FLabel("GSTIN"); FField(gstin, { gstin = it.uppercase() }, "27ABCDE1234F1Z5") }
            Text("Photo / KYC photo baad me website ke Customers page se laga sakte ho.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            FButton("Grahak save karo", busy = busy) {
                err = null; busy = true
                scope.launch {
                    try {
                        val id = CustomerWriter.save(name, nameHi, mobile, aadhar, pan, gstin, city, forLoan)
                        android.widget.Toast.makeText(ctx, "Naya grahak ban gaya: ${name.trim()}", android.widget.Toast.LENGTH_SHORT).show()
                        onCreated(id, name.trim(), mobile.trim()); onClose()
                    } catch (e: CustomerWriter.Exists) {
                        android.widget.Toast.makeText(ctx, "\"${e.name}\" pehle se list me hain, unhe chun liya.", android.widget.Toast.LENGTH_LONG).show()
                        onCreated(e.docId, e.name, mobile.trim()); onClose()
                    } catch (e: Exception) { err = if (e is IllegalStateException) e.message else "Save nahi hua: " + Repo.friendly(e) } finally { busy = false }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
