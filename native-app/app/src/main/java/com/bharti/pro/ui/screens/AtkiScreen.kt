package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C
import com.google.firebase.firestore.Source
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private val KHAATA = linkedMapOf(
    "cashflow" to "Cashbook", "merchant_payments" to "Vyapari payment", "merchants" to "Vyapari khaata", "sales" to "Bill",
    "customers" to "Customer", "orders" to "Order", "loans" to "Girvi", "inventory" to "Stock", "purchases" to "Kharidi",
    "deposits" to "Jama", "settings" to "Setting", "old_gold" to "Purana sona", "rate_cuts" to "Rate cut", "salary_payments" to "Salary",
)

private data class Atka(val coll: String, val id: String, val text: String)

/**
 * Atki entry (atki.html ka native roop): is phone ke app me jo likha gaya par abhi Firebase tak nahi pahuncha.
 * "Abhi bhejo" = net aate hi bhejne ka intezaar. "Hatao" = phone ki copy mita kar app dobara kholna (atki entry chali jayegi).
 * Website wale pages (jo app ke andar khulte hain) ki apni alag copy hai — uske liye neeche wala button.
 */
@Composable
fun AtkiScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Atka>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf<Pair<String, Color>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }

    LaunchedEffect(tick) {
        list = null
        val out = ArrayList<Atka>()
        for ((c, name) in KHAATA) {
            try {
                val snap = Repo.db.collection(c).get(Source.CACHE).await()
                snap.documents.filter { it.metadata.hasPendingWrites() }.forEach { d ->
                    val f = d.data ?: emptyMap<String, Any>()
                    val bits = ArrayList<String>()
                    f["amount"]?.takeIf { it.toString().isNotEmpty() }?.let { bits.add(Fmt.rs(anyNum(it))) }
                    (f["type"] as? String)?.let { bits.add(if (it == "IN") "aaya" else if (it == "OUT") "gaya" else it) }
                    listOf("mode", "category", "name", "merchantName", "custName", "customerName", "invoiceNo").forEach { k -> (f[k] as? String)?.takeIf { it.isNotBlank() }?.let { bits.add(it) } }
                    val note = (f["note"] as? String)?.take(140)?.let { "\n$it" } ?: ""
                    out.add(Atka(c, d.id, "$name · " + (bits.joinToString(" · ").ifEmpty { "record ${d.id}" }) + note))
                }
            } catch (_: Exception) { /* cache me khaata nahi */ }
        }
        list = out
    }

    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        confirmButton = {
            TextButton({
                ask = false
                scope.launch {
                    try {
                        Repo.db.terminate().await()
                        Repo.db.clearPersistence().await()
                        android.widget.Toast.makeText(ctx, "Atki entry hata di. App dobara khul raha hai…", android.widget.Toast.LENGTH_LONG).show()
                        val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                        i?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        if (i != null) ctx.startActivity(i)
                        Runtime.getRuntime().exit(0)
                    } catch (e: Exception) {
                        msg = ("Nahi hata: " + (e.message ?: e.toString())) to C.Red
                    }
                }
            }) { Text("Haan, hamesha ke liye hatao", color = C.Red) }
        },
        dismissButton = { TextButton({ ask = false }) { Text("Nahi", color = C.Text2) } },
        title = { Text("Atki entry hatayein?") },
        text = { Text("Ye entry Firebase par NAHI jayegi, hamesha ke liye hat jayegi. App band hokar dobara khulega aur data Firebase se dobara aayega.") },
        containerColor = C.Card,
    )

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Atki Entry", "Jo Firebase tak nahi pahunchi", onBack = nav::back)
            val l = list
            if (l == null) { ShimmerList(4); return@Column }
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
                item {
                    Glass(Modifier.fillMaxWidth(), highlight = l.isNotEmpty()) {
                        Text(if (l.isEmpty()) "✅ Is app me koi atki entry nahi hai. Sab Firebase par ja chuka hai."
                            else "⚠ Is app me ${l.size} kaam atka hai (Firebase par nahi gaya). Net aate hi apne aap chala jayega.",
                            color = if (l.isEmpty()) C.Green else C.Red, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        msg?.let { (t, c) -> Spacer(Modifier.height(6.dp)); Text(t, color = c, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                if (l.isEmpty()) item { Empty(Icons.Rounded.CloudDone, "Sab saaf hai") }
                items(l, key = { it.coll + "/" + it.id }) { a ->
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                        Text("✏️ " + a.text, color = C.Text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (l.isNotEmpty()) {
                    item {
                        FButton("Abhi bhejo (net ka intezaar)", busy = busy) {
                            busy = true; msg = null
                            scope.launch {
                                val ok = withTimeoutOrNull(20_000) { try { Repo.db.waitForPendingWrites().await(); true } catch (_: Exception) { false } }
                                busy = false
                                msg = when (ok) {
                                    true -> "✓ Sab Firebase par pahunch gaya" to C.Green
                                    false -> "Nahi gaya - Firebase ne mana kiya (ijazat / niyam). Malik se baat karein." to C.Red
                                    null -> "Abhi net nahi mila. Net chalu karke dobara dabao." to C.Amber
                                }
                                tick++
                            }
                        }
                    }
                    item { FButton("Hatao (Firebase par nahi jayegi)", brush = C.redBrush, textColor = Color.White) { ask = true } }
                }
                item { FButton("Dobara dekho", brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) { tick++ } }
                item {
                    Text("App ke andar khulne wale website pages (Quick, Settings print wagera) ki copy alag hoti hai:", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }
                item { FButton("Website pages ki atki entry dekho", brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Ink) { nav.web("atki.html") } }
            }
        }
    }
}
