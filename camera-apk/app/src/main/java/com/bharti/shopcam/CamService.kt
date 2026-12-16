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
        @Volatile var frame: Bitmap? = null      // jo AI dekh rahi hai, wahi screen par
        @Volatile var aiMsg = ""
        @Volatile var voiceMsg = ""
        @Volatile var voice0: VoiceTrigger? = null
        @Volatile var lensMsg = ""
        /** Viewer app se kitne log abhi live dekh rahe hain */
        val viewers = java.util.concurrent.atomic.AtomicInteger(0)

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
    @Volatile private var live = false
    private var lastShown = 0L
    private val segStart = java.util.concurrent.ConcurrentHashMap<String, Long>()   // tukda -> asli shuru (nanoTime)
    private var trigPic: Bitmap? = null
    private var guard: Guard? = null
    private var talk: Talk? = null
    private var galla: Galla? = null                  // entry ke pal ki tasveer (Telegram + clip ki photo)

    // ---- CP Plus DVR (phone camera ki jagah) ----
    @Volatile private var dvr: Dvr? = null
    @Volatile private var dvrOn = false
    private var dvrTick: Thread? = null
    private val readyX = HashMap<Int, ArrayDeque<File>>()       // dusre camera (CAM2…) ke tukde
    private var pendingBeforeX: Map<Int, List<File>> = emptyMap()
    private var trigAt = 0L
    private var dvrDownAlerted = false
    private var dvrSince = 0L
    @Volatile private var curEvery = 1000L
    // Phone + DVR saath: phone ki taaza tasveer (DVR tick isse jodta hai)
    @Volatile private var dvrBoth = false
    @Volatile private var phoneLatest: Bitmap? = null
    @Volatile private var phoneAt = 0L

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
        guard = Guard(this) { kind, text -> onGuard(kind, text) }
        galla = Galla(this) { w -> h.post { onTrigger(w.lowercase() + " khula", "") } }
        reloadAudio()
        running = true
        Prefs.sp(this).edit().putBoolean("autoStart", true).apply()
        h.postDelayed(lensTick, 60_000)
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
        h.removeCallbacks(lensTick)
        stopDvr()
        try { rec?.stop() } catch (e: Exception) {}
        try { server?.stop() } catch (e: Exception) {}
        try { voice?.stop() } catch (e: Exception) {}
        try { talk?.stop() } catch (e: Exception) {}
        voice0 = null
        try { AudioHub.stop() } catch (e: Exception) {}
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
        if (Prefs.isDvr(this)) { startDvr(false); return }
        if (dvr != null) { stopDvr(); clearBuffers() }
        if (Prefs.isBoth(this)) startDvr(true)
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

                if (Prefs.aiOn(this)) Vision.init(this)
                run {
                    val an = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                    an.setAnalyzer(java.util.concurrent.Executors.newSingleThreadExecutor()) { img -> onFrame(img) }
                    analysis = an
                }
                capture = vc
                val wide = wantWide()
                wideNow = wide
                val alt = if (wide) widestBack(provider) else null
                val sel = if (alt != null) CameraSelector.Builder().addCameraFilter { l -> l.filter { it == alt } }.build()
                          else CameraSelector.DEFAULT_BACK_CAMERA
                var altOk = alt != null
                val cam = try { provider.bindToLifecycle(this, sel, vc, analysis!!) }
                          catch (e: Exception) {
                              altOk = false
                              // alag wala lens is quality par nahi chala - normal par wapas
                              provider.unbindAll()
                              provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, vc, analysis!!)
                          }
                if (!wide) lensMsg = "Normal (1x)"
                else if (altOk) lensMsg = "✅ Wide lens chalu (alag camera)"
                else {
                    // kai phone ek hi "camera" me 0.6x zoom dete hain
                    h.postDelayed({
                        try {
                            val zmin = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
                            if (zmin < 0.99f) {
                                cam.cameraControl.setZoomRatio(zmin)
                                lensMsg = "✅ Wide chalu (" + String.format(java.util.Locale.US, "%.1f", zmin) + "x)"
                            } else lensMsg = "❌ Is phone me wide lens apps ko nahi milta — Normal chal raha hai"
                        } catch (e: Exception) { lensMsg = "❌ Wide nahi laga: " + (e.message ?: "") }
                    }, 1500)
                }
                status = "chalu"
                nextSegment()
            } catch (e: Exception) {
                Log.e("CamService", "camera nahi chala", e)
                status = "camera nahi chala: " + (e.message ?: "")
                note(status)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** Mic wale kaam (clip ki awaaz, shabd sunna, baatein) - settings badalne par bina service roke */
    fun reloadAudio() {
        // mic ka ek hi malik - clip ki awaaz aur shabd dono isi se
        val need = Prefs.audio(this) || VoiceTrigger.enabled(this) || Prefs.talkOn(this)
        if (need && AudioHub.allowed(this)) AudioHub.start(this)
        // baatein
        try { talk?.stop() } catch (e: Exception) {}
        talk = null
        if (Prefs.talkOn(this)) {
            if (AudioHub.running) talk = Talk(this) { dukaanKhuli() && guard?.nightNow() != true }.also { it.start() }
            else Talk.msg = "mic nahi chala: " + AudioHub.err
        } else Talk.msg = ""
        // shabd sunna
        if (VoiceTrigger.enabled(this)) {
            if (voice == null) {
                voice = VoiceTrigger(this) { w ->
                    voiceMsg = "suna: " + w
                    h.post { onTrigger("bola: " + w, "") }
                }.also { it.start() }
                voice0 = voice
            }
        } else {
            try { voice?.stop() } catch (e: Exception) {}
            voice = null; voice0 = null
        }
        if (!need) try { AudioHub.stop() } catch (e: Exception) {}
    }

    /** Viewer se setting badli: "camera" = dobara bind (lens/quality/AI), "audio" = mic wale kaam */
    fun reload(what: String) {
        h.post {
            try {
                if (what == "camera") { lensMsg = "badal raha hai…"; startCamera() }
                if (what == "audio") reloadAudio()
            } catch (e: Exception) { Log.w("CamService", "reload", e) }
        }
    }

    /** Test clip / Viewer se */
    fun triggerNow(reason: String) { h.post { onTrigger(reason, "") } }

    // ---------- lens (0.6x wide) ----------

    private var wideNow = false

    private fun wantWide(): Boolean = when (Prefs.lens(this)) {
        "wide" -> true
        "auto" -> guard?.nightNow() != true       // raat me normal - andhere me wide kamzor
        else -> false
    }

    /** Peeche ke camera me sabse chauda (sabse chhoti focal length) - agar default se alag ho */
    @androidx.annotation.OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
    private fun widestBack(p: ProcessCameraProvider): androidx.camera.core.CameraInfo? = try {
        fun focal(i: androidx.camera.core.CameraInfo): Float =
            androidx.camera.camera2.interop.Camera2CameraInfo.from(i)
                .getCameraCharacteristic(android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.minOrNull() ?: 99f
        val backs = p.availableCameraInfos.filter { it.lensFacing == CameraSelector.LENS_FACING_BACK }
        val def = CameraSelector.DEFAULT_BACK_CAMERA.filter(backs).firstOrNull()
        val best = backs.minByOrNull { focal(it) }
        if (best != null && def != null && best != def && focal(best) < focal(def) - 0.3f) best else null
    } catch (e: Exception) { null }

    /** "Apne aap" me din/raat badalne par lens badlo */
    private val lensTick = object : Runnable {
        override fun run() {
            if (!running) return
            if (!Prefs.isDvr(this@CamService) && Prefs.lens(this@CamService) == "auto" && wantWide() != wideNow) {
                lensMsg = "Lens badal raha hai…"
                startCamera()
            }
            h.postDelayed(this, 60_000)
        }
    }

    /** App khuli hai ya nahi - khuli ho to har frame dikhate hain */
    fun setLive(on: Boolean) { live = on }

    /** Ek naya tukda shuru karo; SEG_SEC baad apne aap agla */
    private fun nextSegment() {
        val vc = capture ?: return
        if (segRunning) return
        val f = File(Clips.segDir(this), "seg_${System.currentTimeMillis()}.mp4")
        curFile = f
        val opts = FileOutputOptions.Builder(f).build()
        try {
            // video me awaaz NAHI - awaaz AudioHub se lagataar aati hai, clip banate waqt judti hai
            val pending = vc.output.prepareRecording(this, opts)
            segStart[f.name] = System.nanoTime()
            rec = pending.start(ContextCompat.getMainExecutor(this)) { ev ->
                if (ev is VideoRecordEvent.Start) segStart[f.name] = System.nanoTime()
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
                if (old != null) { segStart.remove(old.name); old.delete() }
            }
        } else f.delete()
        if (running) nextSegment()
    }

    // ---------- AI: har second ek tasveer dekho ----------

    /** Is pal tasveer chahiye? (AI, live, pehra, galla) - na chahiye to null */
    private class Need(val ai: Boolean, val show: Boolean, val side: Float)

    private fun need(now: Long): Need? {
        val wantAi = Prefs.aiOn(this) && Vision.ready && now - lastAi >= 1000
        // app khuli ho to ~8 frame/sec, warna second me ek (Telegram aur clip ki photo ke liye)
        val watching = viewers.get() > 0
        val g = guard
        val gFast = g != null && g.fast()
        val gW = galla?.wanted() ?: 0L
        var every = if (watching) 90L else if (live) 120L else if (gFast) 500L else 1000L
        if (gW > 0L && gW < every) every = gW
        curEvery = every
        val wantShow = now - lastShown >= every
        if (!wantAi && !wantShow) return null
        return Need(wantAi, wantShow, if (watching) 960f else 640f)
    }

    private fun onFrame(img: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (dvrBoth) {
                // tasveer DVR wali tick banati hai; yahan sirf phone ki taaza tasveer rakho
                val every = minOf(curEvery, 1000L)
                if (now - phoneAt >= every) {
                    phoneAt = now
                    // purani recycle nahi karte - tick abhi use kar raha ho sakta hai
                    phoneLatest = toBitmap(img, if (viewers.get() > 0) 960f else 640f)
                }
                return
            }
            val n = need(now) ?: return
            val bmp = toBitmap(img, n.side) ?: return
            useBitmap(bmp, now, n)
        } catch (e: Exception) {
            aiMsg = "AI: " + (e.message ?: "")
        } finally {
            try { img.close() } catch (e: Exception) {}
        }
    }

    /** Tasveer (phone ya DVR ki) se saare kaam. bmp yahin recycle hoti hai. */
    private fun useBitmap(bmp: Bitmap, now: Long, n: Need) {
        try {
            val wantAi = n.ai; val wantShow = n.show
            val g = guard
            val gFast = g != null && g.fast()
            val gl = galla
            val gW = gl?.wanted() ?: 0L

            if (wantShow) {
                lastShown = now
                // purana recycle nahi karte - screen ya Telegram abhi use kar rahe ho sakte hain
                frame = bmp.copy(Bitmap.Config.ARGB_8888, false)
            }
            if (gl != null && gW > 0L) { try { gl.step(bmp) } catch (e: Exception) {} }
            if (!wantAi) {
                if (g != null && (gFast || now - lastGuard >= 1000)) { lastGuard = now; try { g.step(bmp, -1) } catch (e: Exception) {} }
                bmp.recycle(); return
            }

            val dt = if (lastAi == 0L) 1000L else now - lastAi
            lastAi = now
            val found = Vision.people(bmp)
            if (g != null) { lastGuard = now; try { g.step(bmp, found.size) } catch (e: Exception) {} }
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
                    if (p.outZoneMs >= lim && p.id !in loiterAlerted) {
                        loiterAlerted.add(p.id)
                        alert("Customer zyada der se",
                            "Counter ke bahar ek customer ${p.outZoneMs / 60000} minute se hai", "loiter")
                    }
                }
            }
        } catch (e: Exception) {
            aiMsg = "AI: " + (e.message ?: "")
            try { if (!bmp.isRecycled) bmp.recycle() } catch (x: Exception) {}
        }
    }

    private fun dukaanKhuli(): Boolean {
        val hNow = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val o = Prefs.openHour(this); val c = Prefs.closeHour(this)
        return if (o <= c) hNow in o until c else (hNow >= o || hNow < c)
    }

    private fun toBitmap(img: ImageProxy, maxSide: Float = 640f): Bitmap? = try {
        val b = Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
        b.copyPixelsFromBuffer(img.planes[0].buffer)
        val rot = img.imageInfo.rotationDegrees
        // AI ke liye chhoti tasveer kaafi hai - phone par bojh kam
        // viewer dekh raha ho to thodi badi (960), warna 640
        val sc = minOf(1f, maxSide / maxOf(b.width, b.height))
        val m = Matrix().apply { if (rot != 0) postRotate(rot.toFloat()); postScale(sc, sc) }
        val out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        if (out !== b) b.recycle()
        out
    } catch (e: Exception) { null }

    private var lastPersonClip = 0L
    private var lastGuard = 0L

    /** Pehredaar ki khabar: Telegram + ghar wala Viewer phone (Firebase) + clip */
    private fun onGuard(kind: String, text: String) {
        val pic = frame
        val full = text + "\n" + Prefs.camName(this)
        if (kind == "alarm") {
            h.post { onTrigger("pehra alarm", "") }
            alert("🚨 Raat me halchal", text, "pehra")      // notification + Telegram photo
        }
        Thread {
            try { Remote.push(this, kind, text, pic) } catch (e: Exception) {}
            if (kind != "alarm" && Tg.on(this)) {
                try { if (kind == "arm") Tg.text(this, full) else Tg.photo(this, full, pic) } catch (e: Exception) {}
            }
        }.start()
    }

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
        // Telegram par bhi - malik ke phone tak, kahin se bhi
        if (Tg.on(this)) {
            val pic = frame
            val when_ = java.text.SimpleDateFormat("dd/MM  hh:mm a", java.util.Locale.US)
                .format(java.util.Date())
            Thread {
                try {
                    Tg.photo(this, "⚠️ " + title + "\n" + text + "\n" + when_ +
                            "  ·  " + Prefs.camName(this), pic)
                } catch (e: Exception) {}
            }.start()
        }
    }

    // ---------- entry par clip ----------

    private fun onTrigger(reason: String, bill: String) {
        if (pendingAfter > 0) return            // pehle wala clip abhi ban raha hai
        pendingBefore = ready.toList()          // jo ab tak hai = pehle ka hissa
        pendingBeforeX = readyX.mapValues { it.value.toList() }
        trigAt = System.currentTimeMillis()
        pendingReason = reason
        pendingBill = bill
        trigPic = frame
        pendingAfter = (Prefs.AFTER_SEC / Prefs.SEG_SEC) + 1
        note("Clip ban raha hai…")
    }

    private fun finishClip() {
        val before = pendingBefore
        val all = (before + ready.toList()).distinct()
        pendingBefore = emptyList()
        // dusre DVR camera: har ek ki apni clip
        val extra = HashMap<Int, List<File>>()
        for ((ch, q) in readyX) extra[ch] = ((pendingBeforeX[ch] ?: emptyList()) + q.toList()).distinct()
        pendingBeforeX = emptyMap()
        val chans = dvr?.channels ?: emptyList()
        val tag = if (dvrBoth) " · Phone" else if (chans.size > 1) " · CAM" + chans[0] else ""
        val d0 = dvr
        val at = System.currentTimeMillis()
        val out = File(Clips.clipDir(this), "clip_${Clips.stamp(at)}.mp4")
        val reason = pendingReason; val bill = pendingBill
        val pic = trigPic; trigPic = null
        // Phone + DVR: phone wali clip ki chhoti photo phone ki hi ho
        val thumb = (if (dvrBoth) phoneLatest else null) ?: pic
        // har tukde ka asli shuru; na mile to pichle ke baad SEG_SEC
        fun partsOf(fs: List<File>): ArrayList<Joiner.Part> {
            val ps = ArrayList<Joiner.Part>()
            var guess = 0L
            for (f in fs) {
                val st = segStart[f.name] ?: (if (guess > 0) guess else System.nanoTime())
                ps.add(Joiner.Part(f, st))
                guess = st + Prefs.SEG_SEC * 1_000_000_000L
            }
            return ps
        }
        val parts = partsOf(all)
        val extraParts = extra.mapValues { partsOf(it.value) }.filterValues { it.isNotEmpty() }
        val withAudio = Prefs.audio(this) && AudioHub.running
        Thread {
            var audio: ShortArray? = null
            if (withAudio && parts.isNotEmpty()) {
                try { Thread.sleep(400) } catch (e: Exception) {}       // aakhri awaaz aa jaye
                audio = AudioHub.slice(parts.minOf { it.startNs }, System.nanoTime())
            }
            for ((ch, ps) in extraParts) {
                try {
                    val o2 = File(Clips.clipDir(this), "clip_${Clips.stamp(at)}_c$ch.mp4")
                    val a2 = if (withAudio) AudioHub.slice(ps.minOf { it.startNs }, System.nanoTime()) else null
                    if (Joiner.join(ps, o2, a2) && o2.exists()) {
                        Clips.writeInfo(this, o2, at, "$reason · CAM$ch", bill, null)
                        d0?.latestOf(ch)?.let { b -> if (!b.isRecycled) Clips.saveThumb(o2, b) }
                        clipsMade++
                    }
                } catch (e: Exception) { Log.w("CamService", "CAM$ch clip", e) }
            }
            val ok = Joiner.join(parts, out, audio)
            if (ok && out.exists()) {
                Clips.writeInfo(this, out, at, reason + tag, bill, null)
                if (thumb != null && !thumb.isRecycled) Clips.saveThumb(out, thumb)
                clipsMade++
                lastClip = out.name
                Clips.cleanup(this)
                h.post { note("Clip save: " + out.name) }
                if (Prefs.tgClips(this) && Tg.on(this)) {
                    val t = java.text.SimpleDateFormat("dd/MM  hh:mm a", java.util.Locale.US).format(java.util.Date(at))
                    val why = when {
                        reason.startsWith("bola") -> "🗣 " + reason
                        reason == "aadmi dikha" -> "🚶 aadmi dikha"
                        else -> "🧾 entry: " + reason
                    }
                    try {
                        Tg.photo(this, "🎬 Clip bani\n" + why + (if (bill.isNotBlank()) "  ·  Bill " + bill else "") +
                                "\n" + t + "  ·  " + Prefs.camName(this), pic)
                    } catch (e: Exception) {}
                }
            } else {
                h.post { note("Clip nahi bana") }
            }
        }.start()
    }

    // ---------- CP Plus DVR ----------

    private fun clearBuffers() {
        if (pendingAfter > 0) return
        for (f in ready) { segStart.remove(f.name); f.delete() }
        ready.clear()
        for (q in readyX.values) for (f in q) { segStart.remove(f.name); f.delete() }
        readyX.clear()
    }

    /** withPhone = Phone + DVR saath: phone ka camera bhi chalta rahe */
    private fun startDvr(withPhone: Boolean) {
        stopDvr()
        if (!withPhone) {
            // phone ka camera chhodo
            try { capture = null; rec?.stop() } catch (e: Exception) {}
            try { provider?.unbindAll() } catch (e: Exception) {}
            clearBuffers()
            lensMsg = ""
        }
        dvrBoth = withPhone
        phoneLatest = null; phoneAt = 0L
        if (Prefs.aiOn(this)) Vision.init(this)
        val d = Dvr(this) { ch, f, st -> onDvrSeg(ch, f, st) }
        dvr = d
        d.start()
        dvrOn = true
        dvrSince = System.currentTimeMillis(); dvrDownAlerted = false
        status = if (withPhone) "chalu (Phone + DVR)" else "chalu (CP Plus DVR)"
        val t = Thread {
            while (dvrOn) {
                try {
                    val dd = dvr ?: break
                    val now = System.currentTimeMillis()
                    val n = need(now)
                    dd.convEvery = minOf(curEvery, 1000L)
                    dd.maxSide = if (viewers.get() > 0) 960f else 640f
                    if (n != null) {
                        val b = dd.grab(n.side, if (withPhone) phoneLatest else null, withPhone)
                        if (b != null) useBitmap(b, now, n)
                    }
                    dvrWatch(now)
                } catch (e: Exception) { Log.w("CamService", "dvr tick", e) }
                try { Thread.sleep(40) } catch (e: InterruptedException) { break }
            }
        }
        t.isDaemon = true; t.name = "dvr-tick"
        dvrTick = t
        t.start()
    }

    private fun stopDvr() {
        dvrOn = false
        try { dvrTick?.interrupt() } catch (e: Exception) {}
        dvrTick = null
        try { dvr?.stop() } catch (e: Exception) {}
        dvr = null
        dvrBoth = false
        phoneLatest = null
    }

    fun dvrSummary(): String = dvr?.summary() ?: Dvr.msg

    /** DVR ka naya tukda (network thread se) */
    private fun onDvrSeg(ch: Int, f: File, st: Long) {
        h.post {
            val d = dvr
            if (d == null || !running) { f.delete(); return@post }
            segStart[f.name] = st
            // Phone + DVR me phone ke tukde mukhya clip; DVR ke sab camera alag
            if (!dvrBoth && ch == d.channels.firstOrNull()) onSegmentDone(f)
            else {
                val q = readyX.getOrPut(ch) { ArrayDeque() }
                q.addLast(f)
                while (q.size > keepSegs && pendingAfter == 0 && pendingBefore.isEmpty() && pendingBeforeX.isEmpty()) {
                    val old = q.pollFirst() ?: break
                    segStart.remove(old.name); old.delete()
                }
            }
        }
    }

    /** DVR se video band ho jaye to ek baar batao; clip atke to poori karo */
    private fun dvrWatch(now: Long) {
        val last = maxOf(Dvr.okAt, dvrSince)
        if (now - last > 120_000) {
            if (!dvrDownAlerted) {
                dvrDownAlerted = true
                h.post { alert("DVR se video nahi aa rahi", dvrSummary(), "dvr") }
            }
        } else if (Dvr.okAt > dvrSince && now - Dvr.okAt < 10_000) dvrDownAlerted = false
        if (pendingAfter > 0 && trigAt > 0 && now - trigAt > (Prefs.AFTER_SEC + 60) * 1000L) {
            h.post { if (pendingAfter > 0) { pendingAfter = 0; finishClip() } }
        }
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
        // mic ki ijazat ho to hamesha mic bhi - taaki baad me Viewer se awaaz wale kaam chalu ho sakein
        if (Build.VERSION.SDK_INT >= 30 && AudioHub.allowed(this)) {
            // mic bhi - warna screen band hone par Android mic chup kar deta hai
            startForeground(NOTIF_ID, build(text),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else if (Build.VERSION.SDK_INT >= 29) {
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
