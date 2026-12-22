package com.bharti.pro.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.RoomService
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.tr
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/**
 * v99: neeche ki patti ke pages chunna (website settings ka "Neeche ki Bar") aur Mic chalu / band.
 * Isi phone me (SharedPreferences "bj"): bj_bar_pages (route ki list), bj_mic_off.
 */
object BarPrefs {
    class Page(val route: String, val label: String, val icon: ImageVector)
    val catalog = listOf(
        Page("home", "Home", Icons.Rounded.Home),
        Page("sales", "Sales", Icons.AutoMirrored.Rounded.ReceiptLong),
        Page("order", "Order", Icons.Rounded.RoomService),
        Page("loans", "Girvi", Icons.Rounded.Savings),
        Page("quick", "Quick Book", Icons.Rounded.Bolt),
        Page("stock", "Stock", Icons.Rounded.Diamond),
        Page("customers", "Grahak", Icons.Rounded.People),
        Page("cashbook", "Cashbook", Icons.Rounded.AccountBalanceWallet),
        Page("repairs", "Repair", Icons.Rounded.Build),
    )
    val DEFAULT = listOf("home", "sales", "order", "loans")
    const val MIN = 4
    const val MAX = 6

    val pages = mutableStateOf(DEFAULT)
    val micOff = mutableStateOf(false)
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return; loaded = true
        val p = ctx.getSharedPreferences("bj", Context.MODE_PRIVATE)
        val l = p.getString("bj_bar_pages", null)?.split(",")?.map { it.trim() }?.filter { r -> catalog.any { it.route == r } }?.distinct()
        pages.value = if (l != null && l.size in MIN..MAX) l else DEFAULT
        micOff.value = p.getBoolean("bj_mic_off", false)
    }
    fun setPages(ctx: Context, l: List<String>) {
        pages.value = l
        ctx.getSharedPreferences("bj", Context.MODE_PRIVATE).edit().putString("bj_bar_pages", l.joinToString(",")).apply()
    }
    fun setMicOff(ctx: Context, off: Boolean) {
        micOff.value = off
        ctx.getSharedPreferences("bj", Context.MODE_PRIVATE).edit().putBoolean("bj_mic_off", off).apply()
    }
    /** v114: app ka pehla page (Sales = Naya Bill, patti jaisa) */
    fun startRoute(): String = (pages.value.firstOrNull() ?: "home").let { if (it == "sales") "newbill" else it }
    fun page(r: String) = catalog.firstOrNull { it.route == r }

    /** Swipe ka kram: Sales ke pehle Naya Bill (v90 jaisa) */
    fun swipeOrder(): List<String> = (if ("home" in pages.value) emptyList() else listOf("home")) + // v100: Home chuna na ho to bhi Home se swipe
        pages.value.flatMap { if (it == "sales") listOf("newbill", "sales") else listOf(it) }

    /** Ye pages apni neeche ki jagah khud nahi chhodte; patti par hon to unke neeche jagah chhodo */
    val needsPad = setOf("quick", "stock", "customers", "cashbook", "repairs")
}

/** v120: neeche ki patti ki unchai (Jama / Naame button sahit; salesman ko sirf patti) */
fun barHeight(): androidx.compose.ui.unit.Dp = if (com.bharti.pro.data.Repo.isSalesman) 62.dp else 118.dp

/** Patti par aaye naye page ke neeche jagah (taaki aakhri line patti ke peeche na chhupe) */
@Composable
fun BarPad(route: String, content: @Composable () -> Unit) {
    val on = route == "quick" || route in BarPrefs.pages.value && route in BarPrefs.needsPad // v114: Quick Book par patti hamesha
    Box(Modifier.fillMaxSize().then(if (on) Modifier.navigationBarsPadding().padding(bottom = barHeight()) else Modifier)) { content() }
}

/** Settings: Mic chalu / band + neeche ki patti ke pages */
@Composable
fun BarMicCard(st: WebStore) {
    val ctx = LocalContext.current
    val cur = BarPrefs.pages.value
    var msg = androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🎤 Mic button", color = C.Text, style = MaterialTheme.typography.titleSmall)
                Text("Band karne par app ke 🎤 button chhup jayenge (isi phone par).", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            }
            Switch(!BarPrefs.micOff.value, { on ->
                BarPrefs.setMicOff(ctx, !on)
                st.set("bj_mic_off", if (on) "0" else "1") // website ke page ke liye bhi
            })
        }
    }
    Glass(Modifier.fillMaxWidth()) {
        Text("📌 Neeche ki patti", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("${BarPrefs.MIN} se ${BarPrefs.MAX} pages chuno. Pehla page app khulte hi khulega. Menu ka button hamesha rahega, aur Home Menu me bhi milega. Isi phone par save hota hai.",
            color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
        cur.forEachIndexed { i, r ->
            val p = BarPrefs.page(r) ?: return@forEachIndexed
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. ${tr(p.label)}", color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                SmallBtn("↑") { if (i > 0) BarPrefs.setPages(ctx, cur.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                SmallBtn("↓") { if (i < cur.size - 1) BarPrefs.setPages(ctx, cur.toMutableList().apply { add(i + 1, removeAt(i)) }) }
                SmallBtn("✕") {
                    if (cur.size <= BarPrefs.MIN) msg.value = "Kam se kam ${BarPrefs.MIN} pages rakhne hain."
                    else { msg.value = null; BarPrefs.setPages(ctx, cur - r) }
                }
            }
        }
        val rest = BarPrefs.catalog.filter { it.route !in cur }
        if (rest.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Aur page jodo:", color = C.Text2, style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rest.take(3).forEach { p -> AddChip(p.label) { if (cur.size >= BarPrefs.MAX) msg.value = "Zyada se zyada ${BarPrefs.MAX} pages. Pehle koi hatao." else { msg.value = null; BarPrefs.setPages(ctx, cur + p.route) } } }
            }
            if (rest.size > 3) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rest.drop(3).take(3).forEach { p -> AddChip(p.label) { if (cur.size >= BarPrefs.MAX) msg.value = "Zyada se zyada ${BarPrefs.MAX} pages. Pehle koi hatao." else { msg.value = null; BarPrefs.setPages(ctx, cur + p.route) } } }
            }
        }
        msg.value?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
        Text("Default par wapas", color = C.Blue, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 10.dp).press { msg.value = null; BarPrefs.setPages(ctx, BarPrefs.DEFAULT) })
    }
}

@Composable
private fun SmallBtn(t: String, onClick: () -> Unit) {
    Box(Modifier.padding(start = 6.dp).width(34.dp).height(30.dp).clip(RoundedCornerShape(8.dp)).press(onClick), contentAlignment = Alignment.Center) {
        Text(t, color = C.Text2, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun AddChip(label: String, onClick: () -> Unit) {
    Text("+ ${tr(label)}", color = C.Text, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).press(onClick).padding(horizontal = 10.dp, vertical = 6.dp))
}
