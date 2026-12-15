package com.basilauto.fikrplayer
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
class MainActivity : Activity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val layout=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER; setPadding(28,24,28,24); setBackgroundColor(Color.rgb(13,20,25)) }
  val title=TextView(this).apply { text="مشغل فِكر"; textSize=30f; setTextColor(Color.rgb(231,196,123)); gravity=Gravity.CENTER }
  val info=TextView(this).apply { text="مشغّل فيديو مستطيل بلا إطار لشاشة السيارة"; textSize=17f; setTextColor(Color.LTGRAY); gravity=Gravity.CENTER; setPadding(0,14,0,24) }
  val launch=Button(this).apply {
   text="فتح المشغّل العائم"
   setOnClickListener {
    if (!Settings.canDrawOverlays(this@MainActivity)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))
    else { val i=Intent(this@MainActivity,FloatingPlayerService::class.java); if(android.os.Build.VERSION.SDK_INT>=26) startForegroundService(i) else startService(i); finish() }
   }
  }
  layout.addView(title); layout.addView(info); layout.addView(launch); setContentView(layout)
 }
}
