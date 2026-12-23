package com.bharti.pro.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Calc
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Huid
import com.bharti.pro.data.PhotoStore
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.Empty
import com.bharti.pro.ui.components.FilterChips
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.OfflineBanner
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SearchBox
import com.bharti.pro.ui.components.ShimmerList
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** photo-box.js / photo-enhance.js ke save, website ke db.js updateItem se (catalog bhi theek rehta hai) */
object StockPhotoJs {
    const val READY = "window.firebase && firebase.auth && firebase.auth().currentUser && typeof updateItem === 'function' && typeof getItem === 'function'"
    private fun q(s: String) = JSONObject.quote(s)
    /** v143: offline app me website nahi: wahi kaam Cloud.invPhotoJob karta hai */
    private const val OFF = com.bharti.pro.data.Cloud.OFFLINE
    private fun cmd(vararg p: Pair<String, Any>) = JSONObject().also { o -> p.forEach { (k, v) -> o.put(k, v) } }.toString()

    /** Photo daalo / badlo. onlyIfEmpty = salesman (bina haq): pehle taaza record dekho, photo lag chuki ho to nahi */
    fun setPhoto(id: String, d: String, by: String, onlyIfEmpty: Boolean) = if (OFF) cmd("do" to "set", "id" to id, "data" to d, "by" to by, "onlyIfEmpty" to onlyIfEmpty) else """
var id = ${q(id)};
if ($onlyIfEmpty) { var f = (await getItem('inventory', id)) || {}; var has = ['image','imageUrl','imageLink','photo','photoThumb'].some(function(k){ return String(f[k] || '').trim() !== ''; }) || !!f.photoRef;
  if (has) { BJN.fail('Is gehne me kisi ne abhi photo daal di. Badalni ho to malik se kaho.'); return; } }
await updateItem('inventory', id, { image: ${q(d)}, imageUrl: ${q(d)}, photoEnhanced: false, photoBy: ${q(by)}, photoAt: new Date().toISOString() });
BJN.done('');"""

    fun delPhoto(id: String, by: String) = if (OFF) cmd("do" to "del", "id" to id, "by" to by) else """
await updateItem('inventory', ${q(id)}, { image: '', imageUrl: '', photoEnhanced: false, photoBy: ${q(by)}, photoAt: new Date().toISOString() });
BJN.done('');"""

    /** bjAiPhoto.save: parts = [model, gehna] */
    fun saveModel(id: String, p0: String, p1: String, by: String) = if (OFF) cmd("do" to "model", "id" to id, "p0" to p0, "p1" to p1, "by" to by) else """
var id = ${q(id)}, key = 'inv_ai_' + id, now = new Date().toISOString();
await db.collection('photos').doc(key).set({ id: key, kind: 'inv_ai', refId: id, data: ${q(p0)}, data2: ${q(p1)}, savedAt: now });
await updateItem('inventory', id, { aiPhoto: true, aiSig: Date.now().toString(36), aiAt: now, aiBy: ${q(by)} });
BJN.done('');"""

    /** bjAiPhoto.remove */
    fun delModel(id: String) = if (OFF) cmd("do" to "delmodel", "id" to id) else """
var id = ${q(id)}, key = 'inv_ai_' + id, now = new Date().toISOString();
await updateItem('inventory', id, { aiPhoto: false, aiSig: '', aiAt: now });
try { await db.collection('photos').doc(key).set({ id: key, kind: 'inv_ai', refId: id, data: '', data2: '', savedAt: now }); } catch (e) {}
BJN.done('');"""

    /** bjAiPhoto.load: [model, gehna] */
    suspend fun loadModel(i: Doc): List<String> {
        if (i["aiPhoto"] != true) return emptyList()
        return try {
            val d = Repo.db.collection("photos").document("inv_ai_" + invId(i)).get().await()
            listOf(d.getString("data") ?: "", d.getString("data2") ?: "").filter { it.startsWith("data:image") }
        } catch (_: Exception) { emptyList() }
    }

    fun invId(i: Doc) = i.str("id").ifEmpty { i.str("_docId") }

    /** photo ka haq: malik, ya "Salesman photo badal sake" chalu ho to salesman (bjCanEditPhoto) */
    fun canEdit(smPhoto: Any?) = !Repo.isSalesman || smPhoto == true

    suspend fun by(): String {
        if (!Repo.isSalesman) return "Malik"
        val me = (Repo.user.value ?: "").lowercase()
        return try {
            val d = Repo.db.collection("settings").document("salesmen").get().await()
            @Suppress("UNCHECKED_CAST")
            ((d.get("value") as? List<Map<String, Any?>>) ?: emptyList()).firstOrNull { (it["email"] as? String)?.lowercase() == me }
                ?.get("name")?.toString()?.ifBlank { null } ?: "Salesman"
        } catch (_: Exception) { "Salesman" }
    }
}

/** Ek-ek kaam website ke chhupe page par (WebJob). Ek samay me ek hi. */
class InvJob {
    var cur by mutableStateOf<Triple<String, String, CompletableDeferred<String?>>?>(null)
    val busy get() = cur != null
    suspend fun run(js: String, ready: String = StockPhotoJs.READY) {
        if (cur != null) throw IllegalStateException("Ek kaam chal raha hai, thoda ruko")
        val d = CompletableDeferred<String?>()
        cur = Triple(js, ready, d)
        val e = try { d.await() } finally { cur = null }
        if (e != null) throw IllegalStateException(e)
    }
}

@Composable
fun InvJobHost(j: InvJob) {
    if (com.bharti.pro.data.Cloud.OFFLINE) {
        j.cur?.let { (js, _, d) -> androidx.compose.runtime.LaunchedEffect(d) { d.complete(com.bharti.pro.data.Cloud.invPhotoJob(js)) } }
        return
    }
    j.cur?.let { (js, ready, d) -> key(d) { WebJob("inventory.html", ready, js) { d.complete(it) } } }
}

private fun natCmp(a: String, b: String): Int {
    val ra = Regex("\\d+|\\D+").findAll(a).map { it.value }.toList(); val rb = Regex("\\d+|\\D+").findAll(b).map { it.value }.toList()
    for (k in 0 until Math.min(ra.size, rb.size)) {
        val x = ra[k]; val y = rb[k]
        val c = if (x[0].isDigit() && y[0].isDigit()) (x.toBigIntegerOrNull() ?: java.math.BigInteger.ZERO).compareTo(y.toBigIntegerOrNull() ?: java.math.BigInteger.ZERO).let { if (it != 0) it else x.length - y.length }
            else x.compareTo(y, ignoreCase = true)
        if (c != 0) return c
    }
    return ra.size - rb.size
}

/** Website ka "📸 Photo" (photo-box.js): stock ke gehnon ki photo + model photo, ek jagah */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockPhotoScreen(nav: Nav, q0: String = "") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inv by remember { Repo.live("inventory") }.collectAsStateWithLifecycle()
    val smPhoto by remember { Repo.setting("salesman_photo") }.collectAsStateWithLifecycle()
    val own = StockPhotoJs.canEdit(smPhoto)
    val job = remember { InvJob() }
    var q by rememberSaveable { mutableStateOf(q0) }
    var filter by rememberSaveable { mutableStateOf("Sab") }
    var show by remember { mutableStateOf(60) }
    val msgs = remember { mutableStateMapOf<String, Pair<String, Boolean>>() }
    val model = remember { mutableStateMapOf<String, List<String>>() }
    var pend by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var pick by remember { mutableStateOf<Pair<String, String>?>(null) }   // id to "photo"/"model"
    var src by remember { mutableStateOf<String?>(null) }                // id jiske liye Camera/Gallery poochho
    var cropUri by remember { mutableStateOf<Uri?>(null) }
    var lastCam by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf<Doc?>(null) }
    var ask by remember { mutableStateOf<Pair<String, Doc>?>(null) }     // "del"/"mdel"

    val camFile = remember { File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "ph_stockphoto.jpg") }
    val camUri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", camFile) }
    val all = remember(inv.docs) { inv.docs.filter { Huid.inStock(it) }.sortedWith { a, b -> natCmp(Huid.cleanBc(a.str("barcode")), Huid.cleanBc(b.str("barcode"))) } }
    fun item(id: String) = all.firstOrNull { StockPhotoJs.invId(it) == id }
    fun msg(id: String, t: String, bad: Boolean = false) { msgs[id] = t to bad }

    fun onUri(u: Uri) {
        val pk = pick ?: return
        if (pk.second == "model") {
            pick = null
            msg(pk.first, "Photo do hisso me kaat rahe hain…")
            scope.launch {
                try { val parts = withContext(Dispatchers.IO) { PhotoKit.split(ctx, u) }; pend = pk.first to parts; msgs.remove(pk.first) }
                catch (e: Exception) { msg(pk.first, "Photo nahi khuli: " + (e.message ?: ""), true) }
            }
        } else cropUri = u
    }
    val cam = rememberSafeCamera(camUri) { ok -> if (ok) onUri(camUri) else pick = null }
    val gal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) onUri(u) else pick = null }

    fun runJob(id: String, wait: String, done: String, js: suspend () -> String, after: () -> Unit = {}) {
        msg(id, wait)
        scope.launch {
            try { job.run(js()); after(); msg(id, done) }
            catch (e: Exception) { msg(id, "Nahi hua: " + (e.message ?: ""), true) }
        }
    }

    cropUri?.let { u ->
        PhotoCropDialog(u, onRetake = { cropUri = null; if (lastCam) cam() else gal.launch("image/*") }) { bmp ->
            cropUri = null
            val pk = pick
            pick = null
            if (bmp == null) return@PhotoCropDialog
            if (pk == null) return@PhotoCropDialog
            val i = item(pk.first) ?: return@PhotoCropDialog
            val had = PhotoStore.invHas(i)
            runJob(pk.first, "Save ho raha hai…", if (had) "Nayi photo lag gayi" else "Photo lag gayi", {
                val d = withContext(Dispatchers.Default) { PhotoKit.dataUrl(PhotoKit.fit(bmp, 720, 1280), 72) }
                StockPhotoJs.setPhoto(pk.first, d, StockPhotoJs.by(), onlyIfEmpty = !own)
            })
        }
    }
    src?.let { id ->
        AlertDialog(onDismissRequest = { src = null }, containerColor = C.Card, title = { Text("Photo kahan se?") },
            confirmButton = { TextButton({ src = null; pick = id to "photo"; lastCam = true; cam() }) { Text("📷 Camera", color = C.Ink) } },
            dismissButton = { TextButton({ src = null; pick = id to "photo"; lastCam = false; gal.launch("image/*") }) { Text("🖼 Gallery", color = C.Ink) } })
    }
    zoom?.let { z ->
        var big by remember(z) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(z) { val d = try { PhotoStore.invFull(z) } catch (_: Exception) { "" }; big = if (d.startsWith("data:image")) OrderDesignStore.decode(d) else null }
        val th = remember(z) { PhotoStore.invThumb(z).let { if (it.startsWith("data:image")) OrderDesignStore.decode(it) else null } }
        AlertDialog(onDismissRequest = { zoom = null }, containerColor = C.Card, confirmButton = { TextButton({ zoom = null }) { Text("Band karo", color = C.Ink) } },
            title = { Text(Huid.cleanBc(z.str("barcode"))) },
            text = { val f = big ?: th; if (f != null) Image(f, null, Modifier.fillMaxWidth().heightIn(max = 480.dp), contentScale = ContentScale.Fit) else Text("Photo load ho rahi hai…") })
    }
    ask?.let { (a, i) ->
        val id = StockPhotoJs.invId(i); val bc = Huid.cleanBc(i.str("barcode"))
        AlertDialog(onDismissRequest = { ask = null }, containerColor = C.Card,
            text = { Text(if (a == "del") "$bc ki photo hatayein?" else "$bc ki model wali photo hatayein? Shopping page par fir normal photo dikhegi.") },
            confirmButton = { TextButton({
                ask = null
                if (a == "del") runJob(id, "Hata rahe hain…", "Photo hata di", { StockPhotoJs.delPhoto(id, StockPhotoJs.by()) })
                else runJob(id, "Hata rahe hain…", "Model wali photo hata di", { StockPhotoJs.delModel(id) }) { model.remove(id) }
            }) { Text("Haan, hatao", color = C.Red) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nahi", color = C.Text2) } })
    }
    InvJobHost(job)

    val filters = listOf("Sab", "Photo hai", "Photo nahi", "Model wali")
    fun passF(i: Doc, f: String) = when (f) { "Photo hai" -> PhotoStore.invHas(i); "Photo nahi" -> !PhotoStore.invHas(i); "Model wali" -> i["aiPhoto"] == true; else -> true }
    val t = q.trim().uppercase()
    val list = remember(all, filter, t) { all.filter { i -> passF(i, filter) && (t.isEmpty() || listOf(Huid.cleanBc(i.str("barcode")), i.str("name"), i.str("category"), i.str("huid")).any { it.uppercase().contains(t) }) } }

    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("📸 Photo", "Stock ke gehnon ki photo aur model photo", onBack = nav::back)
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)) { SearchBox(q, { q = it; show = 60 }, "Tag, naam ya HUID se dhoondho") }
            FilterChips(filters, filter, { filter = it; show = 60 }, filters.associateWith { f -> all.count { passF(it, f) } })
            if (!inv.loading && (inv.fromCache || inv.error != null)) OfflineBanner(inv.fromCache, inv.error)
            if (inv.loading) { ShimmerList(); return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.navigationBarsPadding()) {
                if (list.isEmpty()) item { Empty(Icons.Rounded.PhotoCamera, "Koi gehna nahi mila.") }
                items(list.take(show), key = { StockPhotoJs.invId(it) }) { i ->
                    val id = StockPhotoJs.invId(i); val ph = PhotoStore.invHas(i)
                    val p = pend?.takeIf { it.first == id }?.second
                    val thumb = remember(PhotoStore.invThumb(i)) { PhotoStore.invThumb(i).let { if (it.startsWith("data:image")) OrderDesignStore.decode(it) else null } }
                    Glass {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(C.Field).press { if (ph) zoom = i }, contentAlignment = Alignment.Center) {
                                if (thumb != null) Image(thumb, null, Modifier.size(64.dp), contentScale = ContentScale.Crop) else Text(if (ph) "🖼" else "📷", color = C.Text3)
                            }
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(Huid.cleanBc(i.str("barcode")) + " · " + i.str("name").ifBlank { i.str("category") }, color = C.Text, fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    if (i["aiPhoto"] == true) { Box(Modifier.padding(start = 4.dp)) { Pill("👩 Model", C.Amber) } }
                                }
                                Text(i.str("purity") + " | " + String.format(java.util.Locale.US, "%.3f", Calc.itemWt(i)) + " g" + (if (i.str("huid").isNotBlank()) " | HUID " + i.str("huid") else ""),
                                    color = C.Text2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val free = !job.busy
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    if (!ph) PhAct(free, "📷 Photo daalo") { src = id }
                                    else if (own) { PhAct(free, "🔁 Badlo") { src = id }; PhAct(free, "🗑️ Hatao", C.Red) { ask = "del" to i } }
                                    if (own && p == null) {
                                        if (i["aiPhoto"] == true) {
                                            PhAct(free, "👩 Model photo badlo", C.Amber) { pick = id to "model"; gal.launch("image/*") }
                                            PhAct(free, "🔁 Ulta karo", C.Amber) {
                                                msg(id, "Save ho raha hai…")
                                                scope.launch {
                                                    try {
                                                        val m = model[id] ?: StockPhotoJs.loadModel(i)
                                                        if (m.size < 2) { msg(id, "Doosri photo nahi mili", true); return@launch }
                                                        job.run(StockPhotoJs.saveModel(id, m[1], m[0], StockPhotoJs.by()))
                                                        model[id] = listOf(m[1], m[0])
                                                        msg(id, "Ulta kar diya. Ab pehle wo photo dikhegi jo pehle doosri thi.")
                                                    } catch (e: Exception) { msg(id, "Nahi hua: " + (e.message ?: ""), true) }
                                                }
                                            }
                                            PhAct(free, "🗑️ Model hatao", C.Red) { ask = "mdel" to i }
                                        } else PhAct(free, "👩 Model photo daalo", C.Amber) { pick = id to "model"; gal.launch("image/*") }
                                    }
                                }
                                if (ph && !own) Text("Photo lagi hai. Badalni ho to malik se kaho.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                if (p != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                        p.forEachIndexed { k, d ->
                                            val bm = remember(d) { OrderDesignStore.decode(d) }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                if (bm != null) Image(bm, null, Modifier.size(88.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                                                Text(if (k == 0) "1. Pehle (model)" else "2. Fir (gehna)", color = C.Ink, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        Text("🔁 Ulta karo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { pend = id to listOf(p[1], p[0]) }.padding(vertical = 4.dp))
                                        Text("✅ Save karo", color = if (free) C.Green else C.Text3, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.press {
                                            if (!free) return@press
                                            val parts = p
                                            runJob(id, "Save ho raha hai…", "Save ho gayi. Shopping page par pehle model, fir gehna dikhega.", { StockPhotoJs.saveModel(id, parts[0], parts[1], StockPhotoJs.by()) }) {
                                                model[id] = parts; if (pend?.first == id) pend = null
                                            }
                                        }.padding(vertical = 4.dp))
                                        Text("Cancel", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { pend = null }.padding(vertical = 4.dp))
                                    }
                                    Text("Model wali photo pehle honi chahiye. Ulti ho to \"Ulta karo\" dabao.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
                                }
                                msgs[id]?.let { (m, bad) -> Text(m, color = if (bad) C.Red else C.Green, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                            }
                        }
                    }
                }
                if (list.size > show) item {
                    Text("Aur dikhao (${list.size - show} baaki)", color = C.Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.fillMaxWidth().press { show += 60 }.padding(12.dp))
                }
            }
        }
    }
}

@Composable
private fun PhAct(free: Boolean, label: String, color: androidx.compose.ui.graphics.Color = C.Blue, go: () -> Unit) {
    Text(label, color = if (free) color else C.Text3, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { if (free) go() }.padding(vertical = 4.dp))
}
