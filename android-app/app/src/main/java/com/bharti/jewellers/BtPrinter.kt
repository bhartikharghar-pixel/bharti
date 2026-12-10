package com.bharti.jewellers

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/**
 * Bluetooth receipt printer (jaise VEER B41) - classic Bluetooth SPP par ESC/POS bytes bhejta hai.
 * Printer pehle phone ki Bluetooth settings me pair hona chahiye.
 */
object BtPrinter {
    private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun hasPerm(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun adapter(ctx: Context): BluetoothAdapter? =
        (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    /** "ok" | "nobt" (Bluetooth hi nahi) | "off" (band hai) | "perm" (ijazat chahiye) */
    fun state(ctx: Context): String {
        val ad = adapter(ctx) ?: return "nobt"
        if (!hasPerm(ctx)) return "perm"
        return try { if (ad.isEnabled) "ok" else "off" } catch (e: SecurityException) { "perm" }
    }

    @SuppressLint("MissingPermission")
    fun paired(ctx: Context): String {
        val arr = JSONArray()
        try {
            adapter(ctx)?.bondedDevices?.forEach { d ->
                arr.put(JSONObject().put("name", d.name ?: "Device").put("address", d.address))
            }
        } catch (_: SecurityException) { }
        return arr.toString()
    }

    /** null = chhap gaya, warna galti ka sandesh */
    @SuppressLint("MissingPermission")
    fun print(ctx: Context, address: String, data: ByteArray): String? {
        val ad = adapter(ctx) ?: return "Is phone me Bluetooth nahi hai"
        if (!hasPerm(ctx)) return "Bluetooth ki permission nahi hai"
        if (!ad.isEnabled) return "Bluetooth band hai - chalu karo"
        val dev = try { ad.getRemoteDevice(address) } catch (e: IllegalArgumentException) { return "Printer ka pata galat hai" }
        try { ad.cancelDiscovery() } catch (_: Exception) { }
        var sock: BluetoothSocket? = null
        return try {
            sock = connect(dev)
            val out = sock.outputStream
            var i = 0
            // Dheere-dheere bhejo taaki chhote printer ka buffer na bhare
            while (i < data.size) {
                val n = minOf(256, data.size - i)
                out.write(data, i, n)
                out.flush()
                i += n
                Thread.sleep(18)
            }
            Thread.sleep(700)
            null
        } catch (e: Exception) {
            "Printer se nahi juda (${e.message ?: "error"}). Printer chalu karke paas rakho."
        } finally {
            try { sock?.close() } catch (_: Exception) { }
        }
    }

    @SuppressLint("MissingPermission")
    private fun connect(dev: BluetoothDevice): BluetoothSocket {
        val makers: List<() -> BluetoothSocket> = listOf(
            { dev.createRfcommSocketToServiceRecord(SPP) },
            { dev.createInsecureRfcommSocketToServiceRecord(SPP) },
            { dev.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(dev, 1) as BluetoothSocket }
        )
        var last: Exception? = null
        for (make in makers) {
            var s: BluetoothSocket? = null
            try {
                val sk = make()
                s = sk
                sk.connect()
                return sk
            } catch (e: Exception) {
                last = e
                try { s?.close() } catch (_: Exception) { }
            }
        }
        throw last ?: IOException("connect failed")
    }
}
