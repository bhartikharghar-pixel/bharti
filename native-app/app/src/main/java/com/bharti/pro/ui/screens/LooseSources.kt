package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.Repo
import com.bharti.pro.data.list
import com.bharti.pro.data.num
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import java.util.Locale

/**
 * v101 (sirf dekhna, kuch nahi badalta): ek loose item me kaun-kaun si purchase judi.
 * Purchase ki category item ki category se alag ho to laal - wo maal galti se is item me aaya.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LooseSourcesSheet(item: Doc, onClose: () -> Unit) {
    val pur by remember { Repo.live("purchases") }.collectAsStateWithLifecycle()
    val names = rememberNames()
    val g3 = { v: Double -> String.format(Locale.US, "%.3f g", v) }
    val id = item.str("id")
    val rows = remember(pur.docs, id) {
        pur.docs.mapNotNull { p ->
            val d = p.list("itemDetails").firstOrNull { it.str("id") == id } ?: return@mapNotNull null
            Triple(p, d, p.str("category"))
        }.sortedBy { Fmt.parse(it.first["date"])?.toString() ?: it.first.str("date") }
    }
    val cat = item.str("category")
    val wrong = rows.filter { it.third.isNotEmpty() && it.third != cat }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(item.str("name").ifBlank { cat }, color = C.Text, style = MaterialTheme.typography.titleLarge)
            Text("${item.str("barcode")} • $cat • abhi ${g3(item.num("netWt"))}", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Text(
                if (pur.loading && rows.isEmpty()) "Purchase padh raha hoon…"
                else "${rows.size} purchase judi. Doosre box ki: ${wrong.size}, kul ${g3(wrong.sumOf { it.second.num("netWt") })}",
                color = if (wrong.isNotEmpty()) C.Red else C.Text2, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            LazyColumn {
                items(rows, key = { it.first.str("id") + it.first.str("_docId") }) { (p, d, pc) ->
                    val bad = pc.isNotEmpty() && pc != cat
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("PUR-${p.str("purchaseNo").ifEmpty { p.str("id") }} • ${names.of(p)}", color = C.Text, style = MaterialTheme.typography.bodyMedium)
                            Text("${Fmt.day(p["date"])?.let { Fmt.dayTitle(it) } ?: p.str("date").take(10)} • ${pc.ifEmpty { "—" }}" + if (bad) " (alag box)" else "",
                                color = if (bad) C.Red else C.Text3, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(g3(d.num("netWt")), color = if (bad) C.Red else C.Text, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Text("Ye sirf dekhne ke liye hai. Kuch badla nahi gaya.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
