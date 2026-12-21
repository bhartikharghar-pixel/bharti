package com.bharti.pro.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * v116: Pakka save (girvi, order, karigar, repair, vyapari, BC, grahak khaata, cashbook).
 *  - pakka { } ke andar bSet / bUpdate / bDelete sirf jama hote hain, aakhir me sab EK SAATH likhte hain: ya sab, ya kuch nahi.
 *  - Sheet band ho jaye to bhi kaam poora hota hai (NonCancellable), aur toast batata hai.
 *  - Net ho to transaction: is beech kisi aur phone ne wahi khaata / maal badla ho to taaza padh kar dobara hisaab.
 *  - Net na ho to ek WriteBatch phone me surakshit, net aate hi ek saath jata hai.
 *  - bGet() is kaam ki abhi tak ki likhi cheez bhi dikhata hai (jaise do baar agla purchase number).
 * pakka ke andar pakka = wahi ek save. Block dobara chal sakta hai: uske andar baahar ki cheez (UI list) mat badlo.
 */
class PakkaSave : AbstractCoroutineContextElement(PakkaSave) {
    companion object Key : CoroutineContext.Key<PakkaSave>

    private class Op(val ref: DocumentReference, val kind: Char, val data: Map<String, Any?>?)
    private val ops = ArrayList<Op>()
    private val seen = LinkedHashMap<String, Pair<DocumentReference, Map<String, Any?>?>>()

    private val scan = HashMap<String, Map<String, Any?>?>()
    private var localPending = false // kisi record ka pichhla (offline) badlav abhi server par nahi gaya

    fun add(ref: DocumentReference, kind: Char, data: Map<String, Any?>?) {
        val p = ref.path
        if (!seen.containsKey(p) && scan.containsKey(p)) seen[p] = ref to scan[p] // poori list se padha tha: us par likha to jaanch bhi ho
        ops.add(Op(ref, kind, data?.toMap()))
    }
    private fun note(d: DocumentSnapshot) { if (d.metadata.hasPendingWrites()) localPending = true }


    private fun play(start: Map<String, Any?>?, path: String): MutableMap<String, Any?>? {
        var cur: MutableMap<String, Any?>? = start?.toMutableMap()
        for (o in ops) if (o.ref.path == path) when (o.kind) {
            'D' -> cur = null
            else -> {
                val c = if (o.kind == 'S') HashMap() else (cur ?: HashMap())
                o.data!!.forEach { (k, v) -> if (v is FieldValue) { if (v == FieldValue.delete()) c.remove(k) } else c[k] = v }
                cur = c
            }
        }
        return cur
    }

    suspend fun read(ref: DocumentReference): BDoc {
        val p = ref.path
        if (!seen.containsKey(p)) seen[p] = ref to rawDoc(ref).also { note(it) }.data
        return BDoc(ref, play(seen.getValue(p).second, p))
    }

    suspend fun readAll(col: CollectionReference): List<BDoc> {
        val base = LinkedHashMap<String, Pair<DocumentReference, Map<String, Any?>?>>()
        rawQuery(col).forEach { note(it); base[it.reference.path] = it.reference to it.data; scan[it.reference.path] = it.data }
        for (o in ops) if (o.ref.parent.path == col.path && !base.containsKey(o.ref.path)) base[o.ref.path] = o.ref to null
        return base.map { (p, x) -> BDoc(x.first, play(x.second, p)) }.filter { it.exists() }
    }

    /** false = is beech kisi aur ne wahi record badla: taaza padh kar dobara karo */
    suspend fun commit(): Boolean {
        if (ops.isEmpty()) return true
        val db = Repo.db
        val list = ops.toList()
        if (list.size + seen.size <= 450 && !localPending && Repo.online()) {
            val chk = seen.values.toList()
            try {
                val r: Boolean? = withTimeoutOrNull(10_000) {
                    db.runTransaction { tr ->
                        val same = chk.all { (ref, old) -> tr.get(ref).data == old }
                        if (same) list.forEach { o ->
                            when (o.kind) {
                                'S' -> tr.set(o.ref, o.data!!)
                                'M' -> tr.set(o.ref, o.data!!, SetOptions.merge())
                                'U' -> tr.update(o.ref, o.data!!)
                                else -> tr.delete(o.ref)
                            }
                        }
                        same
                    }.await()
                }
                if (r != null) return r
            } catch (e: FirebaseFirestoreException) {
                when (e.code) {
                    FirebaseFirestoreException.Code.ABORTED, FirebaseFirestoreException.Code.FAILED_PRECONDITION -> return false
                    FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> {} // net gaya: neeche batch
                    else -> throw e
                }
            }
        }
        // Net nahi / atka hua: batch phone me ek saath likha jata hai (id wahi, isliye dobara likhne se do entry nahi banti)
        for (part in list.chunked(450)) {
            val b = db.batch()
            part.forEach { o ->
                when (o.kind) {
                    'S' -> b.set(o.ref, o.data!!)
                    'M' -> b.set(o.ref, o.data!!, SetOptions.merge())
                    'U' -> b.update(o.ref, o.data!!)
                    else -> b.delete(o.ref)
                }
            }
            val t = b.commit()
            withTimeoutOrNull(if (Repo.online()) 6_000 else 800) { t.await() }
        }
        return true
    }
}

/** v116: kaam se pehle server par dekho ki order / repair abhi usi haal me hai (do phone ya do baar dabane se do bill na bane) */
suspend fun orderStillIn(o: Doc, vararg ok: String) {
    val d = Repo.db.collection("orders").document(o.str("_docId").ifEmpty { o.str("id") }).bGet().data ?: throw IllegalStateException("Order nahi mila")
    if (d.str("status") !in ok || truthy(d["isDeleted"])) throw IllegalStateException("Ye order abhi badal chuka hai (haal: ${d.str("status").ifEmpty { "?" }}). Kuch save nahi hua, dobara khol kar dekhein.")
}

/** Ek record (Firestore ke DocumentSnapshot jaisa), is save ki pending entry ke saath */
class BDoc(val reference: DocumentReference, val data: MutableMap<String, Any?>?) {
    val id: String get() = reference.id
    fun exists() = data != null
    fun get(k: String): Any? = data?.get(k)
    fun getString(k: String): String? = data?.get(k) as? String
}
class BDocs(val documents: List<BDoc>)

private suspend fun rawDoc(ref: DocumentReference): DocumentSnapshot {
    if (!Repo.online()) try { return ref.get(Source.CACHE).await() } catch (_: FirebaseFirestoreException) {}
    return ref.get().await()
}
private suspend fun rawQuery(q: Query): List<DocumentSnapshot> =
    (if (Repo.online()) q.get() else q.get(Source.CACHE)).await().documents

suspend fun DocumentReference.bGet(): BDoc = coroutineContext[PakkaSave]?.read(this) ?: BDoc(this, rawDoc(this).data?.toMutableMap())
suspend fun CollectionReference.bGet(): BDocs = BDocs(coroutineContext[PakkaSave]?.readAll(this) ?: rawQuery(this).map { BDoc(it.reference, it.data?.toMutableMap()) })
suspend fun Query.bGet(): BDocs = BDocs(rawQuery(this).map { BDoc(it.reference, it.data?.toMutableMap()) })

suspend fun DocumentReference.bSet(data: Map<String, Any?>, opt: SetOptions? = null) = put(this, if (opt != null) 'M' else 'S', data)
suspend fun DocumentReference.bUpdate(data: Map<String, Any?>) = put(this, 'U', data)
suspend fun DocumentReference.bUpdate(field: String, value: Any?) = put(this, 'U', mapOf(field to value))
suspend fun DocumentReference.bDelete() = put(this, 'D', null)
private suspend fun put(ref: DocumentReference, kind: Char, data: Map<String, Any?>?) {
    val p = coroutineContext[PakkaSave]
    if (p != null) p.add(ref, kind, data) else pakka { put(ref, kind, data) }
}

suspend fun <T> pakka(block: suspend () -> T): T {
    if (coroutineContext[PakkaSave] != null) return block()
    val caller = coroutineContext[Job]
    return withContext(NonCancellable) {
        try {
            var out: Result<T>? = null
            for (i in 1..4) {
                val p = PakkaSave()
                val r = withContext(p) { block() }
                if (p.commit()) { out = Result.success(r); break }
            }
            val done = out ?: throw IllegalStateException("Abhi koi aur bhi yahi khaata badal raha hai. Kuch save nahi hua, ek pal ruk kar dobara Save dabao.")
            if (caller?.isActive == false) Repo.toast("✓ Entry save ho gayi (dobara mat karna)")
            done.getOrThrow()
        } catch (e: Exception) {
            if (caller?.isActive == false) Repo.toast("⚠️ Entry save NAHI hui: " + Repo.friendly(e))
            throw e
        }
    }
}
