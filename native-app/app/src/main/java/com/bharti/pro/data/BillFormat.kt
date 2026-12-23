package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/** bill-print.js: settings/bill_print_format (loadBillFormat / saveBillFormat + DEFAULT_FMT + merge) hubahu */
object BillFormat {
    private val db get() = Repo.db
    const val KEY = "bill_print_format"

    val COLS = listOf("hsn" to "HSN Code", "huid" to "HUID", "purity" to "Purity", "pcs" to "Pcs", "gross" to "Gross Wt", "net" to "Net Wt", "rate" to "Rate", "value" to "Dhatu ki keemat", "making" to "Making")

    val DEFAULT_TC = listOf(
        "Jewellery once sold can be exchanged to full value only if returned by the customer in same condition in which it was sold, within seven (7) days from date of invoice/sale. No cash refund is admissible.",
        "Only the jewellery purchased from Bharti Jewellery is applicable for buyback/refund. 5% of current gold value will be deducted while granting the refund. (Stone and wax weight will be deducted).",
        "Hallmark jewellery will be eligible for weight to weight exchange, only making charges and GST will have to be paid. (Stone and wax weight will be deducted)",
        "Payment of amount greater than Rs 10,000 to customers will be done only through Cheque/RTGS/IMPS/NEFT",
        "We are not responsible for any loss due to mishandle of ornaments which may cause breakage, chipping of enamel and falling of stones.",
        "The original Sales bill has to be submitted at the time of above sales return / exchange.",
        "If the payment is made by Cheque/IMPS/RTGS/NEFT, delivery of items purchased will be made only after realization of the amount to company.",
        "The daily rates of sale, exchange and purchase (buyback) displayed in showroom will be applicable for all transactions.",
        "Only the diamond and platinum jewellery purchased from Bharti Jewellers is applicable for buyback/refund. 25% of the total invoice value and G.S.T. will be deducted while granting the refund.",
        "While exchanging diamond jewellery 10% of the total invoice value and G.S.T. will be deducted.",
        "While exchanging platinum jewellery 10% of the total invoice value and G.S.T. will be deducted.",
        "In case of any dispute, only the courts in Mumbai will have jurisdiction.",
        "We reserve the right to modify these terms and condition from to time."
    ).map { if (!Cloud.OFFLINE) it else it.replace("Bharti Jewellery", "our shop").replace("Bharti Jewellers", "our shop").replace("the courts in Mumbai", "the local courts of our city") }

    fun defaults(): Map<String, Any?> = linkedMapOf(
        "common" to linkedMapOf<String, Any?>("logoTop" to Shop.p.logoTop, "logoSub" to Shop.p.logoSub,
            "address" to Shop.p.address,
            "gstin" to Shop.p.gstin, "gstType" to Shop.p.gstType, "mobile" to Shop.p.mobile, "cityPin" to Shop.p.cityPin, "state" to Shop.p.state,
            "signLabel" to Shop.p.signLabel, "tcSideText" to Shop.p.tcSide, "reviewUrl" to Shop.p.reviewUrl,
            "showReviewQr" to true, "reviewInWa" to true, "tcList" to DEFAULT_TC),
        "gold" to linkedMapOf<String, Any?>("title" to "GOLD SALES BILL", "hsn" to "7113",
            "cols" to linkedMapOf<String, Any?>("hsn" to true, "huid" to true, "purity" to true, "pcs" to true, "gross" to true, "net" to true, "rate" to true, "value" to true, "making" to true),
            "purityMode" to "simple", "rateUnit" to "g", "wtDec" to 3L, "makingMode" to "both", "showBarcode" to true, "showUrd" to true, "tcPage" to true),
        "silver" to linkedMapOf<String, Any?>("title" to "SILVER SALES BILL", "hsn" to "7113",
            "cols" to linkedMapOf<String, Any?>("hsn" to true, "huid" to false, "purity" to true, "pcs" to true, "gross" to true, "net" to true, "rate" to true, "value" to true, "making" to true),
            "purityMode" to "simple", "rateUnit" to "g", "wtDec" to 3L, "makingMode" to "both", "showBarcode" to true, "showUrd" to true, "tcPage" to true),
    )

    @Suppress("UNCHECKED_CAST")
    fun merge(base: Map<String, Any?>, over: Map<String, Any?>?): LinkedHashMap<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        base.forEach { (k, v) -> out[k] = if (v is Map<*, *>) merge(v as Map<String, Any?>, null) else if (v is List<*>) ArrayList(v) else v }
        over?.forEach { (k, v) ->
            val cur = out[k]
            if (v is Map<*, *> && cur is Map<*, *>) out[k] = merge(cur as Map<String, Any?>, v as Map<String, Any?>)
            else if (v != null) out[k] = v
        }
        return out
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun load(): LinkedHashMap<String, Any?> {
        val saved = try { db.collection("settings").document(KEY).get().await().get("value") as? Map<String, Any?> } catch (_: Exception) { null }
        return merge(defaults(), saved)
    }

    suspend fun save(fmt: Map<String, Any?>) {
        val v = merge(defaults(), fmt)
        db.collection("settings").document(KEY).set(linkedMapOf("id" to KEY, "key" to KEY, "value" to v), SetOptions.merge()).await()
    }
}
