package com.bharti.pro.ui.screens

import android.content.Context
import android.content.Intent
import android.util.Base64
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharti.pro.data.Doc
import com.bharti.pro.data.Fmt
import com.bharti.pro.data.OrderMsg
import com.bharti.pro.data.Repo
import com.bharti.pro.data.str
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** v126: order WhatsApp par (karigar / grahak). Send hamesha user khud dabata hai. */
object OrderWa {
    /** Karigar ko dete hi poochne ke liye order ka doc id */
    val ask = mutableStateOf<String?>(null)

    private fun date(v: Any?): String = Fmt.parse(v)?.let { "${it.dayOfMonth}/${it.monthValue}/${it.year}" } ?: ""

    suspend fun karigar(ctx: Context, o: Doc, all: List<Doc>, m: Doc?) {
        if (m == null) { Toast.makeText(ctx, "Karigar nahi mila", Toast.LENGTH_SHORT).show(); return }
        val ph = OrderMsg.phone(m)
        if (ph.isEmpty()) { Toast.makeText(ctx, "Karigar (${m.str("name")}) ka mobile number save nahi hai. Vyapari khaate me number daalein.", Toast.LENGTH_LONG).show(); return }
        val msg = OrderMsg.karigar(o, m.str("name"), ::date)
        val photo = OrderDesignStore.full(o, all)
        if (!photo.startsWith("data:image") || !sendPhoto(ctx, photo, ph, msg)) openWhatsApp(ctx, ph, msg)
    }

    fun customer(ctx: Context, o: Doc, name: String, mobile: String) {
        val d = mobile.filter { it.isDigit() }
        if (d.length < 10 || d.takeLast(10).all { it == '0' }) { Toast.makeText(ctx, "Is grahak ka mobile number save nahi hai", Toast.LENGTH_LONG).show(); return }
        openWhatsApp(ctx, d, OrderMsg.customer(o, name, ::date))
    }

    /** Photo + sandesh ek saath usi chat me (WebPageActivity.waShareImage jaisa) */
    private suspend fun sendPhoto(ctx: Context, dataUrl: String, phone: String, msg: String): Boolean = try {
        val uri = withContext(Dispatchers.IO) {
            val f = File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "wa_order.jpg")
            f.writeBytes(Base64.decode(dataUrl.substringAfter(","), Base64.DEFAULT))
            androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        }
        val p = if (phone.length == 10) "91$phone" else phone
        val first = if (ctx.getSharedPreferences("bj", Context.MODE_PRIVATE).getString("bj_wa_which", "business") == "personal") "com.whatsapp" else "com.whatsapp.w4b"
        listOf(first, if (first == "com.whatsapp") "com.whatsapp.w4b" else "com.whatsapp").any { pkg ->
            try {
                ctx.startActivity(Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_TEXT, msg); putExtra("jid", "$p@s.whatsapp.net")
                    setPackage(pkg); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }); true
            } catch (_: Exception) { false }
        }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { false }
}

/** Karigar ko diya: "WhatsApp par bhejna hai?" (website jaisa). Order list me taaza order aane ka intezaar karta hai. */
@Composable
fun KarigarWaAsk(all: List<Doc>) {
    val id = OrderWa.ask.value ?: return
    val o = all.firstOrNull { it.str("_docId") == id || it.str("id") == id } ?: return
    if (o.str("merchantId").isBlank() || o.str("status") !in setOf("in_progress", "with_karigar")) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ms by remember { Repo.live("merchants") }.collectAsStateWithLifecycle()
    val m = ms.docs.firstOrNull { it.str("id") == o.str("merchantId") }
    AlertDialog(onDismissRequest = { OrderWa.ask.value = null }, containerColor = C.Card,
        confirmButton = { TextButton({ scope.launch { OrderWa.karigar(ctx, o, all, m); OrderWa.ask.value = null } }) { Text("Haan, WhatsApp kholo", color = C.Jama) } },
        dismissButton = { TextButton({ OrderWa.ask.value = null }) { Text("Abhi nahi", color = C.Text2) } },
        title = { Text("Karigar ko order bhejein?") },
        text = { Text("${m?.str("name").orEmpty()} ko WhatsApp par ${o.str("invoiceNo")} ka sandesh${if (o.str("designPhoto").isNotEmpty() || o["designPhotoRef"] == true || o.str("designFromOrderId").isNotEmpty()) " aur design photo" else ""}. Send aap dabayenge.") })
}
