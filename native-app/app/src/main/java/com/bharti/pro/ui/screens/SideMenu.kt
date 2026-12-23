package com.bharti.pro.ui.screens

import com.bharti.pro.data.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.RoomService
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

data class MenuItem(val label: String, val icon: ImageVector, val tint: Color, val page: String, val route: String? = null)

/** Aapke website ke sidebar jaisa, usi kram (order) me */
private val GROUPS: List<Pair<String, List<MenuItem>>> = listOf(
    "ROZ KA KAAM" to listOf(
        MenuItem("Dashboard", Icons.Rounded.Home, C.Ink, "index.html", "home"),
        MenuItem("Quick Book", Icons.Rounded.Bolt, C.Amber, "quick.html", "quick"),
        MenuItem("Sales", Icons.AutoMirrored.Rounded.ReceiptLong, C.GoldDeep, "sales.html", "sales"),
        MenuItem("Order", Icons.Rounded.RoomService, C.Blue, "orders.html", "order"),
        MenuItem("Girvi", Icons.Rounded.Savings, C.Orange, "loans.html", "loans"),
        MenuItem("Purchase", Icons.Rounded.ShoppingCart, Color(0xFF0891B2), "purchases.html", "purchases"),
        MenuItem("Repair", Icons.Rounded.Build, Color(0xFF475569), "repairs.html", "repairs"),
    ),
    "STOCK" to listOf(
        MenuItem("Inventory Stock", Icons.Rounded.Inventory2, C.Green, "inventory.html", "stock"),
        MenuItem("HUID & Photo", Icons.Rounded.VerifiedUser, Color(0xFF059669), "huid.html", "huid"),
        MenuItem("Atki Entry", Icons.Rounded.Warning, C.Red, "atki.html", "atki"),
        MenuItem("Jangad (Approval)", Icons.Rounded.SyncAlt, C.Purple, "jangad.html", "jangad"),
        MenuItem("Old Metal (UR)", Icons.Rounded.Recycling, C.Amber, "oldgold.html", "oldmetal"),
        MenuItem("Stock Ledger", Icons.Rounded.MenuBook, Color(0xFF0D9488), "stockledger.html", "stockledger"),
    ),
    "PAISA & GRAHAK" to listOf(
        MenuItem("Customers", Icons.Rounded.People, C.Blue, "customers.html", "customers"),
        MenuItem("Dues & Deposit", Icons.Rounded.CurrencyRupee, C.GoldDeep, "deposits.html", "dues"),
        MenuItem("Merchant", Icons.Rounded.LocalShipping, Color(0xFFEA580C), "merchants.html", "merchants"),
        MenuItem("BC Schemes (11+1)", Icons.Rounded.VolunteerActivism, Color(0xFFDB2777), "schemes.html", "schemes"),
        MenuItem("Passbook", Icons.AutoMirrored.Rounded.ReceiptLong, C.Blue, "index.html", "passbook"),
        MenuItem("Daybook (Rojmel)", Icons.AutoMirrored.Rounded.MenuBook, C.Ink2, "daybook.html", "daybook"),
        MenuItem("Cashbook", Icons.Rounded.AccountBalanceWallet, C.Green, "cashflow.html", "cashbook"),
        MenuItem("Rate Cuts", Icons.AutoMirrored.Rounded.TrendingDown, C.Red, "ratecut.html", "ratecut"),
    ),
    "OFFICE" to listOf(
        MenuItem("Reports", Icons.Rounded.Assessment, Color(0xFF4F46E5), "reports.html", "reports"),
        MenuItem("Employees", Icons.Rounded.Badge, Color(0xFF0369A1), "esalary.html", "staff"),
        MenuItem("Kaam & Yaad", Icons.Rounded.AssignmentTurnedIn, Color(0xFF7C2D12), "kaam.html", "kaam"),
        MenuItem("Settings", Icons.Rounded.Settings, C.Text2, "settings.html", "settings"),
    ),
)
private val SALESMAN = setOf("sales.html", "loans.html", "huid.html", "customers.html")

/** v121: website ke menu-colors.css wale rang (kaale par) */
private val TINT = mapOf(
    "home" to 0xFFF26868, "quick" to 0xFF68F28F, "purchases" to 0xFFB768F2, "stock" to 0xFFF2DE68, "stockledger" to 0xFF68DEF2, "sales" to 0xFFF268B7, "order" to 0xFF8FF268,
    "jangad" to 0xFF8C8CFF, "repairs" to 0xFFF28F68, "schemes" to 0xFF68F2B7, "customers" to 0xFFDE68F2, "kaam" to 0xFFFF9F43, "loans" to 0xFFDEF268, "dues" to 0xFF68B7F2,
    "oldmetal" to 0xFFF2688F, "daybook" to 0xFF68F268, "cashbook" to 0xFFA68CFF, "reports" to 0xFFF2B768, "merchants" to 0xFF68F2DE, "ratecut" to 0xFFF268DE, "staff" to 0xFFB7F268,
    "settings" to 0xFF688FF2, "huid" to 0xFF68F2A0, "atki" to 0xFFFF6B6B, "passbook" to 0xFF68C8F2,
)

/** Side se khulne wala menu: website jaisa kaala, rangeen icon, khula page laal patti me */
@Composable
fun SideMenu(current: String?, onPick: (MenuItem) -> Unit, onLogout: () -> Unit) {
    val sm = Repo.isSalesman
    val line = Color(0xFF26262A)
    Column(Modifier.fillMaxHeight().width(262.dp).background(Color(0xFF111111))) {
        Column(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding().padding(horizontal = 16.dp, vertical = 11.dp)) {
            Text(com.bharti.pro.data.Shop.upper, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium.copy(brush = C.goldBrush, letterSpacing = 1.sp), fontWeight = FontWeight.Bold)
            Text(Repo.user.value ?: "", color = Color(0xFF9DA1AC), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.goldBrush))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            GROUPS.forEach { (title, items) ->
                val list = (if (sm) items.filter { it.page in SALESMAN } else items).filter { !com.bharti.pro.data.Cloud.OFFLINE || it.route != "atki" } // offline me kuch atakta nahi
                if (list.isNotEmpty()) {
                    Text(tr(title), color = C.Gold, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 3.dp))
                    list.forEach { m ->
                        val on = m.route != null && m.route == current
                        Row(
                            Modifier.fillMaxWidth().height(39.dp)
                                .then(if (on) Modifier.background(Brush.horizontalGradient(listOf(Color(0xFF9E1B1B), Color(0x00111111)))) else Modifier)
                                .press { onPick(m) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(4.dp).fillMaxHeight().background(if (on) Color.White else Color.Transparent))
                            Icon(m.icon, null, tint = TINT[m.route]?.let { Color(it) } ?: m.tint, modifier = Modifier.padding(start = 13.dp).size(18.dp))
                            Text(tr(m.label), color = if (on) Color.White else Color(0xFFD6D8DE), style = MaterialTheme.typography.bodyMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1, modifier = Modifier.padding(start = 13.dp))
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF0A0A0A)).navigationBarsPadding().press(onLogout).padding(horizontal = 17.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = Color(0xFFFF7B74), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(13.dp))
            Text(tr("Logout"), color = Color(0xFFFF7B74), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
