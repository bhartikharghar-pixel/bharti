package com.bharti.pro.offline

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bharti.pro.BuildConfig
import com.bharti.pro.data.Repo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/** Plan khatam: nayi entry ruki. CancellationException isliye ki jahan save ka catch na ho wahan app band na ho. */
class PlanOver : CancellationException("Plan khatam ho gaya hai. Nayi entry band hai.")
class LicError(val code: String, msg: String) : Exception(msg)

/**
 * Offline app ka account aur plan. Alag Firebase project (license.properties), sirf account ke liye: naam, dukaan, mobile, shehar, email, plan.
 * Dukaan ka hisaab kabhi yahan se bahar nahi jata. Niyam: offline-admin/firestore.rules (main branch). Malik ka page: offline-admin/.
 *  - Khud sign up: email link se pakka -> licenses/{uid} banta hai (free din), devices/{phone} se ek phone par ek hi baar free.
 *  - Har 7 din me net par jaanch (apne aap), net na ho to 3 din aur. 1 account = 1 phone.
 *  - Plan khatam / band: purana data aur backup chalu, nayi entry band (Firestore.kt ka write).
 */
object License {
    private const val DAY = 86_400_000L; private const val HOUR = 3_600_000L
    const val CHECK_DAYS = 7; const val GRACE_DAYS = 3; const val WARN_DAYS = 15
    private const val ID_DOMAIN = "bj-offline.app" // malik ki banayi ID "ramesh01" andar se ramesh01@bj-offline.app
    val ON = BuildConfig.LIC_KEY.isNotEmpty() && BuildConfig.LIC_PROJECT.isNotEmpty()
    val contact = BuildConfig.LIC_CONTACT.filter { it.isDigit() }
    val trialDays = BuildConfig.LIC_TRIAL

    data class S(val uid: String, val lid: String, val user: String, val name: String, val shop: String, val phone: String, val city: String, val plan: String,
        val expiry: Long, val active: Boolean, val token: String, val device: String, val lastCheck: Long, val offset: Long, val maxLocal: Long, val lastTry: Long, val why: String = "")
    /** sign up ho gaya, email ka link baaki. google = Google se aaya (email pehle se pakka, bas dukaan ki jaankari baaki) */
    data class P(val uid: String, val email: String, val token: String, val name: String, val shop: String, val phone: String, val city: String, val google: Boolean = false)

    var s by mutableStateOf<S?>(null); private set
    var pending by mutableStateOf<P?>(null); private set
    /** ruki hui entry (dialog ke liye) aur waqt badalne par page dobara dekhne ke liye */
    var hits by mutableIntStateOf(0); private set
    var tick by mutableIntStateOf(0); private set

    private lateinit var ctx: Context
    private val pr get() = ctx.getSharedPreferences("bj_license", Context.MODE_PRIVATE)
    private val lock = Mutex()

    fun init(c: Context) {
        ctx = c.applicationContext; if (!ON) return
        s = pr.getString("s", null)?.let { try { val j = JSONObject(it); S(j.optString("uid"), j.optString("lid"), j.optString("user"), j.optString("name"), j.optString("shop"), j.optString("phone"), j.optString("city"), j.optString("plan"),
            j.optLong("expiry"), j.optBoolean("active", true), j.optString("token"), j.optString("device"), j.optLong("lastCheck"), j.optLong("offset"), j.optLong("maxLocal"), j.optLong("lastTry"), j.optString("why")) } catch (_: Exception) { null } }
        pending = pr.getString("p", null)?.let { try { val j = JSONObject(it); P(j.optString("uid"), j.optString("email"), j.optString("token"), j.optString("name"), j.optString("shop"), j.optString("phone"), j.optString("city"), j.optBoolean("google")) } catch (_: Exception) { null } }
    }
    private fun put(x: S) {
        pr.edit().putString("s", JSONObject().put("uid", x.uid).put("lid", x.lid).put("user", x.user).put("name", x.name).put("shop", x.shop).put("phone", x.phone).put("city", x.city).put("plan", x.plan)
            .put("expiry", x.expiry).put("active", x.active).put("token", x.token).put("device", x.device).put("lastCheck", x.lastCheck).put("offset", x.offset).put("maxLocal", x.maxLocal).put("lastTry", x.lastTry).put("why", x.why).toString()).putString("lid", x.lid).commit()
        s = x
    }
    private fun putP(x: P?) {
        pr.edit().putString("p", x?.let { JSONObject().put("uid", it.uid).put("email", it.email).put("token", it.token).put("name", it.name).put("shop", it.shop).put("phone", it.phone).put("city", it.city).put("google", it.google).toString() }).commit()
        pending = x
    }
    fun dropPending() = putP(null)

    /** app hata kar dobara daalne par bhi wahi rehta hai (phone poora reset karne par badalta hai) */
    @SuppressLint("HardwareIds")
    private fun device(): String {
        val a = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "x"
        return MessageDigest.getInstance("SHA-256").digest("bharti-offline:$a".toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    }

    // ---------- darwaza ----------
    enum class Gate { OK, SIGNIN, MOVED, RELOGIN, CLOCK, NET }
    /** ghadi peeche karne se plan na badhe */
    private fun now(x: S) = maxOf(System.currentTimeMillis(), x.maxLocal) + x.offset
    fun gate(): Gate {
        tick
        if (!ON) return Gate.OK
        val x = s ?: return Gate.SIGNIN
        return when {
            x.why == "moved" || x.device != device() -> Gate.MOVED
            x.why == "relogin" -> Gate.RELOGIN
            System.currentTimeMillis() < x.maxLocal - 6 * HOUR -> Gate.CLOCK
            now(x) - x.lastCheck > (CHECK_DAYS + GRACE_DAYS) * DAY -> Gate.NET
            else -> Gate.OK
        }
    }
    fun over(): Boolean { tick; val x = s ?: return false; return ON && (!x.active || now(x) > x.expiry) }
    fun daysLeft(): Int { tick; val x = s ?: return 0; return Math.ceil((x.expiry - now(x)) / DAY.toDouble()).toInt().coerceAtLeast(0) }
    /** jaanch 7 din se purani: net na hone par kitne din bache (null = theek) */
    fun netDays(): Int? { tick; val x = s ?: return null; val d = now(x) - x.lastCheck; return if (d < CHECK_DAYS * DAY) null else Math.ceil(((CHECK_DAYS + GRACE_DAYS) * DAY - d) / DAY.toDouble()).toInt().coerceAtLeast(0) }
    /** Firestore.kt har save se pehle poochhta hai */
    fun blocked(): Boolean {
        if (!ON) return false
        val x = s ?: return false
        if (x.active && now(x) <= x.expiry) return false
        android.os.Handler(android.os.Looper.getMainLooper()).post { hits++ }
        return true
    }

    // ---------- Firebase (REST) ----------
    private class Res(val j: JSONObject, val at: Long)
    private fun http(method: String, url: String, body: String? = null, bearer: String? = null, form: Boolean = false): Res {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = 20_000; c.useCaches = false
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", if (form) "application/x-www-form-urlencoded" else "application/json; charset=utf-8"); c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val t = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            val j = try { if (t.trimStart().startsWith("[")) JSONArray(t).getJSONObject(0) else JSONObject(t) } catch (_: Exception) { JSONObject() }
            if (code >= 400) { val e = j.optJSONObject("error"); val m = e?.optString("message").orEmpty(); val st = e?.optString("status").orEmpty(); throw LicError("$code $st $m", say("$code $st $m")) }
            return Res(j, c.date.takeIf { it > 0 } ?: System.currentTimeMillis())
        } catch (e: java.io.IOException) { throw LicError("NET", "Internet nahi mila. Net chalu karke dobara karo.") } finally { c.disconnect() }
    }
    private fun say(c: String) = when {
        Regex("INVALID_LOGIN_CREDENTIALS|INVALID_PASSWORD|EMAIL_NOT_FOUND").containsMatchIn(c) -> "Email / ID ya password galat hai"
        "EMAIL_EXISTS" in c -> "Is email ka account pehle se hai. Login karo, ya password bhool gaye to wahin se naya banao."
        "INVALID_EMAIL" in c || "MISSING_EMAIL" in c -> "Email sahi nahi hai"
        "WEAK_PASSWORD" in c || "PASSWORD_DOES_NOT_MEET" in c -> "Password kam se kam 6 akshar ka rakho"
        "USER_DISABLED" in c -> "Ye account band hai. App wale se baat karo."
        "TOO_MANY_ATTEMPTS" in c -> "Bahut baar koshish hui. Thodi der baad karo."
        "OPERATION_NOT_ALLOWED" in c -> "Google se login abhi chalu nahi hai. App wale se baat karo, tab tak email aur password se karo."
        "INVALID_IDP_RESPONSE" in c -> "Google se login nahi hua. Dobara dabao."
        "PERMISSION_DENIED" in c || c.startsWith("403") -> "Account ki ijazat nahi mili. App wale se baat karo."
        else -> "Gadbad: $c"
    }
    private fun auth(fn: String, b: JSONObject) = http("POST", "${BuildConfig.LIC_AUTH}/v1/accounts:$fn?key=${BuildConfig.LIC_KEY}", b.toString())
    private fun refresh(token: String) = http("POST", "${BuildConfig.LIC_TOKEN}/v1/token?key=${BuildConfig.LIC_KEY}", "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(token, "UTF-8"), form = true)
    private val dbName = "projects/${BuildConfig.LIC_PROJECT}/databases/(default)/documents"
    private val fs = "${BuildConfig.LIC_FS}/v1/$dbName"
    private fun enc(v: Any): JSONObject = when (v) {
        is Boolean -> JSONObject().put("booleanValue", v)
        is Long -> JSONObject().put("integerValue", v.toString())
        is List<*> -> JSONObject().put("arrayValue", JSONObject())
        else -> JSONObject().put("stringValue", v.toString())
    }
    private fun fields(m: Map<String, Any>) = JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, enc(v)) } }
    private class Doc(val f: JSONObject) {
        fun s(k: String) = f.optJSONObject(k)?.optString("stringValue").orEmpty()
        fun n(k: String): Long = f.optJSONObject(k)?.let { it.optString("integerValue").toLongOrNull() ?: it.optDouble("doubleValue", 0.0).toLong() } ?: 0L
        fun b(k: String, d: Boolean) = f.optJSONObject(k)?.optBoolean("booleanValue", d) ?: d
    }
    /** null = hai hi nahi */
    private fun doc(path: String, tok: String): Doc? = try { Doc(http("GET", "$fs/$path", bearer = tok).j.optJSONObject("fields") ?: JSONObject()) } catch (e: LicError) { if (e.code.startsWith("404")) null else throw e }
    /** sirf apne khaane; lautata hai server ka samay */
    private fun patch(uid: String, tok: String, m: Map<String, Any>): Long =
        http("PATCH", "$fs/licenses/$uid?" + m.keys.joinToString("&") { "updateMask.fieldPaths=$it" } + "&currentDocument.exists=true", JSONObject().put("fields", fields(m)).toString(), tok).at

    private fun email(id: String) = id.trim().lowercase().let { if ('@' in it) it else "$it@$ID_DOMAIN" }
    private fun foreign(lid: String?) {
        val o = pr.getString("lid", null) ?: return
        if (o != lid && SqlStore.hasData()) throw LicError("OWNER", "Is phone me doosre account (${s?.user ?: "purane"}) ka data hai. Usi account se login karo. Naya account chahiye to pehle backup lo, phir phone ki Settings > Apps > app > Clear data karo.")
    }

    // ---------- sign up ----------
    var mailErr: String? = null; private set
    suspend fun signUp(name: String, shop: String, phone: String, city: String, mail: String, pass: String) = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
        foreign(null)
        val e = mail.trim().lowercase()
        val r = auth("signUp", JSONObject().put("email", e).put("password", pass).put("returnSecureToken", true)).j
        Repo.auth.adoptOwner(e, pass).await()
        mailErr = try { auth("sendOobCode", JSONObject().put("requestType", "VERIFY_EMAIL").put("idToken", r.getString("idToken"))); null } catch (x: LicError) { "Link nahi gaya: ${x.message} Neeche Link dobara bhejo dabao." }
        // sabse aakhir me: isse page badalta hai aur purane page ka kaam wahin ruk jata hai
        withContext(Dispatchers.Main) { putP(P(r.getString("localId"), e, r.getString("refreshToken"), name, shop, phone, city)) }
    }
    suspend fun resend() = withContext(Dispatchers.IO) {
        val p = pending ?: return@withContext
        auth("sendOobCode", JSONObject().put("requestType", "VERIFY_EMAIL").put("idToken", refresh(p.token).j.getString("id_token"))); Unit
    }
    suspend fun forgot(mail: String) = withContext(Dispatchers.IO) {
        if (email(mail).endsWith("@$ID_DOMAIN")) throw LicError("ID", "Ye ID app wale ne di hai. Naya password unse lo.")
        auth("sendOobCode", JSONObject().put("requestType", "PASSWORD_RESET").put("email", email(mail))); Unit
    }

    /** "Maine link daba diya": email pakka ho to account chalu. true = is phone par free plan pehle hi liya ja chuka tha */
    suspend fun confirm(name: String, shop: String, phone: String, city: String): Boolean = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
        val p = pending ?: throw LicError("P", "Pehle account banao")
        val t = refresh(p.token); val tok = t.j.getString("id_token")
        val u = auth("lookup", JSONObject().put("idToken", tok)).j.optJSONArray("users")?.optJSONObject(0)
        if (u?.optBoolean("emailVerified") != true) throw LicError("VERIFY", "Email abhi pakka nahi hua. ${p.email} par aaya link kholo, phir yahan dabao. Spam bhi dekho.")
        foreign(p.uid)
        val dev = device(); var used = false
        if (doc("licenses/${p.uid}", tok) == null) {
            used = doc("devices/$dev", tok) != null
            val at = t.at
            val m = linkedMapOf<String, Any>("lid" to p.uid, "user" to p.email, "email" to p.email, "name" to name.trim(), "shop" to shop.trim(), "phone" to phone, "city" to city.trim(), "plan" to "Trial",
                "expiry" to (if (used) at else at + trialDays * DAY), "active" to true, "deviceId" to dev, "createdAt" to at, "lastSeen" to at, "appVersion" to BuildConfig.VERSION_NAME, "source" to "signup", "trialUsed" to used, "payments" to emptyList<Any>())
            fun w(path: String, f: Map<String, Any>) = JSONObject().put("update", JSONObject().put("name", "$dbName/$path").put("fields", fields(f))).put("currentDocument", JSONObject().put("exists", false))
            val ws = JSONArray().put(w("licenses/${p.uid}", m)); if (!used) ws.put(w("devices/$dev", mapOf("uid" to p.uid, "at" to at)))
            http("POST", "$fs:commit", JSONObject().put("writes", ws).toString(), tok)
        }
        val d = doc("licenses/${p.uid}", tok) ?: throw LicError("404", "Account nahi bana. Dobara dabao.")
        val at = patch(p.uid, tok, mapOf("deviceId" to dev, "lastSeen" to t.at, "appVersion" to BuildConfig.VERSION_NAME))
        val x = state(p.uid, p.email, d, t.j.optString("refresh_token", p.token), at)
        withContext(Dispatchers.Main) { put(x); putP(null) }
        used
    }
    private fun state(uid: String, user: String, d: Doc, tok: String, at: Long): S { val n = System.currentTimeMillis()
        return S(uid, d.s("lid").ifEmpty { uid }, user, d.s("name"), d.s("shop").ifEmpty { d.s("name") }, d.s("phone"), d.s("city"), d.s("plan"), d.n("expiry"), d.b("active", true), tok, device(), at, at - n, n, n) }

    /** false = account doosre phone par chalu hai (poochho, phir move = true) */
    suspend fun login(id: String, pass: String, move: Boolean): Boolean = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
        val e = email(id)
        val r = auth("signInWithPassword", JSONObject().put("email", e).put("password", pass).put("returnSecureToken", true))
        val uid = r.j.getString("localId"); val tok = r.j.getString("idToken"); val dev = device()
        val d = doc("licenses/$uid", tok)
        if (d == null) {
            if (e.endsWith("@$ID_DOMAIN")) throw LicError("404", "Is ID ka plan nahi mila. App wale se baat karo.")
            foreign(null); val o = pending?.takeIf { it.email == e }
            Repo.auth.adoptOwner(e, pass).await(); mailErr = null
            withContext(Dispatchers.Main) { putP(P(uid, e, r.j.getString("refreshToken"), o?.name ?: "", o?.shop ?: "", o?.phone ?: "", o?.city ?: "")) }
            return@withContext true
        }
        foreign(d.s("lid").ifEmpty { uid })
        val on = d.s("deviceId"); if (on.isNotEmpty() && on != dev && !move) return@withContext false
        val at = patch(uid, tok, mapOf("deviceId" to dev, "lastSeen" to r.at, "appVersion" to BuildConfig.VERSION_NAME))
        val user = if (e.endsWith("@$ID_DOMAIN")) e.substringBefore('@') else e
        val x = state(uid, user, d, r.j.getString("refreshToken"), at)
        Repo.auth.adoptOwner(user, pass).await()
        withContext(Dispatchers.Main) { put(x); putP(null) }
        true
    }

    // ---------- Google se login (v157) ----------
    /** Google ka Web client ID: license.properties me ho to wahi, warna Firebase se (Google sign-in chalu hone par) */
    suspend fun googleClient(): String = withContext(Dispatchers.IO) {
        BuildConfig.LIC_GOOGLE.ifEmpty { pr.getString("gclient", null).orEmpty() }.ifEmpty {
            val u = auth("createAuthUri", JSONObject().put("providerId", "google.com").put("continueUri", "https://${BuildConfig.LIC_PROJECT}.firebaseapp.com/__/auth/handler")).j.optString("authUri")
            val id = Regex("client_id=([^&]+)").find(u)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }.orEmpty()
            if (id.isEmpty()) throw LicError("GOOGLE", "Google se login abhi chalu nahi hai. Email aur password se karo.")
            pr.edit().putString("gclient", id).apply(); id
        }
    }
    /**
     * Google ke token se account me. Account (licenses) pehle se ho to seedha andar (jaise login), na ho to dukaan ki jaankari wala page (pending, google = true),
     * phir confirm() se Trial. false = account doosre phone par chalu hai (poochho, phir move = true).
     */
    suspend fun google(idToken: String, move: Boolean): Boolean = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
        val rr = auth("signInWithIdp", JSONObject().put("postBody", "id_token=" + URLEncoder.encode(idToken, "UTF-8") + "&providerId=google.com")
            .put("requestUri", "http://localhost").put("returnSecureToken", true).put("returnIdpCredential", true)); val j = rr.j
        if (j.optBoolean("needConfirmation")) throw LicError("LINK", "${j.optString("email")} ka account pehle se password se bana hai. Login me email aur password se andar jao.")
        val e = j.optString("email").trim(); val uid = j.optString("localId"); val tok = j.optString("idToken"); val rt = j.optString("refreshToken")
        if (e.isEmpty() || uid.isEmpty() || tok.isEmpty()) throw LicError("GOOGLE", "Google se email nahi mila. Dobara dabao.")
        val d = doc("licenses/$uid", tok)
        if (d == null) {
            foreign(null); val o = pending?.takeIf { it.email.equals(e, true) }
            Repo.auth.adoptOwnerKeep(e).await(); mailErr = null
            withContext(Dispatchers.Main) { putP(P(uid, e, rt, o?.name?.ifBlank { null } ?: j.optString("displayName").take(60), o?.shop ?: "", o?.phone ?: "", o?.city ?: "", google = true)) }
            return@withContext true
        }
        foreign(d.s("lid").ifEmpty { uid })
        val dev = device(); val on = d.s("deviceId"); if (on.isNotEmpty() && on != dev && !move) return@withContext false
        val at = patch(uid, tok, mapOf("deviceId" to dev, "lastSeen" to rr.at, "appVersion" to BuildConfig.VERSION_NAME))
        val x = state(uid, e, d, rt, at)
        Repo.auth.adoptOwnerKeep(x.user).await()
        withContext(Dispatchers.Main) { put(x); putP(null) }
        true
    }

    // ---------- chupke se jaanch ----------
    /** app saamne aane par: 6 ghante me ek baar */
    suspend fun touch() {
        val x = s ?: return; if (!ON) return
        val n = System.currentTimeMillis(); if (n > x.maxLocal) put(x.copy(maxLocal = n)); tick++
        if (n - x.lastTry !in 0 until 6 * HOUR || over() || netDays() != null) try { check() } catch (_: LicError) {}
    }
    suspend fun check() = withContext(Dispatchers.IO) { lock.withLock {
        val x = s ?: return@withLock
        if (x.why.isNotEmpty()) return@withLock
        suspend fun set(y: S) = withContext(Dispatchers.Main) { put(y); tick++ }
        val t = try { refresh(x.token) } catch (e: LicError) {
            if ("USER_DISABLED" in e.code) { set(x.copy(active = false)); return@withLock }
            if (Regex("TOKEN_EXPIRED|INVALID_REFRESH_TOKEN|USER_NOT_FOUND").containsMatchIn(e.code)) { set(x.copy(why = "relogin")); return@withLock }
            throw e
        }
        val tok = t.j.getString("id_token"); val d = doc("licenses/${x.uid}", tok)
        if (d == null) { set(x.copy(active = false)); return@withLock }
        if (d.s("deviceId").let { it.isNotEmpty() && it != device() }) { set(x.copy(why = "moved")); return@withLock }
        val at = patch(x.uid, tok, mapOf("deviceId" to device(), "lastSeen" to t.at, "appVersion" to BuildConfig.VERSION_NAME))
        set(state(x.uid, x.user, d, t.j.optString("refresh_token", x.token), at))
    } }
}
