package com.tubeaio.personal;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

final class SharePanel {
 private static final int TEXT=0xfff6f5f8,MUTED=0xffbfbcc6,SURFACE=0xff201f25;
 private SharePanel(){}
 private static int dp(Activity a,int n){return PanelUi.dp(a,n);}
 static String publicLink(String id,boolean shorts,boolean music){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return "";
  return shorts?"https://www.youtube.com/shorts/"+id:
      (music?"https://music.youtube.com/watch?v=":"https://www.youtube.com/watch?v=")+id;
 }
 static void show(Activity a,String url,String title,Runnable closed){
  Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain")
      .putExtra(Intent.EXTRA_TEXT,url).putExtra(Intent.EXTRA_SUBJECT,title);
  send.setClipData(ClipData.newPlainText(UiText.t(R.string.ui_youtube_link),url));
  Dialog dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
  body.setPadding(dp(a,14),dp(a,8),dp(a,14),dp(a,12));body.setBackground(PanelUi.round(a,SURFACE,24));
  View handle=new View(a);handle.setBackground(PanelUi.round(a,0xff62606a,3));
  LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(a,38),dp(a,4));hp.gravity=Gravity.CENTER_HORIZONTAL;
  hp.bottomMargin=dp(a,10);body.addView(handle,hp);
  LinearLayout heading=new LinearLayout(a);heading.setGravity(Gravity.CENTER_VERTICAL);body.addView(heading);
  TextView h=text(a,UiText.t(R.string.ui_share_19143),20,TEXT);h.setTypeface(null,Typeface.BOLD);
  if(Build.VERSION.SDK_INT>=28)h.setAccessibilityHeading(true);
  heading.addView(h,new LinearLayout.LayoutParams(0,dp(a,44),1));
  heading.addView(PanelUi.close(a,UiText.t(R.string.ui_close_share),dialog::dismiss));
  PackageManager pm=a.getPackageManager();
  Map<String,ResolveInfo> unique=new LinkedHashMap<>();
  for(ResolveInfo item:pm.queryIntentActivities(send,PackageManager.MATCH_DEFAULT_ONLY)){
   if(item.activityInfo==null||a.getPackageName().equals(item.activityInfo.packageName))continue;
   unique.putIfAbsent(item.activityInfo.packageName,item);
  }
  List<ResolveInfo> apps=new ArrayList<>(unique.values());
  apps.sort(Comparator.comparingInt((ResolveInfo x)->rank(x.activityInfo.packageName))
      .thenComparing(x->appName(x,pm),String.CASE_INSENSITIVE_ORDER));
  if(!apps.isEmpty()){
   HorizontalScrollView horizontal=new HorizontalScrollView(a);horizontal.setHorizontalScrollBarEnabled(false);
   horizontal.setClipToPadding(false);body.addView(horizontal,new LinearLayout.LayoutParams(-1,-2));
   LinearLayout strip=new LinearLayout(a);strip.setGravity(Gravity.CENTER_VERTICAL);horizontal.addView(strip);
   int width=Math.max(65,Math.min(84,(a.getResources().getConfiguration().screenWidthDp-35)/5));
   for(ResolveInfo app:apps){
    String label=appName(app,pm);
    LinearLayout tile=new LinearLayout(a);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);
    tile.setPadding(dp(a,3),dp(a,6),dp(a,3),dp(a,8));tile.setFocusable(true);tile.setContentDescription(label+UiText.t(R.string.ui_share));
    ImageView icon=new ImageView(a);icon.setImageDrawable(app.loadIcon(pm));icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
    tile.addView(icon,new LinearLayout.LayoutParams(dp(a,43),dp(a,43)));
    TextView text=text(a,label,12,MUTED);text.setGravity(Gravity.CENTER);text.setSingleLine(true);
    text.setEllipsize(TextUtils.TruncateAt.END);text.setPadding(0,dp(a,7),0,0);
    tile.addView(text,new LinearLayout.LayoutParams(-1,-2));strip.addView(tile,new LinearLayout.LayoutParams(dp(a,width),dp(a,85)));
    tile.setOnClickListener(v->{
     try{a.startActivity(new Intent(send).setComponent(new ComponentName(app.activityInfo.packageName,app.activityInfo.name)));dialog.dismiss();}
     catch(ActivityNotFoundException|SecurityException e){systemShare(a,send,dialog);}
    });
   }
   View divider=new View(a);divider.setBackgroundColor(0xff3b3842);
   LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(-1,SharePanel.dp(a,1));dp.topMargin=SharePanel.dp(a,8);dp.bottomMargin=SharePanel.dp(a,5);
   body.addView(divider,dp);
  }
  body.addView(option(a,NavIcon.COPY,UiText.t(R.string.ui_copy_link),url,()->{
   a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(UiText.t(R.string.ui_youtube_link),url));
   dialog.dismiss();
   if(Build.VERSION.SDK_INT<33)Toast.makeText(a,UiText.t(R.string.ui_link_copied),Toast.LENGTH_SHORT).show();
  }));
  body.addView(option(a,NavIcon.SHARE,UiText.t(R.string.ui_more),UiText.t(R.string.ui_android_share_menu),()->systemShare(a,send,dialog)));
  dialog.setContentView(body);dialog.setCanceledOnTouchOutside(true);dialog.setOnDismissListener(d->closed.run());
  dialog.show();Window w=dialog.getWindow();
  if(w!=null){
   w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.50f);
   w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
   w.setLayout(dp(a,Math.min(540,Math.max(220,a.getResources().getConfiguration().screenWidthDp-14))),-2);
  }
 }
 private static void systemShare(Activity a,Intent send,Dialog dialog){
  try{a.startActivity(Intent.createChooser(send,UiText.t(R.string.ui_share_19143)));dialog.dismiss();}
  catch(ActivityNotFoundException e){Toast.makeText(a,UiText.t(R.string.ui_no_sharing_apps_available_you_can_copy_the_link),Toast.LENGTH_SHORT).show();}
 }
 private static String appName(ResolveInfo app,PackageManager pm){
  CharSequence l=app.activityInfo.applicationInfo.loadLabel(pm);
  return l==null?app.activityInfo.packageName:l.toString();
 }
 private static int rank(String app){
  return switch(app){
   case "com.kakao.talk"->0;
   case "org.telegram.messenger","org.telegram.messenger.web"->1;
   case "com.google.android.gm"->2;
   case "com.samsung.android.messaging","com.google.android.apps.messaging"->3;
   case "com.android.bluetooth"->4;
   default->5;
  };
 }
 private static TextView text(Activity a,String s,int size,int color){
  TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;
 }
 private static View option(Activity a,int glyph,String title,String detail,Runnable clicked){
  LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(a,2),dp(a,5),dp(a,5),dp(a,5));
  ImageView icon=new ImageView(a);icon.setImageDrawable(new NavIcon(glyph,TEXT));icon.setBackground(PanelUi.round(a,0xff35323e,24));
  icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setPadding(dp(a,11),dp(a,11),dp(a,11),dp(a,11));
  LinearLayout.LayoutParams box=new LinearLayout.LayoutParams(dp(a,46),dp(a,46));box.rightMargin=dp(a,12);row.addView(icon,box);
  LinearLayout labels=new LinearLayout(a);labels.setOrientation(LinearLayout.VERTICAL);
  labels.addView(text(a,title,16,TEXT));TextView sub=text(a,detail,12,MUTED);sub.setSingleLine(true);sub.setEllipsize(TextUtils.TruncateAt.END);
  labels.addView(sub,new LinearLayout.LayoutParams(-1,-2));row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
  row.setFocusable(true);row.setOnClickListener(v->clicked.run());return row;
 }
}
