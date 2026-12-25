package com.google.firebase.auth

import android.content.Context
import android.util.Base64
import com.bharti.pro.offline.SqlStore
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

open class FirebaseAuthException(msg: String) : FirebaseException(msg)
class FirebaseAuthUserCollisionException(msg: String) : FirebaseAuthException(msg)
class FirebaseAuthWeakPasswordException(msg: String) : FirebaseAuthException(msg)
class FirebaseUser(val email: String?)
class AuthResult(val user: FirebaseUser?)

/** Login isi phone me: password ki jagah uska PBKDF2 hash rakhte hain. main = app ka login; doosra (smCreator) sirf naya salesman banane ke liye */
class FirebaseAuth private constructor(private val main: Boolean) {
    fun interface AuthStateListener { fun onAuthStateChanged(auth: FirebaseAuth) }
    private val prefs get() = SqlStore.ctx.getSharedPreferences("bj_offline_login", Context.MODE_PRIVATE)
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<AuthStateListener>()
    @Volatile private var mem: String? = null

    val currentUser: FirebaseUser? get() = (if (main) prefs.getString("user", null) else mem)?.let { FirebaseUser(it) }
    private fun setUser(e: String?) {
        if (main) prefs.edit().putString("user", e).commit() else mem = e
        android.os.Handler(android.os.Looper.getMainLooper()).post { listeners.forEach { it.onAuthStateChanged(this) } }
    }
    fun addAuthStateListener(l: AuthStateListener) { listeners.add(l); l.onAuthStateChanged(this) }
    fun signOut() = setUser(null)

    fun signInWithEmailAndPassword(email: String, pass: String): Task<AuthResult> = Tasks.call(io) {
        val e = norm(email); val u = SqlStore.user(e) ?: throw FirebaseAuthException("invalid credential")
        if (!MessageDigest.isEqual(hash(pass, u.first).toByteArray(), u.second.toByteArray())) throw FirebaseAuthException("invalid credential")
        setUser(e); AuthResult(FirebaseUser(e))
    }
    fun createUserWithEmailAndPassword(email: String, pass: String): Task<AuthResult> = Tasks.call(io) {
        val e = norm(email)
        if (pass.length < 6) throw FirebaseAuthWeakPasswordException("Password kam se kam 6 akshar")
        if (SqlStore.user(e) != null) throw FirebaseAuthUserCollisionException("Ye login pehle se hai")
        val salt = newSalt()
        SqlStore.addUser(e, salt, hash(pass, salt))
        setUser(e); AuthResult(FirebaseUser(e))
    }

    /** Phone ka apna lock khulne ke baad (OfflineLogin): malik ka naya password */
    fun resetOwner(pass: String): Task<AuthResult> = Tasks.call(io) {
        if (pass.length < 6) throw FirebaseAuthWeakPasswordException("Password kam se kam 6 akshar")
        val e = SqlStore.owner() ?: throw FirebaseAuthException("Malik ka login nahi mila")
        val salt = newSalt(); SqlStore.setPass(e, salt, hash(pass, salt)); setUser(e); AuthResult(FirebaseUser(e))
    }

    /** Account (License.kt) se login hua: wahi email + password is phone ka malik login ban jata hai. Purana login ho to uska naam badal jata hai, data wahi. */
    fun adoptOwner(email: String, pass: String): Task<AuthResult> = Tasks.call(io) {
        val e = norm(email); val old = SqlStore.owner(); val salt = newSalt(); val h = hash(pass, salt)
        if (old == null) SqlStore.addUser(e, salt, h) else { if (old != e) SqlStore.renameUser(old, e); SqlStore.setPass(e, salt, h) }
        setUser(e); AuthResult(FirebaseUser(e))
    }

    /** Google se account (License.google): password nahi. Purana malik login ho to naam badlo, password wahi; na ho to anjaan password (baad me phone ke lock se naya bana sakte ho). */
    fun adoptOwnerKeep(email: String): Task<AuthResult> = Tasks.call(io) {
        val e = norm(email); val old = SqlStore.owner()
        if (old == null) { val salt = newSalt(); SqlStore.addUser(e, salt, hash(newSalt() + newSalt(), salt)) } else if (old != e) SqlStore.renameUser(old, e)
        setUser(e); AuthResult(FirebaseUser(e))
    }

    companion object {
        private fun newSalt() = Base64.encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) }, Base64.NO_WRAP)
        private val io = Executors.newSingleThreadExecutor()
        private val def by lazy { FirebaseAuth(true) }
        private val other = HashMap<String, FirebaseAuth>()
        fun getInstance(): FirebaseAuth = def
        fun getInstance(app: FirebaseApp): FirebaseAuth = if (app.name == "[DEFAULT]") def else other.getOrPut(app.name) { FirebaseAuth(false) }
        private fun norm(e: String) = e.trim().lowercase()
        private fun hash(p: String, salt: String): String =
            Base64.encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(p.toCharArray(), Base64.decode(salt, Base64.NO_WRAP), 120_000, 256)).encoded, Base64.NO_WRAP)
    }
}
