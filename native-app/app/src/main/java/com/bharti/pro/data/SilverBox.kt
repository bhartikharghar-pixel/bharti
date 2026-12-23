package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDateTime

/**
 * v102: Chaandi ka maal product ke hisaab se. Box = category (jagah), product = loose item par "product".
 * Mix box = ek hi category me har product ka alag loose item.
 * Settings: silver_products (product ki list), box_tare (box ka plastic wazan, category -> g).
 */
object SilverBox {
    private val db get() = Repo.db
    private fun t3(v: Double) = jsFixed(v, 3)
    private fun j(v: Double): Any = OrderWriter.jsNum(v)

    /** Box me pada chaandi ka loose maal */
    fun isBoxItem(i: Doc): Boolean = i.str("status") == "stock" && Calc.isSilver(i) && i.str("barcode").uppercase().startsWith("LOOSE")

    fun barcode(cat: String, product: String, purity: String) =
        "LOOSE-" + LooseKey.clean(cat) + "-" + LooseKey.clean(product) + "-" + LooseKey.clean(purity)

    /** Item ke naam se product ka andaza ("Gents chain" -> "Chain") */
    fun guess(i: Doc, products: List<String>): String? {
        i.str("product").takeIf { it.isNotBlank() }?.let { return it }
        val n = (i.str("name") + " " + i.str("subFolder")).lowercase()
        return products.sortedByDescending { it.length }.firstOrNull { p -> p.isNotBlank() && n.contains(p.lowercase()) }
    }

    /** Purane item ke naam se product ke sujhav (list khaali ho to) */
    fun suggestNames(items: List<Doc>): List<String> {
        val skip = setOf("loose", "bulk", "silver", "92.5%", "(silver", "92.5%)", "mix", "/")
        return items.map { i ->
            i.str("name").split(" ").filter { w -> w.isNotBlank() && w.lowercase() !in skip && !w.contains("(") && !w.contains(")") && !w.contains("%") }
                .joinToString(" ").trim()
        }.filter { it.length >= 3 }.map { it.replaceFirstChar { c -> c.uppercase() } }.distinct().sorted()
    }

    fun tare(tares: Map<*, *>?, cat: String): Double = anyNum(tares?.get(cat))

    // ---------- dekhna ----------
    data class ProdRow(val product: String, val net: Double, val withBox: Double, val boxes: List<Pair<String, Double>>, val mixBoxes: Int)
    data class BoxRow(val cat: String, val net: Double, val tare: Double, val items: List<Doc>)

    fun boxes(inv: List<Doc>, tares: Map<*, *>?): List<BoxRow> =
        inv.filter { isBoxItem(it) && Calc.itemWt(it) > 0.0005 }.groupBy { it.str("category").ifBlank { "Other" } } // v110: 0 g wala item nahi
            .map { (c, l) -> BoxRow(c, l.sumOf { Calc.itemWt(it) }, tare(tares, c), l) }
            .sortedWith(compareBy({ boxNo(it.cat) }, { it.cat }))

    fun products(inv: List<Doc>, tares: Map<*, *>?): List<ProdRow> {
        val bx = boxes(inv, tares)
        val single = bx.filter { b -> b.items.map { it.str("product") }.distinct().size == 1 }.map { it.cat }.toSet()
        return inv.filter { isBoxItem(it) && Calc.itemWt(it) > 0.0005 }.groupBy { it.str("product").ifBlank { "" } }.map { (p, l) -> // v110
            val byBox = l.groupBy { it.str("category") }.map { (c, xs) -> c to xs.sumOf { Calc.itemWt(it) } }.sortedBy { boxNo(it.first) }
            val net = l.sumOf { Calc.itemWt(it) }
            val withBox = net + byBox.filter { it.first in single }.sumOf { tare(tares, it.first) }
            ProdRow(p, net, withBox, byBox, byBox.count { it.first !in single })
        }.sortedWith(compareBy({ it.product.isEmpty() }, { -it.net }))
    }

    private fun boxNo(c: String) = Regex("(\\d+)\\s*$").find(c)?.groupValues?.get(1)?.toIntOrNull() ?: 99999

    /** Is item me doosre box ki purchase ka maal (Gents chain wali galti) */
    data class Wrong(val purchase: Doc, val detail: Doc, val item: Doc) {
        val toCat get() = purchase.str("category")
        val net get() = detail.num("netWt")
    }

    fun wrong(inv: List<Doc>, purchases: List<Doc>): List<Wrong> {
        val items = inv.filter { isBoxItem(it) }.associateBy { it.str("id") }
        val out = mutableListOf<Wrong>()
        purchases.forEach { p ->
            val pc = p.str("category")
            p.list("itemDetails").forEach { d ->
                val it0 = items[d.str("id")] ?: return@forEach
                if (pc.isNotBlank() && pc != it0.str("category") && d.str("barcode").uppercase().startsWith("LOOSE")) out += Wrong(p, d, it0)
            }
        }
        return out.sortedBy { Fmt.parse(it.purchase["date"])?.toString() ?: it.purchase.str("date") }
    }

    // ---------- save ----------
    data class Split(val product: String, val net: Double, val pcs: Int)
    data class Move(val w: Wrong, val product: String)

    /**
     * Sab ek saath (WriteBatch): product list, plastic wazan, har item ka product,
     * mix box ke hisse (naya item usi box me), aur galat box ka maal apne box me.
     */
    suspend fun save(products: List<String>, tares: Map<String, Double>, itemProduct: Map<String, String>,
                     splits: Map<String, List<Split>>, moves: List<Move>, inv: List<Doc>, maal: Map<String, Double> = emptyMap()) {
        val b = db.batch()
        val now = LocalDateTime.now().toString()
        b.set(db.collection("settings").document("silver_products"), mapOf("value" to products))
        if (tares.isNotEmpty()) b.set(db.collection("settings").document("box_tare"), mapOf("value" to tares.mapValues { j(t3(it.value)) }), SetOptions.merge())

        // haath me badalta hua stock (docId -> fields)
        val st = LinkedHashMap<String, MutableMap<String, Any?>>()
        inv.filter { isBoxItem(it) }.forEach { st[it.str("_docId")] = HashMap(it) }
        val created = mutableSetOf<String>()
        var seq = System.currentTimeMillis()
        fun newId(): String { seq += 1; return seq.toString() }
        fun sub(m: MutableMap<String, Any?>, g: Double, s: Double, n: Double, f: Double, pcs: Long) {
            m["grossWt"] = t3(Math.max(0.0, anyNum(m["grossWt"]) - g)); m["stoneWt"] = t3(Math.max(0.0, anyNum(m["stoneWt"]) - s))
            m["netWt"] = t3(Math.max(0.0, anyNum(m["netWt"]) - n)); m["fineWt"] = t3(Math.max(0.0, anyNum(m["fineWt"]) - f))
            m["pieces"] = Math.max(1L, anyNum(m["pieces"]).toLong() - pcs)
        }
        fun add(m: MutableMap<String, Any?>, g: Double, s: Double, n: Double, f: Double, pcs: Long) {
            m["grossWt"] = t3(anyNum(m["grossWt"]) + g); m["stoneWt"] = t3(anyNum(m["stoneWt"]) + s)
            m["netWt"] = t3(anyNum(m["netWt"]) + n); m["fineWt"] = t3(anyNum(m["fineWt"]) + f)
            m["pieces"] = anyNum(m["pieces"]).toLong() + pcs
        }
        fun newItem(from: Map<String, Any?>, cat: String, product: String, added: String, src: String): MutableMap<String, Any?> {
            val id = newId()
            val m = linkedMapOf<String, Any?>("barcode" to barcode(cat, product, from.str("purity")), "category" to cat, "product" to product,
                "name" to "Loose $product (${from.str("purity")})", "purity" to from["purity"], "touchPct" to from["touchPct"], "mark" to (from["mark"] ?: ""),
                "merchantId" to from["merchantId"], "purchaseDate" to from["purchaseDate"], "pieces" to 0L,
                "grossWt" to 0.0, "stoneWt" to 0.0, "netWt" to 0.0, "fineWt" to 0.0, "rate" to (from["rate"] ?: 0), "making" to 0, "other" to 0,
                "status" to "stock", "source" to src, "image" to "", "addedDate" to added, "id" to id, "_docId" to id)
            st[id] = m; created += id; return m
        }

        // 1) har item ka product
        itemProduct.forEach { (docId, p) -> st[docId]?.let { it["product"] = p } }

        // 1b) v104: asli maal (purane wazan me plastic juda tha) - net naya, gross utna hi badle, fine usi anupaat me
        maal.forEach { (docId, nw) ->
            val m = st[docId] ?: return@forEach
            val old = Calc.itemWt(m)
            if (nw < 0 || Math.abs(nw - old) < 0.0005) return@forEach
            val d = old - nw
            m["netWt"] = t3(Math.max(0.0, anyNum(m["netWt"]).let { if (it > 0) it else anyNum(m["grossWt"]) } - d))
            m["grossWt"] = t3(Math.max(0.0, anyNum(m["grossWt"]) - d))
            m["fineWt"] = t3(if (old > 0) anyNum(m["fineWt"]) * nw / old else 0.0)
            m["adjustLog"] = (m["adjustLog"] as? List<*>).orEmpty() + mapOf("date" to now, "before" to j(t3(old)), "after" to j(t3(nw)),
                "why" to "Purane box jodo: asli maal (plastic hataya)")
            if (nw <= 0.0005) { m["status"] = "removed"; m["removeDate"] = now; m["removeReason"] = "Purane box jodo: khaali item (0 g)"; m["pieces"] = 0L } // v110
        }

        // 2) mix box ke hisse
        splits.forEach { (docId, list) ->
            val src = st[docId] ?: return@forEach
            list.filter { it.net > 0 && it.product.isNotBlank() }.forEach { sp ->
                val net0 = Calc.itemWt(src).takeIf { it > 0 } ?: return@forEach
                val r = Math.min(1.0, sp.net / net0)
                val g = anyNum(src["grossWt"]) * r; val s = anyNum(src["stoneWt"]) * r; val f = anyNum(src["fineWt"]) * r
                sub(src, g, s, sp.net, f, sp.pcs.toLong())
                val cat = src.str("category")
                val tgt = st.values.firstOrNull { it.str("category") == cat && it.str("product") == sp.product && it["purity"] == src["purity"] && it.str("status") == "stock" && it !== src }
                    ?: newItem(src, cat, sp.product, now, "box_split")
                add(tgt, g, s, sp.net, f, sp.pcs.toLong())
            }
        }

        // 3) galat box ka maal apne box me
        val purUpd = LinkedHashMap<String, MutableList<Map<String, Any?>>>() // purchase docId -> naya itemDetails
        moves.forEach { mv ->
            val d = mv.w.detail; val src = st[mv.w.item.str("_docId")] ?: return@forEach
            val g = d.num("grossWt"); val s = d.num("stoneWt"); val n = d.num("netWt"); val f = d.num("fineWt")
            val pcs = anyNum(d["pieces"]).toLong().let { if (it == 0L) 1L else it }
            sub(src, g, s, n, f, pcs)
            src["addLog"] = LooseKey.dropLog(src, d)
            val cat = mv.w.toCat
            val tgt = st.values.firstOrNull { it.str("category") == cat && it.str("product") == mv.product && it["purity"] == d["purity"] && it.str("status") == "stock" }
                ?: newItem(src + mapOf("purity" to d["purity"], "touchPct" to d["touchPct"], "merchantId" to mv.w.purchase["merchantId"],
                    "purchaseDate" to mv.w.purchase.str("date").take(10), "rate" to d["rate"]), cat, mv.product,
                    mv.w.purchase.str("date").ifBlank { now }, "purchase")
            add(tgt, g, s, n, f, pcs)
            val pd = mv.w.purchase.str("_docId")
            val cur = purUpd.getOrPut(pd) { mv.w.purchase.list("itemDetails").map { HashMap(it) }.toMutableList() }
            val ix = cur.indexOfFirst { it.str("id") == d.str("id") && anyNum(it["netWt"]) == n }
            if (ix >= 0) cur[ix] = HashMap(cur[ix]).apply { this["id"] = tgt["id"]; this["barcode"] = tgt["barcode"]; this["category"] = cat; remove("logKey") }
        }

        // likho
        val orig = inv.associateBy { it.str("_docId") }
        st.forEach { (docId, m) ->
            val out = HashMap(m); out.remove("_docId")
            listOf("grossWt", "stoneWt", "netWt", "fineWt").forEach { k -> out[k] = j(anyNum(out[k])) }
            if (docId in created) b.set(db.collection("inventory").document(docId), out)
            else {
                val o = orig[docId] ?: return@forEach
                val ch = out.filter { (k, v) -> o[k] != v && k != "id" }
                if (ch.isNotEmpty()) b.set(db.collection("inventory").document(docId), ch, SetOptions.merge())
            }
        }
        purUpd.forEach { (pd, list) -> b.set(db.collection("purchases").document(pd), mapOf("itemDetails" to list), SetOptions.merge()) }
        b.commit().await()
    }
}

/** v105: Box banana / naam badalna. Purane bill, purchase aur bika maal purane naam se hi rehte hain. */
object BoxNames {
    private val db get() = Repo.db
    private suspend fun get(k: String): Any? = db.collection("settings").document(k).get().await().get("value")

    suspend fun silverCats(): MutableList<String> =
        ((get("silver_categories") as? List<*>)?.map { it.toString() } ?: PurchaseWriter.SILVER_CATS).toMutableList()

    fun clash(name: String, cats: List<String>, except: String? = null): Boolean =
        cats.any { it.trim().equals(name.trim(), true) && !it.equals(except ?: "\u0000", true) }

    suspend fun create(name: String, tare: Double?) {
        val n = name.trim(); if (n.isEmpty()) throw IllegalStateException("Box ka naam likho")
        val cats = silverCats(); if (clash(n, cats)) throw IllegalStateException("\"$n\" naam ka box pehle se hai")
        cats += n
        val b = db.batch()
        b.set(db.collection("settings").document("silver_categories"), mapOf("value" to cats))
        b.set(db.collection("settings").document("category_modes"), mapOf("value" to mapOf(n to "bulk")), SetOptions.merge())
        if (tare != null && tare > 0) b.set(db.collection("settings").document("box_tare"), mapOf("value" to mapOf(n to OrderWriter.jsNum(jsFixed(tare, 3)))), SetOptions.merge())
        b.commit().await()
    }

    suspend fun rename(old: String, name: String, tare: Double?) {
        val n = name.trim(); if (n.isEmpty()) throw IllegalStateException("Box ka naam likho")
        val cats = silverCats()
        if (n != old && clash(n, cats, old)) throw IllegalStateException("\"$n\" naam ka box pehle se hai")
        val b = db.batch()
        val newCats = cats.map { if (it == old) n else it }.let { if (old !in cats && n !in it) it + n else it }
        b.set(db.collection("settings").document("silver_categories"), mapOf("value" to newCats))
        (get("category_modes") as? Map<*, *>)?.let { m ->
            val out = m.entries.associate { (k, v) -> (if (k == old) n else k.toString()) to v }.toMutableMap()
            if (!out.containsKey(n)) out[n] = "bulk"
            b.set(db.collection("settings").document("category_modes"), mapOf("value" to out))
        }
        CatSetup.renamed(get("category_types"), get("category_purity"), "Silver", old, n).let { (t, c) -> // v148
            if (n != old && t != null) b.set(db.collection("settings").document("category_types"), mapOf("value" to t))
            if (n != old && c != null) b.set(db.collection("settings").document("category_purity"), mapOf("value" to c))
        }
        val tares = ((get("box_tare") as? Map<*, *>)?.entries?.associate { (k, v) -> (if (k == old) n else k.toString()) to v } ?: emptyMap()).toMutableMap()
        if (tare != null) tares[n] = OrderWriter.jsNum(jsFixed(tare, 3))
        b.set(db.collection("settings").document("box_tare"), mapOf("value" to tares))
        (get("product_box") as? Map<*, *>)?.let { m ->
            b.set(db.collection("settings").document("product_box"), mapOf("value" to m.entries.associate { (k, v) -> k.toString() to (if (v == old) n else v) }))
        }
        (get("sub_categories") as? Map<*, *>)?.let { m ->
            if (m.containsKey(old)) b.set(db.collection("settings").document("sub_categories"), mapOf("value" to m.entries.associate { (k, v) -> (if (k == old) n else k.toString()) to v }))
        }
        if (n != old) db.collection("inventory").whereEqualTo("category", old).get().await().documents.forEach { d ->
            val st = d.getString("status") ?: "stock"
            if (st == "stock" || st == "order_reserved") b.update(d.reference, "category", n)
        }
        b.commit().await()
    }
}


/** v110: "Bina product theek karo" - ek product wale box ke bina product item ko wahi product, aur 0 g wale item band. Kul wazan nahi badalta. */
object BoxFix {
    data class Fix(val item: Doc, val cat: String, val product: String?, val close: Boolean)

    fun list(inv: List<Doc>): List<Fix> =
        inv.filter { SilverBox.isBoxItem(it) }.groupBy { it.str("category") }.flatMap { (c, l) ->
            val ps = l.filter { Calc.itemWt(it) > 0.0005 }.map { it.str("product") }.filter { it.isNotBlank() }.distinct()
            l.mapNotNull { i ->
                when {
                    Calc.itemWt(i) <= 0.0005 -> Fix(i, c, null, true)
                    i.str("product").isBlank() && ps.size == 1 -> Fix(i, c, ps[0], false)
                    else -> null
                }
            }
        }.sortedBy { it.cat }

    /** Jin box me bina product maal hai par box me 2+ product hain (ya ek bhi nahi): ye aapko khud chunne honge */
    fun leftBoxes(inv: List<Doc>): List<String> =
        inv.filter { SilverBox.isBoxItem(it) }.groupBy { it.str("category") }.filter { (_, l) ->
            val ps = l.filter { Calc.itemWt(it) > 0.0005 }.map { it.str("product") }.filter { it.isNotBlank() }.distinct()
            ps.size != 1 && l.any { Calc.itemWt(it) > 0.0005 && it.str("product").isBlank() }
        }.keys.sorted()

    suspend fun apply(fixes: List<Fix>) {
        if (fixes.isEmpty()) return
        val db = Repo.db; val b = db.batch(); val now = java.time.LocalDateTime.now().toString()
        fixes.forEach { f ->
            val ref = db.collection("inventory").document(f.item.str("_docId").ifBlank { f.item.str("id") })
            if (f.close) b.set(ref, mapOf("status" to "removed", "removeDate" to now, "removeReason" to "Bina product theek karo: khaali item (0 g)", "pieces" to 0L), SetOptions.merge())
            else b.set(ref, mapOf("product" to f.product), SetOptions.merge())
        }
        b.commit().await()
    }
}
