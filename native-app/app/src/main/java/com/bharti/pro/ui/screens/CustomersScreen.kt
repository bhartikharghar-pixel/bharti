package com.bharti.pro.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.People
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Avatar
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.HeaderBtn
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.SectionTitle
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

data class CustRow(val c: Doc, val id: String, val due: Double, val loanCount: Int)

@Composable
fun CustomersScreen(nav: Nav) {
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Sab") }
    var newCust by remember { mutableStateOf(false) }

    val rows = remember(cust.docs, sales.docs, loans.docs) {
        val due = HashMap<String, Double>()
        sales.docs.forEach { s ->
            if (s["status"] == "cancelled") return@forEach
            val k = s.str("customerId"); if (k.isNotEmpty()) due[k] = (due[k] ?: 0.0) + s.num("pendingAmount")
        }
        val lc = HashMap<String, Int>()
        loans.docs.forEach { l -> if (l["status"] == "active") { val k = l.str("customerId"); lc[k] = (lc[k] ?: 0) + 1 } }
        cust.docs.map { c -> val id = c.str("id"); CustRow(c, id, due[id] ?: 0.0, lc[id] ?: 0) }.sortedBy { it.c.str("name").lowercase() }
    }
    val shown = remember(rows, q, filter) {
        val qq = q.trim().lowercase(); val digits = qq.filter { it.isDigit() }
        rows.filter { r ->
            (filter == "Sab" || (filter == "Udhari" && r.due > 0.5) || (filter == "Girvi" && r.loanCount > 0)) &&
                (qq.isEmpty() || r.c.str("name").lowercase().contains(qq) || r.c.str("nameHi").contains(q.trim()) ||
                    r.c.str("city").lowercase().contains(qq) || (digits.length >= 3 && r.c.str("mobile").contains(digits)))
        }
    }

    if (newCust) NewCustomerSheet(false, { newCust = false }) { id, _, _ -> nav.go("customer/$id") }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Customers", "${rows.size} grahak", onBack = nav::back) { HeaderBtn(label = "+ Naya") { newCust = true } }
            SearchBox(q, { q = it }, "Naam, mobile ya shahar", Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
            FilterChips(listOf("Sab", "Udhari", "Girvi"), filter, { filter = it },
                mapOf("Udhari" to rows.count { it.due > 0.5 }, "Girvi" to rows.count { it.loanCount > 0 }))
            Spacer(Modifier.height(6.dp))
            CustToolsRow(cust.docs)
            Spacer(Modifier.height(6.dp))
            if (!cust.loading && (cust.fromCache || cust.error != null)) OfflineBanner(cust.fromCache, cust.error)
            if (cust.loading) { ShimmerList(); return@Column }
            if (shown.isEmpty()) { Empty(Icons.Rounded.People, "Koi grahak nahi mila"); return@Column }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding(),
            ) {
                items(shown, key = { it.c.str("_docId") }) { r ->
                    Glass(Modifier.fillMaxWidth().animateItem(), padding = PaddingValues(10.dp), onClick = { nav.go("customer/${r.c.str("_docId")}") }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(r.c.str("name"))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.c.str("name").ifBlank { "Grahak" }, color = C.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(r.c.str("mobile").takeIf { it.isNotBlank() && !it.all { ch -> ch == '0' } }, r.c.str("city").ifBlank { null }).joinToString(" • ").ifEmpty { "—" },
                                    color = C.Text3, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (r.due > 0.5) Pill("Udhari ${Fmt.rs(r.due)}", C.Red)
                                if (r.loanCount > 0) { Spacer(Modifier.height(3.dp)); Pill("${r.loanCount} girvi", C.GoldDeep) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerDetailScreen(nav: Nav, docId: String) {
    val cust by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val sales by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val c = cust.docs.firstOrNull { it.str("_docId") == docId }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            var editC by remember { mutableStateOf(false) }
            if (editC && c != null) EditCustomerSheet(c, { editC = false }) { nav.back() }
            TopBar(c?.str("name") ?: "Customer", c?.str("city")?.ifBlank { null }, onBack = nav::back) { if (c != null && !Repo.isSalesman) HeaderBtn(label = "✏️ Badlo") { editC = true } }
            if (c == null) { if (cust.loading) ShimmerList() else Empty(Icons.Rounded.People, "Grahak nahi mila"); return@Column }
            val id = c.str("id")
            val mySales = remember(sales.docs, id) { sales.docs.filter { it.str("customerId") == id }.sortedByDescending { Fmt.parse(it["date"])?.toString() ?: "" } }
            val myLoans = remember(loans.docs, id) { loans.docs.filter { it.str("customerId") == id }.sortedByDescending { it.num("loanNo") } }
            val ok = mySales.filter { it["status"] != "cancelled" }
            val due = ok.sumOf { it.num("pendingAmount") }
            val mob = c.str("mobile").filter { it.isDigit() }.takeLast(10)

            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(c.str("name"), 50.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.str("name"), color = C.Text, style = MaterialTheme.typography.titleLarge)
                                if (c.str("nameHi").isNotBlank()) Text(c.str("nameHi"), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                                if (mob.isNotBlank()) Text(c.str("mobile"), color = C.Text2, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (mob.length == 10 && !mob.all { it == '0' }) {
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ActBtn(Modifier.weight(1f), Icons.Rounded.Call, "Call", C.Green) { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$mob"))) }
                                ActBtn(Modifier.weight(1f), Icons.AutoMirrored.Rounded.Chat, "WhatsApp", Color(0xFF1DA851)) {
                                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$mob"))) } catch (_: Exception) {}
                                }
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat(Modifier.weight(1f), "UDHARI", Fmt.rs(due), if (due > 0.5) C.Red else C.Green)
                        Stat(Modifier.weight(1f), "KUL KHARID", Fmt.short(ok.sumOf { it.num("grandTotal") }), C.GoldDeep)
                        Stat(Modifier.weight(1f), "GIRVI CHALU", "${myLoans.count { it["status"] == "active" }}", C.Orange)
                    }
                }
                item {
                    Glass(Modifier.fillMaxWidth()) {
                        if (c.str("pan").isNotBlank()) KV("PAN", c.str("pan"))
                        if (c.str("aadhar").isNotBlank()) KV("Aadhaar", "XXXX " + c.str("aadhar").takeLast(4))
                        if (c.str("gstin").isNotBlank()) KV("GSTIN", c.str("gstin"))
                        if (c.num("bcBalance") != 0.0) KV("BC jama", Fmt.rs(c.num("bcBalance")), C.GoldDeep)
                        KV("Grahak bane", Fmt.date(c["joined"]))
                        CustomerPhotoCard(c)
                    }
                }
                item { Cust360Card(c, sales.docs) }
                if (myLoans.isNotEmpty()) {
                    item { SectionTitle("Girvi (${myLoans.size})", Modifier.padding(top = 2.dp)) }
                    items(myLoans, key = { "l" + it.str("_docId") }) { l -> LoanCard(l, inset = false) { nav.go("loan/${l.str("_docId")}") } }
                }
                item { SectionTitle("Bill (${mySales.size})") }
                if (mySales.isEmpty()) item { Text("Abhi koi bill nahi", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp)) }
                items(mySales, key = { "s" + it.str("_docId") }) { s ->
                    Column {
                        SaleCard(s, null) { nav.go("sale/${s.str("_docId")}") }
                        if (!Repo.isSalesman && s["status"] != "cancelled" && s.num("pendingAmount") > 0.005) {
                            var dueOpen by remember { mutableStateOf(false) }
                            Text("💰 Baaki lo (${Fmt.rs(s.num("pendingAmount"))})", color = C.Green, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(start = 8.dp, top = 4.dp).press { dueOpen = true })
                            if (dueOpen) CustDueDialog(s) { dueOpen = false }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActBtn(m: Modifier, icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        m.height(40.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.1f)).press(onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        Text("  $label", color = tint, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Stat(m: Modifier, label: String, value: String, tint: Color) {
    Glass(m, padding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(value, color = tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
