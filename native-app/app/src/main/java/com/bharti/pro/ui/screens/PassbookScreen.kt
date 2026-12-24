package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Divider
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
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
    val nl = rememberNames() // v95
    val shopOp = rememberShopOpening() // v152 offline: dukaan ka opening
    val book = remember(cf.docs, nl, shopOp) { Calc.cashbook(cf.docs, nl::of, shopOp) }
    var dayStr by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day = LocalDate.parse(dayStr)
    var pick by remember { mutableStateOf(false) }

    if (pick) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { dayStr = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    pick = false
                }) { Text("Theek hai", color = C.Ink) }
            },
            dismissButton = { TextButton({ pick = false }) { Text("Band", color = C.Text2) } },
            colors = DatePickerDefaults.colors(containerColor = C.Card),
        ) { DatePicker(st, colors = DatePickerDefaults.colors(containerColor = C.Card, selectedDayContainerColor = C.Ink, selectedDayContentColor = C.Gold, todayDateBorderColor = C.Gold)) }
    }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Passbook", "Galla aur Bank ka roz ka hisaab", onBack = nav::back)
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Icons.Rounded.ChevronLeft) { dayStr = day.minusDays(1).toString() }
                Row(
                    Modifier.weight(1f).padding(horizontal = 8.dp).height(40.dp).clip(RoundedCornerShape(12.dp))
                        .background(C.Card).border(1.dp, C.Stroke, RoundedCornerShape(12.dp)).press { pick = true },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = C.GoldDeep, modifier = Modifier.size(17.dp))
                    Text("  " + Fmt.dayTitle(day) + if (day == LocalDate.now()) " • " + Fmt.date(day.toString()) else "", color = C.Text, style = MaterialTheme.typography.titleSmall)
                }
                RoundBtn(Icons.Rounded.ChevronRight, enabled = day < LocalDate.now()) { dayStr = day.plusDays(1).toString() }
            }
            if (!cf.loading && (cf.fromCache || cf.error != null)) OfflineBanner(cf.fromCache, cf.error)
            if (cf.loading) { ShimmerList(); return@Column }
            val db = book.dayOf(day)
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Bal(Modifier.weight(1f), "GALLA", db.openCash, db.closeCash, C.Green)
                            Bal(Modifier.weight(1f), "BANK / UPI", db.openBank, db.closeBank, C.Blue)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Text("IN: ${Fmt.rs(db.totalIn)}", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Text("OUT: ${Fmt.rs(db.totalOut)}", color = C.Red, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (db.txs.isEmpty()) item { Empty(Icons.AutoMirrored.Rounded.ReceiptLong, "Is din koi entry nahi") }
                else item {
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        val dups = remember(db.txs) { com.bharti.pro.data.CashDelete.dupIds(db.txs.map { it.doc }) }
                        db.txs.reversed().forEachIndexed { i, t ->
                            if (i > 0) Divider(); TxRow(t, showBal = true)
                            val id = t.doc["_docId"]?.toString() ?: t.doc["id"]?.toString() ?: ""
                            val canDel = com.bharti.pro.data.CashDelete.passbookDeletable(t.doc)
                            if (!Repo.isSalesman && (canDel || id in dups)) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.End) { PassbookDelete(t.doc, !canDel && id in dups, cf.docs) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Bal(m: Modifier, label: String, open: Double, close: Double, tint: Color) {
    Column(m.clip(RoundedCornerShape(11.dp)).background(C.Field).padding(10.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelSmall)
        Text(Fmt.rs(close), color = tint, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Shuru ${Fmt.rs(open)}", color = C.Text3, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun RoundBtn(icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(C.Card).border(1.dp, C.Stroke, CircleShape).press(if (enabled) onClick else null),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) C.Text else C.Text3) }
}
