package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.isContra
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import java.time.LocalDate

/** Cashbook: saari paisa entry, samay / IN-OUT / Cash-Bank / category ke filter ke saath */
@Composable
fun CashbookScreen(nav: Nav) {
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf("Is mahine") }
    var dir by rememberSaveable { mutableStateOf("Sab") }
    var mode by rememberSaveable { mutableStateOf("Cash + Bank") }
    var q by rememberSaveable { mutableStateOf("") }
    val nl = rememberNames() // v95
    val shopOp = rememberShopOpening() // v152 offline: dukaan ka opening
    val book = remember(cf.docs, nl, shopOp) { Calc.cashbook(cf.docs, nl::of, shopOp) }
    var contra by remember { mutableStateOf(false) }
    if (contra) ContraSheet { contra = false }
    val today = LocalDate.now()
    val all = remember(book) { book.days.values.flatMap { it.txs } }
    val list = remember(all, period, dir, mode, q) {
        val t = q.trim().lowercase()
        all.filter { x ->
            val d = x.at?.toLocalDate()
            (when (period) {
                "Aaj" -> d == today
                "Kal" -> d == today.minusDays(1)
                "7 din" -> d != null && !d.isBefore(today.minusDays(6))
                "Is mahine" -> d != null && d.year == today.year && d.month == today.month
                "Pichla mahina" -> d != null && today.minusMonths(1).let { p -> d.year == p.year && d.month == p.month }
                else -> true
            }) && (dir == "Sab" || (dir == "IN" && x.isIn) || (dir == "OUT" && !x.isIn)) &&
                (mode == "Cash + Bank" || (mode == "Cash" && x.isCash) || (mode == "Bank / UPI" && !x.isCash)) &&
                (t.isEmpty() || x.title.lowercase().contains(t) || x.category.lowercase().contains(t))
        }.reversed()
    }
    val tin = list.filter { it.isIn && !it.isContra }.sumOf { it.amount }
    val tout = list.filter { !it.isIn && !it.isContra }.sumOf { it.amount }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Cashbook", "Galla ${Fmt.rs(book.cash)} • Bank ${Fmt.rs(book.bank)}", onBack = nav::back) {
                if (!Repo.isSalesman) { HeaderBtn(label = "🔁 Contra") { contra = true }; Spacer(Modifier.width(6.dp)) }
                HeaderBtn(label = "Cash Milan") { nav.go("quick") }
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "AAYA (IN)", Fmt.rs(tin), C.Green)
                    Stat(Modifier.weight(1f), "GAYA (OUT)", Fmt.rs(tout), C.Red)
                    Stat(Modifier.weight(1f), "FARAK", Fmt.rs(tin - tout), if (tin >= tout) C.Green else C.Red)
                }
                Seg(listOf("Sab", "IN", "OUT"), dir, { dir = it })
                SearchBox(q, { q = it }, "Naam, note ya category")
            }
            Spacer(Modifier.height(8.dp))
            FilterChips(listOf("Aaj", "Kal", "7 din", "Is mahine", "Pichla mahina", "Sab"), period, { period = it })
            Spacer(Modifier.height(6.dp))
            FilterChips(listOf("Cash + Bank", "Cash", "Bank / UPI"), mode, { mode = it })
            Spacer(Modifier.height(6.dp))
            if (!cf.loading && (cf.fromCache || cf.error != null)) OfflineBanner(cf.fromCache, cf.error)
            if (cf.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.AccountBalanceWallet, "Koi entry nahi"); return@Column }
            Text("${list.size} entry", color = C.Text2, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list.take(500)) { x ->
                    Glass(Modifier.fillMaxWidth().padding(vertical = 3.dp), padding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)) {
                        TxRow(x, showBal = true)
                        androidx.compose.foundation.layout.Row(Modifier.padding(start = 37.dp, bottom = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(Fmt.date(x.doc["date"]), color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            CashbookDelete(x.doc, nav)
                        }
                    }
                }
                if (list.size > 500) item { Text("Pehli 500 entry dikh rahi hain - samay chhota karein", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
            }
        }
    }
}
