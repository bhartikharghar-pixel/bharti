package com.bharti.pro.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate

/**
 * Order Book ki parchi (📷) -> Naya Order form bharna. Website photo-slip.js ka orderStateOf + createOrderHere hubahu:
 * aaj ka bhav, making 0 aur phir making itni ki total parchi ke barabar aaye (setOrderFinalAmount). Save aadmi khud dabata hai.
 */
object OrderSlip {
    class Item(val name: String, val purity: String, val weight: Double, val size: String)
    class Pre(
        val custId: String, val name: String, val mobile: String, val bookNo: String, val delivery: LocalDate?,
        val items: List<Item>, val total: Double, val advance: Double, val advMode: String, val advGuess: Boolean, val photo: String,
    )

    /** PhotoSlipSheet se NewOrderScreen tak (ek baar padha jaata hai) */
    @Volatile var pending: Pre? = null

    private fun s(o: JSONObject?, k: String) = o?.optString(k)?.takeIf { it.isNotBlank() && it != "null" }?.trim() ?: ""
    private fun d(o: JSONObject?, k: String) = o?.optString(k)?.replace(",", "")?.toDoubleOrNull() ?: 0.0

    /** normPurity */
    fun normPurity(v: String): String {
        val u = v.uppercase().replace(Regex("\\s+"), "")
        if (Regex("SIL|925|CHANDI").containsMatchIn(u)) return if (Regex("92\\.?5|925").containsMatchIn(u)) "Silver 92.5%" else "Silver"
        if (Regex("^24|999|995").containsMatchIn(u)) return "24K"
        if (Regex("^18|750|^75").containsMatchIn(u)) return "18K"
        if (Regex("^14|585").containsMatchIn(u)) return "14K"
        return "22K"
    }

    /** findCustLocal: pehle mobile, phir pura naam */
    fun findCust(custs: List<Doc>, name: String, mobile: String): Doc? {
        var c: Doc? = null
        if (mobile.length == 10) c = custs.firstOrNull { it.str("mobile").filter { ch -> ch.isDigit() }.takeLast(10) == mobile }
        if (c == null && name.isNotBlank()) c = custs.firstOrNull { it.str("name").trim().lowercase() == name.trim().lowercase() }
        return c
    }

    fun fromSlip(r: JSONObject, custs: List<Doc>, photo: String): Pre {
        val o = r.optJSONObject("order")
        val name = s(r, "customer_name"); val mobile = s(r, "mobile").filter { it.isDigit() }.takeLast(10)
        val arr = o?.optJSONArray("items")
        val items = (0 until (arr?.length() ?: 0)).mapNotNull { k ->
            val i = arr!!.optJSONObject(k) ?: return@mapNotNull null
            val w = d(i, "weight_g")
            Item(s(i, "name"), normPurity(s(i, "purity")), if (w > 0) w else 0.0, s(i, "size")).takeIf { it.name.isNotBlank() || it.weight > 0 }
        }
        val am = s(o, "advance_mode").lowercase()
        val dd = s(o, "delivery_date").takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val c = findCust(custs, name, mobile)
        return Pre(c?.str("id") ?: "", c?.str("name") ?: name, c?.str("mobile") ?: mobile, s(o, "book_no").replace(Regex("[^0-9A-Za-z-]"), ""), dd, items,
            Math.round(d(o, "total")).toDouble(), Math.round(d(o, "advance")).toDouble(), if (am == "upi" || am == "bank") "UPI" else "Cash", am.isEmpty(), photo)
    }

    /** Parchi ki purity -> app ki purity list ka naam */
    private fun appPurity(p: String, rates: Map<String, Any?>): String {
        if (!OrderWriter.isSilverPurity(p)) return p
        // dukaan ki chandi ke gehne aam taur par 92.5
        val l = OrderWriter.silverList(rates).map { it.first }
        return l.firstOrNull { it.contains("92.5") } ?: l.first()
    }

    class Built(val items: List<LinkedHashMap<String, Any?>>, val mkAdj: Double, val warns: List<String>)

    /** createOrderHere ka item wala hissa + setOrderFinalAmount */
    fun build(p: Pre, rates: Map<String, Any?>, goldCats: List<String>, silverCats: List<String>): Built {
        val warns = arrayListOf<String>()
        val out = arrayListOf<LinkedHashMap<String, Any?>>()
        for (it in p.items) {
            val nm = it.name.trim()
            val pur = appPurity(it.purity, rates)
            val silver = OrderWriter.isSilverPurity(pur)
            val cats = if (silver) silverCats else goldCats
            val cat = cats.firstOrNull { c -> c.equals(nm, true) } ?: cats.firstOrNull { c -> nm.lowercase().contains(c.lowercase()) } ?: nm.ifBlank { cats.first() }
            val rate = OrderWriter.ratePerGram(pur, rates)
            if (rate <= 0) { warns.add("\"$nm\": $pur ka aaj ka bhav nahi (Settings > Rates)"); continue }
            if (it.weight <= 0) { warns.add("\"${nm.ifBlank { "item" }}\" ka wajan nahi padha: Item jodo me gram daal kar khud jodo"); continue }
            val mk = if (p.total > 0) 0.0 else if (silver) 25.0 else 12.0
            out.add(OrderWriter.makeItem(OrderWriter.ItemIn(cat, nm + if (it.size.isNotBlank()) " (size ${it.size})" else "", pur, if (silver) "Silver" else "Gold", it.size,
                it.weight, 0.0, rate, "pct", mk, "customer", 0, "", 0.0, true)))
        }
        if (out.isEmpty() && warns.isEmpty()) warns.add("Parchi me item nahi padha, Item jodo se item jodo")
        var mkAdj = 0.0
        if (p.total > 0 && out.isNotEmpty()) {
            val totalBase = out.sumOf { anyNum(it["baseTotal"]) + QuickDay.pf(it["stoneAmt"]) }
            val g = OrderWriter.gstFrac(out, false) * 0.03
            mkAdj = Math.round((p.total) / (1 + g) - totalBase).toDouble()
            repeat(3) {
                val ab = totalBase + mkAdj
                val got = ab + (if (g > 0) Math.round(ab * g).toDouble() else 0.0)
                val dd = Math.round(p.total - got).toDouble()
                if (dd != 0.0) mkAdj += dd
            }
            if (mkAdj < 0) warns.add("Parchi ka total aaj ke bhav se kam hai, making ${Fmt.rs(mkAdj)} ho rahi hai: ek baar dekh lo")
        }
        return Built(out, mkAdj, warns)
    }

    /** photo-store.js makePhotoThumb (120px, jpeg 0.6) */
    private fun thumb(b64: String): String = try {
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val k = Math.min(1.0, 120.0 / Math.max(bmp.width, bmp.height))
        val sc = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.width * k).toInt()), Math.max(1, Math.round(bmp.height * k).toInt()), true)
        val o = ByteArrayOutputStream(); sc.compress(Bitmap.CompressFormat.JPEG, 60, o)
        "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) { "" }

    /** saveJob ke baad: parchi ki photo 'photos' khaane me (order_design_<id>), order me sirf jhalak */
    suspend fun savePhoto(orderId: String, b64: String) {
        if (b64.isBlank()) return
        val db = FirebaseFirestore.getInstance()
        val url = "data:image/jpeg;base64,$b64"
        val ref = db.collection("orders").document(orderId)
        try {
            val pid = "order_design_$orderId"
            db.collection("photos").document(pid).set(linkedMapOf("id" to pid, "kind" to "order_design", "refId" to orderId, "data" to url, "savedAt" to Instant.now().toString())).await()
            ref.set(mapOf("designPhoto" to "", "designPhotoRef" to true, "designThumb" to thumb(b64)), SetOptions.merge()).await()
        } catch (_: Exception) {
            try { ref.set(mapOf("designPhoto" to url, "designPhotoRef" to false, "designThumb" to ""), SetOptions.merge()).await() } catch (_: Exception) {}
        }
    }
}
