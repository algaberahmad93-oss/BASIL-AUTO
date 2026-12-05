package com.example.floatingapp;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.*;

public class MainActivity extends Activity {
    private final ArrayList<AppEntry> allApps = new ArrayList<>();
    private final ArrayList<AppEntry> shownApps = new ArrayList<>();
    private AppAdapter adapter;
    private String selectedPackage = "";
    private TextView selectedText;

    static class AppEntry {
        final String label, pkg;
        final Drawable icon;
        AppEntry(String label, String pkg, Drawable icon) {
            this.label=label; this.pkg=pkg; this.icon=icon;
        }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        selectedPackage=getSharedPreferences("floating",0).getString("pkg","");
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(22,24,22,18);
        root.setBackgroundColor(Color.rgb(13,20,31));

        TextView title=new TextView(this);
        title.setText("اختر التطبيق الذي تريد تشغيله عائماً");
        title.setTextColor(Color.WHITE); title.setTextSize(22);
        title.setTypeface(null,Typeface.BOLD); title.setGravity(Gravity.CENTER);
        root.addView(title,new LinearLayout.LayoutParams(-1,-2));

        TextView info=new TextView(this);
        info.setText("اضغط على اسم التطبيق أو أيقونته لاختياره. يمكنك البحث في التطبيقات المثبتة.");
        info.setTextColor(Color.LTGRAY); info.setTextSize(14);
        info.setPadding(0,12,0,14);
        root.addView(info);

        EditText search=new EditText(this);
        search.setSingleLine(true); search.setTextColor(Color.WHITE);
        search.setHintTextColor(Color.GRAY); search.setHint("ابحث عن تطبيق...");
        search.setCompoundDrawablePadding(10);
        root.addView(search,new LinearLayout.LayoutParams(-1,-2));

        selectedText=new TextView(this);
        selectedText.setTextColor(Color.rgb(90,210,160));
        selectedText.setTextSize(15); selectedText.setPadding(2,10,2,10);
        root.addView(selectedText);

        loadApps();
        adapter=new AppAdapter();
        ListView list=new ListView(this);
        list.setAdapter(adapter);
        list.setBackgroundColor(Color.rgb(20,29,42));
        list.setDivider(new android.graphics.drawable.ColorDrawable(Color.rgb(48,60,76)));
        list.setDividerHeight(1);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));

        list.setOnItemClickListener((parent,view,position,id)->{
            AppEntry a=shownApps.get(position);
            selectedPackage=a.pkg;
            getSharedPreferences("floating",0).edit().putString("pkg",a.pkg).putString("label",a.label).apply();
            updateSelectedLabel();
            adapter.notifyDataSetChanged();
        });

        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int count){
                String q=s.toString().trim().toLowerCase(Locale.ROOT);
                shownApps.clear();
                for(AppEntry app:allApps) if(app.label.toLowerCase(Locale.ROOT).contains(q)) shownApps.add(app);
                adapter.notifyDataSetChanged();
            }
            public void afterTextChanged(Editable e){}
        });
        updateSelectedLabel();

        TextView alphaTitle=new TextView(this);
        alphaTitle.setTextColor(Color.WHITE);
        alphaTitle.setTextSize(15);
        alphaTitle.setPadding(0,8,0,2);
        root.addView(alphaTitle);
        SeekBar alphaBar=new SeekBar(this);
        alphaBar.setMax(100);
        int savedAlpha=getSharedPreferences("floating",0).getInt("bubble_alpha",85);
        alphaBar.setProgress(savedAlpha);
        alphaTitle.setText("شفافية خلفية الزر: "+savedAlpha+"%");
        root.addView(alphaBar,new LinearLayout.LayoutParams(-1,-2));
        alphaBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){
                int value=Math.max(15,progress);
                alphaTitle.setText("شفافية خلفية الزر: "+value+"%");
                if(fromUser){
                    getSharedPreferences("floating",0).edit().putInt("bubble_alpha",value).apply();
                    Intent update=new Intent(MainActivity.this,BubbleService.class);
                    update.setAction(BubbleService.ACTION_UPDATE_ALPHA);
                    if(Build.VERSION.SDK_INT>=26) startForegroundService(update); else startService(update);
                }
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });

        Button permission=button("السماح بالظهور فوق التطبيقات");
        root.addView(permission);
        permission.setOnClickListener(v->{
            if(!Settings.canDrawOverlays(this))
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
            else Toast.makeText(this,"الإذن مفعّل",Toast.LENGTH_SHORT).show();
        });

        Button start=button("تشغيل التطبيق المحدد في الزر العائم");
        root.addView(start);
        start.setOnClickListener(v->{
            if(selectedPackage.isEmpty()){
                Toast.makeText(this,"اختر تطبيقاً من القائمة أولاً",Toast.LENGTH_LONG).show(); return;
            }
            if(!Settings.canDrawOverlays(this)){
                Toast.makeText(this,"فعّل إذن الظهور فوق التطبيقات أولاً",Toast.LENGTH_LONG).show(); return;
            }
            Intent i=new Intent(this,BubbleService.class);
            if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i);
            Toast.makeText(this,"تم تشغيل الزر العائم للتطبيق المحدد",Toast.LENGTH_LONG).show();
        });

        Button stop=button("إيقاف الزر العائم");
        root.addView(stop);
        stop.setOnClickListener(v->stopService(new Intent(this,BubbleService.class)));

        setContentView(root);
    }

    private void updateSelectedLabel(){
        String label="لم يتم اختيار تطبيق بعد";
        for(AppEntry a:allApps) if(a.pkg.equals(selectedPackage)){label="التطبيق المحدد: "+a.label;break;}
        selectedText.setText(label);
    }

    private Button button(String s){Button b=new Button(this);b.setText(s);return b;}

    private void loadApps(){
        PackageManager pm=getPackageManager();
        Intent query=new Intent(Intent.ACTION_MAIN,null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        for(android.content.pm.ResolveInfo ri:pm.queryIntentActivities(query,0)){
            String p=ri.activityInfo.packageName;
            if(p.equals(getPackageName())) continue;
            String label=ri.loadLabel(pm).toString();
            Drawable icon=ri.loadIcon(pm);
            allApps.add(new AppEntry(label,p,icon));
        }
        Collections.sort(allApps,(a,b)->a.label.compareToIgnoreCase(b.label));
        shownApps.addAll(allApps);
    }

    private class AppAdapter extends BaseAdapter {
        public int getCount(){return shownApps.size();}
        public Object getItem(int p){return shownApps.get(p);}
        public long getItemId(int p){return p;}
        public View getView(int position,View convert,ViewGroup parent){
            AppEntry app=shownApps.get(position);
            LinearLayout row;
            if(convert instanceof LinearLayout) row=(LinearLayout)convert;
            else {
                row=new LinearLayout(MainActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(12,9,12,9);
                ImageView icon=new ImageView(MainActivity.this);
                row.addView(icon,new LinearLayout.LayoutParams(44,44));
                TextView name=new TextView(MainActivity.this);
                name.setTextColor(Color.WHITE); name.setTextSize(16);
                name.setPadding(14,0,8,0);
                row.addView(name,new LinearLayout.LayoutParams(0,48,1));
                TextView mark=new TextView(MainActivity.this);
                mark.setText("✓"); mark.setTextColor(Color.rgb(80,220,160)); mark.setTextSize(20);
                row.addView(mark,new LinearLayout.LayoutParams(32,48));
            }
            ImageView icon=(ImageView)row.getChildAt(0);
            TextView name=(TextView)row.getChildAt(1);
            TextView mark=(TextView)row.getChildAt(2);
            icon.setImageDrawable(app.icon);
            name.setText(app.label);
            boolean selected=app.pkg.equals(selectedPackage);
            mark.setVisibility(selected?View.VISIBLE:View.INVISIBLE);
            row.setBackgroundColor(selected?Color.rgb(35,67,72):Color.TRANSPARENT);
            return row;
        }
    }
}