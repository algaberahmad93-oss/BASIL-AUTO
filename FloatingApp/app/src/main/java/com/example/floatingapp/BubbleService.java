package com.example.floatingapp;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.ActivityOptions;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Point;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.*;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.Rect;

public class BubbleService extends Service {\n    public static final String ACTION_UPDATE_ALPHA="com.example.floatingapp.UPDATE_ALPHA";\n    private GradientDrawable bubbleBackground;
    private WindowManager wm; private View bubble; private WindowManager.LayoutParams params;
    @Override public void onCreate(){super.onCreate(); startNotice(); showBubble();}\n    @Override public int onStartCommand(Intent intent,int flags,int startId){ if(intent!=null && ACTION_UPDATE_ALPHA.equals(intent.getAction())) applyBubbleAlpha(); return START_STICKY; }
    private void startNotice(){
        String channel="floating_test";
        if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(channel,"Floating App",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,channel):new Notification.Builder(this);
        b.setContentTitle("Floating App يعمل").setContentText("الزر العائم جاهز").setSmallIcon(android.R.drawable.ic_menu_view);
        startForeground(17,b.build());
    }
    private void showBubble(){
        if(!Settings.canDrawOverlays(this)) {stopSelf();return;}
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        TextView v=new TextView(this);v.setText("APP");v.setTextColor(Color.WHITE);v.setTextSize(11);v.setGravity(Gravity.CENTER);
        bubbleBackground=new GradientDrawable();bubbleBackground.setColor(Color.rgb(26,126,207));bubbleBackground.setShape(GradientDrawable.OVAL);bubbleBackground.setStroke(3,Color.WHITE);v.setBackground(bubbleBackground);applyBubbleAlpha();
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
        params=new WindowManager.LayoutParams(dp(58),dp(58),type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;params.x=dp(18);params.y=dp(180);
        v.setOnTouchListener(new View.OnTouchListener(){float sx,sy;int ox,oy;long down;
            public boolean onTouch(View view,android.view.MotionEvent e){
                if(e.getAction()==MotionEvent.ACTION_DOWN){sx=e.getRawX();sy=e.getRawY();ox=params.x;oy=params.y;down=System.currentTimeMillis();return true;}
                if(e.getAction()==MotionEvent.ACTION_MOVE){params.x=ox+(int)(e.getRawX()-sx);params.y=oy+(int)(e.getRawY()-sy);wm.updateViewLayout(v,params);return true;}
                if(e.getAction()==MotionEvent.ACTION_UP){if(Math.abs(e.getRawX()-sx)<12&&Math.abs(e.getRawY()-sy)<12)launchChosen();return true;}return true;
            }});
        bubble=v;wm.addView(bubble,params);
    }
    private void applyBubbleAlpha(){\n        if(bubbleBackground!=null){int percent=getSharedPreferences("floating",0).getInt("bubble_alpha",85);bubbleBackground.setAlpha(Math.max(15,Math.min(100,percent))*255/100);if(bubble!=null)bubble.invalidate();}\n    }\n    private void launchChosen(){
        String pkg=getSharedPreferences("floating",0).getString("pkg",null);
        if(pkg==null){Toast.makeText(this,"اختر تطبيقاً من الإعدادات أولاً",Toast.LENGTH_SHORT).show();return;}
        if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)){
            Toast.makeText(this,"هذا النظام لا يعلن دعم النوافذ الحرة. استخدم التطبيقات الحديثة ثم تقسيم الشاشة.",Toast.LENGTH_LONG).show();return;
        }
        try{
            Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
            if(i==null)throw new Exception("لا يمكن تشغيل التطبيق");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ActivityOptions o=ActivityOptions.makeBasic();
            o.setLaunchBounds(new Rect(dp(24),dp(120),dp(360),dp(600)));
            startActivity(i,o.toBundle());
        }catch(Exception ex){Toast.makeText(this,"تعذّر فتح نافذة حرة. جرّب تقسيم الشاشة من التطبيقات الحديثة.",Toast.LENGTH_LONG).show();}
    }
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    @Override public void onDestroy(){if(wm!=null&&bubble!=null)wm.removeView(bubble);stopForeground(true);super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
