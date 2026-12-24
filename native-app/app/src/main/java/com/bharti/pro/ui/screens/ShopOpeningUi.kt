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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Cloud
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.ShopOpening
import com.bharti.pro.ui.components.AppSheet
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * v152 (sirf offline app): Settings > Shuruaati hisaab (dukaan ka opening).
 * Galla cash, bank, purana sona (wajan + tunch), purani chaandi. Jama / Naame me entry nahi banti (data/ShopOpening.kt).
 * Shuruaat ya uske baad ka koi din lock hote hi pakka; tab tak Security PIN se badal sakte hain.
 */

/** Opening ko suno (screen ka hisaab badalte hi dobara bane). Live app me hamesha null. */
@Composable
fun rememberShopOpening(): ShopOpening.O? {
    if (!Cloud.OFFLINE) return null
    val raw by remember { Repo.setting(ShopOpening.KEY) }.collectAsStateWithLifecycle()
    return ShopOpening.of(raw) ?: ShopOpening.cur
}

private fun n0(v: Double): String = if (v == 0.0) "" else if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
private fun g3(v: Double) = String.format(java.util.Locale.US, "%.3f g", v)

@Composable
private fun Note(t: String) {
    Text(t, color = C.Ink, style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.GoldSoft).padding(horizontal = 10.dp, vertical = 7.dp))
}

/** Quick Book: shuruaat ke din upar ek line */
@Composable
fun OpeningDayNote(day: String, o: ShopOpening.O?) {
    if (o == null || o.date != day) return
    val bits = ArrayList<String>()
    if (o.cash != 0.0) bits += "galla ${Fmt.rs(o.cash)}"
    if (o.bank != 0.0) bits += "bank ${Fmt.rs(o.bank)}"
    if (o.gold != 0.0) bits += "purana sona ${g3(o.gold)}"
    if (bits.isEmpty()) return
    Spacer(Modifier.height(6.dp))
    Note("📒 Aaj dukaan ka shuruaati hisaab Opening me juda hai: ${bits.joinToString(", ")}. Ye Jama / Naame me nahi hai.")
}

/** Old Metal page: box me shuruaat ka maal */
@Composable
fun OpeningBoxNote() {
    val o = ShopOpening.now(rememberShopOpening()) ?: return
    if (o.gold == 0.0 && o.silver == 0.0) return
    val bits = ArrayList<String>()
    if (o.gold != 0.0) bits += "sona ${g3(o.gold)}"
    if (o.silver != 0.0) bits += "chaandi ${g3(o.silver)}"
    Note("Box me shuruaat ka purana ${bits.joinToString(" aur ")} bhi hai (Settings > Shuruaati hisaab).")
}

/** Settings ka dabba */
@Composable
fun ShopOpeningCard() {
    if (!Cloud.OFFLINE || Repo.isSalesman) return
    val o = rememberShopOpening()
    val hist by remember { Repo.setting("cash_milan_history") }.collectAsStateWithLifecycle()
    @Suppress("UNCHECKED_CAST") val h = (hist as? Map<String, Any?>) ?: emptyMap()
    val fixed = o != null && ShopOpening.fixed(o, h)
    var open by remember { mutableStateOf(false) }
    Glass(Modifier.fillMaxWidth(), onClick = { open = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("📒 Shuruaati hisaab (Opening)", color = C.Text, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (o == null) "Dukaan ka shuru ka galla cash, bank, purana sona aur chaandi daalo"
                    else "${Fmt.date(o.date)} se: galla ${Fmt.rs(o.cash)}, bank ${Fmt.rs(o.bank)}" + (if (o.gold > 0) ", sona ${g3(o.gold)}" else "") +
                        (if (fixed) " • 🔒 Pakka" else " • Badal sakte hain"),
                    color = C.Text3, style = MaterialTheme.typography.bodySmall,
                )
            }
            Text("›", color = C.Text2, style = MaterialTheme.typography.titleLarge)
        }
    }
    if (open) ShopOpeningSheet(o, h) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShopOpeningSheet(o: ShopOpening.O?, h: Map<String, Any?>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val fixed = o != null && ShopOpening.fixed(o, h)
    val minD = ShopOpening.minDate(h)
    val today = LocalDate.now()
    val startDef = o?.date?.let { LocalDate.parse(it) } ?: today
    var date by remember { mutableStateOf(startDef) }
    var cash by remember { mutableStateOf(n0(o?.cash ?: 0.0)) }
    var bank by remember { mutableStateOf(n0(o?.bank ?: 0.0)) }
    var gold by remember { mutableStateOf(n0(o?.gold ?: 0.0)) }
    var gT by remember { mutableStateOf(o?.goldTunch?.takeIf { it > 0 }?.let { n0(it) } ?: "") }
    var silver by remember { mutableStateOf(n0(o?.silver ?: 0.0)) }
    var sT by remember { mutableStateOf(o?.silverTunch?.takeIf { it > 0 }?.let { n0(it) } ?: "") }
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    fun d(s: String) = s.trim().toDoubleOrNull() ?: 0.0

    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("📒 Shuruaati hisaab (Opening)", color = C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("App shuru karte waqt dukaan me jo tha, wo yahan daalo. Ye us din ke Opening me dikhega, Jama / Naame me nahi.",
                color = C.Text2, style = MaterialTheme.typography.bodySmall)
            if (fixed) {
                Note("🔒 Ye opening pakka ho chuka hai, kyunki shuruaat ke baad din lock ho gaya. Ab ye kabhi nahi badlega, taaki aage ka jama-nama na bigde.")
                Line2("Shuruaat", Fmt.date(o!!.date))
                Line2("Galla cash", Fmt.rs(o.cash))
                Line2("Bank", Fmt.rs(o.bank))
                Line2("Purana sona", g3(o.gold), sub = if (o.gold > 0) "Tunch ${n0(o.goldTunch)}% • Fine ${g3(o.goldFine)}" else null)
                Line2("Purani chaandi", g3(o.silver), sub = if (o.silver > 0) "Tunch ${n0(o.silverTunch)}% • Fine ${g3(o.silverFine)}" else null)
                Spacer(Modifier.height(4.dp))
                FButton("Band karo") { onClose() }
            } else {
                DateBtn("Shuruaat ki tareekh", date, { date = it }, Modifier.fillMaxWidth())
                if (minD != null) Text("${Fmt.date(LocalDate.parse(minD).minusDays(1))} tak ke din lock hain, isliye tareekh ${Fmt.date(minD)} ya uske baad ki ho.",
                    color = C.Text3, style = MaterialTheme.typography.labelSmall)
                FLabel("Paisa")
                FField(cash, { cash = it }, "Galla me cash", number = true, prefix = "₹")
                FField(bank, { bank = it }, "Bank me", number = true, prefix = "₹")
                FLabel("Purana sona (Old Gold box)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(gold, { gold = it }, "Wajan (gram)", Modifier.weight(1.4f), number = true)
                    FField(gT, { gT = it }, "Tunch % (75)", Modifier.weight(1f), number = true)
                }
                if (d(gold) > 0 && d(gT) > 0) Text("Fine: ${g3(d(gold) * d(gT) / 100)}", color = C.GoldDeep, style = MaterialTheme.typography.labelMedium)
                FLabel("Purani chaandi")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(silver, { silver = it }, "Wajan (gram)", Modifier.weight(1.4f), number = true)
                    FField(sT, { sT = it }, "Tunch % (70)", Modifier.weight(1f), number = true)
                }
                if (d(silver) > 0 && d(sT) > 0) Text("Fine: ${g3(d(silver) * d(sT) / 100)}", color = C.Silver, style = MaterialTheme.typography.labelMedium)
                if (o != null) {
                    FLabel("Badalne ke liye Security PIN")
                    FField(pin, { pin = it.take(8) }, "Security PIN", digitsOnly = true, password = true)
                }
                Note("Shuruaat ka din (ya uske baad ka koi din) lock hote hi ye pakka ho jayega. Uske baad PIN se bhi nahi badlega.")
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall) }
                FButton(if (o == null) "Opening save karo" else "Opening badlo", busy = busy) {
                    err = null; busy = true
                    scope.launch {
                        try {
                            ShopOpening.save(ShopOpening.In(date.toString(), d(cash), d(bank), d(gold), d(gT), d(silver), d(sT)), pin.trim())
                            android.widget.Toast.makeText(ctx, "Shuruaati hisaab save ho gaya", android.widget.Toast.LENGTH_SHORT).show()
                            onClose()
                        } catch (e: Exception) { err = if (e is IllegalStateException) e.message else Repo.friendly(e); pin = "" }
                        busy = false
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
