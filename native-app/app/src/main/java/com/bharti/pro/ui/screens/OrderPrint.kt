package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.map
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Order / Repair ki parchiyan (orders.html printKarigarSlip, repairs.html printReceiptEngine / printKarigarSlip / sendWhatsApp).
 * Thermal parchi ka JS website se hubahu; chhapna ThermalPrintSheet (thermal-print.js) se.
 */
@Composable
fun OrderPrintButtons(o0: Doc, all: List<Doc>, name: String, mobile: String, onBill: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val merchants by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    var job by remember { mutableStateOf<Pair<String, String>?>(null) }
    val o = remember(o0, name, mobile) { o0.toMutableMap().apply { if (str("custName").isBlank()) put("custName", name); if (str("custMobile").isBlank()) put("custMobile", mobile) } }
    val repair = o.str("jobType") == "Repair"
    val meta = o.map("repairMeta") ?: emptyMap()
    fun merch(id: String): Doc? = merchants.docs.firstOrNull { it.str("id") == id && id.isNotBlank() }
    val oJ = jsJson(o)

    val links = mutableListOf<Pair<String, () -> Unit>>()
    if (!repair) {
        // v129: customer ki receipt; bill ho chuka ho to asli bill (website printReceiptEngine jaisa)
        if (com.bharti.pro.data.OrderView.done(o)) links += "🖨 Bill" to {
            scope.launch {
                val sid = o.str("billedSaleId").ifBlank { try { saleOf(o) } catch (_: Exception) { "" } }
                if (sid.isNotBlank()) onBill(sid) else android.widget.Toast.makeText(ctx, "Is order ka bill nahi mila. Sales History me dekhein.", android.widget.Toast.LENGTH_LONG).show()
            }
        } else if (!com.bharti.pro.data.OrderView.gone(o)) links += "🖨 Order receipt" to {
            scope.launch {
                val zone = java.time.ZoneId.systemDefault()
                fun f(v: Any?, pat: String) = com.bharti.pro.data.Fmt.parse(v)?.atZone(zone)?.format(java.time.format.DateTimeFormatter.ofPattern(pat, java.util.Locale.ENGLISH))
                val rates = try { (Repo.setting("gold_rates").value as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap() } catch (_: Exception) { emptyMap<String, Any?>() }
                val html = com.bharti.pro.data.OrderView.receipt(o, all, o.str("custName"), o.str("custMobile"), OrderDesignStore.full(o0, all), { com.bharti.pro.data.OrderWriter.purityFactor(it, rates) },
                    { f(it, "dd/MM/yyyy") ?: "-" }, { f(it, "dd MMM yyyy, hh:mm a") ?: "" }, java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")), com.bharti.pro.data.OrderTerms.load())
                com.bharti.pro.web.HtmlPrinter.print(ctx, "Receipt_" + o.str("invoiceNo"), html)
            }
        }
        if (o.str("merchantId").isNotBlank()) links += "🖨 Karigar parchi" to {
            scope.launch {
                val design = OrderDesignStore.full(o0, all)
                job = "Karigar parchi" to "var o = $oJ; var m = ${jsJson(merch(o.str("merchantId")))}; var designSrc = ${JSONObject.quote(design)};\n$ORDER_KARIGAR_JS"
            }
        }
        // v126: website jaisa WhatsApp
        val st = o.str("status")
        if (o.str("merchantId").isNotBlank() && (st == "in_progress" || st == "with_karigar")) links += "💬 Karigar ko bhejo" to { scope.launch { OrderWa.karigar(ctx, o, all, merch(o.str("merchantId"))) } }
        if (st != "cancelled" && st != "deleted") links += "💬 Customer ko batao" to { OrderWa.customer(ctx, o, o.str("custName"), o.str("custMobile")) }
    } else {
        links += "🖨 Receipt" to { job = "Repair receipt" to "var o = $oJ;\n$REPAIR_RECEIPT_JS" }
        if (meta.str("merchantId").isNotBlank()) links += "🖨 Karigar parchi" to {
            job = "Karigar parchi (repair)" to "var o = $oJ; var m = ${jsJson(merch(meta.str("merchantId")))};\n$REPAIR_KARIGAR_JS"
        }
        if (o.str("custMobile").isNotBlank()) links += "💬 WhatsApp" to { openWhatsApp(ctx, o.str("custMobile"), repairWaMsg(o, meta)) }
    }
    if (links.isEmpty()) return
    Spacer(Modifier.height(10.dp))
    links.chunked(if (repair) 3 else 2).forEach { r ->
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            r.forEach { (l, f) -> Text(l, color = if (l.startsWith("💬")) C.Green else C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press(f).padding(vertical = 5.dp)) }
        }
    }
    job?.let { (t, js) -> ThermalPrintSheet(t, js) { job = null } }
}

/** findSaleIdForOrder: purane bill me billedSaleId nahi hota */
private suspend fun saleOf(o: Doc): String {
    val id = o.str("id"); val ids = listOfNotNull<Any>(id, id.toLongOrNull())
    return Repo.db.collection("sales").whereIn("orderId", ids).get().await().documents.firstOrNull()?.id ?: ""
}

/** repairs.html sendWhatsApp ka sandesh (rating link chhod kar) */
private fun repairWaMsg(o: Doc, meta: Doc): String {
    val st = o.str("status")
    val grand = meta.num("finalBill").takeIf { it != 0.0 } ?: (meta.num("estExtraGold") * meta.num("estRate") + meta.num("estLabour"))
    val adv = o.num("advancePaid")
    val inv = o.str("invoiceNo").ifBlank { "ORD-INVR" + o.str("id").padStart(3, '0') }
    val done = st == "billed" || st == "delivered"
    val net = if (done) 0.0 else grand - adv
    fun n(x: Double) = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(x.roundToLong())
    fun n2(x: Double) = if (x == Math.floor(x)) n(x) else java.text.NumberFormat.getNumberInstance(java.util.Locale.US).apply { maximumFractionDigits = 3 }.format(x)
    val sb = StringBuilder()
    sb.append("Hello ${o.str("custName")},\n\nYour [${meta.str("metal").ifBlank { "Gold" }}] repair for *${o.str("description")}* (Ref: $inv) is ${if (st == "pending" || st == "in_progress" || st == "with_karigar") "currently being processed" else "Ready for pickup!"}.\n\n")
    sb.append("Repair Total: Rs. ${n(grand)}\n")
    if (adv > 0) sb.append("Advance Paid: -Rs. ${n2(adv)}\n")
    sb.append("---------------------\n")
    when {
        net < 0 -> sb.append("*Refund Due: Rs. ${n2(abs(net))}*\n\n")
        net == 0.0 && done -> sb.append("*Bill fully paid.*\n\n")
        else -> sb.append("*Pending Balance: Rs. ${n(net)}*\n\n")
    }
    sb.append("Thank you,\n*${com.bharti.pro.data.Shop.name}*")
    return sb.toString()
}

// ---------- website ka JS (hubahu), `T` = BJThermal ----------

private const val ORDER_KARIGAR_JS = """
function isSilverPurity(p) { const u = String(p || '').toUpperCase(); return u.includes('SIL') || u.includes('92.5'); }
function isSilverOrder(o) { return !!o && (o.metal === 'Silver' || (!o.metal && (o.orderItems || []).length > 0 && (o.orderItems || []).every(i => i.metal === 'Silver' || isSilverPurity(i.purity)))); }
const invoiceNo = o.invoiceNo || 'ORD-INV' + String(o.id).padStart(3, '0');
const silv = isSilverOrder(o), dh = silv ? 'Chandi' : 'Sona';
const B = [
    { t: 'row', l: 'Order No.', r: invoiceNo, b: true },
    { t: 'row', l: 'Karigar', r: m ? m.name : '-', b: true },
    { t: 'row', l: 'Tarikh', r: T.dt(o.assignedDate || new Date()) },
    { t: 'row', l: 'Kab tak dena', r: o.dueDate ? T.dt(o.dueDate) : '-', b: true },
    { t: 'line' },
    { t: 'text', text: 'BANANA HAI:', b: true }
];
(o.orderItems || []).filter(i => !i.fromStock && !i.stockId).forEach((i, k) => {
    B.push({ t: 'text', text: (k + 1) + '. ' + (i.category || '') + (i.description ? ' - ' + i.description : ''), b: true });
    if (i.size) B.push({ t: 'row', l: '   Size', r: String(i.size) });
    B.push({ t: 'row', l: '   Purity', r: String(i.purity || '-') });
    B.push({ t: 'row', l: '   Wajan (andaaz)', r: T.wt(i.grossWt || i.netWt) });
    if (i.stoneWt > 0 || i.custStonePcs) B.push({ t: 'row', l: '   Stone', r: ((i.stoneWt > 0 ? T.wt(i.stoneWt) : '') + (i.custStonePcs ? ' ' + i.custStonePcs + ' pcs' : '')).trim() });
});
B.push({ t: 'line' });
B.push({ t: 'text', text: 'KARIGAR KO ' + dh.toUpperCase() + ' DIYA:', b: true });
if ((o.issuedGrossWt || 0) > 0) {
    B.push({ t: 'row', l: 'Wajan', r: T.wt(o.issuedGrossWt) });
    B.push({ t: 'row', l: 'Purity', r: (o.issuedPurityPending ? 'Baad me' + (o.issuedEstPurity ? ' (~' + o.issuedEstPurity + '%)' : '') : String(o.issuedPurity || '-')) + (o.issuedFromOldGold ? ' (purana)' : '') });
    B.push({ t: 'total', l: 'Fine', r: T.wt(o.issuedFineWt) });
} else B.push({ t: 'text', text: dh + ' nahi diya (sirf majdoori / karigar ka ' + dh.toLowerCase() + ')' });
if (o.issuedStones && o.issuedStones.given) {
    const st = o.issuedStones;
    B.push({ t: 'row', l: 'Nag / Stone diye', r: ((st.pcs ? st.pcs + ' pcs ' : '') + (st.wt ? st.wt + ' ' + (st.unit || 'g') : '')).trim(), b: true });
    if (st.desc) B.push({ t: 'text', text: '   ' + st.desc, s: 0.9 });
}
if (o.karigarNote) { B.push({ t: 'line' }); B.push({ t: 'text', text: 'Note: ' + o.karigarNote }); }
if (designSrc) { B.push({ t: 'line' }); B.push({ t: 'img', src: designSrc, caption: 'Design' }); }
B.push({ t: 'sign', text: 'Karigar sign' });
return { title: 'KARIGAR ISSUE SLIP' + (silv ? ' (CHANDI)' : ''), blocks: B, footer: 'Maal dete waqt ye slip saath laayein.' };
"""

private const val REPAIR_RECEIPT_JS = """
function repDiffStr(d) { d = Math.round(d * 1000) / 1000; return (d > 0 ? '+' : d < 0 ? '−' : '') + Math.abs(d).toFixed(3) + 'g'; }
const isFinal = (o.status === 'completed' || o.status === 'billed' || o.status === 'delivered');
const invoiceNo = o.invoiceNo || 'ORD-INVR' + String(o.id).padStart(3, '0');
const meta = o.repairMeta || {};
const metal = meta.metal === 'Silver' ? 'Chandi' : 'Sona';
const B = [
    { t: 'row', l: 'Receipt No.', r: invoiceNo, b: true },
    { t: 'row', l: 'Tarikh', r: T.dt(isFinal ? (o.billedDate || o.completedDate || new Date()) : o.orderDate) },
    { t: 'row', l: 'Customer', r: o.custName || o.customerName || '' },
];
if (o.custMobile) B.push({ t: 'row', l: 'Mobile', r: o.custMobile });
B.push({ t: 'text', text: 'Saman: [' + metal + '] ' + (o.description || ''), b: true });
B.push({ t: 'line' });
if (!isFinal) {
    const estMetal = Math.round((meta.estExtraGold || 0) * (meta.estRate || 0));
    const estTotal = estMetal + (parseFloat(meta.estLabour) || 0);
    B.push({ t: 'row', l: 'Aapka wajan (jama)', r: T.wt(meta.custOldWt) });
    if ((meta.estExtraGold || 0) > 0) {
        B.push({ t: 'row', l: 'Extra ' + metal + ' (andaaz)', r: T.wt(meta.estExtraGold) });
        B.push({ t: 'row', l: metal + ' kharcha @' + T.rs(meta.estRate), r: T.rs(estMetal) });
    }
    B.push({ t: 'row', l: 'Majdoori (andaaz)', r: T.rs(meta.estLabour) });
    B.push({ t: 'total', l: 'Kul andaaz', r: T.rs(estTotal) });
    B.push({ t: 'row', l: 'Advance diya', r: T.rs(o.advancePaid) });
    if (estTotal > (o.advancePaid || 0)) B.push({ t: 'row', l: 'Baaki (andaaz)', r: T.rs(estTotal - (o.advancePaid || 0)), b: true });
    if (o.dueDate) { B.push({ t: 'line' }); B.push({ t: 'row', l: 'Milne ki tarikh', r: T.dt(o.dueDate), b: true }); }
} else {
    const shopGoldUsed = Math.max(0, (meta.finishedWt || 0) - (meta.custOldWt || 0));
    if (meta.atShop) {
        B.push({ t: 'row', l: 'Repair', r: 'Dukaan me' });
        if ((meta.shopGoldIssued || 0) > 0) B.push({ t: 'row', l: 'Dukaan ka ' + metal, r: T.wt(meta.shopGoldIssued) + ' @' + (meta.shopLagaTunch || '') + '%' });
    } else {
    B.push({ t: 'row', l: 'Bana wajan', r: T.wt(meta.finishedWt) });
    B.push({ t: 'row', l: 'Aapka wajan', r: '-' + T.wt(meta.custOldWt) });
    }
    B.push({ t: 'row', l: 'Laga ' + metal, r: T.wt(shopGoldUsed), b: true });
    B.push({ t: 'row', l: metal + ' @' + T.rs(meta.finalRate), r: T.rs(shopGoldUsed * (meta.finalRate || 0)) });
    B.push({ t: 'row', l: 'Majdoori', r: T.rs(meta.finalCustLabour) });
    B.push({ t: 'total', l: 'Kul bill', r: T.rs(meta.finalBill) });
    B.push({ t: 'row', l: 'Advance', r: T.rs(o.advancePaid) });
    if ((o.advancePaid || 0) > (meta.finalBill || 0)) B.push({ t: 'row', l: 'Wapas diya', r: T.rs((o.advancePaid || 0) - (meta.finalBill || 0)), b: true });
    if (meta.outWt) {
        B.push({ t: 'line' });
        B.push({ t: 'row', l: 'Aate waqt wajan', r: T.wt(meta.custOldWt) });
        B.push({ t: 'row', l: 'Dete waqt wajan', r: T.wt(meta.outWt) });
        B.push({ t: 'row', l: 'Fark', r: repDiffStr(meta.outWt - (meta.custOldWt || 0)) });
    }
}
return { title: isFinal ? 'REPAIR BILL (Saman diya)' : 'REPAIR RECEIPT (Saman jama)', blocks: B, footer: isFinal ? 'धन्यवाद! फिर पधारें।' : 'Saman lene aate waqt ye receipt laayein.' };
"""

private const val REPAIR_KARIGAR_JS = """
const rm = o.repairMeta || {};
const invoiceNo = o.invoiceNo || 'ORD-INVR' + String(o.id).padStart(3, '0');
const isSilver = rm.metal === 'Silver';
const fineBase = isSilver ? 99 : 24;
const workBase = parseFloat(rm.custOldPurity) || (isSilver ? 92.5 : 22);
const sym = isSilver ? '%' : 'K';
const custKarat = parseFloat(rm.custOldPurity) || workBase;
const custOldWork = (rm.custOldWt || 0) * (custKarat / workBase);
const shopFine = (rm.shopGoldIssued || 0);
const shopWorkEquiv = shopFine * (fineBase / workBase);
const totalIssuedWork = custOldWork + shopWorkEquiv;
const dh = isSilver ? 'Chandi' : 'Sona';
const B = [
    { t: 'row', l: 'Repair No.', r: invoiceNo, b: true },
    { t: 'row', l: 'Karigar', r: m ? m.name : '-', b: true },
    { t: 'row', l: 'Tarikh', r: T.dt(rm.issuedDate || new Date()) },
    { t: 'row', l: 'Kab tak dena', r: o.dueDate ? T.dt(o.dueDate) : '-', b: true },
    { t: 'line' },
    { t: 'text', text: 'REPAIR: [' + dh + '] ' + (o.description || ''), b: true },
    { t: 'row', l: 'Kaam ka metal', r: workBase + sym },
    { t: 'line' },
    { t: 'text', text: 'KARIGAR KO DIYA:', b: true },
    { t: 'row', l: 'Customer ka saman', r: T.wt(rm.custOldWt) + ' (' + custKarat + sym + ')' }
];
if (shopFine > 0) B.push({ t: 'row', l: 'Dukaan ka ' + dh + ' (fine)', r: T.wt(shopFine) });
B.push({ t: 'total', l: 'Kul (' + workBase + sym + ' me)', r: T.wt(totalIssuedWork) });
B.push({ t: 'sign', text: 'Karigar sign' });
return { title: 'KARIGAR ISSUE SLIP (REPAIR)', blocks: B, footer: 'Saman dete waqt ye slip saath laayein.' };
"""
