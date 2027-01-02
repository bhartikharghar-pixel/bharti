package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.LocalDate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.QuickCash
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.QuickKhaane
import com.bharti.pro.data.QuickWarn
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.bharti.pro.ui.theme.Poppins

/**
 * v121: compact naya look (chhota text, gehre rang, ek line ka kaala header). Kram website jaisa hi: closing, Jama | Naame aamne-samne, sona.
 * v114: Quick Book bilkul website (quick.html) jaisa dikhna: Closing ka dabba + Opening / Jama / Naame,
 * phir baayein CASH IN (Jama) aur daayein CASH OUT (Nama) aamne-samne, neeche Metal Daybook aur Grand Tally.
 * Sirf dikhawa; hisaab QuickCash / QuickDay / QuickKhaane ka.
 */

/** Order list kholte hi ye order kholo */
object OrderOpen { val id = androidx.compose.runtime.mutableStateOf<String?>(null) }

private val W = FontWeight.Bold
private val Cash = Color(0xFF2E7D32)
private val BankC = Color(0xFF1976D2)
private val InC = C.Jama
private val OutC = C.Naame
private val Dim = C.Text2

@Composable
private fun T(s: String, size: Float, color: Color = Color(0xFF222222), w: FontWeight = FontWeight.SemiBold, m: Modifier = Modifier, max: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(com.bharti.pro.data.tr(s), modifier = m, color = color, fontSize = size.sp, lineHeight = (size * 1.28f).sp,
        fontWeight = w, fontFamily = Poppins, maxLines = max, overflow = TextOverflow.Ellipsis, textAlign = align)

private fun n(v: Double) = QuickDay.fmtNum(v)
private fun g(v: Double) = String.format(java.util.Locale.US, "%.3fg", v)

/** khaane ka chhota naam (website .ab-t) */
private val SEC = mapOf("Sale" to "Sale", "Girvi Chhudaya" to "Girvi", "Girvi Diya" to "Girvi Diya", "Order In" to "Order", "SaleDueRecv" to "Udhari Aayi", "SaleDueGiven" to "Udhari Diya", "SaleReturn" to "Maal Wapas", "Repair In" to "Repair", "Repair Out" to "Repair", "BC In" to "BC", "BC Out" to "BC", "Vyapari Aaya" to "Vyapari", "Vyapari Diya" to "Vyapari", "Purchase" to "Purchase", "PurchaseDue" to "Vyapari Udhari", "Other In" to "Other", "Other Out" to "Kharcha", "OldGold" to "Old Gold", "KarigarIn" to "Karigar Maal", "KarigarOut" to "Karigar Sona", "JangadIn" to "Jangad", "JangadOut" to "Jangad", "MeltIn" to "Refinery", "MeltOut" to "Refinery")
private val EN = mapOf("SaleDueRecv" to "Dues received", "SaleDueGiven" to "Customer dues", "SaleReturn" to "Goods returned", "Girvi Chhudaya" to "Gold loan", "Girvi Diya" to "Loan given", "Vyapari Aaya" to "Merchant", "Vyapari Diya" to "Merchant",
    "PurchaseDue" to "Merchant credit", "Other Out" to "Expense", "KarigarIn" to "Karigar goods", "KarigarOut" to "Karigar gold")
/** v116: khaane ka naam Settings ki bhasha me */
private fun secName(k: String, d: String): String = when (com.bharti.pro.data.Lang.code) {
    "hi" -> (QuickKhaane.JAMA + QuickKhaane.NAMA).firstOrNull { it.first == k }?.second?.substringBefore(" (") ?: d
    "en" -> EN[k] ?: d
    else -> d
}
private val JAMA = listOf("Sale", "Girvi Chhudaya", "Order In", "SaleDueRecv", "Repair In", "BC In", "Vyapari Aaya", "Other In", "PurchaseDue", "MeltIn", "KarigarIn", "JangadIn")
private val NAMA = listOf("Purchase", "SaleDueGiven", "SaleReturn", "Girvi Diya", "Vyapari Diya", "Repair Out", "BC Out", "Other Out", "OldGold", "KarigarOut", "JangadOut", "MeltOut")

/** v121: kaala header ek hi line me: din ke teer + tareekh, Cash Milan (lock), print */
@Composable
fun QwHead(day: LocalDate, locked: Boolean, onDay: (LocalDate) -> Unit, onMilan: () -> Unit, onPrint: () -> Unit) {
    val today = LocalDate.now()
    var pick by remember { mutableStateOf(false) }
    if (pick) DayPick(day, onDay) { pick = false }
    Row(Modifier.fillMaxWidth().background(C.Ink).statusBarsPadding().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Arrow(Icons.Rounded.ChevronLeft, "Pichhla din", true) { onDay(day.minusDays(1)) }
        Box(Modifier.weight(1f).height(36.dp).press { pick = true }, contentAlignment = Alignment.Center) {
            T((if (day == today) com.bharti.pro.data.tr("Aaj") + ", " else if (day == today.minusDays(1)) com.bharti.pro.data.tr("Kal") + ", " else "") + Fmt.dateNoYear(day), 14f, Color.White, max = 1)
        }
        Arrow(Icons.Rounded.ChevronRight, "Agla din", day.isBefore(today)) { onDay(day.plusDays(1)) }
        Spacer(Modifier.width(10.dp))
        Row(Modifier.height(34.dp).clip(RoundedCornerShape(10.dp)).background(C.GoldLight).press(onMilan).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            if (locked) { Icon(Icons.Rounded.Lock, null, tint = C.Ink, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
            T(if (locked) "Lock hai" else "Cash Milan", 12f, C.Ink, max = 1)
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Color(0xFF3A3B42), RoundedCornerShape(10.dp)).press(onPrint), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Print, "Print", tint = C.GoldLight, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Arrow(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF222329)).press(if (on) onClick else null), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (on) Color.White else Color(0xFF6B6D76), modifier = Modifier.size(22.dp))
    }

@Composable
private fun Tile(m: Modifier, label: String, cash: Double, bank: Double, col: Color) {
    Column(m.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 6.dp)) {
        T(label, 10.5f, col, W)
        T("Rokad " + n(cash), 11f, C.Text, max = 1)
        T("Bank " + n(bank), 11f, Dim, FontWeight.Medium, max = 1)
    }
}

/** Closing ek line me, neeche Opening / Jama / Naame */
@Composable
fun QwTop(r: QuickCash.Out, fd: QuickDay.Out?) {
    val sh = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(sh).background(Color.White).border(1.dp, C.Stroke, sh)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Closing", 11f, C.GoldDeep, W)
            T("₹" + n(fd?.closingCash ?: r.closeCash), 19f, C.Text, W, Modifier.padding(start = 8.dp).weight(1f), max = 1)
            T("Bank ", 11f, Dim, FontWeight.Medium)
            T("₹" + n(fd?.closingBank ?: r.closeBank), 13.5f, C.Text, W, max = 1)
        }
        Line(C.Stroke)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Tile(Modifier.weight(1f), "Opening", fd?.openCash ?: r.openCash, fd?.openBank ?: r.openBank, Dim)
            Spacer(Modifier.width(1.dp).fillMaxHeight().background(C.Stroke))
            Tile(Modifier.weight(1f), "↓ Jama", fd?.cashIn ?: r.inCash, fd?.bankIn ?: r.inBank, InC)
            Spacer(Modifier.width(1.dp).fillMaxHeight().background(C.Stroke))
            Tile(Modifier.weight(1f), "↑ Naame", fd?.cashOut ?: r.outCash, fd?.bankOut ?: r.outBank, OutC)
        }
    }
}

/** Upar ke chetawani wale dabbe */
@Composable
fun QwNote(text: String, bg: Color, line: Color, col: Color, action: String? = null, onAction: (() -> Unit)? = null) {
    val sh = RoundedCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(sh).background(bg).border(2.dp, line, sh).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        T(text, 12.5f, col, FontWeight.SemiBold, Modifier.weight(1f))
        if (action != null && onAction != null) T(action, 11.5f, col, W, Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).border(1.dp, col, RoundedCornerShape(6.dp)).press(onAction).padding(horizontal = 9.dp, vertical = 5.dp))
    }
}

/** Baayein Jama, daayein Naame (.action-grid) */
@Composable
fun QwColumns(
    o: QuickKhaane.Out?, fd: QuickDay.Out?, jangads: List<Doc>, day: String, owner: Boolean,
    onHead: (String) -> Unit, onLine: (String) -> Unit, onUchina: () -> Unit, onJangad: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Col(Modifier.weight(1f), "Jama", InC, fd?.let { it.cashIn + it.bankIn }) { Sections(o, JAMA, true, onHead, onLine) }
        Col(Modifier.weight(1f), "Naame", OutC, fd?.let { it.cashOut + it.bankOut }) {
            Sections(o, NAMA, false, onHead, onLine)
            if (fd != null) {
                ClosingBox(fd)
                if (owner || fd.closeUchina.isNotEmpty()) UchinaBox(fd, owner && !fd.locked, onUchina)
            }
            JangadBox(jangads, day, onJangad)
        }
    }
}

@Composable
private fun Col(m: Modifier, title: String, col: Color, total: Double?, content: @Composable ColumnScope.() -> Unit) {
    val sh = RoundedCornerShape(10.dp)
    Column(m.clip(sh).background(Color.White).border(1.dp, C.Stroke, sh)) {
        Row(Modifier.fillMaxWidth().background(col).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            T(title, 12.5f, Color.White, m = Modifier.weight(1f), max = 1)
            if (total != null) T(n(total), 12.5f, Color.White, max = 1)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 3.dp), content = content)
    }
}

@Composable
private fun Line(c: Color = Color(0xFFE5E7EB)) = Spacer(Modifier.fillMaxWidth().height(1.dp).background(c))

@Composable
private fun Sections(o: QuickKhaane.Out?, keys: List<String>, isIn: Boolean, onHead: (String) -> Unit, onLine: (String) -> Unit) {
    if (o == null) { T("Khul raha hai…", 11f, Color(0xFF5F6675), m = Modifier.padding(6.dp)); return }
    val filled = keys.filter { !o.logs[it].isNullOrEmpty() }
    if (filled.isEmpty()) T("Aaj koi entry nahi", 11f, Color(0xFF5F6675), m = Modifier.fillMaxWidth().padding(vertical = 10.dp), align = TextAlign.Center)
    filled.forEach { k ->
        val s = SEC.getValue(k); val lines = o.logs.getValue(k); val tot = o.totals[k] ?: 0.0
        Row(Modifier.fillMaxWidth().press { onHead(k) }.padding(top = 5.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            T(secName(k, s), 11.5f, C.GoldDeep, m = Modifier.weight(1f), max = 1)
            T(if (tot > 0) n(tot) else "${lines.size}", 11.5f, C.GoldDeep, m = Modifier.padding(start = 4.dp), max = 1)
        }
        Line(Color(0xFFECDFC0))
        Column(Modifier.fillMaxWidth().padding(bottom = 2.dp)) { lines.forEach { l -> Entry(l, isIn, onLine) } }
    }
}

private val ID = Regex("\\[([A-Z]{1,3}-\\d+)\\]")

@Composable
private fun Entry(l: QuickKhaane.Line, isIn: Boolean, onLine: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().then(if (l.open.isNotEmpty()) Modifier.press { onLine(l.open) } else Modifier).padding(vertical = 3.dp)) {
        T(l.amtText, 12.5f, if (isIn) InC else OutC)
        if (l.split.isNotEmpty()) T(l.split, 10f, Dim, FontWeight.Normal)
        val id = ID.find(l.mid)
        if (id == null) T(l.mid, 11.5f, C.Text, FontWeight.Medium)
        else Text(buildAnnotatedString {
            append(l.mid.substring(0, id.range.first))
            withStyle(SpanStyle(color = Color(0xFF5F6675), fontSize = 9.5.sp, fontWeight = FontWeight.Medium)) { append(id.value) }
            append(l.mid.substring(id.range.last + 1))
        }, color = C.Text, fontSize = 11.5.sp, lineHeight = 14.5.sp, fontWeight = FontWeight.Medium, fontFamily = Poppins)
        if (l.right.isNotEmpty()) T(l.right, 10.5f, Dim, FontWeight.Normal)
        l.metal.forEach { m ->
            val p = m.v > 0; val sh = RoundedCornerShape(4.dp)
            T(m.text, 10f, if (p) InC else OutC, W, Modifier.padding(top = 2.dp).clip(sh).background(if (p) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)).border(1.dp, if (p) Color(0xFFC8E6C9) else Color(0xFFFFCDD2), sh).padding(horizontal = 4.dp, vertical = 1.dp))
        }
    }
}

@Composable
private fun Panel(bg: Color, line: Color, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val sh = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(sh).background(bg).border(1.5.dp, line, sh).then(if (onClick != null) Modifier.press(onClick) else Modifier).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable
private fun ClosingBox(fd: QuickDay.Out) = Panel(Color(0xFFFFFDE7), Color(0xFFF57F17)) {
    T("CLOSING", 11.5f, Color(0xFF555555), W)
    Text(buildAnnotatedString {
        append("₹${n(fd.closingCash + fd.closingBank)} T = ")
        withStyle(SpanStyle(color = Cash)) { append(n(fd.closingCash) + "*") }
        append(" + ")
        withStyle(SpanStyle(color = BankC)) { append(n(fd.closingBank) + "#") }
    }, color = Color(0xFFE65100), fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = W, fontFamily = Poppins)
}

@Composable
private fun Chip(text: String, bg: Color = Color.White, line: Color = Color(0xFFFFB74D), col: Color = Color(0xFF333333)) {
    val sh = RoundedCornerShape(6.dp)
    T(text, 10.5f, col, W, Modifier.clip(sh).background(bg).border(1.dp, line, sh).padding(horizontal = 6.dp, vertical = 3.dp))
}

@Composable
private fun UchinaBox(fd: QuickDay.Out, canEdit: Boolean, onOpen: () -> Unit) = Panel(Color(0xFFFFF8E1), Color(0xFFFFB300)) {
    T("रोकड़ उछीना / हाथ-उधार (Rokad Split)" + if (fd.locked) "  🔒" else "", 10.5f, Color(0xFFBF360C), W)
    if (fd.closeUchina.isEmpty()) T("पूरी रोकड़ गल्ले में: ₹${n(fd.closingCash)}", 10.5f, Color(0xFF4B5162))
    else {
        fd.closeUchina.forEach { Chip("${it["name"] ?: ""}: ₹${n(anyNum(it["amount"]))}") }
        Chip("गल्ले में (Galle Me): ₹${n(fd.closeGalla)}", Color(0xFFE8F5E9), Color(0xFF81C784), Color(0xFF1B5E20))
    }
    if (canEdit) T(if (fd.closeUchina.isEmpty()) "+ Add" else "+ Add / Wapas", 11.5f, Color.White, W, Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFFE65100)).press(onOpen).padding(vertical = 7.dp), align = TextAlign.Center)
}

@Composable
private fun JangadBox(list: List<Doc>, day: String, onOpen: () -> Unit) {
    val (rows, bahar, paas) = androidx.compose.runtime.remember(list, day) { QuickWarn.jangad(list, day) }
    val v = Color(0xFF6A1B9A)
    Panel(Color(0xFFF3E5F5), Color(0xFFAB47BC), onOpen) {
        T("जांगड़ बाकी (Jangad) — din ke ant me", 10.5f, v, W)
        T("Jangad page kholo (naya / wapsi) →", 10.5f, v, W)
        if (rows.isEmpty()) T("कोई जांगड़ बाकी नहीं", 10.5f, Color(0xFF4B5162))
        else {
            rows.forEach { j -> Chip("${if (j.liya) "← LIYA" else "DIYA →"} ${j.party} (${j.no}): ${j.items} ${j.wt} (${j.days} din)", line = if (j.liya) Color(0xFF64B5F6) else Color(0xFFCE93D8), col = if (j.liya) Color(0xFF1565C0) else v) }
            Chip("Humara maal bahar: $bahar | Unka maal humare paas: $paas", Color(0xFFF3E5F5), Color(0xFFAB47BC), Color(0xFF4A148C))
        }
    }
}

/** Jama ≠ Naame, salesman ka cash, aur kul ki kaali patti */
@Composable
fun QwTotals(o: QuickKhaane.Out, sm: List<QuickWarn.Sm>) {
    if (Math.abs(o.diff) >= 1) QwNote("⚠️ जमा और नामे में ₹${n(Math.abs(o.diff))} का फ़र्क है (${if (o.diff > 0) "जमा ज़्यादा" else "नामे ज़्यादा"}) — कोई Entry छूटी है या दो बार चढ़ी है, जाँचें।", Color(0xFFFEF2F2), Color(0xFFEF4444), Color(0xFF991B1B))
    if (sm.isNotEmpty()) QwNote("Salesman ne aaj liya (bill + loan jama)\n" + sm.joinToString("\n") { "${it.name} (${it.n} entry) — Cash: ₹${n(it.cash)}" + if (it.other > 0) " · UPI/Bank: ₹${n(it.other)}" else "" } +
        "\nYe cash salesman ke haath me hai - shaam ko usse lekar galle me milao.", Color(0xFFF1F8E9), Color(0xFF7CB342), Color(0xFF33691E))
    val sh = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(sh).background(Color(0xFF111111)).border(1.dp, Color(0xFFC5A059), sh).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T("Kul Jama: ₹${n(o.sumJama)}", 13f, Color(0xFF7FD6A4), W, align = TextAlign.Center)
        T("Kul Naame: ₹${n(o.sumNama)}", 13f, Color(0xFFFF9C94), W, align = TextAlign.Center)
    }
}

/** Metal Daybook ke 3 dabbe + computer ke bahar ka maal + Grand Tally */
@Composable
fun QwMetal(fd: QuickDay.Out, merchants: List<Doc>, realToday: Boolean) {
    val mName = androidx.compose.runtime.remember(merchants) { merchants.associate { it.str("id") to it.str("name") } }
    fun who(l: QuickDay.MetalLine) = l.who.ifEmpty { mName[l.merchId]?.ifEmpty { null } ?: "Merchant" } + l.suffix
    val pd = fd.prevLock
    val gap = if (pd == null) 0L else java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(pd), java.time.LocalDate.parse(fd.day)) - 1
    val openSrc = if (pd == null) "Pehla lock nahi mila - hisab se" else if (gap > 0) "${Fmt.dateNoYear(pd)} ke lock ka closing + beech ke $gap din (lock nahi hue) ki entry" else "Kal (${Fmt.dateNoYear(pd)}) ka closing"
    val closeSrc = if (fd.locked) "Lock ke waqt inventory ka stock" else if (realToday) "Inventory ka abhi ka stock (bulk, loose, order sab)" else "Din lock nahi hua - closing hisab se"
    val i = fd.metalIn; val o = fd.metalOut
    val farak = listOf(o.first + fd.closingNet - fd.openNet - i.first, o.second + fd.closingOld - fd.openOld - i.second, o.third + fd.closingMix - fd.openMix - i.third)
    val ok = farak.all { Math.abs(it) < 0.0005 }
    // v120: pehle saar; farak ho to poori list apne aap khuli
    var open by remember(fd.day) { mutableStateOf(false) }
    val show = open || !ok
    val box = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(box).background(Color.White).border(1.dp, C.Stroke, box).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Sona stock", 12.5f, C.Text, m = Modifier.weight(1f))
            T(if (ok) "Hisab barabar" else "Farak hai, neeche dekho", 11f, if (ok) InC else OutC)
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Net" to fd.closingNet, "Old gold" to fd.closingOld, "Fine / langadi" to fd.closingMix).forEach { (l, v) ->
                Column(Modifier.weight(1f)) { T(l, 10.5f, Dim, FontWeight.Medium, max = 1); T(g(v), 12.5f, C.Text, max = 1) }
            }
        }
        if (ok) T(if (open) "Poori list band karo" else "Aaya-gaya ki poori list dekho", 11.5f, C.GoldDeep, m = Modifier.fillMaxWidth().press { open = !open }.padding(top = 6.dp, bottom = 3.dp))
    }
    if (fd.custom.isNotEmpty()) QwNote("Computer stock ke bahar ka maal (custom bika / bahar se diya-liya), stock / tally me nahi joda\n" +
        fd.custom.joinToString("\n") { "${if (it.isIn) "+" else "-"}${g(it.wt)}  ${it.desc} • ${who(it)}" } +
        (if (fd.custom.size > 1) "\nKul gaya: ${g(fd.custom.sumOf { if (it.isIn) -it.wt else it.wt })}" else ""), Color(0xFFFFF8E1), Color(0xFFF9A825), Color(0xFF8A3A00))
    if (!fd.locked && realToday && !ok) {
        var kahan by remember(fd.day) { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(box).background(Color(0xFFFFF3E0)).padding(horizontal = 10.dp, vertical = 8.dp)) {
            T("🔍 Farak kahan se? " + if (kahan) "▴" else "▾", 12.5f, Color(0xFFA13D00), W, Modifier.fillMaxWidth().press { kahan = !kahan }.padding(vertical = 3.dp))
            if (kahan) {
                if (fd.clues.isEmpty()) T("Koi shaq wali entry nahi mili. Dekho aaj kisi purani purchase me badlav to nahi kiya.", 11f, Color(0xFF555555), FontWeight.Medium)
                fd.clues.forEach { x -> T(x.t + (if (x.w > 0) " • " + g(x.w) else ""), 11.5f, Color(0xFF1E293B), W, Modifier.padding(top = 6.dp)); T(x.y, 10.5f, Color(0xFF555555), FontWeight.Medium) }
                T("Maal sach me dukaan me hai to stock sahi hai. Farak mitane ke liye nayi entry mat daalo.", 10.5f, Color(0xFF8A3A00), FontWeight.Medium, Modifier.padding(top = 7.dp))
            }
        }
    }
    if (!show) return
    MetalCard("Dukaan Stock (Net)  (tag + MIX)", BankC, "NET", fd, fd.openNet, i.first, o.first, fd.closingNet, openSrc, closeSrc, ::who)
    MetalCard("Old Gold", Color(0xFFCE93D8), "OLD", fd, fd.openOld, i.second, o.second, fd.closingOld, openSrc, if (fd.locked) "Lock ke waqt ka" else "Hisab se (purane sone ka alag stock nahi)", ::who)
    MetalCard("Langadi + Fine  (bar + 99.5/99.9)", Color(0xFFB8860B), "MIX", fd, fd.openMix, i.third, o.third, fd.closingMix, openSrc, closeSrc, ::who)
    val sh = RoundedCornerShape(12.dp); val grey = Color(0xFFCCCCCC)
    Column(Modifier.fillMaxWidth().padding(top = 15.dp).clip(sh).background(Color(0xFF1E293B)).border(2.dp, Color(0xFFC5A059), sh).padding(12.dp)) {
        T("⚖️ GOLD METAL GRAND TALLY", 14f, Color(0xFFC5A059), W, Modifier.fillMaxWidth().padding(bottom = 8.dp), align = TextAlign.Center)
        Line(Color(0xFF555555))
        listOf(Triple("JAMA (Opening + IN)", Color(0xFF81C784), listOf(fd.openNet + i.first, fd.openOld + i.second, fd.openMix + i.third)),
            Triple("NAMA (OUT + Closing)", Color(0xFFE57373), listOf(o.first + fd.closingNet, o.second + fd.closingOld, o.third + fd.closingMix))).forEach { (t, c, v) ->
            T(t, 13f, c, W, Modifier.padding(top = 10.dp, bottom = 4.dp))
            listOf("Dukaan Stock (Net):", "Old Gold:", "Langadi + Fine:").forEachIndexed { k, l -> Two(l, g(v[k]), grey, 12f) }
            Spacer(Modifier.height(5.dp)); Line(Color(0xFF555555)); Spacer(Modifier.height(5.dp))
            Two(if (t.startsWith("JAMA")) "Total Gold Jama:" else "Total Gold Nama:", g(v.sum()), c, 14f)
        }
    }
}

@Composable
private fun Two(a: String, b: String, c: Color, size: Float) = Row(Modifier.fillMaxWidth()) { T(a, size, c, W, Modifier.weight(1f)); T(b, size, c, W) }

@Composable
private fun MetalCard(title: String, accent: Color, cat: String, fd: QuickDay.Out, open: Double, inn: Double, out: Double, close: Double, openSrc: String, closeSrc: String, who: (QuickDay.MetalLine) -> String) {
    val sh = RoundedCornerShape(12.dp)
    val j = open + inn; val nm = out + close; val df = nm - j
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(sh).background(Color(0xFFFAFAFA)).border(1.dp, Color(0xFFE0E0E0), sh)) {
        T(title, 14f, Color.White, W, Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))).padding(10.dp), align = TextAlign.Center)
        Spacer(Modifier.fillMaxWidth().height(4.dp).background(accent))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).padding(8.dp)) {
                T("⬇️ JAMA (Opening + Aaya)", 10.5f, InC, W, Modifier.fillMaxWidth().padding(bottom = 6.dp), align = TextAlign.Center)
                Bal("Opening", open, openSrc, Color(0xFFE3F2FD), Color(0xFF0D47A1))
                Rows(fd.metal.filter { it.cat == cat && it.isIn }, who)
            }
            Column(Modifier.weight(1f).padding(8.dp)) {
                T("⬆️ NAMA (Gaya + Closing)", 10.5f, OutC, W, Modifier.fillMaxWidth().padding(bottom = 6.dp), align = TextAlign.Center)
                Rows(fd.metal.filter { it.cat == cat && !it.isIn }, who)
                Bal("Closing", close, closeSrc, Color(0xFFFFF3E0), Color(0xFFE65100))
            }
        }
        Line(Color(0xFFDDDDDD))
        Row(Modifier.fillMaxWidth().background(Color.White)) {
            Row(Modifier.weight(1f).padding(8.dp)) { T("Jama", 12.5f, InC, m = Modifier.weight(1f)); T(g(j), 12.5f, InC, W) }
            Row(Modifier.weight(1f).padding(8.dp)) { T("Nama", 12.5f, OutC, m = Modifier.weight(1f)); T(g(nm), 12.5f, OutC, W) }
        }
        val ok = Math.abs(df) < 0.0005
        T(if (ok) "✔ Jama = Nama, hisab barabar" else "⚠️ Farak ${if (df > 0) "+" else ""}${g(df)} — ${if (df > 0) "stock me zyada hai, koi \"aaya\" entry chhooti" else "stock me kam hai, koi \"gaya\" entry chhooti"}",
            12f, if (ok) InC else OutC, W, Modifier.fillMaxWidth().background(if (ok) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)).padding(7.dp), align = TextAlign.Center)
    }
}

@Composable
private fun Bal(l: String, v: Double, src: String, bg: Color, c: Color) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(bg).padding(6.dp)) {
    Two(l, g(v), c, 11.5f); T(src, 9f, Color(0xFF8D6E63))
}

@Composable
private fun Rows(l: List<QuickDay.MetalLine>, who: (QuickDay.MetalLine) -> String) {
    if (l.isEmpty()) T("No Data", 10.5f, Color(0xFF5F6675), m = Modifier.fillMaxWidth().padding(vertical = 10.dp), align = TextAlign.Center)
    l.forEach { m ->
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            T((if (m.isIn) "+" else "-") + g(m.wt), 12f, if (m.isIn) BankC else OutC, W)
            T(who(m), 11.5f, Color(0xFF1E293B), W)
            T(m.desc, 10.5f, Color(0xFF555555), FontWeight.Medium)
        }
        Line(Color(0xFFDDDDDD))
    }
}
