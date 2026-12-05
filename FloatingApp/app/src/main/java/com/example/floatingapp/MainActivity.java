package com.example.floatingapp;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private final ArrayList<AppEntry> apps = new ArrayList<>();
    private Spinner spinner;
    static class AppEntry {
        String label, pkg;
        AppEntry(String l,String p){label=l;pkg=p;}
        public String toString(){return label;}
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setPadding(28,32,28,24); root.setBackgroundColor(Color.rgb(13,20,31));
        TextView title=new TextView(this); title.setText("Floating App"); title.setTextColor(Color.WHITE); title.setTextSize(26); title.setGravity(Gravity.CENTER); root.addView(title);
        TextView info=new TextView(this); info.setText("اختر تطبيقاً مثبتاً، ثم فعّل الزر العائم. هذه نسخة اختبار لدعم النوافذ الحرة في جهازك."); info.setTextColor(Color.LTGRAY); info.setTextSize(15); info.setPadding(0,22,0,20); root.addView(info);
        spinner=new Spinner(this); loadApps(); ArrayAdapter<AppEntry> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,apps); spinner.setAdapter(adapter); root.addView(spinner);
        Button permission=button("السماح بالظهور فوق التطبيقات"); root.addView(permission); permission.setOnClickListener(v->{if(!Settings.canDrawOverlays(this)) startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName()))); else Toast.makeText(this,"الإذن مفعّل",Toast.LENGTH_SHORT).show();});
        Button start=button("تشغيل الزر العائم"); root.addView(start); start.setOnClickListener(v->{if(spinner.getSelectedItem()==null)return; if(!Settings.canDrawOverlays(this)){Toast.makeText(this,"فعّل إذن الظهور فوق التطبيقات أولاً",Toast.LENGTH_LONG).show();return;} AppEntry a=(AppEntry)spinner.getSelectedItem(); getSharedPreferences("floating",0).edit().putString("pkg",a.pkg).putString("label",a.label).apply(); Intent i=new Intent(this,BubbleService.class); if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i); Toast.makeText(this,"ظهر الزر العائم. اضغطه لاختبار النافذة الصغيرة.",Toast.LENGTH_LONG).show();});
        Button stop=button("إيقاف الزر العائم"); root.addView(stop); stop.setOnClickListener(v->stopService(new Intent(this,BubbleService.class)));
        TextView note=new TextView(this); note.setText("ملاحظة: فتح تطبيق آخر بحجم صغير يعتمد على دعم Freeform من النظام. إذا لم يكن متاحاً، سيظهر شرح لتجربة تقسيم الشاشة."); note.setTextColor(Color.rgb(180,195,210)); note.setPadding(0,24,0,0); root.addView(note);
        setContentView(root);
    }
    private Button button(String s){Button b=new Button(this);b.setText(s);return b;}
    private void loadApps(){
        PackageManager pm=getPackageManager(); Intent query=new Intent(Intent.ACTION_MAIN,null); query.addCategory(Intent.CATEGORY_LAUNCHER);
        for(android.content.pm.ResolveInfo ri:pm.queryIntentActivities(query,0)){String p=ri.activityInfo.packageName;if(p.equals(getPackageName()))continue;String l=ri.loadLabel(pm).toString();apps.add(new AppEntry(l,p));}
        Collections.sort(apps,(a,b)->a.label.compareToIgnoreCase(b.label));
    }
}
