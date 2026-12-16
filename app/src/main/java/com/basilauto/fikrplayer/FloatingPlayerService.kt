package com.basilauto.fikrplayer

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout

class FloatingPlayerService : Service() {
    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var player: WebView? = null
    private var params: WindowManager.LayoutParams? = null
    private var fullScreen = false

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
        val id = "fikr_player"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(id, "مشغل فِكر", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val closeIntent = Intent(this, FloatingPlayerService::class.java).setAction(ACTION_CLOSE)
        val pending = PendingIntent.getService(this, 42, closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, id) else Notification.Builder(this)
        val notification = builder.setContentTitle("مشغل فِكر")
            .setContentText("الفيديو يعمل في النافذة العائمة")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إغلاق المشغل", pending)
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(41, notification)
    }

    private fun createPlayer() {
        // Reuse the exact WebView that is already playing. Never open a second YouTube page.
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
        root = frame
        val (w, h) = compactSize()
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
        wm.addView(frame, params)
    }

    private fun compactSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val w = (dm.widthPixels * 0.52f).toInt().coerceAtLeast(dp(160))
        // Keep a 16:9 video surface in either device orientation.
        return w to (w * 9 / 16)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!fullScreen) {
            val (w, h) = compactSize()
            params?.width = w
            params?.height = h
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
        root = null
        player = null
        stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_CLOSE = "com.basilauto.fikrplayer.CLOSE"
    }
}
