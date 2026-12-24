package com.bharti.pro.offline

import android.content.Context
import java.io.File
import java.io.InputStream

/** v149: backup ka password. Password khud kahin nahi likhte, sirf usse bani chaabi isi app ke andar (raat 2 baje ka backup bina poochhe ban sake). */
object BackupLock {
    private const val BAD = "Ye backup file kharab ya adhoori hai, kuch nahi badla"
    private lateinit var ctx: Context
    fun init(c: Context) { ctx = c.applicationContext }
    private val pr get() = ctx.getSharedPreferences("bj_backup_lock", Context.MODE_PRIVATE)
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun un(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    /** abhi restore ke liye dala gaya password (doosre phone / purane password ki file) */
    @Volatile private var once: BackupCrypt.Key? = null

    val on get() = pr.contains("key")
    private fun saved(): BackupCrypt.Key? { val k = pr.getString("key", null) ?: return null; return BackupCrypt.Key(pr.getInt("iter", 0), un(pr.getString("salt", "")!!), un(k)) }
    private fun save(k: BackupCrypt.Key) { if (!pr.edit().putString("key", hex(k.key)).putString("salt", hex(k.salt)).putInt("iter", k.iter).commit()) throw IllegalStateException("Password save nahi hua. Phone me jagah dekho.") }
    /** thoda samay leta hai: background thread se */
    fun set(pw: String) = save(BackupCrypt.derive(pw))

    /** password laga ho to bani hui file ko usi jagah lock karo, phir khol kar jaancho */
    fun seal(f: File, check: (InputStream) -> Boolean) {
        val k = saved() ?: return
        val t = File(f.path + ".ssb")
        try {
            f.inputStream().use { i -> t.outputStream().buffered().use { o -> BackupCrypt.encrypt(i, o, k) } }
            if (!plain { t.inputStream() }.use(check)) throw IllegalStateException("Password wali backup file poori nahi bani. Phone me jagah dekho.")
            if (!t.renameTo(f)) { t.copyTo(f, true) }
        } catch (e: Throwable) { f.delete(); throw e } finally { t.delete() }
    }

    private fun known(h: BackupCrypt.Head) = listOfNotNull(once, saved()).firstOrNull { it.iter == h.iter && it.salt.contentEquals(h.salt) }
    /** file khol kar seedha data: bina password wali jaisi ki taisi */
    fun plain(open: () -> InputStream): InputStream {
        val s = open(); val h = try { BackupCrypt.head(s) } catch (e: Throwable) { s.close(); throw e }
        if (h == null) { s.close(); return open() }
        val k = known(h) ?: run { s.close(); throw IllegalStateException("Is backup ka password chahiye") }
        return BackupCrypt.In(s.buffered(), h, k.key)
    }
    /** true = password poochho */
    fun asks(open: () -> InputStream): Boolean = open().use { s ->
        val h = BackupCrypt.head(s) ?: return false
        val k = known(h) ?: return true
        try { !BackupCrypt.opens(s, h, k.key) } catch (e: java.io.EOFException) { throw IllegalStateException(BAD) }
    }
    /** true = sahi password */
    fun unlock(open: () -> InputStream, pw: String): Boolean = open().use { s ->
        val h = BackupCrypt.head(s) ?: return true
        val k = BackupCrypt.derive(pw, h.salt, h.iter)
        val ok = try { BackupCrypt.opens(s, h, k.key) } catch (e: java.io.EOFException) { throw IllegalStateException(BAD) }
        if (ok) once = k
        ok
    }
    /** restore ho gaya: naye phone par wahi password aage bhi chale, taaki agla backup khula na rahe */
    fun adopt() { val k = once; once = null; if (k != null && !on) save(k) }
}
