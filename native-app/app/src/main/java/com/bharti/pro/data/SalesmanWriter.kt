package com.bharti.pro.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.tasks.await
import java.time.Instant

/** settings.html smAdd / smPhotoSet hubahu: naya salesman login (alag FirebaseApp "smCreator" se, malik ka login nahi badalta) */
object SalesmanWriter {
    private val db get() = Repo.db

    class Exists : Exception("Is mobile ka login pehle se bana hua hai")

    @Suppress("UNCHECKED_CAST")
    private suspend fun list(): MutableList<MutableMap<String, Any?>> =
        ((db.collection("settings").document("salesmen").get().await().get("value") as? List<*>) ?: emptyList<Any>())
            .mapNotNull { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } }.toMutableList()

    private suspend fun saveList(l: List<Map<String, Any?>>) {
        db.collection("settings").document("salesmen").set(linkedMapOf("id" to "salesmen", "key" to "salesmen", "value" to l), com.google.firebase.firestore.SetOptions.merge()).await()
        db.collection("settings").document("salesmen_active").set(linkedMapOf("id" to "salesmen_active", "key" to "salesmen_active",
            "value" to l.filter { it["active"] != false }.map { it["email"] }), com.google.firebase.firestore.SetOptions.merge()).await()
    }

    /** reuseOk = pehle bana login dobara chalu karna (malik ne haan kaha). Exists phenkta hai agar login pehle se ho aur reuseOk false. */
    suspend fun add(ctx: Context, name: String, mobileIn: String, pass: String, reuseOk: Boolean) {
        val mobile = mobileIn.filter { it.isDigit() }
        if (name.isBlank()) throw IllegalStateException("Salesman ka naam likho")
        if (mobile.length != 10) throw IllegalStateException("Mobile 10 ank ka hona chahiye")
        if (pass.length < 6) throw IllegalStateException("Password kam se kam 6 akshar")
        val email = "$mobile@bhartisales.in"
        val l = list()
        val old = l.firstOrNull { it["email"] == email }
        if (old != null && old["active"] != false) throw IllegalStateException("Ye mobile pehle se salesman hai")
        val app2 = FirebaseApp.getApps(ctx).firstOrNull { it.name == "smCreator" } ?: FirebaseApp.initializeApp(ctx, FirebaseApp.getInstance().options, "smCreator")
        val a2 = FirebaseAuth.getInstance(app2)
        try {
            try { a2.createUserWithEmailAndPassword(email, pass).await() }
            catch (e: FirebaseAuthUserCollisionException) { if (!reuseOk) throw Exists() }
            catch (e: FirebaseAuthWeakPasswordException) { throw IllegalStateException("Salesman nahi bana: password kamzor hai (6+ akshar)") }
            if (old != null) { old["active"] = true; old["name"] = name.trim() }
            else l += linkedMapOf("name" to name.trim(), "mobile" to mobile, "email" to email, "active" to true, "createdAt" to Instant.now().toString())
            saveList(l)
        } finally { try { a2.signOut() } catch (_: Exception) {} }
    }

    suspend fun setPhoto(on: Boolean) {
        db.collection("settings").document("salesman_photo").set(linkedMapOf("id" to "salesman_photo", "key" to "salesman_photo", "value" to on), com.google.firebase.firestore.SetOptions.merge()).await()
    }
}
