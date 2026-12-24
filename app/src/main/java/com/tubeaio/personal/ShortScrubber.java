package com.tubeaio.personal;

import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;

final class ShortScrubber extends View {
 interface OnSeek {void seek(long positionMs);}
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final int accent;
 private final OnSeek onSeek;
 private final int[] location=new int[2];
 private final float density,scaledSp;
 private final int slop;
 private long position,duration,preview;
 private boolean seekable,held,moved;
 private float downX;
 ShortScrubber(Context c,int accent,OnSeek onSeek){
  super(c);this.accent=accent;this.onSeek=onSeek;
  density=getResources().getDisplayMetrics().density;
  scaledSp=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,14,getResources().getDisplayMetrics());
  slop=ViewConfiguration.get(c).getScaledTouchSlop();
  setFocusable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);setContentDescription(UiText.t(R.string.ui_shorts_playback_position));
 }
 private float dp(float px){return density*px;}
 private float start(){return dp(12);}
 private float end(){return Math.max(start()+1,getWidth()-dp(68));}
 private float rail(){return getHeight()-dp(13.5f);}
 void update(long now,long total,boolean canSeek){
  duration=Math.max(0,total);position=Math.max(0,Math.min(duration,now));seekable=canSeek&&duration>0;
  if(held&&!seekable)cancel();
  invalidate();
 }
 void reset(){held=false;moved=false;update(0,0,false);}
 void cancel(){held=false;moved=false;invalidate();}
 boolean isHeld(){return held;}
 boolean begin(MotionEvent e){
  if(!seekable||!isShown())return false;
  getLocationOnScreen(location);
  float x=e.getRawX()-location[0],y=e.getRawY()-location[1];
  if(x<start()-dp(9)||x>end()+dp(12)||Math.abs(y-rail())>dp(14))return false;
  downX=x;preview=position;held=true;moved=false;invalidate();return true;
 }
 void handle(MotionEvent e){
  if(!held)return;
  int action=e.getActionMasked();
  if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){cancel();return;}
  if(action!=MotionEvent.ACTION_MOVE&&action!=MotionEvent.ACTION_UP)return;
  getLocationOnScreen(location);
  float x=e.getRawX()-location[0];
  if(Math.abs(x-downX)>slop)moved=true;
  if(moved){
   float f=Math.max(0,Math.min(1,(x-start())/(end()-start())));
   preview=Math.round(f*duration);invalidate();
  }
  if(action==MotionEvent.ACTION_UP){
   long requested=preview;boolean commit=moved;cancel();
   if(commit)setPosition(requested);
   else performClick();
  }
 }
 @Override public boolean performClick(){super.performClick();return true;}
 private boolean setPosition(long ms){
  if(!seekable||duration<=0)return false;
  position=Math.max(0,Math.min(duration-1,ms));invalidate();onSeek.seek(position);return true;
 }
 @Override protected void onDraw(Canvas canvas){
  super.onDraw(canvas);
  float left=start(),right=end(),y=rail();
  long shown=held?preview:position;
  float fill=left+(right-left)*(duration>0?(float)shown/duration:0);
  float width=dp(held?4:2.5f);
  paint.setStyle(Paint.Style.FILL);paint.setColor(held?0xff797781:0x664d4b56);
  canvas.drawRoundRect(left,y-width/2,right,y+width/2,width/2,width/2,paint);
  if(fill>left){
   paint.setColor(accent);canvas.drawRoundRect(left,y-width/2,fill,y+width/2,width/2,width/2,paint);
  }
  if(!held)return;
  paint.setColor(Color.WHITE);canvas.drawCircle(fill,y,dp(5.5f),paint);
  String time=clock(shown)+" / "+clock(duration);
  paint.setTextSize(scaledSp);paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setTextAlign(Paint.Align.CENTER);
  float cx=(left+right)/2f, half=Math.min((right-left)/2f,paint.measureText(time)/2f+dp(14));
  float low=y-dp(10),high=low-Math.max(dp(30),scaledSp+dp(8));
  paint.setColor(0xeb202026);canvas.drawRoundRect(cx-half,high,cx+half,low,dp(12),dp(12),paint);
  paint.setColor(Color.WHITE);canvas.drawText(time,cx,(high+low-paint.ascent()-paint.descent())/2f,paint);
 }
 private static String clock(long ms){
  long s=ms/1000;
  return s>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60)
      :String.format(Locale.ROOT,"%d:%02d",s/60,s%60);
 }
 @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n){
  super.onInitializeAccessibilityNodeInfo(n);
  n.setClassName("android.widget.SeekBar");
  if(!seekable)return;
  n.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT,0,duration,position));
  n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
  n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
  n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
  if(android.os.Build.VERSION.SDK_INT>=30)n.setStateDescription(clock(position)+" / "+clock(duration));
 }
 @Override public boolean performAccessibilityAction(int action,Bundle arguments){
  if(action==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()&&arguments!=null)
   return setPosition(Math.round(arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)));
  if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)return setPosition(position+Math.max(1000,duration/20));
  if(action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)return setPosition(position-Math.max(1000,duration/20));
  return super.performAccessibilityAction(action,arguments);
 }
 @Override public boolean onKeyDown(int key,KeyEvent e){
  if(seekable&&(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT))
   return setPosition(position+(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1)*Math.max(1000,duration/20));
  return super.onKeyDown(key,e);
 }
}
