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
 static void beforeDownloadRead()throws java.io.InterruptedIOException{
  if(!urgent)return;
  // Limit contention while the current video is short of data. Bound every
  // wait so a transfer is not held indefinitely and can respond to cancellation.
  try{for(int i=0;i<5&&urgent;i++)Thread.sleep(200);}
  catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.InterruptedIOException();}
 }
}
