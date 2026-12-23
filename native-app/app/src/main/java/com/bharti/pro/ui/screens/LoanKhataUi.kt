package com.bharti.pro.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.LoanKhata
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** Girvi > grahak: Card ya Khata, isi phone me yaad rehta hai */
object GirviLook {
    private fun p(ctx: Context) = ctx.getSharedPreferences("bj", Context.MODE_PRIVATE)
    fun get(ctx: Context, key: String = "bj_girvi_look"): String = if (p(ctx).getString(key, "Card") == "Khata") "Khata" else "Card"
    fun set(ctx: Context, v: String, key: String = "bj_girvi_look") = p(ctx).edit().putString(key, v).apply()
}

/** true = off girvi ki line: likhai kati hui aur halki */
private val LocalKata = compositionLocalOf { false }

/** v137: "Show off girvi (3)": dabao to off girvi dikhen, phir dabao to chhupen */
@Composable
fun OffGirviBtn(n: Int, on: Boolean, m: Modifier = Modifier, what: String = "off girvi", onClick: () -> Unit) {
    val sh = RoundedCornerShape(10.dp)
    Box(m.fillMaxWidth().clip(sh).background(if (on) C.GoldSoft else C.Card).border(1.dp, if (on) C.Gold else C.Stroke, sh).press(onClick).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text((if (on) "Hide " else "Show ") + "$what ($n)", color = if (on) C.GoldDeep else C.Text2, style = MaterialTheme.typography.labelLarge)
    }
}

fun offLabel(date: String?) = "OFF" + if (date.isNullOrBlank()) "" else " • $date"

internal val BahiNavy = Color(0xFF14305C)
internal val BahiLal = Color(0xFFC1272D)
private const val JW = 0.76f
private fun g3(v: Double) = String.format(java.util.Locale.US, "%.3fg", v)
private fun mahine(n: Int) = if (n == 1) "1 mahina" else "$n mahine"

/** v136: grahak ki chalu girvi ka Jama | Nama khata (malik ke bheje namune jaisa) */
@Composable
fun LoanKhataView(o: LoanKhata.Out, showOff: Boolean, name: String, mobile: String, onOpen: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp), modifier = Modifier.navigationBarsPadding()) {
        item {
            Column(Modifier.fillMaxWidth().background(C.Card).border(1.dp, BahiNavy).padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name + if (mobile.isNotBlank()) " ($mobile)" else "", color = BahiNavy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Hisab Date: ${Fmt.date(java.time.LocalDate.now())}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                Text("गिरवी जमा-नामा खाता", color = BahiNavy, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (o.rows.isEmpty()) item {
            Text("Is grahak ki koi chalu girvi nahi hai.", color = C.Text2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp))
        } else {
            item {
                BahiRow(jama = { BahiHead("JAMA", "Wapas jama") }, nama = { BahiHead("NAMA", "Diya hua paisa + byaaj") })
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(BahiLal))
            }
            items(o.rows, key = { it.docId }) { r -> BahiRow(Modifier.press { onOpen(r.docId) }, { JamaSide(r) }, { NamaSide(r) }) }
            item {
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(BahiLal))
                BahiRow(jama = { BahiBold("Kul jama"); BahiBold(Fmt.rs(o.jama), C.Jama) },
                    nama = { BahiBold("${o.rows.size} girvi" + if (o.weight > 0) " • ${g3(o.weight)}" else ""); BahiSmall("Mool ${Fmt.rs(o.mool)}"); BahiSmall("Byaaj ${Fmt.rs(o.byaaj)}") })
            }
            item {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).background(C.Card).border(1.5.dp, BahiLal).padding(3.dp).border(1.dp, BahiNavy).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("KUL HISAB", color = BahiNavy, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    BahiLine("Kul mool", Fmt.rs(o.mool)); BahiLine("Kul byaaj", "+ " + Fmt.rs(o.byaaj)); BahiLine("Kul jama", "− " + Fmt.rs(o.jama), C.Jama)
                    BahiLine("Kul lena", Fmt.rs(o.baaki), BahiLal, true)
                }
            }
        }
        if (showOff && o.off.isNotEmpty()) {
            item { Text("Off girvi (kul hisab me nahi judi)", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 4.dp)) }
            items(o.off, key = { it.docId }) { r ->
                BahiRow(Modifier.press { onOpen(r.docId) }, { BahiKata { JamaSide(r) } }, {
                    Text(offLabel(r.offDate), color = C.Green, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    BahiKata { NamaSide(r) }
                })
            }
        }
    }
}

@Composable
internal fun BahiKata(c: @Composable () -> Unit) = CompositionLocalProvider(LocalKata provides true, content = c)

@Composable
private fun JamaSide(r: LoanKhata.Row) {
    BahiBold("#${r.no}", BahiNavy)
    if (r.jama.isEmpty()) Text("—", color = C.Text3, style = MaterialTheme.typography.bodySmall)
    r.jama.forEach { j ->
        BahiBold(Fmt.rs(j.amount), C.Jama)
        BahiSmall("${j.date} • ${j.mode}")
        if (j.toInt > 0) BahiSmall("Byaaj ${Fmt.rs(j.toInt)}")
        if (j.toPrin > 0) BahiSmall("Mool ${Fmt.rs(j.toPrin)}")
    }
}

@Composable
private fun NamaSide(r: LoanKhata.Row) {
    BahiBold("${Fmt.indian(Math.round(r.main.amount))} ) ${r.main.date} ( ${r.item}" + if (r.weight > 0) " ${g3(r.weight)}" else "")
    Row {
        BahiSmall("${r.rate}% / mahina")
        if (r.overdue) Text("  Due nikla", color = BahiLal, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
    ByaajLines(r.main.byaaj)
    r.tops.forEach { t -> BahiBold("+ ${Fmt.indian(Math.round(t.amount))} ) ${t.date} ( Top-up", C.Amber); ByaajLines(t.byaaj) }
    if (r.offDate == null) Text("Baaki ${Fmt.rs(r.baaki)}", color = BahiLal, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
}

@Composable
private fun ByaajLines(b: List<LoanKhata.Byaaj>) = b.forEach { x ->
    BahiSmall("${mahine(x.months)} × ${Fmt.rs(x.each)} = ${Fmt.rs(x.total)}")
    if (x.discAmt > 0) BahiSmall("Chhoot ${x.discDays} din (−${Fmt.rs(x.discAmt)})", C.Green)
}

/** Ek line: Jama | Nama, beech me do lakeer */
@Composable
internal fun BahiRow(m: Modifier = Modifier, jama: @Composable () -> Unit, nama: @Composable () -> Unit, jw: Float = JW) {
    Row(m.fillMaxWidth().height(IntrinsicSize.Min).background(C.Card).border(0.5.dp, BahiNavy)) {
        Column(Modifier.weight(jw).padding(horizontal = 7.dp, vertical = 7.dp)) { jama() }
        Box(Modifier.width(1.dp).fillMaxHeight().background(BahiLal))
        Box(Modifier.width(2.dp))
        Box(Modifier.width(1.dp).fillMaxHeight().background(BahiLal))
        Column(Modifier.weight(2f - jw).padding(horizontal = 7.dp, vertical = 7.dp)) { nama() }
    }
}

@Composable
internal fun BahiHead(t: String, s: String) {
    Text(t, color = BahiNavy, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(s, color = C.Text2, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}
@Composable internal fun BahiBold(t: String, c: Color = C.Text) = Text(t, color = if (LocalKata.current) C.Text3 else c, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textDecoration = if (LocalKata.current) TextDecoration.LineThrough else null)
@Composable internal fun BahiSmall(t: String, c: Color = C.Text2, lines: Int = Int.MAX_VALUE) = Text(t, maxLines = lines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = if (LocalKata.current) C.Text3 else c, style = MaterialTheme.typography.bodySmall, textDecoration = if (LocalKata.current) TextDecoration.LineThrough else null)
@Composable
internal fun BahiLine(k: String, v: String, c: Color = C.Text, big: Boolean = false) = Row(Modifier.fillMaxWidth()) {
    val st = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    Text(k, color = if (big) C.Text else C.Text2, style = st, modifier = Modifier.weight(1f))
    Text(v, color = c, style = st, fontWeight = FontWeight.Bold)
}
