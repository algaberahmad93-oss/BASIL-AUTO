package com.basilauto.fikrplayer

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.content.pm.ServiceInfo
import android.view.*
import android.webkit.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class FloatingPlayerService : Service() {
    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var player: WebView? = null
    private var params: WindowManager.LayoutParams? = null
    private var isFullscreen = false
    private var compactWidth = 0
    private var compactHeight = 0
    private var compactX = 0
    private var compactY = 0
    private var toolbar: LinearLayout? = null
    private var resizeHandle: TextView? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (root == null) {
            val url = intent?.getStringExtra(EXTRA_URL) ?: "https://m.youtube.com/"
            val position = intent?.getDoubleExtra(EXTRA_POSITION, 0.0) ?: 0.0
            createPlayer(url, position)
        }
        return START_STICKY
    }

    companion object {
        const val EXTRA_URL = "fikr.extra.URL"
        const val EXTRA_POSITION = "fikr.extra.POSITION"
    }

    private fun startAsForeground() {
        val id = "fikr_player"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(id, "مشغل فِكر", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, id) else Notification.Builder(this)
        val notification = builder.setContentTitle("مشغل فِكر")
            .setContentText("الفيديو يعمل في نافذة عائمة")
            .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(41, notification)
        }
    }

    private fun createPlayer(initialUrl: String, initialPosition: Double) {
        val dm = resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val toolbarH = dp(30)
        val w = min((screenW * 0.44f).toInt(), dp(360)).coerceAtLeast(dp(180))
        val videoH = (w * 9f / 16f).toInt()
        compactWidth = w
        compactHeight = videoH + toolbarH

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
            settings.mediaPlaybackRequiresUserGesture = false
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
                    val resumeAt = initialPosition.coerceAtLeast(0.0)
                    view.evaluateJavascript("(function(){var n=0;var t=setInterval(function(){var v=document.querySelector('video');if(v){if(n===0){try{v.currentTime=$resumeAt;}catch(e){}}v.play().catch(function(){});if(!v.paused||n>30)clearInterval(t);}if(++n>40)clearInterval(t);},500);})();", null)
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
            loadUrl(initialUrl)
        }
        player = web
        frame.addView(web, FrameLayout.LayoutParams(-1, -1))

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(3), 0, dp(3), 0)
            background = GradientDrawable().apply {
                setColor(0xE6000000.toInt())
                cornerRadius = dp(3).toFloat()
            }
            elevation = dp(5).toFloat()
        }
        toolbar = bar

        val drag = TextView(this).apply {
            text = "⠿"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = "تحريك النافذة"
            setOnTouchListener { _, event -> handleDrag(event); true }
        }
        bar.addView(drag, LinearLayout.LayoutParams(dp(42), toolbarH))

        val spacer = View(this)
        bar.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))

        val full = makeButton("⛶", "ملء الشاشة") {
            val p = params ?: return@makeButton
            if (!isFullscreen) {
                compactX = p.x
                compactY = p.y
                compactWidth = p.width
                compactHeight = p.height
                p.width = WindowManager.LayoutParams.MATCH_PARENT
                p.height = WindowManager.LayoutParams.MATCH_PARENT
                p.x = 0
                p.y = 0
                isFullscreen = true
                resizeHandle?.visibility = View.GONE
            } else {
                p.width = compactWidth
                p.height = compactHeight
                p.x = compactX.coerceIn(0, (screenW - p.width).coerceAtLeast(0))
                p.y = compactY.coerceIn(0, (screenH - p.height).coerceAtLeast(0))
                isFullscreen = false
                resizeHandle?.visibility = View.VISIBLE
            }
            updateButtonLabel(full, if (isFullscreen) "⤢" else "⛶")
            full.contentDescription = if (isFullscreen) "العودة للنافذة الصغيرة" else "ملء الشاشة"
            updateWindow(frame)
        }
        bar.addView(full, LinearLayout.LayoutParams(dp(34), toolbarH))

        val close = makeButton("×", "إغلاق") { stopSelf() }
        bar.addView(close, LinearLayout.LayoutParams(dp(34), toolbarH))
        frame.addView(bar, FrameLayout.LayoutParams(-1, toolbarH, Gravity.TOP))

        val grip = TextView(this).apply {
            text = "◢"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(0x99000000.toInt())
                cornerRadius = dp(3).toFloat()
            }
            elevation = dp(5).toFloat()
            contentDescription = "تغيير حجم النافذة"
            setOnTouchListener { _, event -> handleResize(event); true }
        }
        resizeHandle = grip
        frame.addView(grip, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.BOTTOM or Gravity.END))

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        params = WindowManager.LayoutParams(w, compactHeight, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(48)
        }
        root = frame
        wm.addView(frame, params)
        web.onResume()
        web.resumeTimers()
    }

    private var gestureRawX = 0f
    private var gestureRawY = 0f
    private var gestureStartX = 0
    private var gestureStartY = 0
    private var gestureStartW = 0
    private var gestureStartH = 0

    private fun handleDrag(event: MotionEvent) {
        val p = params ?: return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureRawX = event.rawX
                gestureRawY = event.rawY
                gestureStartX = p.x
                gestureStartY = p.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (isFullscreen) return
                val maxX = (resources.displayMetrics.widthPixels - p.width).coerceAtLeast(0)
                val maxY = (resources.displayMetrics.heightPixels - p.height).coerceAtLeast(0)
                p.x = (gestureStartX + (event.rawX - gestureRawX).toInt()).coerceIn(0, maxX)
                p.y = (gestureStartY + (event.rawY - gestureRawY).toInt()).coerceIn(0, maxY)
                updateWindow(root)
            }
        }
    }

    private fun handleResize(event: MotionEvent) {
        val p = params ?: return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureRawX = event.rawX
                gestureRawY = event.rawY
                gestureStartW = p.width
                gestureStartH = p.height
            }
            MotionEvent.ACTION_MOVE -> {
                if (isFullscreen) return
                val dm = resources.displayMetrics
                val maxW = (dm.widthPixels - p.x).coerceAtLeast(dp(180))
                val maxH = (dm.heightPixels - p.y).coerceAtLeast(dp(130))
                val newW = (gestureStartW + (event.rawX - gestureRawX).toInt()).coerceIn(dp(180), maxW)
                val videoH = (newW * 9f / 16f).toInt()
                p.width = newW
                p.height = videoH + dp(30)
                compactWidth = p.width
                compactHeight = p.height
                updateWindow(root)
            }
        }
    }

    private fun updateWindow(view: View?) {
        if (view == null) return
        try { params?.let { wm.updateViewLayout(view, it) } } catch (_: Exception) { }
    }

    private fun makeButton(symbol: String, description: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            textSize = 21f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(0x99000000.toInt())
                cornerRadius = dp(3).toFloat()
            }
            contentDescription = description
            setOnClickListener { action() }
        }
    }

    private fun updateButtonLabel(button: TextView, label: String) {
        button.text = label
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
