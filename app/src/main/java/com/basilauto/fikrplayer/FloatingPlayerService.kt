package com.basilauto.fikrplayer

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.*
import android.webkit.*
import android.widget.*
import kotlin.math.min

class FloatingPlayerService : Service() {
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private var player: WebView? = null
    private var viewport: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var large = false
    private var baseW = 0
    private var baseH = 0
    private var sx = 0f
    private var sy = 0f
    private var ox = 0
    private var oy = 0

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        createPlayer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private fun startAsForeground() {
        val id = "fikr_player"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(id, "مشغل فِكر", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, id) else Notification.Builder(this)
        startForeground(
            41,
            builder.setContentTitle("مشغل فِكر")
                .setContentText("نافذة الفيديو ظاهرة")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true)
                .build()
        )
    }

    private fun createPlayer() {
        val screenW = resources.displayMetrics.widthPixels
        baseW = min((screenW * 0.70f).toInt(), dp(700))
        baseH = (baseW * 9f / 16f).toInt()
        val headerH = dp(34)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            clipChildren = true
            clipToPadding = true
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(17, 25, 31))
        }
        val title = TextView(this).apply {
            text = "⠿  مشغل فِكر"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), 0, dp(8), 0)
            setOnTouchListener(DragListener())
        }
        header.addView(title, LinearLayout.LayoutParams(-2, -1))
        header.addView(Space(this), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(button("↗") { resize() }, LinearLayout.LayoutParams(dp(42), -1))
        header.addView(button("×") { stopSelf() }, LinearLayout.LayoutParams(dp(42), -1))

        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            clipChildren = true
            clipToPadding = true
        }
        val web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.loadsImagesAutomatically = true
            // Keep YouTube in its mobile layout; overview scaling can leave a blank side strip.
            settings.useWideViewPort = false
            settings.loadWithOverviewMode = false
            settings.textZoom = 100
            settings.allowContentAccess = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val host = r.url.host ?: return true
                    return !(host == "youtube.com" || host.endsWith(".youtube.com") ||
                        host == "google.com" || host.endsWith(".google.com") ||
                        host.endsWith(".googleusercontent.com") || host == "youtu.be")
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    val css = """
                        html, body {
                          width: 100% !important;
                          max-width: 100% !important;
                          min-width: 0 !important;
                          overflow-x: hidden !important;
                          background: #000 !important;
                        }
                        ytm-app, ytm-watch, ytm-player-page, ytm-player,
                        .player-container, .html5-video-player, video {
                          max-width: 100% !important;
                        }
                        video {
                          width: 100% !important;
                          height: auto !important;
                          object-fit: contain !important;
                          background: #000 !important;
                        }
                    """.trimIndent()
                    val escaped = css.replace("\\", "\\\\").replace("'", "\\'")
                    view.evaluateJavascript(
                        "(function(){var s=document.getElementById('fikr-fit-css');if(!s){s=document.createElement('style');s.id='fikr-fit-css';document.head.appendChild(s);}s.textContent='$escaped';document.documentElement.style.overflowX='hidden';})();",
                        null
                    )
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl("https://m.youtube.com/")
        }
        player = web
        viewport = frame
        frame.addView(web, FrameLayout.LayoutParams(baseW, baseH, Gravity.TOP or Gravity.START))
        panel.addView(header, LinearLayout.LayoutParams(-1, headerH))
        panel.addView(frame, LinearLayout.LayoutParams(baseW, baseH))
        root = panel

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        params = WindowManager.LayoutParams(baseW, baseH + headerH, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(48)
        }
        wm.addView(panel, params)
        web.onResume()
        web.resumeTimers()
    }

    private fun button(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 20f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setOnClickListener { action() }
    }

    private fun resize() {
        val p = params ?: return
        val web = player ?: return
        val frame = viewport ?: return
        val panel = root ?: return
        large = !large
        val targetW = min(
            (resources.displayMetrics.widthPixels * (if (large) 0.88f else 0.70f)).toInt(),
            dp(760)
        )
        val targetH = (targetW * 9f / 16f).toInt()
        val headerH = dp(34)

        // Keep the WebView's native surface dimensions unchanged. Scale its existing
        // view inside a clipping viewport so resizing the overlay does not recreate
        // the video surface or reload the YouTube page.
        frame.layoutParams = LinearLayout.LayoutParams(targetW, targetH)
        web.pivotX = 0f
        web.pivotY = 0f
        web.scaleX = targetW.toFloat() / baseW.toFloat()
        web.scaleY = targetH.toFloat() / baseH.toFloat()

        p.width = targetW
        p.height = targetH + headerH
        wm.updateViewLayout(panel, p)
        web.onResume()
        web.resumeTimers()
    }

    private inner class DragListener : View.OnTouchListener {
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val p = params ?: return false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX
                    sy = e.rawY
                    ox = p.x
                    oy = p.y
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = ox + (e.rawX - sx).toInt()
                    p.y = oy + (e.rawY - sy).toInt()
                    root?.let { wm.updateViewLayout(it, p) }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
            }
            return true
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        try {
            player?.onPause()
            player?.stopLoading()
            player?.loadUrl("about:blank")
            player?.removeAllViews()
            player?.destroy()
        } catch (_: Exception) {
        }
        try {
            root?.let { wm.removeView(it) }
        } catch (_: Exception) {
        }
        root = null
        viewport = null
        player = null
        stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
