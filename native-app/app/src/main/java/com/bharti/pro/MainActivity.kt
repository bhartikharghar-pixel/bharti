package com.bharti.pro

import com.bharti.pro.data.tr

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.RoomService
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bharti.pro.ui.screens.swipeTabs
import com.bharti.pro.ui.screens.MoneyBar
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.bharti.pro.ui.screens.SideMenu
import com.bharti.pro.ui.screens.OrdersScreen
import com.bharti.pro.ui.screens.NewBillScreen
import com.bharti.pro.ui.screens.CustomerLoansScreen
import com.bharti.pro.ui.screens.Nav
import com.bharti.pro.ui.screens.PassbookScreen
import com.bharti.pro.ui.screens.SaleDetailScreen
import com.bharti.pro.ui.screens.SalesScreen
import com.bharti.pro.ui.screens.StockScreen
import com.bharti.pro.ui.theme.BhartiTheme
import com.bharti.pro.ui.theme.C

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        com.bharti.pro.data.Lang.init(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), // header kaala hai
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        Repo.init(applicationContext)
        // Google Drive backup: roz raat 2 baje ka alarm lagao; chhoot gaya ho (phone band tha) to ab kar lo
        try { com.bharti.pro.web.DriveBackup.schedule(this); if (com.bharti.pro.web.DriveBackup.isOverdue(this)) com.bharti.pro.web.DriveBackup.start(this, false) } catch (_: Exception) {}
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
    if (com.bharti.pro.data.Cloud.OFFLINE) { // account / plan (sirf offline app)
        com.bharti.pro.data.Cloud.PlanNotice()
        if (com.bharti.pro.data.Cloud.locked) { com.bharti.pro.data.Cloud.Gate(); return }
    }
    AnimatedContent(user != null, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) }, label = "auth") { logged ->
        // offline: pehli baar dukaan ka naam / pata / GST / logo poochho ("Baad me" = is baar ke liye chhodo)
        var later by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        if (!logged) com.bharti.pro.data.Cloud.Login()
        else if (com.bharti.pro.data.Shop.missing && !later && !Repo.isSalesman) com.bharti.pro.data.Cloud.ShopInfo(true) { later = true }
        else AppShell()
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

// Aapki website ki neeche wali patti jaisi: Home, Sales, Order, Girvi, Menu
// v99: Settings me chuni hui patti (BarPrefs.kt), Menu hamesha aakhir me
private val tabs: List<Tab> get() = com.bharti.pro.ui.screens.BarPrefs.pages.value.mapNotNull { r -> com.bharti.pro.ui.screens.BarPrefs.page(r)?.let { Tab(it.route, it.label, it.icon) } } +
    Tab("menu", "Menu", Icons.Rounded.Menu)

@Composable
private fun AppShell() {
    val ctl = rememberNavController()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember { com.bharti.pro.ui.screens.BarPrefs.load(ctx); 0 } // v99
    val nav = androidx.compose.runtime.remember(ctl) { Nav(ctl, ctx) }
    val entry by ctl.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // v114: patti ka pehla page hi app ka asli pehla page (Back usi par laata hai, usse Back = app band). Pehle Home hamesha neeche rehta tha,
    // isliye Back se nikalne ke baad app dobara kholne par Dashboard dikhta tha.
    var start by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(com.bharti.pro.ui.screens.BarPrefs.startRoute()) }
    val showBar = route == "home" || route == "quick" || route == "newbill" && !com.bharti.pro.ui.screens.BarHide.off || tabs.any { it.route == route } // v100: Home par patti hamesha (Home chuna ho ya nahi)
    val barPad = PaddingValues(bottom = com.bharti.pro.ui.screens.barHeight() + androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    var menuOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var askLogout by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val toTab: (String) -> Unit = { r ->
        ctl.navigate(r) {
            // v164: Menu se khula page (jaise Quick Book) patti ke tab ke saath yaad na rahe, warna wahi tab dabane par wo page khulta tha
            popUpTo(ctl.graph.findStartDestination().id) { saveState = route == "home" || route == "newbill" || tabs.any { it.route == route } }
            launchSingleTop = true; restoreState = true
        }
    }
    // v90: Sales dabate hi pehle Naya Bill; History swipe se (SwipeTabs.kt)
    val goTab: (String) -> Unit = { r ->
        // v122: bill me maal bhara ho to patti se bhi bahar na jaye (swipe jaisa hi), warna bhara hua bill kho jata
        if (route == "newbill" && com.bharti.pro.ui.screens.SwipeTabs.block)
            android.widget.Toast.makeText(ctx, "Bill me maal bhara hai. Pehle bill save karo ya maal hatao.", android.widget.Toast.LENGTH_SHORT).show()
        else if (r == "menu") menuOpen = true
        else toTab(if (r == "sales") "newbill" else r)
    }
    val swipeOk = !menuOpen && route in com.bharti.pro.ui.screens.SwipeTabs.order
    // Settings me pehla page badla ho to app peeche jaate hi lago (Settings me rehte hue page na uchhle)
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        val want = com.bharti.pro.ui.screens.BarPrefs.startRoute()
        if (want != start && (route == "home" || route == "settings" || tabs.any { it.route == route })) start = want
    }

    Box(Modifier.fillMaxSize().background(C.Bg).nestedScroll(com.bharti.pro.ui.screens.BarHide.scroll).swipeTabs(swipeOk, route) { dir ->
        if (route == "newbill" && com.bharti.pro.ui.screens.SwipeTabs.block)
            android.widget.Toast.makeText(ctx, "Bill me maal bhara hai. Pehle bill save karo ya maal hatao.", android.widget.Toast.LENGTH_SHORT).show()
        else com.bharti.pro.ui.screens.SwipeTabs.target(route, dir)?.let(toTab)
    }) {
        NavHost(
            ctl, startDestination = start,
            enterTransition = { fadeIn(tween(240)) + slideInHorizontally(tween(300)) { it / 8 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(240)) },
            popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 8 } },
        ) {
            composable("home", enterTransition = { fadeIn(tween(200)) }) { HomeScreen(nav, barPad) }
            composable("sales", enterTransition = { fadeIn(tween(200)) }) { SalesScreen(nav, barPad) }
            composable("order", enterTransition = { fadeIn(tween(200)) }) { OrdersScreen(nav, barPad) }
            composable("loans", enterTransition = { fadeIn(tween(200)) }) { LoansScreen(nav, barPad) }
            composable("customers") { com.bharti.pro.ui.screens.BarPad("customers") { CustomersScreen(nav) } }
            composable("stock") { com.bharti.pro.ui.screens.BarPad("stock") { StockScreen(nav) } }
            composable("silverbox") { com.bharti.pro.ui.screens.SilverBoxScreen(nav) } // v102
            composable("silverlink") { com.bharti.pro.ui.screens.SilverLinkScreen(nav) }
            composable("silverhisaab") { com.bharti.pro.ui.screens.SilverHisaabScreen(nav) } // v109
            composable("newbill") { NewBillScreen(nav) }
            composable("neworder") { com.bharti.pro.ui.screens.NewOrderScreen(nav) }
            composable("editorder/{id}") { com.bharti.pro.ui.screens.NewOrderScreen(nav, Uri.decode(it.arguments?.getString("id") ?: "")) }
            composable("newpurchase") { com.bharti.pro.ui.screens.NewPurchaseScreen(nav) }
            composable("purchaseslip") { com.bharti.pro.ui.screens.PurchaseSlipScreen(nav) }
            composable("kailine") { com.bharti.pro.ui.screens.KaiLineScreen(nav) } // v112
            composable("billformat") { com.bharti.pro.ui.screens.BillFormatScreen(nav) }
            if (com.bharti.pro.data.Cloud.OFFLINE) composable("shopinfo") { com.bharti.pro.data.Cloud.ShopInfo(false, nav::back) }
            composable("custkhata") { com.bharti.pro.ui.screens.CustKhataScreen(nav) }
            composable("merchantkhata/{id}") { b -> com.bharti.pro.ui.screens.MerchantKhataScreen(nav, b.arguments?.getString("id") ?: "") }
            composable("editpurchase/{id}") { com.bharti.pro.ui.screens.NewPurchaseScreen(nav, it.arguments?.getString("id")) }
            composable("merchants") { com.bharti.pro.ui.screens.MerchantsScreen(nav) }
            composable("merchant/{id}") { com.bharti.pro.ui.screens.MerchantDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("oldmetal") { com.bharti.pro.ui.screens.OldMetalScreen(nav) }
            composable("schemes") { com.bharti.pro.ui.screens.SchemesScreen(nav) }
            composable("staff") { com.bharti.pro.ui.screens.StaffScreen(nav) }
            composable("kaam") { com.bharti.pro.ui.screens.KaamScreen(nav) }
            composable("dues") { com.bharti.pro.ui.screens.DuesScreen(nav) }
            composable("cashbook") { com.bharti.pro.ui.screens.BarPad("cashbook") { com.bharti.pro.ui.screens.CashbookScreen(nav) } }
            composable("jangad") { com.bharti.pro.ui.screens.JangadScreen(nav) }
            composable("purchases") { com.bharti.pro.ui.screens.PurchasesScreen(nav) }
            composable("reports") { com.bharti.pro.ui.screens.ReportsScreen(nav) }
            composable("daybook") { com.bharti.pro.ui.screens.DaybookScreen(nav) }
            composable("quick") { com.bharti.pro.ui.screens.BarPad("quick") { com.bharti.pro.ui.screens.QuickScreen(nav) } }
            composable("settings") { com.bharti.pro.ui.screens.SettingsScreen(nav) }
            composable("huid") { com.bharti.pro.ui.screens.HuidScreen(nav) }
            composable("stockphoto") { com.bharti.pro.ui.screens.StockPhotoScreen(nav) }
            composable("stockphoto/{q}") { com.bharti.pro.ui.screens.StockPhotoScreen(nav, it.arguments?.getString("q") ?: "") }
            composable("atki") { com.bharti.pro.ui.screens.AtkiScreen(nav) }
            composable("stockledger") { com.bharti.pro.ui.screens.StockLedgerScreen(nav) }
            composable("ratecut") { com.bharti.pro.ui.screens.RateCutScreen(nav) }
            composable("repairs") { com.bharti.pro.ui.screens.BarPad("repairs") { OrdersScreen(nav, PaddingValues(bottom = 16.dp), repairOnly = true) } }
            composable("passbook") { PassbookScreen(nav) }
            composable("customer/{id}") { CustomerDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("sale/{id}") { SaleDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("billprint/{id}") { com.bharti.pro.ui.screens.BillPrintScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("loan/{id}") { LoanDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("girvi/{key}") { CustomerLoansScreen(nav, Uri.decode(it.arguments?.getString("key") ?: "")) }
        }

        // v121: do chhote tab + patli patti. pointerInput = patti ki khaali jagah ka tap peeche na jaye
        androidx.compose.runtime.LaunchedEffect(route) { com.bharti.pro.ui.screens.BarHide.show() }
        if (showBar) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (!Repo.isSalesman && route != "newbill") MoneyBar(nav) { toTab("loans") }
            Column(Modifier.fillMaxWidth().background(C.Card).pointerInput(Unit) {}) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(C.Stroke))
                BottomBar(if (menuOpen) "menu" else route, goTab)
            }
        }

        // Sidebar: website jaisa daayein (right) se khulta hai
        androidx.activity.compose.BackHandler(menuOpen) { menuOpen = false }
        androidx.compose.animation.AnimatedVisibility(menuOpen, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).press { menuOpen = false })
        }
        androidx.compose.animation.AnimatedVisibility(
            menuOpen, modifier = Modifier.align(Alignment.CenterEnd),
            enter = androidx.compose.animation.slideInHorizontally(tween(260)) { it },
            exit = androidx.compose.animation.slideOutHorizontally(tween(220)) { it },
        ) {
            Box(Modifier.shadow(16.dp)) {
                SideMenu(route, onPick = { m ->
                    menuOpen = false
                    when {
                        m.route != null && (m.route == "home" || m.route in com.bharti.pro.ui.screens.BarPrefs.pages.value) -> goTab(m.route)
                        m.route != null -> nav.go(m.route)
                        else -> nav.web(m.page)
                    }
                }, onLogout = { menuOpen = false; askLogout = true })
            }
        }
        if (askLogout) androidx.compose.material3.AlertDialog(
            onDismissRequest = { askLogout = false },
            confirmButton = { androidx.compose.material3.TextButton({ askLogout = false; Repo.logout() }) { Text("Logout", color = C.Red) } },
            dismissButton = { androidx.compose.material3.TextButton({ askLogout = false }) { Text("Nahi", color = C.Text2) } },
            title = { Text("Logout karein?") }, text = { Text("Dobara kholne par password daalna hoga.") },
            containerColor = C.Card,
        )
    }
}

/** v121: patli safed patti, chhota naam */
@Composable
private fun BottomBar(route: String?, onTab: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp).height(50.dp), verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { t ->
            val on = route == t.route || t.route == "sales" && route == "newbill"
            Column(
                Modifier.weight(1f).height(50.dp).press { if (!on) onTab(t.route) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) C.GoldLight.copy(alpha = 0.55f) else Color.Transparent).padding(horizontal = 12.dp, vertical = 2.dp)) {
                    Icon(t.icon, t.label, tint = if (on) C.Ink else C.Text2, modifier = Modifier.size(20.dp))
                }
                Text(tr(if (t.route == "quick") "Quick" else t.label), color = if (on) C.Ink else C.Text2, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 12.sp, letterSpacing = 0.sp),
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)
            }
        }
    }
}
