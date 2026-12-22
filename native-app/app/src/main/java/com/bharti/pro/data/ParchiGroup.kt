package com.bharti.pro.data

/**
 * v113: Ek parchi ki saari purchase (parchiId, ya purani: ek vyapari + ek hi minute + ek type) ko ek line me dikhana.
 * merge(): har parchi ka ek jod (sum) wala Doc, jisme "_ids" / "_pnos" me andar ki purchase. Sirf dikhane ke liye; kuch nahi likhta.
 */
object ParchiGroup {
    private val SUM = listOf("totalAmount", "grandTotal", "dueAmount", "pendingAmount", "paidAmount", "advanceAmount", "paidCash", "paidBank",
        "totalWeight", "totalNetWeight", "totalStoneWeight", "totalFineWeight", "gstAmount", "totalMaking", "totalOther", "totalPieces", "discountAmount",
        "systemAmount", "merchantSlipAmount")
    private fun skip(p: Doc) = p.str("type") == "Rate Cut (Settlement)" || p.str("category").contains("Jobwork")
    private fun legacy(p: Doc) = p.str("merchantId") + "|" + p.str("date").take(16) + "|" + p.str("type")

    /** Order wahi jo list ka; parchiId wale ek saath; purani bina parchiId wali: ek vyapari + ek minute (2 ya zyada ho tabhi) */
    fun groups(list: List<Doc>): List<List<Doc>> {
        val legacyCount = list.filter { it.str("parchiId").isBlank() && !skip(it) }.groupingBy { legacy(it) }.eachCount()
        val out = LinkedHashMap<String, MutableList<Doc>>()
        list.forEachIndexed { i, p ->
            val k = when {
                p.str("parchiId").isNotBlank() -> "P:" + p.str("parchiId")
                !skip(p) && (legacyCount[legacy(p)] ?: 0) > 1 -> "L:" + legacy(p)
                else -> "S:$i"
            }
            out.getOrPut(k) { ArrayList() }.add(p)
        }
        return out.values.map { g -> g.sortedBy { anyNum(it["purchaseNo"]) } }
    }

    /** Hisaab (khaata, Quick Book, Day Book) ke liye: ek parchi me bhi Fixed (making line) aur Unfixed alag jod, taaki paisa aur sona dono sahi gine (v124) */
    fun merge(list: List<Doc>): List<Doc> = groups(list).flatMap { g -> g.groupBy { it.str("type") }.values.map { t -> if (t.size == 1) t[0] else merged(t) } }

    /** Sirf us din bani parchi jodo (Day Book); baaki waise hi */
    fun mergeWhere(list: List<Doc>, pick: (Doc) -> Boolean): List<Doc> = list.filter { !pick(it) } + merge(list.filter(pick))

    fun merged(g: List<Doc>): Doc {
        val m = LinkedHashMap<String, Any?>(g[0])
        SUM.forEach { k -> if (g.any { it.containsKey(k) }) m[k] = Math.round(g.sumOf { anyNum(it[k]) } * 1000) / 1000.0 }
        m["itemDetails"] = g.flatMap { it.list("itemDetails") }
        m["payments"] = g.flatMap { it.list("payments") }
        val pur = g.map { it.str("purity") }.distinct()
        if (pur.size > 1) m["purity"] = "Mix"
        m["category"] = "Parchi (${g.size} line)"
        m["purchaseNo"] = g.joinToString(",") { it.str("purchaseNo").ifBlank { it.str("id") } }
        m["_ids"] = g.map { it.str("id").ifBlank { it.str("_docId") } }
        m["_pnos"] = g.map { it.str("purchaseNo") }.filter { it.isNotBlank() }
        m["_members"] = g
        return m
    }

    fun ids(p: Doc): List<String> = (p["_ids"] as? List<*>)?.map { it.toString() } ?: listOf(p.str("id"))
    fun members(p: Doc): List<Doc> = (p["_members"] as? List<*>)?.mapNotNull { @Suppress("UNCHECKED_CAST") (it as? Doc) } ?: listOf(p)

    /** Ye cashbook entry is purchase (ya parchi ki kisi line) ki hai? */
    fun owns(p: Doc, c: Doc): Boolean {
        val pid = c.str("purchaseId")
        if (pid.isNotBlank()) return pid in ids(p)
        val note = c.str("note").lowercase()
        val refs = ((p["_pnos"] as? List<*>)?.map { it.toString() } ?: listOf(p.str("purchaseNo").ifBlank { p.str("id") })) + ids(p)
        return refs.filter { it.isNotBlank() }.any { Regex("\\bpur-" + Regex.escape(it.lowercase()) + "\\b").containsMatchIn(note) }
    }
}
