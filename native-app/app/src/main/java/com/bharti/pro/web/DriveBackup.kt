package com.bharti.pro.web

import android.accounts.Account
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.GoogleAuthException
import com.google.android.gms.auth.GoogleAuthUtil
import com.bharti.pro.data.Cloud
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Google Drive Auto Backup (sirf malik wali app).
 * - Ek baar Settings me "Google se jodo" -> Google login.
 * - Roz raat 2 baje alarm -> DriveBackupService chupke se poora data nikalta hai aur Drive ke "Bharti Backup" folder me daalta hai.
 * - Sirf drive.file permission: app ko sirf apni banayi hui file/folder dikhti hai, baaki Drive nahi.
 */
object DriveBackup {
    private const val PREFS = "drive_backup"
    const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val FOLDER_NAME = Cloud.BACKUP_FOLDER // v144: offline app ka folder alag, taaki live ke backup se na mile
    const val FILE_PREFIX = Cloud.BACKUP_PREFIX
    const val HOUR = 2 // raat ke 2 baje
    private const val KEEP = 30 // aakhri 30 backup rakho
    private const val ACTION = "com.bharti.jewellers.pro.DRIVE_BACKUP"

    class DriveException(msg: String) : Exception(msg)
    private class AuthExpired : Exception()

    // ---------- Settings ----------
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun email(ctx: Context): String = prefs(ctx).getString("email", "") ?: ""
    fun connected(ctx: Context): Boolean = email(ctx).isNotBlank()
    fun enabled(ctx: Context): Boolean = connected(ctx) && prefs(ctx).getBoolean("enabled", false)

    /** Raat ka alarm: live me Drive juda ho to; offline me hamesha (phone ke Downloads me copy, Drive juda ho to wahan bhi) */
    fun auto(ctx: Context): Boolean = Cloud.OFFLINE || enabled(ctx)

    fun recordLocal(ctx: Context, n: Int) { prefs(ctx).edit().putLong("localAt", System.currentTimeMillis()).putInt("localN", n).apply() }
    fun localAt(ctx: Context): Long = prefs(ctx).getLong("localAt", 0L)
    fun localN(ctx: Context): Int = prefs(ctx).getInt("localN", 0)
    fun attempted(ctx: Context) { prefs(ctx).edit().putLong("lastAttempt", System.currentTimeMillis()).apply() }

    fun setAccount(ctx: Context, email: String) {
        prefs(ctx).edit().putString("email", email).putBoolean("enabled", true).apply()
    }

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", on).apply()
        schedule(ctx)
    }

    fun disconnect(ctx: Context) {
        val la = localAt(ctx); val ln = localN(ctx)
        prefs(ctx).edit().clear().putLong("localAt", la).putInt("localN", ln).apply()
        schedule(ctx)
    }

    fun record(ctx: Context, ok: Boolean, msg: String) {
        val now = System.currentTimeMillis()
        val e = prefs(ctx).edit().putLong("lastAttempt", now).putString("msg", msg).putBoolean("lastOk", ok)
        if (ok) e.putLong("lastOkAt", now)
        e.apply()
    }

    fun statusJson(ctx: Context): String {
        val p = prefs(ctx)
        return JSONObject()
            .put("connected", connected(ctx))
            .put("enabled", enabled(ctx))
            .put("email", email(ctx))
            .put("lastOkAt", p.getLong("lastOkAt", 0L))
            .put("lastAttempt", p.getLong("lastAttempt", 0L))
            .put("lastOk", p.getBoolean("lastOk", false))
            .put("msg", p.getString("msg", "") ?: "")
            .put("running", DriveBackupService.running)
            .toString()
    }

    /** Auto backup chalu hai par pichhle ~25 ghante me nahi hua (phone band tha etc.) -> app khulte hi kar lo */
    fun isOverdue(ctx: Context): Boolean {
        if (!auto(ctx) || DriveBackupService.running) return false
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        val okAgo = if (!Cloud.OFFLINE) now - p.getLong("lastOkAt", 0L)
            else Math.max(now - localAt(ctx), if (enabled(ctx)) now - p.getLong("lastOkAt", 0L) else 0L)
        val tryAgo = now - p.getLong("lastAttempt", 0L)
        return okAgo > 25L * 3600_000L && tryAgo > 3L * 3600_000L
    }

    // ---------- Alarm ----------
    private fun pending(ctx: Context): PendingIntent {
        val i = Intent(ctx, DriveBackupReceiver::class.java).setAction(ACTION)
        return PendingIntent.getBroadcast(ctx, 7300, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(ctx)
        if (!auto(ctx)) { am.cancel(pi); return }
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 30_000) add(Calendar.DAY_OF_YEAR, 1)
        }
        try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, pi)
            else am.setWindow(AlarmManager.RTC_WAKEUP, c.timeInMillis, 15 * 60 * 1000L, pi)
        } catch (e: SecurityException) {
            am.setWindow(AlarmManager.RTC_WAKEUP, c.timeInMillis, 15 * 60 * 1000L, pi)
        }
    }

    fun start(ctx: Context, manual: Boolean): Boolean {
        return try {
            val i = Intent(ctx, DriveBackupService::class.java).putExtra("manual", manual)
            ContextCompat.startForegroundService(ctx, i)
            true
        } catch (e: Exception) {
            record(ctx, false, "Backup chalu nahi ho paya. App kholo, apne aap ho jayega.")
            false
        }
    }

    // ---------- Drive upload (background thread se bulao) ----------
    private fun token(ctx: Context): String {
        val acc = Account(email(ctx), "com.google")
        return try {
            GoogleAuthUtil.getToken(ctx, acc, "oauth2:$SCOPE")
        } catch (e: GoogleAuthException) {
            throw DriveException("Google permission dobara chahiye. Settings me 'Google se jodo' dabao.")
        }
    }

    private fun call(method: String, url: String, token: String, body: ByteArray? = null, contentType: String? = null): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 30_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType ?: "application/json")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            return finish(conn, token)
        } finally {
            conn.disconnect()
        }
    }

    private fun finish(conn: HttpURLConnection, @Suppress("UNUSED_PARAMETER") token: String): String {
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code == 401) throw AuthExpired()
        if (code == 403 && text.contains("accessNotConfigured")) throw DriveException("Drive API chalu nahi hai (Google Cloud Console me Enable karo)")
        if (code !in 200..299) throw DriveException("Drive ne mana kiya (code $code)")
        return text
    }

    private fun q(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun folderId(token: String): String {
        val query = "name='$FOLDER_NAME' and mimeType='application/vnd.google-apps.folder' and trashed=false"
        val list = JSONObject(call("GET", "https://www.googleapis.com/drive/v3/files?q=${q(query)}&fields=files(id)&pageSize=1", token))
        val arr = list.optJSONArray("files")
        if (arr != null && arr.length() > 0) return arr.getJSONObject(0).getString("id")
        val meta = JSONObject().put("name", FOLDER_NAME).put("mimeType", "application/vnd.google-apps.folder").toString()
        val made = JSONObject(call("POST", "https://www.googleapis.com/drive/v3/files?fields=id", token, meta.toByteArray(Charsets.UTF_8), "application/json; charset=UTF-8"))
        return made.getString("id")
    }

    private fun uploadFile(token: String, folder: String, name: String, file: File) {
        val boundary = "bharti" + System.currentTimeMillis()
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put(folder)).toString()
        val head = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n"
        val tail = "\r\n--$boundary--"
        val conn = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 30_000
            conn.readTimeout = 300_000
            conn.doOutput = true
            conn.setChunkedStreamingMode(256 * 1024)
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            conn.outputStream.use { os ->
                os.write(head.toByteArray(Charsets.UTF_8))
                FileInputStream(file).use { it.copyTo(os, 64 * 1024) }
                os.write(tail.toByteArray(Charsets.UTF_8))
            }
            finish(conn, token)
        } finally {
            conn.disconnect()
        }
    }

    /** Sirf aakhri KEEP backup rakho, purane hata do (sirf apne banaye hue naam wale) */
    private fun prune(token: String, folder: String) {
        try {
            val query = "'$folder' in parents and trashed=false and name contains '$FILE_PREFIX'"
            val list = JSONObject(call("GET", "https://www.googleapis.com/drive/v3/files?q=${q(query)}&orderBy=createdTime%20desc&fields=files(id)&pageSize=200", token))
            val arr = list.optJSONArray("files") ?: return
            for (i in KEEP until arr.length()) {
                try { call("DELETE", "https://www.googleapis.com/drive/v3/files/" + arr.getJSONObject(i).getString("id"), token) } catch (_: Exception) { }
            }
        } catch (_: Exception) { }
    }

    /** file ko Drive me daalo. Return: file ka size (bytes). Galti par DriveException. */
    fun upload(ctx: Context, file: File): Long {
        val name = FILE_PREFIX + SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date()) + Cloud.backupExt(file)
        var tok = token(ctx)
        try {
            val folder = folderId(tok)
            uploadFile(tok, folder, name, file)
            prune(tok, folder)
        } catch (e: AuthExpired) {
            // purana token chal nahi raha - naya lekar ek baar aur
            try { GoogleAuthUtil.clearToken(ctx, tok) } catch (_: Exception) { }
            tok = token(ctx)
            try {
                val folder = folderId(tok)
                uploadFile(tok, folder, name, file)
                prune(tok, folder)
            } catch (e2: AuthExpired) {
                throw DriveException("Google permission khatam. Settings me 'Google se jodo' dobara dabao.")
            }
        }
        return file.length()
    }
}

/** Raat 2 baje ka alarm + phone restart ke baad alarm dobara lagana */
class DriveBackupReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                DriveBackup.schedule(ctx)
            else -> {
                DriveBackup.schedule(ctx) // agli raat ke liye pehle hi lagao
                if (DriveBackup.auto(ctx)) DriveBackup.start(ctx, false)
            }
        }
    }
}
