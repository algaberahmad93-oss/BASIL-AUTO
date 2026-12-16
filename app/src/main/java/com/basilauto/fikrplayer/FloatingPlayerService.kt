package com.basilauto.velofloat

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class FloatingPlayerService : Service() {
    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var player: WebView? = null
    private var params: WindowManager.LayoutParams? = null
    private var fullScreen = false
    private var controls: LinearLayout? = null
    private var savedWidth = 0
    private var savedHeight = 0

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (root == null) createPlayer()
        return START_STICKY
    }

    private fun startAsForeground() {
        val id = "velo_float"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(id, "Velo Float", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val closeIntent = Intent(this, FloatingPlayerService::class.java).setAction(ACTION_CLOSE)
        val pending = PendingIntent.getService(this, 42, closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, id) else Notification.Builder(this)
        val notification = builder.setContentTitle("Velo Float")
            .setContentText("الفيديو يعمل في النافذة العائمة")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إغلاق المشغل", pending)
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(41, notification)
    }

    private fun createPlayer() {
        val web = PlayerTransfer.take() ?: WebView(applicationContext).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            loadUrl("https://m.youtube.com/")
        }
        (web.parent as? android.view.ViewGroup)?.removeView(web)
        web.onResume()
        web.resumeTimers()
        player = web

        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = true
            clipToPadding = true
            addView(web, FrameLayout.LayoutParams(-1, -1))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0x99000000.toInt())
            gravity = Gravity.CENTER
        }
        controls = bar
        addControl(bar, "×") { stopSelf() }
        addControl(bar, "⛶") { toggleFullScreen() }
        addControl(bar, "+") { resize(1.18f) }
        addControl(bar, "−") { resize(0.84f) }
        val dragHandle = addControl(bar, "↕") { }
        val barParams = FrameLayout.LayoutParams(-1, dp(36), Gravity.TOP)
        frame.addView(bar, barParams)
        dragHandle.setOnTouchListener { _, event ->
            val lp = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { dragX = event.rawX; dragY = event.rawY; startX = lp.x; startY = lp.y; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (event.rawX - dragX).toInt()
                    lp.y = startY + (event.rawY - dragY).toInt()
                    root?.let { try { wm.updateViewLayout(it, lp) } catch (_: Exception) {} }
                    true
                }
                else -> false
            }
        }
        val (w, h) = compactSize()
        savedWidth = w; savedHeight = h
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        params = WindowManager.LayoutParams(
            w, h, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0; y = 0
        }
        root = frame
        wm.addView(frame, params)
    }

    private var dragX = 0f
    private var dragY = 0f
    private var startX = 0
    private var startY = 0

    private fun addControl(bar: LinearLayout, label: String, action: () -> Unit): TextView {
        val button = TextView(this).apply {
            text = label
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener { action() }
        }
        bar.addView(button, LinearLayout.LayoutParams(0, -1, 1f))
        return button
    }

    private fun toggleFullScreen() {
        val lp = params ?: return
        if (!fullScreen) {
            savedWidth = lp.width; savedHeight = lp.height
            lp.width = WindowManager.LayoutParams.MATCH_PARENT
            lp.height = WindowManager.LayoutParams.MATCH_PARENT
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = 0; lp.y = 0
            fullScreen = true
        } else {
            lp.width = savedWidth.coerceAtLeast(dp(180))
            lp.height = savedHeight.coerceAtLeast(dp(100))
            lp.gravity = Gravity.TOP or Gravity.START
            fullScreen = false
        }
        root?.let { try { wm.updateViewLayout(it, lp) } catch (_: Exception) {} }
    }

    private fun resize(factor: Float) {
        if (fullScreen) return
        val lp = params ?: return
        lp.width = (lp.width * factor).toInt().coerceIn(dp(180), resources.displayMetrics.widthPixels)
        lp.height = lp.width * 9 / 16
        savedWidth = lp.width; savedHeight = lp.height
        root?.let { try { wm.updateViewLayout(it, lp) } catch (_: Exception) {} }
    }

    private fun compactSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val w = (dm.widthPixels * 0.52f).toInt().coerceAtLeast(dp(180))
        return w to (w * 9 / 16 + dp(36))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!fullScreen) {
            val (w, h) = compactSize()
            params?.width = w; params?.height = h
            savedWidth = w; savedHeight = h
            root?.let { try { wm.updateViewLayout(it, params) } catch (_: Exception) {} }
        }
    }

    override fun onDestroy() {
        try {
            player?.onPause()
            player?.stopLoading()
            player?.removeAllViews()
            player?.destroy()
        } catch (_: Exception) {}
        try { root?.let { wm.removeView(it) } } catch (_: Exception) {}
        root = null; player = null
        stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_CLOSE = "com.basilauto.velofloat.CLOSE"
    }
}