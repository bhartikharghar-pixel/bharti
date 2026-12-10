package com.bharti.jewellers

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * WhatsApp ka message likha hua khulte hi "Send" khud dabata hai, phir wapas Bharti app le aata hai.
 * Sirf tab kaam karta hai jab app ne arm() kiya ho (customer ko message bhejne ka button dabane ke baad 20 second tak).
 * Phone me Settings -> Accessibility -> Bharti Jewellers (WhatsApp auto send) ON karna padta hai.
 */
class WaAutoSendService : AccessibilityService() {

    companion object {
        @Volatile private var armedAt = 0L
        private const val ARM_MS = 20_000L

        fun arm() { armedAt = System.currentTimeMillis() }
        private fun isArmed() = System.currentTimeMillis() - armedAt in 0..ARM_MS
        private fun disarm() { armedAt = 0L }

        private val SEND_IDS = listOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send")
        private val SEND_DESC = listOf("send", "भेजें", "भेजे")
    }

    private val handler = Handler(Looper.getMainLooper())
    private var clicking = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || clicking || !isArmed()) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val root = rootInActiveWindow ?: return
        val btn = findSend(root) ?: return
        clicking = true
        // Thoda ruk kar dabao taaki message box poora bhar jaye
        handler.postDelayed({
            try {
                if (isArmed()) {
                    val fresh = rootInActiveWindow?.let { findSend(it) } ?: btn
                    if (fresh.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        disarm()
                        handler.postDelayed({ backToApp() }, 1200)
                    }
                }
            } catch (_: Exception) {
            } finally {
                clicking = false
            }
        }, 700)
    }

    private fun findSend(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        for (id in SEND_IDS) {
            val list = root.findAccessibilityNodeInfosByViewId(id)
            if (!list.isNullOrEmpty()) return list[0]
        }
        return scan(root)
    }

    private fun scan(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val d = n.contentDescription?.toString()?.trim()?.lowercase()
        if (d != null && SEND_DESC.contains(d) && n.isClickable) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            val r = scan(c)
            if (r != null) return r
        }
        return null
    }

    private fun backToApp() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        } catch (_: Exception) {
        }
    }

    override fun onInterrupt() {}
}
