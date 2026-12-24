package com.bharti.pro.data

import android.content.Context
import androidx.compose.runtime.Composable
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/** LIVE app (Firebase). Offline app me isi naam ki file src/offline me hai. Baaki saara code dono ka ek hi (src/main). */
object Cloud {
    const val OFFLINE = false
    const val SITE = "https://bhartikharghar-pixel.github.io/bharti/"

    /** Web app (db.js) wala hi Firebase project, isliye data bilkul wahi. */
    fun init(ctx: Context) {
        if (FirebaseApp.getApps(ctx).isEmpty()) {
            val opts = FirebaseOptions.Builder()
                .setApiKey("AIzaSyBh0emDQ7xnRsOceWb6lqxJDAFV_AQ3G-k")
                .setApplicationId("1:586826669323:web:61ebedb4806a7683db560e")
                .setProjectId("thegoldflow-c0826")
                .setStorageBucket("thegoldflow-c0826.firebasestorage.app")
                .setGcmSenderId("586826669323")
                .build()
            FirebaseApp.initializeApp(ctx, opts)
        }
        try {
            FirebaseFirestore.getInstance().firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().setSizeBytes(200L * 1024 * 1024).build())
                .build()
        } catch (_: Exception) { /* pehle se set */ }
    }

    /** Stock photo ka kaam: live me website ke page se hota hai (StockPhotoScreen) */
    suspend fun invPhotoJob(cmd: String): String? = null

    /** Offline app ke apne backup ke kaam; live me website / BackupWriter wala purana tareeka */
    const val BACKUP_FOLDER = "Bharti Backup"
    const val BACKUP_PREFIX = "BhartiJewellers_Backup_"
    fun exportFile(f: java.io.File): Int? = null
    fun saveLocal(ctx: Context, f: java.io.File) {}
    fun restore(open: () -> java.io.InputStream, onStep: (Int) -> Unit): Pair<Int, Int>? = null
    fun backupExt(f: java.io.File) = ".json"
    fun backupAsks(open: () -> java.io.InputStream) = false
    fun backupUnlock(open: () -> java.io.InputStream, pw: String) = true
    @Composable fun LocalBackupCard() {}
    val locked get() = false
    @Composable fun Gate() {}
    @Composable fun PlanNotice() {}
    @Composable fun AccountCard() {}
    @Composable fun ShopInfo(first: Boolean, onClose: () -> Unit) {}

    @Composable fun Login() = com.bharti.pro.ui.screens.LoginScreen()
}
