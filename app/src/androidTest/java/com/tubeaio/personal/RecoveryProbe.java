package com.tubeaio.personal;

import android.app.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import androidx.media3.common.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import java.util.Collections;

/** Emulator-only integration probe. No test hook in the production APK. */
@androidx.media3.common.util.UnstableApi
public final class RecoveryProbe extends Instrumentation {
 private boolean music,screenOff,denied;
 @Override public void onCreate(Bundle args){super.onCreate(args);music="true".equals(args.getString("music"));screenOff="true".equals(args.getString("screenOff"));denied="true".equals(args.getString("denied"));start();}
 private void check(boolean value,String message){if(!value)throw new AssertionError(message);}
 private boolean await(java.util.function.BooleanSupplier condition,long timeout){
  long end=SystemClock.elapsedRealtime()+timeout;
  while(SystemClock.elapsedRealtime()<end){
   boolean[] result={false};runOnMainSync(()->result[0]=condition.getAsBoolean());
   if(result[0])return true;SystemClock.sleep(250);
  }return false;
 }
 @Override public void onStart(){
  Bundle result=new Bundle();
  try{
   Intent launch=new Intent(Intent.ACTION_SEND).setClass(getTargetContext(),MainActivity.class).setType("text/plain")
    .putExtra(Intent.EXTRA_TEXT,"https://"+(music?"music":"www")+".youtube.com/watch?v=aqz-KE-bpKQ").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   Activity activity=startActivitySync(launch);
   check(await(()->PlaybackService.player!=null&&PlaybackService.player.isPlaying()&&PlaybackService.player.getCurrentPosition()>3000,45000),"initial playback");
   getUiAutomation().executeShellCommand("input keyevent 3").close();SystemClock.sleep(1000);
   runOnMainSync(()->activity.finish());
   check(await(activity::isDestroyed,8000),"activity destroyed");
   check(await(()->PlaybackService.player!=null&&PlaybackService.player.isPlaying(),8000),"service still playing");
   if(screenOff){getUiAutomation().executeShellCommand("input keyevent 223").close();SystemClock.sleep(1000);}
   check(await(()->!screenOff||!getTargetContext().getSystemService(PowerManager.class).isInteractive(),5000),"screen off");
   check(await(()->!music||PlaybackService.musicMode,5000),"music mode");
   final long[] position={0};
   runOnMainSync(()->{
    var player=PlaybackService.player;position[0]=player.getCurrentPosition();
    var source=new ProgressiveMediaSource.Factory(()->new BaseDataSource(true){
     @Override public long open(DataSpec spec)throws java.io.IOException{
      throw new HttpDataSource.InvalidResponseCodeException(denied?403:503,"QA simulated HTTP response",null,Collections.emptyMap(),spec,new byte[0]);
     }
     @Override public int read(byte[] b,int o,int l){return -1;}
     @Override public Uri getUri(){return null;}
     @Override public void close(){}
    }).setLoadErrorHandlingPolicy(new PlaybackRecovery.LoadPolicy()).createMediaSource(MediaItem.fromUri("https://example.invalid/qa-expired-stream"));
    player.setMediaSource(source);player.seekTo(position[0]);player.prepare();player.setPlayWhenReady(true);
   });
   check(await(()->PlaybackService.recovering()||PlaybackService.player.getPlayerError()!=null,15000),"injected error detected");
   if(denied){
    check(await(PlaybackService::accessDenied,5000),"access refused");
    SystemClock.sleep(2500);
    runOnMainSync(()->{PlaybackService.retry();check(PlaybackService.accessDenied()&&!PlaybackService.recovering()&&!PlaybackService.wantsPlay(),"no retry after refusal");});
    result.putString("stream","PASS: synthetic HTTP 403 with unknown expiry, no automatic or repeated direct request");finish(Activity.RESULT_OK,result);return;
   }
   check(await(()->PlaybackService.player!=null&&PlaybackService.player.isPlaying()&&PlaybackService.player.getCurrentPosition()>=position[0],60000),"background recovery and resume");
   final long[] resumed={0};
   runOnMainSync(()->resumed[0]=PlaybackService.player.getCurrentPosition());
   result.putString("stream","\nPASS: Activity destroyed, music="+music+", screenOff="+screenOff+", synthetic HTTP 503, real stream refresh and continued playback; position "+position[0]+" -> "+resumed[0]+" ms\n");
   finish(Activity.RESULT_OK,result);
  }catch(Throwable failure){result.putString("stream","\nFAIL "+failure+"\n");finish(Activity.RESULT_CANCELED,result);}
 }
}
