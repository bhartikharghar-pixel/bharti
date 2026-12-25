package com.bharti.pro.data

import java.time.Instant

/**
 * v154: Naye order me HAR ITEM ki apni photo.
 *  - Badi photo 'photos' khaane me (id "order_item_<orderId>-<n>", kind order_item; photo-store.js jaisa), item me sirf
 *    `photoId` + chhoti jhalak `photoThumb`. Website ke purane `order_item_<orderId>` (o.itemImage) se naam nahi takrata.
 *  - Item ke saath hi photo chalti hai (hissa / split, badlo), kyunki id item me likhi hai.
 *  - Order ki apni design photo na ho to pehle item ki photo design bhi ban jaati hai, taaki order list, website,
 *    karigar parchi sab me pehle jaisa dikhe. Purane order (sirf design photo wale) waise hi.
 */
object OrderItemPhoto {
    const val KIND = "order_item"

    fun thumb(i: Map<String, Any?>) = i.str("photoThumb")
    fun has(i: Map<String, Any?>) = thumb(i).isNotEmpty() || i.str("photoId").isNotEmpty()

    /** Poori photo (na mile to jhalak) */
    suspend fun full(i: Map<String, Any?>): String {
        val id = i.str("photoId")
        if (id.isNotEmpty()) try {
            val d = Repo.db.collection("photos").document(id).bGet().get("data")?.toString().orEmpty()
            if (d.isNotEmpty()) return d
        } catch (_: Exception) {}
        return thumb(i)
    }

    /**
     * Save se pehle (pakka ke andar): photos[item id] = data:image... wali nayi photo 'photos' me, item me photoId + photoThumb.
     * Lautata hai pehli nayi photo (design ke liye), na ho to null.
     */
    suspend fun attach(orderId: String, items: List<LinkedHashMap<String, Any?>>, photos: Map<String, String>, due: String): String? {
        if (photos.isEmpty()) return null
        var first: String? = null
        val stamp = System.currentTimeMillis()
        items.forEachIndexed { k, i ->
            val d = PhotoPatti.stamp(photos[i.str("id")]?.takeIf { it.startsWith("data:image") } ?: return@forEachIndexed, PhotoPatti.lines(listOf(i), due)) // v161: neeche detail ki patti
            val th = PhotoStore.thumb(d, 160, 60)
            if (d.length > 950_000) { i["photoThumb"] = th; i.remove("photoId"); return@forEachIndexed } // Firestore ki 1 MB hadd: sirf jhalak
            val pid = "${KIND}_$orderId-$stamp$k"
            Repo.db.collection("photos").document(pid).bSet(linkedMapOf("id" to pid, "kind" to KIND, "refId" to "$orderId-$stamp$k", "orderId" to orderId,
                "data" to d, "savedAt" to Instant.now().toString()))
            i["photoId"] = pid; i["photoThumb"] = th
            if (first == null) first = d
        }
        return first
    }

    /** Order me design photo nahi hai to (website / list / parchi ke liye) */
    fun needsDesign(o: Map<String, Any?>) = o.str("designThumb").isEmpty() && o.str("designPhoto").isEmpty() && o["designPhotoRef"] != true

    /** Order badlo me nayi photo aayi aur order ki design photo nahi thi */
    suspend fun designFrom(orderId: String, data: String) {
        val b64 = data.substringAfter(",", "")
        if (b64.isNotEmpty()) OrderSlip.savePhoto(orderId, b64)
    }
}
