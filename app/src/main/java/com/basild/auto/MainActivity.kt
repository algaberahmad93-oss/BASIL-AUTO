package com.basild.auto

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), LocationListener {
    private lateinit var locationManager: LocationManager
    private lateinit var speedText: TextView
    private lateinit var speedUnit: TextView
    private lateinit var gpsText: TextView
    private lateinit var gaugeOverlay: SpeedGaugeOverlay
    private lateinit var clockText: TextView
    private lateinit var dhikrText: TextView
    private lateinit var appGrid: LinearLayout
    private lateinit var wifiStatusText: TextView
    private lateinit var bluetoothStatusText: TextView
    private lateinit var rootFrame: FrameLayout
    private lateinit var dashboard: LinearLayout
    private var youtubeWebView: WebView? = null
    private var youtubeLayer: FrameLayout? = null
    private var youtubeOpen = false
    private var themeIndex = 0
    private var speedStyle = 1
    private var youtubeScale = 72
    private val handler = Handler(Looper.getMainLooper())
    private var dhikrIndex = 0

    private val themes = listOf(
        intArrayOf(Color.rgb(8, 24, 42), Color.rgb(27, 55, 75), Color.rgb(7, 16, 29)),
        intArrayOf(Color.rgb(15, 31, 35), Color.rgb(20, 66, 63), Color.rgb(5, 20, 24)),
        intArrayOf(Color.rgb(35, 18, 30), Color.rgb(76, 35, 54), Color.rgb(18, 12, 24)),
        intArrayOf(Color.rgb(25, 27, 42), Color.rgb(57, 61, 83), Color.rgb(11, 14, 25)),
        intArrayOf(Color.rgb(35, 29, 17), Color.rgb(83, 63, 31), Color.rgb(18, 15, 10))
    )
    private val themeNames = arrayOf("أزرق ليلي", "أخضر", "عنابي", "فضي", "ذهبي")
    private val adhkar = listOf(
        "رَبَّنَا اغْفِرْ لِي وَلِوَالِدَيَّ وَلِلْمُؤْمِنِينَ يَوْمَ يَقُومُ الْحِسَابُ",
        "اللهم اهدني وسددني",
        "سبحان الله وبحمده، سبحان الله العظيم",
        "أستغفر الله وأتوب إليه",
        "لا حول ولا قوة إلا بالله",
        "اللهم صل وسلم على نبينا محمد",
        "سبحان الله، والحمد لله، ولا إله إلا الله، والله أكبر",
        "اللهم إني أسألك العفو والعافية"
    )

    private val refreshTask = object : Runnable {
        override fun run() {
            if (::clockText.isInitialized) {
                clockText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            }
            if (::dhikrText.isInitialized) {
                dhikrText.text = adhkar[dhikrIndex % adhkar.size]
                dhikrIndex++
            }
            handler.postDelayed(this, 20000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        val prefs = getSharedPreferences("basil_dashboard", MODE_PRIVATE)
        themeIndex = prefs.getInt("theme", 0).coerceIn(themes.indices)
        speedStyle = prefs.getInt("speed_style", 1).coerceIn(0, 3)
        youtubeScale = prefs.getInt("youtube_scale", 72).coerceIn(40, 95)
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        buildDashboard()
        handler.post(refreshTask)
        requestGps()
        refreshConnectivityStatus()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun gold() = Color.rgb(239, 195, 105)
    private fun accent() = when (themeIndex) {
        1 -> Color.rgb(92, 226, 186)
        2 -> Color.rgb(244, 157, 190)
        3 -> Color.rgb(155, 204, 245)
        4 -> Color.rgb(255, 207, 112)
        else -> Color.rgb(123, 207, 244)
    }

    private fun buildDashboard() {
        rootFrame = FrameLayout(this)
        dashboard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        applyThemeBackground()

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val settings = textButton("⚙") { showAppearanceSettings() }
        header.addView(settings, LinearLayout.LayoutParams(dp(54), dp(48)).apply { marginEnd = dp(8) })
        wifiStatusText = textButton("Wi-Fi") { openSystemSettings(SettingsPanel.WIFI) }
        header.addView(wifiStatusText, LinearLayout.LayoutParams(dp(82), dp(44)).apply { marginEnd = dp(6) })
        bluetoothStatusText = textButton("Bluetooth") { openSystemSettings(SettingsPanel.BLUETOOTH) }
        header.addView(bluetoothStatusText, LinearLayout.LayoutParams(dp(112), dp(44)).apply { marginEnd = dp(8) })
        val youtubeButton = textButton("▶  YouTube") { toggleYouTube() }
        header.addView(youtubeButton, LinearLayout.LayoutParams(dp(125), dp(46)))
        clockText = TextView(this).apply {
            textSize = 34f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        header.addView(clockText, LinearLayout.LayoutParams(dp(150), dp(48)).apply { marginStart = dp(12) })
        dashboard.addView(header, LinearLayout.LayoutParams(-1, dp(52)))

        val middle = FrameLayout(this)
        val centerStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val speedTitle = TextView(this).apply {
            text = "GPS SPEED"
            textSize = 13f
            letterSpacing = 0.18f
            setTextColor(Color.LTGRAY)
        }
        centerStack.addView(speedTitle)
        speedText = TextView(this).apply {
            text = "0"
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            textSize = when (speedStyle) { 1 -> 82f; 2 -> 54f; else -> 108f }
            setShadowLayer(14f, 0f, 2f, Color.argb(150, 0, 0, 0))
        }
        centerStack.addView(speedText)
        speedUnit = TextView(this).apply {
            text = "كم/س"
            textSize = 19f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        centerStack.addView(speedUnit)
        gpsText = TextView(this).apply {
            text = "بانتظار إشارة GPS"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        centerStack.addView(gpsText)
        gaugeOverlay = SpeedGaugeOverlay(this, speedStyle, accent())
        middle.addView(gaugeOverlay, FrameLayout.LayoutParams(-1, -1))
        middle.addView(centerStack, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))

        val dhikrSide = TextView(this).apply {
            text = adhkar[0]
            textSize = 19f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
            setShadowLayer(5f, 1f, 2f, Color.BLACK)
        }
        dhikrText = dhikrSide
        middle.addView(dhikrSide, FrameLayout.LayoutParams(-1, dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = dp(110); rightMargin = dp(110); topMargin = dp(8)
        })

        val gpsBadge = TextView(this).apply {
            text = "● GPS"
            textSize = 12f
            setTextColor(accent())
            gravity = Gravity.CENTER
        }
        middle.addView(gpsBadge, FrameLayout.LayoutParams(dp(76), dp(34), Gravity.BOTTOM or Gravity.START))
        dashboard.addView(middle, LinearLayout.LayoutParams(-1, 0, 1f))

        val footer = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, 0)
        }
        val items = listOf(
            Triple("＋", "إضافة", { showAllApps() }),
            Triple("⚙", "الإعدادات", { showAppearanceSettings() }),
            Triple("♫", "مشغل الموسيقى", { showMusicHint() }),
            Triple("▦", "التطبيقات", { showAllApps() }),
            Triple("▶", "YouTube", { toggleYouTube() })
        )
        items.forEachIndexed { index, item ->
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setOnClickListener { item.third() }
                addView(TextView(this@MainActivity).apply {
                    text = item.first
                    textSize = 29f
                    setTextColor(if (index == 2) Color.rgb(231, 160, 202) else accent())
                    gravity = Gravity.CENTER
                })
                addView(TextView(this@MainActivity).apply {
                    text = item.second
                    textSize = 13f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                })
            }
            footer.addView(tile, LinearLayout.LayoutParams(0, dp(64), 1f))
            if (index < items.lastIndex) {
                val line = View(this).apply { setBackgroundColor(Color.argb(100, 235, 190, 120)) }
                footer.addView(line, LinearLayout.LayoutParams(dp(1), dp(38)))
            }
        }
        dashboard.addView(footer, LinearLayout.LayoutParams(-1, dp(68)))
        rootFrame.addView(dashboard, FrameLayout.LayoutParams(-1, -1))
        setContentView(rootFrame)
    }

    private fun applyThemeBackground() {
        dashboard.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            themes[themeIndex]
        )
    }

    private fun textButton(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.argb(18, 255, 255, 255))
                setStroke(dp(1), Color.argb(170, 239, 195, 105))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { action() }
        }

    private fun showAppearanceSettings() {
        val choices = arrayOf(
            "الثيمات والخلفيات",
            "شكل عداد السرعة",
            "إظهار / إخفاء YouTube",
            "التطبيقات المثبتة",
            "حجم نافذة YouTube",
            "التحقق من تحديث التطبيق"
        )
        AlertDialog.Builder(this)
            .setTitle("إعدادات BASIL AUTO")
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> chooseTheme()
                    1 -> chooseSpeedStyle()
                    2 -> toggleYouTube()
                    3 -> showAllApps()
                    4 -> chooseYouTubeSize()
                    5 -> checkForUpdate()
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun chooseTheme() {
        AlertDialog.Builder(this)
            .setTitle("اختر الثيم والخلفية")
            .setSingleChoiceItems(themeNames, themeIndex) { dialog, which ->
                themeIndex = which
                getSharedPreferences("basil_dashboard", MODE_PRIVATE).edit().putInt("theme", which).apply()
                applyThemeBackground()
                dialog.dismiss()
                Toast.makeText(this, "تم تغيير الثيم", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun chooseSpeedStyle() {
        val names = arrayOf("رقمي شفاف", "قوس دائري", "شريط أفقي", "مؤشر طولي")
        AlertDialog.Builder(this)
            .setTitle("شكل عداد السرعة")
            .setSingleChoiceItems(names, speedStyle) { dialog, which ->
                speedStyle = which
                speedText.textSize = when (which) { 1 -> 82f; 2 -> 68f; 3 -> 76f; else -> 108f }
                gaugeOverlay.setStyle(which)
                speedText.background = when (which) {
                    1 -> GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.argb(12, 255, 255, 255))
                        setStroke(dp(3), accent())
                    }
                    2 -> GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(24).toFloat()
                        setColor(Color.argb(18, 255, 255, 255))
                        setStroke(dp(2), accent())
                    }
                    3 -> GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.argb(14, 255, 255, 255))
                        setStroke(dp(2), accent())
                    }
                    else -> null
                }
                speedText.setPadding(dp(18), dp(4), dp(18), dp(4))
                gaugeOverlay.invalidate()
                getSharedPreferences("basil_dashboard", MODE_PRIVATE).edit().putInt("speed_style", which).apply()
                dialog.dismiss()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun toggleYouTube() {
        if (youtubeOpen) {
            closeYouTube()
            return
        }
        val layer = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(165, 0, 0, 0))
            isClickable = false
        }
        val browser = createYouTubeBrowser()
        youtubeWebView = browser
        browser.setOnClickListener { }
        layer.addView(browser, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        val close = TextView(this).apply {
            text = "✕"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.argb(130, 10, 20, 30))
                shape = GradientDrawable.OVAL
            }
            isClickable = true
            isFocusable = true
            elevation = dp(24).toFloat()
            setOnClickListener { closeYouTube() }
        }
        layer.addView(close, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(12); rightMargin = dp(12)
        })
        rootFrame.addView(layer, FrameLayout.LayoutParams(-1, -1))
        youtubeLayer = layer
        youtubeOpen = true
        layer.post {
            val w = rootFrame.width
            val h = rootFrame.height
            val width = (w * (youtubeScale / 100f)).toInt().coerceAtMost(dp(1400))
            val height = (h * (youtubeScale / 100f)).toInt().coerceAtMost(dp(900))
            val params = browser.layoutParams as FrameLayout.LayoutParams
            params.width = width
            params.height = height
            browser.layoutParams = params
            browser.background = null
            browser.elevation = dp(12).toFloat()
        }
    }

    private fun closeYouTube() {
        val browser = youtubeWebView
        browser?.onPause()
        browser?.evaluateJavascript("(function(){document.querySelectorAll('video,audio').forEach(function(m){try{m.pause();m.currentTime=0;}catch(e){}});if(navigator.mediaSession){navigator.mediaSession.playbackState='none';}})();", null)
        browser?.stopLoading()
        browser?.loadUrl("about:blank")
        browser?.clearHistory()
        WebView.pauseTimers()
        youtubeLayer?.let { rootFrame.removeView(it) }
        youtubeLayer = null
        youtubeWebView = null
        youtubeOpen = false
        browser?.postDelayed({ try { browser.removeAllViews(); browser.destroy() } catch (_: Exception) {} }, 120)
    }
    private fun chooseYouTubeSize() {
        val seek = SeekBar(this).apply { max = 55; progress = youtubeScale - 40 }
        val label = TextView(this).apply { text = "حجم YouTube: $youtubeScale%"; setTextColor(Color.WHITE) }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) { youtubeScale = value + 40; label.text = "حجم YouTube: $youtubeScale%"; resizeYouTubeWindow() }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8)); addView(label); addView(seek) }
        AlertDialog.Builder(this).setTitle("التحكم بحجم YouTube").setView(box).setPositiveButton("حفظ") { _, _ -> getSharedPreferences("basil_dashboard", MODE_PRIVATE).edit().putInt("youtube_scale", youtubeScale).apply() }.setNegativeButton("إغلاق", null).show()
    }
    private fun resizeYouTubeWindow() {
        val browser = youtubeWebView ?: return
        val params = browser.layoutParams as? FrameLayout.LayoutParams ?: return
        params.width = (rootFrame.width * youtubeScale / 100f).toInt()
        params.height = (rootFrame.height * youtubeScale / 100f).toInt()
        browser.layoutParams = params
    }
    private fun checkForUpdate() {
        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/algaberahmad93-oss/BASIL-AUTO/releases")))
    }
    private fun createYouTubeBrowser(): WebView =
        WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            loadUrl("https://m.youtube.com")
        }

    private fun showMusicHint() {
        Toast.makeText(this, "يمكن فتح مشغل الموسيقى من اختصارات التطبيقات", Toast.LENGTH_SHORT).show()
    }

    private fun refreshAppLists(columns: Int) {
        if (!::appGrid.isInitialized) return
        val apps = installedApps()
        appGrid.removeAllViews()
        apps.take(columns).forEach { info ->
            appGrid.addView(appTile(info.loadLabel(packageManager).toString(), info.loadIcon(packageManager)) {
                openApp(info.activityInfo.packageName)
            }, LinearLayout.LayoutParams(0, dp(60), 1f))
        }
    }

    private fun installedApps() = try {
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()) }
    } catch (_: Exception) { emptyList() }

    private fun showAllApps() {
        val apps = installedApps()
        if (apps.isEmpty()) {
            Toast.makeText(this, "لا توجد تطبيقات قابلة للتشغيل", Toast.LENGTH_SHORT).show()
            return
        }
        lateinit var dialog: AlertDialog
        val grid = GridView(this).apply {
            numColumns = 4
            horizontalSpacing = dp(8)
            verticalSpacing = dp(10)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            columnWidth = dp(76)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            clipToPadding = false
            adapter = object : android.widget.BaseAdapter() {
                override fun getCount() = apps.size
                override fun getItem(position: Int) = apps[position]
                override fun getItemId(position: Int) = position.toLong()
                override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup?): View {
                    val info = apps[position]
                    val tile = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(4), dp(8), dp(4), dp(8))
                        background = GradientDrawable().apply {
                            setColor(Color.argb(24, 255, 255, 255))
                            setStroke(dp(1), Color.argb(65, 255, 255, 255))
                            cornerRadius = dp(12).toFloat()
                        }
                    }
                    tile.removeAllViews()
                    val icon = ImageView(this@MainActivity).apply {
                        setImageDrawable(info.loadIcon(packageManager))
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    tile.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
                    tile.addView(TextView(this@MainActivity).apply {
                        text = info.loadLabel(packageManager).toString()
                        textSize = 11f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(-1, dp(34)))
                    return tile
                }
            }
            setOnItemClickListener { _, _, position, _ ->
                openApp(apps[position].activityInfo.packageName)
                dialog.dismiss()
            }
        }
        dialog = AlertDialog.Builder(this)
            .setTitle("التطبيقات — اختر تطبيقاً")
            .setView(grid)
            .setNegativeButton("إغلاق", null)
            .create()
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.88f).toInt(),
            (resources.displayMetrics.heightPixels * 0.82f).toInt())
    }

    private enum class SettingsPanel { WIFI, BLUETOOTH }

    private fun openSystemSettings(panel: SettingsPanel) {
        val action = when (panel) {
            SettingsPanel.WIFI -> Settings.ACTION_WIFI_SETTINGS
            SettingsPanel.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
        }
        try {
            startActivity(Intent(action))
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            catch (_: Exception) {
                Toast.makeText(this, "تعذر فتح إعدادات الجهاز", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun refreshConnectivityStatus() {
        if (::wifiStatusText.isInitialized) {
            val enabled = try {
                @Suppress("DEPRECATION")
                (applicationContext.getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager).isWifiEnabled
            } catch (_: Exception) { false }
            wifiStatusText.text = if (enabled) "Wi-Fi ✓" else "Wi-Fi"
        }
        if (::bluetoothStatusText.isInitialized) {
            val enabled = try {
                @Suppress("DEPRECATION")
                android.bluetooth.BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
            } catch (_: Exception) { false }
            bluetoothStatusText.text = if (enabled) "Bluetooth ✓" else "Bluetooth"
        }
    }

    override fun onResume() {
        super.onResume()
        if (::wifiStatusText.isInitialized) refreshConnectivityStatus()
    }

    private fun appTile(label: String, icon: Drawable, click: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val image = ImageView(this@MainActivity).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            addView(image, LinearLayout.LayoutParams(dp(34), dp(34)))
            addView(TextView(this@MainActivity).apply {
                text = label
                textSize = 10f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(-1, dp(22)))
            setOnClickListener { click() }
        }

    private fun openApp(packageName: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) startActivity(launch)
        else Toast.makeText(this, "تعذر فتح التطبيق", Toast.LENGTH_SHORT).show()
    }

    private fun requestGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 100)
            gpsText.text = "امنح إذن الموقع لقياس السرعة"
            return
        }
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this)
                gpsText.text = "GPS متصل"
            } else gpsText.text = "فعّل GPS"
        } catch (_: SecurityException) { gpsText.text = "إذن الموقع غير متاح" }
    }

    override fun onLocationChanged(location: Location) {
        val speed = if (location.hasSpeed()) location.speed * 3.6f else 0f
        speedText.text = String.format(Locale.US, "%.0f", speed)
        if (::gaugeOverlay.isInitialized) gaugeOverlay.setSpeed(speed)
        gpsText.text = "دقة GPS ±${location.accuracy.toInt()} م"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) requestGps()
        else if (::gpsText.isInitialized) gpsText.text = "لم يتم منح إذن الموقع"
    }

    override fun onProviderEnabled(provider: String) { if (::gpsText.isInitialized) gpsText.text = "GPS يعمل" }
    override fun onProviderDisabled(provider: String) { if (::gpsText.isInitialized) gpsText.text = "GPS متوقف" }

    override fun onDestroy() {
        handler.removeCallbacks(refreshTask)
        try { locationManager.removeUpdates(this) } catch (_: Exception) { }
        youtubeWebView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
        youtubeWebView = null
        super.onDestroy()
    }
}


/** Transparent GPS speed gauge decorations; no card or opaque panel. */
private class SpeedGaugeOverlay(
    context: android.content.Context,
    private var style: Int,
    private val accentColor: Int
) : View(context) {
    private val track = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(75, 255, 255, 255)
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private val progress = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private var speed = 0f

    fun setStyle(value: Int) { style = value.coerceIn(0, 3); invalidate() }
    fun setSpeed(value: Float) { speed = value.coerceIn(0f, 240f); invalidate() }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        if (style == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val stroke = (resources.displayMetrics.density * 4f).coerceAtLeast(3f)
        track.strokeWidth = stroke
        progress.strokeWidth = stroke
        val fraction = (speed / 180f).coerceIn(0f, 1f)
        when (style) {
            1 -> {
                val cx = w / 2f
                val cy = h / 2f
                val radius = (h * 0.235f).coerceAtMost(w * 0.20f)
                val oval = android.graphics.RectF(cx-radius, cy-radius, cx+radius, cy+radius)
                canvas.drawArc(oval, 135f, 270f, false, track)
                val colors = intArrayOf(Color.rgb(38, 205, 132), Color.rgb(232, 205, 74), Color.rgb(255, 151, 62), Color.rgb(235, 76, 76))
                val ticks = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = stroke }
                for (i in colors.indices) { ticks.color = colors[i]; canvas.drawArc(oval, 135f + i * 67.5f, 67.5f, false, ticks) }
                progress.color = when { speed < 60f -> colors[0]; speed < 110f -> colors[1]; speed < 150f -> colors[2]; else -> colors[3] }
                canvas.drawArc(oval, 135f, 270f * fraction, false, progress)
            }
            2 -> {
                val left = w * 0.34f
                val right = w * 0.66f
                val y = h * 0.70f
                canvas.drawLine(left, y, right, y, track)
                canvas.drawLine(left, y, left + (right-left)*fraction, y, progress)
            }
            3 -> {
                val x = w * 0.72f
                val top = h * 0.35f
                val bottom = h * 0.66f
                canvas.drawLine(x, bottom, x, top, track)
                canvas.drawLine(x, bottom, x, bottom - (bottom-top)*fraction, progress)
            }
        }
    }
}
