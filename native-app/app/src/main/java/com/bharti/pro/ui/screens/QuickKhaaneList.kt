package com.bharti.pro.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.MilanWriter
import com.bharti.pro.data.QuickDay
import com.bharti.pro.data.QuickKhaane
import com.bharti.pro.data.Repo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Khaane ka hisaab (QuickKhaane) — Quick Book ke saare collection padh kar */
@Composable
fun rememberQuickKhaane(dayS: String, full: QuickDay.Out?, lists: MilanWriter.Lists, rates: Any?, gCats: Any?, sCats: Any?): QuickKhaane.Out? {
    val loans by remember { Repo.live("loans") }.collectAsStateWithLifecycle()
    val schemes by remember { Repo.live("schemes") }.collectAsStateWithLifecycle()
    val jangads by remember { Repo.live("jangads") }.collectAsStateWithLifecycle()
    val merchants by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val out by produceState<QuickKhaane.Out?>(null, full, loans.docs, schemes.docs, jangads.docs, merchants.docs, rates, gCats, sCats, dayS) {
        val f = full ?: run { value = null; return@produceState }
        if (loans.loading || merchants.loading) return@produceState
        value = withContext(Dispatchers.Default) {
            @Suppress("UNCHECKED_CAST")
            val cs = ((rates as? Map<String, Any?>)?.get("customSilverPurities") as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
            QuickKhaane.compute(QuickKhaane.In(lists.cashflow, lists.sales, lists.purchases, lists.oldGold, lists.mPayments, lists.orders, loans.docs, schemes.docs,
                jangads.docs, lists.customers, merchants.docs, QuickDay.ctx(rates, gCats, sCats), cs), dayS, f.openingTotal, f.closingCash + f.closingBank)
        }
    }
    return out
}
