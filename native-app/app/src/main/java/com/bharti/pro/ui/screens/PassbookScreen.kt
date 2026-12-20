package com.bharti.pro.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassbookScreen(nav: Nav) {
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val book = remember(cf.docs) { Calc.cashbook(cf.docs) }
    var dayStr by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day = LocalDate.parse(dayStr)
    var pick by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf(true) }

    if (pick) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { dayStr = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    pick = false
                }) { Text("Theek hai", color = C.Gold) }
            },
            dismissButton = { TextButton({ pick = false }) { Text("Band", color = C.Text2) } },
            colors = DatePickerDefaults.colors(containerColor = C.Surface),
        ) { DatePicker(st, colors = DatePickerDefaults.colors(containerColor = C.Surface, selectedDayContainerColor = C.Gold, todayDateBorderColor = C.Gold, selectedDayContentColor = Color(0xFF2A1A00))) }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Passbook", "Rokad aur bank ka roz ka hisaab", onBack = nav::back)
            OfflineBanner(!cf.loading && cf.fromCache, cf.error)

            // Din badlo
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Icons.Rounded.ChevronLeft) { forward = false; dayStr = day.minusDays(1).toString() }
                Row(
                    Modifier.weight(1f).padding(horizontal = 10.dp).height(48.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color(0x14FFFFFF)).press { pick = true },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = C.Gold, modifier = Modifier.size(18.dp))
                    Text("  " + Fmt.dayTitle(day) + if (day == LocalDate.now()) "  •  " + Fmt.date(day.toString()) else "", color = C.Text, style = MaterialTheme.typography.titleSmall)
                }
                RoundBtn(Icons.Rounded.ChevronRight, enabled = day < LocalDate.now()) { forward = true; dayStr = day.plusDays(1).toString() }
            }

            if (cf.loading) { Spacer(Modifier.height(12.dp)); ShimmerList(); return@Column }

            AnimatedContent(
                day, label = "day",
                transitionSpec = {
                    val d = if (forward) 1 else -1
                    (slideInHorizontally(tween(260)) { it / 5 * d } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 5 * d } + fadeOut(tween(160)))
                },
            ) { d ->
                val db = book.dayOf(d)
                LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
                    item {
                        Glass(Modifier.padding(16.dp).fillMaxWidth()) {
                            Row {
                                Column(Modifier.weight(1f)) {
                                    Text("GALLA (CASH)", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                                    KV("Shuru", Fmt.rs(db.openCash)); KV("Band", Fmt.rs(db.closeCash), C.Green, bold = true)
                                }
                                Spacer(Modifier.size(18.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("BANK / UPI", color = C.Text3, style = MaterialTheme.typography.labelSmall)
                                    KV("Shuru", Fmt.rs(db.openBank)); KV("Band", Fmt.rs(db.closeBank), C.Blue, bold = true)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Total(Modifier.weight(1f), "Aaya", db.totalIn, C.Green)
                                Total(Modifier.weight(1f), "Gaya", db.totalOut, C.Red)
                            }
                        }
                    }
                    if (db.txs.isEmpty()) item { Empty(Icons.AutoMirrored.Rounded.ReceiptLong, "Is din koi entry nahi", "Upar se doosra din chuniye") }
                    else item {
                        Glass(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
                            db.txs.reversed().forEach { TxRow(it, showBal = true) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Total(m: Modifier, label: String, v: Double, c: Color) {
    Column(m.clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.10f)).padding(12.dp)) {
        Text(label, color = c, style = MaterialTheme.typography.labelMedium)
        Text(Fmt.rs(v), color = C.Text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun RoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color(0x14FFFFFF)).press(if (enabled) onClick else null),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) C.Text else C.Text3) }
}
