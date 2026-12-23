package com.google.firebase.firestore

import com.bharti.pro.offline.LocalDb
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseException
import com.google.firebase.Timestamp
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

// Offline app ka Firestore: wahi naam aur wahi niyam, data LocalDb (phone) me. Saara kaam ek hi worker thread par, isliye kram kabhi nahi bigadta.

class FirebaseFirestoreException(msg: String, val code: Code) : FirebaseException(msg) {
    enum class Code { ABORTED, FAILED_PRECONDITION, UNAVAILABLE, DEADLINE_EXCEEDED, NOT_FOUND, INVALID_ARGUMENT, UNKNOWN }
}
enum class Source { DEFAULT, SERVER, CACHE }
enum class MetadataChanges { EXCLUDE, INCLUDE }
class SetOptions private constructor() { companion object { private val M = SetOptions(); fun merge() = M } }
class SnapshotMetadata { val isFromCache = false; fun hasPendingWrites() = false }
fun interface EventListener<T> { fun onEvent(value: T?, error: FirebaseFirestoreException?) }
fun interface ListenerRegistration { fun remove() }

abstract class FieldValue private constructor() {
    internal abstract fun apply(old: Any?): Any?
    private object Delete : FieldValue() { override fun apply(old: Any?): Any? = GONE }
    private class Union(val add: List<Any?>) : FieldValue() {
        override fun apply(old: Any?): Any? = ArrayList<Any?>((old as? List<*>) ?: emptyList<Any?>()).also { l -> add.map { LocalDb.clean(it) }.forEach { x -> if (l.none { same(it, x) }) l.add(x) } }
    }
    companion object {
        internal val GONE = Any()
        fun delete(): FieldValue = Delete
        fun arrayUnion(vararg v: Any?): FieldValue = Union(v.toList())
    }
}

internal fun same(a: Any?, b: Any?): Boolean = if (a is Number && b is Number) a.toDouble() == b.toDouble() else a == b
internal fun cmp(a: Any?, b: Any?): Int? = when {
    a is Number && b is Number -> a.toDouble().compareTo(b.toDouble())
    a is String && b is String -> a.compareTo(b)
    a is Boolean && b is Boolean -> a.compareTo(b)
    a is Timestamp && b is Timestamp -> compareValuesBy(a, b, { it.seconds }, { it.nanoseconds })
    else -> null
}

class DocumentSnapshot internal constructor(val reference: DocumentReference, private val raw: Map<String, Any?>?, private val live: Boolean = false) {
    val id: String get() = reference.id
    val metadata = SnapshotMetadata()
    fun exists() = raw != null
    /** Har baar alag copy; live list me ek hi (sirf dikhane ke liye) */
    val data: MutableMap<String, Any?>? get() = raw?.let { if (live) LinkedHashMap(it) else LocalDb.copyMap(it) }
    fun get(k: String): Any? {
        var c: Any? = raw
        for (p in k.split(".")) c = (c as? Map<*, *>)?.get(p)
        return LocalDb.copy(c)
    }
    fun getString(k: String): String? = get(k) as? String
    fun getBoolean(k: String): Boolean? = get(k) as? Boolean
    fun getDouble(k: String): Double? = (get(k) as? Number)?.toDouble()
    fun getLong(k: String): Long? = (get(k) as? Number)?.toLong()
}
class QuerySnapshot internal constructor(val documents: List<DocumentSnapshot>) : Iterable<DocumentSnapshot> {
    val metadata = SnapshotMetadata()
    val isEmpty: Boolean get() = documents.isEmpty()
    fun size() = documents.size
    override fun iterator() = documents.iterator()
}

open class Query internal constructor(internal val fs: FirebaseFirestore, internal val col: String, private val tests: List<(Map<String, Any?>) -> Boolean>, private val sort: String?) {
    private fun and(f: String, sortBy: String? = sort, t: (Any?) -> Boolean) = Query(fs, col, tests + { m: Map<String, Any?> -> m.containsKey(f) && t(m[f]) }, sortBy)
    fun whereEqualTo(f: String, v: Any?): Query { val x = LocalDb.clean(v); return and(f) { same(it, x) } }
    fun whereIn(f: String, l: List<Any?>): Query { val x = l.map { LocalDb.clean(it) }; return and(f) { a -> x.any { same(a, it) } } }
    fun whereGreaterThanOrEqualTo(f: String, v: Any): Query = and(f, f) { (cmp(it, LocalDb.clean(v)) ?: -1) >= 0 }
    fun whereLessThan(f: String, v: Any): Query = and(f, f) { (cmp(it, LocalDb.clean(v)) ?: 1) < 0 }

    internal fun run(live: Boolean): QuerySnapshot {
        val c = fs.collection(col)
        var l = fs.core.all(col).entries.filter { e -> tests.all { it(e.value) } }
        if (sort != null) l = l.sortedWith { a, b -> cmp(a.value[sort], b.value[sort]) ?: 0 }
        return QuerySnapshot(l.map { DocumentSnapshot(c.document(it.key), it.value, live) })
    }
    fun get(@Suppress("UNUSED_PARAMETER") s: Source = Source.DEFAULT): Task<QuerySnapshot> = fs.call { run(false) }
    fun addSnapshotListener(l: EventListener<QuerySnapshot>): ListenerRegistration = fs.listen(col, l) { run(true) }
    fun addSnapshotListener(@Suppress("UNUSED_PARAMETER") m: MetadataChanges, l: EventListener<QuerySnapshot>): ListenerRegistration = addSnapshotListener(l)
}
class CollectionReference internal constructor(fs: FirebaseFirestore, val id: String) : Query(fs, id, emptyList(), null) {
    val path: String get() = id
    fun document(id: String): DocumentReference { require(id.isNotEmpty() && !id.contains('/')) { "Record ka number khaali ya galat hai" }; return DocumentReference(fs, this.id, id) }
    fun document(): DocumentReference = document(newId())
    fun add(d: Map<String, Any?>): Task<DocumentReference> { val r = document(); return fs.write(listOf(LocalDb.Op(id, r.id, 'S', d))) { r } }
    private fun newId(): String { val s = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"; return (1..20).map { s[rnd.nextInt(s.length)] }.joinToString("") }
    private companion object { val rnd = java.security.SecureRandom() }
}
class DocumentReference internal constructor(internal val fs: FirebaseFirestore, internal val col: String, val id: String) {
    val path: String get() = "$col/$id"
    val parent: CollectionReference get() = fs.collection(col)
    internal fun op(k: Char, d: Map<String, Any?>?) = LocalDb.Op(col, id, k, d)
    internal fun now(live: Boolean = false) = DocumentSnapshot(this, fs.core.get(col, id), live)
    fun get(@Suppress("UNUSED_PARAMETER") s: Source = Source.DEFAULT): Task<DocumentSnapshot> = fs.call { now() }
    fun set(d: Map<String, Any?>): Task<Void?> = fs.write(listOf(op('S', d))) { null }
    fun set(d: Map<String, Any?>, @Suppress("UNUSED_PARAMETER") o: SetOptions): Task<Void?> = fs.write(listOf(op('M', d))) { null }
    fun update(d: Map<String, Any?>): Task<Void?> = fs.write(listOf(op('U', d))) { null }
    fun update(f: String, v: Any?, vararg more: Any?): Task<Void?> {
        val m = linkedMapOf(f to v); for (i in more.indices step 2) m[more[i] as String] = more[i + 1]
        return update(m)
    }
    fun delete(): Task<Void?> = fs.write(listOf(op('D', null))) { null }
    fun addSnapshotListener(l: EventListener<DocumentSnapshot>): ListenerRegistration = fs.listen(col, l) { now() }
    fun addSnapshotListener(@Suppress("UNUSED_PARAMETER") m: MetadataChanges, l: EventListener<DocumentSnapshot>): ListenerRegistration = addSnapshotListener(l)
    override fun equals(other: Any?) = other is DocumentReference && other.path == path
    override fun hashCode() = path.hashCode()
    override fun toString() = path
}

class WriteBatch internal constructor(private val fs: FirebaseFirestore) {
    private val ops = ArrayList<LocalDb.Op>()
    fun set(r: DocumentReference, d: Map<String, Any?>) = apply { ops.add(r.op('S', d)) }
    fun set(r: DocumentReference, d: Map<String, Any?>, @Suppress("UNUSED_PARAMETER") o: SetOptions) = apply { ops.add(r.op('M', d)) }
    fun update(r: DocumentReference, d: Map<String, Any?>) = apply { ops.add(r.op('U', d)) }
    fun update(r: DocumentReference, f: String, v: Any?) = update(r, mapOf(f to v))
    fun delete(r: DocumentReference) = apply { ops.add(r.op('D', null)) }
    fun commit(): Task<Void?> = fs.write(ops.toList()) { null }
}
class Transaction internal constructor() {
    internal val ops = ArrayList<LocalDb.Op>()
    fun get(r: DocumentReference): DocumentSnapshot { check(ops.isEmpty()) { "Transaction me pehle padho, phir likho" }; return r.now() }
    fun set(r: DocumentReference, d: Map<String, Any?>) = apply { ops.add(r.op('S', d)) }
    fun set(r: DocumentReference, d: Map<String, Any?>, @Suppress("UNUSED_PARAMETER") o: SetOptions) = apply { ops.add(r.op('M', d)) }
    fun update(r: DocumentReference, d: Map<String, Any?>) = apply { ops.add(r.op('U', d)) }
    fun update(r: DocumentReference, f: String, v: Any?) = update(r, mapOf(f to v))
    fun delete(r: DocumentReference) = apply { ops.add(r.op('D', null)) }
}

class FirebaseFirestore internal constructor(store: LocalDb.Store, private val main: Executor) {
    internal val core = LocalDb(store)
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "offline-khaata") }
    private class Sub(val col: String, val fire: () -> Unit) { @Volatile var on = true }
    private val subs = ArrayList<Sub>() // sirf worker thread

    fun collection(name: String): CollectionReference { require(name.isNotEmpty() && !name.contains('/')); return CollectionReference(this, name) }
    fun batch() = WriteBatch(this)

    internal fun <T> call(f: () -> T): Task<T> = Tasks.call(worker) {
        try { f() } catch (e: Exception) { throw e } catch (e: Error) { throw FirebaseFirestoreException(e.message ?: "Memory kam pad gayi", FirebaseFirestoreException.Code.UNKNOWN) }
    }
    private fun apply(ops: List<LocalDb.Op>) { val c = core.commit(ops); subs.filter { it.on && it.col in c }.forEach { it.fire() } }
    /** Bhejne wala Map baad me badle to farak na pade: abhi ki copy */
    private fun freeze(d: Map<String, Any?>): Map<String, Any?> = LinkedHashMap<String, Any?>().also { m -> d.forEach { (k, v) -> m[k] = fr(v) } }
    @Suppress("UNCHECKED_CAST") private fun fr(v: Any?): Any? = when (v) { is FieldValue -> v; is Map<*, *> -> freeze(v as Map<String, Any?>); else -> LocalDb.clean(v) }
    private fun safe(ops: List<LocalDb.Op>) = ops.map { o -> if (o.data == null) o else LocalDb.Op(o.col, o.id, o.kind, freeze(o.data)) }
    internal fun <T> write(ops: List<LocalDb.Op>, r: () -> T): Task<T> { if (com.bharti.pro.offline.License.blocked()) return Tasks.forException(com.bharti.pro.offline.PlanOver()); val s = safe(ops); return call { apply(s); r() } }

    /** Poore data par ek saath kaam (backup): beech me koi save nahi chalta */
    fun <T> exclusive(f: () -> T): Task<T> = call(f)
    fun <T> runTransaction(f: (Transaction) -> T): Task<T> = call { if (com.bharti.pro.offline.License.blocked()) throw com.bharti.pro.offline.PlanOver(); val t = Transaction(); val r = f(t); apply(safe(t.ops)); r }

    internal fun <T> listen(col: String, l: EventListener<T>, make: () -> T): ListenerRegistration {
        lateinit var s: Sub
        s = Sub(col) {
            try { val v = make(); main.execute { if (s.on) l.onEvent(v, null) } }
            catch (e: Exception) { val x = FirebaseFirestoreException(e.message ?: "Data nahi padha gaya", FirebaseFirestoreException.Code.UNKNOWN); main.execute { if (s.on) l.onEvent(null, x) } }
        }
        worker.execute { if (s.on) { subs.add(s); s.fire() } }
        return ListenerRegistration { s.on = false; worker.execute { subs.remove(s) } }
    }

    // Offline app me "phone ki copy mitao" = poora hisaab mitana, isliye ye kabhi nahi chalta
    fun terminate(): Task<Void?> = Tasks.forException(UnsupportedOperationException("Offline app me ye nahi hota"))
    fun clearPersistence(): Task<Void?> = terminate()
    /** Har save seedha disk par, kuch atakta nahi */
    fun waitForPendingWrites(): Task<Void?> = Tasks.forResult(null)

    companion object {
        private val def by lazy {
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            FirebaseFirestore(com.bharti.pro.offline.SqlStore) { r -> h.post(r) }
        }
        fun getInstance(): FirebaseFirestore = def
    }
}
