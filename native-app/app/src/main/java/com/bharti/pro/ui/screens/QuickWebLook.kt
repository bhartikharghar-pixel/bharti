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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
 * v114: Quick Book bilkul website (quick.html) jaisa dikhna: Closing ka dabba + Opening / Jama / Naame,
 * phir baayein CASH IN (Jama) aur daayein CASH OUT (Nama) aamne-samne, neeche Metal Daybook aur Grand Tally.
 * Sirf dikhawa; hisaab QuickCash / QuickDay / QuickKhaane ka.
 */

/** Order list kholte hi ye order kholo */
object OrderOpen { val id = androidx.compose.runtime.mutableStateOf<String?>(null) }

private val W = FontWeight.Bold
private val Cash = Color(0xFF2E7D32)
private val BankC = Color(0xFF1976D2)
private val InC = Color(0xFF2E7D32)
private val OutC = Color(0xFFC62828)
private val Slate = Color(0xFF475569)

/** Website ka rem → sp (1rem = 16px) */
@Composable
private fun T(s: String, size: Float, color: Color = Color(0xFF222222), w: FontWeight = FontWeight.SemiBold, m: Modifier = Modifier, max: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(com.bharti.pro.data.tr(s), modifier = m, color = color, fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = w, fontFamily = Poppins, maxLines = max, overflow = TextOverflow.Ellipsis, textAlign = align)

private fun n(v: Double) = QuickDay.fmtNum(v)
private fun g(v: Double) = String.format(java.util.Locale.US, "%.3fg", v)

private class Sec(val name: String, val col: Color, val bg: Color)
/** BJ_SEC_COL + khaane ka chhota naam (.ab-t) */
private val SEC = mapOf(
    "Sale" to Sec("Sale", Color(0xFFB45309), Color(0xFFFEF3C7)),
    "Girvi Chhudaya" to Sec("Girvi", Color(0xFF7C3AED), Color(0xFFEDE9FE)), "Girvi Diya" to Sec("Girvi Diya", Color(0xFF7C3AED), Color(0xFFEDE9FE)),
    "Order In" to Sec("Order", Color(0xFF1D4ED8), Color(0xFFDBEAFE)),
    "SaleDueRecv" to Sec("Udhari Aayi", Color(0xFF0F766E), Color(0xFFCCFBF1)), "SaleDueGiven" to Sec("Udhari Diya", Color(0xFF0F766E), Color(0xFFCCFBF1)),
    "Repair In" to Sec("Repair", Slate, Color(0xFFE2E8F0)), "Repair Out" to Sec("Repair", Slate, Color(0xFFE2E8F0)),
    "BC In" to Sec("BC", Color(0xFFBE185D), Color(0xFFFCE7F3)), "BC Out" to Sec("BC", Color(0xFFBE185D), Color(0xFFFCE7F3)),
    "Vyapari Aaya" to Sec("Vyapari", Color(0xFF92400E), Color(0xFFFFEDD5)), "Vyapari Diya" to Sec("Vyapari", Color(0xFF92400E), Color(0xFFFFEDD5)),
    "Purchase" to Sec("Purchase", Color(0xFF9A3412), Color(0xFFFFEDD5)), "PurchaseDue" to Sec("Vyapari Udhari", Color(0xFF9A3412), Color(0xFFFFEDD5)),
    "Other In" to Sec("Other", Color(0xFF4B5563), Color(0xFFF3F4F6)), "Other Out" to Sec("Kharcha", Color(0xFF4B5563), Color(0xFFF3F4F6)),
    "OldGold" to Sec("Old Gold", Color(0xFFA16207), Color(0xFFFEF9C3)),
    "KarigarIn" to Sec("Karigar Maal", Color(0xFF15803D), Color(0xFFDCFCE7)), "KarigarOut" to Sec("Karigar Sona", Color(0xFFC2410C), Color(0xFFFFEDD5)),
    "JangadIn" to Sec("Jangad", Color(0xFF1565C0), Color(0xFFE3F2FD)), "JangadOut" to Sec("Jangad", Color(0xFF6A1B9A), Color(0xFFF3E5F5)),
    "MeltIn" to Sec("Refinery", Color(0xFF0277BD), Color(0xFFE1F5FE)), "MeltOut" to Sec("Refinery", OutC, Color(0xFFFFEBEE)),
)
private val EN = mapOf("SaleDueRecv" to "Dues received", "SaleDueGiven" to "Customer dues", "Girvi Chhudaya" to "Gold loan", "Girvi Diya" to "Loan given", "Vyapari Aaya" to "Merchant", "Vyapari Diya" to "Merchant",
    "PurchaseDue" to "Merchant credit", "Other Out" to "Expense", "KarigarIn" to "Karigar goods", "KarigarOut" to "Karigar gold")
/** v116: khaane ka naam Settings ki bhasha me */
private fun secName(k: String, d: String): String = when (com.bharti.pro.data.Lang.code) {
    "hi" -> (QuickKhaane.JAMA + QuickKhaane.NAMA).firstOrNull { it.first == k }?.second?.substringBefore(" (") ?: d
    "en" -> EN[k] ?: d
    else -> d
}
private val JAMA = listOf("Sale", "Girvi Chhudaya", "Order In", "SaleDueRecv", "Repair In", "BC In", "Vyapari Aaya", "Other In", "PurchaseDue", "MeltIn", "KarigarIn", "JangadIn")
private val NAMA = listOf("Purchase", "SaleDueGiven", "Girvi Diya", "Vyapari Diya", "Repair Out", "BC Out", "Other Out", "OldGold", "KarigarOut", "JangadOut", "MeltOut")

/** Icon wala chhota button (.ic-btn) */
@Composable
fun QwIcon(icon: ImageVector, label: String, bg: Color, tint: Color, line: Color? = null, onClick: () -> Unit) {
    val sh = RoundedCornerShape(8.dp)
    Box(Modifier.size(38.dp).clip(sh).background(bg).then(if (line != null) Modifier.border(1.5.dp, line, sh) else Modifier).press(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Money(cash: Double, bank: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.PointOfSale, null, tint = Color(0xFFB45309), modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)); T(n(cash), 12f, Color(0xFF0F172A), W, max = 1) }
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.AccountBalance, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)); T(n(bank), 12f, Color(0xFF1E40AF), W, max = 1) }
}

@Composable
private fun Tile(m: Modifier, label: String, cash: Double, bank: Double, lc: Color, bg: Color, line: Color) {
    val sh = RoundedCornerShape(12.dp)
    Column(m.clip(sh).background(bg).border(1.dp, line, sh).padding(horizontal = 9.dp, vertical = 6.dp)) {
        T(label, 10f, lc, W); Money(cash, bank)
    }
}

/** .qd-hero + .qd-row */
@Composable
fun QwTop(r: QuickCash.Out, fd: QuickDay.Out?) {
    val sh = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(sh).background(Brush.verticalGradient(listOf(Color(0xFFFFFDF6), Color.White))).border(1.dp, Color(0xFFECE6D6), sh).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) { T("CLOSING", 11.5f, Color(0xFF8A6D2F), W); Spacer(Modifier.width(8.dp)); T("din ke ant me", 10.5f, Color(0xFF94A3B8)) }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(Icons.Rounded.PointOfSale, 28, Color(0xFFFEF3C7), Color(0xFFB45309))
            T("₹" + n(fd?.closingCash ?: r.closeCash), 20f, Color(0xFF0F172A), W, Modifier.padding(horizontal = 7.dp).weight(1f, fill = false), max = 1)
            T("Rokad", 10f, Color(0xFFB45309), W, Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFFBEB)).border(1.dp, Color(0xFFFDE68A), RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 2.dp))
            Spacer(Modifier.weight(0.05f)); Spacer(Modifier.width(6.dp))
            Badge(Icons.Rounded.AccountBalance, 24, Color(0xFFDBEAFE), Color(0xFF1D4ED8))
            T("₹" + n(fd?.closingBank ?: r.closeBank), 13f, Color(0xFF1E3A8A), W, Modifier.padding(start = 5.dp), max = 1)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Tile(Modifier.weight(1f), "OPENING", fd?.openCash ?: r.openCash, fd?.openBank ?: r.openBank, Color(0xFF64748B), Color.White, Color(0xFFE8EDF3))
        Tile(Modifier.weight(1f), "↓ JAMA", fd?.cashIn ?: r.inCash, fd?.bankIn ?: r.inBank, Color(0xFF15803D), Color(0xFFF6FDF8), Color(0xFFDCFCE7))
        Tile(Modifier.weight(1f), "↑ NAAME", fd?.cashOut ?: r.outCash, fd?.bankOut ?: r.outBank, Color(0xFFB91C1C), Color(0xFFFFF8F8), Color(0xFFFDE2E2))
    }
}

@Composable
private fun Badge(icon: ImageVector, size: Int, bg: Color, tint: Color) =
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(9.dp)).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.58f).dp)) }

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
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Col(Modifier.weight(1f), "⬇️ CASH IN (Jama)", InC, Color(0xFF4CAF50)) { Sections(o, JAMA, true, onHead, onLine) }
        Col(Modifier.weight(1f), "⬆️ CASH OUT (Nama)", OutC, Color(0xFFF44336)) {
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
private fun Col(m: Modifier, title: String, col: Color, top: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(m.clip(RoundedCornerShape(8.dp)).background(Color.White).drawBehind { drawRect(top, Offset.Zero, Size(size.width, 3.dp.toPx())) }.padding(6.dp)) {
        T(title, 12f, col, W, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), max = 1, align = TextAlign.Center)
        Line()
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun Line(c: Color = Color(0xFFE5E7EB)) = Spacer(Modifier.fillMaxWidth().height(1.dp).background(c))

@Composable
private fun Sections(o: QuickKhaane.Out?, keys: List<String>, isIn: Boolean, onHead: (String) -> Unit, onLine: (String) -> Unit) {
    if (o == null) { T("Khul raha hai…", 11f, Color(0xFFAAAAAA), m = Modifier.padding(6.dp)); return }
    val filled = keys.filter { !o.logs[it].isNullOrEmpty() }
    if (filled.isEmpty()) T("Aaj koi entry nahi", 11f, Color(0xFFAAAAAA), m = Modifier.fillMaxWidth().padding(vertical = 10.dp), align = TextAlign.Center)
    filled.forEach { k ->
        val s = SEC.getValue(k); val lines = o.logs.getValue(k); val tot = o.totals[k] ?: 0.0
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(s.bg).press { onHead(k) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            T(secName(k, s.name), 12.5f, s.col, W, Modifier.weight(1f), max = 1)
            T(if (tot > 0) "₹" + n(tot) else "${lines.size}", 11f, s.col.copy(alpha = 0.75f), W, Modifier.padding(start = 4.dp), max = 1)
        }
        Column(Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 6.dp)) {
            lines.forEachIndexed { i, l -> if (i > 0) Line(Color(0xFFEEF0F3)); Entry(l, s.col, isIn, onLine) }
        }
    }
}

private val ID = Regex("\\[([A-Z]{1,3}-\\d+)\\]")

@Composable
private fun Entry(l: QuickKhaane.Line, bar: Color, isIn: Boolean, onLine: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().then(if (l.open.isNotEmpty()) Modifier.press { onLine(l.open) } else Modifier)
        .drawBehind { drawRect(bar, Offset.Zero, Size(3.dp.toPx(), size.height)) }.padding(start = 9.dp, top = 6.dp, bottom = 6.dp)) {
        T(l.amtText, 12.5f, if (isIn) InC else OutC, W)
        if (l.split.isNotEmpty()) T(l.split, 10f, Color(0xFF666666))
        val id = ID.find(l.mid)
        if (id == null) T(l.mid, 11.5f, Color(0xFF222222), W)
        else Text(buildAnnotatedString {
            append(l.mid.substring(0, id.range.first))
            withStyle(SpanStyle(color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)) { append(id.value) }
            append(l.mid.substring(id.range.last + 1))
        }, color = Color(0xFF222222), fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = W, fontFamily = Poppins)
        if (l.right.isNotEmpty()) T(l.right, 10.5f, Color(0xFF666666))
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
    }, color = Color(0xFFE65100), fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = W, fontFamily = Poppins)
}

@Composable
private fun Chip(text: String, bg: Color = Color.White, line: Color = Color(0xFFFFB74D), col: Color = Color(0xFF333333)) {
    val sh = RoundedCornerShape(6.dp)
    T(text, 10.5f, col, W, Modifier.clip(sh).background(bg).border(1.dp, line, sh).padding(horizontal = 6.dp, vertical = 3.dp))
}

@Composable
private fun UchinaBox(fd: QuickDay.Out, canEdit: Boolean, onOpen: () -> Unit) = Panel(Color(0xFFFFF8E1), Color(0xFFFFB300)) {
    T("रोकड़ उछीना / हाथ-उधार (Rokad Split)" + if (fd.locked) "  🔒" else "", 10.5f, Color(0xFFBF360C), W)
    if (fd.closeUchina.isEmpty()) T("पूरी रोकड़ गल्ले में: ₹${n(fd.closingCash)}", 10.5f, Color(0xFF666666))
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
        if (rows.isEmpty()) T("कोई जांगड़ बाकी नहीं", 10.5f, Color(0xFF666666))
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
    Column(Modifier.fillMaxWidth().padding(top = 15.dp).clip(sh).background(Color(0xFF111111)).border(2.dp, Color(0xFFC5A059), sh).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T("TOTAL CASH JAMA: ₹${n(o.sumJama)}", 16f, Color(0xFF4CAF50), W, align = TextAlign.Center)
        T("TOTAL CASH NAMA: ₹${n(o.sumNama)}", 16f, Color(0xFFF44336), W, align = TextAlign.Center)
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
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        T("⚖️ METAL DAYBOOK (GOLD INVENTORY ONLY)", 14f, Color(0xFF111111), W)
        Spacer(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).background(BankC))
    }
    val i = fd.metalIn; val o = fd.metalOut
    MetalCard("Dukaan Stock (Net)  (tag + MIX)", BankC, "NET", fd, fd.openNet, i.first, o.first, fd.closingNet, openSrc, closeSrc, ::who)
    MetalCard("Old Gold", Color(0xFFCE93D8), "OLD", fd, fd.openOld, i.second, o.second, fd.closingOld, openSrc, if (fd.locked) "Lock ke waqt ka" else "Hisab se (purane sone ka alag stock nahi)", ::who)
    MetalCard("Langadi + Fine  (bar + 99.5/99.9)", Color(0xFFB8860B), "MIX", fd, fd.openMix, i.third, o.third, fd.closingMix, openSrc, closeSrc, ::who)
    if (fd.custom.isNotEmpty()) QwNote("Computer stock ke bahar ka maal (custom bika / bahar se diya-liya) — stock / tally me nahi joda\n" +
        fd.custom.joinToString("\n") { "${if (it.isIn) "+" else "-"}${g(it.wt)}  ${it.desc} • ${who(it)}" } +
        (if (fd.custom.size > 1) "\nKul gaya: ${g(fd.custom.sumOf { if (it.isIn) -it.wt else it.wt })}" else ""), Color(0xFFFFF8E1), Color(0xFFF9A825), Color(0xFFE65100))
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
    if (l.isEmpty()) T("No Data", 10.5f, Color(0xFFAAAAAA), m = Modifier.fillMaxWidth().padding(vertical = 10.dp), align = TextAlign.Center)
    l.forEach { m ->
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            T((if (m.isIn) "+" else "-") + g(m.wt), 12f, if (m.isIn) BankC else OutC, W)
            T(who(m), 11.5f, Color(0xFF1E293B), W)
            T(m.desc, 10.5f, Color(0xFF555555), FontWeight.Medium)
        }
        Line(Color(0xFFDDDDDD))
    }
}
