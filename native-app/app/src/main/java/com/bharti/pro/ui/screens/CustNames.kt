package com.bharti.pro.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str

/**
 * v95: website jaisa naam — pehle grahak ki list se (customerId), vyapari entry me vyapari list se (merchantId),
 * payment entry me bill (saleId) ke grahak se; na mile to entry me likha naam (custName / customerName / partyName ...).
 */
class NameLookup(private val c: Map<String, Doc>, private val m: Map<String, Doc>, private val s: Map<String, Doc>) {
    fun cust(id: String): String = if (id.isBlank()) "" else c[id]?.str("name")?.trim().orEmpty()

    fun of(d: Doc): String {
        cust(d.str("customerId").ifBlank { d.str("custId") }).takeIf { it.isNotBlank() }?.let { return it }
        d.str("merchantId").takeIf { it.isNotBlank() }?.let { id -> m[id]?.str("name")?.trim()?.takeIf { it.isNotBlank() }?.let { return it } }
        d.str("saleId").takeIf { it.isNotBlank() }?.let { id -> s[id]?.let { sale -> cust(sale.str("customerId")).ifBlank { sale.str("customerName").trim() } }?.takeIf { it.isNotBlank() }?.let { return it } }
        return listOf("custName", "customerName", "partyName", "merchantName", "employeeName").map { d.str(it).trim() }.firstOrNull { it.isNotBlank() } ?: ""
    }

    companion object {
        private var last: Triple<List<Doc>, List<Doc>, List<Doc>>? = null
        private var lastLookup: NameLookup? = null

        /** Ek hi baar map banao (har line ke liye dobara nahi) */
        @Synchronized
        fun build(cs: List<Doc>, ms: List<Doc>, ss: List<Doc>): NameLookup {
            val l = last
            if (l != null && l.first === cs && l.second === ms && l.third === ss) lastLookup?.let { return it }
            val sm = HashMap<String, Doc>(ss.size * 2)
            ss.forEach { x -> sm[x.str("id")] = x; sm[x.str("_docId")] = x }
            val n = NameLookup(cs.associateBy { it.str("id") }, ms.associateBy { it.str("id") }, sm)
            last = Triple(cs, ms, ss); lastLookup = n
            return n
        }
    }
}

@Composable
fun rememberNames(): NameLookup {
    val cs by remember { Repo.live("customers") }.collectAsStateWithLifecycle()
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val ss by remember { Repo.live("sales") }.collectAsStateWithLifecycle()
    return remember(cs.docs, ms.docs, ss.docs) { NameLookup.build(cs.docs, ms.docs, ss.docs) }
}

/** Entry ka title + naam (naam pehle se title me ho to dobara nahi) */
fun withName(title: String, name: String): String =
    if (name.isBlank() || title.contains(name, ignoreCase = true)) title else if (title.isBlank()) name else "$name • $title"
