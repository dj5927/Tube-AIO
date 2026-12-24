package com.tubeaio.personal;

/** Cooperative priority for auxiliary downloads; never blocks the player thread. */
final class PlaybackPriority {
 private static volatile boolean urgent;
 private PlaybackPriority(){}
 static boolean urgent(){return urgent;}
 @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
 static void update(boolean needsData){
  boolean changed=needsData&&!urgent;urgent=needsData;
  if(changed)PlayerBytes.cancel();
 }
 /** Throttle actual transferred bytes, not the number of socket reads. */
 static final class DownloadPacer {
  private long bytes,started;
  void received(int count)throws java.io.InterruptedIOException{
   if(!urgent){bytes=0;started=0;return;}
   long now=android.os.SystemClock.elapsedRealtime();
   if(started==0){started=now;bytes=0;}
   bytes+=count;
   long delay=bytes*1000/524288-(now-started);
   try{
    while(delay>0&&urgent){long wait=Math.min(100,delay);Thread.sleep(wait);delay-=wait;}
   }catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.InterruptedIOException();}
   if(now-started>2000||!urgent){bytes=0;started=0;}
  }
 }
}
