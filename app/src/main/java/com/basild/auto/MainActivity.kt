package com.basild.auto

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import android.content.res.ColorStateList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), LocationListener {
    private lateinit var locationManager: LocationManager
    private lateinit var speedText: TextView
    private lateinit var gpsText: TextView
    private lateinit var clockText: TextView
    private lateinit var dhikrText: TextView
    private lateinit var appGrid: LinearLayout
    private var youtubeWebView: WebView? = null
    private var mapsWebView: WebView? = null
    private lateinit var browserRow: LinearLayout
    private lateinit var youtubeToggle: Button
    private lateinit var mapsToggle: Button
    private val handler = Handler(Looper.getMainLooper())
    private var dhikrIndex = 0

    private val adhkar = listOf(
        "سبحان الله وبحمده، سبحان الله العظيم",
        "أستغفر الله وأتوب إليه",
        "لا حول ولا قوة إلا بالله",
        "اللهم صل وسلم على نبينا محمد",
        "سبحان الله، والحمد لله، ولا إله إلا الله، والله أكبر",
        "اللهم اغفر لي ولوالدي وللمؤمنين"
    )

    private val refreshTask = object : Runnable {
        override fun run() {
            if (::clockText.isInitialized) {
                clockText.text = SimpleDateFormat("HH:mm  |  EEE  dd MMM", Locale.getDefault()).format(Date())
            }
            if (::dhikrText.isInitialized) {
                dhikrText.text = adhkar[dhikrIndex % adhkar.size]
                dhikrIndex++
            }
            handler.postDelayed(this, 15000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        buildDashboard()
        handler.post(refreshTask)
        requestGps()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun gold() = Color.rgb(235, 190, 90)
    private fun panel() = Color.rgb(20, 32, 47)

    private fun buildDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(5), dp(10), dp(6))
            setBackgroundColor(Color.rgb(7, 13, 22))
        }

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "BASIL AUTO"
            textSize = 20f
            setTextColor(gold())
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, dp(38), 1f))
        clockText = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        header.addView(clockText)
        root.addView(header, LinearLayout.LayoutParams(-1, dp(40)))

        val mainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val speedPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = rounded(panel(), 18)
        }
        speedPanel.addView(TextView(this).apply {
            text = "GPS SPEED"
            textSize = 12f
            setTextColor(Color.LTGRAY)
        })
        speedText = TextView(this).apply {
            text = "--"
            textSize = 62f
            setTextColor(gold())
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        speedPanel.addView(speedText)
        speedPanel.addView(TextView(this).apply {
            text = "KM/H"
            textSize = 13f
            setTextColor(Color.WHITE)
        })
        gpsText = TextView(this).apply {
            text = "بانتظار إشارة GPS"
            textSize = 10f
            setTextColor(Color.LTGRAY)
        }
        speedPanel.addView(gpsText)
        mainRow.addView(speedPanel, LinearLayout.LayoutParams(0, -1, 0.9f).apply {
            marginEnd = dp(8)
        })

        val infoColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val dhikrPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = rounded(Color.rgb(26, 38, 48), 14)
        }
        dhikrPanel.addView(TextView(this).apply {
            text = "ذِكْرٌ طَيِّب"
            textSize = 11f
            setTextColor(gold())
        })
        dhikrText = TextView(this).apply {
            text = adhkar[0]
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
        }
        dhikrPanel.addView(dhikrText)
        infoColumn.addView(dhikrPanel, LinearLayout.LayoutParams(-1, dp(58)).apply {
            bottomMargin = dp(5)
        })

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER }
        mapsToggle = actionButton("إخفاء الخريطة") { toggleEmbeddedPanel(false) }
        youtubeToggle = actionButton("إخفاء YouTube") { toggleEmbeddedPanel(true) }
        actions.addView(mapsToggle, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) })
        actions.addView(youtubeToggle, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) })
        actions.addView(actionButton("التطبيقات") {
            showAllApps()
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        infoColumn.addView(actions, LinearLayout.LayoutParams(-1, dp(46)).apply {
            bottomMargin = dp(5)
        })

        browserRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        mapsWebView = createEmbeddedBrowser("https://maps.google.com/maps?output=embed")
        youtubeWebView = createEmbeddedBrowser("https://m.youtube.com")
        browserRow.addView(mapsWebView, LinearLayout.LayoutParams(0, -1, 1f).apply {
            marginEnd = dp(4)
        })
        browserRow.addView(youtubeWebView, LinearLayout.LayoutParams(0, -1, 1f))
        infoColumn.addView(browserRow, LinearLayout.LayoutParams(-1, 0, 1f))
        mainRow.addView(infoColumn, LinearLayout.LayoutParams(0, -1, 1.1f))
        root.addView(mainRow, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            bottomMargin = dp(7)
        })

        val appTitle = TextView(this).apply {
            text = "اختصارات التطبيقات"
            textSize = 12f
            setTextColor(gold())
            gravity = Gravity.CENTER_VERTICAL
        }
        root.addView(appTitle, LinearLayout.LayoutParams(-1, dp(20)))
        appGrid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        root.addView(appGrid, LinearLayout.LayoutParams(-1, dp(68)))

        setContentView(root)
        refreshAppLists(6)
    }

    private fun sectionHeader(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(3), dp(2), dp(2))
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 15f
                setTextColor(gold())
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 10f
                setTextColor(Color.GRAY)
            })
        }

    private fun refreshAppLists(columns: Int) {
        if (!::appGrid.isInitialized) return
        val apps = installedApps()
        appGrid.removeAllViews()
        apps.take(columns).forEach { info ->
            val tile = appTile(info.loadLabel(packageManager).toString(), info.loadIcon(packageManager)) {
                openApp(info.activityInfo.packageName)
            }
            appGrid.addView(tile, LinearLayout.LayoutParams(0, dp(66), 1f))
        }
        if (apps.isEmpty()) {
            appGrid.addView(TextView(this).apply {
                text = "لم يتم العثور على تطبيقات"
                setTextColor(Color.LTGRAY)
                gravity = Gravity.CENTER
            })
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
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("كل التطبيقات")
            .setItems(labels) { _, which -> openApp(apps[which].activityInfo.packageName) }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun appTile(label: String, icon: Drawable, click: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(3), dp(3), dp(3))
            val image = ImageView(this@MainActivity).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            addView(image, LinearLayout.LayoutParams(dp(36), dp(36)))
            addView(TextView(this@MainActivity).apply {
                text = label
                textSize = 10f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(-1, dp(24)))
            setOnClickListener { click() }
        }

    private fun rounded(color: Int, radius: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.rgb(35, 53, 72))
            setOnClickListener { action() }
        }

    private fun createEmbeddedBrowser(url: String): WebView =
        WebView(this).apply {
            setBackgroundColor(Color.rgb(12, 18, 27))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            loadUrl(url)
        }

    private fun toggleEmbeddedPanel(isYoutube: Boolean) {
        if (!::browserRow.isInitialized) return
        if (isYoutube) {
            val view = youtubeWebView ?: return
            val show = view.visibility != View.VISIBLE
            view.visibility = if (show) View.VISIBLE else View.GONE
            youtubeToggle.text = if (show) "إخفاء YouTube" else "عرض YouTube"
        } else {
            val view = mapsWebView ?: return
            val show = view.visibility != View.VISIBLE
            view.visibility = if (show) View.VISIBLE else View.GONE
            mapsToggle.text = if (show) "إخفاء الخريطة" else "عرض الخريطة"
        }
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
                gpsText.text = "GPS متصل - بانتظار الحركة"
            } else gpsText.text = "فعّل GPS من إعدادات الموقع"
        } catch (_: SecurityException) { gpsText.text = "إذن الموقع غير متاح" }
    }

    override fun onLocationChanged(location: Location) {
        val speed = if (location.hasSpeed()) location.speed * 3.6f else 0f
        speedText.text = String.format(Locale.US, "%.0f", speed)
        gpsText.text = "دقة GPS: ±${location.accuracy.toInt()} متر"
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
        mapsWebView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
        youtubeWebView = null
        mapsWebView = null
        super.onDestroy()
    }
}
