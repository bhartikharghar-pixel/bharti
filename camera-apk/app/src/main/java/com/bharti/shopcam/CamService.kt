package com.bharti.shopcam

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import java.io.File
import java.util.ArrayDeque

/**
 * Camera hamesha chalta hai par save kuch nahi karta -
 * sirf aakhri kuch second chhote tukdo me rakhta hai (ghoomta buffer).
 * Entry aate hi pehle ke tukde + aage ke tukde jodkar ek clip bana deta hai.
 */
class CamService : LifecycleService() {

    companion object {
        const val CH = "shopcam"
        const val NOTIF_ID = 42
        const val ACTION_TRIGGER = "com.bharti.shopcam.TRIGGER"
        const val EXTRA_BILL = "bill"
        const val EXTRA_REASON = "reason"
        @Volatile var running = false
        @Volatile var lastClip: String = ""
        @Volatile var clipsMade = 0
        @Volatile var status = "band"

        fun start(c: Context) {
            val i = Intent(c, CamService::class.java)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }
        fun stop(c: Context) = c.stopService(Intent(c, CamService::class.java))
        fun trigger(c: Context, reason: String, bill: String?) {
            val i = Intent(c, CamService::class.java).setAction(ACTION_TRIGGER)
                .putExtra(EXTRA_REASON, reason).putExtra(EXTRA_BILL, bill ?: "")
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var capture: VideoCapture<Recorder>? = null
    private var rec: Recording? = null
    private var curFile: File? = null
    private val ready = ArrayDeque<File>()        // poore ho chuke tukde (naye aakhir me)
    private var segRunning = false
    private var server: LanServer? = null

    // entry ke baad kitne tukde aur chahiye
    private var pendingAfter = 0
    private var pendingBefore: List<File> = emptyList()
    private var pendingReason = ""
    private var pendingBill = ""

    private val keepSegs: Int get() = (Prefs.BEFORE_SEC / Prefs.SEG_SEC) + 2

    override fun onCreate() {
        super.onCreate()
        notifChannel()
        startForegroundSafe("Camera chalu ho raha hai…")
        Clips.segDir(this).listFiles()?.forEach { it.delete() }
        startCamera()
        server = LanServer(this).also { it.start() }
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_TRIGGER) {
            onTrigger(intent.getStringExtra(EXTRA_REASON) ?: "app",
                      intent.getStringExtra(EXTRA_BILL) ?: "")
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false; status = "band"
        try { rec?.stop() } catch (e: Exception) {}
        try { server?.stop() } catch (e: Exception) {}
        super.onDestroy()
    }

    // ---------- camera ----------

    private fun qualityOf(): Quality = when (Prefs.quality(this)) {
        "UHD" -> Quality.UHD
        "FHD" -> Quality.FHD
        "HD"  -> Quality.HD
        else  -> Quality.SD
    }

    private fun startCamera() {
        val fut = ProcessCameraProvider.getInstance(this)
        fut.addListener({
            try {
                val provider = fut.get()
                // phone jo na jhel sake to apne aap neeche wali quality
                val qs = QualitySelector.fromOrderedList(
                    listOf(qualityOf(), Quality.FHD, Quality.HD, Quality.SD)
                )
                val recorder = Recorder.Builder().setQualitySelector(qs).build()
                val vc = VideoCapture.withOutput(recorder)
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, vc)
                capture = vc
                status = "chalu"
                nextSegment()
            } catch (e: Exception) {
                Log.e("CamService", "camera nahi chala", e)
                status = "camera nahi chala: " + (e.message ?: "")
                note(status)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** Ek naya tukda shuru karo; SEG_SEC baad apne aap agla */
    private fun nextSegment() {
        val vc = capture ?: return
        if (segRunning) return
        val f = File(Clips.segDir(this), "seg_${System.currentTimeMillis()}.mp4")
        curFile = f
        val opts = FileOutputOptions.Builder(f).build()
        try {
            var pending = vc.output.prepareRecording(this, opts)
            if (Prefs.audio(this) &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED) {
                pending = pending.withAudioEnabled()
            }
            rec = pending.start(ContextCompat.getMainExecutor(this)) { ev ->
                if (ev is VideoRecordEvent.Finalize) {
                    segRunning = false
                    onSegmentDone(f)
                }
            }
            segRunning = true
            h.postDelayed({ try { rec?.stop() } catch (e: Exception) {} }, Prefs.SEG_SEC * 1000L)
        } catch (e: Exception) {
            Log.e("CamService", "tukda nahi bana", e)
            status = "record nahi ho raha: " + (e.message ?: "")
            h.postDelayed({ nextSegment() }, 2000)
        }
    }

    private fun onSegmentDone(f: File) {
        if (f.exists() && f.length() > 1024) {
            ready.addLast(f)
            // entry ke baad ke tukde ginna
            if (pendingAfter > 0) {
                pendingAfter--
                if (pendingAfter == 0) finishClip()
            }
            while (ready.size > keepSegs && pendingAfter == 0 && pendingBefore.isEmpty()) {
                val old = ready.pollFirst()
                old?.delete()
            }
        } else f.delete()
        if (running) nextSegment()
    }

    // ---------- entry par clip ----------

    private fun onTrigger(reason: String, bill: String) {
        if (pendingAfter > 0) return            // pehle wala clip abhi ban raha hai
        pendingBefore = ready.toList()          // jo ab tak hai = pehle ka hissa
        pendingReason = reason
        pendingBill = bill
        pendingAfter = (Prefs.AFTER_SEC / Prefs.SEG_SEC) + 1
        note("Clip ban raha hai…")
    }

    private fun finishClip() {
        val before = pendingBefore
        val all = (before + ready.toList()).distinct()
        pendingBefore = emptyList()
        val at = System.currentTimeMillis()
        val out = File(Clips.clipDir(this), "clip_${Clips.stamp(at)}.mp4")
        val reason = pendingReason; val bill = pendingBill
        Thread {
            val ok = Joiner.join(all, out)
            if (ok && out.exists()) {
                Clips.writeInfo(this, out, at, reason, bill, null)
                clipsMade++
                lastClip = out.name
                Clips.cleanup(this)
                h.post { note("Clip save: " + out.name) }
            } else {
                h.post { note("Clip nahi bana") }
            }
        }.start()
    }

    // ---------- notification ----------

    private fun notifChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CH) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CH, "Dukaan Camera", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    private fun build(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CH)
            .setContentTitle("Dukaan Camera chalu")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun startForegroundSafe(text: String) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, build(text), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else {
            startForeground(NOTIF_ID, build(text))
        }
    }

    private fun note(text: String) {
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, build(text))
        } catch (e: Exception) {}
    }
}
