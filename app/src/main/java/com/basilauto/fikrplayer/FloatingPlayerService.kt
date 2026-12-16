package com.basilauto.fikrplayer

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.*
import android.webkit.*
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.min

class FloatingPlayerService : Service() {
    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var player: WebView? = null
    private var params: WindowManager.LayoutParams? = null
    private var downX = 0f
    private var downY = 0f
    private var startWindowX = 0
    private var startWindowY = 0
    private var movingWindow = false
    private var dismissGesture = false
    private var isFullscreen = false
    private var compactWidth = 0
    private var compactHeight = 0
    private var compactX = 0
    private var compactY = 0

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
        startForeground(41, builder.setContentTitle("مشغل فِكر")
            .setContentText("الفيديو يعمل في نافذة عائمة")
            .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build())
    }

    private fun createPlayer() {
        val screenW = resources.displayMetrics.widthPixels
        // Compact landscape video-only window; keep a 16:9 viewport.
        val w = min((screenW * 0.44f).toInt(), dp(360)).coerceAtLeast(dp(180))
        val h = (w * 9f / 16f).toInt()
        compactWidth = w
        compactHeight = h

        val frame = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = ev.rawX
                        downY = ev.rawY
                        startWindowX = params?.x ?: 0
                        startWindowY = params?.y ?: 0
                        movingWindow = false
                        dismissGesture = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = ev.rawX - downX
                        val dy = ev.rawY - downY
                        if (dy > dp(120) && dy > abs(dx) * 1.5f) {
                            dismissGesture = true
                            return true
                        }
                        if (abs(dx) > dp(8) || abs(dy) > dp(8)) {
                            movingWindow = true
                            return true
                        }
                    }
                }
                return dismissGesture || movingWindow
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downX).toInt()
                        val dy = (event.rawY - downY).toInt()
                        if (!dismissGesture && movingWindow) {
                            params?.let {
                                val maxX = (resources.displayMetrics.widthPixels - it.width).coerceAtLeast(0)
                                val maxY = (resources.displayMetrics.heightPixels - it.height).coerceAtLeast(0)
                                it.x = (startWindowX + dx).coerceIn(0, maxX)
                                it.y = (startWindowY + dy).coerceIn(0, maxY)
                                try { wm.updateViewLayout(this, it) } catch (_: Exception) { }
                            }
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        val dy = event.rawY - downY
                        val dx = event.rawX - downX
                        val shouldDismiss = dismissGesture &&
                            dy > dp(120) && dy > abs(dx) * 1.5f
                        dismissGesture = false
                        movingWindow = false
                        if (shouldDismiss) stopSelf()
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        dismissGesture = false
                        movingWindow = false
                    }
                }
                return true
            }
        }.apply {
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
                        body.fikr-watch, body.fikr-watch ytm-player-page, body.fikr-watch ytm-watch,
                        body.fikr-watch ytm-player, body.fikr-watch #player, body.fikr-watch #player-container,
                        body.fikr-watch .player-container, body.fikr-watch .html5-video-player {
                          display:block !important; width:100% !important; height:100% !important;
                          max-width:100% !important; min-width:0 !important; min-height:0 !important;
                          margin:0 !important; padding:0 !important; overflow:hidden !important; background:#000 !important;
                        }
                        body.fikr-watch ytm-mobile-topbar-renderer, body.fikr-watch ytm-app-header-renderer,
                        body.fikr-watch ytm-pivot-bar-renderer, body.fikr-watch ytm-watch-metadata,
                        body.fikr-watch ytm-slim-video-metadata-section-renderer, body.fikr-watch ytm-video-with-context-renderer,
                        body.fikr-watch ytm-comments-entry-point-header-renderer, body.fikr-watch ytm-item-section-renderer,
                        body.fikr-watch ytm-engagement-panel-section-list-renderer, body.fikr-watch ytm-reel-shelf-renderer,
                        body.fikr-watch #below, body.fikr-watch #secondary, body.fikr-watch .slim-video-metadata-section,
                        body.fikr-watch .ytm-watch-metadata, body.fikr-watch .comments,
                        body.fikr-watch ytm-video-description-header-renderer { display:none !important; }
                        body.fikr-watch video { width:100% !important; height:100% !important; object-fit:contain !important; background:#000 !important; }
                    """.trimIndent()
                    val escaped = css.replace("\\", "\\\\").replace("'", "\\'")
                    view.evaluateJavascript("""
                        (function(){
                          function apply(){
                            var watching = location.pathname.indexOf('/watch') === 0;
                            document.body.classList.toggle('fikr-watch', watching);
                            var s=document.getElementById('fikr-fit-css');
                            if(!s){s=document.createElement('style');s.id='fikr-fit-css';document.head.appendChild(s);}
                            s.textContent='$escaped';
                          }
                          apply();
                          if(!window.__fikrObserver){
                            window.__fikrObserver=new MutationObserver(apply);
                            window.__fikrObserver.observe(document.documentElement,{childList:true,subtree:true});
                          }
                          window.addEventListener('popstate',apply);
                        })();
                    """.trimIndent(), null)
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl("https://m.youtube.com/")
        }
        player = web
        frame.addView(web, FrameLayout.LayoutParams(-1, -1))

        val close = TextView(this).apply {
            text = "×"
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x99000000.toInt())
            }
            elevation = dp(4).toFloat()
            setOnClickListener { stopSelf() }
            contentDescription = "إغلاق"
        }
        frame.addView(close, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.END).apply {
            setMargins(0, dp(3), dp(3), 0)
        })

        val fullscreen = TextView(this).apply {
            text = "⛶"
            textSize = 21f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x99000000.toInt()) }
            elevation = dp(4).toFloat()
            contentDescription = "ملء الشاشة"
            setOnClickListener {
                val p = params ?: return@setOnClickListener
                if (!isFullscreen) {
                    compactX = p.x
                    compactY = p.y
                    p.width = WindowManager.LayoutParams.MATCH_PARENT
                    p.height = WindowManager.LayoutParams.MATCH_PARENT
                    p.x = 0
                    p.y = 0
                    isFullscreen = true
                    text = "⤢"
                    contentDescription = "العودة للنافذة الصغيرة"
                } else {
                    p.width = compactWidth
                    p.height = compactHeight
                    p.x = compactX
                    p.y = compactY
                    isFullscreen = false
                    text = "⛶"
                    contentDescription = "ملء الشاشة"
                }
                try { wm.updateViewLayout(frame, p) } catch (_: Exception) { }
            }
        }
        frame.addView(fullscreen, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.START).apply {
            setMargins(dp(3), dp(3), 0, 0)
        })

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        params = WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(48)
        }
        root = frame
        wm.addView(frame, params)
        web.onResume()
        web.resumeTimers()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        try {
            player?.onPause()
            player?.stopLoading()
            player?.loadUrl("about:blank")
            player?.removeAllViews()
            player?.destroy()
        } catch (_: Exception) { }
        try { root?.let { wm.removeView(it) } } catch (_: Exception) { }
        root = null
        player = null
        stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
