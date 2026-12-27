package com.bharti.pro.data

import kotlinx.coroutines.tasks.await

/**
 * v148 (abhi sirf offline app): category ka type, uski purity aur lock.
 *  - Asli niyam wahi purani setting `category_modes` (individual / bulk) — bill, purchase, tag sab usi se chalte hain.
 *  - Naya sirf baareek farak: `category_types` {naam: "tag" | "wtpc" | "wt"}, aur `category_purity` {"Gold|Ring": {list, def}}.
 *  - Ek naam sona aur chaandi dono me ho to type ek hi rehta hai (category_modes naam se chalti hai).
 *  - Purity ki list wahi `gold_rates` customPurities / customSilverPurities; use ho chuki purity delete nahi, `hidden` hoti hai
 *    (record rehta hai, isliye purane maal ka Fine nahi badalta).
 */
object CatSetup {
    const val TAG = "tag"; const val WTPC = "wtpc"; const val WT = "wt"
    val on get() = Cloud.OFFLINE

    class Ty(val key: String, val icon: String, val title: String, val eg: String)
    val TYPES = listOf(
        Ty(TAG, "🏷", "Har piece ka alag tag", "Jaise ring, chain, haar"),
        Ty(WTPC, "⚖️", "Wazan + piece", "Bina tag, jaise bichhiya, chhoti baali"),
        Ty(WT, "⚖️", "Sirf wazan", "Bina tag, jaise mani"),
    )
    fun ty(k: String) = TYPES.first { it.key == k }

    /** Inka type app khud tay karta hai (StockWriter.isBulk jaisa) */
    fun fixedBulk(cat: String): Boolean { val u = cat.uppercase(); return u == "MIX" || u.contains("LOOSE") || u.contains("BULK") || cat == "Fine" }
    fun free(cat: String) = cat == "Other" || cat == "MIX"

    fun typeOf(cat: String, modes: Map<*, *>?, types: Map<*, *>?): String = when {
        fixedBulk(cat) -> WTPC
        modes?.get(cat) == "bulk" -> if (types?.get(cat) == WT) WT else WTPC
        else -> TAG
    }

    private fun same(a: String, b: String) = a.trim().equals(b.trim(), true)
    fun itemsOf(cat: String, inv: List<Doc>) = inv.filter { same(it.str("category"), cat) }
    private fun loose(d: Doc) = d.str("barcode").uppercase().startsWith("LOOSE")

    /** Is category me abhi kaun se type chune ja sakte hain. Maal chadhte hi sirf wahi type; galat type wali purani category theek ho sake. */
    fun allowed(cat: String, cur: String, inv: List<Doc>): Set<String> {
        val m = itemsOf(cat, inv)
        return when {
            m.isEmpty() -> setOf(TAG, WTPC, WT)
            cur == TAG && m.all { loose(it) } -> setOf(TAG, WTPC, WT)
            cur != TAG && m.none { loose(it) } -> setOf(cur, TAG)
            else -> setOf(cur)
        }
    }

    // ───── Purity ─────
    /** key = stock me likhi jane wali purity ("22K", "Silver 92.5%", "83.3%") */
    class Pur(val name: String, val key: String, val label: String, val pct: String, val hidden: Boolean, val std: Boolean)

    @Suppress("UNCHECKED_CAST")
    private fun cps(rates: Map<*, *>?, metal: String) =
        ((rates?.get(listKey(metal)) as? List<*>) ?: emptyList<Any>()).mapNotNull { it as? Map<String, Any?> }
    fun listKey(metal: String) = if (metal == "Silver") "customSilverPurities" else "customPurities"
    fun shown(cp: Any?): Boolean = (cp as? Map<*, *>)?.get("hidden") != true

    val K20: Map<String, Any?> = linkedMapOf("name" to "20K", "pct" to 83.3, "std" to true)
    /** 20K sabke liye (offline). Dukaan ne apna 20K banaya ho to wahi rahega. */
    fun with20(v: MutableMap<String, Any?>) {
        if (!on) return
        val l = (v["customPurities"] as? List<*>) ?: emptyList<Any?>()
        if (l.none { (it as? Map<*, *>)?.get("name")?.toString()?.trim().equals("20K", true) }) v["customPurities"] = listOf(K20) + l
    }

    fun purities(metal: String, rates: Map<*, *>?): List<Pur> {
        val std = if (metal == "Silver") listOf(Pur("Silver", "Silver", "Chaandi 99.9", "99.9", false, true), Pur("Silver 92.5%", "Silver 92.5%", "Chaandi 92.5", "92.5", false, true))
        else listOf(Pur("24K", "24K", "24K", "100", false, true), Pur("22K", "22K", "22K", "91.66", false, true))
        val m = cps(rates, metal).mapNotNull { cp ->
            val n = cp["name"]?.toString()?.trim().orEmpty(); val p = cp["pct"]?.toString() ?: return@mapNotNull null
            Pur(n.ifEmpty { "$p%" }, "$p%", if (n == "20K" || n.isEmpty()) n.ifEmpty { "$p%" } else "$n ($p%)", p, cp["hidden"] == true, cp["std"] == true)
        }
        if (metal == "Silver") return (std + m).distinctBy { it.key }
        val k20 = m.firstOrNull { it.name.equals("20K", true) } ?: Pur("20K", "83.3%", "20K", "83.3", false, true)
        return (std + k20 + Pur("18K", "18K", "18K", "75", false, true) + m.filter { it !== k20 }).distinctBy { it.key }
    }

    fun purKey(metal: String, cat: String) = "$metal|$cat"
    /** Category ki purity aur pehle se chuni hui. Kuch set na ho to saari. */
    fun pursOf(metal: String, cat: String, rates: Map<*, *>?, conf: Map<*, *>?): Pair<List<Pur>, String> {
        val all = purities(metal, rates).filter { !it.hidden }
        val c = conf?.get(purKey(metal, cat)) as? Map<*, *>
        val want = (c?.get("list") as? List<*>)?.map { it.toString() }
        val l = (if (want.isNullOrEmpty()) all else all.filter { it.key in want }).ifEmpty { all }
        val first = if (metal == "Silver") "Silver 92.5%" else if (cat == "Fine") "24K" else "22K"
        val d = listOf(c?.get("def")?.toString().orEmpty(), first).firstOrNull { k -> l.any { it.key == k } } ?: l.first().key
        return l to d
    }

    fun allPurs(metal: String, cat: String, conf: Map<*, *>?) = ((conf?.get(purKey(metal, cat)) as? Map<*, *>)?.get("list") as? List<*>).isNullOrEmpty()

    // ───── Kahin use hui? (stock, bill, order, purchase, karigar, purana sona...) ─────
    private val BOOKS = listOf("inventory", "sales", "orders", "purchases", "old_gold", "jangads", "merchant_payments", "rate_cuts", "loans", "merchants")
    private fun walk(v: Any?, key: String, hit: (String, String) -> Boolean): Boolean = when (v) {
        is Map<*, *> -> v.entries.any { walk(it.value, it.key.toString(), hit) }
        is List<*> -> v.any { walk(it, key, hit) }
        is String, is Number -> hit(key, v.toString().trim())
        else -> false
    }
    /** record ke andar kahin bhi (item, karigar, purana sona) ye purity */
    fun hasPurity(doc: Map<String, Any?>, name: String, pct: String): Boolean {
        val n = name.trim().uppercase(); val p = pct.toDoubleOrNull()
        return walk(doc, "") { k, v ->
            if (!k.lowercase().contains("purity")) false
            else { val u = v.uppercase(); u == n || u == "SILVER $n" || (p != null && u.removeSuffix("%").trim().toDoubleOrNull() == p) }
        }
    }
    fun hasCategory(doc: Map<String, Any?>, cat: String): Boolean = walk(doc, "") { k, v -> k == "category" && same(v, cat) }

    private suspend fun anyDoc(cols: List<String>, t: (Map<String, Any?>) -> Boolean): Boolean {
        for (c in cols) if (Repo.db.collection(c).get().await().documents.any { d -> d.data?.let(t) == true }) return true
        return false
    }
    suspend fun purityUsed(name: String, pct: String) = anyDoc(BOOKS) { hasPurity(it, name, pct) }
    suspend fun categoryUsed(cat: String) = anyDoc(listOf("inventory", "sales", "orders", "purchases", "jangads")) { hasCategory(it, cat) }

    // ───── Likhna ─────
    private fun doc(k: String) = Repo.db.collection("settings").document(k)
    private suspend fun read(k: String): Any? = doc(k).bGet().get("value")
    private suspend fun write(k: String, v: Any) = doc(k).bSet(mapOf("key" to k, "value" to v), com.google.firebase.firestore.SetOptions.merge())
    /** poora naya map (merge me purani chaabi nahi mit-ti) */
    private suspend fun writeAll(k: String, v: Map<String, Any?>) = doc(k).bSet((doc(k).bGet().data ?: emptyMap<String, Any?>()) + mapOf("key" to k, "value" to v))
    private fun mp(v: Any?): LinkedHashMap<String, Any?> { val m = LinkedHashMap<String, Any?>(); (v as? Map<*, *>)?.forEach { (k, x) -> m[k.toString()] = x }; return m }
    private fun catKey(metal: String) = if (metal == "Silver") "silver_categories" else "gold_categories"
    fun catList(metal: String, v: Any?): MutableList<String> {
        val l = ((v as? List<*>)?.map { it.toString() } ?: if (metal == "Silver") PurchaseWriter.SILVER_CATS else PurchaseWriter.GOLD_CATS).toMutableList()
        if (metal != "Silver" && l.none { it.equals("fine", true) }) l.add("Fine")
        return l
    }
    private fun nice(n: String) = n.trim().replace(Regex("\\s+"), " ").let { it.substring(0, 1).uppercase() + it.substring(1).lowercase() }

    /** Nayi category (old = "") ya purani ka type / purity badlo. all = saari purity (aage banne wali bhi). Lautata hai category ka naam. */
    suspend fun save(metal: String, old: String, name: String, type: String, purs: List<String>, def: String, all: Boolean = false, code: String = ""): String = pakka {
        if (old.isEmpty() && name.isBlank()) throw IllegalStateException("Category ka naam likho")
        if (purs.isEmpty()) throw IllegalStateException("Kam se kam ek purity chuno")
        val cat = old.ifEmpty { nice(name) }
        val list = catList(metal, read(catKey(metal)))
        val other = if (metal == "Silver") "Gold" else "Silver"
        val modes = mp(read("category_modes")); val types = mp(read("category_types"))
        val cur = typeOf(cat, modes, types)
        if (old.isEmpty()) {
            val u = cat.uppercase()
            if (u == "MIX" || u == "OTHER" || u == "FINE" || u.contains("MIXED")) throw IllegalStateException("\"$cat\" naam app ka apna hai, doosra naam likho")
            if (u.contains("LOOSE") || u.contains("BULK")) throw IllegalStateException("Naam me Loose / Bulk mat likho, neeche type chuno")
            if (list.any { same(it, cat) }) throw IllegalStateException(if (CatHide.isHidden(metal, cat, read(CatHide.KEY))) "\"$cat\" pehle se hai par chhupi hui hai. Category ki list me neeche \"Wapas dikhao\" dabao." else "\"$cat\" category pehle se hai")
            val o = catList(other, read(catKey(other))).firstOrNull { same(it, cat) }
            if (o != null && typeOf(o, modes, types) != type)
                throw IllegalStateException("${if (other == "Silver") "Chaandi" else "Sona"} me \"$o\" pehle se \"${ty(typeOf(o, modes, types)).title}\" hai. Dono ka type ek hi rahega, ya naam alag rakho.")
        }
        // v174: nayi sone ki category ke tag ke akshar; same ho to mana. Bina tag wali ko chupchaap khaali akshar (baad me tag wali ban sakti hai)
        if (metal != "Silver" && (old.isEmpty() || code.isNotEmpty())) {
            val inv = Repo.db.collection("inventory").bGet().documents.map { it.data ?: emptyMap<String, Any?>() }
            val every = list + catList(other, read(catKey(other))); val codes = CatCode.read()
            val cc = if (old.isEmpty() && type != TAG) CatCode.suggest(cat, every, codes, inv) else code
            if (old.isNotEmpty() && itemsOf(cat, inv).isNotEmpty()) { if (cc != CatCode.of(cat, codes)) throw IllegalStateException("\"$cat\" me maal chadh chuka hai, isliye tag ke akshar nahi badlenge") }
            else if (cc.isNotEmpty() || type == TAG) {
                CatCode.why(cc, cat, every, codes, inv)?.let { throw IllegalStateException(it) }
                CatCode.put(cat, cc)
            }
        }
        if (!fixedBulk(cat)) {
            if (type != cur || old.isEmpty()) {
                val inv = Repo.db.collection("inventory").bGet().documents.map { it.data ?: emptyMap<String, Any?>() }
                if (type !in allowed(cat, cur, inv)) throw IllegalStateException("\"$cat\" me maal chadh chuka hai, isliye type nahi badlega")
            }
            modes["Fine"] = "bulk"; modes["MIX"] = "bulk"; modes[cat] = if (type == TAG) "individual" else "bulk"; types[cat] = type
            writeAll("category_modes", modes); writeAll("category_types", types)
        }
        if (old.isEmpty()) { list.add(cat); write(catKey(metal), list) }
        val conf = mp(read("category_purity"))
        conf[purKey(metal, cat)] = mapOf("list" to (if (all) emptyList() else purs), "def" to (def.takeIf { it in purs } ?: purs.first()))
        writeAll("category_purity", conf)
        cat
    }

    /** naam doosri dhaatu ki list me bhi hai */
    suspend fun inBoth(metal: String, cat: String): Boolean { val o = if (metal == "Silver") "Gold" else "Silver"; return catList(o, doc(catKey(o)).bGet().get("value")).any { same(it, cat) } }
    /** v175: hatane se pehle dekho — do baar likhi ho to seedha hatao */
    suspend fun look(metal: String, cat: String): CatHide.Look =
        if (catList(metal, doc(catKey(metal)).bGet().get("value")).count { same(it, cat) } > 1) CatHide.Look(CatHide.Kind.DELETE) else CatHide.look(metal, cat, inBoth(metal, cat))
    suspend fun delete(metal: String, cat: String) {
        if (fixedBulk(cat)) throw IllegalStateException("\"$cat\" app ki apni category hai")
        val list0 = catList(metal, doc(catKey(metal)).bGet().get("value"))
        // do baar likhi category me se ek hatane se maal par asar nahi
        if (list0.count { same(it, cat) } <= 1) CatHide.look(metal, cat, inBoth(metal, cat)).let { // v175
            if (it.kind == CatHide.Kind.LIVE) throw IllegalStateException(CatHide.liveMsg(cat, it.n))
            if (it.kind == CatHide.Kind.HIDE) throw IllegalStateException("\"$cat\" ka purana hisaab hai, isliye delete nahi hogi. List se chhupa sakte ho.")
        }
        pakka {
            val list = catList(metal, read(catKey(metal))); val i = list.indexOf(cat)
            val cc = CatCode.read()
            if (i >= 0) { list.removeAt(i); write(catKey(metal), list) }
            if (metal != "Silver" && list.none { it == cat } && CatCode.saved(cat, cc).isNotEmpty()) CatCode.put(cat, "") // v174: akshar khaali
            val conf = mp(read("category_purity")); if (conf.remove(purKey(metal, cat)) != null) writeAll("category_purity", conf)
            val other = if (metal == "Silver") "Gold" else "Silver"
            if (list.none { it == cat } && catList(other, read(catKey(other))).none { it == cat }) {
                val modes = mp(read("category_modes")); if (modes.remove(cat) != null) writeAll("category_modes", modes)
                val types = mp(read("category_types")); if (types.remove(cat) != null) writeAll("category_types", types)
            }
        }
    }

    private suspend fun editPurs(metal: String, f: (MutableList<Map<String, Any?>>) -> Unit) = pakka {
        val v = mp(read("gold_rates")); with20(v)
        val l = cps(v, metal).toMutableList(); f(l); v[listKey(metal)] = l
        write("gold_rates", v)
    }
    suspend fun addPurity(metal: String, name: String, pct: Double): String {
        val n = name.trim().uppercase()
        if (n.isEmpty() || pct <= 0) throw IllegalStateException("Purity ka naam aur % dono likho")
        if (pct > 100) throw IllegalStateException("% 100 se zyada nahi ho sakta")
        val key = OrderWriter.jsNum(pct).toString() + "%"
        val rates = doc("gold_rates").bGet().get("value") as? Map<*, *>
        purities(metal, rates).firstOrNull { it.name.equals(n, true) || it.key == key || it.pct.toDoubleOrNull() == pct }?.let {
            throw IllegalStateException(if (it.hidden) "Yeh purity pehle se hai par chhupi hai. Neeche se \"Dikhao\" karo." else "Yeh purity pehle se hai: ${it.label}")
        }
        editPurs(metal) { it.add(linkedMapOf("name" to n, "pct" to OrderWriter.jsNum(pct))) }
        return key
    }
    /** true = delete hui, false = use ho chuki thi isliye sirf chhupi */
    suspend fun removePurity(metal: String, p: Pur): Boolean {
        if (p.std) throw IllegalStateException("${p.label} sabke liye hai, yeh nahi hategi")
        val used = purityUsed(p.name, p.pct)
        editPurs(metal) { l ->
            val i = l.indexOfFirst { it["name"]?.toString()?.trim().orEmpty().ifEmpty { "${it["pct"]}%" } == p.name }
            if (i >= 0) { if (used) l[i] = l[i] + ("hidden" to true) else l.removeAt(i) }
        }
        return !used
    }
    suspend fun showPurity(metal: String, p: Pur) = editPurs(metal) { l ->
        val i = l.indexOfFirst { it["name"]?.toString()?.trim().orEmpty().ifEmpty { "${it["pct"]}%" } == p.name }
        if (i >= 0) l[i] = l[i] - "hidden"
    }

    /** Box / category ka naam badle to type aur purity bhi saath jaye (BoxNames.rename) */
    fun renamed(types: Any?, conf: Any?, metal: String, old: String, n: String): Pair<Map<String, Any?>?, Map<String, Any?>?> {
        val t = mp(types).takeIf { it.containsKey(old) }?.also { m -> m[n] = m.remove(old) }
        val c = mp(conf).takeIf { it.containsKey(purKey(metal, old)) }?.also { m -> m[purKey(metal, n)] = m.remove(purKey(metal, old)) }
        return t to c
    }
}
