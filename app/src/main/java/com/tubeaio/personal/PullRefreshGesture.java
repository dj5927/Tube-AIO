package com.tubeaio.personal;

/** Captures a single downward drag that began at the very top of a feed. */
final class PullRefreshGesture {
 enum Move { PASS, CAPTURE, HELD }
 private float x,y;
 private boolean tracking,captured;

 void begin(boolean eligible,float x,float y){
  reset();tracking=eligible;this.x=x;this.y=y;
 }
 Move move(float x,float y,float slop,float threshold,boolean eligible){
  if(!tracking)return Move.PASS;
  if(captured)return Move.HELD;
  float dy=y-this.y,dx=Math.abs(x-this.x);
  if(!eligible||dy< -slop||dx>=slop&&dx>Math.abs(dy)){reset();return Move.PASS;}
  if(dy>=threshold&&dy>dx*1.2f){captured=true;return Move.CAPTURE;}
  return Move.PASS;
 }
 boolean ready(float x,float y,float threshold){
  final float dy=y-this.y;
  return captured&&dy>=threshold&&dy>Math.abs(x-this.x)*1.2f;
 }
 boolean ownsGesture(){return captured;}
 float distance(float y){return captured?Math.max(0,y-this.y):0;}
 boolean end(float x,float y,float threshold,boolean eligible){
  boolean refresh=eligible&&ready(x,y,threshold);reset();return refresh;
 }
 void reset(){tracking=false;captured=false;}
}
