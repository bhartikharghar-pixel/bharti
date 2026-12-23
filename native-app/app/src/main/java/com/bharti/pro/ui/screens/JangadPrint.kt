package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.JangadWriter
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.HtmlPrinter

/** Jangad ki parchi (A4) aur WhatsApp — jangad.html printJ / waJ hubahu */
@Composable
fun JangadPrintRow(j: Doc) {
    val ctx = LocalContext.current
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("🖨 Parchi", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { HtmlPrinter.print(ctx, "Jangad ${j.str("no")}", jangadHtml(j)) })
        if (j.str("mobile").isNotBlank()) Text("💬 WhatsApp", color = C.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { openWhatsApp(ctx, j.str("mobile"), jangadWa(j)) })
    }
}

private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
private fun fmtD(s: String) = if (s.isBlank()) "" else s.split("-").reversed().joinToString("/")
private fun f3(v: Double) = JangadWriter.f3(v)
private fun pcs(i: Doc) = i.num("pcs").let { if (it > 0) (if (it == Math.floor(it)) it.toLong().toString() else it.toString()) else "1" }

fun jangadHtml(j: Doc): String {
    val isL = j.str("dir") == "liya"
    val td = "style=\"border:1px solid #000; padding:5px;\""
    val items = j.list("items")
    val rows = items.mapIndexed { k, i ->
        "<tr><td $td>${k + 1}</td><td $td>${esc(i.str("name"))}</td><td $td>${esc(i.str("barcode"))}${if (i.str("huid").isNotBlank()) "<br>" + esc(i.str("huid")) else ""}</td><td $td>${esc(i.str("purity"))}${if (JangadWriter.isSilv(i)) " चांदी" else ""}</td><td $td>${pcs(i)}</td><td $td align=\"right\">${f3(i.num("wt"))}</td></tr>"
    }.joinToString("")
    return """<!DOCTYPE html><html><head><meta charset="utf-8"><style>@page{size:A4;margin:12mm}body{margin:0}</style></head><body>
<div style="max-width:700px; margin:0 auto; border:2px solid #6c1122; padding:14px; font-family:Arial; color:#000;">
<div style="text-align:center; color:#6c1122;">${com.bharti.pro.data.Shop.logoHtml()}<div style="font-size:26px; font-weight:900;">${esc((com.bharti.pro.data.Shop.logoTop + " " + com.bharti.pro.data.Shop.logoSub).trim())}</div><div style="font-size:11px;">${if (com.bharti.pro.data.Cloud.OFFLINE) esc(com.bharti.pro.data.Shop.p.address.replace(Regex(",?\\s*\n+\\s*"), ", ")) else "प्लॉट नं.डी ५६, गोखले स्कुल समोर, सेक्टर १२, खारघर, नवी मुंबई"}</div></div>
<div style="text-align:center; font-weight:800; margin:8px 0; font-size:15px;">जांगड़ / APPROVAL ${if (isL) "(माल लिया)" else "(माल दिया)"}</div>
<div style="display:flex; justify-content:space-between; font-size:12px; margin-bottom:8px;"><span><b>No:</b> ${esc(j.str("no"))}</span><span><b>Date:</b> ${fmtD(j.str("date"))}</span></div>
<div style="font-size:13px; margin-bottom:8px;"><b>${if (isL) "Maal dene wale" else "Maal lene wale"}:</b> ${esc(j.str("party"))} ${if (j.str("mobile").isNotBlank()) "(" + esc(j.str("mobile")) + ")" else ""}</div>
<table style="width:100%; border-collapse:collapse; font-size:12px;"><tr style="background:#eee;"><th $td>#</th><th $td>Maal</th><th $td>Barcode / HUID</th><th $td>Purity</th><th $td>Pcs</th><th $td>Wazan (g)</th></tr>
$rows
<tr><td $td colspan="5" align="right"><b>KUL</b></td><td $td align="right"><b>${JangadWriter.wtTxt(items)}</b></td></tr></table>
${if (j.str("note").isNotBlank()) "<div style=\"font-size:12px; margin-top:6px;\">Note: ${esc(j.str("note"))}</div>" else ""}
<div style="font-size:11px; margin-top:8px;">Upar likha maal sahi haalat me ${if (isL) "liya" else "diya"}. Ye maal bikri nahi hai, sirf dikhane (approval) ke liye hai.</div>
<div style="display:flex; justify-content:space-between; margin-top:35px; font-size:12px; font-weight:bold;"><span>${if (isL) "Dene wale" else "Lene wale"} ki sahi</span><span>For ${esc(com.bharti.pro.data.Shop.name)}</span></div></div>
</body></html>"""
}

fun jangadWa(j: Doc): String {
    val lines = j.list("items").mapIndexed { k, i ->
        val st = i.str("status")
        "${k + 1}. ${i.str("name")}${if (i.str("barcode").isNotBlank()) " (" + i.str("barcode") + ")" else ""} ${i.str("purity")}${if (JangadWriter.isSilv(i)) " Chaandi" else ""} - ${f3(i.num("wt"))}g${if (st != "out") " [" + (if (st == "returned") "wapas" else "rakh liya") + "]" else ""}"
    }.joinToString("\n")
    return "*${com.bharti.pro.data.Shop.name} - Jangad ${j.str("no")}*\nDate: ${fmtD(j.str("date"))}\n${if (j.str("dir") == "liya") "Aapka maal humare paas" else "Humara maal aapke paas"}:\n$lines\nKul: ${JangadWriter.wtTxt(j.list("items"))}"
}
