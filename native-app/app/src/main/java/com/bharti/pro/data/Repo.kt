package com.bharti.pro.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** Ek khaata (collection) ka live haal */
data class Live(
    val docs: List<Doc> = emptyList(),
    val loading: Boolean = true,   // abhi tak kuch nahi aaya
    val fromCache: Boolean = true, // phone me rakha data (net se taaza nahi)
    val error: String? = null,
)

object Repo {
    private const val SALES_DOMAIN = "@bhartisales.in"

    lateinit var auth: FirebaseAuth; private set
    lateinit var db: FirebaseFirestore; private set

    private val _user = MutableStateFlow<String?>(null)
    /** Login kiya hua email, ya null */
    val user: StateFlow<String?> = _user.asStateFlow()

    val isSalesman: Boolean get() = (_user.value ?: "").lowercase().endsWith(SALES_DOMAIN)

    /** Web app (db.js) wala hi Firebase project, isliye data bilkul wahi. */
    private var ready = false
    private lateinit var app: Context

    /** v116: phone par net hai ya nahi (Pakka.kt: net na ho to seedha phone me save, intezaar nahi) */
    fun online(): Boolean = try {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (_: Exception) { true }
    fun toast(msg: String) { android.os.Handler(android.os.Looper.getMainLooper()).post { android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_LONG).show() } }
    fun init(ctx: Context) {
        if (ready) return
        ready = true
        app = ctx.applicationContext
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
        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()
        try {
            db.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().setSizeBytes(200L * 1024 * 1024).build())
                .build()
        } catch (_: Exception) { /* pehle se set */ }
        _user.value = auth.currentUser?.email
        auth.addAuthStateListener { a ->
            val e = a.currentUser?.email
            if (e != _user.value) { _user.value = e; if (e == null) stopAll() }
        }
    }

    suspend fun login(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        val e = auth.currentUser?.email ?: return
        if (e.lowercase().endsWith(SALES_DOMAIN)) {
            // Salesman: Settings > salesmen me chalu hai ya nahi (web app jaisa)
            val ok = try {
                val d = db.collection("settings").document("salesmen").get().await()
                @Suppress("UNCHECKED_CAST")
                val list = (d.get("value") as? List<Map<String, Any?>>) ?: emptyList()
                val me = list.firstOrNull { (it["email"] as? String)?.lowercase() == e.lowercase() }
                me != null && me["active"] != false
            } catch (_: Exception) { false }
            if (!ok) { auth.signOut(); throw IllegalStateException("Ye salesman login band hai. Malik se baat karein.") }
        }
        // Website wale pages bhi bina dobara password ke khulein
        com.bharti.pro.web.AutoLogin.save(app, email.trim(), password)
    }

    fun salesmanEmail(mobile: String): String = mobile.filter { it.isDigit() }.takeLast(10) + SALES_DOMAIN

    fun logout() { stopAll(); com.bharti.pro.web.AutoLogin.clear(app); auth.signOut() }

    // ---------------- Live khaate ----------------
    private val flows = HashMap<String, MutableStateFlow<Live>>()
    private val regs = HashMap<String, ListenerRegistration>()

    /** Collection ko ek baar suno; phir Firebase se sirf badlav aate hain (web app ka "phone-first" tareeka). */
    fun live(name: String): StateFlow<Live> {
        flows[name]?.let { f -> if (regs.containsKey(name)) return f }
        val f = flows.getOrPut(name) { MutableStateFlow(Live()) }
        regs[name] = db.collection(name).addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) {
                f.value = f.value.copy(loading = false, error = friendly(err))
                regs.remove(name)?.remove()
                return@addSnapshotListener
            }
            if (snap == null) return@addSnapshotListener
            val docs = snap.documents.map { d ->
                val m = HashMap<String, Any?>(d.data ?: emptyMap())
                if (m["id"] == null) m["id"] = d.id
                m["_docId"] = d.id
                m as Doc
            }
            f.value = Live(docs = docs, loading = false, fromCache = snap.metadata.isFromCache, error = null)
        }
        return f
    }

    /** settings/{key}.value */
    private val settingFlows = HashMap<String, MutableStateFlow<Any?>>()
    fun setting(key: String): StateFlow<Any?> {
        settingFlows[key]?.let { return it }
        val f = MutableStateFlow<Any?>(null)
        settingFlows[key] = f
        regs["settings/$key"] = db.collection("settings").document(key).addSnapshotListener { s, _ ->
            if (s != null && s.exists()) f.value = s.get("value")
        }
        return f
    }

    private fun stopAll() {
        regs.values.forEach { it.remove() }
        regs.clear(); flows.clear(); settingFlows.clear()
    }

    fun friendly(e: Exception): String {
        val m = e.message ?: e.toString()
        return when {
            m.contains("PERMISSION_DENIED", true) || m.contains("insufficient permissions", true) ->
                "Is khaate ko dekhne ki ijazat nahi hai"
            m.contains("UNAVAILABLE", true) || m.contains("network", true) -> "Internet nahi chal raha"
            else -> m
        }
    }

    fun loginError(e: Exception): String {
        val m = (e.message ?: "").lowercase()
        return when {
            e is IllegalStateException -> e.message ?: "Login nahi hua"
            m.contains("password") || m.contains("credential") || m.contains("no user") || m.contains("invalid") ->
                "Email ya password galat hai"
            m.contains("network") -> "Internet nahi chal raha. Net check karke dobara try karein."
            m.contains("blocked") || m.contains("too many") -> "Bahut baar galat try hua. Thodi der baad karein."
            m.contains("api key") || m.contains("app") && m.contains("not authorized") ->
                "Firebase ne is app ko rok diya (API key ki pabandi). Setup theek karna hoga."
            else -> e.message ?: "Login nahi hua"
        }
    }
}
