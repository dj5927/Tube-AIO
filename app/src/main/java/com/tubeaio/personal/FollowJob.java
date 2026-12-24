package com.tubeaio.personal;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.concurrent.*;

public final class FollowJob extends JobService {
 static final int JOB=22011;
 static final String CHANNEL="follow_uploads";
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private Future<?> running;
 static boolean permitted(Context c){
  return (Build.VERSION.SDK_INT<33||c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
       &&c.getSystemService(NotificationManager.class).areNotificationsEnabled();
 }
 static void schedule(Context c){
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);
  if(!FollowStore.alerts(c)||!permitted(c)||FollowStore.all(c).isEmpty()){scheduler.cancel(JOB);return;}
  if(scheduler.getPendingJob(JOB)!=null)return;
  scheduler.schedule(new JobInfo.Builder(JOB,new ComponentName(c,FollowJob.class))
      .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
      .setPeriodic(30*60*1000L).build());
 }
 @Override public boolean onStartJob(JobParameters params){
  if(!FollowStore.alerts(this)||!permitted(this))return false;
  running=worker.submit(()->{
   try{
    for(var channel:FollowStore.all(this)){
     if(Thread.currentThread().isInterrupted()||!FollowStore.alerts(this)||!permitted(this))break;
     try{
      var feed=FollowFeed.fetch(channel,true);
      int count=0;FollowFeed.Post latest=null;
      for(var post:feed)if(post.published>channel.seen){
       count++;if(latest==null||post.published>latest.published)latest=post;
      }
      if(Thread.currentThread().isInterrupted()||!FollowStore.alerts(this)||!permitted(this))break;
      if(latest!=null&&FollowStore.record(this,channel,latest.published))notifyChannel(channel,latest,count);
     }catch(Exception ignored){}
    }
   }finally{if(!Thread.currentThread().isInterrupted())jobFinished(params,false);}
  });
  return true;
 }
 @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
 private void notifyChannel(FollowStore.Channel channel,FollowFeed.Post post,int count){
  NotificationManager manager=getSystemService(NotificationManager.class);
  manager.createNotificationChannel(new NotificationChannel(CHANNEL,UiText.t(R.string.ui_new_subscription_videos),NotificationManager.IMPORTANCE_DEFAULT));
  Intent open=new Intent(this,MainActivity.class).setAction(Intent.ACTION_SEND).setType("text/plain")
      .putExtra(Intent.EXTRA_TEXT,post.url()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,channel.id.hashCode(),open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  manager.notify("follow_"+channel.id,1,new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play)
      .setContentTitle(channel.name+UiText.t(R.string.ui_new_videos)+(count>1?" "+count+UiText.t(R.string.ui_items_712bf):"")).setContentText(post.title)
      .setStyle(new Notification.BigTextStyle().bigText(post.title)).setContentIntent(pi)
      .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build());
 }
 @Override public boolean onStopJob(JobParameters p){if(running!=null)running.cancel(true);return FollowStore.alerts(this);}
 @Override public void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
