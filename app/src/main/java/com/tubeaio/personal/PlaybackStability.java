package com.tubeaio.personal;

/** Playback-first policy. Time values are milliseconds. No Android dependencies. */
final class PlaybackStability {
 static final int MIN_BUFFER=30000, MAX_BUFFER=75000, START_BUFFER=1000, RESUME_BUFFER=3500;
 static final long STALL_TIMEOUT=22000, PREFETCH_RESERVE=12000;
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
 static boolean mayPrefetch(boolean ready,boolean playing,long ahead,long remaining){
  return ready&&playing&&remaining>0&&ahead>=Math.min(PREFETCH_RESERVE,remaining);
 }
}
