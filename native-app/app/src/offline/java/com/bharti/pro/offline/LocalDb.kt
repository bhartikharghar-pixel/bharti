package com.bharti.pro.offline

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.TreeMap

typealias M = Map<String, Any?>

/**
 * Phone ka khaata: Firestore ke niyam (set / merge / update / delete, arrayUnion, a.b wale naam) bina Firebase ke.
 * Ek hi thread se chalta hai (Firestore shim ka worker). Memory me rakhe record kabhi andar se nahi badalte: badlav = naya Map.
 */
class LocalDb(private val store: Store) {
    class Write(val col: String, val id: String, val json: String?) // json null = mitao
    interface Store {
        fun readAll(col: String): List<Pair<String, String>>
        fun read(col: String, id: String): String?
        /** Sab ek saath ya kuch nahi */
        fun write(list: List<Write>)
    }
    class Op(val col: String, val id: String, val kind: Char, val data: M?) // S set, M merge, U update, D delete

    private val cache = HashMap<String, TreeMap<String, M>>()
    /** Photo bahut bhaari: memory me nahi rakhte */
    private val heavy = setOf("photos", "catalog_photos")

    private fun load(col: String): TreeMap<String, M> =
        TreeMap<String, M>().also { t -> store.readAll(col).forEach { (id, j) -> t[id] = Js.map(j) } }
    fun all(col: String): TreeMap<String, M> = if (col in heavy) load(col) else cache.getOrPut(col) { load(col) }
    fun get(col: String, id: String): M? = if (col in heavy) store.read(col, id)?.let { Js.map(it) } else all(col)[id]

    /** Sab kaam ek saath. Lautata hai: jo khaate badle */
    fun commit(ops: List<Op>): Set<String> {
        if (ops.isEmpty()) return emptySet()
        val st = LinkedHashMap<Pair<String, String>, M?>()
        for (o in ops) {
            val k = o.col to o.id
            val cur = if (st.containsKey(k)) st[k] else get(o.col, o.id)
            st[k] = when (o.kind) {
                'D' -> null
                'S' -> merge(emptyMap(), o.data!!, deep = false)
                'M' -> merge(cur ?: emptyMap(), o.data!!, deep = true)
                else -> {
                    if (cur == null) throw FirebaseFirestoreException("Record nahi mila: ${o.col}/${o.id}", FirebaseFirestoreException.Code.NOT_FOUND)
                    var c: M = cur
                    o.data!!.forEach { (p, v) -> c = setPath(c, p.split("."), v) }
                    c
                }
            }
        }
        store.write(st.map { (k, v) -> Write(k.first, k.second, v?.let { Js.str(it) }) })
        st.forEach { (k, v) -> cache[k.first]?.let { t -> if (v == null) t.remove(k.second) else t[k.second] = v } }
        return st.keys.map { it.first }.toSet()
    }

    companion object {
        /** Firestore merge: andar ke Map bhi milte hain; khaali Map / list / baaki sab badal jaate hain */
        @Suppress("UNCHECKED_CAST")
        fun merge(old: M, add: M, deep: Boolean): M {
            val out = LinkedHashMap(old)
            for ((k, v) in add) when {
                v is FieldValue -> { val r = v.apply(out[k]); if (r === FieldValue.GONE) out.remove(k) else out[k] = r }
                v is Map<*, *> && v.isNotEmpty() -> out[k] = merge(if (deep) (out[k] as? M) ?: emptyMap() else emptyMap(), v as M, deep)
                else -> out[k] = clean(v)
            }
            return out
        }
        @Suppress("UNCHECKED_CAST")
        private fun setPath(old: M, p: List<String>, v: Any?): M {
            if (p.size == 1) {
                // update = us naam ki poori cheez badlo (merge nahi)
                return if (v is Map<*, *>) LinkedHashMap(old).also { it[p[0]] = merge(emptyMap(), v as M, false) } else merge(old, mapOf(p[0] to v), false)
            }
            return LinkedHashMap(old).also { it[p[0]] = setPath((old[p[0]] as? M) ?: emptyMap(), p.drop(1), v) }
        }
        /** Firestore jaisa: Int -> Long, Float -> Double; andar ki copy (bhejne wale ka List / Map baad me badle to farak na pade) */
        fun clean(v: Any?): Any? = when (v) {
            null, is String, is Boolean, is Long, is Double, is Timestamp -> v
            is Int -> v.toLong(); is Short -> v.toLong(); is Byte -> v.toLong(); is Float -> v.toDouble()
            is java.util.Date -> Timestamp(v)
            is Map<*, *> -> LinkedHashMap<String, Any?>().also { m -> v.forEach { (k, x) -> m[k.toString()] = clean(x) } }
            is Iterable<*> -> v.map { clean(it) }
            is Array<*> -> v.map { clean(it) }
            is CharSequence -> v.toString()
            is Enum<*> -> v.name
            is java.math.BigDecimal -> v.toDouble()
            is Number -> if (v.toDouble() % 1.0 == 0.0) v.toLong() else v.toDouble()
            else -> throw IllegalArgumentException("Ye cheez save nahi ho sakti: ${v.javaClass.name}")
        }
        /** Bahar dene ke liye alag copy */
        fun copy(v: Any?): Any? = when (v) {
            is Map<*, *> -> LinkedHashMap<String, Any?>(v.size * 2).also { m -> v.forEach { (k, x) -> m[k as String] = copy(x) } }
            is List<*> -> ArrayList<Any?>(v.size).also { l -> v.forEach { l.add(copy(it)) } }
            else -> v
        }
        @Suppress("UNCHECKED_CAST") fun copyMap(m: M): MutableMap<String, Any?> = copy(m) as MutableMap<String, Any?>
    }
}

/** Chhota JSON: number ka fark (5 aur 5.0) aur Timestamp bacha rehta hai, jo org.json me nahi bachta */
object Js {
    fun str(v: M): String = StringBuilder().also { put(it, v) }.toString()
    private fun put(b: StringBuilder, v: Any?) {
        when (v) {
            null -> b.append("null")
            is String -> q(b, v)
            is Double -> if (v.isNaN() || v.isInfinite()) { b.append("{\"__d\":\"").append(v.toString()).append("\"}") } else b.append(v.toString())
            is Boolean, is Long -> b.append(v.toString())
            is Timestamp -> b.append("{\"__ts\":").append(v.seconds).append(",\"__n\":").append(v.nanoseconds).append('}')
            is Map<*, *> -> { b.append('{'); var f = true; v.forEach { (k, x) -> if (!f) b.append(','); f = false; q(b, k as String); b.append(':'); put(b, x) }; b.append('}') }
            is List<*> -> { b.append('['); var f = true; v.forEach { if (!f) b.append(','); f = false; put(b, it) }; b.append(']') }
            else -> throw IllegalArgumentException("JSON: ${v.javaClass.name}")
        }
    }
    private fun q(b: StringBuilder, s: String) {
        b.append('"')
        for (c in s) when {
            c == '"' -> b.append("\\\""); c == '\\' -> b.append("\\\\"); c == '\n' -> b.append("\\n"); c == '\r' -> b.append("\\r"); c == '\t' -> b.append("\\t")
            c < ' ' || c in '\ud800'..'\udfff' -> b.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> b.append(c)
        }
        b.append('"')
    }

    @Suppress("UNCHECKED_CAST") fun map(s: String): M = P(s).let { p -> (p.value() as M).also { p.end() } }

    private class P(val s: String) {
        var i = 0
        fun bad(): Nothing = throw IllegalStateException("Record kharab hai (jagah $i)")
        fun ws() { while (i < s.length && s[i] <= ' ') i++ }
        fun end() { ws(); if (i != s.length) bad() }
        fun value(): Any? {
            ws(); if (i >= s.length) bad()
            return when (s[i]) {
                '{' -> obj(); '[' -> arr(); '"' -> text()
                't' -> word("true", true); 'f' -> word("false", false); 'n' -> word("null", null)
                else -> num()
            }
        }
        private fun word(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) bad(); i += w.length; return v }
        private fun num(): Any {
            val a = i; var d = false
            while (i < s.length) { val c = s[i]; if (c in '0'..'9' || c == '-' || c == '+') i++ else if (c == '.' || c == 'e' || c == 'E') { d = true; i++ } else break }
            if (a == i) bad()
            val t = s.substring(a, i)
            return if (d) t.toDouble() else t.toLongOrNull() ?: t.toDouble()
        }
        private fun text(): String {
            i++
            val e0 = s.indexOf('"', i); if (e0 < 0) bad()
            val b0 = s.indexOf('\\', i)
            if (b0 < 0 || b0 > e0) return s.substring(i, e0).also { i = e0 + 1 }
            val b = StringBuilder()
            while (true) {
                if (i >= s.length) bad()
                val c = s[i++]
                if (c == '"') return b.toString()
                if (c != '\\') { b.append(c); continue }
                when (val x = s[i++]) { 'n' -> b.append('\n'); 'r' -> b.append('\r'); 't' -> b.append('\t'); 'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }; else -> b.append(x) }
            }
        }
        private fun arr(): List<Any?> {
            i++; val l = ArrayList<Any?>(); ws()
            if (s[i] == ']') { i++; return l }
            while (true) { l.add(value()); ws(); when (s[i++]) { ',' -> {}; ']' -> return l; else -> bad() } }
        }
        private fun obj(): Any? {
            i++; val m = LinkedHashMap<String, Any?>(); ws()
            if (s[i] == '}') { i++; return m }
            while (true) {
                ws(); if (s[i] != '"') bad()
                val k = text(); ws(); if (s[i++] != ':') bad()
                m[k] = value(); ws()
                when (s[i++]) { ',' -> {}; '}' -> break; else -> bad() }
            }
            if (m.size == 2 && m["__ts"] is Long && m["__n"] is Long) return Timestamp(m["__ts"] as Long, (m["__n"] as Long).toInt())
            if (m.size == 1 && m["__d"] is String) return (m["__d"] as String).toDouble()
            return m
        }
    }
}
