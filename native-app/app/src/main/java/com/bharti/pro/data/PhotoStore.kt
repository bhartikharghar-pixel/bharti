package com.bharti.pro.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.time.Instant

/** photo-store.js / db.js jaisa: badi photo 'photos' khaane me, record me chhoti jhalak */
object PhotoStore {
    private val db get() = Repo.db

    /** makePhotoThumb(dataUrl, max, q) */
    fun thumb(dataUrl: String, max: Int = 120, q: Int = 60): String = try {
        val b = Base64.decode(dataUrl.substringAfter(","), Base64.DEFAULT)
        val bmp = BitmapFactory.decodeByteArray(b, 0, b.size)
        val k = Math.min(1.0, max.toDouble() / Math.max(bmp.width, bmp.height))
        val sc = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.width * k).toInt()), Math.max(1, Math.round(bmp.height * k).toInt()), true)
        val o = ByteArrayOutputStream(); sc.compress(Bitmap.CompressFormat.JPEG, q, o)
        "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) { "" }

    private suspend fun photoDoc(id: String): String = try { db.collection("photos").document(id).get().await().getString("data") ?: "" } catch (_: Exception) { "" }
    private suspend fun savePhotoDoc(kind: String, refId: String, data: String): Boolean = try {
        val id = kind + "_" + refId
        db.collection("photos").document(id).set(linkedMapOf("id" to id, "kind" to kind, "refId" to refId, "data" to data, "savedAt" to Instant.now().toString())).await(); true
    } catch (_: Exception) { false }

    // ---------- Girvi (loans.html getLoanImg / setLoanImg) ----------
    fun loanThumb(l: Doc) = l.str("photoThumb").ifEmpty { l.str("itemPhoto") }.ifEmpty { l.str("photo") }
    fun loanHas(l: Doc) = loanThumb(l).isNotEmpty() || l["photoRef"] == true
    suspend fun loanFull(l: Doc): String {
        l.str("itemPhoto").ifEmpty { l.str("photo") }.let { if (it.isNotEmpty()) return it }
        return if (l["photoRef"] == true) photoDoc("loan_" + l.str("id")) else ""
    }
    suspend fun setLoan(l: Doc, data: String) {
        val u = if (savePhotoDoc("loan", l.str("id"), data)) linkedMapOf<String, Any?>("itemPhoto" to "", "photo" to "", "photoRef" to true, "photoThumb" to thumb(data))
        else linkedMapOf("itemPhoto" to data, "photo" to data, "photoRef" to false, "photoThumb" to "")
        db.collection("loans").document(l.str("_docId").ifEmpty { l.str("id") }).set(u, SetOptions.merge()).await()
    }

    // ---------- Stock (db.js bjInvPhotoSrc / bjInvPhoto) ----------
    fun invThumb(i: Doc) = listOf("image", "imageUrl", "imageLink", "photo", "photoThumb").map { i.str(it) }.firstOrNull { it.isNotEmpty() } ?: ""
    fun invHas(i: Doc) = listOf("image", "imageUrl", "imageLink", "photo").any { i.str(it).isNotEmpty() } || i["photoRef"] == true
    suspend fun invFull(i: Doc): String {
        listOf("image", "imageUrl", "imageLink", "photo").map { i.str(it) }.firstOrNull { it.isNotEmpty() }?.let { return it }
        if (i["photoRef"] != true) return ""
        return photoDoc("inv_photo_" + i.str("id")).ifEmpty { i.str("photoThumb") }
    }

    // ---------- Grahak photo / KYC (customers.html c.photo, loans.html kycPhoto) ----------
    fun custPhoto(c: Doc) = c.str("photo").ifEmpty { c.str("customerPhoto") }
    fun custKyc(c: Doc) = c.str("kycPhoto").ifEmpty { c.str("idPhoto") }
    suspend fun setCust(c: Doc, field: String, data: String) {
        db.collection("customers").document(c.str("_docId").ifEmpty { c.str("id") }).set(mapOf(field to data), SetOptions.merge()).await()
    }

    // ---------- Repair (repairs.html getRepairImg / repairThumbSrc / setRepairImg) ----------
    fun repairThumb(o: Doc) = o.str("imageThumb").ifEmpty { o.str("image") }
    fun repairHas(o: Doc) = repairThumb(o).isNotEmpty() || o["imageRef"] == true
    suspend fun repairFull(o: Doc): String {
        if (o.str("image").isNotEmpty()) return o.str("image")
        return if (o["imageRef"] == true) photoDoc("repair_" + o.str("id")).ifEmpty { o.str("imageThumb") } else ""
    }
    suspend fun setRepair(o: Doc, data: String) {
        val u = if (savePhotoDoc("repair", o.str("id"), data)) linkedMapOf<String, Any?>("image" to "", "imageRef" to true, "imageThumb" to thumb(data))
        else linkedMapOf("image" to data, "imageRef" to false, "imageThumb" to "")
        db.collection("orders").document(o.str("_docId").ifEmpty { o.str("id") }).set(u, SetOptions.merge()).await()
    }

    // ---------- Purchase (purchases.html image) ----------
    suspend fun setPurchase(p: Doc, data: String) {
        db.collection("purchases").document(p.str("_docId").ifEmpty { p.str("id") }).set(mapOf("image" to data), SetOptions.merge()).await()
    }
}
