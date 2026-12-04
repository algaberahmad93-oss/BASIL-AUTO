package com.basild.auto

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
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
    private lateinit var favoriteRow: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("basil_auto", MODE_PRIVATE) }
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
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(10))
            setBackgroundColor(Color.rgb(7, 13, 22))
        }

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "BASIL AUTO"
            textSize = 22f
            setTextColor(gold())
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        clockText = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        header.addView(clockText)
        root.addView(header)

        val speedPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(panel(), 18)
        }
        speedPanel.addView(TextView(this).apply {
            text = "GPS SPEED"
            textSize = 12f
            setTextColor(Color.LTGRAY)
        })
        speedText = TextView(this).apply {
            text = "--"
            textSize = if (landscape) 58f else 54f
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
            textSize = 11f
            setTextColor(Color.LTGRAY)
        }
        speedPanel.addView(gpsText)
        root.addView(speedPanel, LinearLayout.LayoutParams(-1, if (landscape) dp(135) else dp(142)).apply {
            bottomMargin = dp(8)
        })

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER }
        actions.addView(actionButton("خرائط Google") {
            launchOrWeb("com.google.android.apps.maps", "https://maps.google.com")
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(5) })
        actions.addView(actionButton("YouTube") {
            launchOrWeb("com.google.android.youtube", "https://www.youtube.com")
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(5) })
        actions.addView(actionButton("اختيار الشاشة الرئيسية") {
            try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        root.addView(actions, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(8) })

        val dhikrPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(7), dp(10), dp(7))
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
        }
        dhikrPanel.addView(dhikrText)
        root.addView(dhikrPanel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        val favHeader = sectionHeader("تطبيقاتي المفضلة", "اضغط مطولاً على أي تطبيق لإضافته أو إزالته")
        root.addView(favHeader)
        favoriteRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(7))
        }
        root.addView(favoriteRow, LinearLayout.LayoutParams(-1, dp(76)))

        root.addView(sectionHeader("كل التطبيقات", "اضغط لفتح التطبيق • اضغط مطولاً لإضافته للمفضلة"))
        val scroll = ScrollView(this).apply { isFillViewport = false }
        appGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(appGrid)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        setContentView(root)
        refreshAppLists(if (landscape) 5 else 3)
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
        if (!::appGrid.isInitialized || !::favoriteRow.isInitialized) return
        val apps = try {
            val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            packageManager.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != packageName }
                .distinctBy { it.activityInfo.packageName }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()) }
        } catch (_: Exception) { emptyList() }

        val saved = prefs.getStringSet("favorites", emptySet())?.toMutableSet() ?: mutableSetOf()
        favoriteRow.removeAllViews()
        val favoriteApps = apps.filter { saved.contains(it.activityInfo.packageName) }.take(8)
        if (favoriteApps.isEmpty()) {
            favoriteRow.addView(TextView(this).apply {
                text = "أضف تطبيقاتك بالضغط المطوّل عليها من القائمة"
                textSize = 12f
                setTextColor(Color.LTGRAY)
            })
        } else favoriteApps.forEach { info ->
            favoriteRow.addView(appTile(info.loadLabel(packageManager).toString(), info.loadIcon(packageManager), true) {
                openApp(info.activityInfo.packageName)
            }, LinearLayout.LayoutParams(0, dp(70), 1f))
        }

        appGrid.removeAllViews()
        apps.chunked(columns).forEach { group ->
            val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            group.forEach { info ->
                val pkg = info.activityInfo.packageName
                val label = info.loadLabel(packageManager).toString()
                val tile = appTile(label, info.loadIcon(packageManager), saved.contains(pkg)) {
                    openApp(pkg)
                }
                tile.setOnLongClickListener {
                    val current = prefs.getStringSet("favorites", emptySet())?.toMutableSet() ?: mutableSetOf()
                    if (current.contains(pkg)) {
                        current.remove(pkg)
                        Toast.makeText(this, "تمت إزالة $label من المفضلة", Toast.LENGTH_SHORT).show()
                    } else {
                        current.add(pkg)
                        Toast.makeText(this, "تمت إضافة $label للمفضلة", Toast.LENGTH_SHORT).show()
                    }
                    prefs.edit().putStringSet("favorites", current).apply()
                    refreshAppLists(columns)
                    true
                }
                line.addView(tile, LinearLayout.LayoutParams(0, dp(88), 1f))
            }
            repeat(columns - group.size) { line.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            appGrid.addView(line)
        }
    }

    private fun appTile(label: String, icon: Drawable, favorite: Boolean, click: () -> Unit): LinearLayout =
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
                text = if (favorite) "★ $label" else label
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

    private fun launchOrWeb(packageName: String, url: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) startActivity(launch)
        else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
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
        super.onDestroy()
    }
}
