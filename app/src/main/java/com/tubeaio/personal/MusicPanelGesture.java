package com.tubeaio.personal;
final class MusicPanelGesture {
 static final int NONE=0,VERTICAL=1,HORIZONTAL=2;
 private MusicPanelGesture(){}
 static int lock(float dx,float dy,boolean verticalAllowed,int horizontalLock,int verticalLock){
  float x=Math.abs(dx),y=Math.abs(dy);
  if(x>=horizontalLock&&x>y*1.40f)return HORIZONTAL;
  if(verticalAllowed&&dy>=verticalLock&&dy>x*1.30f)return VERTICAL;
  return NONE;
 }
 // Deliberate track swipe: 20% of the viewport, bounded by 72–110 dp.
 static int trackDelta(float dx,float dy,int width,int minimum,int maximum){
  float distance=Math.max(minimum,Math.min(maximum,width*.20f));
  if(Math.abs(dx)<distance||Math.abs(dx)<Math.abs(dy)*1.35f)return 0;
  return dx>0?1:-1;
 }
}