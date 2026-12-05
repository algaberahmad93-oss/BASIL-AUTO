package com.basild.auto

import android.Manifest
import android.os.Build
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
    private lateinit var gaugeOverlay: PremiumSpeedGauge
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var weatherText: TextView
    private lateinit var prayerBodyText: TextView
    private lateinit var dhikrText: TextView
    private lateinit var appGrid: LinearLayout
    private lateinit var wifiStatusText: TextView
    private lateinit var bluetoothStatusText: TextView
    private lateinit var rootFrame: FrameLayout
    private lateinit var dashboard: LinearLayout
    private var youtubeWebView: WebView? = null
    private var youtubeLayer: FrameLayout? = null
    private var youtubeOpen = false
    private var mapWebView: WebView? = null
    private var mapLayer: FrameLayout? = null
    private var mapOpen = false
    private var lastLocation: Location? = null
    private var lastRemoteUpdate = 0L
    private var speedLimitKmh = 100
    private var obdSocket: android.bluetooth.BluetoothSocket? = null
    @Volatile private var obdRunning = false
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
            if (::dateText.isInitialized) {
                dateText.text = SimpleDateFormat("EEEE  yyyy-MM-dd", Locale("ar")).format(Date())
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
        speedLimitKmh = prefs.getInt("speed_limit", 100).coerceIn(20, 240)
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

    private lateinit var leftDial: DashboardDial
    private lateinit var rightDial: DashboardDial

    private fun buildDashboard() {
        rootFrame = FrameLayout(this)
        dashboard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(5), dp(9), dp(5))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(2, 8, 20), Color.rgb(9, 20, 38), Color.rgb(1, 5, 14)))
        }

        fun panel(): GradientDrawable = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.argb(238, 8, 18, 34), Color.argb(218, 2, 8, 19))
        ).apply {
            setStroke(dp(1), Color.argb(210, 205, 158, 75))
            cornerRadius = dp(15).toFloat()
        }
        fun caption(value: String, size: Float = 11f): TextView = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(Color.rgb(238, 197, 115))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
        }

        // Premium top bar: controls, BASIL AUTO identity and live connection states.
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = panel()
            setPadding(dp(5), dp(2), dp(5), dp(2))
        }
        fun topButton(label: String, action: () -> Unit, width: Int = 39) {
            val b = textButton(label, action)
            b.background = GradientDrawable().apply {
                setColor(Color.argb(95, 10, 26, 48))
                setStroke(dp(1), Color.argb(145, 195, 151, 75))
                cornerRadius = dp(10).toFloat()
            }
            top.addView(b, LinearLayout.LayoutParams(dp(width), dp(34)).apply { marginEnd = dp(4) })
        }
        topButton("⌂", { showHomeInfo() })
        topButton("⚙", { showAppearanceSettings() })
        topButton("▦", { showAllApps() })
        topButton("◉", { chooseObdDevice() })
        val brand = TextView(this).apply {
            text = "♛  BASIL AUTO"
            textSize = 21f
            letterSpacing = .08f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setTextColor(Color.rgb(255, 215, 132))
            gravity = Gravity.CENTER
            setShadowLayer(9f, 0f, 0f, Color.rgb(160, 105, 30))
        }
        top.addView(brand, LinearLayout.LayoutParams(0, dp(38), 1f))
        wifiStatusText = textButton("Wi-Fi") { openSystemSettings(SettingsPanel.WIFI) }
        bluetoothStatusText = textButton("BT") { openSystemSettings(SettingsPanel.BLUETOOTH) }
        listOf(wifiStatusText, bluetoothStatusText).forEach {
            it.background = panel()
            top.addView(it, LinearLayout.LayoutParams(dp(54), dp(34)).apply { marginStart = dp(4) })
        }
        topButton("▶", { toggleYouTube() })
        topButton("MAP", { openMaps() }, 48)
        topButton("↶", { chooseTheme() })
        dashboard.addView(top, LinearLayout.LayoutParams(-1, dp(43)))

        // Three premium information panels across the upper dashboard.
        val infoRow = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        val weatherPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = panel(); setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        weatherPanel.addView(caption("الطقس والموقع"))
        weatherText = TextView(this).apply {
            text = "جار تحميل الطقس..."
            textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 2
        }
        weatherPanel.addView(weatherText)
        infoRow.addView(weatherPanel, LinearLayout.LayoutParams(0, dp(53), 1.05f).apply { marginEnd = dp(5) })

        val timePanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = panel(); setPadding(dp(5), dp(2), dp(5), dp(2))
        }
        val timeCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        clockText = TextView(this).apply {
            textSize = 28f; typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setShadowLayer(8f, 0f, 0f, Color.rgb(30, 160, 255))
        }
        dateText = TextView(this).apply {
            text = SimpleDateFormat("EEEE  yyyy-MM-dd", Locale("ar")).format(Date())
            textSize = 10f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
        }
        timeCol.addView(clockText); timeCol.addView(dateText)
        timePanel.addView(timeCol, LinearLayout.LayoutParams(-1, -1))
        infoRow.addView(timePanel, LinearLayout.LayoutParams(0, dp(53), .95f).apply { marginEnd = dp(5) })

        val prayerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = panel(); setPadding(dp(5), dp(2), dp(5), dp(2))
        }
        prayerPanel.addView(caption("مواقيت الصلاة"))
        prayerBodyText = TextView(this).apply {
            text = "بانتظار GPS"
            textSize = 10f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 2
        }
        prayerPanel.addView(prayerBodyText)
        infoRow.addView(prayerPanel, LinearLayout.LayoutParams(0, dp(53), 1.2f))
        dashboard.addView(infoRow, LinearLayout.LayoutParams(-1, dp(57)).apply { topMargin = dp(4) })

        // Main instrument cluster. Gauges remain live; center vehicle is a visual centerpiece.
        val main = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        leftDial = DashboardDial(this, "km/h", 240, Color.rgb(46, 174, 255))
        main.addView(leftDial, LinearLayout.LayoutParams(0, dp(218), 1.0f))
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.argb(100, 25, 55, 82), Color.argb(75, 4, 12, 25))).apply {
                setStroke(dp(1), Color.argb(190, 218, 170, 87))
                cornerRadius = dp(19).toFloat()
            }
            setPadding(dp(5), dp(3), dp(5), dp(3))
        }
        val modelName = caption("PREMIUM DRIVE", 10f)
        center.addView(modelName, LinearLayout.LayoutParams(-1, dp(18)))
        val car = ImageView(this).apply {
            setImageResource(R.drawable.ic_dashboard_car)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(1), dp(8), dp(1))
            elevation = dp(8).toFloat()
        }
        center.addView(car, LinearLayout.LayoutParams(-1, 0, 1f))
        val speedLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        speedText = TextView(this).apply {
            text = "0"; textSize = 42f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setShadowLayer(10f, 0f, 1f, Color.rgb(0, 155, 255))
        }
        speedUnit = TextView(this).apply {
            text = "كم/ساعة"; textSize = 12f; setTextColor(Color.rgb(240, 203, 135))
            gravity = Gravity.CENTER_VERTICAL
        }
        speedLine.addView(speedText); speedLine.addView(speedUnit)
        center.addView(speedLine)
        gpsText = TextView(this).apply {
            text = "بانتظار GPS"; textSize = 10f
            setTextColor(Color.rgb(110, 235, 170)); gravity = Gravity.CENTER
        }
        center.addView(gpsText)
        main.addView(center, LinearLayout.LayoutParams(0, dp(218), 1.22f).apply {
            setMargins(dp(4), 0, dp(4), 0)
        })
        rightDial = DashboardDial(this, "x1000 RPM", 8, Color.rgb(239, 177, 69))
        rightDial.setValueText("--")
        main.addView(rightDial, LinearLayout.LayoutParams(0, dp(218), 1.0f))
        dashboard.addView(main, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(3); bottomMargin = dp(3)
        })

        // Lower live-data strip: no invented fuel or engine values.
        val lower = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        val gpsCard = infoCard("GPS / حد السرعة", "0 كم/س  •  حد شخصي: $speedLimitKmh", 1f)
        lower.addView(gpsCard, LinearLayout.LayoutParams(0, dp(49), 1f).apply { marginEnd = dp(5) })
        gpsCard.setOnClickListener { showSpeedLimitDialog() }
        val obdCard = infoCard("المحرك", "OBD-II • بانتظار الاتصال", 1f)
        lower.addView(obdCard, LinearLayout.LayoutParams(0, dp(49), 1f).apply { marginEnd = dp(5) })
        obdCard.setOnClickListener { chooseObdDevice() }
        val dhikrCard = infoCard("ذكر ودعاء", adhkar[dhikrIndex % adhkar.size], 1.25f)
        dhikrText = dhikrCard.getChildAt(1) as TextView
        lower.addView(dhikrCard, LinearLayout.LayoutParams(0, dp(49), 1.25f))
        dashboard.addView(lower, LinearLayout.LayoutParams(-1, dp(53)))

        // Wide glass dock with clearly separated launch actions.
        val dock = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(235, 12, 20, 34), Color.argb(245, 2, 7, 16))).apply {
                setStroke(dp(1), Color.rgb(219, 170, 83))
                cornerRadius = dp(17).toFloat()
            }
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        val dockItems = listOf(
            Triple("✦", "المفضلة", { showAllApps() }),
            Triple("▶", "YouTube", { toggleYouTube() }),
            Triple("⌖", "خرائط", { openMaps() }),
            Triple("♫", "موسيقى", { openNamedApp("com.android.music") }),
            Triple("☎", "الهاتف", { openNamedApp("com.android.dialer") }),
            Triple("▦", "التطبيقات", { showAllApps() }),
            Triple("⚙", "الإعدادات", { showAppearanceSettings() }),
            Triple("⏻", "خروج", { finish() })
        )
        dockItems.forEachIndexed { index, item ->
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setOnClickListener { item.third() }
                background = GradientDrawable().apply {
                    setColor(Color.argb(65, 255, 255, 255))
                    setStroke(dp(1), Color.argb(105, 211, 166, 87))
                    cornerRadius = dp(11).toFloat()
                }
                addView(TextView(this@MainActivity).apply {
                    text = item.first; textSize = 23f; gravity = Gravity.CENTER
                    setTextColor(when (index) {
                        1 -> Color.rgb(255, 55, 55)
                        2 -> Color.rgb(55, 175, 255)
                        6, 7 -> Color.rgb(245, 190, 95)
                        else -> Color.WHITE
                    })
                })
                addView(TextView(this@MainActivity).apply {
                    text = item.second; textSize = 9f; gravity = Gravity.CENTER
                    setTextColor(Color.WHITE); maxLines = 1
                })
            }
            dock.addView(tile, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(dp(2), 0, dp(2), 0)
            })
        }
        dashboard.addView(dock, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(3) })
        rootFrame.addView(dashboard, FrameLayout.LayoutParams(-1, -1))
        setContentView(rootFrame)
    }

    private fun glassBackground(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.argb(235, 8, 18, 34), Color.argb(220, 2, 8, 19))
    ).apply {
        setStroke(dp(1), Color.argb(210, 205, 158, 75))
        cornerRadius = dp(15).toFloat()
    }

    private fun dividerView() = View(this).apply { setBackgroundColor(Color.argb(180, 90,190,255)) }

    private fun infoCard(title: String, body: String, weight: Float): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = glassBackground()
            setPadding(dp(7), dp(3), dp(7), dp(3))
        }
        card.addView(TextView(this).apply {
            text = title; textSize = 12f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(255,210,120)); typeface = Typeface.DEFAULT_BOLD
        })
        card.addView(TextView(this).apply {
            text = body; textSize = 11f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); maxLines = 3
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        return card
    }

    private fun openMaps() {
        if (mapOpen) {
            mapLayer?.visibility = View.GONE
            mapOpen = false
            return
        }
        if (mapWebView == null) {
            val layer = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
            val browser = WebView(this).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                webViewClient = WebViewClient()
            }
            mapWebView = browser
            layer.addView(browser, FrameLayout.LayoutParams(-1, -1))
            val close = textButton("✕") {
                mapLayer?.visibility = View.GONE
                mapOpen = false
            }
            layer.addView(close, FrameLayout.LayoutParams(dp(48), dp(44), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(10); rightMargin = dp(10)
            })
            rootFrame.addView(layer, FrameLayout.LayoutParams(-1, -1))
            mapLayer = layer
        }
        val loc = lastLocation
        val target = if (loc != null) "https://www.google.com/maps?q=" + loc.latitude + "," + loc.longitude + "&output=embed" else "https://www.google.com/maps?output=embed"
        mapWebView?.loadUrl(target)
        mapLayer?.visibility = View.VISIBLE
        mapOpen = true
    }
    private fun refreshLiveDataIfNeeded(location: Location) {
        val now = System.currentTimeMillis()
        if (now - lastRemoteUpdate < 15 * 60 * 1000L) return
        lastRemoteUpdate = now
        Thread {
            var weatherResult: String? = null
            var prayerResult: String? = null
            try {
                val url = java.net.URL("https://api.open-meteo.com/v1/forecast?latitude=" + location.latitude + "&longitude=" + location.longitude + "&current=temperature_2m,weather_code,wind_speed_10m")
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                val json = org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val current = json.getJSONObject("current")
                val temp = current.optDouble("temperature_2m", Double.NaN)
                val wind = current.optDouble("wind_speed_10m", Double.NaN)
                val code = current.optInt("weather_code", -1)
                val description = when (code) {
                    0 -> "صحو"
                    1, 2 -> "غائم جزئياً"
                    3 -> "غائم"
                    45, 48 -> "ضباب"
                    51, 53, 55, 56, 57 -> "رذاذ"
                    61, 63, 65, 66, 67, 80, 81, 82 -> "مطر"
                    71, 73, 75, 77, 85, 86 -> "ثلوج"
                    95, 96, 99 -> "عواصف"
                    else -> "الطقس"
                }
                weatherResult = if (temp.isNaN()) description else "☀ " + description + "  " + String.format(Locale.US, "%.1f°  | رياح %.0f كم/س", temp, wind)
                connection.disconnect()
            } catch (_: Exception) { }
            try {
                val url = java.net.URL("https://api.aladhan.com/v1/timings?latitude=" + location.latitude + "&longitude=" + location.longitude + "&method=3")
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                val json = org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val timings = json.getJSONObject("data").getJSONObject("timings")
                prayerResult = "الفجر " + timings.optString("Fajr") + "  الظهر " + timings.optString("Dhuhr") + "  العصر " + timings.optString("Asr") + "\nالمغرب " + timings.optString("Maghrib") + "  العشاء " + timings.optString("Isha")
                connection.disconnect()
            } catch (_: Exception) { }
            runOnUiThread {
                if (weatherResult != null && ::weatherText.isInitialized) weatherText.text = weatherResult
                if (prayerResult != null && ::prayerBodyText.isInitialized) prayerBodyText.text = prayerResult
                if (weatherResult == null && ::weatherText.isInitialized) weatherText.text = "تعذر تحديث الطقس — تحقق من الإنترنت"
                if (prayerResult == null && ::prayerBodyText.isInitialized) prayerBodyText.text = "تعذر تحديث المواقيت — تحقق من الإنترنت"
            }
        }.start()
    }

    private fun chooseObdDevice() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf("android.permission.BLUETOOTH_CONNECT"), 202)
            Toast.makeText(this, "اسمح بالوصول إلى Bluetooth ثم اضغط OBD مجدداً", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
            if (adapter == null || !adapter.isEnabled) {
                Toast.makeText(this, "فعّل Bluetooth أولاً", Toast.LENGTH_SHORT).show()
                return
            }
            val devices = adapter.bondedDevices.toList()
            if (devices.isEmpty()) {
                Toast.makeText(this, "اقرن محول OBD-II من إعدادات Bluetooth أولاً", Toast.LENGTH_LONG).show()
                return
            }
            val labels = devices.map { it.name + "  (" + it.address + ")" }.toTypedArray()
            AlertDialog.Builder(this).setTitle("اختر محول OBD-II المقترن")
                .setItems(labels) { _, which -> connectObd(devices[which]) }
                .setNegativeButton("إلغاء", null).show()
        } catch (_: SecurityException) {
            Toast.makeText(this, "إذن Bluetooth غير متاح", Toast.LENGTH_SHORT).show()
        }
    }

    private fun connectObd(device: android.bluetooth.BluetoothDevice) {
        obdRunning = false
        try { obdSocket?.close() } catch (_: Exception) { }
        rightDial.setValueText("LINK")
        Thread {
            var socket: android.bluetooth.BluetoothSocket? = null
            try {
                val uuid = java.util.UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                socket = device.createRfcommSocketToServiceRecord(uuid)
                socket.connect()
                obdSocket = socket
                obdRunning = true
                val connectedSocket = socket
                val stream = connectedSocket.inputStream
                val output = connectedSocket.outputStream
                fun command(value: String): String {
                    output.write((value + "\r").toByteArray(Charsets.US_ASCII))
                    output.flush()
                    val response = StringBuilder()
                    val deadline = System.currentTimeMillis() + 2500L
                    while (System.currentTimeMillis() < deadline && obdRunning) {
                        while (stream.available() > 0) {
                            val ch = stream.read()
                            if (ch == 62) return response.toString()
                            if (ch >= 0) response.append(ch.toChar())
                        }
                        Thread.sleep(25)
                    }
                    return response.toString()
                }
                command("ATZ")
                command("ATE0")
                command("ATL0")
                command("ATS0")
                command("ATH0")
                command("ATSP0")
                runOnUiThread { if (::rightDial.isInitialized) rightDial.setValueText("OBD OK") }
                while (obdRunning && connectedSocket.isConnected) {
                    val response = command("010C").replace(" ", "").replace("\r", "").replace("\n", "").uppercase(Locale.US)
                    val match = Regex("410C([0-9A-F]{4})").find(response)
                    if (match != null) {
                        val bytes = match.groupValues[1]
                        val rpm = ((bytes.substring(0, 2).toInt(16) * 256) + bytes.substring(2, 4).toInt(16)) / 4
                        runOnUiThread { if (::rightDial.isInitialized) rightDial.setValueText(rpm.toString()) }
                    } else if (response.contains("NODATA") || response.contains("UNABLE")) {
                        runOnUiThread { if (::rightDial.isInitialized) rightDial.setValueText("--") }
                    }
                    Thread.sleep(250)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (::rightDial.isInitialized) rightDial.setValueText("--")
                    Toast.makeText(this, "تعذر الاتصال. تحقق من توافق محول OBD-II", Toast.LENGTH_LONG).show()
                }
            } finally {
                obdRunning = false
                try { socket?.close() } catch (_: Exception) { }
                if (obdSocket === socket) obdSocket = null
            }
        }.start()
    }

    private fun openStore() = openNamedApp("com.android.vending")
    private fun openNamedApp(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) startActivity(intent)
        else Toast.makeText(this, "التطبيق غير مثبت على الجهاز", Toast.LENGTH_SHORT).show()
    }
    private fun showHomeInfo() {
        Toast.makeText(this, "BASIL AUTO — لوحة قيادة السيارة", Toast.LENGTH_SHORT).show()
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
            "حد السرعة والتنبيه",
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
                    5 -> chooseSpeedLimit()
                    6 -> checkForUpdate()
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun chooseSpeedLimit() {
        val field = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(speedLimitKmh.toString())
            setSelection(text.length)
            hint = "كم/ساعة"
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
            addView(TextView(this@MainActivity).apply {
                text = "أدخل الحد الذي تريد تنبيهك عند تجاوزه (20–240 كم/ساعة)"
                setTextColor(Color.WHITE)
            })
            addView(field)
        }
        AlertDialog.Builder(this).setTitle("حد السرعة")
            .setView(wrap)
            .setPositiveButton("حفظ") { _, _ ->
                val value = field.text.toString().toIntOrNull()
                if (value != null && value in 20..240) {
                    speedLimitKmh = value
                    getSharedPreferences("basil_dashboard", MODE_PRIVATE).edit().putInt("speed_limit", value).apply()
                    Toast.makeText(this, "تم حفظ حد السرعة: $value", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, "أدخل رقماً بين 20 و240", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("إلغاء", null).show()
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
                if (::gaugeOverlay.isInitialized) gaugeOverlay.setStyle(which)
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
        // Re-open the existing player instead of creating a second WebView.
        if (youtubeWebView != null && youtubeLayer != null) {
            youtubeLayer?.visibility = View.VISIBLE
            youtubeOpen = true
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
        // The X button only hides the YouTube window. Keep the WebView alive
        // and do not pause, stop, reload, or destroy it so audio can continue.
        youtubeLayer?.visibility = View.GONE
        youtubeOpen = false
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
        lastLocation = Location(location)
        val rawSpeed = if (location.hasSpeed()) location.speed * 3.6f else 0f
        val speed = if (location.accuracy <= 35f) rawSpeed.coerceIn(0f, 260f) else 0f
        speedText.text = String.format(Locale.US, "%.0f", speed)
        if (::gaugeOverlay.isInitialized) gaugeOverlay.setSpeed(speed)
        if (::leftDial.isInitialized) leftDial.setSpeed(speed)
        gpsText.text = "دقة GPS ±${location.accuracy.toInt()} م"
        refreshLiveDataIfNeeded(location)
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
        obdRunning = false
        try { obdSocket?.close() } catch (_: Exception) { }
        obdSocket = null
        youtubeWebView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
        mapWebView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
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

private class DashboardDial(context: android.content.Context, private val unit: String, private val maxValue: Int, private val accentColor: Int) : View(context) {
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var value = 0f
    private var customValue: String? = null
    fun setSpeed(v: Float) { value = v.coerceIn(0f,maxValue.toFloat()); invalidate() }
    fun setValueText(v: String) { customValue = v; invalidate() }
    override fun onDraw(c: android.graphics.Canvas) {
        super.onDraw(c)
        val d = resources.displayMetrics.density
        val cx=width/2f; val cy=height*.55f; val r=minOf(width*.43f,height*.43f)
        val oval=android.graphics.RectF(cx-r,cy-r,cx+r,cy+r)
        p.style=android.graphics.Paint.Style.STROKE; p.strokeCap=android.graphics.Paint.Cap.ROUND
        p.strokeWidth=8f*d; p.color=android.graphics.Color.argb(70,255,255,255)
        c.drawArc(oval,135f,270f,false,p)
        p.strokeWidth=3f*d; p.color=android.graphics.Color.rgb(0,174,255)
        c.drawArc(oval,135f,270f*(value/maxValue),false,p)
        p.style=android.graphics.Paint.Style.FILL; p.textAlign=android.graphics.Paint.Align.CENTER
        p.color=android.graphics.Color.WHITE; p.textSize=13f*d
        p.typeface=android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(unit,cx,cy-r*.38f,p)
        p.textSize=38f*d; p.color=android.graphics.Color.WHITE
        c.drawText(customValue ?: String.format(java.util.Locale.US,"%.0f",value),cx,cy+13f*d,p)
        p.textSize=10f*d; p.color=android.graphics.Color.LTGRAY
        val steps=6
        for(i in 0..steps) {
            val a=Math.toRadians(135.0+i*45.0)
            val tx=cx+kotlin.math.cos(a).toFloat()*r*.77f
            val ty=cy+kotlin.math.sin(a).toFloat()*r*.77f
            c.drawText((maxValue*i/steps).toString(),tx,ty,p)
        }
    }
}
