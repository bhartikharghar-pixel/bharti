package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Handshake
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.BrandHeader
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.IconBadge
import com.bharti.pro.ui.components.ScreenBg
import com.bharti.pro.ui.components.SectionTitle
import com.bharti.pro.ui.theme.C

private data class M(val label: String, val icon: ImageVector, val tint: Color, val page: String, val route: String? = null)

/** Aapke sidebar menu jaisa - saare page. Jo native bane hain wo seedhe app me, baaki aapke website wale page. */
private val ALL = listOf(
    M("Dashboard", Icons.Rounded.Home, C.Ink, "index.html", "home"),
    M("Quick Book", Icons.Rounded.Bolt, C.Amber, "quick.html"),
    M("Sales", Icons.AutoMirrored.Rounded.ReceiptLong, C.GoldDeep, "sales.html", "sales"),
    M("Order", Icons.Rounded.RoomService, C.Blue, "orders.html", "order"),
    M("Girvi", Icons.Rounded.Savings, C.Orange, "loans.html", "loans"),
    M("Purchase", Icons.Rounded.ShoppingCart, Color(0xFF0891B2), "purchases.html"),
    M("Repair", Icons.Rounded.Build, Color(0xFF475569), "repairs.html"),
    M("Stock", Icons.Rounded.Inventory2, C.Green, "inventory.html", "stock"),
    M("HUID & Photo", Icons.Rounded.VerifiedUser, Color(0xFF059669), "huid.html"),
    M("Atki Entry", Icons.Rounded.Warning, C.Red, "atki.html"),
    M("Dues & Deposit", Icons.Rounded.CurrencyRupee, C.GoldDeep, "deposits.html"),
    M("Merchant", Icons.Rounded.LocalShipping, Color(0xFFEA580C), "merchants.html"),
    M("Customers", Icons.Rounded.People, C.Blue, "customers.html", "customers"),
    M("Jangad", Icons.Rounded.SyncAlt, C.Purple, "jangad.html"),
    M("BC Schemes", Icons.Rounded.VolunteerActivism, Color(0xFFDB2777), "schemes.html"),
    M("Old Metal", Icons.Rounded.Recycling, C.Amber, "oldgold.html"),
    M("Stock Ledger", Icons.Rounded.MenuBook, Color(0xFF0D9488), "stockledger.html"),
    M("Daybook", Icons.AutoMirrored.Rounded.MenuBook, C.Ink2, "daybook.html"),
    M("Cashbook", Icons.Rounded.AccountBalanceWallet, C.Green, "cashflow.html"),
    M("Passbook", Icons.AutoMirrored.Rounded.ReceiptLong, C.Blue, "index.html", "passbook"),
    M("Reports", Icons.Rounded.Assessment, Color(0xFF4F46E5), "reports.html"),
    M("Rate Cut", Icons.AutoMirrored.Rounded.TrendingDown, C.Red, "ratecut.html"),
    M("Staff", Icons.Rounded.Badge, Color(0xFF0369A1), "esalary.html"),
    M("Kaam", Icons.Rounded.AssignmentTurnedIn, Color(0xFF7C2D12), "kaam.html"),
    M("Settings", Icons.Rounded.Settings, C.Text2, "settings.html"),
)
private val SALESMAN = setOf("sales.html", "loans.html", "huid.html", "customers.html")

@Composable
fun MenuScreen(nav: Nav, bottomPad: PaddingValues, onTab: (String) -> Unit) {
    val list = if (Repo.isSalesman) ALL.filter { it.page in SALESMAN } else ALL
    val tabs = setOf("home", "sales", "order", "loans")
    ScreenBg {
        Column(Modifier.fillMaxSize()) {
            BrandHeader()
            LazyVerticalGrid(
                GridCells.Fixed(4),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = bottomPad.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(span = { GridItemSpan(4) }) { SectionTitle("Menu", Modifier) }
                items(list, key = { it.label }) { m ->
                    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 11.dp, horizontal = 4.dp), onClick = {
                        when {
                            m.route != null && m.route in tabs -> onTab(m.route)
                            m.route != null -> nav.go(m.route)
                            else -> nav.web(m.page)
                        }
                    }) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            IconBadge(m.icon, m.tint, 36.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(m.label, color = C.Text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Suppress("unused") private val diamond = Icons.Rounded.Diamond
