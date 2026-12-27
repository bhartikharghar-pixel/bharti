package com.bharti.pro.data

/**
 * v112: Ek parchi, kai line. Andar har line ki alag purchase (PurchaseWriter.save) banti hai, sab par ek hi parchiId.
 * PurchaseWriter save ke shuru me ParchiTag.take() padhta hai: parchiId/parchiNo likhta hai, sirf parchi par stock nahi chhoota,
 * aur GST poori parchi par gin kar line me baanta hua (gst) likhta hai.
 */
object ParchiTag {
    /** makingOnly (v124): "Bhav fix nahi" parchi ka making - Fixed line, bina wazan / bina stock, sirf vyapari ke paise khaate me */
    /** gst / bill / system (v170): poori parchi par gin kar is item ka hissa (PurchaseItems.plan) */
    class Tag(val id: String, val no: String, val noStock: Boolean, val gst: Double?, val makingOnly: Boolean = false, val bill: Double? = null, val system: Double? = null)
    @Volatile var next: Tag? = null
    fun take(): Tag? { val t = next; next = null; return t }
    fun newId(): String = "PCH" + System.currentTimeMillis()
}
