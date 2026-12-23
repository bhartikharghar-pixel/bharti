package com.bharti.pro.web

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * TSC label printer (jaise TE244 / TTP-244) phone se USB OTG cable par.
 * Printer ki apni bhasha TSPL me seedha bytes bhejte hain — koi app / driver nahi chahiye.
 */
object TscUsb {
    private const val ACTION = "com.bharti.pro.TSC_USB_PERMISSION"
    private const val TSC_VENDOR = 0x1203

    private fun um(ctx: Context) = ctx.getSystemService(Context.USB_SERVICE) as UsbManager

    /** pehle TSC, warna koi bhi USB printer */
    fun find(ctx: Context): UsbDevice? {
        val all = um(ctx).deviceList.values
        return all.firstOrNull { it.vendorId == TSC_VENDOR }
            ?: all.firstOrNull { d -> (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_PRINTER } }
    }

    suspend fun askPerm(ctx: Context, d: UsbDevice): Boolean {
        val m = um(ctx)
        if (m.hasPermission(d)) return true
        return suspendCancellableCoroutine { cont ->
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    if (i.action != ACTION) return
                    try { ctx.unregisterReceiver(this) } catch (_: Exception) {}
                    if (cont.isActive) cont.resume(i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) || m.hasPermission(d))
                }
            }
            ContextCompat.registerReceiver(ctx, r, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
            cont.invokeOnCancellation { try { ctx.unregisterReceiver(r) } catch (_: Exception) {} }
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            m.requestPermission(d, PendingIntent.getBroadcast(ctx, 7, Intent(ACTION).setPackage(ctx.packageName), flags))
        }
    }

    /** null = chala gaya, warna galti ka sandesh */
    fun send(ctx: Context, d: UsbDevice, data: ByteArray): String? {
        val m = um(ctx)
        for (k in 0 until d.interfaceCount) {
            val itf = d.getInterface(k)
            val ep = (0 until itf.endpointCount).map { itf.getEndpoint(it) }
                .firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == UsbConstants.USB_DIR_OUT } ?: continue
            val c = m.openDevice(d) ?: return "Printer khul nahi paaya"
            try {
                if (!c.claimInterface(itf, true)) return "Printer se jud nahi paaye"
                var off = 0
                while (off < data.size) {
                    val n = Math.min(16384, data.size - off)
                    val w = c.bulkTransfer(ep, data, off, n, 5000)
                    if (w <= 0) return "Printer ne data nahi liya"
                    off += w
                }
                c.releaseInterface(itf)
                return null
            } finally { c.close() }
        }
        return "Ye printer USB se data nahi leta"
    }

    private fun q(s: String) = "\"" + s.replace("\"", "\\[\"]") + "\""

    /**
     * inventory.html autoPrint jaisa tag (55 x 10 mm): baayein BHARTI JEW. / GW / NW / purity, daayein category / barcode / code.
     * 203 dpi = 8 dot per mm. flip = tag ulta chhape to 180° ghumao.
     */
    fun tspl(tags: List<Tag>, flip: Boolean, shiftMm: Int = 0): ByteArray {
        val sb = StringBuilder()
        sb.append("SIZE 55 mm, 10 mm\r\n")
        sb.append("DIRECTION ${if (flip) 0 else 1}\r\n")
        sb.append("REFERENCE 0,0\r\n")
        val x0 = 88 + shiftMm * 8       // website: padding-left 11mm
        val x1 = 224 + shiftMm * 8      // daayan aadha 27.5mm se
        tags.forEach { t ->
            sb.append("CLS\r\n")
            sb.append("TEXT $x0,6,\"1\",0,1,1,${q(com.bharti.pro.data.Shop.tag)}\r\n")
            sb.append("TEXT $x0,24,\"1\",0,1,1,${q("GW: ${t.gross}g")}\r\n")
            sb.append("TEXT $x0,42,\"1\",0,1,1,${q("NW: ${t.net}g")}\r\n")
            sb.append("TEXT $x0,60,\"1\",0,1,1,${q(t.purity)}\r\n")
            sb.append("TEXT $x1,4,\"1\",0,1,1,${q(t.category)}\r\n")
            sb.append("BARCODE $x1,20,\"128\",34,0,0,1,2,${q(t.barcode)}\r\n")
            sb.append("TEXT $x1,60,\"1\",0,1,1,${q(t.barcode)}\r\n")
            sb.append("PRINT 1,1\r\n")
        }
        return sb.toString().toByteArray(Charsets.US_ASCII)
    }

    data class Tag(val gross: String, val net: String, val purity: String, val category: String, val barcode: String)
}
