package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.MilanWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Day-End Cash Milan (quick.html cashMilanModal): galle ke note gin kar daalo → farak dikhe → Save & Permanent Lock.
 * Locked din: kya gina tha / farak, aur Security PIN se Unlock.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MilanSheet(o: QuickDay.Out, lists: MilanWriter.Lists, fresh: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var direct by remember { mutableStateOf("") }
    val n = remember { mutableStateOf(List(6) { "" }) }
    var coins by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf(false) }
    val notes = listOf(500, 200, 100, 50, 20, 10)
    fun cnt(i: Int) = (n.value[i].toIntOrNull() ?: 0).coerceAtLeast(0)
    val counted = MilanWriter.Counted(cnt(0), cnt(1), cnt(2), cnt(3), cnt(4), cnt(5), (coins.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
        direct.trim().takeIf { it.isNotEmpty() }?.let { (it.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) })
    val diff = if (o.locked) o.closeGalla - o.expectedGalla else counted.total - o.expectedGalla
    val dayTxt = LocalDate.parse(o.day).let { "${it.dayOfMonth}/${it.monthValue}/${it.year}" }

    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        confirmButton = {
            TextButton({
                ask = false; busy = true; err = null
                scope.launch {
                    try {
                        MilanWriter.lock(lists, o.day, counted)
                        android.widget.Toast.makeText(ctx, "🔒 $dayTxt hamesha ke liye lock ho gaya!", android.widget.Toast.LENGTH_LONG).show()
                        onClose()
                    } catch (e: Exception) {
                        err = "⚠️ LOCK SAVE NAHI HUA. " + (e.message ?: Repo.friendly(e)) + "\nDin abhi lock nahi hai. Net check karke dobara dabayein."
                    } finally { busy = false }
                }
            }) { Text("Haan, lock karo", color = C.Ink) }
        },
        dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("$dayTxt lock karein?") },
        text = {
            Text("Gina: ${Fmt.rs(counted.total)}\nHona chahiye: ${Fmt.rs(o.expectedGalla)}\n" +
                when { diff == 0.0 -> "100% sahi ✓"; diff < 0 -> "${Fmt.rs(-diff)} KAM (Shortage) — cashbook me kam ki entry banegi"; else -> "${Fmt.rs(diff)} ZYADA (Excess) — cashbook me zyada ki entry banegi" } +
                "\n\nLock ke baad is din ka hisaab badal nahi sakega (sirf PIN se unlock).")
        },
        containerColor = C.Card,
    )

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
            Text("Day-End Cash Milan", color = C.Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(Fmt.dayTitle(LocalDate.parse(o.day)) + " • " + Fmt.date(o.day), color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.GoldSoft).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (o.closeUchinaSum > 0) "Galle me hona chahiye (uchina ${Fmt.rs(o.closeUchinaSum)} chhod kar)" else "System ke hisaab se galle me hona chahiye",
                        color = C.Text2, style = MaterialTheme.typography.labelMedium)
                    Text(Fmt.rs(o.expectedGalla), color = C.Ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))

            if (o.locked) {
                Line2("Gina gaya (lock ke waqt)", Fmt.rs(o.closeGalla), bold = true)
                Verdict(diff, locked = true)
                Spacer(Modifier.height(16.dp))
                Text("🔓 Unlock (sirf zaroorat ho to)", color = C.Text, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FField(pin, { pin = it.take(8) }, "Security PIN", digitsOnly = true, password = true)
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(10.dp))
                FButton("Unlock karo", brush = C.redBrush, textColor = Color.White, busy = busy) {
                    if (pin.isBlank()) { err = "PIN daaliye"; return@FButton }
                    busy = true; err = null
                    scope.launch {
                        try {
                            MilanWriter.unlock(o.day, pin.trim())
                            android.widget.Toast.makeText(ctx, "🔓 $dayTxt ab Unlock ho gaya hai.", android.widget.Toast.LENGTH_LONG).show()
                            onClose()
                        } catch (e: Exception) {
                            err = e.message ?: Repo.friendly(e); pin = ""
                        } finally { busy = false }
                    }
                }
            } else {
                Text("Galle ke asli note gin kar daalein. Lock karne ke baad is din ka hisaab kisi bhi kaaran se nahi badlega.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                FLabel("Seedha kul raqam (gin liya ho to)")
                FField(direct, { direct = it }, "Jaise 45,600 → 45600", number = true, prefix = "₹")
                Spacer(Modifier.height(10.dp))
                FLabel("Ya note ke hisaab se")
                notes.forEachIndexed { i, v ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("₹$v ×", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(70.dp))
                        FField(n.value[i], { s -> n.value = n.value.toMutableList().also { l -> l[i] = s.take(5) } }, "0", Modifier.weight(1f), digitsOnly = true, enabled = direct.isBlank())
                        Text(Fmt.rs(cnt(i) * v.toDouble()), color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(90.dp).padding(start = 8.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sikke / chhutta", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(70.dp))
                    FField(coins, { coins = it }, "₹ 0", Modifier.weight(1f), number = true, enabled = direct.isBlank())
                    Spacer(Modifier.width(98.dp))
                }
                Spacer(Modifier.height(10.dp))
                Line2("Gina gaya", Fmt.rs(counted.total), C.Ink, bold = true)
                Verdict(diff, locked = false)
                err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(12.dp))
                if (!fresh) Text("⏳ Net se taaza hisaab aa raha hai… Lock tabhi hoga jab saara data Firebase se taaza ho.", color = C.Amber, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp))
                FButton("🔒 Save & Permanent Lock", busy = busy) {
                    err = null
                    if (!fresh) { err = "Abhi phone wala (purana) data hai. Net chalu karke thoda rukiye."; return@FButton }
                    ask = true
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Verdict(diff: Double, locked: Boolean) {
    val (bg, fg, t) = when {
        diff == 0.0 -> Triple(C.GreenSoft, C.Green, "✓ 100% rokad milan sahi hai! Ek rupaya bhi kam ya zyada nahi.")
        diff < 0 -> Triple(C.RedSoft, C.Red, "⚠ Galle me ${Fmt.rs(-diff)} KAM pad rahe hain (Shortage)!" +
            if (locked) "\nYe farak is din ke record me lock hai." else "\nLock dabane par ye kam dikha kar aaj ki asli rokad lock ho jayegi.")
        else -> Triple(Color(0xFFFFFBEB), C.Amber, "ℹ Galle me ${Fmt.rs(diff)} ZYADA hain (Excess)!" +
            if (locked) "\nYe farak is din ke record me lock hai." else "\nLock dabane par ye zyada dikha kar aaj ki asli rokad lock ho jayegi.")
    }
    Text(t, color = fg, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(bg)
            .border(1.5.dp, fg.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(12.dp))
}
