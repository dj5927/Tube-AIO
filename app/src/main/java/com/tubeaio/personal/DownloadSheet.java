package com.tubeaio.personal;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.util.function.Consumer;

/** Download options with an explicit format choice and estimated size. */
@androidx.media3.common.util.UnstableApi
final class DownloadSheet {
 private DownloadSheet(){}
 private static int dp(Activity a,int n){return PanelUi.dp(a,n);}
 private static LinearLayout column(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private static TextView text(Activity a,String value,int size,int color){
  TextView t=new TextView(a);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;
 }
 static void show(Activity a,String title,List<DownloadChoices.Choice> choices,int selected,Consumer<DownloadChoices.Choice> start,Runnable closed){
  if(choices.isEmpty())return;
  Dialog dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout body=column(a);body.setPadding(dp(a,18),dp(a,10),dp(a,18),dp(a,18));
  boolean portrait=a.getResources().getConfiguration().screenHeightDp>=a.getResources().getConfiguration().screenWidthDp;
  body.setBackground(portrait?PanelUi.sheet(a):PanelUi.card(a));
  if(portrait){
   View handle=new View(a);handle.setBackground(PanelUi.round(a,0xff666666,3));
   LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(a,36),dp(a,4));hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(a,10);body.addView(handle,hp);
  }
  LinearLayout header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);
  TextView heading=text(a,UiText.t(choices.get(0).height()==0?R.string.ui_download_audio:R.string.ui_download_video),21,0xfffafafa);
  heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));header.addView(PanelUi.close(a,UiText.t(R.string.ui_close),dialog::dismiss));body.addView(header);
  TextView video=text(a,title,14,0xffb8b8b8);video.setMaxLines(2);video.setEllipsize(TextUtils.TruncateAt.END);
  video.setPadding(0,0,0,dp(a,14));body.addView(video);
  TextView section=text(a,UiText.t(R.string.dl_quality),13,0xffbdbdbd);section.setPadding(0,0,0,dp(a,8));body.addView(section);
  ScrollView scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);
  LinearLayout group=column(a);group.setBackground(PanelUi.round(a,0xff292929,14));scroll.addView(group);
  int maxHeight=Math.max(dp(a,100),dp(a,Math.min(280,a.getResources().getConfiguration().screenHeightDp/3)));
  body.addView(scroll,new LinearLayout.LayoutParams(-1,Math.min(maxHeight,dp(a,choices.size()*62))));
  int[] pick={Math.max(0,Math.min(selected,choices.size()-1))};
  RadioButton[] radios=new RadioButton[choices.size()];
  for(int i=0;i<choices.size();i++){
   final int index=i;var choice=choices.get(i);
   if(i>0){View rule=new View(a);rule.setBackgroundColor(0xff3a3a3a);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(a,1));lp.leftMargin=dp(a,16);group.addView(rule,lp);}
   LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(a,13),dp(a,8),dp(a,12),dp(a,8));row.setMinimumHeight(dp(a,61));
   row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),null,PanelUi.round(a,Color.WHITE,10)));
   LinearLayout words=column(a);row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
   String format=choice.joined()?"MP4":choice.direct().getFormat()==null?"":choice.direct().getFormat().getSuffix().toUpperCase(java.util.Locale.ROOT);
   String quality=choice.height()==0?UiText.t(R.string.ui_audio_only):choice.height()+"p";
   TextView name=text(a,quality+(i==selected&&choice.height()>0?" · "+UiText.t(R.string.dl_recommended):""),16,Color.WHITE);
   name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));words.addView(name);
   String detail=format;
   if(choice.estimatedBytes()>0)detail+=" · "+UiText.t(R.string.dl_approx)+" "+android.text.format.Formatter.formatShortFileSize(a,choice.estimatedBytes());
   if(!detail.isBlank()){TextView info=text(a,detail,12,0xffbdbdbd);words.addView(info);}
   RadioButton radio=new RadioButton(a);radio.setButtonTintList(ColorStateList.valueOf(0xffeeeeee));radio.setChecked(i==pick[0]);radio.setClickable(false);radio.setFocusable(false);radio.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);radios[i]=radio;row.addView(radio,new LinearLayout.LayoutParams(dp(a,40),dp(a,44)));
   row.setContentDescription(quality+" "+detail);row.setSelected(i==pick[0]);row.setFocusable(true);
   row.setOnClickListener(v->{pick[0]=index;for(int n=0;n<radios.length;n++){radios[n].setChecked(n==index);((View)radios[n].getParent()).setSelected(n==index);}});
   group.addView(row,new LinearLayout.LayoutParams(-1,-2));
  }
  TextView note=text(a,UiText.t(R.string.ui_only_download_content_you_have_permission_to_save),12,0xffaaaaaa);note.setPadding(0,dp(a,12),0,dp(a,8));body.addView(note);
  Button action=new Button(a);action.setAllCaps(false);action.setText(UiText.t(R.string.ui_download));action.setTextSize(15);action.setTextColor(0xff111111);
  action.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));action.setStateListAnimator(null);
  action.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),PanelUi.round(a,0xffeeeeee,24),PanelUi.round(a,Color.WHITE,24)));
  body.addView(action,new LinearLayout.LayoutParams(-1,dp(a,48)));
  action.setOnClickListener(v->{var choice=choices.get(pick[0]);dialog.dismiss();start.accept(choice);});
  dialog.setContentView(body);dialog.setCanceledOnTouchOutside(true);
  if(closed!=null)dialog.setOnDismissListener(d->closed.run());
  dialog.show();Window window=dialog.getWindow();
  if(window!=null){
   window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setDimAmount(.55f);
   window.setLayout(portrait?-1:dp(a,Math.min(480,a.getResources().getConfiguration().screenWidthDp-30)),-2);
   window.setGravity(portrait?Gravity.BOTTOM:Gravity.CENTER);
  }
 }
}
