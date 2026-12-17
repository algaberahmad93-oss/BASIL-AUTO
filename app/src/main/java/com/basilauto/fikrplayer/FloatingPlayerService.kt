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
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import kotlin.math.hypot

/** Borderless video surface. Gestures: long-press drag, pinch resize, double-tap fullscreen. */
class FloatingPlayerService : Service() {
    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var player: WebView? = null
    private var params: WindowManager.LayoutParams? = null
    private var fullScreen = false
    private var savedWidth = 0
    private var savedHeight = 0
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var downTime = 0L
    private var lastTap = 0L
    private var pinchDistance = 0f
    private var pinchWidth = 0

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
        val id = "greenlite_float"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(id, "GreenLite Float", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val closeIntent = Intent(this, FloatingPlayerService::class.java).setAction(ACTION_CLOSE)
        val pending = PendingIntent.getService(this, 42, closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, id) else Notification.Builder(this)
        val notification = builder.setContentTitle("GreenLite Float")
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
        // WebView is the touch target, so listen here to see gestures while
        // returning false keeps its own playback/search controls interactive.
        web.setOnTouchListener { _, event ->
            handleGesture(event)
            false
        }

        val surface = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = true
            clipToPadding = true
            addView(web, FrameLayout.LayoutParams(-1, -1))
        }
        surface.setOnTouchListener { _, event ->
            handleGesture(event)
            false // let YouTube/WebView receive normal taps and playback controls
        }

        val (w, h) = compactSize()
        savedWidth = w
        savedHeight = h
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
            x = 0
            y = 0
        }
        root = surface
        wm.addView(surface, params)
    }

    private fun handleGesture(e: MotionEvent) {
        val lp = params ?: return
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                startX = lp.x
                startY = lp.y
                downTime = e.eventTime
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.pointerCount >= 2) {
                    pinchDistance = span(e)
                    pinchWidth = lp.width
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2 && pinchDistance > 0f) {
                    val ratio = span(e) / pinchDistance
                    lp.width = (pinchWidth * ratio).toInt().coerceIn(dp(150), resources.displayMetrics.widthPixels)
                    lp.height = lp.width * 9 / 16
                    savedWidth = lp.width
                    savedHeight = lp.height
                    updateLayout()
                } else if (e.eventTime - downTime > 360) {
                    lp.x = startX + (e.rawX - downX).toInt()
                    lp.y = startY + (e.rawY - downY).toInt()
                    updateLayout()
                }
            }
            MotionEvent.ACTION_POINTER_UP -> pinchDistance = 0f
            MotionEvent.ACTION_UP -> {
                val duration = e.eventTime - downTime
                val dx = e.rawX - downX
                val dy = e.rawY - downY
                if (duration < 350 && kotlin.math.abs(dx) < dp(24) && kotlin.math.abs(dy) < dp(24)) {
                    if (e.eventTime - lastTap < 320) toggleFullScreen()
                    lastTap = e.eventTime
                }
                pinchDistance = 0f
            }
        }
    }

    private fun span(e: MotionEvent): Float {
        if (e.pointerCount < 2) return 0f
        return hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
    }

    private fun toggleFullScreen() {
        val lp = params ?: return
        if (!fullScreen) {
            savedWidth = lp.width
            savedHeight = lp.height
            lp.width = WindowManager.LayoutParams.MATCH_PARENT
            lp.height = WindowManager.LayoutParams.MATCH_PARENT
            lp.x = 0
            lp.y = 0
            fullScreen = true
        } else {
            lp.width = savedWidth.coerceAtLeast(dp(150))
            lp.height = savedHeight.coerceAtLeast(dp(84))
            fullScreen = false
        }
        updateLayout()
    }

    private fun updateLayout() {
        root?.let { try { wm.updateViewLayout(it, params) } catch (_: Exception) {} }
    }

    private fun compactSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val w = (dm.widthPixels * 0.52f).toInt().coerceAtLeast(dp(150))
        return w to (w * 9 / 16)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!fullScreen) {
            val (w, h) = compactSize()
            params?.width = w
            params?.height = h
            savedWidth = w
            savedHeight = h
            updateLayout()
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
        root = null
        player = null
        stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_CLOSE = "com.basilauto.greenlitefloat.CLOSE"
    }
}
