package com.bharti.pro.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bharti.pro.data.Lang
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.theme.C

private val LANGS = listOf("hl" to "Hinglish", "hi" to "हिंदी", "en" to "English")

/** settings.html ka "Bhasha" (bjSetLang): Hinglish / हिंदी / English. App ke andar khulne wale website page bhi wahi lete hain (bj_lang). */
@Composable
fun LangCard() {
    val ctx = LocalContext.current
    var cur by remember { mutableStateOf(Lang.code) }
    var sync by remember { mutableStateOf<String?>(null) }
    Glass(Modifier.fillMaxWidth()) {
        Text("🌐 Bhasha", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Sirf screen ke shabd badalte hain. Hisaab, data aur print waise hi rehte hain.", color = C.Text3, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 8.dp))
        FChips(LANGS.map { it.second }, LANGS.firstOrNull { it.first == cur }?.second ?: "Hinglish") { lab ->
            val v = LANGS.firstOrNull { it.second == lab }?.first ?: return@FChips
            if (v == cur || sync != null) return@FChips
            Lang.set(ctx, v); cur = v; sync = v
        }
        if (sync != null) Text("Bhasha badal rahi hai…", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    }
    sync?.let { v -> LangWebSync(v) { (ctx as? Activity)?.recreate() } }
}

/** Website ke page (WebView) ke liye bj_lang rakho: site ki ek chhoti file khol kar localStorage me likho */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LangWebSync(v: String, done: () -> Unit) {
    val ctx = LocalContext.current
    val web = remember { WebView(ctx).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true } }
    DisposableEffect(v) {
        val main = Handler(Looper.getMainLooper())
        var fired = false
        fun end() = main.post { if (!fired) { fired = true; done() } }
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, u: String) {
                view.evaluateJavascript("try { localStorage.setItem('bj_lang', '$v'); } catch (e) {}") { end() }
            }
        }
        web.loadUrl(SITE + "lang.js")
        main.postDelayed({ end() }, 8000)
        onDispose { try { web.stopLoading(); web.destroy() } catch (_: Exception) {} }
    }
    AndroidView({ web }, Modifier.fillMaxWidth().height(1.dp).alpha(0f))
}
