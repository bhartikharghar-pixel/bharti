package com.bharti.pro.data

import android.content.Context
import androidx.compose.runtime.Composable
import com.bharti.pro.offline.OfflineLogin
import com.bharti.pro.offline.SqlStore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant

/** OFFLINE app: Firebase nahi, data isi phone me (com.google.firebase.* ka phone wala roop src/offline me). */
object Cloud {
    const val OFFLINE = true
    /** bill-print.js, thermal-print.js wagairah app ke andar hi rakhe hain */
    const val SITE = "file:///android_asset/site/"

    fun init(ctx: Context) { SqlStore.init(ctx); com.bharti.pro.offline.BackupLock.init(ctx); com.bharti.pro.offline.License.init(ctx) }

    /** StockPhotoJs ke kaam (website ke updateItem / _bjInvPhotoOut jaisa): badi photo 'photos' me, record me chhoti jhalak. null = ho gaya */
    suspend fun invPhotoJob(cmd: String): String? = withContext(Dispatchers.IO) {
        try {
            val c = JSONObject(cmd); val id = c.getString("id"); val by = c.optString("by"); val now = Instant.now().toString()
            val db = Repo.db; val inv = db.collection("inventory").document(id); val ph = db.collection("photos")
            when (c.getString("do")) {
                "set" -> {
                    val cur = inv.get().await().data ?: return@withContext "Item nahi mila"
                    if (c.optBoolean("onlyIfEmpty") && PhotoStore.invHas(cur)) return@withContext "Is gehne me kisi ne abhi photo daal di. Badalni ho to malik se kaho."
                    val d = c.getString("data"); val pid = "inv_photo_$id"
                    val b = db.batch()
                    b.set(ph.document(pid), linkedMapOf("id" to pid, "kind" to "inv_photo", "refId" to id, "data" to d, "savedAt" to now))
                    b.set(inv, linkedMapOf("image" to "", "imageUrl" to "", "photoRef" to true, "photoThumb" to PhotoStore.thumb(d, 160, 60),
                        "photoEnhanced" to false, "photoBy" to by, "photoAt" to now), SetOptions.merge())
                    b.commit().await()
                }
                "del" -> inv.set(linkedMapOf("image" to "", "imageUrl" to "", "imageLink" to "", "photo" to "", "photoRef" to false, "photoThumb" to "", "photoSig" to "",
                    "photoEnhanced" to false, "photoBy" to by, "photoAt" to now), SetOptions.merge()).await()
                "model", "delmodel" -> {
                    val on = c.getString("do") == "model"; val pid = "inv_ai_$id"
                    val b = db.batch()
                    b.set(ph.document(pid), linkedMapOf("id" to pid, "kind" to "inv_ai", "refId" to id, "data" to c.optString("p0"), "data2" to c.optString("p1"), "savedAt" to now))
                    b.set(inv, linkedMapOf("aiPhoto" to on, "aiSig" to (if (on) java.lang.Long.toString(System.currentTimeMillis(), 36) else ""), "aiAt" to now), SetOptions.merge())
                    b.commit().await()
                }
            }
            null
        } catch (e: Exception) { e.message ?: "Save nahi hua" }
    }

    const val BACKUP_FOLDER = com.bharti.pro.offline.OfflineBackup.FOLDER
    const val BACKUP_PREFIX = com.bharti.pro.offline.OfflineBackup.PREFIX
    fun exportFile(f: java.io.File): Int? = com.bharti.pro.offline.OfflineBackup.export(f)
    fun saveLocal(ctx: Context, f: java.io.File) = com.bharti.pro.offline.OfflineBackup.saveToDownloads(ctx, f)
    fun restore(open: () -> java.io.InputStream, onStep: (Int) -> Unit): Pair<Int, Int>? = com.bharti.pro.offline.OfflineBackup.restore(open, onStep)
    fun backupExt(f: java.io.File) = com.bharti.pro.offline.OfflineBackup.ext(f)
    /** restore wali file par password hai aur is phone ko pata nahi */
    fun backupAsks(open: () -> java.io.InputStream) = com.bharti.pro.offline.BackupLock.asks(open)
    fun backupUnlock(open: () -> java.io.InputStream, pw: String) = com.bharti.pro.offline.BackupLock.unlock(open, pw)
    @Composable fun LocalBackupCard() = com.bharti.pro.offline.LocalBackupCard()
    /** account / plan (License.kt): true = sign up / login / jaanch wala page dikhao */
    val locked get() = com.bharti.pro.offline.License.gate() != com.bharti.pro.offline.License.Gate.OK
    @Composable fun Gate() = com.bharti.pro.offline.AccountGate()
    @Composable fun PlanNotice() = com.bharti.pro.offline.PlanNotice()
    @Composable fun AccountCard() = com.bharti.pro.offline.AccountCard()
    @Composable fun ShopInfo(first: Boolean, onClose: () -> Unit) = com.bharti.pro.offline.ShopInfo(first, onClose)

    @Composable fun Login() = OfflineLogin()
}
