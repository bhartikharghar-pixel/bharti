package com.bharti.pro.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WorkHistory
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.IconBadge
import com.bharti.pro.ui.components.Pill
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SectionTitle
import com.bharti.pro.ui.components.TopBar
import com.bharti.pro.ui.theme.C

const val SITE = "https://bhartikharghar-pixel.github.io/bharti/"

private data class Mod(val label: String, val icon: ImageVector, val tint: Color, val route: String? = null, val page: String? = null)

@Composable
fun MoreScreen(nav: Nav, bottomPad: PaddingValues) {
    val sm = Repo.isSalesman
    val native = buildList {
        if (!sm) add(Mod("Stock", Icons.Rounded.Inventory2, C.Green, route = "stock"))
        if (!sm) add(Mod("Passbook", Icons.AutoMirrored.Rounded.ReceiptLong, Color(0xFFC7A2FF), route = "passbook"))
    }
    val web = if (sm) listOf(
        Mod("HUID & Photo", Icons.Rounded.VerifiedUser, C.Green, page = "huid.html"),
    ) else listOf(
        Mod("Quick Book", Icons.Rounded.Bolt, C.Gold, page = "quick.html"),
        Mod("Order", Icons.Rounded.ShoppingCart, C.Blue, page = "orders.html"),
        Mod("Purchase", Icons.Rounded.LocalShipping, C.Amber, page = "purchases.html"),
        Mod("Repair", Icons.Rounded.Build, Color(0xFF8FD3FF), page = "repairs.html"),
        Mod("HUID & Photo", Icons.Rounded.VerifiedUser, C.Green, page = "huid.html"),
        Mod("Atki Entry", Icons.Rounded.Warning, C.Red, page = "atki.html"),
        Mod("Dues & Deposit", Icons.Rounded.AccountBalanceWallet, C.Gold, page = "deposits.html"),
        Mod("Vyapari", Icons.Rounded.Handshake, Color(0xFFFFA07A), page = "merchants.html"),
        Mod("Jangad", Icons.Rounded.WorkHistory, C.Amber, page = "jangad.html"),
        Mod("BC Scheme", Icons.Rounded.Savings, Color(0xFFC7A2FF), page = "schemes.html"),
        Mod("Purana Sona", Icons.Rounded.Recycling, C.Gold, page = "oldgold.html"),
        Mod("Stock Ledger", Icons.Rounded.Timeline, C.Green, page = "stockledger.html"),
        Mod("Rojmel", Icons.Rounded.MenuBook, C.Blue, page = "daybook.html"),
        Mod("Cashbook", Icons.Rounded.CurrencyRupee, C.Green, page = "cashflow.html"),
        Mod("Reports", Icons.Rounded.Assessment, Color(0xFF8FD3FF), page = "reports.html"),
        Mod("Rate Cut", Icons.Rounded.TrendingDown, C.Red, page = "ratecut.html"),
        Mod("Karmchari", Icons.Rounded.Groups, C.Amber, page = "esalary.html"),
        Mod("Settings", Icons.Rounded.Settings, C.Text2, page = "settings.html"),
    )
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar("Aur", "Dukaan ke saare kaam")
            LazyVerticalGrid(
                GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad.calculateBottomPadding() + 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (native.isNotEmpty()) {
                    item(span = { GridItemSpan(3) }) { SectionTitle("App me", Modifier.padding(top = 4.dp)) }
                    items(native) { m -> Tile(m) { nav.go(m.route!!) } }
                }
                item(span = { GridItemSpan(3) }) {
                    SectionTitle("Website se (jaldi native banenge)", Modifier.padding(top = 8.dp))
                }
                items(web) { m -> Tile(m, webTag = true) { nav.web(m.page!!, m.label) } }
            }
        }
    }
}

@Composable
private fun Tile(m: Mod, webTag: Boolean = false, onClick: () -> Unit) {
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 16.dp, horizontal = 6.dp), onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBadge(m.icon, m.tint, 44.dp)
            Spacer(Modifier.height(8.dp))
            Text(m.label, color = C.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (webTag) { Spacer(Modifier.height(4.dp)); Pill("WEB", C.Text3) }
        }
    }
}

/** Jo page abhi native nahi bana, wo app ke andar hi website se khulta hai */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebModuleScreen(nav: Nav, page: String, title: String) {
    var progress by remember { mutableIntStateOf(0) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var canBack by remember { mutableStateOf(false) }
    BackHandler { if (canBack) web?.goBack() else nav.back() }
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            TopBar(title, "Website se khula hai", onBack = nav::back) {
                RoundBtn(Icons.Rounded.Refresh) { web?.reload() }
            }
            Box(Modifier.fillMaxWidth().height(2.dp)) {
                AnimatedVisibility(progress in 1..99, exit = fadeOut()) {
                    LinearProgressIndicator(progress = { progress / 100f }, color = C.Gold, trackColor = Color.Transparent, modifier = Modifier.fillMaxWidth())
                }
            }
            AndroidView(
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(C.Bg.toArgb())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.mediaPlaybackRequiresUserGesture = false
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, p: Int) { progress = p }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                                val u = req.url
                                if (u.scheme == "https" && u.host == "bhartikharghar-pixel.github.io") return false
                                if (u.scheme == "https" && (u.host?.endsWith("firebaseapp.com") == true || u.host?.endsWith("google.com") == true || u.host?.endsWith("gstatic.com") == true)) return false
                                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) {}
                                return true
                            }
                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { canBack = view.canGoBack() }
                        }
                        loadUrl(SITE + page)
                        web = this
                    }
                },
                onRelease = { it.destroy() },
            )
        }
    }
}
