package com.tubeaio.personal;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.*;
import java.util.concurrent.*;

public final class FollowJob extends JobService {
 static final int JOB=22011;
 static final int NOW=22012;
 private static final long INTERVAL=15*60_000L;
 private static final long FOREGROUND_INTERVAL=5*60_000L;
 private static long lastKick=-FOREGROUND_INTERVAL;
 static final String CHANNEL="follow_uploads";
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Map<Integer,Future<?>> running=new HashMap<>();
 private final Map<Integer,JobParameters> active=new HashMap<>();
 private final Handler main=new Handler(Looper.getMainLooper());
 private static NotificationManager notifications(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  n.createNotificationChannel(new NotificationChannel(CHANNEL,UiText.t(R.string.ui_new_subscription_videos),NotificationManager.IMPORTANCE_DEFAULT));
  return n;
 }
 static boolean permitted(Context c){
  NotificationManager n=notifications(c);
  return (Build.VERSION.SDK_INT<33||c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
       &&n.areNotificationsEnabled()&&n.getNotificationChannel(CHANNEL).getImportance()!=NotificationManager.IMPORTANCE_NONE;
 }
 static void schedule(Context c){
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);
  if(!FollowStore.alerts(c)||!permitted(c)){scheduler.cancel(JOB);scheduler.cancel(NOW);return;}
  ComponentName service=new ComponentName(c,FollowJob.class);
  JobInfo pending=scheduler.getPendingJob(JOB);
  if(pending==null||pending.getIntervalMillis()!=INTERVAL){
   int result=scheduler.schedule(new JobInfo.Builder(JOB,service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(INTERVAL).build());
   android.util.Log.d("TubeFollow","periodic scheduled="+(result==JobScheduler.RESULT_SUCCESS));
  }
  long now=SystemClock.elapsedRealtime();
  if(now-lastKick>=FOREGROUND_INTERVAL&&scheduler.getPendingJob(NOW)==null){
   int result=scheduler.schedule(new JobInfo.Builder(NOW,service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
      .setBackoffCriteria(60_000L,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
   if(result==JobScheduler.RESULT_SUCCESS)lastKick=now;
   android.util.Log.d("TubeFollow","foreground check scheduled="+(result==JobScheduler.RESULT_SUCCESS));
  }
 }
 @Override public boolean onStartJob(JobParameters params){
  if(!FollowStore.alerts(this)||!permitted(this))return false;
  int job=params.getJobId();active.put(job,params);
  running.put(job,worker.submit(()->{
   boolean retry=false;int checked=0,posted=0;
   List<FollowStore.Channel> channels=FollowStore.alertChannels(this);
   SharedPreferences scan=getSharedPreferences("follow_alert_scan",MODE_PRIVATE);
   String key=FollowBatch.key(channels);int offset=key.equals(scan.getString("key",""))?scan.getInt("next",0):0;
   var batch=FollowBatch.window(channels,offset);
   try{
    for(var channel:batch.entries()){
     if(Thread.currentThread().isInterrupted()||!FollowStore.alerts(this)||!permitted(this))break;
     if(!FollowStore.isCurrent(this,channel))continue;
     try{
      var feed=FollowFeed.fetch(channel,true);
      int count=0;FollowFeed.Post latest=null;
      for(var post:feed)if(post.published>channel.seen){
       count++;if(latest==null||post.published>latest.published)latest=post;
      }
      if(Thread.currentThread().isInterrupted()||!FollowStore.alerts(this)||!permitted(this))break;
      checked++;
      synchronized(FollowStore.class){
       if(latest!=null&&FollowStore.isCurrent(this,channel)&&permitted(this)){
        notifyChannel(channel,latest,count);
        if(FollowStore.record(this,channel,latest.published))posted++;
       }
      }
     }catch(Exception ignored){retry=true;android.util.Log.w("TubeFollow","subscription check failed; will retry");}
    }
   }finally{
    android.util.Log.d("TubeFollow","check finished channels="+checked+" posted="+posted+" retry="+retry);
    if(!Thread.currentThread().isInterrupted())scan.edit().putString("key",key).putInt("next",batch.next()).apply();
    final boolean again=retry&&batch.total()<=FollowBatch.SIZE;
    if(!Thread.currentThread().isInterrupted())main.post(()->{
     if(active.get(job)!=params)return;
     active.remove(job);running.remove(job);
     jobFinished(params,again&&FollowStore.alerts(this)&&permitted(this));
    });
   }
  }));
  return true;
 }
 @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
 private void notifyChannel(FollowStore.Channel channel,FollowFeed.Post post,int count){
  NotificationManager manager=notifications(this);
  Intent open=new Intent(this,MainActivity.class).setAction(Intent.ACTION_SEND).setType("text/plain")
      .putExtra(Intent.EXTRA_TEXT,post.url()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,channel.id.hashCode(),open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  manager.notify("follow_"+channel.id,1,new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play)
      .setContentTitle(channel.name+UiText.t(R.string.ui_new_videos)+(count>1?" "+count+UiText.t(R.string.ui_items_712bf):"")).setContentText(post.title)
      .setStyle(new Notification.BigTextStyle().bigText(post.title)).setContentIntent(pi)
      .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build());
 }
 @Override public boolean onStopJob(JobParameters p){active.remove(p.getJobId());Future<?> task=running.remove(p.getJobId());if(task!=null)task.cancel(true);return FollowStore.alerts(this)&&permitted(this);}
 @Override public void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
