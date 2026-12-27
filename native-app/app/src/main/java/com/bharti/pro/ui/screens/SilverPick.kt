package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Repo
import com.bharti.pro.data.SilverBox
import com.bharti.pro.data.bGet
import com.bharti.pro.data.bSet
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch

/**
 * v103: Chaandi ki kharidi me product chuno, box (category) apne aap.
 * Box kaise milta hai (v105): jin box me ye product hai, unme se jis box ka kul maal sabse kam (mix box ka poora maal ginta hai)
 * → warna settings product_box me yaad kiya hua box → warna aap ek baar chuno.
 */
object SilverPick {
    fun boxFor(product: String, inv: List<Doc>, map: Map<*, *>?): String? {
        if (product.isBlank()) return null
        val box = inv.filter { SilverBox.isBoxItem(it) }
        val mine = box.filter { it.str("product").equals(product, true) }.map { it.str("category") }.toSet()
        if (mine.isNotEmpty()) return mine.minByOrNull { c -> box.filter { it.str("category") == c }.sumOf { Calc.itemWt(it) } }
        return map?.get(product)?.toString()?.takeIf { it.isNotBlank() && !com.bharti.pro.data.CatHide.isHidden("Silver", it, com.bharti.pro.data.Repo.setting(com.bharti.pro.data.CatHide.KEY).value) }
    }

    /** v166: naya product list me jodo (website silver-product.js newProduct jaisa); pehle se ho to wahi naam */
    suspend fun addProduct(name: String): String {
        val f = name.trim().replaceFirstChar { it.uppercase() }
        val ref = Repo.db.collection("settings").document("silver_products")
        val now = (ref.bGet().get("value") as? List<*>).orEmpty().map { it.toString() }
        now.firstOrNull { it.equals(f, true) }?.let { return it }
        ref.bSet(mapOf("key" to "silver_products", "value" to now + f), SetOptions.merge())
        return f
    }

    /** Purchase save hone ke baad: product ka box yaad rakho */
    fun remember(product: String, box: String) {
        if (product.isBlank() || box.isBlank() || box == "MIX") return
        Repo.db.collection("settings").document("product_box").set(mapOf("value" to mapOf(product to box)), SetOptions.merge())
    }
}

/** Product ki chips. Chunne par onPick(product, box ya null). Product list khaali ho to kuch nahi dikhata. */
@Composable
fun SilverProductChips(selected: String, inv: List<Doc>, onPick: (String, String?) -> Unit) {
    val prodV by remember { Repo.setting("silver_products") }.collectAsStateWithLifecycle()
    val mapV by remember { Repo.setting("product_box") }.collectAsStateWithLifecycle()
    val listed = (prodV as? List<*>).orEmpty().map { it.toString().trim() }.filter { it.isNotEmpty() }
    // 26 Dec (malik: "sabhi product nahi dikhte"): settings ki list + stock ke maal par laga har product (purana / website / box jodo wala bhi)
    val products = remember(listed, inv) {
        val seen = HashSet<String>(); val out = ArrayList<String>()
        (listed + inv.map { it.str("product").trim() }).forEach { n -> if (n.isNotEmpty() && seen.add(n.lowercase())) out += n }
        out
    }
    if (products.isEmpty()) return
    // v166: patti ki jagah search wala dropdown
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope(); val ctx = androidx.compose.ui.platform.LocalContext.current
    fun pick(p: String) {
        open = false
        if (p.isEmpty()) { onPick("", null); return }
        onPick(p, SilverPick.boxFor(p, inv, mapV as? Map<*, *>))
        // stock me tha par list me nahi: list me bhi jod do (website ke dropdown me bhi aaye)
        if (!Repo.isSalesman && listed.none { it.equals(p, true) }) scope.launch { try { SilverPick.addProduct(p) } catch (_: Exception) { } }
    }
    if (open) {
        val boxes = remember(products, inv, mapV) { products.associateWith { SilverPick.boxFor(it, inv, mapV as? Map<*, *>) ?: "" } }
        val use = remember(inv) { inv.filter { it.str("product").isNotBlank() }.groupingBy { it.str("product") }.eachCount() }
        PickListSheet("Product chuno", "Product ya box dhoondho", products, selected, use, sub = { boxes[it] ?: "" }, none = "Bina product", newWord = "Naya product",
            onNew = if (Repo.isSalesman) null else { n ->
                if (!busy) { busy = true
                    scope.launch {
                        try { pick(SilverPick.addProduct(n)) } catch (e: Exception) { android.widget.Toast.makeText(ctx, "Product nahi juda: " + Repo.friendly(e), android.widget.Toast.LENGTH_LONG).show() } finally { busy = false }
                    } }
            }, onPick = { pick(it) }, onClose = { open = false })
    }
    Column {
        FLabel("Product (box apne aap chun jayega)")
        DropBox(selected, "Product chuno") { open = true }
        val auto = SilverPick.boxFor(selected, inv, mapV as? Map<*, *>)
        if (selected.isNotBlank() && auto == null)
            Text("\"$selected\" naya product hai: neeche ek baar box chuno, aage se yaad rahega.", color = C.Orange,
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        else if (selected.isNotBlank()) Text("Box na chuno to maal \"$auto\" me jayega (sabse kam maal wala box).", color = C.Text3,
            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        var newBox by remember { mutableStateOf(false) }
        if (selected.isNotBlank() && !Repo.isSalesman) Text("+ Naya box", color = C.Blue, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 4.dp).press { newBox = true })
        if (newBox) BoxNameDialog(null, 0.0, { newBox = false }) { n -> newBox = false; onPick(selected, n) }
    }
}
