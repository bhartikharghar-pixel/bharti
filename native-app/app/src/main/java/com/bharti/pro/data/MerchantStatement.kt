package com.bharti.pro.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Vyapari ka Poora khaata — merchants.html generateReport + renderPaperPage + khRender hubahu:
 * purchase (Fixed / Unfixed / Rate Cut), chalu order ka jobwork (purity baaki bhi), payment / settlement (fixed = bhav kata),
 * Hisab Clear, purani entry; opening (getEffectiveOpeningBalances), har entry ke baad ka baaki (runCash / runGold / runSilver).
 */
object MerchantStatement {
    private fun pf(v: Any?) = QuickDay.pf(v)
    private fun S(v: Any?) = if (v == null) "undefined" else QuickDay.js(v)
    private fun f3(v: Double) = java.math.BigDecimal(v).setScale(3, java.math.RoundingMode.HALF_UP).toPlainString()
    private fun f1(v: Double) = java.math.BigDecimal(v).setScale(1, java.math.RoundingMode.HALF_UP).toPlainString()
    /** merchants.html parseNum */
    private fun parseNum(v: Any?): Double {
        if (v is Number) return v.toDouble()
        if (v == null || !truthy(v)) return 0.0
        return pf(v.toString().replace(",", "").replace(Regex("[^\\d.-]"), ""))
    }
    /** JS (n).toLocaleString() (en-US jaisa) / en-IN */
    private fun loc(v: Double) = if (v % 1.0 == 0.0) java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(v.toLong()) else java.text.DecimalFormat("#,##0.###", java.text.DecimalFormatSymbols(java.util.Locale.US)).format(v)
    fun inr(v: Double) = Fmt.indian(Math.round(v))

    /** getSafeDateISO: JS new Date(x) ka epoch (ms) */
    fun jsDate(v: Any?, offset: Long = 0): Long {
        val s = v?.toString() ?: ""
        val t: Long? = try {
            when {
                Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(s) -> LocalDate.parse(s).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                Regex(".*(Z|[+-]\\d{2}:\\d{2})$").matches(s) -> Instant.parse(if (s.matches(Regex(".*[+-]\\d{2}:\\d{2}$"))) java.time.OffsetDateTime.parse(s).toInstant().toString() else s).toEpochMilli()
                s.contains("T") -> LocalDateTime.parse(s.take(23)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                else -> null
            }
        } catch (_: Exception) { null }
        return (t ?: System.currentTimeMillis()) + offset
    }

    class Fx(val metal: String, val wt: Double, val rate: Double, val side: String)
    class Tx(
        val date: Long, val type: String, val desc: String, val gold: Double, val silver: Double, val cash: Double,
        val isClear: Boolean = false, val isRateCut: Boolean = false, val rcSilver: Boolean = false, val rcBasis: String = "", val rcRate: Double = 0.0,
        val fx: List<Fx> = emptyList(), val payId: Any? = null, val oldId: Any? = null, val pendingGross: Double = 0.0, val fromOrder: Boolean = false,
    ) { var runGold = 0.0; var runSilver = 0.0; var runCash = 0.0 }
    class Report(val txs: List<Tx>, val category: String, val openG: Double, val openS: Double, val openC: Double, val hasClear: Boolean,
                 val pendingGold: Double, val pendingSilver: Double)

    fun build(m: Doc, purchases: List<Doc>, payments: List<Doc>, orders: List<Doc>, inventory: List<Doc>): Report {
        val mId = S(m["id"])
        val myP = purchases.filter { S(it["merchantId"]) == mId && it["status"] != "cancelled" }
        val myPay = payments.filter { S(it["merchantId"]) == mId && it["status"] != "cancelled" }
        val myO = orders.filter { S(it["merchantId"]) == mId }
        val tx = ArrayList<Tx>()
        fun payAmt(p: Map<String, Any?>) = if (p.containsKey("amount") && p["amount"] != null) pf(p["amount"]) else (if (truthy(p["cash"])) pf(p["cash"]) else 0.0)

        for (p in ParchiGroup.merge(myP)) { // v113: ek parchi ek line
            val catTxt = S(p["category"]?.takeIf { truthy(it) } ?: "Purchase").replace(Regex("\\(Ord #(\\d+)\\)")) { mm -> val oo = orders.firstOrNull { S(it["id"]) == mm.groupValues[1] }; if (oo != null && truthy(oo["invoiceNo"])) "(${oo["invoiceNo"]})" else mm.value }
            var desc = "$catTxt - Ref #" + (if (truthy(p["purchaseNo"])) "PUR-" + S(p["purchaseNo"]) else S(p["id"]))
            var g = 0.0; var s = 0.0; var c = 0.0
            val inv = (p["itemDetails"] as? List<*>)?.firstOrNull() as? Map<String, Any?> ?: emptyMap()
            val isSilv = p["metal"] == "Silver" || (truthy(p["category"]) && S(p["category"]).uppercase().contains("SILVER")) || (truthy(inv["category"]) && S(inv["category"]).uppercase().contains("SILVER")) ||
                (truthy(inv["purity"]) && (S(inv["purity"]).uppercase().contains("SIL") || S(inv["purity"]).contains("92.5")))
            val type = S(p["type"]); val pno = S(p["purchaseNo"]?.takeIf { truthy(it) } ?: p["id"])
            if (type == "Fixed" || type == "Rate Cut (Settlement)") {
                c = pf(p["totalAmount"])
                desc += " (Total Bill: ₹${S(p["totalAmount"])})"
                val paid = pf(p["paidAmount"])
                var later = 0.0
                myPay.filter { S(it["purchaseId"]) in ParchiGroup.ids(p) }.forEach { pm ->
                    val mult = if (pm["paymentType"] == "IN") -1 else 1
                    var a = payAmt(pm)
                    if (pm["goldType"] == "fixed" && pf(pm["gold"]) > 0) a += pf(pm["gold"]) * pf(pm["rate"])
                    later += a * mult
                }
                val instant = Math.round(paid - later).toDouble()
                if (instant > 0) tx.add(Tx(jsDate(p["date"], 1000), "Advance Paid", "Cash Paid instantly for PUR-$pno", 0.0, 0.0, -instant))
            }
            if (type == "Unfixed" || type == "Rate Cut (Settlement)") {
                if (isSilv) s = pf(p["totalFineWeight"]) else g = pf(p["totalFineWeight"])
                var act = parseNum(p.or("totalNetWeight", "totalWeight", "totalGrossWeight", "grossWt"))
                if (act == 0.0) act = pf(p["totalFineWeight"])
                val dp = p.or("purity", "averagePurity")?.let { S(it) } ?: (if (inv.isNotEmpty()) S(inv["purity"]) else "24K / Fine")
                desc += " · Actual Wt: ${f3(act)}g | Purity: $dp ➔ Fine: ${f3(pf(p["totalFineWeight"]))}g"
            }
            if (type == "Unfixed" && pf(p["paidAmount"]) > 0) tx.add(Tx(jsDate(p["date"], 1000), "Advance Paid", "Cash Paid with Unfixed PUR-$pno", 0.0, 0.0, -pf(p["paidAmount"])))
            val rc = if (type == "Rate Cut (Settlement)") Regex("\\[\\s*([^@\\]]+?)\\s*@\\s*₹?\\s*([\\d,.]+)\\s*]").find(S(p["category"]?.takeIf { truthy(it) } ?: "")) else null
            tx.add(Tx(jsDate(p["date"]), type, desc, g, s, c, isRateCut = type == "Rate Cut (Settlement)", rcSilver = isSilv,
                rcBasis = rc?.groupValues?.get(1)?.trim() ?: "", rcRate = rc?.let { pf(it.groupValues[2].replace(",", "")) } ?: 0.0))
        }

        var pendG = 0.0; var pendS = 0.0
        myO.filter { it["status"] == "in_progress" }.forEach { o ->
            val fine = pf(o["issuedFineWt"])
            if (fine > 0) {
                val isSilv = o["metal"] == "Silver" || (truthy(o["category"]) && S(o["category"]).uppercase().contains("SILVER")) || (truthy(o["issuedPurity"]) && (S(o["issuedPurity"]).uppercase().contains("SIL") || S(o["issuedPurity"]).contains("92.5")))
                if (isSilv) pendS += fine else pendG += fine
                val gross = pf(o.or("issuedWt", "issuedGrossWt", "grossWt", "issuedFineWt"))
                tx.add(Tx(jsDate(o["orderDate"]), "Jobwork Issued", "Assigned Order ${o["invoiceNo"]?.takeIf { truthy(it) }?.let { S(it) } ?: ("ORD-" + S(o["id"]))} · Gross: ${f3(gross)}g × Purity: ${o["issuedPurity"]?.takeIf { truthy(it) }?.let { S(it) } ?: "N/A"} = Fine: ${f3(fine)}g",
                    if (isSilv) 0.0 else -fine, if (isSilv) -fine else 0.0, 0.0))
            } else if (truthy(o["issuedPurityPending"]) && pf(o["issuedGrossWt"]) > 0) {
                val g = pf(o["issuedGrossWt"]); val est = pf(o["issuedEstPurity"])
                tx.add(Tx(jsDate(o.or("assignedDate", "orderDate")), "Jobwork Issued (Purity Baaki)",
                    "Order ${o["invoiceNo"]?.takeIf { truthy(it) }?.let { S(it) } ?: ("ORD-" + S(o["id"]))}: ${f3(g)}g purana sona diya — purity baaki" + (if (est != 0.0) " (andaaz ${OrderWriter.jsNum(est)}% ≈ ${f3(g * est / 100)}g)" else "") + " · Balance me tab judega jab order me purity bharoge",
                    0.0, 0.0, 0.0, pendingGross = g))
            }
        }

        for (p in myPay) {
            val parts = ArrayList<String>()
            val mult = if (p["paymentType"] == "IN") 1 else -1
            val raw = payAmt(p)
            var c = raw * mult; var g = 0.0; var s = 0.0
            val fx = ArrayList<Fx>()
            val gold = pf(p["gold"])
            if (truthy(p["isClearEntry"]) || p["mode"] == "Hisab Clear (Neel)") {
                if (raw > 0) parts.add("Hisab Clear (Cash ₹${loc(raw)})")
                if (gold > 0) { val mn = p["metal"]?.takeIf { truthy(it) }?.let { S(it) } ?: "Gold"; if (mn == "Silver") s = gold * mult else g = gold * mult; parts.add("Hisab Clear ($mn ${f3(gold)}g)") }
                if (raw == 0.0 && gold == 0.0) parts.add("Hisab Clear Marker")
                tx.add(Tx(jsDate(p["date"]), "Hisab Clear (Zero)", parts.joinToString(" | "), g, s, c, isClear = true))
                continue
            }
            if (raw > 0) parts.add("Cash ₹${loc(raw)} (${p["mode"]?.takeIf { truthy(it) }?.let { S(it) } ?: "Cash"})" + if (truthy(p["note"])) " - ${S(p["note"])}" else "")
            if (gold > 0) {
                val mn = p["metal"]?.takeIf { truthy(it) }?.let { S(it) } ?: "Gold"
                var gross = parseNum(p["originalGrossWt"]).takeIf { it != 0.0 } ?: gold
                var dp = p["purity"]?.takeIf { truthy(it) }?.let { S(it) } ?: (if (truthy(p["purityPercent"])) S(p["purityPercent"]) + "%" else if (gross > 0) f1(gold / gross * 100) + "%" else "100%")
                if (truthy(p["inventoryBarcode"])) inventory.firstOrNull { it["barcode"] == p["inventoryBarcode"] }?.let { li ->
                    if (truthy(li["purity"]) && S(li["purity"]).lowercase() != "pending" && !truthy(p["purityPercent"])) dp = S(li["purity"])
                    else if (truthy(p["wasPending"]) || (truthy(li["purity"]) && S(li["purity"]).lowercase() == "pending")) { dp = "Tounch Pending"; gross = pf(li.or("grossWt", "netWt", "weight", "originalGrossWt") ?: p["originalGrossWt"]).takeIf { it != 0.0 } ?: gross }
                }
                if (p["goldType"] == "fixed") {
                    val rate = pf(p["rate"])
                    c += Math.round(gold * rate) * mult
                    parts.add("Fixed $mn ${f3(gold)}g @ ₹${S(p["rate"])}/g" + if (gross != gold) " (${f3(gross)}g × $dp = ${f3(gold)}g Pure)" else "")
                    fx.add(Fx(if (mn == "Silver") "Silver" else "Gold", gold, rate, if (mult == 1) "J" else "N"))
                } else {
                    if (mn == "Silver") s = gold * mult else g = gold * mult
                    parts.add("$mn ${if (mult == 1) "Received (IN)" else "Given (OUT)"} · Actual Wt: ${f3(gross)}g | Purity: $dp ➔ Pure: ${f3(gold)}g")
                }
            }
            var type = "Settlement (${S(p["paymentType"])})"
            if (fx.isNotEmpty()) type = "${if (fx[0].metal == "Silver") "Chandi" else "Sona"} ${if (fx[0].side == "J") "Aayi" else "Gayi"} + Bhav Kata"
            tx.add(Tx(jsDate(p["date"]), type, parts.joinToString(" | "), g, s, c, fx = fx, payId = p["id"],
                fromOrder = truthy(p["orderId"]) || p["mode"] == "System Audit" || Regex("Rep #|Paid for ").containsMatchIn(S(p["note"] ?: ""))))
        }

        ((m["oldEntries"] as? List<*>) ?: emptyList<Any>()).forEach { e0 ->
            val e = e0 as? Map<String, Any?> ?: return@forEach
            val sgn = if (e["side"] == "LIYA") 1 else -1
            val fine = pf(e["fine"]); val cut = if (truthy(e["rateCut"])) pf(e["cutAmount"]) else 0.0; val cash = pf(e["cash"])
            val isSil = e["metal"] == "Silver"; val mn = if (isSil) "Chandi" else "Sona"
            val parts = ArrayList<String>()
            if (fine > 0) {
                parts.add("$mn${if (truthy(e["item"])) " " + S(e["item"]) else ""}: ${f3(pf(e["wt"]))}g × (${e["purity"]?.takeIf { truthy(it) }?.let { S(it) } ?: "0"} + ${e["wastage"]?.takeIf { truthy(it) }?.let { S(it) } ?: "0"}) = ${f3(fine)}g fine")
                if (truthy(e["rateCut"])) parts.add("Rate kata @ ₹${S(e["rate"])}${if (e["basis"] == "99.5") " (99.5)" else " (pure)"} = ₹${inr(cut)}")
            }
            if (cash > 0) parts.add("Amount ₹${inr(cash)} ${if (sgn == 1) "liya" else "diya"}")
            if (truthy(e["note"])) parts.add(S(e["note"]))
            tx.add(Tx(jsDate(S(e["date"]) + "T12:00:00"), "Purani Entry (${if (sgn == 1) "Liya" else "Diya"})", parts.joinToString(" | "),
                if (!isSil && !truthy(e["rateCut"])) sgn * fine else 0.0, if (isSil && !truthy(e["rateCut"])) sgn * fine else 0.0, sgn * (cut + cash),
                fx = if (truthy(e["rateCut"]) && fine > 0) listOf(Fx(if (isSil) "Silver" else "Gold", fine, pf(e["rate"]), if (sgn == 1) "J" else "N")) else emptyList(), oldId = e["id"]))
        }

        val sorted = tx.sortedBy { it.date }
        val lastClr = sorted.indexOfLast { it.isClear || it.type == "Hisab Clear (Zero)" }
        // getEffectiveOpeningBalances
        fun op(k: String, bal: String) = if (m.containsKey(k)) pf(m[k]) else (if (sorted.isEmpty()) pf(m[bal]) else 0.0)
        var oC = op("openingBalance", "balance"); var oG = op("openingGold", "goldBalance"); var oS = op("openingSilver", "silverBalance")
        if (lastClr != -1) {
            val opT = if (truthy(m["openingUpdatedAt"])) jsDate(m["openingUpdatedAt"]) else 0L
            if (opT == 0L || opT <= sorted[lastClr].date) { oC = 0.0; oG = 0.0; oS = 0.0 }
        }
        var rG = if (lastClr != -1) 0.0 else oG; var rS = if (lastClr != -1) 0.0 else oS; var rC = if (lastClr != -1) 0.0 else oC
        sorted.forEachIndexed { i, t ->
            rG += t.gold; rS += t.silver; rC += t.cash
            if (t.isClear) { if (i == lastClr) { rG = oG; rS = oS; rC = oC } else { rG = 0.0; rS = 0.0; rC = 0.0 } }
            t.runGold = if (Math.abs(rG) < 0.0005) 0.0 else rG; t.runSilver = if (Math.abs(rS) < 0.0005) 0.0 else rS; t.runCash = if (Math.abs(rC) < 0.5) 0.0 else rC
        }
        return Report(sorted, m["category"]?.takeIf { truthy(it) }?.let { S(it) } ?: "Both", oG, oS, oC, lastClr != -1, pendG, pendS)
    }

    /** renderPaperPage: dikhne wali entry + unka opening */
    class View(val rows: List<Tx>, val openG: Double, val openS: Double, val openC: Double, val fresh: Boolean)
    fun view(r: Report, showAll: Boolean): View {
        if (!showAll) {
            val lc = r.txs.indexOfLast { it.isClear || it.type == "Hisab Clear (Zero)" }
            if (lc != -1) return View(r.txs.subList(lc + 1, r.txs.size), r.openG, r.openS, r.openC, true)
            return View(r.txs, r.openG, r.openS, r.openC, false)
        }
        return if (r.hasClear) View(r.txs, 0.0, 0.0, 0.0, false) else View(r.txs, r.openG, r.openS, r.openC, false)
    }

    /** khFmt: (number, Dena/Lena/Saaf) */
    fun fmt(v: Double, cash: Boolean): Pair<String, String> {
        val a = Math.abs(v)
        if (if (cash) a < 0.5 else a < 0.0005) return (if (cash) "₹0" else "0.000 g") to "Saaf"
        return (if (cash) "₹" + inr(a) else f3(a) + " g") to (if (v > 0) "Dena" else "Lena")
    }
    fun w3(v: Double) = f3(v)
}
