package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.OfficeWriter
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/**
 * Settings (settings.html): Sone-chaandi ka bhav + custom purity, Billing default, Salesman chalu/band, Security PIN.
 * Printer, WhatsApp, Backup, Camera, Shopping page, naya salesman banana → website (Baaki settings).
 */
@Composable
fun SettingsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratesV by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val defV by remember { Repo.setting("billing_defaults") }.collectAsStateWithLifecycle()
    val smV by remember { Repo.setting("salesmen") }.collectAsStateWithLifecycle()
    val smPhotoV by remember { Repo.setting("salesman_photo") }.collectAsStateWithLifecycle()
    var newSm by remember { mutableStateOf(false) }
    if (newSm) NewSalesmanSheet { newSm = false }

    var loaded by remember { mutableStateOf(false) }
    var r24 by remember { mutableStateOf("") }; var r22 by remember { mutableStateOf("") }; var r18 by remember { mutableStateOf("") }
    var rSil by remember { mutableStateOf("") }; var rSil925 by remember { mutableStateOf("") }
    var autoG by remember { mutableStateOf(true) }; var autoS by remember { mutableStateOf(true) }
    val gold = remember { mutableStateListOf<Map<String, Any?>>() }
    val silver = remember { mutableStateListOf<Map<String, Any?>>() }
    var gName by remember { mutableStateOf("") }; var gPct by remember { mutableStateOf("") }
    var sName by remember { mutableStateOf("") }; var sPct by remember { mutableStateOf("") }
    var gst by remember { mutableStateOf("") }; var mk by remember { mutableStateOf("") }
    var pinO by remember { mutableStateOf("") }; var pin1 by remember { mutableStateOf("") }; var pin2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<Pair<String, Color>?>(null) }
    var askSm by remember { mutableStateOf<Map<String, Any?>?>(null) }

    // Pehli baar Firebase wala bhav bharo (save kiye rate jaise hain waise; khaali ho to 24K / 999 se)
    LaunchedEffect(ratesV) {
        @Suppress("UNCHECKED_CAST")
        val r = ratesV as? Map<String, Any?> ?: return@LaunchedEffect
        if (loaded) return@LaunchedEffect
        loaded = true
        fun s(k: String) = r[k]?.toString()?.takeIf { it.isNotBlank() && anyNum(it) > 0 } ?: ""
        r24 = s("rate24k"); r22 = s("rate22k"); r18 = s("rate18k"); rSil = s("rateSilver"); rSil925 = s("rateSilver925")
        val b24 = anyNum(r24); val bS = anyNum(rSil)
        if (b24 > 0 && r22.isEmpty()) r22 = (b24 * 0.9166).roundToLong().toString()
        if (b24 > 0 && r18.isEmpty()) r18 = (b24 * 0.75).roundToLong().toString()
        if (bS > 0 && rSil925.isEmpty()) rSil925 = (bS * 0.925).roundToLong().toString()
        // Saved rate auto se alag ho to auto band dikhao (overwrite na ho)
        autoG = b24 <= 0 || (r22 == (b24 * 0.9166).roundToLong().toString() && r18 == (b24 * 0.75).roundToLong().toString())
        autoS = bS <= 0 || rSil925 == (bS * 0.925).roundToLong().toString()
        gold.clear(); (r["customPurities"] as? List<*>)?.forEach { (it as? Map<*, *>)?.let { m -> gold.add(m.entries.associate { e -> e.key.toString() to e.value }) } }
        silver.clear(); (r["customSilverPurities"] as? List<*>)?.forEach { (it as? Map<*, *>)?.let { m -> silver.add(m.entries.associate { e -> e.key.toString() to e.value }) } }
    }
    LaunchedEffect(defV) {
        val d = defV as? Map<*, *> ?: return@LaunchedEffect
        if (gst.isEmpty()) gst = d["gst"]?.toString()?.ifBlank { null } ?: "3"
        if (mk.isEmpty()) mk = d["makingPct"]?.toString()?.ifBlank { null } ?: "0"
    }

    fun act(tag: String, ok: String, block: suspend () -> Unit) {
        busy = tag; msg = null
        scope.launch {
            try { block(); msg = ok to C.Green; android.widget.Toast.makeText(ctx, ok, android.widget.Toast.LENGTH_SHORT).show() }
            catch (e: Exception) { msg = (if (e is IllegalStateException) e.message ?: "Galti" else "Save nahi hua: " + Repo.friendly(e)) to C.Red }
            finally { busy = null }
        }
    }
    fun saveRates(ok: String = "Saare bhav aur purity save ho gaye!") =
        act("rates", ok) { OfficeWriter.saveRates(r24, r22, r18, rSil, rSil925, gold.toList(), silver.toList()) }

    /** v148 (offline): default purity nahi hatti, use ho chuki sirf chhupti hai, chhupi hui wapas dikhti hai */
    fun delPurity(metal: String, list: MutableList<Map<String, Any?>>, i: Int) {
        val cp = list.getOrNull(i) ?: return
        val n = cp["name"]?.toString().orEmpty()
        if (cp["std"] == true) { msg = "$n sabke liye hai, yeh nahi hategi" to C.Red; return }
        if (cp["hidden"] == true) { list[i] = cp - "hidden"; saveRates("$n wapas dikhegi"); return }
        scope.launch {
            val used = try { com.bharti.pro.data.CatSetup.purityUsed(n, cp["pct"]?.toString().orEmpty()) } catch (_: Exception) { true }
            val k = list.indexOfFirst { it["name"] == cp["name"] }; if (k < 0) return@launch
            if (used) { list[k] = cp + ("hidden" to true); saveRates("$n use ho chuki hai, isliye sirf chhupayi hai") } else { list.removeAt(k); saveRates("Purity hata di") }
        }
    }

    askSm?.let { x ->
        AlertDialog(
            onDismissRequest = { askSm = null },
            confirmButton = {
                TextButton({
                    askSm = null
                    act("sm", if (x["active"] != false) "Salesman band" else "Salesman chalu") { OfficeWriter.toggleSalesman(x["email"].toString()) }
                }) { Text(if (x["active"] != false) "Band karo" else "Chalu karo", color = if (x["active"] != false) C.Red else C.Green) }
            },
            dismissButton = { TextButton({ askSm = null }) { Text("Nahi", color = C.Text2) } },
            title = { Text(x["name"]?.toString() ?: "Salesman") },
            text = { Text(if (x["active"] != false) "Ise BAND karein? Wo login nahi kar payega." else "Ise dobara CHALU karein? Password wahi purana rahega.") },
            containerColor = C.Card,
        )
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Settings", "Bhav, billing, salesman, PIN", onBack = nav::back) { if (!com.bharti.pro.data.Cloud.OFFLINE) HeaderBtn(label = "Baaki settings") { nav.web("settings.html") } }
            if (Repo.isSalesman) {
                Text("Settings sirf malik badal sakta hai.", color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                return@Column
            }
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.navigationBarsPadding().imePadding()) {
                msg?.let { (t, c) -> item { Text(t, color = c, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp)) } }
                // ---------------- SONA ----------------
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        CardTitle("Sone ka bhav (10 gram)") { AutoSwitch(autoG) { autoG = it; if (it) anyNum(r24).takeIf { v -> v > 0 }?.let { v -> r22 = (v * 0.9166).roundToLong().toString(); r18 = (v * 0.75).roundToLong().toString() } } }
                        FLabel("24K (999)")
                        FField(r24, { v -> r24 = v; if (autoG) anyNum(v).takeIf { it > 0 }?.let { b -> r22 = (b * 0.9166).roundToLong().toString(); r18 = (b * 0.75).roundToLong().toString() } }, "24K bhav", digitsOnly = true, prefix = "₹")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) { FLabel("22K (91.66%)"); FField(r22, { r22 = it }, "22K", digitsOnly = true, enabled = !autoG, prefix = "₹") }
                            Column(Modifier.weight(1f)) { FLabel("18K (75%)"); FField(r18, { r18 = it }, "18K", digitsOnly = true, enabled = !autoG, prefix = "₹") }
                        }
                        Purities(gold, anyNum(r24), C.Red, gName, { gName = it }, gPct, { gPct = it },
                            onAdd = { n, p -> gold.add(mapOf("name" to n, "pct" to jsNum(p))); saveRates("$n sone ki list me jud gaya") },
                            onDel = { i -> if (com.bharti.pro.data.CatSetup.on) delPurity("Gold", gold, i) else { gold.removeAt(i); saveRates("Purity hata di") } }, onErr = { msg = it to C.Red })
                    }
                }
                // ---------------- CHAANDI ----------------
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        CardTitle("Chaandi ka bhav (1 kg)") { AutoSwitch(autoS) { autoS = it; if (it) anyNum(rSil).takeIf { v -> v > 0 }?.let { v -> rSil925 = (v * 0.925).roundToLong().toString() } } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) { FLabel("Fine (999)"); FField(rSil, { v -> rSil = v; if (autoS) anyNum(v).takeIf { it > 0 }?.let { b -> rSil925 = (b * 0.925).roundToLong().toString() } }, "999", digitsOnly = true, prefix = "₹") }
                            Column(Modifier.weight(1f)) { FLabel("92.5"); FField(rSil925, { rSil925 = it }, "92.5", digitsOnly = true, enabled = !autoS, prefix = "₹") }
                        }
                        Purities(silver, anyNum(rSil), Color(0xFF455A64), sName, { sName = it }, sPct, { sPct = it },
                            onAdd = { n, p -> silver.add(mapOf("name" to n, "pct" to jsNum(p))); saveRates("$n chaandi ki list me jud gaya") },
                            onDel = { i -> if (com.bharti.pro.data.CatSetup.on) delPurity("Silver", silver, i) else { silver.removeAt(i); saveRates("Purity hata di") } }, onErr = { msg = it to C.Red })
                    }
                }
                item { FButton("Bhav save karo", busy = busy == "rates") { saveRates() } }
                // ---------------- BILLING ----------------
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        CardTitle("Billing default")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) { FLabel("GST %"); FField(gst, { gst = it }, "3", number = true) }
                            Column(Modifier.weight(1f)) { FLabel("Making %"); FField(mk, { mk = it }, "0", number = true) }
                        }
                        Spacer(Modifier.height(10.dp))
                        FButton("Default save karo", busy = busy == "def") { act("def", "Billing default save ho gaya!") { OfficeWriter.saveDefaults(gst.ifBlank { "3" }, mk.ifBlank { "0" }) } }
                    }
                }
                // ---------------- SALESMAN ----------------
                item {
                    val list = (smV as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.entries?.associate { e -> e.key.toString() to e.value } } ?: emptyList()
                    Glass(Modifier.fillMaxWidth()) {
                        CardTitle("Salesman (sirf Bill + Girvi)") { Text("+ Naya", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { newSm = true }) }
                        if (list.isEmpty()) Text("Abhi koi salesman nahi bana.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                        list.forEach { x ->
                            val on = x["active"] != false
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(x["name"]?.toString() ?: "", color = C.Text, style = MaterialTheme.typography.titleSmall)
                                    Text("📱 ${x["mobile"] ?: ""}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                                Pill(if (on) "CHALU" else "BAND", if (on) C.Green else C.Red)
                                Spacer(Modifier.width(8.dp))
                                Text(if (on) "Band karo" else "Chalu karo", color = if (on) C.Red else C.Green, style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.press { if (busy == null) askSm = x })
                            }
                        }
                        val ph = smPhotoV == true
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (ph) "Photo: salesman photo daal, badal aur hata sakta hai" else "Photo: salesman sirf bina photo wale gehne me photo daal sakta hai",
                                color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Switch(ph, { v -> act("smph", if (v) "Salesman ab photo badal sakta hai" else "Salesman photo nahi badal sakta") { com.bharti.pro.data.SalesmanWriter.setPhoto(v) } })
                        }
                    }
                }
                // ---------------- PIN ----------------
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        CardTitle("Security PIN (Din Unlock / Uchina)")
                        FField(pinO, { pinO = it.take(8) }, "Purana PIN (pehli baar 1234)", digitsOnly = true, password = true)
                        Spacer(Modifier.height(8.dp))
                        FField(pin1, { pin1 = it.take(8) }, "Naya PIN (4-8 ank)", digitsOnly = true, password = true)
                        Spacer(Modifier.height(8.dp))
                        FField(pin2, { pin2 = it.take(8) }, "Naya PIN dobara", digitsOnly = true, password = true)
                        Spacer(Modifier.height(10.dp))
                        FButton("PIN badlo", busy = busy == "pin") {
                            act("pin", "Security PIN badal gaya!") { OfficeWriter.changePin(pinO.trim(), pin1.trim(), pin2.trim()); pinO = ""; pin1 = ""; pin2 = "" }
                        }
                    }
                }
                if (!Repo.isSalesman && com.bharti.pro.data.Cloud.OFFLINE) item { com.bharti.pro.data.Cloud.AccountCard() }
                if (!Repo.isSalesman && com.bharti.pro.data.Cloud.OFFLINE) item {
                    Glass(Modifier.fillMaxWidth(), onClick = { nav.go("shopinfo") }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("🏪 Dukaan ki jaankari", color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text(com.bharti.pro.data.Shop.name + ": naam, pata, GST number, logo", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("›", color = C.Text2, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                if (!Repo.isSalesman && com.bharti.pro.data.Cloud.OFFLINE) item { ShopOpeningCard() } // v152 dukaan ka opening
                if (!Repo.isSalesman) item {
                    Glass(Modifier.fillMaxWidth(), onClick = { nav.go("billformat") }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("🧾 Bill Print Format", color = C.Text, style = MaterialTheme.typography.titleSmall)
                                Text("Bill ka naam, column, purity, making, dukaan ka pata, T&C", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("›", color = C.Text2, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                if (!Repo.isSalesman && com.bharti.pro.data.Cloud.OFFLINE) item { com.bharti.pro.data.Cloud.LocalBackupCard() }
                if (!Repo.isSalesman) item { DriveCard() }
                if (!Repo.isSalesman && !com.bharti.pro.data.Cloud.OFFLINE) item { ShopPageCard() }
                if (!Repo.isSalesman) item { BackupCard() }
                if (!Repo.isSalesman) item { com.bharti.pro.voice.VoiceModeCard() } // v184
                item { LangCard() }
                // v98: printer aur WhatsApp app me (PrinterCard.kt), website wali phone setting hi likhta hai
                item { val st = rememberWebStore(); Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { ThermalPrinterCard(st); A4PrinterCard(st); WhatsAppCard(st); BarMicCard(st) } }
                if (!com.bharti.pro.data.Cloud.OFFLINE) item {
                    Glass(Modifier.fillMaxWidth(), onClick = { nav.web("settings.html") }) {
                        Text("Website wali baaki settings", color = C.Text, style = MaterialTheme.typography.titleSmall)
                        Text("Dukaan Camera aur Danger Zone (poora data mitana).", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Auto", color = C.Text2, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.width(4.dp))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.Ink, checkedThumbColor = C.Gold))
    }
}

@Composable
private fun Purities(
    list: List<Map<String, Any?>>, base: Double, tint: Color,
    name: String, onName: (String) -> Unit, pct: String, onPct: (String) -> Unit,
    onAdd: (String, Double) -> Unit, onDel: (Int) -> Unit, onErr: (String) -> Unit,
) {
    Spacer(Modifier.height(10.dp))
    FLabel("Custom purity")
    if (list.isEmpty()) Text("Abhi koi custom purity nahi.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
    list.forEachIndexed { i, cp ->
        val p = anyNum(cp["pct"])
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(cp["name"]?.toString() ?: "", color = C.Text, style = MaterialTheme.typography.titleSmall)
            Text("  ${cp["pct"]}%" + if (cp["hidden"] == true) "  (chhupi hui)" else "", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(com.bharti.pro.data.Fmt.rs((base * p / 100).roundToLong().toDouble()), color = tint, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Rounded.Delete, "Hatao", tint = Color(0xFFE57373), modifier = Modifier.press { onDel(i) })
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FField(name, { onName(it.uppercase()) }, "Naam (jaise 20K)", Modifier.weight(1.2f))
        FField(pct, onPct, "%", Modifier.weight(0.8f), number = true)
        Text("+ Jodo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
            val n = name.trim().uppercase(); val p = pct.toDoubleOrNull() ?: 0.0
            when {
                n.isEmpty() || p == 0.0 -> onErr("Naam aur % dono daaliye")
                p <= 0 || p > 100 -> onErr("% 1 se 100 ke beech hona chahiye")
                list.any { it["name"]?.toString() == n } -> onErr("Ye purity pehle se hai")
                else -> { onAdd(n, p); onName(""); onPct("") }
            }
        })
    }
}

private fun jsNum(v: Double): Any = if (v % 1.0 == 0.0) v.toLong() else v
