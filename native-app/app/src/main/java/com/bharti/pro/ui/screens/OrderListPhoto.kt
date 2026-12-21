package com.bharti.pro.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Doc
import com.bharti.pro.data.PhotoStore
import com.bharti.pro.data.str
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * v91: Order list me bahar hi chhoti photo (design photo; repair me gehne ki photo).
 * Dabane par badi photo. Photo na ho to khaali dabba (dabane par order hi khulta hai).
 */
private fun isRepair(o: Doc) = o.str("jobType") == "Repair"

private fun listThumb(o: Doc, all: List<Doc>): String {
    if (isRepair(o)) return PhotoStore.repairThumb(o)
    val own = o.str("designThumb").ifEmpty { o.str("designPhoto") }
    if (own.isNotEmpty()) return own
    val from = o.str("designFromOrderId")
    if (from.isNotEmpty()) all.firstOrNull { it.str("id") == from && it !== o }?.let { return it.str("designThumb").ifEmpty { it.str("designPhoto") } }
    return ""
}

private fun listHas(o: Doc, all: List<Doc>): Boolean =
    listThumb(o, all).isNotEmpty() || (if (isRepair(o)) PhotoStore.repairHas(o) else o["designPhotoRef"] == true)

@Composable
fun OrderListPhoto(o: Doc, all: List<Doc>) {
    val thumb = remember(o) { listThumb(o, all) }
    val has = remember(o) { listHas(o, all) }
    val bmp = remember(thumb) { if (thumb.isEmpty()) null else OrderDesignStore.decode(thumb) }
    var big by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val base = Modifier.size(46.dp).clip(shape).background(C.Field)
    Box(if (has) base.press { big = true } else base, contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.size(46.dp), contentScale = ContentScale.Crop)
        else Text(if (has) "📷" else "—", color = C.Text3, style = MaterialTheme.typography.bodySmall)
    }
    if (big) OrderPhotoBig(o, all) { big = false }
}

@Composable
private fun OrderPhotoBig(o: Doc, all: List<Doc>, onClose: () -> Unit) {
    var data by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(o) {
        data = withContext(Dispatchers.IO) {
            try { if (isRepair(o)) PhotoStore.repairFull(o) else OrderDesignStore.full(o, all) } catch (_: Exception) { "" }
        }.ifEmpty { listThumb(o, all) }
    }
    val bmp = remember(data) { data?.takeIf { it.isNotEmpty() }?.let { OrderDesignStore.decode(it) } }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text("Band karo", color = C.Ink) } },
        title = { Text(if (isRepair(o)) "Gehne ki photo" else "Design photo") },
        text = {
            Box(Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.Center) {
                when {
                    data == null -> CircularProgressIndicator(color = C.Ink)
                    bmp == null -> Text("Photo nahi mili", color = C.Text2)
                    else -> Image(bmp, null, Modifier.fillMaxWidth().heightIn(max = 460.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
                }
            }
        },
        containerColor = C.Card,
    )
}
