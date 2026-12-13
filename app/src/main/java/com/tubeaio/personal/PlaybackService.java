package com.tubeaio.personal;
import android.app.*;
import android.content.*;

import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.media.MediaMetadata;
import android.os.*;
import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.dash.manifest.DashManifestParser;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.*;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import org.schabi.newpipe.extractor.stream.StreamInfo;

@androidx.media3.common.util.UnstableApi
public class PlaybackService extends Service {
 static ExoPlayer player;
 static String title="",artist="",artwork="";
 static int height=0; static boolean live=false; static boolean musicMode=false;
 static final String CHANNEL="playback";
 static final String RETURN_TO_PLAYER="com.tubeaio.personal.RETURN_TO_PLAYER";
 private static PlaybackService running;
 private static boolean appResumed;
 static void setAppResumed(boolean resumed){
  appResumed=resumed;
  if(running!=null&&!running.mayPlay())running.pauseOrPlay(false);
 }
 private boolean mayPlay(){return appResumed||bookmark==null||!bookmark.shorts();}
 private PlaybackBookmark bookmark,lastSaved;
 private StreamInfo streamInfo;
 private long checkpointAt;
 private boolean requestedPlay;
 private MediaSession session; private long openingAt; private static int sourceAudioKbps; private Intent activePlay; private boolean dashActive,segmentedActive,adaptiveActive;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable ticker=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
 static void play(Context c,PlaybackBookmark point,StreamInfo info,String title,String video,String audio,int height,long position,boolean music,int nominalAudioKbps,String dash,String audioDash,boolean autoQuality,boolean adaptive,boolean playWhenReady,boolean loopShort){
  Intent i=new Intent(c,PlaybackService.class).setAction("play").putExtra("title",title).putExtra("video",video).putExtra("audio",audio).putExtra("height",height).putExtra("position",position).putExtra("music",music).putExtra("audioKbps",nominalAudioKbps).putExtra("dash",dash).putExtra("audioDash",audioDash).putExtra("autoQuality",autoQuality).putExtra("adaptive",adaptive).putExtra("playWhenReady",playWhenReady).putExtra("loopShort",loopShort);
  deliver(c,i,point,info);
 }
 static void playLive(Context c,PlaybackBookmark point,StreamInfo info,String title,String manifest,boolean resume){
  Intent i=new Intent(c,PlaybackService.class).setAction("play").putExtra("title",title).putExtra("hls",manifest).putExtra("playWhenReady",resume);
  deliver(c,i,point,info);
 }
 private static PlaybackBookmark incomingPoint;
 private static StreamInfo incomingInfo;
 private static Intent incomingIntent;
 private static int command;
 private static void deliver(Context c,Intent i,PlaybackBookmark point,StreamInfo info){
  if(running!=null){running.waiting(i,point,info);return;}
  incomingPoint=point;incomingInfo=info;incomingIntent=i;
  i.putExtra("command",++command);
  try{c.startForegroundService(i);}
  catch(RuntimeException e){incomingPoint=null;incomingInfo=null;incomingIntent=null;throw e;}
 }
 static boolean available(){return running!=null;}
 static PlaybackBookmark active(){
  return running!=null&&running.bookmark!=null&&player!=null&&player.getMediaItemCount()>0
     ?running.bookmark.at(player.getCurrentPosition()):null;
 }
 static StreamInfo activeInfo(PlaybackBookmark wanted){
  return running!=null&&wanted.matches(active())?running.streamInfo:null;
 }
 static boolean wantsPlay(){return running!=null&&running.requestedPlay;}
 static void changeFullscreen(boolean full){
  var b=active();
  if(b==null||b.full()==full)return;
  running.bookmark=new PlaybackBookmark(b.url(),b.title(),b.position(),b.shorts(),b.music(),b.audioOnly(),full,b.audioTrack());
  running.checkpoint(true);
 }
 static void checkpoint(){if(running!=null)running.checkpoint(true);}
 private void checkpoint(boolean force){
  var b=active();
  if(b==null||b.equals(lastSaved))return;
  long now=SystemClock.elapsedRealtime();
  if(force||now-checkpointAt>=5000){PlaybackBookmark.save(this,b);checkpointAt=now;lastSaved=b;}
 }
 static void clearPlayback(Context c){
  ++command;incomingPoint=null;incomingInfo=null;incomingIntent=null;
  if(running!=null){running.bookmark=null;running.streamInfo=null;running.activePlay=null;running.requestedPlay=false;}
  if(player!=null){player.stop();player.clearMediaItems();}
  PlaybackBookmark.clear(c);
 }
 private void waiting(Intent i,PlaybackBookmark point,StreamInfo info){
  title=i.getStringExtra("title");height=i.getIntExtra("height",0);
  live=i.getStringExtra("hls")!=null;musicMode=!live&&i.getBooleanExtra("music",false);
  sourceAudioKbps=i.getIntExtra("audioKbps",0);
  startForeground(17,notification());activePlay=i;bookmark=point;streamInfo=info;
  checkpointAt=SystemClock.elapsedRealtime();
  lastSaved=point;if(point!=null)PlaybackBookmark.save(this,point);
  startMedia(i,false,i.getLongExtra("position",0),i.getBooleanExtra("playWhenReady",true));
 }
 private void pauseOrPlay(boolean play){
  if(player==null)return;
  play=play&&mayPlay();
  requestedPlay=play;
  if(play)player.play();else player.pause();
  checkpoint(true);
 }
 @Override public void onCreate(){
  super.onCreate();running=this;
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"미디어 재생",NotificationManager.IMPORTANCE_LOW));
  // Start conservatively until the first actual transfer sample; otherwise a
  // slow connection can run out of buffer before it can measure a high rung.
  var meter=new androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(this)
      .setInitialBitrateEstimate(700_000L).build();
  player=new ExoPlayer.Builder(this).setBandwidthMeter(meter).setLoadControl(new androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(25000,60000,900,3200).build()).build();
  player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
  player.setHandleAudioBecomingNoisy(true);player.setWakeMode(C.WAKE_MODE_LOCAL);
  session=new MediaSession(this,"TubeAIO");
  session.setCallback(new MediaSession.Callback(){
   @Override public void onPlay(){pauseOrPlay(true);}
   @Override public void onPause(){pauseOrPlay(false);}
   @Override public void onSeekTo(long pos){player.seekTo(pos);}
   @Override public void onStop(){stopSelf();}
  });session.setActive(true);
  player.addListener(new Player.Listener(){@Override public void onEvents(Player p,Player.Events e){
   if(p.getPlayWhenReady()&&!mayPlay())p.pause();
   if(e.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)&&p.getPlayerError()==null)requestedPlay=p.getPlayWhenReady();
   checkpoint(e.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)||e.contains(Player.EVENT_POSITION_DISCONTINUITY));update();
  }});
  player.addListener(new Player.Listener(){@Override public void onIsPlayingChanged(boolean playing){
   if(playing&&openingAt>0){android.util.Log.d("TubeTiming","playing after "+(SystemClock.elapsedRealtime()-openingAt)+"ms");openingAt=0;}
  }});
  player.addAnalyticsListener(new androidx.media3.exoplayer.analytics.AnalyticsListener(){
   @Override public void onLoadError(EventTime time,LoadEventInfo event,MediaLoadData data,java.io.IOException error,boolean canceled){
    android.util.Log.w("TubeBuffer","load track="+data.trackType+" "+error.getClass().getSimpleName()
        +" at="+player.getCurrentPosition()+" ms, reservoir="+player.getTotalBufferedDuration()+" ms");
   }
  });
  player.addListener(new Player.Listener(){
   @Override public void onPlaybackStateChanged(int state){
    if(state==Player.STATE_BUFFERING&&player.getPlayWhenReady()&&player.getCurrentPosition()>0)
     android.util.Log.d("TubeBuffer","rebuffer at="+player.getCurrentPosition()+" ms, reservoir="+player.getTotalBufferedDuration()+" ms");
   }
   @Override public void onVideoSizeChanged(VideoSize size){
    if(!dashActive||size.width<=0||size.height<=0)return;
    height=Math.min(size.width,size.height);
    if(adaptiveActive)android.util.Log.d("TubeQuality","adaptive rendition "+height+"p");
   }
   @Override public void onPlayerError(PlaybackException error){
    if(!segmentedActive||activePlay==null||PlaybackRecovery.transport(error))return;
    Intent failed=activePlay;long at=player.getCurrentPosition();
    segmentedActive=false;dashActive=false;adaptiveActive=false;
    handler.post(()->{if(player!=null&&activePlay==failed)startMedia(failed,true,at,requestedPlay);});
   }
  });
  handler.post(ticker);
 }
 private PendingIntent action(String action,int id){return PendingIntent.getService(this,id,new Intent(this,PlaybackService.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 private Notification notification(){
  boolean playing=player!=null&&player.getPlayWhenReady();
  return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title.isEmpty()?"Tube AIO":title)
   .setContentText(height==0?"음악 재생":height+"p 고정").setContentIntent(PendingIntent.getActivity(this,4,new Intent(this,MainActivity.class).setAction(RETURN_TO_PLAYER).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT))
   .setVisibility(Notification.VISIBILITY_PUBLIC).addAction(new Notification.Action.Builder(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?"일시정지":"재생",action("toggle",1)).build())
   .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"종료",action("stop",2)).build())
   .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1)).build();
 }
 private void update(){
  if(player==null||session==null)return;
  session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title).putLong(MediaMetadata.METADATA_KEY_DURATION,Math.max(0,player.getDuration())).build());
  session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP)
   .setState(player.isPlaying()?PlaybackState.STATE_PLAYING:player.getPlayWhenReady()&&player.getPlaybackState()==Player.STATE_BUFFERING?PlaybackState.STATE_BUFFERING:PlaybackState.STATE_PAUSED,player.getCurrentPosition(),player.isPlaying()?1:0).build());
  if(!title.isEmpty())getSystemService(NotificationManager.class).notify(17,notification());
 }
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null)return START_NOT_STICKY;
  String a=i.getAction();
  if("stop".equals(a)){stopSelf();return START_NOT_STICKY;}
  if("toggle".equals(a)){pauseOrPlay(!requestedPlay);return START_NOT_STICKY;}
  if("play".equals(a)){
   if(i.getIntExtra("command",-1)==command&&incomingIntent!=null){
    var point=incomingPoint;var info=incomingInfo;
    incomingPoint=null;incomingInfo=null;incomingIntent=null;waiting(i,point,info);
   }else if(activePlay==null){startForeground(17,notification());stopSelf(id);}
  }
  return START_NOT_STICKY;
 }
 private void startMedia(Intent i,boolean fallback,long at,boolean resume){
  String video=i.getStringExtra("video"),audio=i.getStringExtra("audio");
  var http=PlayerBytes.http();
  var upstream=live?http:PlayerBytes.source(this);
  var factory=new ProgressiveMediaSource.Factory(upstream).setLoadErrorHandlingPolicy(new PlaybackRecovery.LoadPolicy());
  MediaSource source=null;
  String dash=fallback?null:i.getStringExtra("dash");
  dashActive=false;segmentedActive=false;adaptiveActive=false;
  height=i.getIntExtra("height",0);
  if(dash!=null&&video!=null){
   try{
    Uri uri=Uri.parse(video);
    var mpd=new DashManifestParser().parse(uri,new ByteArrayInputStream(dash.getBytes(StandardCharsets.UTF_8)));
    source=new DashMediaSource.Factory(upstream).setLoadErrorHandlingPolicy(new PlaybackRecovery.LoadPolicy()).createMediaSource(mpd);
    dashActive=true;segmentedActive=true;adaptiveActive=i.getBooleanExtra("adaptive",false);
    android.util.Log.d("TubeQuality",adaptiveActive?"DASH adaptive video":"DASH highest single video");
   }catch(Exception ignored){}
  }
  if(live){
   MediaItem item=new MediaItem.Builder().setUri(i.getStringExtra("hls")).setMimeType(MimeTypes.APPLICATION_M3U8).build();
   source=new HlsMediaSource.Factory(http).setLoadErrorHandlingPolicy(new PlaybackRecovery.LoadPolicy()).createMediaSource(item);
  }else{
   if(!dashActive&&video!=null){
    source=factory.createMediaSource(MediaItem.fromUri(video));
    if(audio!=null)source=new FilteringMediaSource(source,C.TRACK_TYPE_VIDEO);
   }
   if(audio!=null){
    MediaSource track=null;
    String audioDash=fallback?null:i.getStringExtra("audioDash");
    if(audioDash!=null){
     try{
      var ampd=new DashManifestParser().parse(Uri.parse(audio),new ByteArrayInputStream(audioDash.getBytes(StandardCharsets.UTF_8)));
      track=new DashMediaSource.Factory(upstream).setLoadErrorHandlingPolicy(new PlaybackRecovery.LoadPolicy()).createMediaSource(ampd);
      segmentedActive=true;
      android.util.Log.d("TubeQuality","DASH segmented audio");
     }catch(Exception ignored){}
    }
    if(track==null)track=factory.createMediaSource(MediaItem.fromUri(audio));
    source=source==null?track:new MergingMediaSource(source,track);
   }
  }
  if(source==null)return;
  if(i.getBooleanExtra("autoQuality",false)&&!dashActive&&video!=null)
   android.util.Log.d("TubeQuality","single rendition fallback "+height+"p");
  openingAt=SystemClock.elapsedRealtime();if(!fallback)player.setRepeatMode(i.getBooleanExtra("loopShort",false)?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);player.setMediaSource(source);
  if(!live)player.seekTo(Math.max(0,at));
  player.prepare();player.setPlayWhenReady(resume&&mayPlay());requestedPlay=resume&&mayPlay();
 }
 // Use the selected Media3 track; only fall back to the source's nominal
 // bitrate when a separate audio stream was explicitly selected.
 static String musicFormat(){
  if(!musicMode||player==null||player.getPlayerError()!=null)return "";
  for(Tracks.Group group:player.getCurrentTracks().getGroups()){
   if(group.getType()!=C.TRACK_TYPE_AUDIO)continue;
   for(int n=0;n<group.length;n++){
    if(!group.isTrackSelected(n))continue;
    Format f=group.getTrackFormat(n);
    String codec="";
    if(MimeTypes.AUDIO_OPUS.equals(f.sampleMimeType))codec="Opus";
    else if(MimeTypes.AUDIO_AAC.equals(f.sampleMimeType))codec="AAC";
    else if(MimeTypes.AUDIO_VORBIS.equals(f.sampleMimeType))codec="Vorbis";
    else if(MimeTypes.AUDIO_MPEG.equals(f.sampleMimeType))codec="MP3";
    int kbps=f.averageBitrate>0?Math.round(f.averageBitrate/1000f):sourceAudioKbps;
    String rate=kbps>0?kbps+" kbps":"비트레이트 정보 없음";
    return codec.isEmpty()?rate:rate+" "+codec;
   }
  }
  return "";
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){checkpoint(true);bookmark=null;streamInfo=null;running=null;handler.removeCallbacksAndMessages(null);if(player!=null){player.release();player=null;}if(session!=null){session.release();session=null;}title="";artist="";artwork="";height=0;live=false;musicMode=false;sourceAudioKbps=0;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
