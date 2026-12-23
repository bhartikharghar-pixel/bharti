package com.bharti.pro.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Camera se photo, pehle camera ki ijazat maang kar. App ke manifest me CAMERA likha hai, isliye ijazat ke bina
 * camera kholne par Android app band kar deta tha. Ab: ijazat nahi to pehle poochho, mana kiya to sirf sandesh.
 * Wapas ek function deta hai: cam() = camera kholo.
 */
@Composable
fun rememberSafeCamera(uri: Uri, onResult: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> onResult(ok) }
    fun open() {
        try { cam.launch(uri) }
        catch (e: Exception) { Toast.makeText(ctx, "Camera nahi khula: " + (e.message ?: ""), Toast.LENGTH_LONG).show(); onResult(false) }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) open()
        else {
            Toast.makeText(ctx, "Photo lene ke liye camera ki ijazat chahiye. Phone ki Settings → Apps → ${ctx.applicationInfo.loadLabel(ctx.packageManager)} → Permissions me Camera chalu karein, ya Gallery se photo chunein.", Toast.LENGTH_LONG).show()
            onResult(false)
        }
    }
    return {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open()
        else perm.launch(Manifest.permission.CAMERA)
    }
}
