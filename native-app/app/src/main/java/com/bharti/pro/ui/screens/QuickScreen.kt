package com.bharti.pro.ui.screens

import com.bharti.pro.data.QuickWarn
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Print
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.MilanWriter
import com.bharti.pro.data.QuickCash
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.ShimmerList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Quick Book (quick.html): din ki rokad — pichhle LOCK din ke closing se opening, aaj ka IN / OUT, closing galla + bank.
 * Locked din par wahi snapshot dikhta hai jo Cash Milan ke waqt lock hua tha.
 * v114: dikhna bilkul website jaisa (QuickWebLook.kt). Nayi entry neeche ke Jama / Naame se (MoneyCorners).
 */
@Composable
fun QuickScreen(nav: Nav) {
    val cf by remember { Repo.live("cashflow") }.collectAsStateWithLifecycle()
    val milan by remember { Repo.setting("cash_milan_history") }.collectAsStateWithLifecycle()
    var dayS by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    // v116: raat 12 ke baad (app khula ho ya peeche se wapas aaye) apne aap aaj ki tareekh. Pehle kal par atka rehta tha.
    var lastToday by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val roll = {
        val t = LocalDate.now().toString()
        if (t != lastToday) { if (dayS == lastToday) dayS = t; lastToday = t }
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { roll() }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); roll() } }
    val day = LocalDate.parse(dayS)
    val isToday = day == LocalDate.now()
    val q by produceState<QuickCash.Out?>(null, cf.docs, milan, dayS) {
        value = withContext(Dispatchers.Default) { QuickCash.compute(cf.docs, milan, dayS) }
    }
    // Cash Milan ke liye poora din (uchina + sona) — quick.html ka snapshot hisaab
    val others = listOf("sales", "purchases", "old_gold", "merchant_payments", "orders", "inventory", "customers")
        .map { c -> remember(c) { Repo.live(c) }.collectAsStateWithLifecycle().value }
    val rates by remember { Repo.setting("gold_rates") }.collectAsStateWithLifecycle()
    val gCats by remember { Repo.setting("gold_categories") }.collectAsStateWithLifecycle()
    val sCats by remember { Repo.setting("silver_categories") }.collectAsStateWithLifecycle()
    val uchina by remember { Repo.setting("rokad_uchina_list") }.collectAsStateWithLifecycle()
    val fresh = !cf.loading && !cf.fromCache && others.all { !it.loading && !it.fromCache }
    val lists = MilanWriter.Lists(cf.docs, others[0].docs, others[1].docs, others[2].docs, others[3].docs, others[4].docs, others[5].docs, others[6].docs)
    @Suppress("UNCHECKED_CAST")
    val full by produceState<QuickDay.Out?>(null, lists.cashflow, others.map { it.docs }, milan, rates, gCats, sCats, uchina, dayS) {
        value = null
        if (others.any { it.loading }) return@produceState
        value = withContext(Dispatchers.Default) {
            QuickDay.compute(QuickDay.Data(lists.cashflow, lists.sales, lists.purchases, lists.oldGold, lists.mPayments, lists.orders, lists.inventory, lists.customers,
                (milan as? Map<String, Any?>) ?: emptyMap(), uchina, QuickDay.ctx(rates, gCats, sCats)), dayS)
        }
    }
    val khaane = rememberQuickKhaane(dayS, full, lists, rates, gCats, sCats)
    var milanOpen by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Website jaisa: Quick khulte hi pichhle bina-lock din (farak 0) apne aap lock — sirf taaza data par, ek baar
    androidx.compose.runtime.LaunchedEffect(fresh) {
        if (!fresh || AutoLockOnce.done) return@LaunchedEffect
        AutoLockOnce.done = true
        try {
            val done = MilanWriter.autoLock(lists)
            if (done.isNotEmpty()) android.widget.Toast.makeText(ctx, "🔒 Auto-lock: ${done.joinToString(", ")} apne-aap lock ho gaya.", android.widget.Toast.LENGTH_LONG).show()
        } catch (e: Exception) { AutoLockOnce.done = false }
    }
    val fd = full
    if (milanOpen && fd != null) MilanSheet(fd, lists, fresh) { milanOpen = false }
    var uchOpen by remember { mutableStateOf(false) }
    if (uchOpen) UchinaSheet(dayS, q?.locked == true) { uchOpen = false }
    var printOpen by remember { mutableStateOf(false) }
    if (printOpen) QuickBookPrintSheet(dayS) { printOpen = false }

    val merchants by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val jangads by remember { Repo.live("jangads") }.collectAsStateWithLifecycle()
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    var reason by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    reason?.let { (d, r) -> MoneySheet(d, nav, preReason = r) { reason = null } }
    @Suppress("UNCHECKED_CAST")
    val mism by produceState(emptyList<String>(), cf.docs, milan) { value = withContext(Dispatchers.Default) { QuickWarn.lockedMismatch(cf.docs, (milan as? Map<String, Any?>) ?: emptyMap()) } }
    val bhavKata = remember(lists.purchases, merchants.docs, dayS) { QuickWarn.bhavKata(lists.purchases, merchants.docs, dayS) }
    val salesmen = remember(cf.docs, dayS) { QuickWarn.salesmen(cf.docs, dayS) }

    // Khaane ke naam par dabao = wahi page / wahi entry (website jaisa)
    val onHead: (String) -> Unit = { k ->
        when (k) {
            "Sale" -> nav.go("sales")
            "Girvi Chhudaya", "Girvi Diya" -> nav.go("loans")
            "Order In" -> nav.go("order")
            "Repair In", "Repair Out" -> nav.go("repairs")
            "BC In", "BC Out" -> nav.go("schemes")
            "Purchase" -> nav.go("purchases")
            in setOf("SaleDueRecv", "SaleDueGiven", "Vyapari Aaya", "Vyapari Diya", "Other In", "Other Out") -> if (!Repo.isSalesman) reason = when (k) { // v116: salesman paisa entry nahi
                "SaleDueRecv" -> true to "Customer Udhari"
                "SaleDueGiven" -> false to "Customer Udhari Diya"
                "Vyapari Aaya" -> true to "Vyapari se"
                "Vyapari Diya" -> false to "Vyapari ko"
                "Other In" -> true to "Others"
                else -> false to "Kharcha"
            }
        }
    }
    val onLine: (String) -> Unit = { s ->
        val kind = s.substringBefore(":"); val id = s.substringAfter(":")
        fun docId(l: List<com.bharti.pro.data.Doc>) = l.firstOrNull { it.str("id") == id || it.str("_docId") == id }?.str("_docId")
        when (kind) {
            "sale" -> docId(lists.sales)?.let { nav.go("sale/$it") }
            "loan" -> docId(loans.docs)?.let { nav.go("loan/$it") }
            "customer" -> docId(lists.customers)?.let { nav.go("customer/$it") }
            "order" -> lists.orders.firstOrNull { it.str("id") == id || it.str("_docId") == id }?.let { o -> OrderOpen.id.value = o.str("_docId"); nav.go(if (o.str("jobType") == "Repair") "repairs" else "order") }
        }
    }
    val onPrint: () -> Unit = { if (q?.locked == true) printOpen = true else android.widget.Toast.makeText(ctx, "Print sirf lock hue din ka hota hai. Pehle Cash Milan karke din lock karein.", android.widget.Toast.LENGTH_LONG).show() }

    // v114: poora page website (quick.html) jaisa — QuickWebLook.kt
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            com.bharti.pro.ui.components.BrandHeader()
            if (!cf.loading && (cf.fromCache || cf.error != null)) OfflineBanner(cf.fromCache, cf.error)
            val r = q
            if (cf.loading || r == null) { ShimmerList(); return@Column }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 48.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (r.locked) QwIcon(Icons.Rounded.Lock, "Din lock hai: dekho / unlock", Color(0xFF1E293B), Color(0xFFFBBF24), Color(0xFFF59E0B)) { milanOpen = true }
                    DateBtn(if (isToday) "Aaj" else "Tareekh", day, { dayS = it.toString() }, Modifier.weight(1f))
                    QwIcon(Icons.Rounded.Print, "Print", Color(0xFF1976D2), Color.White) { onPrint() }
                    QwIcon(Icons.Rounded.WbSunny, "Day-End Cash Milan", if (r.locked) Color(0xFF1E293B) else Color(0xFF047857), if (r.locked) Color(0xFFFBBF24) else Color.White, if (r.locked) Color(0xFFF59E0B) else null) {
                        if (fd != null) milanOpen = true else android.widget.Toast.makeText(ctx, "Hisaab khul raha hai, ek pal rukiye", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                QwTop(r, fd)
                if (fd != null && !fd.locked && fd.adjSigned != 0.0) {
                    val short = fd.adjSigned < 0
                    QwNote("गल्ले में ₹${QuickDay.fmtNum(Math.abs(fd.adjSigned))} ${if (short) "कम पड़ा (Cash Shortage)" else "ज़्यादा मिला (Cash Excess)"} | शुद्ध रोकड़: ₹${QuickDay.fmtNum(fd.closeGalla)}",
                        if (short) Color(0xFFFEF2F2) else Color(0xFFF0FDF4), if (short) Color(0xFFEF4444) else Color(0xFF10B981), if (short) Color(0xFF991B1B) else Color(0xFF065F46), "मिलान व लॉक करें") { milanOpen = true }
                }
                if (mism.isNotEmpty()) QwNote("⚠️ Locked din ke baad entry badli hai! In din ka lock-hisab aur abhi ki entries alag hain, isliye ye paisa cash me nahi ginega:\n" + mism.joinToString("\n"), Color(0xFFFFF3E0), Color(0xFFEF6C00), Color(0xFFBF360C))
                if (bhavKata.isNotEmpty()) QwNote("⚖️ भाव काटा (Bhav Kata) — sirf vyapari khaate me, naqad nahi. Jama/Nama me nahi joda:\n" + bhavKata.joinToString("\n"), Color(0xFFEFF6FF), Color(0xFF60A5FA), Color(0xFF1E3A8A))
                QwColumns(khaane, fd, jangads.docs, dayS, !Repo.isSalesman, onHead, onLine, { uchOpen = true }, { nav.go("jangad") })
                khaane?.let { QwTotals(it, salesmen) }
                if (fd != null) QwMetal(fd, merchants.docs, isToday)
            }
        }
    }
}

/** Ek app-session me auto-lock ek hi baar */
object AutoLockOnce { var done = false }
