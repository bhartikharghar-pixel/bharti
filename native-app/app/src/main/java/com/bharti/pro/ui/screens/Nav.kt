package com.bharti.pro.ui.screens

import android.content.Context
import android.content.Intent
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.bharti.pro.web.WebPageActivity

const val SITE = com.bharti.pro.data.Cloud.SITE

/** Screen badalne ka sahayak. web() = aapka website wala page, poori suvidha ke saath. */
class Nav(private val c: NavHostController, private val ctx: Context) {
    fun go(route: String) = c.navigate(route) { launchSingleTop = true }
    fun web(page: String, @Suppress("UNUSED_PARAMETER") title: String = "") {
        if (com.bharti.pro.data.Cloud.OFFLINE) { android.widget.Toast.makeText(ctx, "Ye website ka page hai, offline app me nahi khulta", android.widget.Toast.LENGTH_LONG).show(); return }
        ctx.startActivity(Intent(ctx, WebPageActivity::class.java).putExtra(WebPageActivity.EXTRA_OPEN_URL, SITE + page))
    }
    /** v114: pehle page (jad) par Back = app peeche; jad kabhi khaali nahi hoti (warna safed screen) */
    fun back() {
        if (c.previousBackStackEntry != null) c.popBackStack()
        else if (c.currentDestination?.route != "newbill") (ctx as? android.app.Activity)?.moveTaskToBack(true)
    }
    /** v93: Bill / History tab jaisa jaana (neeche ki patti ki tarah) */
    fun tab(route: String) = c.openTab(route, true)
}

/**
 * v165: patti ka tab. Pehla page (jad) hamesha neeche rehta hai, isliye us par jaana = upar ke page hatao. Pehle use bhi "yaad rakha page" se kholte the:
 * Quick Book / Home ke andar se nav.go("order") se khula Order usi ke naam yaad rehta, aur Quick dabane par dobara Order hi khulta (page nahi badalta tha).
 */
fun NavHostController.openTab(route: String, save: Boolean) {
    val root = graph.findStartDestination()
    if (route == root.route && popBackStack(route, inclusive = false, saveState = save)) return
    navigate(route) {
        popUpTo(root.id) { saveState = save }
        launchSingleTop = true; restoreState = true
    }
}
