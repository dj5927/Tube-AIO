package com.tubeaio.personal;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class ShortPan {
 interface Feed {
  boolean bind(int direction,ImageView picture,TextView title);
  void open(int direction);
 }
 private final FrameLayout host;
 private final View player,controls;
 private final Feed feed;
 private Panel cover,incoming;
 private int direction;
 private boolean hasItem,settling;
 private long version;
 private final class Panel {
  final FrameLayout box;
  final ImageView art;
  final TextView label;
  Panel(Context c){
   box=new FrameLayout(c);box.setBackgroundColor(Color.BLACK);
   art=new ImageView(c);art.setScaleType(ImageView.ScaleType.FIT_CENTER);
   box.addView(art,new FrameLayout.LayoutParams(-1,-1));
   label=new TextView(c);label.setTextColor(Color.WHITE);label.setTextSize(17);label.setMaxLines(2);
   label.setPadding(dp(14),dp(14),dp(88),dp(20));
   GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xdf000000});
   label.setBackground(shade);
   box.addView(label,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
   box.setVisibility(View.GONE);host.addView(box,new FrameLayout.LayoutParams(-1,-1));
  }
  void hide(){box.animate().cancel();box.setAlpha(1);box.setTranslationY(0);box.setVisibility(View.GONE);}
 }
 ShortPan(FrameLayout host,View player,View controls,Feed feed){
  this.host=host;this.player=player;this.controls=controls;this.feed=feed;
  cover=new Panel(host.getContext());incoming=new Panel(host.getContext());controls.bringToFront();
 }
 private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
 boolean isSettling(){return settling;}
 void showInitial(java.util.function.BiConsumer<ImageView,TextView> bind){
  cover.hide();cover.art.setImageDrawable(null);bind.accept(cover.art,cover.label);
  cover.box.setVisibility(View.VISIBLE);cover.box.bringToFront();controls.bringToFront();
 }
 void begin(int delta){
  if(settling)return;
  direction=delta;
  incoming.box.animate().cancel();incoming.box.setAlpha(1);
  incoming.art.setImageDrawable(null);
  hasItem=feed.bind(delta,incoming.art,incoming.label);
  if(hasItem){
   incoming.box.bringToFront();incoming.box.setTranslationY(delta*host.getHeight());
   incoming.box.setVisibility(View.VISIBLE);
  }
 }
 void drag(float dy){
  if(!hasItem||settling)return;
  float height=host.getHeight();
  float signed=direction>0?Math.max(-height,Math.min(0,dy)):Math.min(height,Math.max(0,dy));
  player.setTranslationY(signed);controls.setTranslationY(signed);
  if(cover.box.getVisibility()==View.VISIBLE)cover.box.setTranslationY(signed);
  incoming.box.setTranslationY(direction*height+signed);
 }
 void finish(boolean commit){
  if(settling)return;
  if(!hasItem){resetPositions();return;}
  settling=true;long run=++version;
  int height=host.getHeight();int delta=direction;
  long ms=commit?155:175;float end=commit?-delta*height:0;
  player.animate().translationY(end).setDuration(ms).start();controls.animate().translationY(end).setDuration(ms).start();
  if(cover.box.getVisibility()==View.VISIBLE)cover.box.animate().translationY(end).setDuration(ms).start();
  incoming.box.animate().translationY(commit?0:delta*height).setDuration(ms).withEndAction(()->{
   if(run!=version)return;
   settling=false;hasItem=false;
   if(!commit){incoming.hide();resetPositions();return;}
   cover.hide();
   Panel old=cover;cover=incoming;incoming=old;
   cover.box.setAlpha(1);cover.box.setTranslationY(0);
   controls.bringToFront();
   resetPositions();
   feed.open(delta);
  }).start();
 }
 void frameReady(){
  if(cover.box.getVisibility()==View.VISIBLE&&!settling){
   final Panel active=cover;long run=version;
   active.box.animate().alpha(0).setDuration(115).withEndAction(()->{
    if(run==version&&active==cover&&!settling)active.hide();
   }).start();
  }
 }
 void reset(){
  version++;settling=false;hasItem=false;
  cover.hide();incoming.hide();resetPositions();
 }
 private void resetPositions(){
  player.animate().cancel();controls.animate().cancel();
  player.setTranslationY(0);controls.setTranslationY(0);
  cover.box.setTranslationY(0);controls.bringToFront();
 }
}

