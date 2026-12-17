package com.basilauto.velofloat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast

/**
 * Holds the SAME WebView while it is re-parented from the browser Activity
 * into the overlay window. This avoids reloading the watch page and losing playback.
 */
object PlayerTransfer {
    @Volatile var webView: WebView? = null
    fun take(): WebView? = webView.also { webView = null }
}

class MainActivity : Activity() {
    private lateinit var browser: WebView
    private var transferRequested = false

    inner class PlayBridge {
        @JavascriptInterface
        fun onVideoPlay(url: String, position: Double) {
            runOnUiThread {
                if (transferRequested) return@runOnUiThread
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "اسمح بعرض النوافذ فوق التطبيقات، ثم اضغط تشغيل مرة أخرى", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    return@runOnUiThread
                }
                if (!url.startsWith("https://") || !(url.contains("youtube.com") || url.contains("youtu.be"))) return@runOnUiThread
                transferRequested = true
                // Keep the original playing WebView alive; do NOT pause or reload the video.
                (browser.parent as? ViewGroup)?.removeView(browser)
                browser.removeJavascriptInterface("VeloPlayer")
                PlayerTransfer.webView = browser
                val i = Intent(this@MainActivity, FloatingPlayerService::class.java)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        browser = WebView(applicationContext).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            addJavascriptInterface(PlayBridge(), "VeloPlayer")
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    installPlayDetector(view)
                }
            }
        }
        setContentView(FrameLayout(this).apply { addView(browser, FrameLayout.LayoutParams(-1, -1)) })
        if (savedInstanceState == null) browser.loadUrl("https://m.youtube.com/")
        else browser.restoreState(savedInstanceState)
    }

    private fun installPlayDetector(view: WebView) {
        view.evaluateJavascript("""
            (function(){
              if(window.__veloPlayWatch) return;
              window.__veloPlayWatch=true;
              function hook(){
                document.querySelectorAll('video').forEach(function(v){
                  if(v.__veloHooked) return;
                  v.__veloHooked=true;
                  v.addEventListener('play',function(){
                    try {
                      // Hide page chrome only. Leave the video element, its size,
                      // positioning and compositor-related styles untouched.
                      var node=v;
                      while(node && node!==document.body && node.parentElement){
                        Array.from(node.parentElement.children).forEach(function(sibling){
                          if(sibling!==node) sibling.style.setProperty('display','none','important');
                        });
                        node=node.parentElement;
                      }
                      VeloPlayer.onVideoPlay(location.href, v.currentTime || 0);
                    } catch(e) {}
                  });
                });
              }
              hook();
              new MutationObserver(hook).observe(document.documentElement,{childList:true,subtree:true});
            })();
        """.trimIndent(), null)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::browser.isInitialized && !transferRequested) browser.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onBackPressed() {
        if (::browser.isInitialized && browser.canGoBack()) browser.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::browser.isInitialized && !transferRequested) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }
}
