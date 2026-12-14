package com.bharti.camviewer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Phone restart / app update ke baad alarm sunna apne aap shuru */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        WatchService.start(c)
    }
}
