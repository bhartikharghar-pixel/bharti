package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions

/** orders.html: Naye Order me stock ka bana item (selectStockItemForOrder / saveJob ka stock hissa / reserveStockForOrder) */
object OrderStock {
    private val db get() = Repo.db
    private fun n3(v: Any?) = anyNum(v)
    private fun r3(v: Double) = Math.round(v * 1000) / 1000.0

    fun invIsSilver(i: Doc) = i.str("barcode").uppercase().startsWith("SIL") || i.str("metal").lowercase() == "silver" || OrderWriter.isSilverPurity(i.str("purity"))
    fun invNet(i: Doc) = anyNum(i["netWt"]).takeIf { it != 0.0 } ?: anyNum(i["weight"])
    fun isLoose(i: Doc): Boolean {
        val b = i.str("barcode").uppercase(); val c = i.str("category").uppercase()
        return (anyNum(i["pieces"]).toInt().let { if (it == 0) 1 else it }) > 1 || b.startsWith("LOOSE") || c == "MIX" || c.contains("LOOSE") || c.contains("BULK")
    }

    /** searchStockForOrderIntake: status stock, wazan > 0, pehle se jude nahi */
    fun candidates(inv: List<Doc>, added: Collection<String>, term: String): List<Doc> {
        val t = term.trim().lowercase()
        return inv.filter { i -> i.str("status") == "stock" && i.str("id") !in added && invNet(i) > 0 }
            .filter { i -> t.isEmpty() || i.str("barcode").lowercase().contains(t) || i.str("category").lowercase().contains(t) || i.str("name").lowercase().contains(t) || invNet(i).let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.contains(t) }
    }

    /** addOrderItem (stock wala): makeItem + stockId / barcode / fromStock / final* */
    fun makeStockItem(inv: Doc, i: OrderWriter.ItemIn): LinkedHashMap<String, Any?> {
        val o = OrderWriter.makeItem(i)
        o["stockId"] = inv["id"] ?: inv.str("_docId"); o["barcode"] = inv.str("barcode"); o["fromStock"] = true
        o.remove("stoneOwner"); o.remove("custStonePcs"); o.remove("custStoneDesc"); o.remove("stoneAmt") // stock item ka stone dukaan ka hi
        o["finalGross"] = o["grossWt"]; o["finalStone"] = o["stoneWt"]; o["finalNet"] = o["netWt"]; o["finalMaking"] = o["makingTotal"]
        return o
    }

    /** saveJob: sab item stock ke ho to order seedha 'completed' (Order Box), final wazan, barcode list */
    fun prepare(job: MutableMap<String, Any?>, items: List<Map<String, Any?>>) {
        val all = items.isNotEmpty() && items.all { it["fromStock"] == true && it["stockId"] != null }
        val codes = items.mapNotNull { it["barcode"]?.toString()?.takeIf { b -> b.isNotBlank() } }.joinToString(", ")
        if (all) { job["finalGross"] = job["grossWt"]; job["finalNet"] = job["netWt"]; job["finalFineWt"] = job["fineWt"]; job["status"] = "completed" }
        if (codes.isNotEmpty()) job["barcode"] = codes
    }

    /** saveJob ke baad: har stock item reserveStockForOrder, phir order me naye stockId (loose ka hissa) */
    @Suppress("UNCHECKED_CAST")
    suspend fun afterSave(orderDocId: String, job: Map<String, Any?>, hasPhoto: Boolean) = pakka { afterSave0(orderDocId, job, hasPhoto) } // v116
    private suspend fun afterSave0(orderDocId: String, job: Map<String, Any?>, hasPhoto: Boolean) {
        val items = (job["orderItems"] as? List<*>)?.map { LinkedHashMap(it as Map<String, Any?>) } ?: return
        if (items.none { it["fromStock"] == true }) return
        val custName = try {
            val c = job["customerId"]
            db.collection("customers").document(c.toString()).bGet().data?.str("name")
                ?: db.collection("customers").whereEqualTo("id", c).bGet().documents.firstOrNull()?.data?.str("name") ?: ""
        } catch (_: Exception) { "" }
        // selectStockItemForOrder: order me photo na ho to stock item ki photo design ban jaati hai
        if (!hasPhoto) try {
            val first = items.first { it["fromStock"] == true }
            val inv = db.collection("inventory").document(first["stockId"].toString()).bGet().data
            val ph = if (inv != null) PhotoStore.invFull(inv) else ""
            if (ph.startsWith("data:image")) com.bharti.pro.ui.screens.OrderDesignStore.set(mapOf("_docId" to orderDocId, "id" to (job["id"] ?: orderDocId)), ph)
        } catch (_: Exception) {}
        var changed = false
        for (it in items) {
            if (it["fromStock"] != true || it["stockId"] == null) continue
            val newId = reserve(it, job["id"], job.str("invoiceNo"), custName, job["orderDate"])
            if (newId != null) { it["stockId"] = newId; changed = true }
        }
        if (changed) db.collection("orders").document(orderDocId).bSet(mapOf("orderItems" to items), SetOptions.merge())
    }

    /** reserveStockForOrder hubahu. Loose maal se hissa liya to naye hisse ki id lautata hai */
    private suspend fun reserve(item: Map<String, Any?>, orderId: Any?, inv: String, cust: String, date: Any?): String? {
        val sid = item["stockId"].toString()
        val ref = db.collection("inventory").document(sid)
        val inv0 = ref.bGet().data ?: db.collection("inventory").whereEqualTo("id", item["stockId"]).bGet().documents.firstOrNull()?.data ?: return null
        val invGross = n3(inv0["grossWt"]).takeIf { it != 0.0 } ?: n3(inv0["weight"])
        val invNet = n3(inv0["netWt"]).takeIf { it != 0.0 } ?: invGross
        val takeGross = n3(item["finalGross"] ?: item["grossWt"]); val takeStone = n3(item["finalStone"] ?: item["stoneWt"])
        val takeNet = n3(item["finalNet"] ?: item["netWt"]).takeIf { it != 0.0 } ?: Math.max(0.0, takeGross - takeStone)
        val res = linkedMapOf<String, Any?>("status" to "order_reserved", "reservedOrderId" to orderId, "reservedInvoiceNo" to inv, "reservedCustName" to cust, "reservedDate" to date)
        if (isLoose(inv0) && takeGross > 0 && takeGross < invGross - 0.005) {
            val pcs = anyNum(inv0["pieces"]).toInt().let { if (it == 0) 1 else it }
            val takePcs = if (pcs > 1) Math.min(pcs - 1, Math.max(1, Math.round(pcs * takeGross / invGross).toInt())) else 1
            val invFine = n3(inv0["fineWt"])
            val takeFine = if (invNet > 0) r3(invFine * takeNet / invNet) else 0.0
            val pid = "osplit_" + System.currentTimeMillis() + "_" + (0..999).random()
            val part = LinkedHashMap(inv0); part.putAll(res)
            part["id"] = pid; part["splitFromId"] = inv0["id"]?.toString() ?: sid
            part["pieces"] = takePcs.toLong(); part["grossWt"] = OrderWriter.jsNum(r3(takeGross)); part["weight"] = OrderWriter.jsNum(r3(takeGross))
            part["stoneWt"] = OrderWriter.jsNum(r3(takeStone)); part["netWt"] = OrderWriter.jsNum(r3(takeNet)); part["fineWt"] = OrderWriter.jsNum(takeFine)
            listOf("image", "imageUrl", "imageLink").forEach { k -> if (part[k]?.toString()?.startsWith("data:") == true) part.remove(k) }
            db.collection("inventory").document(pid).bSet(part)
            val g = r3(invGross - takeGross)
            ref.bSet(mapOf("pieces" to Math.max(1, pcs - takePcs).toLong(), "grossWt" to OrderWriter.jsNum(g), "weight" to OrderWriter.jsNum(g),
                "stoneWt" to OrderWriter.jsNum(r3(Math.max(0.0, n3(inv0["stoneWt"]) - takeStone))), "netWt" to OrderWriter.jsNum(r3(Math.max(0.0, invNet - takeNet))),
                "fineWt" to OrderWriter.jsNum(r3(Math.max(0.0, invFine - takeFine)))), SetOptions.merge())
            return pid
        }
        ref.bSet(res, SetOptions.merge())
        // db.js _bjCatAfterWrite: order ke liye rakha maal dukaan ke online catalog se hatao
        val cid = inv0["id"]?.toString() ?: sid
        try { db.collection("catalog").document(cid).bDelete(); db.collection("catalog_photos").document(cid).bDelete() } catch (_: Exception) {}
        return null
    }
}
