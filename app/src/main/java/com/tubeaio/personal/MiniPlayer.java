package com.tubeaio.personal;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.media3.common.Player;
import java.util.Objects;
import java.util.function.BiConsumer;

final class MiniPlayer extends LinearLayout {
 private final ImageView cover;
 private final TextView title,artist;
 private final ImageButton play;
 private final ProgressBar progress;
 private final BiConsumer<ImageView,String> loadPhoto;
 private String photo="";
 MiniPlayer(Context c,Runnable open,Runnable queue,Runnable toggle,Runnable close,BiConsumer<ImageView,String> loader){
  super(c);loadPhoto=loader;setOrientation(VERTICAL);setBackgroundColor(0xff25242b);
  View rule=new View(c);rule.setBackgroundColor(0xff3b3843);addView(rule,new LayoutParams(-1,dp(1)));
  LinearLayout strip=new LinearLayout(c);strip.setGravity(Gravity.CENTER_VERTICAL);strip.setPadding(dp(9),0,dp(3),0);
  addView(strip,new LayoutParams(-1,dp(54)));
  LinearLayout metadata=new LinearLayout(c);metadata.setGravity(Gravity.CENTER_VERTICAL);
  metadata.setPadding(0,0,dp(4),0);metadata.setOnClickListener(v->open.run());metadata.setFocusable(true);
  strip.addView(metadata,new LayoutParams(0,-1,1));
  cover=new ImageView(c);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
  cover.setBackground(PanelUi.round(c,0xff413d49,6));cover.setClipToOutline(true);
  cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  metadata.addView(cover,new LayoutParams(dp(52),dp(33)));
  LinearLayout words=new LinearLayout(c);words.setOrientation(VERTICAL);words.setPadding(dp(9),0,0,0);
  metadata.addView(words,new LayoutParams(0,-2,1));
  title=new TextView(c);title.setTextColor(0xfff5f4f8);title.setTextSize(13);
  title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
  words.addView(title,new LayoutParams(-1,-2));
  artist=new TextView(c);artist.setTextSize(11);artist.setTextColor(0xffc7c3d0);
  artist.setSingleLine();artist.setEllipsize(TextUtils.TruncateAt.END);words.addView(artist,new LayoutParams(-1,-2));
  strip.addView(action(NavIcon.QUEUE,UiText.t(R.string.ui_queue),queue),new LayoutParams(dp(43),dp(48)));
  play=action(NavIcon.PLAY,UiText.t(R.string.ui_playback),toggle);strip.addView(play,new LayoutParams(dp(43),dp(48)));
  strip.addView(action(NavIcon.CLOSE,UiText.t(R.string.ui_stop_playback),close),new LayoutParams(dp(46),dp(48)));
  progress=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);
  progress.setMax(1000);progress.setProgressTintList(ColorStateList.valueOf(0xffff5369));
  progress.setProgressBackgroundTintList(ColorStateList.valueOf(0xff35323d));addView(progress,new LayoutParams(-1,dp(2)));
 }
 private int dp(int n){return PanelUi.dp(getContext(),n);}
 private ImageButton action(int icon,String label,Runnable click){
  var b=new ImageButton(getContext());b.setScaleType(ImageView.ScaleType.FIT_CENTER);
  b.setPadding(dp(11),dp(11),dp(11),dp(11));setIcon(b,icon,label);
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28ffffff),null,PanelUi.round(getContext(),Color.WHITE,24)));
  b.setOnClickListener(v->click.run());return b;
 }
 private static void setIcon(ImageButton b,int icon,String label){
  b.setImageDrawable(new NavIcon(icon,Color.WHITE));b.setContentDescription(label);
 }
 void content(String name,String author,String image){
  if(!TextUtils.equals(title.getText(),name))title.setText(name);
  if(!TextUtils.equals(artist.getText(),author))artist.setText(author);
  artist.setVisibility(TextUtils.isEmpty(author)?View.GONE:View.VISIBLE);
  if(!Objects.equals(photo,image)){
   photo=image;cover.setImageDrawable(null);cover.setTag(image);
   if(!TextUtils.isEmpty(image))loadPhoto.accept(cover,image);
  }
 }
 void status(Player player,boolean live){
  boolean playing=player!=null&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED;
  String label=playing?UiText.t(R.string.ui_pause):UiText.t(R.string.ui_playback);
  if(!label.contentEquals(play.getContentDescription()))setIcon(play,playing?NavIcon.PAUSE:NavIcon.PLAY,label);
  long duration=player==null?0:player.getDuration();
  progress.setProgress(live||duration<=0?0:(int)Math.min(1000,player.getCurrentPosition()*1000/duration));
 }
}
