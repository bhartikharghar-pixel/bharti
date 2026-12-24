package com.bharti.pro.ui.screens

import com.bharti.pro.ui.components.AppSheet
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.k
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.io.File
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** inventory.html getCleanDisplayBarcode */
fun cleanBarcode(b: String) = b.trim().replace(Regex("-REM-[A-Za-z0-9]+$", RegexOption.IGNORE_CASE), "").replace(Regex("-EXT-[A-Za-z0-9]+$", RegexOption.IGNORE_CASE), "")

/** JS ka `a || b || c` (khaali / 0 / false chhod kar pehla) */
private fun jsOr(vararg v: Any?): Any? = v.firstOrNull { it != null && it != "" && it != false && !(it is Number && it.toDouble() == 0.0) } ?: v.lastOrNull()
private fun jsStr(v: Any?): String = when (v) {
    null -> ""
    is Double -> if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
    is Float -> jsStr(v.toDouble())
    is Number -> v.toString()
    else -> v.toString()
}

private class StockDocRow(val docNo: String, val inn: Boolean, val date: String, var count: Int = 0, var gross: Double = 0.0, val items: MutableList<Doc> = mutableListOf(), var cancelled: Boolean = true)

/** inventory.html openDocHistoryModal: har IN (docNo) aur OUT (removeDocNo) parchi */
private fun stockDocs(inv: List<Doc>): List<StockDocRow> {
    val m = LinkedHashMap<String, StockDocRow>()
    inv.forEach { i ->
        val pcs = anyNum(i["pieces"]).toInt().let { if (it == 0) 1 else it }
        val g = anyNum(jsOr(i["grossWt"], i["weight"], 0))
        if (i.str("docNo").isNotBlank()) {
            val d = m.getOrPut("IN|" + i.str("docNo")) { StockDocRow(i.str("docNo"), true, i.str("addedDate")) }
            d.count += pcs; d.gross += g; d.items += i; if (i.str("status") != "cancelled") d.cancelled = false
        }
        if (i.str("removeDocNo").isNotBlank()) {
            val d = m.getOrPut("OUT|" + i.str("removeDocNo")) { StockDocRow(i.str("removeDocNo"), false, i.str("removeDate")) }
            d.count += pcs; d.gross += g; d.items += i; if (i["removeCancelled"] != true) d.cancelled = false
        }
    }
    return m.values.sortedByDescending { Fmt.parse(it.date)?.k() ?: 0L }
}

/** v154 offline: tag banane wali parchi poori ulti hoti hai (StockFix.cancelDoc) */
private fun tagUndo(d: StockDocRow) = com.bharti.pro.data.Cloud.OFFLINE && d.docNo.startsWith("EXT-")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockHistorySheet(inv: List<Doc>, onClose: () -> Unit) {
    val docs = remember(inv) { stockDocs(inv) }
    var open by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var editDoc by remember { mutableStateOf<StockDocRow?>(null) }
    var askCancel by remember { mutableStateOf<StockDocRow?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val job = remember { InvJob() }
    InvJobHost(job)
    editDoc?.let { d -> StockDocEditSheet(d.docNo, d.items.toList()) { editDoc = null } }
    askCancel?.let { d ->
        val ids = d.items.map { it.str("id").ifBlank { it.str("_docId") } }
        androidx.compose.material3.AlertDialog(onDismissRequest = { askCancel = null }, containerColor = C.Card,
            text = { Text(if (tagUndo(d)) "Tag wali parchi [${d.docNo}] cancel karein? Isme bane saare tag radd ho jayenge aur unka wazan wapas loose maal me jud jayega."
                else if (d.inn) "Parchi [${d.docNo}] poori cancel karein? Iske saare item cancelled ho jayenge.\n\nKul item: ${d.items.size}"
                else "Hatane wali parchi [${d.docNo}] cancel karke ye maal wapas stock me laayein?\n\nKul item: ${d.items.size}") },
            confirmButton = { androidx.compose.material3.TextButton({
                askCancel = null; busy = d.docNo
                scope.launch {
                    try {
                        if (com.bharti.pro.data.Cloud.OFFLINE) com.bharti.pro.data.StockFix.cancelDoc(d.docNo, d.inn) // v154
                        else job.run(if (d.inn) StockDocJs.cancelIn(ids) else StockDocJs.cancelOut(ids))
                        Toast.makeText(ctx, if (tagUndo(d)) "Tag radd, wazan wapas loose me" else if (d.inn) "Parchi cancel ho gayi" else "Maal wapas stock me aa gaya", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) { Toast.makeText(ctx, "Nahi hua: " + (e.message ?: ""), Toast.LENGTH_LONG).show() }
                    finally { busy = null }
                }
            }) { Text("Haan", color = C.Red) } },
            dismissButton = { androidx.compose.material3.TextButton({ askCancel = null }) { Text("Nahi", color = C.Text2) } })
    }
    AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 18.dp).navigationBarsPadding()) {
            Text("Stock History (parchi)", color = C.Ink, style = MaterialTheme.typography.titleLarge)
            Text("Har aane (STOCK IN) aur hatane (STOCK REMOVED) ki parchi. Dabao = us parchi ka maal.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            if (docs.isEmpty()) Text("Koi parchi nahi mili.", color = C.Text2, style = MaterialTheme.typography.bodyMedium)
            LazyColumn(Modifier.fillMaxWidth().height(520.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(docs, key = { (if (it.inn) "I" else "O") + it.docNo }) { d ->
                    val k = (if (d.inn) "I" else "O") + d.docNo
                    Column(Modifier.fillMaxWidth().press { open = if (open == k) null else k }.padding(vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(d.docNo, color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(if (d.date.isNotBlank()) Fmt.date(d.date) + "  " + Fmt.time(d.date) else "-", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${d.count} pcs • ${String.format(java.util.Locale.US, "%.3f", d.gross)} g", color = C.Text, style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Pill(if (d.inn) "STOCK IN" else "STOCK REMOVED", if (d.inn) C.Green else C.Red)
                                    if (d.cancelled) Pill("CANCELLED", C.Text3)
                                }
                            }
                        }
                        if (open == k && !d.cancelled && !com.bharti.pro.data.Repo.isSalesman) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 6.dp, start = 6.dp)) {
                            if (busy == d.docNo) Text("Ho raha hai…", color = C.Text3, style = MaterialTheme.typography.labelLarge)
                            else {
                                Text("✏️ Edit", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { if (!job.busy) editDoc = d })
                                Text("↩ Cancel", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press {
                                    if (job.busy) return@press
                                    if (d.inn && d.items.any { it.str("status") in setOf("sold", "removed", "order_reserved") })
                                        Toast.makeText(ctx, "Ye parchi cancel nahi ho sakti! Iska kuch maal bik gaya, order me rakha hai ya hata diya gaya hai.", Toast.LENGTH_LONG).show()
                                    else askCancel = d
                                })
                            }
                        }
                        if (open == k) d.items.forEach { i ->
                            Text("• ${if (i.str("barcode").startsWith("LOOSE")) i.str("subFolder").ifBlank { i.str("name") } else cleanBarcode(i.str("barcode"))}  ${i.str("category")}  ${i.str("purity")}  " +
                                String.format(java.util.Locale.US, "%.3f g", anyNum(jsOr(i["grossWt"], i["weight"], 0))),
                                color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                        }
                    }
                }
            }
        }
    }
}

/** inventory.html exportInventoryCSV: poora stock CSV, WhatsApp / Drive par bhejo */
fun exportStockCsv(ctx: Context, inv: List<Doc>) {
    if (inv.isEmpty()) { Toast.makeText(ctx, "Stock me kuch nahi hai", Toast.LENGTH_SHORT).show(); return }
    fun cell(v: Any?): String { val s = jsStr(v); return if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s }
    val dfmt = DateTimeFormatter.ofPattern("d/M/yyyy")
    val sb = StringBuilder("Barcode,HUID,Metal,Category,Sub-Category,Name,Purity,Pieces,Gross Wt,Stone Wt,Net Wt,Fine Wt,Status,Order Ref,Added Date,Document No,Remove Doc No\n")
    inv.forEach { r ->
        val rDate = Fmt.parse(r["addedDate"])?.let { try { it.atZone(ZoneId.systemDefault()).toLocalDate().format(dfmt) } catch (_: Exception) { "" } } ?: ""
        val metal = r.str("metal").ifBlank { if (Calc.isSilver(r)) "Silver" else "Gold" }
        sb.append(listOf(cleanBarcode(r.str("barcode")), r["huid"], metal, r["category"], r["subFolder"], r["name"], r["purity"], jsOr(r["pieces"], 1),
            jsOr(r["grossWt"], r["weight"], 0), jsOr(r["stoneWt"], 0), jsOr(r["netWt"], r["weight"], 0), jsOr(r["fineWt"], 0), r["status"], r["reservedInvoiceNo"],
            rDate, r["docNo"], r["removeDocNo"]).joinToString(",") { cell(if (it == null || it == false) "" else it) }).append("\n")
    }
    try {
        val f = File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "Inventory_Export_${LocalDate.now()}.csv")
        f.writeText(sb.toString())
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "${com.bharti.pro.data.Shop.name} - Stock ${LocalDate.now()}").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Stock Excel (CSV) bhejo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { Toast.makeText(ctx, "File nahi bani: ${e.message}", Toast.LENGTH_LONG).show() }
}
