package com.bharti.pro.ui.screens

import android.content.Context
import android.content.Intent
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.bharti.pro.web.WebPageActivity

const val SITE = "https://bhartikharghar-pixel.github.io/bharti/"

/** Screen badalne ka sahayak. web() = aapka website wala page, poori suvidha ke saath. */
class Nav(private val c: NavHostController, private val ctx: Context) {
    fun go(route: String) = c.navigate(route) { launchSingleTop = true }
    fun web(page: String, @Suppress("UNUSED_PARAMETER") title: String = "") {
        ctx.startActivity(Intent(ctx, WebPageActivity::class.java).putExtra(WebPageActivity.EXTRA_OPEN_URL, SITE + page))
    }
    fun back() { c.popBackStack() }
    /** v93: Bill / History tab jaisa jaana (neeche ki patti ki tarah) */
    fun tab(route: String) = c.navigate(route) {
        popUpTo(c.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true; restoreState = true
    }
}
