package com.basild.auto

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.content.res.ColorStateList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), LocationListener {
    private lateinit var speedText: TextView
    private lateinit var statusText: TextView
    private lateinit var locationManager: LocationManager
    private val handler = Handler(Looper.getMainLooper())

    private val clockTask = object : Runnable {
        override fun run() {
            findViewById<TextView>(VIEW_CLOCK_ID)?.text =
                SimpleDateFormat("HH:mm  |  EEE, dd MMM", Locale.getDefault()).format(Date())
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        buildDashboard()
        handler.post(clockTask)
        requestGps()
    }

    // Rebuild using the new orientation and available screen space after rotation.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        buildDashboard()
    }

    private fun buildDashboard() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(if (landscape) 22 else 16), dp(10), dp(if (landscape) 22 else 16), dp(8))
            setBackgroundColor(Color.rgb(9, 15, 25))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "BASIL AUTO"
            textSize = if (landscape) 22f else 20f
            setTextColor(Color.rgb(235, 190, 90))
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        }
        val clock = TextView(this).apply {
            id = VIEW_CLOCK_ID
            text = "--:--"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(clock, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(48)))

        val content = LinearLayout(this).apply {
            orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }

        val speedPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(18, 29, 43))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        speedPanel.addView(TextView(this).apply {
            text = "GPS SPEED"
            textSize = 13f
            setTextColor(Color.LTGRAY)
        })
        speedText = TextView(this).apply {
            text = "--"
            textSize = if (landscape) 70f else 62f
            setTextColor(Color.rgb(235, 190, 90))
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        speedPanel.addView(speedText)
        speedPanel.addView(TextView(this).apply {
            text = "KM/H"
            textSize = 14f
            setTextColor(Color.WHITE)
        })
        statusText = TextView(this).apply {
            text = "بانتظار إشارة GPS"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        speedPanel.addView(statusText)

        val shortcuts = LinearLayout(this).apply {
            orientation = if (landscape) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(if (landscape) dp(12) else 0, if (landscape) 0 else dp(8), 0, 0)
        }
        val buttons = listOf(
            actionButton("GOOGLE MAPS") {
                launchOrWeb("com.google.android.apps.maps", "https://maps.google.com")
            },
            actionButton("YOUTUBE") {
                launchOrWeb("com.google.android.youtube", "https://www.youtube.com")
            },
            actionButton("إعدادات الموقع") {
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
        )
        buttons.forEach { button ->
            val params = if (landscape) {
                LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(7) }
            } else {
                LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    marginEnd = dp(5)
                }
            }
            shortcuts.addView(button, params)
        }

        if (landscape) {
            content.addView(speedPanel, LinearLayout.LayoutParams(0, -1, 1.2f))
            content.addView(shortcuts, LinearLayout.LayoutParams(0, -2, 1f))
        } else {
            content.addView(speedPanel, LinearLayout.LayoutParams(-1, 0, 1f))
            content.addView(shortcuts, LinearLayout.LayoutParams(-1, -2))
        }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "واجهة قيادة • GPS • اختصارات التطبيقات"
            textSize = 11f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, dp(24)))
        setContentView(root)
    }

    private fun actionButton(title: String, action: () -> Unit): Button =
        Button(this).apply {
            text = title
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.rgb(32, 49, 68))
            setOnClickListener { action() }
        }

    private fun launchOrWeb(packageName: String, url: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) startActivity(launch)
        else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun requestGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 100)
            statusText.text = "امنح إذن الموقع لقياس السرعة"
            return
        }
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this)
                statusText.text = "GPS متصل - بانتظار الحركة"
            } else statusText.text = "فعّل GPS من إعدادات الموقع"
        } catch (_: SecurityException) {
            statusText.text = "إذن الموقع غير متاح"
        }
    }

    override fun onLocationChanged(location: Location) {
        val speed = if (location.hasSpeed()) location.speed * 3.6f else 0f
        speedText.text = String.format(Locale.US, "%.0f", speed)
        statusText.text = "دقة GPS: ±" + location.accuracy.toInt() + " متر"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) requestGps()
        else statusText.text = "لم يتم منح إذن الموقع"
    }

    override fun onProviderEnabled(provider: String) { statusText.text = "GPS يعمل" }
    override fun onProviderDisabled(provider: String) { statusText.text = "GPS متوقف" }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(clockTask)
        try { locationManager.removeUpdates(this) } catch (_: Exception) { }
    }

    companion object { private const val VIEW_CLOCK_ID = 0x7f010001 }
}
