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
 private var params: WindowManager.LayoutParams? = null
 private var large = false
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
   val c = NotificationChannel(id, "مشغل فِكر", NotificationManager.IMPORTANCE_LOW)
   getSystemService(NotificationManager::class.java).createNotificationChannel(c)
  }
  val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, id) else Notification.Builder(this)
  startForeground(41, b.setContentTitle("مشغل فِكر").setContentText("نافذة الفيديو ظاهرة")
   .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build())
 }

 private fun createPlayer() {
  val sw = resources.displayMetrics.widthPixels
  val w = min((sw * 0.56f).toInt(), dp(560))
  val h = (w * 9f / 16f).toInt()
  val hh = dp(34)
  val panel = LinearLayout(this).apply {
   orientation = LinearLayout.VERTICAL
   setBackgroundColor(Color.TRANSPARENT)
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

  val web = WebView(this).apply {
   setBackgroundColor(Color.BLACK)
   setLayerType(View.LAYER_TYPE_HARDWARE, null)
   settings.javaScriptEnabled = true
   settings.domStorageEnabled = true
   settings.mediaPlaybackRequiresUserGesture = true
   settings.loadsImagesAutomatically = true
   settings.useWideViewPort = true
   settings.loadWithOverviewMode = true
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
   }
   webChromeClient = WebChromeClient()
   loadUrl("https://m.youtube.com/")
  }
  player = web
  panel.addView(header, LinearLayout.LayoutParams(-1, hh))
  panel.addView(web, LinearLayout.LayoutParams(w, h))
  root = panel

  val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
   else WindowManager.LayoutParams.TYPE_PHONE
  // NOT_TOUCH_MODAL lets taps outside the video window reach the car launcher/apps.
  val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
   WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
   WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
   WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
  params = WindowManager.LayoutParams(w, h + hh, type, flags, PixelFormat.TRANSLUCENT).apply {
   gravity = Gravity.TOP or Gravity.START
   x = dp(12)
   y = dp(48)
  }
  wm.addView(panel, params)
  web.onResume()
  web.resumeTimers()
 }

 private fun button(s: String, action: () -> Unit) = TextView(this).apply {
  text = s
  textSize = 20f
  setTextColor(Color.WHITE)
  gravity = Gravity.CENTER
  setOnClickListener { action() }
 }

 private fun resize() {
  val p = params ?: return
  large = !large
  val w = min((resources.displayMetrics.widthPixels * (if (large) 0.72f else 0.56f)).toInt(), dp(700))
  val h = (w * 9f / 16f).toInt()
  val hh = dp(34)
  val web = player ?: return
  // Keep the SAME WebView attached; only change its layout size, never reload the page.
  web.layoutParams = LinearLayout.LayoutParams(w, h)
  p.width = w
  p.height = h + hh
  root?.let { wm.updateViewLayout(it, p) }
  web.onResume()
  web.resumeTimers()
 }

 private inner class DragListener : View.OnTouchListener {
  override fun onTouch(v: View, e: MotionEvent): Boolean {
   val p = params ?: return false
   when (e.action) {
    MotionEvent.ACTION_DOWN -> {
     sx = e.rawX; sy = e.rawY; ox = p.x; oy = p.y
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

 private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

 override fun onDestroy() {
  try {
   player?.onPause()
   player?.stopLoading()
   player?.loadUrl("about:blank")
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
}
