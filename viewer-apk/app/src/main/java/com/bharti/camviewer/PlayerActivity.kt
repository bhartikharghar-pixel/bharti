package com.bharti.camviewer

import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Ek clip chalana - seedha camera phone se (WiFi par), aage-peeche khiska sakte ho */
class PlayerActivity : AppCompatActivity() {

    private val h = Handler(Looper.getMainLooper())
    private lateinit var video: VideoView
    private lateinit var msg: TextView
    private var name = ""
    @Volatile private var busy = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.BLACK
        name = intent.getStringExtra("name") ?: ""
        val title = intent.getStringExtra("title") ?: name
        val dp = { v: Int -> Ui.dp(this, v) }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.MAROON)
            setPadding(dp(4), dp(8), dp(10), dp(8))
        }
        bar.addView(Ui.text(this, "←", 24f, Color.WHITE, true).apply {
            setPadding(dp(12), dp(2), dp(12), dp(2))
            setOnClickListener { finish() }
        })
        bar.addView(Ui.text(this, title, 15f, Color.WHITE, true).apply { maxLines = 1 }, Ui.lp(0, -2, 1f))
        bar.addView(Ui.pill(this, "⬇ Save", Ui.MAROON_DARK) { download(share = false) })
        bar.addView(View(this), Ui.lp(dp(8), 1))
        bar.addView(Ui.pill(this, "↗ Share", Ui.GREEN) { download(share = true) })
        root.addView(bar)

        val area = FrameLayout(this)
        video = VideoView(this)
        area.addView(video, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        msg = Ui.text(this, "Clip aa rahi hai…", 15f, Color.WHITE).apply { gravity = Gravity.CENTER }
        area.addView(msg, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        root.addView(area, Ui.lp(-1, 0, 1f))
        setContentView(root)

        val mc = MediaController(this)
        mc.setAnchorView(video)
        video.setMediaController(mc)
        video.setOnPreparedListener { mp ->
            msg.visibility = View.GONE
            mp.isLooping = false
            video.start()
            h.postDelayed({ try { mc.show(4000) } catch (e: Exception) {} }, 300)
        }
        video.setOnErrorListener { _, _, _ ->
            msg.text = "Clip nahi chali 😕\nCamera phone WiFi par hai? Wapas jaakar dobara try karo."
            msg.visibility = View.VISIBLE
            true
        }
        video.setOnCompletionListener { try { mc.show(0) } catch (e: Exception) {} }
        video.setVideoURI(Uri.parse(Cam.url(this, "/clip", "&name=" + Cam.enc(name))))
    }

    override fun onPause() {
        super.onPause()
        try { video.pause() } catch (e: Exception) {}
    }

    /** Clip is phone par utaro - phir gallery me rakho ya WhatsApp par bhejo */
    private fun download(share: Boolean) {
        if (busy) return
        busy = true
        val tv = Ui.text(this, "Utar raha hai… 0%", 16f).apply { setPadding(Ui.dp(this@PlayerActivity, 24), Ui.dp(this@PlayerActivity, 20), 0, 0) }
        val dlg = AlertDialog.Builder(this).setTitle(if (share) "Share ke liye" else "Phone me save")
            .setView(tv).setCancelable(false).show()
        Thread {
            var out: File? = null
            try {
                val dir = File(cacheDir, "share").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }       // purani bheji hui hatao
                val f = File(dir, name)
                val k = URL(Cam.url(this, "/clip", "&name=" + Cam.enc(name))).openConnection() as HttpURLConnection
                k.connectTimeout = 4000; k.readTimeout = 15000
                val total = k.contentLengthLong
                var got = 0L; var lastPct = -1
                k.inputStream.use { ins ->
                    f.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = ins.read(buf); if (n < 0) break
                            os.write(buf, 0, n); got += n
                            if (total > 0) {
                                val p = (got * 100 / total).toInt()
                                if (p != lastPct) { lastPct = p; h.post { tv.text = "Utar raha hai… $p%" } }
                            }
                        }
                    }
                }
                k.disconnect()
                if (total > 0 && got < total) throw java.io.IOException("adhoori")
                out = f
                if (!share) saveToGallery(f)
            } catch (e: Exception) { out = null }
            val res = out
            h.post {
                busy = false
                try { dlg.dismiss() } catch (e: Exception) {}
                if (res == null) { toast("Clip nahi utri — WiFi check karo"); return@post }
                if (share) {
                    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", res)
                    val i = Intent(Intent.ACTION_SEND).setType("video/mp4")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(Intent.createChooser(i, "Clip bhejo"))
                } else toast("⬇ Clip gallery me save (Movies/DukaanCamera)")
            }
        }.start()
    }

    private fun saveToGallery(f: File) {
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, f.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/DukaanCamera")
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv)!!
            contentResolver.openOutputStream(uri)!!.use { os -> f.inputStream().use { it.copyTo(os) } }
        } else {
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "DukaanCamera").apply { mkdirs() }
            f.copyTo(File(dir, f.name), overwrite = true)
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
