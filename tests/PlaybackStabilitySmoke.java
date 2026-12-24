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
  check(!PlaybackStability.mayPrefetch(true,true,11999,40000),"reserve not yet sufficient");
  check(PlaybackStability.mayPrefetch(true,true,12000,40000),"healthy long reserve");
  check(PlaybackStability.mayPrefetch(true,true,5000,5000),"fully buffered short");
  check(!PlaybackStability.mayPrefetch(false,true,20000,40000),"buffering");
  check(!PlaybackStability.mayPrefetch(true,false,20000,40000),"paused");
  System.out.println("PASS: progress-aware stall recovery and prefetch gate");
 }
}
