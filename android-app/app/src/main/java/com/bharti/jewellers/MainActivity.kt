package com.bharti.jewellers

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.ContactsContract
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Bharti Jewellers — Android app.
 * Live web app (GitHub Pages + Firebase) ko WebView me chalata hai, aur jo cheezein WebView
 * khud nahi kar sakta wo yahan se karta hai:
 *  - 🎤 Bolne wala system (Android SpeechRecognizer, Hindi)  -> AndroidInterface.startVoice
 *  - Print (Android print / PDF)                             -> AndroidInterface.printPage
 *  - Excel/CSV/backup download (Downloads folder me)          -> AndroidInterface.saveFile
 *  - Photo: camera ya gallery se
 *  - WhatsApp / phone / email links bahar ke app me
 */
class MainActivity : AppCompatActivity() {

    companion object {
        val HOME_URL: String = BuildConfig.HOME_URL // owner: index.html, sales: login.html?app=sales
        const val SITE_HOST = "bhartikharghar-pixel.github.io"
        private const val OFFLINE_URL = "file:///android_asset/offline.html"
        const val KAAM_URL = "https://bhartikharghar-pixel.github.io/bharti/kaam.html"
        const val EXTRA_OPEN_URL = "open_url"
    }

    private lateinit var webView: WebView

    // Photo upload
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var cameraUri: Uri? = null

    // Voice
    private var recognizer: SpeechRecognizer? = null
    private var voiceId: String = ""
    private var pendingVoice: Pair<String, String>? = null
    private var pendingWebPermission: PermissionRequest? = null

    private val fileChooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val cb = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        var uris: Array<Uri>? = null
        if (res.resultCode == RESULT_OK) {
            val data = res.data
            val clip = data?.clipData
            uris = when {
                clip != null -> Array(clip.itemCount) { clip.getItemAt(it).uri }
                data?.data != null -> arrayOf(data.data!!)
                cameraUri != null -> arrayOf(cameraUri!!)
                else -> null
            }
        }
        cb.onReceiveValue(uris)
        cameraUri = null
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = pendingVoice
        pendingVoice = null
        if (ok && p != null) startVoiceNow(p.first, p.second)
        else if (p != null) sendVoice(p.first, "error", "not-allowed")
    }

    private val webMediaPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val req = pendingWebPermission ?: return@registerForActivityResult
        pendingWebPermission = null
        if (res.values.all { it }) req.grant(req.resources) else req.deny()
    }

    // Notification ki ijazat (Android 13+) - Kaam & Yaad ke liye
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) toast("Notification band hai - Kaam ki yaad phone pe nahi aayegi")
    }
    private fun askNotifPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val p = getSharedPreferences("app", Context.MODE_PRIVATE)
        if (p.getBoolean("notif_asked", false)) return
        p.edit().putBoolean("notif_asked", true).apply()
        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // Bluetooth printer ki ijazat (Android 12+: Nearby devices)
    private val btPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        webView.evaluateJavascript("window.__btPerm && window.__btPerm($ok);", null)
    }

    // Phone ke Contacts se customer chunna (naam + mobile) - READ_CONTACTS ki zarurat nahi
    private val contactPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        var name = ""; var phone = ""
        try {
            val uri = res.data?.data
            if (res.resultCode == RESULT_OK && uri != null) {
                contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
                    if (c.moveToFirst()) { name = c.getString(0) ?: ""; phone = c.getString(1) ?: "" }
                }
            }
        } catch (_: Exception) { }
        val json = org.json.JSONObject().put("name", name).put("phone", phone).toString()
        webView.evaluateJavascript("window.__bjContact && window.__bjContact($json);", null)
    }

    // Naya customer phone ke Contacts me save (pehli baar ijazat maangta hai)
    private var pendingContact: Pair<String, String>? = null
    private val contactsWritePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = pendingContact; pendingContact = null
        if (ok && p != null) insertContact(p.first, p.second)
        else if (!ok) toast("Contacts me save karne ki ijazat nahi mili")
    }

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        launchChooser(lastAcceptTypes, lastCapture)
    }
    private var lastAcceptTypes: Array<String> = arrayOf("*/*")
    private var lastCapture = false

    @SuppressLint("SetJavaScriptEnabled")
    // ---- Google Drive Auto Backup: Google login ----
    private val driveSignIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        try {
            val acc = GoogleSignIn.getSignedInAccountFromIntent(res.data).getResult(ApiException::class.java)
            val mail = acc?.email ?: ""
            if (mail.isBlank()) throw Exception("email nahi mila")
            DriveBackup.setAccount(this, mail)
            DriveBackup.schedule(this)
            toast("Google jud gaya: $mail. Pehla backup abhi ho raha hai.")
            DriveBackup.start(this, true)
        } catch (e: ApiException) {
            toast("Google login nahi hua (code ${e.statusCode})")
        } catch (e: Exception) {
            toast("Google login nahi hua: ${e.message}")
        }
        webView.evaluateJavascript("window.driveRefresh && driveRefresh()", null)
    }

    private fun startDriveSignIn() {
        val opts = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DriveBackup.SCOPE))
            .build()
        val client = GoogleSignIn.getClient(this, opts)
        // pehle purana account hatao taaki account chunne ka screen aaye
        client.signOut().addOnCompleteListener { driveSignIn.launch(client.signInIntent) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK

        webView = WebView(this)
        webView.setBackgroundColor(Color.parseColor("#F3F4F7"))
        setContentView(webView)

        val s = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.setSupportZoom(false)
        s.builtInZoomControls = false
        s.mediaPlaybackRequiresUserGesture = false
        s.javaScriptCanOpenWindowsAutomatically = true
        s.setSupportMultipleWindows(false) // window.open(...) isi screen me khule
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.userAgentString = s.userAgentString + " BhartiJewellersApp/1.0" + (if (BuildConfig.SALES_APP) " BhartiSales" else "")

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.addJavascriptInterface(WebBridge(), "AndroidInterface")
        webView.webViewClient = AppWebClient()
        webView.webChromeClient = AppChromeClient()
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("http")) {
                try {
                    val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                    val req = DownloadManager.Request(Uri.parse(url))
                        .setMimeType(mimeType)
                        .addRequestHeader("User-Agent", userAgent)
                        .setTitle(name)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                    (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                    toast("Download shuru: $name")
                } catch (e: Exception) {
                    openExternal(url)
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        val openUrl = intent?.getStringExtra(EXTRA_OPEN_URL)
        if (savedInstanceState != null && openUrl == null) webView.restoreState(savedInstanceState)
        else webView.loadUrl(if (isOnline()) (openUrl ?: HOME_URL) else OFFLINE_URL)

        KaamReminder.scheduleAll(this) // roz 11 aur 5 baje ki yaad (pehle se ho to bhi theek)
        if (!BuildConfig.SALES_APP) DriveBackup.schedule(this) // roz raat 2 baje Drive backup (agar chalu hai)
    }

    // Notification dabane par app pehle se khula ho to yahan aata hai
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val u = intent.getStringExtra(EXTRA_OPEN_URL) ?: return
        webView.loadUrl(u)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        // raat 2 baje ka backup chhoot gaya ho (phone band tha) to ab kar lo
        if (!BuildConfig.SALES_APP && DriveBackup.isOverdue(this)) DriveBackup.start(this, false)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        webView.destroy()
        super.onDestroy()
    }

    // ---------------- Links ----------------
    private inner class AppWebClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            val scheme = (uri.scheme ?: "").lowercase()
            val host = (uri.host ?: "").lowercase()
            if (scheme == "http" || scheme == "https") {
                // Apni site aur Firebase ke page app ke andar hi
                if (host == SITE_HOST || host.endsWith("firebaseapp.com") || host.endsWith("googleapis.com") || host.endsWith("gstatic.com")) return false
                openExternal(uri.toString()) // WhatsApp (wa.me), Google Maps wagera bahar
                return true
            }
            if (scheme == "file" || scheme == "about" || scheme == "blob" || scheme == "data" || scheme == "javascript") return false
            if (scheme == "intent") {
                try {
                    val intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    startActivity(intent)
                } catch (e: Exception) {
                    toast("Ye app phone me nahi hai")
                }
                return true
            }
            // tel:, mailto:, whatsapp:, upi:, sms: ...
            openExternal(uri.toString())
            return true
        }

        override fun onPageFinished(view: WebView, url: String) {
            CookieManager.getInstance().flush()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) {
                view.loadUrl(OFFLINE_URL)
            }
        }
    }

    private inner class AppChromeClient : WebChromeClient() {
        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            fileCallback?.onReceiveValue(null)
            fileCallback = callback
            lastAcceptTypes = params.acceptTypes.filter { it.isNotBlank() }.toTypedArray().ifEmpty { arrayOf("*/*") }
            lastCapture = params.isCaptureEnabled
            val wantsImage = lastAcceptTypes.any { it.startsWith("image") || it == "*/*" }
            if (wantsImage && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                cameraPermission.launch(Manifest.permission.CAMERA)
            } else {
                launchChooser(lastAcceptTypes, lastCapture)
            }
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            runOnUiThread {
                val need = mutableListOf<String>()
                if (request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) need.add(Manifest.permission.RECORD_AUDIO)
                if (request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) need.add(Manifest.permission.CAMERA)
                val missing = need.filter { ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED }
                if (missing.isEmpty()) request.grant(request.resources)
                else {
                    pendingWebPermission = request
                    webMediaPermission.launch(missing.toTypedArray())
                }
            }
        }
    }

    private fun launchChooser(acceptTypes: Array<String>, capture: Boolean) {
        val wantsImage = acceptTypes.any { it.startsWith("image") || it == "*/*" }
        var cameraIntent: Intent? = null
        if (wantsImage && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            try {
                val dir = File(cacheDir, "photos").apply { mkdirs() }
                val f = File.createTempFile("photo_", ".jpg", dir)
                cameraUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
                cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(MediaStore.EXTRA_OUTPUT, cameraUri)
                    addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } catch (e: Exception) {
                cameraUri = null
            }
        }
        if (capture && cameraIntent != null) {
            try { fileChooser.launch(cameraIntent); return } catch (_: ActivityNotFoundException) { }
        }
        val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (acceptTypes.size == 1) acceptTypes[0] else "*/*"
            if (acceptTypes.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, acceptTypes)
        }
        val chooser = Intent.createChooser(pick, "Photo chuno")
        if (cameraIntent != null) chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cameraIntent))
        try {
            fileChooser.launch(chooser)
        } catch (e: ActivityNotFoundException) {
            fileCallback?.onReceiveValue(null)
            fileCallback = null
        }
    }

    // ---------------- JS bridge: window.AndroidInterface ----------------
    inner class WebBridge {
        @JavascriptInterface
        fun isApp(): Boolean = true

        /** Naya customer phone ke Contacts me bhi save karo */
        @JavascriptInterface
        fun saveContact(name: String, phone: String) {
            runOnUiThread {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED) insertContact(name, phone)
                else { pendingContact = Pair(name, phone); contactsWritePermission.launch(Manifest.permission.WRITE_CONTACTS) }
            }
        }

        /** Photo + message seedha WhatsApp chat me (phone = 91XXXXXXXXXX). which = business / personal */
        @JavascriptInterface
        fun waShareImage(b64: String, phone: String, text: String, which: String) {
            runOnUiThread {
                try {
                    val dir = java.io.File(cacheDir, "photos"); dir.mkdirs()
                    val f = java.io.File(dir, "wa_share.jpg")
                    f.writeBytes(Base64.decode(b64, Base64.DEFAULT))
                    val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", f)
                    var digits = phone.filter { it.isDigit() }
                    if (digits.length == 10) digits = "91$digits"
                    val first = if (which == "personal") "com.whatsapp" else "com.whatsapp.w4b"
                    val second = if (first == "com.whatsapp") "com.whatsapp.w4b" else "com.whatsapp"
                    for (pkg in listOf(first, second)) {
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_TEXT, text)
                            if (digits.isNotEmpty()) putExtra("jid", "$digits@s.whatsapp.net")
                            setPackage(pkg)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        try { startActivity(i); return@runOnUiThread } catch (_: ActivityNotFoundException) { }
                    }
                    toast("Phone me WhatsApp nahi mila")
                } catch (e: Exception) {
                    toast("Photo nahi bhej paye: ${e.message}")
                }
            }
        }

        /** Phone ke Contacts kholo - chuna hua naam/mobile window.__bjContact({name, phone}) me aata hai */
        @JavascriptInterface
        fun pickContact() {
            runOnUiThread {
                try { contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
                catch (_: ActivityNotFoundException) { webView.evaluateJavascript("window.__bjContact && window.__bjContact({name:'',phone:''});", null) }
            }
        }

        /** WhatsApp auto-send service phone me ON hai ya nahi */
        @JavascriptInterface
        fun waAutoReady(): Boolean = isWaAutoEnabled()

        /** Accessibility settings kholo (wahan "Bharti Jewellers (WhatsApp auto send)" ON karna hai) */
        @JavascriptInterface
        fun openAccessibilitySettings() {
            runOnUiThread {
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    toast("Settings nahi khuli")
                }
            }
        }

        /**
         * Customer ko WhatsApp: which = "business" (com.whatsapp.w4b) ya "personal" (com.whatsapp).
         * auto = true aur Accessibility ON ho to Send khud dabta hai. Chuna hua app na mile to dusra, warna normal.
         */
        @JavascriptInterface
        fun waSend(url: String, which: String, auto: Boolean) {
            val ready = auto && isWaAutoEnabled()
            runOnUiThread {
                if (auto && !ready) toast("Auto send ke liye Accessibility me ON karein (Settings me bataya hai)")
                if (ready) WaAutoSendService.arm()
                openWhatsApp(url, which)
            }
        }

        /** wa.me link kholo aur (service ON ho to) Send khud dabao. Service band ho to normal tareeke se khulega. */
        @JavascriptInterface
        fun waAutoSend(url: String): Boolean {
            val ready = isWaAutoEnabled()
            runOnUiThread {
                if (ready) WaAutoSendService.arm()
                else toast("Auto send ke liye Accessibility me ON karein (Settings me bataya hai)")
                openExternal(url)
            }
            return ready
        }

        @JavascriptInterface
        fun appVersion(): String = BuildConfig.VERSION_NAME

        @JavascriptInterface
        fun printPage() {
            runOnUiThread {
                try {
                    val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
                    val title = (webView.title ?: "Bharti Jewellers").ifBlank { "Bharti Jewellers" }
                    val adapter = webView.createPrintDocumentAdapter(title)
                    pm.print(title, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                } catch (e: Exception) {
                    toast("Print nahi hua: ${e.message}")
                }
            }
        }

        /** Excel/CSV/backup file ko phone ke Downloads me save karo. base64 = file ka data. */
        @JavascriptInterface
        fun saveFile(name: String, mime: String, base64: String) {
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val safeName = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
                val type = mime.ifBlank { "application/octet-stream" }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, type)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Bharti")
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw Exception("Downloads me jagah nahi mili")
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    runOnUiThread { toast("Save hua: Downloads/Bharti/$safeName"); offerOpen(uri, type) }
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Bharti").apply { mkdirs() }
                    val f = File(dir, safeName)
                    FileOutputStream(f).use { it.write(bytes) }
                    val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", f)
                    runOnUiThread { toast("Save hua: Downloads/Bharti/$safeName"); offerOpen(uri, type) }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("File save nahi hui: ${e.message}") }
            }
        }

        @JavascriptInterface
        fun startVoice(id: String, lang: String) {
            runOnUiThread {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startVoiceNow(id, lang)
                } else {
                    pendingVoice = Pair(id, lang)
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        @JavascriptInterface
        fun stopVoice() {
            runOnUiThread { try { recognizer?.stopListening() } catch (_: Exception) { } }
        }

        /** Kaam & Yaad: baaki kaam ki list [{n:naam, t:kaam, d:'YYYY-MM-DD'}] - roz 11 / 5 baje notification isi se */
        @JavascriptInterface
        fun setKaamReminders(json: String) {
            KaamReminder.save(this@MainActivity, json)
            KaamReminder.scheduleAll(this@MainActivity)
            runOnUiThread { askNotifPermissionOnce() }
        }

        // ---- Google Drive Auto Backup (Settings page ka box) ----
        @JavascriptInterface
        fun driveSupported(): Boolean = !BuildConfig.SALES_APP

        @JavascriptInterface
        fun driveStatus(): String = DriveBackup.statusJson(this@MainActivity)

        @JavascriptInterface
        fun driveConnect() { runOnUiThread { startDriveSignIn() } }

        @JavascriptInterface
        fun driveSetEnabled(on: Boolean) { DriveBackup.setEnabled(this@MainActivity, on) }

        @JavascriptInterface
        fun driveBackupNow() { DriveBackup.start(this@MainActivity, true) }

        @JavascriptInterface
        fun driveDisconnect() {
            DriveBackup.disconnect(this@MainActivity)
            runOnUiThread {
                try {
                    GoogleSignIn.getClient(this@MainActivity, GoogleSignInOptions.DEFAULT_SIGN_IN).signOut()
                } catch (_: Exception) { }
            }
        }

        // ---- Bluetooth receipt printer ----
        @JavascriptInterface
        fun btState(): String = BtPrinter.state(this@MainActivity)

        @JavascriptInterface
        fun btAskPerm() {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= 31) btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                else webView.evaluateJavascript("window.__btPerm && window.__btPerm(true);", null)
            }
        }

        @JavascriptInterface
        fun btPaired(): String = BtPrinter.paired(this@MainActivity)

        @JavascriptInterface
        fun btPrint(address: String, base64: String, cbId: String) {
            Thread {
                val err = try {
                    BtPrinter.print(this@MainActivity, address, Base64.decode(base64, Base64.DEFAULT))
                } catch (e: Exception) { e.message ?: "error" }
                val js = "window.__btPrintDone && window.__btPrintDone(${JSONObject.quote(cbId)}, ${err == null}, ${JSONObject.quote(err ?: "")});"
                runOnUiThread { webView.evaluateJavascript(js, null) }
            }.start()
        }

        // ───────── A4 WiFi printer (Brother) - bina print screen ke ─────────
        @JavascriptInterface
        fun a4Supported(): Boolean = true

        @JavascriptInterface
        fun a4Discover(cbId: String) {
            Thread {
                val arr = org.json.JSONArray()
                try { A4Printer.discover(this@MainActivity, 7000).forEach { arr.put(it) } } catch (_: Exception) { }
                a4Cb(cbId, true, arr.toString())
            }.start()
        }

        @JavascriptInterface
        fun a4Check(cfgJson: String, cbId: String) {
            Thread {
                try {
                    val (c, i) = A4Printer.connect(this@MainActivity, A4Printer.Cfg.from(cfgJson))
                    val o = c.json().put("model", i.model).put("mode", i.mode() ?: "").put("state", i.state)
                    a4Cb(cbId, i.mode() != null, o.toString())
                } catch (e: Exception) {
                    a4Cb(cbId, false, JSONObject.quote(e.message ?: e.javaClass.simpleName))
                }
            }.start()
        }

        @JavascriptInterface
        fun a4Print(cfgJson: String, jobName: String, cbId: String) {
            runOnUiThread {
                try {
                    A4Printer.printWebView(this@MainActivity, webView, A4Printer.Cfg.from(cfgJson), jobName) { err, changed ->
                        a4Cb(cbId, err == null, if (err == null) (changed?.toString() ?: "null") else JSONObject.quote(err))
                    }
                } catch (t: Throwable) {
                    a4Cb(cbId, false, JSONObject.quote(t.message ?: "error"))
                }
            }
        }

        // ---- Dukaan ka camera (purana phone, isi WiFi par) ----
        @JavascriptInterface
        fun camPair(code: String) { ShopCam.setCode(this@MainActivity, code) }

        @JavascriptInterface
        fun camPaired(): Boolean = ShopCam.enabled(this@MainActivity)

        /** Settings me dikhane ke liye - camera mila ya nahi */
        @JavascriptInterface
        fun camStatus(): String = ShopCam.status(this@MainActivity)

        /** Entry hone par clip banao (chup-chaap, app par koi asar nahi) */
        @JavascriptInterface
        fun camSnap(reason: String, bill: String) { ShopCam.snap(this@MainActivity, reason, bill) }

        @JavascriptInterface
        fun shareText(text: String) {
            runOnUiThread {
                val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                try { startActivity(Intent.createChooser(i, "Bhejo")) } catch (_: Exception) { }
            }
        }
    }

    /** data = JS me seedha chalne wala JSON (object / string / null) */
    private fun a4Cb(id: String, ok: Boolean, data: String) {
        val js = "window.__a4Cb && window.__a4Cb(${JSONObject.quote(id)}, $ok, $data);"
        runOnUiThread { webView.evaluateJavascript(js, null) }
    }

    private fun offerOpen(uri: Uri, mime: String) {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try { startActivity(Intent.createChooser(i, "File kholo")) } catch (_: Exception) { }
    }

    // ---------------- Voice (Hindi) ----------------
    private fun startVoiceNow(id: String, lang: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            sendVoice(id, "error", "not-available")
            return
        }
        voiceId = id
        try { recognizer?.destroy() } catch (_: Exception) { }
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { sendVoice(id, "start", "") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partial: Bundle?) {
                val t = partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                sendVoice(id, "partial", t)
            }
            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                sendVoice(id, "result", t)
                sendVoice(id, "end", "")
            }
            override fun onError(error: Int) {
                val code = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no-speech"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "network"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "not-allowed"
                    else -> "aborted"
                }
                sendVoice(id, "error", code)
                sendVoice(id, "end", "")
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.ifBlank { "hi-IN" })
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang.ifBlank { "hi-IN" })
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            sendVoice(id, "error", "aborted")
            sendVoice(id, "end", "")
        }
    }

    private fun sendVoice(id: String, type: String, text: String) {
        val js = "window.__androidVoice && window.__androidVoice(${JSONObject.quote(id)}, ${JSONObject.quote(type)}, ${JSONObject.quote(text)});"
        runOnUiThread { webView.evaluateJavascript(js, null) }
    }

    // ---------------- Helpers ----------------
    /** WhatsApp link ko seedha chune hue app me kholo (Business/Personal); wo na ho to dusra; dono na hon to normal. */
    private fun openWhatsApp(url: String, which: String) {
        val first = if (which == "personal") "com.whatsapp" else "com.whatsapp.w4b"
        val second = if (first == "com.whatsapp") "com.whatsapp.w4b" else "com.whatsapp"
        for (pkg in listOf(first, second)) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                // agla try
            }
        }
        openExternal(url)
    }

    private fun insertContact(name: String, phone: String) {
        try {
            val ops = ArrayList<android.content.ContentProviderOperation>()
            ops.add(android.content.ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build())
            ops.add(android.content.ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name).build())
            ops.add(android.content.ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE).build())
            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            toast("📇 $name phone ke Contacts me save")
        } catch (e: Exception) {
            toast("Contacts me save nahi hua")
        }
    }

    private fun isWaAutoEnabled(): Boolean {
        return try {
            val enabled = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            enabled.split(':').any { it.contains(packageName) && it.contains("WaAutoSendService") }
        } catch (e: Exception) {
            false
        }
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            toast("Ye kholne ke liye phone me app nahi hai")
        }
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
