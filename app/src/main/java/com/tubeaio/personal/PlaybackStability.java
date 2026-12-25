package com.tubeaio.personal;

/** Playback-first policy. Time values are milliseconds. No Android dependencies. */
final class PlaybackStability {
 static final int MIN_BUFFER=30000, MAX_BUFFER=75000, START_BUFFER=1000, RESUME_BUFFER=3500;
 static final long STALL_TIMEOUT=22000, PREFETCH_RESERVE=18000, PRIORITY_RESERVE=10000;
 private long lastProgress=-1,lastBuffered=-1,position=-1;
 void reset(){lastProgress=-1;lastBuffered=-1;position=-1;}
 // Buffer growth means the current connection is still making progress.
 boolean stalled(long now,long at,long buffered){
  if(lastProgress<0||Math.abs(at-position)>1000||buffered>lastBuffered+200){
   lastProgress=now;lastBuffered=buffered;position=at;
   return false;
  }
  if(buffered<lastBuffered-1000){lastProgress=now;lastBuffered=buffered;}
  return now-lastProgress>=STALL_TIMEOUT;
 }
 // Reserve is measured in real playback time, not media time (3x drains it three times faster).
 static long realBuffer(long mediaMs,float speed){
  float rate=Float.isFinite(speed)&&speed>0?speed:1f;
  return (long)(Math.max(0,mediaMs)/(double)rate);
 }
 static boolean needsPriority(boolean ready,boolean buffering,boolean requested,long ahead,long remaining,float speed,boolean alreadyUrgent){
  if(!requested)return false;
  if(buffering)return true;
  if(!ready)return false;
  if(remaining>=0&&ahead>=Math.max(0,remaining-200))return false;
  return realBuffer(ahead,speed)<(alreadyUrgent?PREFETCH_RESERVE:PRIORITY_RESERVE);
 }
 static boolean mayPrefetch(boolean ready,boolean playing,long ahead,long remaining){
  return mayPrefetch(ready,playing,ahead,remaining,1f);
 }
 static boolean mayPrefetch(boolean ready,boolean playing,long ahead,long remaining,float speed){
  return ready&&playing&&remaining>0&&(ahead>=remaining||realBuffer(ahead,speed)>=PREFETCH_RESERVE);
 }
}
