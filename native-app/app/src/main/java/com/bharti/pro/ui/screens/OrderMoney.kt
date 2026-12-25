package com.bharti.pro.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderView
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.KV
import com.bharti.pro.ui.theme.C

/** v159: order ka paisa, har rakam ek hi baar. Sirf dikhawat; Baaki ka hisaab wahi purana. */
@Composable
fun OrderMoneyLines(o: Doc) {
    val est = o.num("estAmount"); val bill = o.num("grandTotal"); val adv = o.num("advancePaid")
    val open = !OrderView.done(o) && !OrderView.gone(o)
    val pays = o.list("payments")
    // payments ki list hi poora advance ho tabhi "Advance mila" ki alag line hatao (bill ke waqt ka paisa / wapsi / purana record ho to pehle jaisa)
    val same = adv > 0 && pays.isNotEmpty() && pays.all { it.num("amount") > 0 && it.str("stage") != "billing" } && Math.abs(pays.sumOf { it.num("amount") } - adv) < 1
    if (est > 0 && (bill <= 0 || Math.abs(est - bill) >= 1)) KV("Andaaz raqam", Fmt.rs(est))
    if (bill > 0) KV(if (open) "Bill (andaaz)" else "Bill", Fmt.rs(bill), C.GoldDeep, bold = true)
    if (same) {
        pays.forEach { p ->
            val kab = listOf(if (p["date"] != null) Fmt.date(p["date"]) else "", p.str("mode")).filter { it.isNotBlank() }.joinToString(", ")
            KV("Advance" + if (kab.isNotEmpty()) " ($kab)" else "", "−" + Fmt.rs(p.num("amount")), C.Green)
        }
        if (pays.size > 1) KV("Kul advance", "−" + Fmt.rs(adv), C.Green, bold = true)
    } else {
        if (adv > 0) KV("Advance mila", Fmt.rs(adv), C.Green, bold = true)
        pays.forEach { p -> KV("   ${Fmt.date(p["date"])} ${p.str("mode")}", Fmt.rs(p.num("amount")), C.Green) }
    }
    if (o.num("oldGoldValue") > 0) KV("Purana sona", "−" + Fmt.rs(o.num("oldGoldValue")), C.Purple)
    if (bill > 0 && open) KV("Baaki (andaaz)", Fmt.rs(bill - o.num("oldGoldValue") - adv), C.Red, bold = true)
}

/** v159: item jodte waqt chetawani (OrderWarn) */
@Composable
fun OrderWarnDialog(msgs: List<String>, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(onDismissRequest = onNo,
        confirmButton = { TextButton(onYes) { Text("Haan, sahi hai", color = C.Ink) } },
        dismissButton = { TextButton(onNo) { Text("Theek karna hai", color = C.Red) } },
        title = { Text("Ek baar dekh lo", style = MaterialTheme.typography.titleMedium) },
        text = { Text(msgs.joinToString("\n\n"), style = MaterialTheme.typography.bodyMedium) }, containerColor = C.Card)
}
