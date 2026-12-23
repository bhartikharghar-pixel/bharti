package com.bharti.pro.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.GstReport
import com.bharti.pro.data.Repo
import com.bharti.pro.data.Rep
import com.bharti.pro.data.Xlsx
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth

/** Reports > GST: mahine ki GSTR-1 + 3B (reports.html CA / GST jaisa) aur Excel banakar bhejo (WhatsApp / Gmail / Drive) */
@Composable
fun GstPanel(data: Rep.Data) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val fmt by remember { Repo.setting("bill_print_format") }.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var busy by remember { mutableStateOf(false) }
    val ym = YearMonth.parse(month)
    val sh = remember(fmt) { GstReport.shop(fmt) }
    val g = remember(data, month, sh) { GstReport.data(data, month, sh) }

    fun excel() {
        if (g.inv.isEmpty() && g.purch.isEmpty() && g.estCnt == 0) { Toast.makeText(ctx, "Is mahine me koi bill ya khareedi nahi", Toast.LENGTH_LONG).show(); return }
        busy = true
        scope.launch {
            try {
                val f = withContext(Dispatchers.IO) {
                    val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
                    File(dir, "GST_${g.sh.gstin}_${g.m}.xlsx").also { it.delete(); Xlsx.write(it, GstReport.sheets(g)) }
                }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                val send = Intent(Intent.ACTION_SEND).setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, "${com.bharti.pro.data.Shop.name} - GST ${GstReport.mName(g.m)} (GSTR-1 / 3B)")
                    .putExtra(Intent.EXTRA_TEXT, "Namaste Sir,\n\n${com.bharti.pro.data.Shop.name} (GSTIN ${g.sh.gstin}) ki ${GstReport.mName(g.m)} ki GST report (GSTR-1 aur 3B ke hisaab se, bikri aur khareedi) attach hai.\n\nDhanyawad,\n${com.bharti.pro.data.Shop.name}")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(send, "GST Excel bhejo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { Toast.makeText(ctx, "Excel nahi bani: ${e.message}", Toast.LENGTH_LONG).show() } finally { busy = false }
        }
    }

    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.navigationBarsPadding()) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft) { month = ym.minusMonths(1).toString() }
                Text(GstReport.mName(month), color = C.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                RoundIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, enabled = ym < YearMonth.now()) { month = ym.plusMonths(1).toString() }
            }
            Text("Dukaan GSTIN: ${g.sh.gstin} · ${GstReport.posName(g.sh.state)}", color = C.Text3, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.Center)
        }
        if (g.warn.isNotEmpty()) item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("Dhyan do (${g.warn.size})")
                g.warn.forEach { Text("• $it", color = C.Orange, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("GSTR-1 (Bikri) · ${g.inv.size} GST bill")
                Line2("B2B (${g.b2b.size} bill)", Fmt.rs(g.b2b.sumOf { it.taxable }), sub = "GST " + Fmt.rs(g.b2b.sumOf { it.gst }))
                Line2("B2C (${g.b2c.size} bill)", Fmt.rs(g.b2c.sumOf { it.taxable }), sub = "GST " + Fmt.rs(g.b2c.sumOf { it.gst }))
                Line2("Kul taxable", Fmt.rs(g.outTaxable), bold = true)
                Line2("CGST + SGST", Fmt.rs(g.outGst / 2) + " + " + Fmt.rs(g.outGst / 2))
                if (g.cn.isNotEmpty()) Line2("Credit note (${g.cn.size}, banana hai)", "−" + Fmt.rs(g.cnTaxable), C.Red)
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("GSTR-3B (andaaz)")
                Line2("3.1(a) Bikri taxable", Fmt.rs(g.netTaxable))
                Line2("ITC (${g.itc.size} khareedi)", Fmt.rs(g.itcCgst + g.itcSgst + g.itcIgst), C.Green)
                Line2("Net bharna CGST", Fmt.rs(g.payCgst), bold = true)
                Line2("Net bharna SGST", Fmt.rs(g.paySgst), bold = true)
                if (g.payIgst != 0.0) Line2("IGST", Fmt.rs(g.payIgst))
            }
        }
        item {
            Glass(Modifier.fillMaxWidth()) {
                CardTitle("GST report me nahi")
                Line2("Estimate (bina GST) bill: ${g.estCnt}", Fmt.rs(g.estAmt))
                Line2("Repair bill: ${g.repCnt}", Fmt.rs(g.repAmt))
                Line2("Purana sona liya (URD): ${g.urd.size}", Fmt.rs(g.urd.sumOf { it.amt }))
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            FButton("Excel banao aur bhejo", busy = busy) { excel() }
            Text("Excel me 11 sheet: Saar, b2b, b2cs, hsn, docs, credit note, Bill list, Khareedi (ITC), Purana sona. CA ko WhatsApp ya Gmail se bhej sakte ho.",
                color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
