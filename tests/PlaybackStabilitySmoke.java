package com.tubeaio.personal;

public final class PlaybackStabilitySmoke {
 private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
 public static void main(String[] args){
  PlaybackStability p=new PlaybackStability();
  check(!p.stalled(0,10000,10000),"initial sample");
  check(!p.stalled(21000,10000,10500),"growing buffer must not reconnect");
  check(!p.stalled(42000,10000,10750),"ongoing slow progress");
  check(p.stalled(64000,10000,10750),"no progress timeout");
  p.reset();
  check(!p.stalled(90000,30000,30000),"reset on seek or new source");
  check(!p.stalled(111999,30000,30000),"wait full timeout");
  check(p.stalled(112000,30000,30000),"genuine stall");
  check(!PlaybackStability.mayPrefetch(true,true,17999,40000),"reserve not yet sufficient");
  check(PlaybackStability.mayPrefetch(true,true,18000,40000),"healthy long reserve");
  check(PlaybackStability.mayPrefetch(true,true,5000,5000),"fully buffered short");
  check(!PlaybackStability.mayPrefetch(false,true,20000,40000),"buffering");
  check(!PlaybackStability.mayPrefetch(true,false,20000,40000),"paused");
  check(PlaybackStability.realBuffer(30000,3f)==10000,"3x effective reserve");
  check(!PlaybackStability.mayPrefetch(true,true,30000,80000,3f),"3x insufficient reserve");
  check(PlaybackStability.mayPrefetch(true,true,54000,80000,3f),"3x sufficient reserve");
  check(PlaybackStability.needsPriority(true,false,true,29999,90000,3f,false),"urgent below 10s real");
  check(PlaybackStability.needsPriority(true,false,true,45000,90000,3f,true),"hysteresis");
  check(!PlaybackStability.needsPriority(true,false,true,54000,90000,3f,true),"release at 18s real");
  check(!PlaybackStability.needsPriority(true,false,true,5000,5000,3f,true),"fully buffered tail");
  check(PlaybackStability.needsPriority(false,true,true,60000,90000,1f,false),"buffering always urgent");
  check(!PlaybackStability.needsPriority(true,false,false,0,90000,1f,true),"paused releases priority");
  System.out.println("PASS: stall recovery, speed-aware reserve and hysteresis");
 }
}
