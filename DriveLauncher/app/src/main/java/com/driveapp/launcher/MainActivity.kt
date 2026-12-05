package com.driveapp.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Safe-driving launcher.
 * The whole UI lives in assets/index.html (shown in a WebView); this class gives it
 * native powers through the "Android" JavaScript interface: launching apps, Wi-Fi,
 * Bluetooth, location/GPS speed, Arabic text-to-speech and the HOME (launcher) role.
 */
class MainActivity : AppCompatActivity(), LocationListener {

    private lateinit var web: WebView
    private lateinit var lm: LocationManager
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private var locStarted = false
    private var lastLoc: Location? = null

    companion object {
        private const val REQ_PERM = 11
        private const val REQ_FILE = 12
        private const val URL = "https://appassets.androidplatform.net/assets/index.html"
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        web = WebView(this)
        setContentView(web)
        setupWeb()
        initTts()
        askPermissions()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        hideSystemUi()
        startGps()
    }

    override fun onPause() {
        super.onPause()
        try {
            tts?.stop()
        } catch (e: Exception) {
        }
        web.onPause()
    }

    override fun onDestroy() {
        try {
            lm.removeUpdates(this)
        } catch (e: Exception) {
        }
        try {
            tts?.shutdown()
        } catch (e: Exception) {
        }
        web.destroy()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing HOME while the launcher is already open returns to the drive screen.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            js("window.onHome&&onHome()")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // A launcher must never close; let the page navigate instead.
        js("window.onBackBtn&&onBackBtn()")
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
    }

    // ---------------------------------------------------------------- WebView

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWeb() {
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web.setBackgroundColor(0xFF000000.toInt())
        web.overScrollMode = View.OVER_SCROLL_NEVER
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.allowFileAccess = false
        s.allowContentAccess = true
        s.setSupportZoom(false)
        s.builtInZoomControls = false

        web.addJavascriptInterface(Bridge(), "Android")

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val u = request?.url ?: return null
                return loader.shouldInterceptRequest(u)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val u = request?.url ?: return false
                if (u.host == "appassets.androidplatform.net") return false
                startAct(Intent(Intent.ACTION_VIEW, u))
                return true
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null || fileChooserParams == null) return false
                fileCb?.onReceiveValue(null)
                fileCb = filePathCallback
                return try {
                    startActivityForResult(fileChooserParams.createIntent(), REQ_FILE)
                    true
                } catch (e: Exception) {
                    fileCb = null
                    false
                }
            }
        }
        web.loadUrl(URL)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_FILE) {
            val r = if (resultCode == Activity.RESULT_OK)
                WebChromeClient.FileChooserParams.parseResult(resultCode, data) else null
            fileCb?.onReceiveValue(r)
            fileCb = null
        } else {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    private fun js(code: String) {
        web.post { web.evaluateJavascript(code, null) }
    }

    private fun startAct(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runOnUiThread {
            try {
                startActivity(i)
            } catch (e: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e2: Exception) {
                }
            }
        }
    }

    // ---------------------------------------------------------------- permissions + GPS

    private fun askPermissions() {
        val list = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 31) list.add(Manifest.permission.BLUETOOTH_CONNECT)
        val need = list.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (need.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, need.toTypedArray(), REQ_PERM)
        } else {
            startGps()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERM) startGps()
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        if (locStarted) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, this)
            locStarted = true
        } catch (e: Exception) {
        }
    }

    override fun onLocationChanged(location: Location) {
        var kmh = 0.0
        if (location.hasSpeed()) {
            kmh = location.speed * 3.6
        } else {
            val p = lastLoc
            if (p != null) {
                val dt = (location.time - p.time) / 1000.0
                if (dt > 0) kmh = p.distanceTo(location) / dt * 3.6
            }
        }
        lastLoc = location
        if (kmh < 2.0) kmh = 0.0
        js("window.onSpeed&&onSpeed(" + String.format(Locale.US, "%.1f", kmh) + ")")
    }

    override fun onProviderEnabled(provider: String) {}

    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    // ---------------------------------------------------------------- Arabic TTS

    private fun initTts() {
        tts = TextToSpeech(this, TextToSpeech.OnInitListener { status ->
            val t = tts
            if (status == TextToSpeech.SUCCESS && t != null) {
                var r = t.setLanguage(Locale("ar"))
                if (r < TextToSpeech.LANG_AVAILABLE) r = t.setLanguage(Locale("ar", "SA"))
                ttsReady = r >= TextToSpeech.LANG_AVAILABLE
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        js("window.onTtsStart&&onTtsStart('" + (utteranceId ?: "") + "')")
                    }

                    override fun onDone(utteranceId: String?) {
                        js("window.onTtsDone&&onTtsDone('" + (utteranceId ?: "") + "')")
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        js("window.onTtsError&&onTtsError('" + (utteranceId ?: "") + "','error')")
                    }
                })
            }
        })
    }

    // ---------------------------------------------------------------- helpers for the bridge

    private fun wifiManager(): WifiManager =
        applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    @Suppress("DEPRECATION")
    private fun toggleWifi(): Int {
        val wm = wifiManager()
        if (Build.VERSION.SDK_INT < 29) {
            try {
                val target = !wm.isWifiEnabled
                wm.isWifiEnabled = target
                return if (target) 1 else 0
            } catch (e: Exception) {
            }
        }
        val action = if (Build.VERSION.SDK_INT >= 29)
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS
        startAct(Intent(action))
        return -1
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun toggleBluetooth(): Int {
        val ad = BluetoothAdapter.getDefaultAdapter()
        if (ad == null) {
            startAct(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            return -1
        }
        if (Build.VERSION.SDK_INT < 33) {
            try {
                return if (ad.isEnabled) {
                    ad.disable()
                    0
                } else {
                    ad.enable()
                    1
                }
            } catch (e: Exception) {
            }
        }
        startAct(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        return -1
    }

    // ---------------------------------------------------------------- JavaScript bridge

    inner class Bridge {

        /** JSON array of every launchable app: [{"n":"Chrome","p":"com.android.chrome"}, ...] */
        @JavascriptInterface
        fun getApps(): String {
            val pm = packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val arr = JSONArray()
            val seen = HashSet<String>()
            val list = pm.queryIntentActivities(i, 0).sortedBy { it.loadLabel(pm).toString().lowercase() }
            for (ri in list) {
                val pkg = ri.activityInfo.packageName
                if (pkg == packageName || !seen.add(pkg)) continue
                arr.put(JSONObject().put("n", ri.loadLabel(pm).toString()).put("p", pkg))
            }
            return arr.toString()
        }

        /** App icon as a PNG data URI (96x96). */
        @JavascriptInterface
        fun getIcon(pkg: String): String {
            return try {
                val d = packageManager.getApplicationIcon(pkg)
                val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                d.setBounds(0, 0, 96, 96)
                d.draw(canvas)
                val bos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                "data:image/png;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
            } catch (e: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun launch(pkg: String): Boolean {
            val i = packageManager.getLaunchIntentForPackage(pkg) ?: return false
            startAct(i)
            return true
        }

        @JavascriptInterface
        fun openMaps(): Boolean {
            val g = packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
            startAct(g ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")))
            return true
        }

        @JavascriptInterface
        fun dial(): Boolean {
            startAct(Intent(Intent.ACTION_DIAL))
            return true
        }

        /** kind: wifi | bt | loc | home | app | main */
        @JavascriptInterface
        fun openSettings(kind: String) {
            val i = when (kind) {
                "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
                "bt" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                "loc" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                "home" -> Intent(Settings.ACTION_HOME_SETTINGS)
                "app" -> Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                )
                else -> Intent(Settings.ACTION_SETTINGS)
            }
            startAct(i)
        }

        /** Returns 1 = now on, 0 = now off, -1 = a settings screen was opened instead. */
        @JavascriptInterface
        fun toggle(kind: String): Int {
            return when (kind) {
                "wifi" -> toggleWifi()
                "bt" -> toggleBluetooth()
                else -> -1
            }
        }

        /** {"wifi":1,"bt":0,"gps":1} */
        @JavascriptInterface
        fun state(): String {
            val wifi = try {
                wifiManager().isWifiEnabled
            } catch (e: Exception) {
                false
            }
            val bt = try {
                BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
            } catch (e: Exception) {
                false
            }
            val gps = try {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            } catch (e: Exception) {
                false
            }
            return JSONObject()
                .put("wifi", if (wifi) 1 else 0)
                .put("bt", if (bt) 1 else 0)
                .put("gps", if (gps) 1 else 0)
                .toString()
        }

        @JavascriptInterface
        fun requestPerms() {
            runOnUiThread { askPermissions() }
        }

        @JavascriptInterface
        fun assetExists(path: String): Boolean {
            return try {
                assets.open(path).close()
                true
            } catch (e: Exception) {
                false
            }
        }

        /** Speaks Arabic text. [id] is echoed back in onTtsStart/onTtsDone/onTtsError. */
        @JavascriptInterface
        fun speak(text: String, vol: Double, rate: Double, id: String) {
            val safeId = id.filter { it.isDigit() }
            runOnUiThread {
                val t = tts
                if (t == null || !ttsReady) {
                    js("window.onTtsError&&onTtsError('$safeId','no_voice')")
                } else {
                    t.setSpeechRate(rate.toFloat())
                    val p = Bundle()
                    p.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol.toFloat().coerceIn(0f, 1f))
                    val res = t.speak(text, TextToSpeech.QUEUE_FLUSH, p, safeId)
                    if (res != TextToSpeech.SUCCESS) {
                        js("window.onTtsError&&onTtsError('$safeId','error')")
                    }
                }
            }
        }

        @JavascriptInterface
        fun stopSpeak() {
            runOnUiThread {
                try {
                    tts?.stop()
                } catch (e: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun ttsSettings() {
            val i = Intent("com.android.settings.TTS_SETTINGS")
            startAct(i)
        }
    }
}
