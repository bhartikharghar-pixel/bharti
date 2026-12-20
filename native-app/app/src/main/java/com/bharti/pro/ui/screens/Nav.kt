package com.bharti.pro.ui.screens

import android.net.Uri
import androidx.navigation.NavHostController

/** Screen badalne ka chhota sa sahayak */
class Nav(private val c: NavHostController) {
    fun go(route: String) = c.navigate(route) { launchSingleTop = true }
    fun web(page: String, title: String) = go("web/${Uri.encode(page)}/${Uri.encode(title)}")
    fun back() { c.popBackStack() }
}
