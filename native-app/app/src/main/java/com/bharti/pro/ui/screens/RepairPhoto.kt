package com.bharti.pro.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.PhotoStore
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/** repairs.html compressImageFile: lambi taraf 720 px, JPEG 0.68 */
private fun repairCompress(ctx: android.content.Context, uri: Uri) = PhotoKit.dataUrl(PhotoKit.fit(PhotoKit.load(ctx, uri, 4000), 720, 720), 68)

/** Repair detail: gehne ki photo dekho / lagao / badlo (attachPhotoToExistingJob + setRepairImg) */
@Composable
fun RepairPhotoBox(o0: Doc) {
    val orders by remember { Repo.live("orders") }.collectAsStateWithLifecycle()
    val o = orders.docs.firstOrNull { it.str("_docId") == o0.str("_docId") } ?: o0
    PhotoBox("Gehne ki photo", PhotoStore.repairThumb(o), PhotoStore.repairHas(o), !Repo.isSalesman && o["isDeleted"] != true, { PhotoStore.repairFull(o) },
        { d -> if (d.isNotEmpty()) PhotoStore.setRepair(o, d) }, maxW = 720, maxH = 720, q = 68, key = "rep" + o.str("id"))
}

/** Naya repair: photo chuni hui rakho, save ke baad lagao */
class RepairNewPhoto { var data by mutableStateOf("") }

@Composable
fun RepairNewPhotoPick(st: RepairNewPhoto) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val camFile = remember { File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "ph_newrepair.jpg") }
    val camUri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", camFile) }
    fun put(u: Uri) { busy = true; scope.launch { try { st.data = withContext(Dispatchers.IO) { repairCompress(ctx, u) } } catch (_: Exception) {
        android.widget.Toast.makeText(ctx, "Photo nahi khuli", android.widget.Toast.LENGTH_SHORT).show() } finally { busy = false } } }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) put(camUri) }
    val gal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) put(u) }
    val bmp = remember(st.data) { if (st.data.startsWith("data:image")) OrderDesignStore.decode(st.data) else null }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(C.Field), contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp, null, Modifier.size(56.dp), contentScale = ContentScale.Crop) else Text(if (busy) "…" else "📷", color = C.Text3)
        }
        Column {
            Text("Gehne ki photo (marzi se)", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("📷 Camera", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { cam.launch(camUri) }.padding(vertical = 4.dp))
                Text("🖼 Gallery", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { gal.launch("image/*") }.padding(vertical = 4.dp))
                if (st.data.isNotEmpty()) Text("✕ Hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { st.data = "" }.padding(vertical = 4.dp))
            }
        }
    }
}

/** saveJob ke baad: naye repair (invoiceNo se) me photo lagao (setRepairImg) */
suspend fun attachRepairPhoto(inv: String, data: String) {
    if (data.isEmpty() || inv.isEmpty()) return
    try {
        val d = Repo.db.collection("orders").whereEqualTo("invoiceNo", inv).get().await().documents.firstOrNull { it.getString("jobType") == "Repair" } ?: return
        val o = (d.data ?: return).toMutableMap<String, Any?>().apply { this["_docId"] = d.id }
        PhotoStore.setRepair(o, data)
    } catch (_: Exception) {}
}
