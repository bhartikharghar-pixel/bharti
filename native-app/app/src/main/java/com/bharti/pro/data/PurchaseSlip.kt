package com.bharti.pro.data

import org.json.JSONObject
import java.time.LocalDate

/**
 * 📷 Vyapari ki parchi (purchase memo) → Nayi Purchase. Sirf app me (website ke photo-slip.js me purchase nahi hai).
 * Gemini sirf padhta hai; save har line ki alag purchase PurchaseWriter.save (purchases.html savePurchase hubahu) se hoti hai,
 * kyunki website me bhi ek purchase = ek category (box).
 */
object PurchaseSlip {
    const val PROMPT = """You read a handwritten purchase memo (cash / credit memo) that a jewellery wholesaler (vendor) gave to an Indian jewellery shop. Names are in Roman letters / Hindi, digits are handwritten.
Return ONLY JSON:
{"vendor_name":string|null,"vendor_mobile":string|null,"date":"YYYY-MM-DD"|null,"metal":"gold"|"silver"|null,"rate":number|null,"lines":[{"name":string|null,"code":string|null,"weight_g":number|null,"making_per_g":number|null,"making_amount":number|null,"box":string|null,"pieces":number|null}],"total_weight_g":number|null,"metal_amount":number|null,"making_total":number|null,"grand_total":number|null}
How these memos are usually written:
- The vendor name is at the top near "From", often with a mobile number (10 digits). A number written just under the vendor name like "152.8" is the metal RATE (rupees per gram for silver, or per 10 gram for gold). Copy it into rate exactly as written.
- Item lines: the left column has a short item name (BR, TR, Tops, Bali, Body k., Bagodi, Ring, Chain...). Something like "(+B1D) 130x" in the particular column: the letters in brackets are the vendor's code -> put in code; the number with x (130) is the MAKING charge in rupees per gram -> making_per_g. The column printed "RATE" very often holds the WEIGHT in grams (12.4, 24, 7) -> weight_g. The AMOUNT column = weight x making (12.4 x 130 = 1612) -> making_amount.
- A number in an extra column at the far right (sometimes headed "Box") is the BOX number where the shop stored that item, NOT pieces -> box (just the number as text). pieces only if clearly written as pcs/nag.
- At the bottom: "152.800 x 75.8" and its result is rate x total weight = metal_amount (total_weight_g = 75.8); the sum of the amount column is making_total; the final big total (metal_amount + making_total) is grand_total.
- metal: "silver" if the vendor name or items say silver / chandi / sterling or the rate is small (under 1000 per gram); "gold" if gold / sona / 22k / 916.
- Use null for anything unreadable. No explanation, JSON only."""

    class Line(val name: String, val code: String, val weight: Double, val makingPerG: Double, val makingAmt: Double, val box: String, val pieces: Int)
    class Pre(val vendor: String, val mobile: String, val date: LocalDate?, val silver: Boolean, val ratePerG: Double, val lines: List<Line>,
              val totalWt: Double, val metalAmt: Double, val makingTotal: Double, val grand: Double)

    @Volatile var pending: Pre? = null

    private fun d(o: JSONObject?, k: String): Double = o?.opt(k)?.let { v -> if (v is Number) v.toDouble() else v.toString().replace(",", "").toDoubleOrNull() } ?: 0.0
    private fun s(o: JSONObject?, k: String): String = o?.optString(k)?.takeIf { it.isNotBlank() && it != "null" }?.trim() ?: ""

    fun parse(r: JSONObject): Pre {
        val arr = r.optJSONArray("lines")
        val lines = ArrayList<Line>()
        if (arr != null) for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val w = d(o, "weight_g"); var mpg = d(o, "making_per_g"); val ma = d(o, "making_amount")
            if (mpg <= 0 && w > 0 && ma > 0) mpg = jsFixed(ma / w, 2)
            if (w <= 0 && ma <= 0) continue
            lines.add(Line(s(o, "name"), s(o, "code"), w, mpg, ma, s(o, "box").filter { it.isLetterOrDigit() }, d(o, "pieces").toInt()))
        }
        var rate = d(r, "rate")
        val silver = s(r, "metal").lowercase() == "silver" || (s(r, "metal").isEmpty() && rate in 1.0..1000.0)
        // bhav: chaandi kg me likha ho to gram, sona 10 gram ka ho to gram
        if (silver && rate > 1000) rate /= 1000
        if (!silver && rate > 20000) rate /= 10
        val date = try { s(r, "date").takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) } } catch (_: Exception) { null }
        return Pre(s(r, "vendor_name"), s(r, "vendor_mobile").filter { it.isDigit() }.takeLast(10), date, silver, rate, lines,
            d(r, "total_weight_g"), d(r, "metal_amount"), d(r, "making_total"), d(r, "grand_total"))
    }

    /** mobile se, warna naam milake */
    fun matchMerchant(p: Pre, ms: List<Doc>): Doc? {
        if (p.mobile.length == 10) ms.firstOrNull { it.str("mobile").filter { c -> c.isDigit() }.takeLast(10) == p.mobile }?.let { return it }
        val key = p.vendor.lowercase().filter { it.isLetter() }
        if (key.length < 3) return null
        return ms.firstOrNull { val n = it.str("name").lowercase().filter { c -> c.isLetter() }; n.isNotEmpty() && (n.contains(key) || key.contains(n)) }
            ?: ms.firstOrNull { val n = it.str("name").lowercase().filter { c -> c.isLetter() }; n.length >= 4 && key.length >= 4 && n.take(4) == key.take(4) }
    }

    /** "Box 16" → category jiske naam me box aur aakhri ank 16 ho (S box 16 / Silver box 16) */
    fun categoryFor(box: String, cats: List<String>): String? {
        if (box.isEmpty()) return null
        val num = box.filter { it.isDigit() }.trimStart('0').ifEmpty { if (box.any { it.isDigit() }) "0" else "" }
        if (num.isEmpty()) return cats.firstOrNull { it.equals(box, true) }
        val rx = Regex("(\\d+)\\s*$")
        return cats.firstOrNull { c -> c.lowercase().contains("box") && rx.find(c)?.groupValues?.get(1)?.trimStart('0')?.ifEmpty { "0" } == num }
            ?: cats.firstOrNull { c -> rx.find(c)?.groupValues?.get(1)?.trimStart('0')?.ifEmpty { "0" } == num }
    }

    /** Ek line ki purchase ka kul (PurchaseWriter.calc jaisa: touch 100, fine = wazan) */
    fun lineTotal(weight: Double, ratePerG: Double, making: Double) = Math.round(weight * ratePerG + making).toDouble()
}
