package com.tubeaio.personal;

import android.app.*;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

final class PanelUi {
 private static final int TEXT=0xfff6f5f8, MUTED=0xffd3cdec;
 private PanelUi(){}
 static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 static GradientDrawable round(Context c,int color,int radius){
  GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;
 }
 static GradientDrawable card(Context c){
  GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff232229,0xff1b1a20});
  d.setCornerRadius(dp(c,25));d.setStroke(dp(c,1),0xff3b3944);return d;
 }
 static GradientDrawable sheet(Context c){
  GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff212027,0xff19181d});
  float r=dp(c,26);d.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});return d;
 }
 private static RippleDrawable touch(Context c,int color,int radius){
  return new RippleDrawable(ColorStateList.valueOf(0x28fdf2ff),round(c,color,radius),round(c,Color.WHITE,radius));
 }
 static ImageButton close(Context c,String description,Runnable click){
  ImageButton close=new ImageButton(c);close.setContentDescription(description);
  close.setImageDrawable(new NavIcon(NavIcon.CLOSE,TEXT));close.setScaleType(ImageView.ScaleType.FIT_CENTER);
  close.setPadding(dp(c,14),dp(c,14),dp(c,14),dp(c,14));
  close.setBackground(touch(c,0xff312f38,24));
  close.setLayoutParams(new LinearLayout.LayoutParams(dp(c,48),dp(c,48)));
  close.setOnClickListener(v->click.run());return close;
 }
 static Button chip(Context c){
  Button b=new Button(c);b.setAllCaps(false);b.setTextColor(MUTED);b.setTextSize(13);
  b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  b.setMinHeight(dp(c,48));b.setMinimumHeight(dp(c,48));b.setMinimumWidth(0);b.setMinWidth(0);
  b.setPadding(dp(c,16),0,dp(c,16),0);
  b.setBackground(touch(c,0xff2c2936,24));b.setStateListAnimator(null);
  LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-2,-2);q.topMargin=dp(c,5);
  b.setLayoutParams(q);return b;
 }
 static void menu(Activity c,String heading,String[] choices,int checked,IntConsumer select,Runnable closed){
  Dialog d=new Dialog(c);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout body=new LinearLayout(c);body.setOrientation(LinearLayout.VERTICAL);
  body.setPadding(dp(c,12),dp(c,10),dp(c,12),dp(c,12));body.setBackground(card(c));body.setClipToOutline(true);
  LinearLayout top=new LinearLayout(c);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(c,9),0,dp(c,2),dp(c,5));
  TextView title=new TextView(c);title.setText(heading);title.setTextColor(TEXT);title.setTextSize(19);
  title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));if(android.os.Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
  top.addView(title,new LinearLayout.LayoutParams(0,-2,1));top.addView(close(c,"닫기",d::dismiss));body.addView(top);
  ScrollView scroll=new ScrollView(c);scroll.setVerticalScrollBarEnabled(false);
  LinearLayout rows=new LinearLayout(c);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);
  body.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
  for(int i=0;i<choices.length;i++){
   int index=i;boolean chosen=i==checked;
   TextView row=new TextView(c);row.setText(choices[i]+(chosen?"  ✓":""));row.setSelected(chosen);row.setTextSize(15);
   row.setGravity(Gravity.CENTER_VERTICAL);row.setMinHeight(dp(c,50));row.setTextColor(chosen?MUTED:TEXT);
   row.setPadding(dp(c,14),dp(c,8),dp(c,14),dp(c,8));
   row.setBackground(touch(c,chosen?0xff3b3249:Color.TRANSPARENT,15));row.setFocusable(true);
   row.setOnClickListener(v->{d.dismiss();select.accept(index);});rows.addView(row,new LinearLayout.LayoutParams(-1,-2));
  }
  d.setContentView(body);d.setCanceledOnTouchOutside(true);
  if(closed!=null)d.setOnDismissListener(x->closed.run());
  d.show();Window w=d.getWindow();
  if(w!=null){
   w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.55f);
   w.setLayout(dialogWidth(c),-2);
   int height=Math.min(dp(c,330),(int)(c.getResources().getConfiguration().screenHeightDp*c.getResources().getDisplayMetrics().density*.58f));
   if(choices.length*dp(c,50)>height){scroll.getLayoutParams().height=height;scroll.requestLayout();}
  }
 }
 private static int dialogWidth(Activity c){
  int available=c.getResources().getConfiguration().screenWidthDp;
  return dp(c,Math.min(420,Math.max(200,available-36)));
 }
 static void show(Activity c,AlertDialog.Builder builder){
  AlertDialog d=builder.create();d.show();Window w=d.getWindow();
  if(w!=null){w.setBackgroundDrawable(card(c));w.setLayout(dialogWidth(c),-2);w.setDimAmount(.55f);}
  for(int key:new int[]{AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_POSITIVE}){
   Button b=d.getButton(key);if(b==null)continue;
   b.setTextColor(key==AlertDialog.BUTTON_POSITIVE?0xffff9fae:TEXT);b.setAllCaps(false);
   b.setPadding(dp(c,12),0,dp(c,12),0);b.setMinHeight(dp(c,48));
   b.setBackground(touch(c,key==AlertDialog.BUTTON_POSITIVE?0xff3d2631:0xff302e38,24));b.setStateListAnimator(null);
  }
 }
}
