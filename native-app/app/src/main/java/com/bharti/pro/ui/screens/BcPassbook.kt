package com.bharti.pro.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.anyNum
import com.bharti.pro.data.list
import com.bharti.pro.data.str
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.time.format.DateTimeFormatter
import java.util.Locale

/** schemes.html printPassbook: website ka hi page (chhupa) scheme chun kar apna passbook print chalata hai, A4 ya PDF */
@Composable
fun BcPassbookPrintSheet(schemeId: String, name: String, onClose: () -> Unit) = PagePrintSheet("BC Passbook $name", "schemes.html", ready =
    "typeof printPassbook === 'function' && typeof allSchemes !== 'undefined' && allSchemes.length > 0 && document.getElementById('viewSchemeId')",
    run = """
var id = ${JSONObject.quote(schemeId)};
if (!allSchemes.find(function(x){ return String(x.id) === String(id); })) { BJN.fail('Scheme nahi mili'); return; }
document.getElementById('viewSchemeId').value = id;
BJN.status('Print screen khul rahi hai…');
printPassbook();
""", onClose = onClose)

/** schemes.html sendWhatsAppReminder: agli baaki kist ki yaad, WhatsApp khulta hai, Send aap dabate ho */
suspend fun bcWhatsAppReminder(ctx: Context, s: Doc, mobile: String) {
    if (mobile.filter { it.isDigit() }.length < 10) { Toast.makeText(ctx, "Grahak ka sahi mobile number nahi mila.", Toast.LENGTH_LONG).show(); return }
    val pend = s.list("ledger").firstOrNull { it.str("status") == "pending" }
    if (pend == null) { Toast.makeText(ctx, "Koi kist baaki nahi hai, yaad ki zaroorat nahi.", Toast.LENGTH_LONG).show(); return }
    val month = Fmt.parse(pend["expectedDate"])?.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)) ?: ""
    val amt = anyNum(s["amount"]).let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
    var msg = "Hello ${s.str("custName")},\n\nThis is a friendly reminder from *${com.bharti.pro.data.Shop.name}* regarding your Gold Scheme.\n\n"
    msg += "Your installment of *Rs. $amt* for the month of *$month* is currently due.\n"
    msg += "Please pay at your earliest convenience to stay eligible for your bonus!\n\nThank you."
    msg += reviewLine()
    openWhatsApp(ctx, mobile, msg)
}

/** review-link.js bjReviewLine: Settings → Bill Print Format ka Google review link */
private suspend fun reviewLine(): String {
    var url = com.bharti.pro.data.Shop.p.reviewUrl; var on = true
    try {
        val c = (Repo.db.collection("settings").document("bill_print_format").get().await().get("value") as? Map<*, *>)?.get("common") as? Map<*, *>
        if (c != null) {
            (c["reviewUrl"] as? String)?.let { url = it.trim() }
            if (c["reviewInWa"] == false) on = false
        }
    } catch (_: Exception) {}
    if (!on || url.isEmpty()) return ""
    return "\n\n⭐ Humein Google pe rating dein:\n$url"
}
