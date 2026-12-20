package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import java.time.LocalDate
import java.util.Locale

/** Old Metal (UR): grahak se liya purana sona / chandi (old_gold) */
@Composable
fun OldMetalScreen(nav: Nav) {
    val og by remember { Repo.live("old_gold") }.collectAsStateWithLifecycle()
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Is mahine") }
    var q by rememberSaveable { mutableStateOf("") }
    val names = remember(cust.docs) { cust.docs.associate { it.str("id") to it.str("name") } }
    val today = LocalDate.now()
    val list = remember(og.docs, tab, q, names) {
        val t = q.trim().lowercase()
        og.docs.filter { it.str("type").ifBlank { "BUY" } == "BUY" }.filter {
            val d = Fmt.day(it["date"])
            (tab == "Sab" || (tab == "Aaj" && d == today) || (tab == "Is mahine" && d != null && d.year == today.year && d.month == today.month)) &&
                (t.isEmpty() || it.str("description").lowercase().contains(t) || (names[it.str("customerId")] ?: "").lowercase().contains(t))
        }.sortedByDescending { Fmt.parse(it["date"])?.toString() ?: "" }
    }
    val gold = list.filter { it.str("metal") != "Silver" }; val silver = list.filter { it.str("metal") == "Silver" }
    fun g(v: Double) = String.format(Locale.US, "%.3f g", v)

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Old Metal (UR)", "Grahak se liya purana maal", onBack = nav::back) { HeaderBtn(label = "Melt / Bechna") { nav.web("oldgold.html") } }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Modifier.weight(1f), "SONA FINE", g(gold.sumOf { it.num("fineWt") }), C.GoldDeep)
                    Stat(Modifier.weight(1f), "CHANDI NET", g(silver.sumOf { it.num("netWt") }), C.Silver)
                    Stat(Modifier.weight(1f), "KUL RAQAM", Fmt.short(list.sumOf { it.num("amount") }), C.Text)
                }
                Seg(listOf("Aaj", "Is mahine", "Sab"), tab, { tab = it })
                SearchBox(q, { q = it }, "Grahak ya saaman")
            }
            Spacer(Modifier.height(6.dp))
            if (!og.loading && (og.fromCache || og.error != null)) OfflineBanner(og.fromCache, og.error)
            if (og.loading) { ShimmerList(); return@Column }
            if (list.isEmpty()) { Empty(Icons.Rounded.Recycling, "Is samay ka koi purana maal nahi"); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                items(list, key = { it.str("_docId") }) { o ->
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(names[o.str("customerId")]?.ifBlank { null } ?: o.str("description").ifBlank { "Purana maal" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(o.str("description"), o.str("purity"), "Net ${g(o.num("netWt"))}", Fmt.dateNoYear(o["date"])).filter { it.isNotBlank() }.joinToString(" • "),
                                    color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Fmt.rs(o.num("amount")), color = C.Purple, style = MaterialTheme.typography.titleSmall)
                                Pill(if (o.str("metal") == "Silver") "Chandi" else "Sona", if (o.str("metal") == "Silver") C.Silver else C.GoldDeep)
                            }
                        }
                    }
                }
            }
        }
    }
}
