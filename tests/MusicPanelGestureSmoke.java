package com.tubeaio.personal;
final class MusicPanelGestureSmoke {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  check(MusicPanelGesture.lock(2,2,true,22,15)==MusicPanelGesture.NONE);
  check(MusicPanelGesture.lock(50,45,true,22,15)==MusicPanelGesture.NONE);
  check(MusicPanelGesture.lock(42,8,true,22,15)==MusicPanelGesture.HORIZONTAL);
  check(MusicPanelGesture.lock(-42,8,true,22,15)==MusicPanelGesture.HORIZONTAL);
  check(MusicPanelGesture.lock(8,40,true,22,15)==MusicPanelGesture.VERTICAL);
  check(MusicPanelGesture.lock(8,40,false,22,15)==MusicPanelGesture.NONE);
  check(MusicPanelGesture.lock(8,-40,true,22,15)==MusicPanelGesture.VERTICAL);
  check(MusicPanelGesture.verticalDelta(5,-100,70)==-1);
  check(MusicPanelGesture.verticalDelta(5,100,70)==1);
  check(MusicPanelGesture.verticalDelta(10,-40,70)==0);
  check(MusicPanelGesture.verticalDelta(90,-100,70)==0);
  for(int w:new int[]{320,393,450,850}){
   check(MusicPanelGesture.trackDelta(40,0,w,72,110)==0);
   check(MusicPanelGesture.trackDelta(140,130,w,72,110)==0);
   check(MusicPanelGesture.trackDelta(125,10,w,72,110)==1);
   check(MusicPanelGesture.trackDelta(-125,10,w,72,110)==-1);
  }
  System.out.println("PASS axis locking, right/left, short tap and diagonal rejection across 4 widths");
 }
}