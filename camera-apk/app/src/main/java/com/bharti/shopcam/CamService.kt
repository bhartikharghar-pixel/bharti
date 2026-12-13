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
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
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
        @Volatile var people = 0            // abhi kitne log dikh rahe hain
        @Volatile var staff = 0
        @Volatile var customers = 0
        @Volatile var boxes: List<android.graphics.RectF> = emptyList()
        @Volatile var aiPaused = false      // live dekhte waqt kuch phone AI nahi jhel paate
        @Volatile var svc: CamService? = null
        @Volatile var aiMsg = ""
        @Volatile var voiceMsg = ""
        @Volatile var voice0: VoiceTrigger? = null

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
    private var analysis: ImageAnalysis? = null
    private val tracker = Tracker()
    private var voice: VoiceTrigger? = null
    private var lastAi = 0L
    private var emptySince = 0L
    private var emptyAlerted = false
    private var loiterAlerted = HashSet<Int>()
    private var statDay = Stats.today()
    private var provider: ProcessCameraProvider? = null
    private var previewUC: Preview? = null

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
        svc = this
        Clips.segDir(this).listFiles()?.forEach { it.delete() }
        startCamera()
        server = LanServer(this).also { it.start() }
        if (VoiceTrigger.enabled(this)) {
            voice = VoiceTrigger(this) { w ->
                voiceMsg = "suna: " + w
                h.post { onTrigger("bola: " + w, "") }
            }.also { it.start() }
            voice0 = voice
        }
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
        running = false; status = "band"; svc = null; boxes = emptyList()
        try { rec?.stop() } catch (e: Exception) {}
        try { server?.stop() } catch (e: Exception) {}
        try { voice?.stop() } catch (e: Exception) {}
        voice0 = null
        try { Vision.close() } catch (e: Exception) {}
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
                this.provider = provider
                // phone jo na jhel sake to apne aap neeche wali quality
                val qs = QualitySelector.fromOrderedList(
                    listOf(qualityOf(), Quality.FHD, Quality.HD, Quality.SD)
                )
                val recorder = Recorder.Builder().setQualitySelector(qs).build()
                val vc = VideoCapture.withOutput(recorder)
                provider.unbindAll()

                if (Prefs.aiOn(this)) {
                    Vision.init(this)
                    val an = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                    an.setAnalyzer(java.util.concurrent.Executors.newSingleThreadExecutor()) { img -> onFrame(img) }
                    analysis = an
                }
                capture = vc
                rebind()
                status = "chalu"
                nextSegment()
            } catch (e: Exception) {
                Log.e("CamService", "camera nahi chala", e)
                status = "camera nahi chala: " + (e.message ?: "")
                note(status)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** Camera ko dobara jodo: recording + AI + (jab app khuli ho to) live preview */
    private fun rebind() {
        val p = provider ?: return
        val vc = capture ?: return
        val sel = CameraSelector.DEFAULT_BACK_CAMERA
        val an = analysis
        val pv = previewUC
        try { p.unbindAll() } catch (e: Exception) {}
        aiPaused = false
        try {
            when {
                pv != null && an != null -> p.bindToLifecycle(this, sel, vc, an, pv)
                pv != null -> p.bindToLifecycle(this, sel, vc, pv)
                an != null -> p.bindToLifecycle(this, sel, vc, an)
                else -> p.bindToLifecycle(this, sel, vc)
            }
        } catch (e: Exception) {
            // Teeno ek saath na jhel paye to live dekhte waqt AI thodi der band
            try {
                if (pv != null) { aiPaused = an != null; p.bindToLifecycle(this, sel, vc, pv) }
                else p.bindToLifecycle(this, sel, vc)
            } catch (e2: Exception) {
                status = "camera nahi chala: " + (e2.message ?: "")
            }
        }
    }

    /** App khuli to live dikhao */
    fun attachPreview(sp: Preview.SurfaceProvider) {
        h.post {
            val pv = Preview.Builder().build().also { it.setSurfaceProvider(sp) }
            previewUC = pv
            rebind()
        }
    }

    fun detachPreview() {
        h.post { previewUC = null; rebind() }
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

    // ---------- AI: har second ek tasveer dekho ----------

    private fun onFrame(img: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastAi < 1000 || !Vision.ready) { img.close(); return }
            val dt = if (lastAi == 0L) 1000L else now - lastAi
            lastAi = now

            val bmp = toBitmap(img) ?: run { img.close(); return }
            val found = Vision.people(bmp)
            bmp.recycle()

            people = found.size
            val zone = Prefs.zone(this)
            CamService.boxes = found
            if (zone != null) {
                var st = 0
                for (b in found) if (zone.contains((b.left + b.right) / 2, b.bottom)) st++
                staff = st; customers = people - st
            } else { staff = 0; customers = people }
            val seen = tracker.update(found, zone, now, dt)
            aiMsg = if (zone != null) "staff " + staff + " · customer " + customers else "abhi " + people + " log"

            if (statDay != Stats.today()) { statDay = Stats.today(); tracker.reset(); loiterAlerted.clear() }
            Stats.noteHour(this, people)

            // 1) Dukaan khaali
            if (dukaanKhuli()) {
                if (people == 0) {
                    if (emptySince == 0L) emptySince = now
                    Stats.addEmpty(this, (dt / 1000).toInt())
                    val mins = (now - emptySince) / 60000
                    if (!emptyAlerted && mins >= Prefs.emptyMin(this)) {
                        emptyAlerted = true
                        alert("Dukaan khaali hai", mins.toString() + " minute se koi nahi dikha", "khaali")
                    }
                } else {
                    emptySince = 0L; emptyAlerted = false
                }
            }

            // 2) Aadmi dikhte hi clip
            if (Prefs.clipOnPerson(this) && people > 0 && pendingAfter == 0 && now - lastPersonClip > 60_000) {
                lastPersonClip = now
                h.post { onTrigger("aadmi dikha", "") }
            }

            // 3) Counter ke paas zyada der
            if (zone != null) {
                val lim = Prefs.loiterMin(this) * 60_000L
                for (p in seen) {
                    if (p.inZoneMs >= lim && p.id !in loiterAlerted) {
                        loiterAlerted.add(p.id)
                        alert("Counter par zyada der",
                            "${p.inZoneMs / 60000} minute se counter ke paas khada hai", "loiter")
                    }
                }
            }
        } catch (e: Exception) {
            aiMsg = "AI: " + (e.message ?: "")
        } finally {
            try { img.close() } catch (e: Exception) {}
        }
    }

    private fun dukaanKhuli(): Boolean {
        val hNow = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val o = Prefs.openHour(this); val c = Prefs.closeHour(this)
        return if (o <= c) hNow in o until c else (hNow >= o || hNow < c)
    }

    private fun toBitmap(img: ImageProxy): Bitmap? = try {
        val b = Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
        b.copyPixelsFromBuffer(img.planes[0].buffer)
        val rot = img.imageInfo.rotationDegrees
        // AI ke liye chhoti tasveer kaafi hai - phone par bojh kam
        val sc = 320f / maxOf(b.width, b.height)
        val m = Matrix().apply { if (rot != 0) postRotate(rot.toFloat()); postScale(sc, sc) }
        val out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        if (out !== b) b.recycle()
        out
    } catch (e: Exception) { null }

    private var lastPersonClip = 0L

    private fun alert(title: String, text: String, kind: String) {
        Stats.addAlert(this, kind)
        try {
            val n = NotificationCompat.Builder(this, CH)
                .setContentTitle(title).setContentText(text)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(this, 1,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .build()
            getSystemService(NotificationManager::class.java).notify(kind.hashCode(), n)
        } catch (e: Exception) {}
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
