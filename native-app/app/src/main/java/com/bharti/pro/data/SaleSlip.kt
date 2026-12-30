package com.bharti.pro.data

import com.bharti.pro.ui.screens.CustomItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Sale / estimate ki parchi (📷) -> Naya Bill bharna. Website photo-slip.js ka saleStateOf + saleCalc + psFillSales hubahu:
 * stock me item mile to stock sale (making itni ki item ki raqam parchi jaisi aaye), na mile to Custom item; purana maal exchange,
 * discount, jama. Save aadmi khud dabata hai.
 */
object SaleSlip {
    /** voice = bol kar bana (VoiceSale): naam Hindi me ho sakta hai, notes = jo bola par bhar nahi sakte */
    class Pre(val raw: JSONObject, val voice: Boolean = false, val notes: List<String> = emptyList())
    @Volatile var pending: Pre? = null
    /** v189: Naya Bill pehle se khula ho to bhi pata chale */
    var seq by androidx.compose.runtime.mutableIntStateOf(0); private set
    fun offer(p: Pre) { pending = p; seq++ }

    /** 🎤 boli hui sale ({intent:"sale", sale:{amount,item_name,item_code,metal,purity,weight_g,payments,customer_name,mobile}}) -> parchi jaisa JSON */
    fun fromVoice(r: JSONObject): JSONObject {
        val v = r.optJSONObject("sale") ?: JSONObject()
        fun g(k: String) = v.opt(k)?.takeIf { it != JSONObject.NULL }
        val item = JSONObject()
        g("item_code")?.let { item.put("code", it) }; g("item_name")?.let { item.put("name", it) }
        g("metal")?.let { item.put("metal", it) }; g("purity")?.let { item.put("purity", it) }
        g("weight_g")?.let { item.put("gross_g", it) }; g("amount")?.let { item.put("amount", it) }
        val o = JSONObject().put("type", "sale").put("items", org.json.JSONArray().put(item))
        g("payments")?.let { o.put("payments", it) }
        g("customer_name")?.let { o.put("customer_name", it) }; g("mobile")?.let { o.put("mobile", it) }
        return o
    }

    class Built(
        val cust: Doc?, val name: String, val mobile: String,
        val lines: List<CartLine>, val olds: List<OldLine>, val discount: Double, val pays: List<Payment>, val warns: List<String>,
    )

    private fun s(o: JSONObject?, k: String) = o?.optString(k)?.takeIf { it.isNotBlank() && it != "null" }?.trim() ?: ""
    private fun d(o: JSONObject?, k: String) = o?.optString(k)?.replace(",", "")?.toDoubleOrNull() ?: 0.0

    // Haath ki likhai me S/5, O/0, I/1, B/8, Z/2, G/6 aksar gadbad: dono taraf same naap se milao
    private val CONF = mapOf('S' to '5', 'O' to '0', 'Q' to '0', 'D' to '0', 'I' to '1', 'L' to '1', 'B' to '8', 'Z' to '2', 'G' to '6')
    private fun exactKey(v: String) = v.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
    private fun fuzzyKey(v: String) = exactKey(v).map { CONF[it] ?: it }.joinToString("")

    fun metalOf(v: String): String { val l = v.lowercase(); return if (Regex("silver|chandi|chaandi|चांदी|चाँदी").containsMatchIn(l)) "Silver" else if (Regex("gold|sona|सोना").containsMatchIn(l)) "Gold" else "" }
    fun purityOf(v: String, metal: String): String {
        val x = v.lowercase().replace(Regex("\\s+"), "")
        if (metal == "Silver") return if (Regex("92\\.?5|925").containsMatchIn(x)) "Silver 92.5%" else "Silver"
        if (Regex("^24|999|995").containsMatchIn(x)) return "24K"
        if (Regex("^18|75").containsMatchIn(x)) return "18K"
        return "22K"
    }
    private fun modeOf(l: String) = when (l.trim().lowercase()) { "b" -> "Bank Transfer"; "c" -> "Cash"; "u" -> "UPI"; else -> "" }

    /** solveMaking: GST ke saath total T ho, isliye making */
    private class Sol(val mk: Double, val total: Double)
    private fun solveMaking(t: Double, goldVal: Double, gstPct: Double, applyGst: Boolean): Sol {
        val div = if (applyGst) 1 + gstPct / 100 else 1.0
        val mk0 = Math.round(t / div) - goldVal
        var best: Sol? = null
        for (dd in listOf(0, -1, 1, -2, 2, -3, 3)) {
            val mk = mk0 + dd; val base = goldVal + mk
            val g = if (applyGst) Math.round(base * gstPct / 100).toDouble() else 0.0
            val c = Sol(mk, base + g)
            if (c.total == t) return c
            if (best == null || Math.abs(c.total - t) < Math.abs(best.total - t)) best = c
        }
        return best!!
    }

    fun build(p: Pre, inv: List<Doc>, custs: List<Doc>, rates: Map<*, *>?, modes: Map<*, *>?, gstPct: Double, applyGst: Boolean): Built {
        val r = p.raw
        val warns = arrayListOf<String>()
        var pays = (0 until (r.optJSONArray("payments")?.length() ?: 0)).mapNotNull { r.optJSONArray("payments")!!.optJSONObject(it) }
            .map { Math.round(d(it, "amount")).toDouble() to modeOf(s(it, "mode")) }.filter { it.first > 0 }
        if (pays.any { it.second.isEmpty() }) warns.add("Parchi par payment ka mode nahi mila, Cash maana hai")
        val code0 = s(r, "item_code").uppercase().replace(Regex("\\s+"), ""); val name0 = s(r, "item_name")
        val metal0 = metalOf(s(r, "metal")).ifEmpty { metalOf(name0) }
        class It(val code: String, val name: String, val metal: String, val purity: String, val gross: Double, val stone: Double, val amount: Double)
        val ja = r.optJSONArray("items")
        var items = (0 until (ja?.length() ?: 0)).mapNotNull { ja!!.optJSONObject(it) }.map { i ->
            val pur = s(i, "purity"); val nm = s(i, "name")
            val metal = metalOf(s(i, "metal")).ifEmpty { metalOf(nm) }.ifEmpty { if (OrderWriter.isSilverPurity(pur)) "Silver" else "Gold" }
            It(s(i, "code").uppercase().replace(Regex("\\s+"), ""), nm, metal, purityOf(pur, metal), d(i, "gross_g").coerceAtLeast(0.0), d(i, "stone_g").coerceAtLeast(0.0), Math.round(d(i, "amount")).toDouble())
        }.filter { it.code.isNotEmpty() || it.name.isNotEmpty() || it.gross > 0 || it.amount > 0 }
        if (items.isEmpty() && (code0.isNotEmpty() || name0.isNotEmpty() || d(r, "weight_g") > 0)) // purani simple parchi
            items = listOf(It(code0, name0, metal0.ifEmpty { "Gold" }, purityOf(s(r, "purity"), metal0.ifEmpty { "Gold" }), d(r, "weight_g"), 0.0, 0.0))
        val oa = r.optJSONArray("old_items")
        val olds0 = (0 until (oa?.length() ?: 0)).mapNotNull { oa!!.optJSONObject(it) }.filter { d(it, "weight_g") > 0 }
        val disc = Math.round(d(r, "discount")).toDouble()
        val slipBal = if (r.isNull("balance") || s(r, "balance").isEmpty()) null else Math.round(d(r, "balance")).toDouble()
        val hasBoxes = items.any { it.amount > 0 } || olds0.isNotEmpty() || slipBal != null
        val payIsAmount = !hasBoxes

        // purana maal (oldCalc)
        val olds = olds0.mapIndexedNotNull { k, o ->
            val metal = metalOf(s(o, "metal")).ifEmpty { metalOf(s(o, "name")) }.ifEmpty { "Gold" }
            val w = d(o, "weight_g"); val pct = d(o, "purity_pct"); val rate = d(o, "rate").takeIf { it > 0 } ?: OldLine.todayRate(metal, rates)
            when {
                !(pct > 0 && pct <= 100) -> { warns.add("Purana maal ${k + 1}: purity % nahi padha, Old Gold se khud jodo"); null }
                rate <= 0 -> { warns.add("Purana maal ${k + 1}: bhav nahi hai"); null }
                else -> OldLine.make(metal, s(o, "name").ifBlank { if (metal == "Silver") "Old Silver" else "Old Gold" }, w, 0.0, pct, rate, Math.round(d(o, "amount")).toDouble().takeIf { it > 0 })
            }
        }
        val oldTot = olds.sumOf { it.value }
        val paid = pays.sumOf { it.first }
        val simple = if (payIsAmount && items.size == 1 && items[0].amount <= 0) paid + oldTot + disc else 0.0

        // items (itemCalc)
        val stock = inv.filter { it.str("status") == "stock" && it.str("barcode").isNotBlank() }
        val lines = arrayListOf<CartLine>()
        items.forEachIndexed { k, x ->
            val label = x.name.ifBlank { x.code }.ifBlank { "Item ${k + 1}" }
            val ek = exactKey(x.code); val fk = fuzzyKey(x.code)
            val exact = if (ek.isEmpty()) null else stock.firstOrNull { s2 -> exactKey(s2.str("barcode")) == ek }
            val fuzzy = if (ek.isEmpty() || exact != null) emptyList() else stock.filter { s2 -> fuzzyKey(s2.str("barcode")) == fk }
            val item = exact ?: fuzzy.singleOrNull()
            val t = x.amount.takeIf { a -> a > 0 } ?: simple
            if (item != null) {
                if (BillWriter.isLot(item, modes)) { warns.add("$label (${item.str("barcode")}): bulk / kai-piece / chaandi wala stock maal, Barcode se khud jodo"); return@forEachIndexed }
                if (exact == null) warns.add("Item code milta-julta mila (${item.str("barcode")}), sahi hai ya nahi dekh lo")
                val gross = item.num("grossWt").takeIf { g -> g > 0 } ?: item.num("netWt").takeIf { g -> g > 0 } ?: item.num("weight")
                val stone = item.num("stoneWt"); val rate = BillWriter.rateFor(item, rates)
                val net = Math.max(0.0, gross - stone)
                if (net <= 0 || rate <= 0) { warns.add("$label: wajan ya aaj ka bhav nahi"); return@forEachIndexed }
                if (t <= 0) { warns.add("$label: item ki raqam nahi padhi, Barcode se khud jodo"); return@forEachIndexed }
                val goldVal = Math.round(net * rate).toDouble()
                val sol = solveMaking(t, goldVal, gstPct, applyGst)
                if (sol.mk < 0) warns.add("$label: making minus (${Fmt.rs(sol.mk)}), raqam ${Fmt.rs(t)} sone/chaandi ki keemat ${Fmt.rs(goldVal)} se kam hai")
                lines.add(CartLine.make(item, gross, stone, 1, rate, "flat", sol.mk, gstPct))
            } else {
                if (fuzzy.size > 1) { warns.add("$label: milte-julte kai item (${fuzzy.joinToString(", ") { f -> f.str("barcode") }}), Barcode se sahi wala jodo"); return@forEachIndexed }
                if (x.code.isNotEmpty()) warns.add("${x.code} stock me nahi mila, Custom item bana diya")
                if (x.name.isBlank()) { warns.add("$label: item ka naam nahi padha, Custom se khud jodo"); return@forEachIndexed }
                val net = Math.max(0.0, x.gross - x.stone)
                val rate = CustomItem.rate(x.metal, x.purity, 0.0, rates)
                if (net <= 0) { warns.add("$label: wajan (gram) nahi padha, Custom se khud jodo"); return@forEachIndexed }
                if (rate <= 0) { warns.add("$label: aaj ka bhav (Settings > Rates) nahi hai"); return@forEachIndexed }
                if (t <= 0) { warns.add("$label: item ki raqam nahi padhi, Custom se khud jodo"); return@forEachIndexed }
                val goldVal = Math.round(net * rate).toDouble()
                val sol = solveMaking(t, goldVal, gstPct, applyGst)
                if (sol.mk < 0) warns.add("$label: making minus (${Fmt.rs(sol.mk)}), raqam ${Fmt.rs(t)} keemat ${Fmt.rs(goldVal)} se kam hai")
                lines.add(CustomItem.line(x.metal, x.name, x.purity, x.gross, x.stone, rate, "flat", sol.mk, gstPct))
            }
        }
        if (lines.isEmpty() && olds.isEmpty()) warns.add("Parchi se koi item nahi juda, khud jodo")
        if (hasBoxes) pays = pays.filter { it.first > 0 }

        val itemTot = lines.sumOf { it.baseAmount + if (applyGst) it.gstAmount else 0.0 }
        val bal = itemTot - oldTot - disc - paid
        if (slipBal != null && Math.abs(bal - slipBal) > 1) warns.add("Parchi par Balance ${Fmt.rs(slipBal)}, app ka ${Fmt.rs(bal)}")

        val name = s(r, "customer_name"); val mobile = s(r, "mobile").filter { it.isDigit() }.takeLast(10)
        if (p.voice) {
            val byMob = if (mobile.length == 10) OrderSlip.findCust(custs, "", mobile) else null
            val near = if (byMob != null || name.isBlank()) emptyList() else com.bharti.pro.voice.VoiceName.find(name, custs) { it.str("name") }
            val c = byMob ?: near.singleOrNull()
            if (c != null) warns.add("Grahak ${c.str("name")} maana hai" + (c.str("mobile").takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") + ", sahi hai na? Dekh lo")
            else if (near.size > 1) warns.add("Is naam ke ${near.size} grahak hain, sahi wala chuno")
            else warns.add("Grahak purani list me nahi mila: chuno, ya naam aur mobile dekh lo (naya ban jayega)")
            if (lines.any { it.invId.startsWith("manual_") }) warns.add("Item Custom juda hai, stock se nahi ghatega. Stock ka maal ho to use hata kar Barcode se jodo")
            return Built(c, com.bharti.pro.voice.VoiceName.roman(name), mobile, lines, olds, disc, pays.map { Payment(it.second.ifEmpty { "Cash" }, it.first) }, p.notes + warns)
        }
        val cust = OrderSlip.findCust(custs, name, mobile)
        if (cust == null && (name.isBlank() || mobile.length != 10)) warns.add("Grahak nahi mila: naam aur 10 ank ka mobile daalo, ya purana grahak chuno")
        return Built(cust, name, mobile, lines, olds, disc, pays.map { Payment(it.second.ifEmpty { "Cash" }, it.first) }, warns)
    }
}
