package com.bharti.pro.offline

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * v149: password wali backup file (.ssb). Password -> PBKDF2 (SHA-256) -> AES-256-GCM, 1 MB ke tukde (badi file memory me poori nahi aati).
 * File: "SSBACK1\n" | iter(4) | salt(16) | nonce(8) | [aakhri?(1) | lambai(4) | tukda]...   Har tukde ki muhar me header, number aur "aakhri" bhi:
 * file kati, badli ya aage-peeche ki ho to nahi khulti. ROOP MAT BADALNA, warna client ki purani backup nahi khulegi (naya roop = naya MAGIC).
 */
object BackupCrypt {
    private val MAGIC = "SSBACK1\n".toByteArray()
    const val ITER = 210_000
    private const val CHUNK = 1 shl 20
    private const val HEAD = 8 + 4 + 16 + 8
    class Key(val iter: Int, val salt: ByteArray, val key: ByteArray)

    fun derive(pw: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }, iter: Int = ITER): Key {
        val spec = PBEKeySpec(pw.toCharArray(), salt, iter, 256)
        return try { Key(iter, salt, SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded) } finally { spec.clearPassword() }
    }
    private fun cipher(mode: Int, k: ByteArray, head: ByteArray, i: Int, last: Boolean) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(k, "AES"), GCMParameterSpec(128, ByteBuffer.allocate(12).put(head, HEAD - 8, 8).putInt(i).array()))
        updateAAD(head); updateAAD(byteArrayOf(if (last) 1 else 0))
    }

    private fun full(s: InputStream, b: ByteArray): Int { var n = 0; while (n < b.size) { val r = s.read(b, n, b.size - n); if (r < 0) break; n += r }; return n }

    fun encrypt(src: InputStream, out: OutputStream, k: Key) {
        val head = ByteBuffer.allocate(HEAD).put(MAGIC).putInt(k.iter).put(k.salt).put(ByteArray(8).also { SecureRandom().nextBytes(it) }).array()
        out.write(head)
        var cur = ByteArray(CHUNK); var next = ByteArray(CHUNK); var n = full(src, cur); var i = 0
        while (true) {
            val m = if (n < CHUNK) 0 else full(src, next)
            val last = m == 0
            val c = cipher(Cipher.ENCRYPT_MODE, k.key, head, i++, last).doFinal(cur, 0, n)
            out.write(ByteBuffer.allocate(5).put(if (last) 1 else 0).putInt(c.size).array()); out.write(c)
            if (last) break
            val t = cur; cur = next; next = t; n = m
        }
        out.flush()
    }

    class Head(val iter: Int, val salt: ByteArray, val raw: ByteArray)
    /** null = bina password wali (purani) file */
    fun head(s: InputStream): Head? {
        val b = ByteArray(HEAD); val n = full(s, b)
        if (n < 8 || !b.copyOf(8).contentEquals(MAGIC)) return null
        val it = if (n < HEAD) 0 else ByteBuffer.wrap(b, 8, 4).int
        if (it !in 1000..5_000_000) throw IllegalStateException("Ye backup file kharab ya adhoori hai, kuch nahi badla")
        return Head(it, b.copyOfRange(12, 28), b)
    }
    fun isLocked(f: File) = f.inputStream().use { val b = ByteArray(8); full(it, b) == 8 && b.contentEquals(MAGIC) }

    /** s = header ke baad se */
    class In(s: InputStream, private val h: Head, private val key: ByteArray) : InputStream() {
        private val d = DataInputStream(s); private var buf = ByteArray(0); private var p = 0; private var i = 0; private var done = false
        private fun fill(): Boolean {
            while (p >= buf.size) {
                if (done) return false
                val last = d.readByte().toInt(); val n = d.readInt()
                if (last !in 0..1 || n !in 16..CHUNK + 16) throw GeneralSecurityException("tukda")
                val c = ByteArray(n); d.readFully(c)
                buf = cipher(Cipher.DECRYPT_MODE, key, h.raw, i++, last == 1).doFinal(c); p = 0; done = last == 1
            }
            return true
        }
        override fun read(): Int = if (fill()) buf[p++].toInt() and 255 else -1
        override fun read(b: ByteArray, o: Int, l: Int): Int { if (l == 0) return 0; if (!fill()) return -1; val n = minOf(l, buf.size - p); System.arraycopy(buf, p, b, o, n); p += n; return n }
        override fun close() = d.close()
    }

    /** pehla tukda khula to password sahi. File hi kati ho to EOF aage jata hai */
    fun opens(s: InputStream, h: Head, key: ByteArray): Boolean = try { In(s, h, key).read(); true } catch (e: EOFException) { throw e } catch (e: GeneralSecurityException) { false }
}
