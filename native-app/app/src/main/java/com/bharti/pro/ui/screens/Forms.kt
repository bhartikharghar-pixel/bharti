package com.bharti.pro.ui.screens

import com.bharti.pro.data.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// Chhote form helper jo naye pages (Rate Cut, HUID, Settings...) me kaam aate hain.

@Composable
fun FLabel(t: String, modifier: Modifier = Modifier) {
    Text(tr(t), color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = modifier.padding(bottom = 6.dp))
}

@Composable
fun FChips(opts: List<String>, sel: String, scroll: Boolean = false, onSel: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        opts.forEach { o ->
            val on = o == sel
            Text(
                tr(o), color = if (on) C.Gold else C.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) C.Ink else C.Field)
                    .border(1.dp, if (on) C.Ink else C.Stroke, RoundedCornerShape(10.dp)).press { onSel(o) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}

/** Safed-grey dabba wala text field */
@Composable
fun FField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    number: Boolean = false, digitsOnly: Boolean = false, password: Boolean = false, enabled: Boolean = true, prefix: String? = null, end: String = "",
) {
    Row(
        modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(if (enabled) C.Field else C.StrokeSoft)
            .border(1.dp, C.Stroke, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (prefix != null) { Text(prefix, color = C.Text2, style = MaterialTheme.typography.bodyMedium); Spacer(Modifier.width(6.dp)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(tr(hint), color = C.Text3, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            BasicTextField(
                value,
                { v -> onChange(if (digitsOnly) v.filter { it.isDigit() } else if (number) v.filter { it.isDigit() || it == '.' } else v) },
                singleLine = true, enabled = enabled,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = C.Text, fontWeight = FontWeight.Medium),
                keyboardOptions = KeyboardOptions(keyboardType = when { password && digitsOnly -> KeyboardType.NumberPassword; digitsOnly -> KeyboardType.Number; number -> KeyboardType.Decimal; else -> KeyboardType.Text }),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                cursorBrush = SolidColor(C.Gold), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (end.isNotEmpty()) { Spacer(Modifier.width(6.dp)); Text(end, color = C.GoldDeep, style = MaterialTheme.typography.labelSmall, maxLines = 1) } // v167: khaane ke end me chhota text
    }
}

/** Bada button */
@Composable
fun FButton(text: String, modifier: Modifier = Modifier, brush: Brush = C.inkBrush, textColor: Color = C.GoldLight, busy: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(brush).press { if (!busy) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(color = textColor, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        else Text(tr(text), color = textColor, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** Din chunne ki patti: ‹ Aaj › aur date par dabao = calendar */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayBar(day: LocalDate, onDay: (LocalDate) -> Unit, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    var pick by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft) { onDay(day.minusDays(1)) }
        Spacer(Modifier.width(6.dp))
        Row(
            Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(C.Card)
                .border(1.dp, C.Stroke, RoundedCornerShape(12.dp)).press { pick = true }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = C.GoldDeep, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text(Fmt.dayTitle(day) + if (day == today || day == today.minusDays(1)) " • ${Fmt.dateNoYear(day)}" else "",
                color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
        Spacer(Modifier.width(6.dp))
        RoundIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, enabled = day < today) { onDay(day.plusDays(1)) }
        if (day != today) {
            Spacer(Modifier.width(6.dp))
            Text("Aaj", color = C.Gold, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.Ink).press { onDay(today) }.padding(horizontal = 12.dp, vertical = 10.dp))
        }
        trailing?.invoke()
    }
    if (pick) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { onDay(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    pick = false
                }) { Text("Theek", color = C.Ink) }
            },
            dismissButton = { TextButton({ pick = false }) { Text("Nahi", color = C.Text2) } },
        ) { DatePicker(st) }
    }
}

@Composable
fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(C.Card).border(1.dp, C.Stroke, CircleShape).press(if (enabled) onClick else null),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) C.Text else C.Text3, modifier = Modifier.size(22.dp)) }
}

/** Card ke andar do-tarfa (label — value) line, chhoti */
@Composable
fun Line2(k: String, v: String, vColor: Color = C.Text, bold: Boolean = false, sub: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(k, color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            if (sub != null) Text(sub, color = C.Text3, style = MaterialTheme.typography.bodySmall)
        }
        Text(v, color = vColor, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold)
    }
}

fun gram3(v: Double): String = String.format(java.util.Locale.US, "%.3f g", v)

/** Chhota date button (calendar khulta hai) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateBtn(label: String, day: LocalDate, onDay: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var pick by remember { mutableStateOf(false) }
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(C.Card).border(1.dp, C.Stroke, RoundedCornerShape(12.dp))
            .press { pick = true }.padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(label, color = C.Text3, style = MaterialTheme.typography.labelSmall)
        Text(Fmt.date(day), color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
    if (pick) DayPick(day, onDay) { pick = false }
}

/** v120: sirf tareekh chunne ka dabba (Quick Book ke header se bhi) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPick(day: LocalDate, onDay: (LocalDate) -> Unit, onClose: () -> Unit) {
    val st = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton({ st.selectedDateMillis?.let { onDay(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; onClose() }) { Text("Theek", color = C.Ink) } },
        dismissButton = { TextButton(onClose) { Text("Nahi", color = C.Text2) } },
    ) { DatePicker(st) }
}

/** Samay ke preset (Reports / Stock Ledger) */
val PRESETS = listOf("Aaj", "Kal", "7 din", "Is mahine", "Pichla mahina", "Is saal (FY)")
fun presetRange(p: String, t: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> = when (p) {
    "Aaj" -> t to t
    "Kal" -> t.minusDays(1) to t.minusDays(1)
    "7 din" -> t.minusDays(6) to t
    "Is mahine" -> t.withDayOfMonth(1) to t
    "Pichla mahina" -> t.minusMonths(1).withDayOfMonth(1).let { it to it.withDayOfMonth(it.lengthOfMonth()) }
    "Is saal (FY)" -> LocalDate.of(if (t.monthValue >= 4) t.year else t.year - 1, 4, 1) to t
    else -> t to t
}
