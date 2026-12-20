package com.bharti.pro

import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.screens.CustomerDetailScreen
import com.bharti.pro.ui.screens.CustomersScreen
import com.bharti.pro.ui.screens.HomeScreen
import com.bharti.pro.ui.screens.LoanDetailScreen
import com.bharti.pro.ui.screens.LoansScreen
import com.bharti.pro.ui.screens.LoginScreen
import com.bharti.pro.ui.screens.MoreScreen
import com.bharti.pro.ui.screens.Nav
import com.bharti.pro.ui.screens.PassbookScreen
import com.bharti.pro.ui.screens.SaleDetailScreen
import com.bharti.pro.ui.screens.SalesScreen
import com.bharti.pro.ui.screens.StockScreen
import com.bharti.pro.ui.screens.WebModuleScreen
import com.bharti.pro.ui.theme.BhartiTheme
import com.bharti.pro.ui.theme.C

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        Repo.init(applicationContext)
        maxRefreshRate()
        setContent { BhartiTheme { Root() } }
    }

    /** OnePlus jaise 120Hz/165Hz screen par sabse tez refresh rate maango: scroll makkhan jaisa */
    private fun maxRefreshRate() {
        try {
            val d = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
            d ?: return
            val cur = d.mode
            val best = d.supportedModes
                .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            window.attributes = window.attributes.also { it.preferredDisplayModeId = best.modeId }
        } catch (_: Exception) {}
    }
}

@Composable
private fun Root() {
    val user by Repo.user.collectAsStateWithLifecycle()
    AnimatedContent(user != null, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) }, label = "auth") { logged ->
        if (logged) AppShell() else LoginScreen()
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Rounded.Home),
    Tab("sales", "Bill", Icons.AutoMirrored.Rounded.ReceiptLong),
    Tab("loans", "Girvi", Icons.Rounded.Savings),
    Tab("customers", "Grahak", Icons.Rounded.People),
    Tab("more", "Aur", Icons.Rounded.GridView),
)

@Composable
private fun AppShell() {
    val ctl = rememberNavController()
    val nav = Nav(ctl)
    val entry by ctl.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    val barPad = PaddingValues(bottom = 96.dp)

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        NavHost(
            ctl, startDestination = "home",
            enterTransition = { fadeIn(tween(240)) + slideInHorizontally(tween(300)) { it / 8 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(240)) },
            popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 8 } },
        ) {
            composable("home", enterTransition = { fadeIn(tween(220)) }) { HomeScreen(nav, barPad) }
            composable("sales", enterTransition = { fadeIn(tween(220)) }) { SalesScreen(nav, barPad) }
            composable("loans", enterTransition = { fadeIn(tween(220)) }) { LoansScreen(nav, barPad) }
            composable("customers", enterTransition = { fadeIn(tween(220)) }) { CustomersScreen(nav, barPad) }
            composable("more", enterTransition = { fadeIn(tween(220)) }) { MoreScreen(nav, barPad) }
            composable("stock") { StockScreen(nav) }
            composable("passbook") { PassbookScreen(nav) }
            composable("customer/{id}") { CustomerDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("sale/{id}") { SaleDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("loan/{id}") { LoanDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("web/{page}/{title}") {
                WebModuleScreen(nav, Uri.decode(it.arguments?.getString("page") ?: "index.html"), Uri.decode(it.arguments?.getString("title") ?: ""))
            }
        }

        if (showBar) BottomBar(route, Modifier.align(Alignment.BottomCenter)) { r ->
            ctl.navigate(r) {
                popUpTo(ctl.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true; restoreState = true
            }
        }
    }
}

/** Tairti hui sheeshe jaisi neeche ki patti */
@Composable
private fun BottomBar(route: String?, modifier: Modifier, onTab: (String) -> Unit) {
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, C.Bg.copy(alpha = 0.92f), C.Bg)))
            .navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 10.dp, top = 18.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(26.dp))
                .background(Color(0xF0221016))
                .border(1.dp, Brush.verticalGradient(listOf(C.Stroke, C.StrokeSoft)), RoundedCornerShape(26.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { t ->
                val on = route == t.route
                Column(
                    Modifier.weight(1f).press { if (!on) onTab(t.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(width = 54.dp, height = 32.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (on) C.Gold.copy(alpha = 0.18f) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) { Icon(t.icon, t.label, tint = if (on) C.Gold else C.Text3, modifier = Modifier.size(23.dp)) }
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, color = if (on) C.Gold else C.Text3, style = MaterialTheme.typography.labelSmall, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
