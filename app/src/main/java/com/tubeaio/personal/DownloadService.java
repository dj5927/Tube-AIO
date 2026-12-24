package com.tubeaio.personal;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

/** User-started foreground data transfer, independent of PlaybackService and activities. */
@androidx.media3.common.util.UnstableApi
public final class DownloadService extends Service {
 private static final String CHANNEL="video_downloads";
 private static final int NOTICE=73;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final Set<String> active=new HashSet<>();
 private int latestStart;
 private volatile boolean stopped;
 static void enqueue(Context c,String title,String video,String audio,String fallback,String filename){
  String id=DownloadJobs.create(c,title,filename);
  Intent request=new Intent(c,DownloadService.class).putExtra("id",id).putExtra("title",title)
      .putExtra("video",video).putExtra("audio",audio).putExtra("fallback",fallback).putExtra("filename",filename);
  try{c.startForegroundService(request);}catch(RuntimeException e){DownloadJobs.update(c,id,DownloadJobs.FAILED,0,-1);throw e;}
 }
 @Override public void onCreate(){
  super.onCreate();
  getSystemService(NotificationManager.class).createNotificationChannel(
      new NotificationChannel(CHANNEL,UiText.t(R.string.dl_title),NotificationManager.IMPORTANCE_LOW));
 }
 private Notification notification(String title,String phase,long bytes,long total){
  Intent intent=new Intent(this,MainActivity.class).setAction("com.tubeaio.personal.SHOW_DOWNLOADS")
      .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent open=PendingIntent.getActivity(this,73,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  int percent=DownloadJobs.percent(bytes,total);
  return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
      .setContentTitle(title).setContentText(phaseText(phase)+(percent<0?"":" · "+percent+"%"))
      .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).setProgress(100,Math.max(0,percent),percent<0).build();
 }
 static String phaseText(String phase){
  return UiText.t(switch(phase){
   case DownloadJobs.QUEUED -> R.string.dl_waiting;
   case DownloadJobs.VIDEO -> R.string.dl_video;
   case DownloadJobs.AUDIO -> R.string.dl_audio;
   case DownloadJobs.PAIR -> R.string.dl_pair;
   case DownloadJobs.MUX -> R.string.dl_merging;
   case DownloadJobs.SAVING -> R.string.dl_saving;
   case DownloadJobs.FALLBACK -> R.string.dl_fallback;
   case DownloadJobs.FAILED -> R.string.ui_download_failed;
   default -> R.string.ui_downloading;
  });
 }
 @Override public int onStartCommand(Intent i,int flags,int startId){
  latestStart=startId;
  if(i==null){stopSelf(startId);return START_NOT_STICKY;}
  String id=i.getStringExtra("id"),title=i.getStringExtra("title"),filename=i.getStringExtra("filename");
  if(id==null||filename==null||title==null){if(active.isEmpty())stopSelf(startId);return START_NOT_STICKY;}
  if(!active.add(id))return START_NOT_STICKY;
  if(active.size()==1)startForeground(NOTICE,notification(title,DownloadJobs.QUEUED,0,-1));
  worker.execute(()->{
   PowerManager.WakeLock lock=null;boolean ok=false;
   try{
    lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"TubeAIO:download");
    lock.acquire(6L*60*60*1000);
    long[] last={0};String[] previous={""};
    VideoDownload.save(this,i.getStringExtra("video"),i.getStringExtra("audio"),i.getStringExtra("fallback"),filename,(phase,bytes,total)->{
     long now=SystemClock.elapsedRealtime();
     if(!phase.equals(previous[0])||now-last[0]>=500){
      previous[0]=phase;last[0]=now;DownloadJobs.update(this,id,phase,bytes,total);
      ui.post(()->{if(!stopped&&active.contains(id))getSystemService(NotificationManager.class).notify(NOTICE,notification(title,phase,bytes,total));});
     }
    });
    ok=true;
   }catch(Exception e){android.util.Log.w("TubeDownload","background save failed: "+e.getClass().getSimpleName());}
   finally{
    if(lock!=null&&lock.isHeld())lock.release();
    if(ok)DownloadJobs.remove(this,id);else DownloadJobs.update(this,id,DownloadJobs.FAILED,0,-1);
    boolean success=ok;
    ui.post(()->finish(id,title,success));
   }
  });
  return START_NOT_STICKY;
 }
 private void finish(String id,String title,boolean ok){
  if(stopped)return;
  active.remove(id);
  NotificationManager manager=getSystemService(NotificationManager.class);
  Intent intent=new Intent(this,MainActivity.class).setAction("com.tubeaio.personal.SHOW_DOWNLOADS")
      .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent open=PendingIntent.getActivity(this,74,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  manager.notify(id.hashCode(),new Notification.Builder(this,CHANNEL)
      .setSmallIcon(ok?android.R.drawable.stat_sys_download_done:android.R.drawable.stat_notify_error)
      .setContentTitle(title).setContentText(UiText.t(ok?R.string.ui_download_complete:R.string.ui_download_failed))
      .setContentIntent(open).setAutoCancel(true).build());
  if(active.isEmpty()){stopForeground(STOP_FOREGROUND_REMOVE);stopSelfResult(latestStart);}
 }
 @Override public void onTimeout(int startId,int fgsType){stopSelf();}
 @Override public IBinder onBind(Intent intent){return null;}
 @Override public void onDestroy(){
  stopped=true;worker.shutdownNow();ui.removeCallbacksAndMessages(null);
  for(String id:active)DownloadJobs.update(this,id,DownloadJobs.FAILED,0,-1);
  active.clear();super.onDestroy();
 }
}
