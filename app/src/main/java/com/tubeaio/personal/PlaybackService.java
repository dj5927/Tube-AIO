package com.tubeaio.personal;
import android.app.*;
import android.content.*;

import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.media.MediaMetadata;
import android.view.KeyEvent;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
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
 static float chosenSpeed(Context c){return PlaybackSpeed.normalize(c.getSharedPreferences("playback_speed",Context.MODE_PRIVATE).getFloat("speed",1f));}
 static void chooseSpeed(Context c,float value){
  float s=PlaybackSpeed.normalize(value);c.getSharedPreferences("playback_speed",Context.MODE_PRIVATE).edit().putFloat("speed",s).apply();
  if(player!=null&&!live)player.setPlaybackSpeed(s);
 }
 static String title="",artist="",artwork="";
 static int height=0; static boolean live=false; static boolean musicMode=false;
 private static boolean hdrTrack;
 static String qualityLabel(){
  if(live)return UiText.t(R.string.ui_live_f59c8);
  if(height<=0)return "";
  return (height==2160?"4K":height==4320?"8K":height+"p")+(hdrTrack?" HDR":"");
 }
 static final String CHANNEL="playback";
 static final String RETURN_TO_PLAYER="com.tubeaio.personal.RETURN_TO_PLAYER";
 private static PlaybackService running;
 private static boolean appResumed;
 private boolean resumeShortAfterHome;
 private static WeakReference<MainActivity> controls=new WeakReference<>(null);
 private static Navigation offered;
 record Navigation(String url,List<String> items,int index,int quality,String albumId,int repeat,boolean shuffled,boolean audioPreferred,boolean musicQueue) {
  int target(int delta){return AlbumQueuePolicy.target(items.size(),index,delta,musicQueue?repeat:AlbumQueuePolicy.OFF);}
  boolean has(int delta){return target(delta)>=0;}
 }
 private final java.util.concurrent.ExecutorService navigationIO=Executors.newSingleThreadExecutor();
 private Future<?> navigationJob;
 private long navigationTicket;
 private boolean refusalAdvancePending;
 private String refusedAlbumId;
 private final Set<String> refusedAlbumTracks=new HashSet<>();
 static void registerControls(MainActivity a){controls=new WeakReference<>(a);}
 static void unregisterControls(MainActivity a){if(controls.get()==a)controls.clear();}
 static void offerNavigation(String url,List<String> items,int index,int quality,String albumId){
  offerNavigation(url,items,index,quality,albumId,AlbumQueuePolicy.OFF,false,true,albumId!=null);
 }
 static void offerNavigation(String url,List<String> items,int index,int quality,String albumId,int repeat,boolean shuffled,boolean audioPreferred,boolean musicQueue){
  if(url==null||index<0||index>=items.size()||!url.equals(items.get(index)))return;
  Navigation n=new Navigation(url,List.copyOf(items),index,quality,albumId,repeat,shuffled,audioPreferred,musicQueue);
  boolean changed=!n.equals(offered);offered=n;
  if(running!=null){
   running.scopeAlbumRefusals(musicQueue?albumId==null?"#music":albumId:null);
   if(musicQueue&&navigationFor(running.bookmark)!=null)applyMusicRepeat(player,n,running.requestedPlay,running.accessBlocked||live);
   if(changed)running.update();
  }
 }
 /** Apply the queue's repeat rule even when the metadata has not changed.
     A finished-but-otherwise-healthy track can resume at zero; a refused one cannot. */
 static boolean applyMusicRepeat(Player p,Navigation nav,boolean requested,boolean blocked){
  if(p==null||nav==null||!nav.musicQueue()||blocked||p.getPlayerError()!=null)return false;
  boolean loop=AlbumQueuePolicy.loopCurrent(nav.items().size(),nav.repeat());
  int mode=loop?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF;
  if(p.getRepeatMode()!=mode)p.setRepeatMode(mode);
  if(loop&&requested&&p.getMediaItemCount()>0&&p.getPlaybackState()==Player.STATE_ENDED){
   p.seekTo(0);p.play();
  }
  return loop;
 }
 static Navigation navigationFor(PlaybackBookmark point){
  return point!=null&&offered!=null&&point.url().equals(offered.url())?offered:null;
 }
 private void cancelNavigation(){
  refusalAdvancePending=false;
  ++navigationTicket;
  if(navigationJob!=null)navigationJob.cancel(true);
  navigationJob=null;
 }
 private boolean canSkip(int delta){
  Navigation n=navigationFor(bookmark);
  return navigationJob==null&&activePlay!=null&&mayPlay()&&n!=null&&n.has(delta)
      &&(!bookmark.shorts()||controls.get()!=null);
 }
 static void resetAlbumRefusals(){if(running!=null){running.refusedAlbumTracks.clear();running.refusedAlbumId=null;}}
 private void scopeAlbumRefusals(String id){
  if(!Objects.equals(refusedAlbumId,id)){refusedAlbumId=id;refusedAlbumTracks.clear();}
 }
 private void skip(int delta){skip(delta,true);}
 private void skip(int delta,boolean manual){skip(delta,manual,false);}
 private void skip(int delta,boolean manual,boolean afterRefusal){
  if(!canSkip(delta))return;
  Navigation n=navigationFor(bookmark);
  int index=n.target(delta);
  if(n.musicQueue()&&!manual&&delta>0)
   index=AlbumQueuePolicy.nextPlayable(n.items(),n.index(),refusedAlbumTracks,!afterRefusal&&n.repeat()==AlbumQueuePolicy.ALL);
  if(index<0||afterRefusal&&(!accessBlocked||!refusalAdvancePending||!n.musicQueue())){
   if(afterRefusal){refusalAdvancePending=false;update();}return;
  }
  if(!afterRefusal)cancelRecovery();
  if(bookmark.shorts()){
   MainActivity a=controls.get();
   if(a!=null)a.skipShortFromMedia(delta);
   return;
  }
  PlaybackBookmark from=bookmark;
  final int nextIndex=index;
  String url=n.items().get(nextIndex);
  long ticket=++navigationTicket;
  MainActivity activity=controls.get();
  StreamInfo prefetched=activity==null?null:activity.readyForMediaSkip(url);
  if(manual&&activity!=null&&!from.music())activity.showMediaSkip(delta);
  long started=SystemClock.elapsedRealtime();
  navigationJob=navigationIO.submit(()->{
   try{
    boolean audioMode=n.musicQueue()?n.audioPreferred():from.audioOnly();
    var warmSource=prefetched==null?null:PlaybackSelection.choose(prefetched,from.music(),audioMode,null,n.quality());
    final StreamInfo info=warmSource==null?Extractor.info(url):prefetched;
    if(manual)android.util.Log.d("TubeMediaKeys","skip source warm="+(warmSource!=null)+" resolve="+(SystemClock.elapsedRealtime()-started)+"ms");
    if(!from.music()&&info.isShortFormContent())throw new IllegalArgumentException();
    var source=warmSource!=null?warmSource:PlaybackSelection.choose(info,from.music(),audioMode,null,n.quality());
    if(source==null)throw new IllegalArgumentException();
    List<String> queue=new ArrayList<>(n.items());
    if(n.albumId()==null&&n.repeat()!=AlbumQueuePolicy.ALL&&!afterRefusal&&nextIndex==queue.size()-1)for(var related:info.getRelatedItems()){
     if(!(related instanceof StreamInfoItem row)||row.isShortFormContent()
         ||row.getStreamType()==org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM
         ||row.getStreamType()==org.schabi.newpipe.extractor.stream.StreamType.AUDIO_LIVE_STREAM
         ||row.getUrl()==null||row.getUrl().contains("/shorts/")||(from.music()&&MusicSearchRank.likelyNonMusic(row.getName())))continue;
     String next=PlaybackBookmark.publicUrl(row.getUrl(),false,from.music());
     if(next!=null&&!queue.contains(next)){queue.add(next);break;}
    }
    if(n.albumId()==null&&n.repeat()!=AlbumQueuePolicy.ALL&&!afterRefusal&&from.music()&&nextIndex==queue.size()-1){
     for(var candidate:LandingSnapshot.read(this,2)){
      if(!(candidate instanceof StreamInfoItem row)||row.isShortFormContent()||MusicSearchRank.likelyNonMusic(row.getName())
          ||row.getStreamType()==org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM
          ||row.getStreamType()==org.schabi.newpipe.extractor.stream.StreamType.AUDIO_LIVE_STREAM)continue;
      String next=PlaybackBookmark.publicUrl(row.getUrl(),false,true);
      if(next!=null&&!queue.contains(next)){queue.add(next);if(queue.size()-nextIndex>3)break;}
     }
    }
    handler.post(()->{
     if(ticket!=navigationTicket||!from.matches(bookmark))return;
     navigationJob=null;
     boolean resume=afterRefusal?refusalAdvancePending:requestedPlay;
     refusalAdvancePending=false;
     if(afterRefusal&&!resume){update();return;}
     artist=info.getUploaderName()==null?"":info.getUploaderName();artwork="";
     var point=new PlaybackBookmark(url,info.getName(),0,false,from.music(),source.audioOnly(),bookmark.full(),null);
     offered=new Navigation(url,List.copyOf(queue),nextIndex,n.quality(),n.albumId(),n.repeat(),n.shuffled(),n.audioPreferred(),n.musicQueue());
     if(source.liveUrl()!=null)playLive(this,point,info,point.title(),source.liveUrl(),resume);
     else play(this,point,info,point.title(),source.video(),source.audio(),source.height(),0,point.music(),
       source.kbps(),source.dash(),source.audioDash(),source.adaptive(),source.ladder(),resume,false,n.quality());
     android.util.Log.d("TubeMediaKeys",point.music()?"music skip":"long-form skip");
     MainActivity a=controls.get();
     if(a!=null)a.mediaItemChanged(point);
    });
   }catch(Exception ex){handler.post(()->{
    if(ticket!=navigationTicket)return;
    navigationJob=null;
    if(afterRefusal){refusalAdvancePending=false;requestedPlay=false;diagnostic("ALBUM_NEXT_UNAVAILABLE");update();return;}
    update();
    android.util.Log.w("TubeMediaKeys","skip unavailable");
    if(!n.musicQueue()&&n.albumId()==null&&!manual&&from.music()&&delta>0&&delta<3&&requestedPlay&&from.matches(bookmark)&&player!=null
        &&player.getPlaybackState()==Player.STATE_ENDED&&n.has(delta+1))skip(delta+1,false);
   });}
  });
 }

 static void setAppResumed(boolean resumed){
  appResumed=resumed;
  if(running!=null){
   var service=running;
   if(!service.mayPlay()){
    service.resumeShortAfterHome|=service.requestedPlay;
    service.pauseOrPlay(false);
   }else if(resumed&&service.resumeShortAfterHome){
    service.resumeShortAfterHome=false;
    if(service.bookmark!=null&&service.bookmark.shorts())service.pauseOrPlay(true);
   }
   service.update();
  }
 }
 private boolean mayPlay(){return appResumed||bookmark==null||!bookmark.shorts();}
 private PlaybackBookmark bookmark,lastSaved;
 private StreamInfo streamInfo;
 private long checkpointAt;
 private boolean requestedPlay;
 private MediaSession session; private long openingAt; private static int sourceAudioKbps; private Intent activePlay; private boolean dashActive,segmentedActive,adaptiveActive;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private StableAudio stableAudio;
 private final java.util.concurrent.ExecutorService recoveryIO=Executors.newSingleThreadExecutor();
 private final PlaybackStability stallPolicy=new PlaybackStability();
 private Future<?> recoveryJob;
 private long recoveryTicket,retryAt,healthySince;
 private int recoveryAttempts;
 private final PlaybackAccessPolicy.ExpiryRenewalBudget expiryRenewal=new PlaybackAccessPolicy.ExpiryRenewalBudget();
 private long diagnosticSession,diagnosticBufferAt=-1,diagnosticRecoveryAt=-1;
 private boolean diagnosticEverPlayed;
 private void diagnostic(String event){
  if(diagnosticSession==0||!PlaybackDiagnostics.enabled(this))return;
  long now=System.currentTimeMillis();
  String state=player==null?"":" pos_ms="+player.getCurrentPosition()+" buffer_ms="+player.getTotalBufferedDuration()+" state="+player.getPlaybackState()+" speed="+player.getPlaybackParameters().speed+" ready="+player.getPlayWhenReady();
  PlaybackDiagnostics.add(this,"#"+diagnosticSession+" "+event+state+" foreground="+appResumed);
 }
 private String expiry(Intent i){
  if(i==null)return "";
  long now=System.currentTimeMillis();
  return " video_expiry_s="+PlaybackDiagnosticPolicy.remaining(i.getStringExtra("video"),now)+" audio_expiry_s="+PlaybackDiagnosticPolicy.remaining(i.getStringExtra("audio"),now)+" live_expiry_s="+PlaybackDiagnosticPolicy.remaining(i.getStringExtra("hls"),now);
 }
 private long since(long stamp){return stamp<0?-1:Math.max(0,SystemClock.elapsedRealtime()-stamp);}
 private boolean recoveryFailed,accessBlocked,accessExpiryExhausted;
 static boolean accessDenied(){return running!=null&&running.accessBlocked;}
 static boolean accessExpiryExhausted(){return running!=null&&running.accessBlocked&&running.accessExpiryExhausted;}
 static boolean advancingAfterRefusal(){return running!=null&&running.refusalAdvancePending;}
 private void blockAccess(PlaybackException error,String reason){
  accessExpiryExhausted=reason.startsWith("expiry_");
  blockAccess("reason="+reason+" http="+PlaybackRecovery.status(error)+" request_expiry_s="+PlaybackRecovery.requestExpiryRemaining(error));
 }
 private void blockAccess(String details){
  if(accessBlocked)return;
  boolean wasPlaying=requestedPlay;
  PlaybackBookmark stopped=bookmark;
  Navigation nav=navigationFor(stopped);
  diagnostic("ACCESS_BLOCKED "+details);
  MainActivity shown=controls.get();if(shown!=null&&stopped!=null)shown.discardPlaybackMetadata(stopped.url());
  ++recoveryTicket;if(recoveryJob!=null)recoveryJob.cancel(true);recoveryJob=null;
  accessBlocked=true;recoveryFailed=true;requestedPlay=false;diagnosticRecoveryAt=-1;stallPolicy.reset();releaseRecoveryWake();
  if(player!=null)player.setPlayWhenReady(false);checkpoint(true);
  if(nav!=null&&nav.musicQueue()){
   scopeAlbumRefusals(nav.albumId()==null?"#music":nav.albumId());refusedAlbumTracks.add(stopped.url());
   if(wasPlaying&&AlbumQueuePolicy.nextPlayable(nav.items(),nav.index(),refusedAlbumTracks,false)>=0){
    refusalAdvancePending=true;diagnostic("ALBUM_ADVANCE_AFTER_REFUSAL");
    handler.post(()->{
     if(refusalAdvancePending&&accessBlocked&&stopped.matches(bookmark)){
      if(canSkip(1))skip(1,false,true);
      else{refusalAdvancePending=false;update();}
     }
    });
   }
  }
  update();
 }
 private PowerManager.WakeLock recoveryWake;
 private static final int MAX_RECOVERY_ATTEMPTS=4;
 static boolean recovering(){return running!=null&&running.recoveryJob!=null;}
 static boolean recoveryExhausted(){return running!=null&&running.recoveryFailed;}
 static void retry(){if(running!=null)running.retryCurrent();}
 private void holdRecoveryWake(){
  try{
   if(recoveryWake==null){
    recoveryWake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"TubeAIO:streamRecovery");
    recoveryWake.setReferenceCounted(false);
   }
   recoveryWake.acquire(60_000L);
  }catch(RuntimeException ignored){}
 }
 private void releaseRecoveryWake(){if(recoveryWake!=null&&recoveryWake.isHeld())recoveryWake.release();}
 private void cancelRecovery(){
  ++recoveryTicket;if(recoveryJob!=null)recoveryJob.cancel(true);
  recoveryJob=null;recoveryAttempts=0;expiryRenewal.resetForNewSession();retryAt=0;healthySince=0;recoveryFailed=false;accessBlocked=false;accessExpiryExhausted=false;stallPolicy.reset();releaseRecoveryWake();
 }
 private void retryCurrent(){
  if(activePlay==null||bookmark==null||player==null||!mayPlay()||accessBlocked)return;
  if(PlaybackRecovery.accessDenied(player.getPlayerError())){blockAccess(player.getPlayerError(),"refused");return;}
  requestedPlay=true;
  if(recoveryJob!=null)return;
  recoveryAttempts=0;retryAt=0;recoveryFailed=false;
  recover(true);
 }
 private void recoveryTick(){
  if(accessBlocked||player==null||bookmark==null||activePlay==null||!requestedPlay||!mayPlay()||navigationJob!=null){
   stallPolicy.reset();healthySince=0;
   if(recoveryJob==null)releaseRecoveryWake();
   return;
  }
  if(recoveryJob!=null)return;
  long now=SystemClock.elapsedRealtime();
  if(player.isPlaying()){
   if(healthySince==0)healthySince=now;
   if(now-healthySince>=20_000){recoveryAttempts=0;expiryRenewal.resetAfterHealthyPlayback();recoveryFailed=false;retryAt=0;}
  }else healthySince=0;
  var error=player.getPlayerError();
  if(PlaybackRecovery.accessDenied(error)){blockAccess(error,"refused");return;}
  if(expiryRenewal.usedFor(PlaybackRecovery.status(error))){blockAccess(error,"expiry_renewal_used");return;}
  boolean buffering=player.getPlaybackState()==Player.STATE_BUFFERING;
  if(error==null&&!buffering){stallPolicy.reset();releaseRecoveryWake();return;}
  if(error!=null&&!PlaybackRecovery.transport(error)){stallPolicy.reset();releaseRecoveryWake();return;}
  if(recoveryAttempts>=MAX_RECOVERY_ATTEMPTS){recoveryFailed=true;releaseRecoveryWake();return;}
  if(error!=null)holdRecoveryWake();
  if(now<retryAt)return;
  if(error!=null||stallPolicy.stalled(now,player.getCurrentPosition(),player.getBufferedPosition()))recover(false);
 }
 private void recover(boolean manual){
  if(recoveryJob!=null||activePlay==null||bookmark==null||player==null||accessBlocked)return;
  var error=player.getPlayerError();
  if(PlaybackRecovery.accessDenied(error)){blockAccess(error,"refused");return;}
  if(expiryRenewal.usedFor(PlaybackRecovery.status(error))){blockAccess(error,"expiry_renewal_used");return;}
  final int code=PlaybackRecovery.status(error);
  if(!expiryRenewal.begin(code,PlaybackRecovery.requestExpiry(error),System.currentTimeMillis())){
   blockAccess(error,"expiry_renewal_ineligible");return;
  }
  final Intent previous=activePlay;
  final PlaybackBookmark from=bookmark;
  final long ticket=++recoveryTicket,position=player.getCurrentPosition(),buffered=player.getBufferedPosition();
  final int quality=previous.getIntExtra("quality",from.shorts()?VideoModes.SHORT_DEFAULT:VideoModes.HIGHEST);
  recoveryAttempts++;healthySince=0;stallPolicy.reset();holdRecoveryWake();PlayerBytes.cancel();
  diagnosticRecoveryAt=SystemClock.elapsedRealtime();diagnostic("REFRESH_REQUEST reason="+(manual?"manual":code==0?"stall_or_transport":"http_error")+" http="+code+" attempt="+recoveryAttempts+expiry(previous));
  android.util.Log.d("TubeRecovery","service refresh attempt="+recoveryAttempts+" foreground="+appResumed+" http="+code+" position="+position);
  recoveryJob=recoveryIO.submit(()->{
   try{
    StreamInfo fresh=Extractor.info(from.url());
    var source=PlaybackSelection.choose(fresh,from.music(),from.audioOnly(),from.audioTrack(),quality,from.shorts());
    if(source==null)throw new java.io.IOException("No compatible refreshed stream");
    handler.post(()->{
     if(ticket!=recoveryTicket||activePlay!=previous||!from.matches(bookmark)||player==null)return;
     recoveryJob=null;
     if(!requestedPlay||!mayPlay()){diagnostic("REFRESH_DISCARDED reason=paused elapsed_ms="+since(diagnosticRecoveryAt));diagnosticRecoveryAt=-1;releaseRecoveryWake();return;}
     if(!manual&&player.getPlayerError()==null&&(player.getPlaybackState()!=Player.STATE_BUFFERING||
       player.getBufferedPosition()>buffered+500||Math.abs(player.getCurrentPosition()-position)>1000)){
      recoveryAttempts=Math.max(0,recoveryAttempts-1);diagnostic("REFRESH_DISCARDED reason=playback_recovered elapsed_ms="+since(diagnosticRecoveryAt));diagnosticRecoveryAt=-1;releaseRecoveryWake();return;
     }
     long at=Math.max(0,player.getCurrentPosition());
     if(!live&&fresh.getDuration()>0)at=Math.min(at,Math.max(0,fresh.getDuration()*1000-1));
     Intent next=new Intent(previous);
     next.removeExtra("hls");
     next.putExtra("hls",source.liveUrl()).putExtra("video",source.video()).putExtra("audio",source.audio())
      .putExtra("height",source.height()).putExtra("position",at).putExtra("audioKbps",source.kbps())
      .putExtra("dash",source.dash()).putExtra("audioDash",source.audioDash())
      .putExtra("autoQuality",source.adaptive()).putExtra("adaptive",source.ladder());
     activePlay=next;streamInfo=fresh;bookmark=bookmark.at(at);live=source.liveUrl()!=null;
     sourceAudioKbps=source.kbps();recoveryFailed=false;retryAt=SystemClock.elapsedRealtime()+2000;
     diagnostic("REFRESH_APPLIED elapsed_ms="+since(diagnosticRecoveryAt)+expiry(next));
     startMedia(next,false,at,requestedPlay);checkpoint(true);
     android.util.Log.d("TubeRecovery","service refreshed foreground="+appResumed+" position="+at+" resume="+requestedPlay);
     releaseRecoveryWake();
    });
   }catch(Exception failure){
    handler.post(()->{
     if(ticket!=recoveryTicket||activePlay!=previous)return;
     recoveryJob=null;
     var metadata=MetadataFailure.find(failure);
     if(metadata!=null){
      diagnostic("REFRESH_METADATA_FAILED "+MetadataFailure.diagnostics(metadata));
      if(metadata.refused()){blockAccess("reason=metadata http="+MetadataFailure.status(metadata));return;}
     }
     recoveryFailed=recoveryAttempts>=MAX_RECOVERY_ATTEMPTS;
     retryAt=SystemClock.elapsedRealtime()+Math.max(code==429?8000:1000,1000L<<Math.min(4,recoveryAttempts));
     if(recoveryFailed||!requestedPlay)releaseRecoveryWake();
     diagnostic("REFRESH_FAILED elapsed_ms="+since(diagnosticRecoveryAt)+" attempt="+recoveryAttempts+" exhausted="+recoveryFailed);diagnosticRecoveryAt=-1;
     android.util.Log.w("TubeRecovery","service refresh failed attempt="+recoveryAttempts);
    });
   }
  });
 }
 static void setStableAudio(Context c,boolean on){
  StableAudio.save(c,on);
  if(running!=null)running.applyStableAudio();
 }
 static void setMusicTone(Context c,int mode){
  StableAudio.saveTone(c,mode);
  if(running!=null)running.applyStableAudio();
 }
 private void applyStableAudio(){
  if(stableAudio==null)return;
  boolean music=musicMode||(streamInfo!=null&&"music".equalsIgnoreCase(streamInfo.getCategory()));
  boolean on=StableAudio.enabled(this)&&!music;
  stableAudio.setEnabled(on);
  stableAudio.setTone(music?StableAudio.tone(this):0);
  android.util.Log.d("TubeSound","stable volume "+on+" music bypass="+music);
 }
 private String musicProfileId;
 private long musicListened,musicTick;
 private boolean musicNoted;
 private final Runnable ticker=new Runnable(){public void run(){observeMusic();recoveryTick();update();handler.postDelayed(this,1000);}};
 private void observeMusic(){
  long now=SystemClock.elapsedRealtime(),elapsed=Math.min(1500,Math.max(0,now-musicTick));musicTick=now;
  if(streamInfo==null||player==null||!musicMode||live||bookmark==null)return;
  String id=streamInfo.getId();
  if(!java.util.Objects.equals(musicProfileId,id)){musicProfileId=id;musicListened=0;musicNoted=false;elapsed=0;}
  if(musicNoted||!player.isPlaying())return;
  musicListened+=elapsed;if(musicListened<10000)return;musicNoted=true;
  if(MusicSearchRank.likelyNonMusic(streamInfo.getName())&&!"music".equalsIgnoreCase(streamInfo.getCategory()))return;
  var prefs=getSharedPreferences("MainActivity",MODE_PRIVATE);
  String artist=java.util.Objects.toString(streamInfo.getUploaderName(),"").replaceFirst("(?i)\\s*-\\s*(topic|주제)$","").trim();
  InterestProfile.note(prefs,InterestProfile.MUSIC_ARTIST,java.util.Collections.singletonList(artist));
  InterestProfile.note(prefs,InterestProfile.MUSIC_TRACK,java.util.Collections.singletonList(streamInfo.getName()));
  List<String> genres=new ArrayList<>();
  if(streamInfo.getTags()!=null)for(String tag:streamInfo.getTags()){
   String lower=tag.toLowerCase(java.util.Locale.ROOT);
   if(lower.matches(".*(k[- ]?pop|j[- ]?pop|hip[- ]?hop|r&b|jazz|classical|rock|metal|ballad|dance|edm|lofi|lo-fi|indie|soundtrack|ost|발라드|힙합|재즈|클래식|인디|트로트|댄스|락|팝송).*")&&genres.size()<4)genres.add(tag);
  }
  InterestProfile.note(prefs,InterestProfile.MUSIC_GENRE,genres);
  android.util.Log.d("TubeFeed","music listening profile recorded");
 }
 static void play(Context c,PlaybackBookmark point,StreamInfo info,String title,String video,String audio,int height,long position,boolean music,int nominalAudioKbps,String dash,String audioDash,boolean autoQuality,boolean adaptive,boolean playWhenReady,boolean loopShort,int quality){
  Intent i=new Intent(c,PlaybackService.class).setAction("play").putExtra("title",title).putExtra("video",video).putExtra("audio",audio).putExtra("height",height).putExtra("position",position).putExtra("music",music).putExtra("audioKbps",nominalAudioKbps).putExtra("dash",dash).putExtra("audioDash",audioDash).putExtra("autoQuality",autoQuality).putExtra("adaptive",adaptive).putExtra("playWhenReady",playWhenReady).putExtra("loopShort",loopShort);
  i.putExtra("quality",quality);deliver(c,i,point,info);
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
  hdrTrack=false;height=0;
  ++command;incomingPoint=null;incomingInfo=null;incomingIntent=null;offered=null;
  if(running!=null){running.diagnostic("SESSION_END reason=clear");running.diagnosticSession=0;running.cancelNavigation();running.cancelRecovery();running.bookmark=null;running.streamInfo=null;running.activePlay=null;running.requestedPlay=false;running.resumeShortAfterHome=false;}
  if(player!=null){player.stop();player.clearMediaItems();}
  PlaybackBookmark.clear(c);
 }
 private void waiting(Intent i,PlaybackBookmark point,StreamInfo info){
  diagnostic("SESSION_END reason=replace");diagnosticSession=0;
  cancelNavigation();cancelRecovery();
  title=i.getStringExtra("title");height=i.getIntExtra("height",0);
  live=i.getStringExtra("hls")!=null;musicMode=!live&&i.getBooleanExtra("music",false);
  sourceAudioKbps=i.getIntExtra("audioKbps",0);
  startForeground(17,notification());activePlay=i;bookmark=point;streamInfo=info;
  diagnosticSession=System.currentTimeMillis();diagnosticEverPlayed=false;diagnosticBufferAt=-1;diagnosticRecoveryAt=-1;
  diagnostic("SESSION_START mode="+(live?"live":point!=null&&point.shorts()?"shorts":musicMode?"music":"video"));
  applyStableAudio();
  checkpointAt=SystemClock.elapsedRealtime();
  lastSaved=point;if(point!=null)PlaybackBookmark.save(this,point);
  startMedia(i,false,i.getLongExtra("position",0),i.getBooleanExtra("playWhenReady",true));
 }
 private void pauseOrPlay(boolean play){
  if(player==null)return;
  play=play&&mayPlay();
  if(play&&accessBlocked){requestedPlay=false;update();return;}
  if(!play&&refusalAdvancePending){cancelNavigation();requestedPlay=false;update();return;}
  requestedPlay=play;
  if(play&&(player.getPlayerError()!=null||recoveryFailed)){retryCurrent();return;}
  if(play)player.play();else player.pause();
  checkpoint(true);
 }
 @Override public void onCreate(){
  super.onCreate();running=this;
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,UiText.t(R.string.ui_media_playback),NotificationManager.IMPORTANCE_LOW));
  // Start conservatively until the first actual transfer sample; otherwise a
  // slow connection can run out of buffer before it can measure a high rung.
  var meter=new androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(this)
      .setInitialBitrateEstimate(1_500_000L).build();
  var adaptive=new androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection.Factory(15000,30000,45000,0.65f);
  var selector=new androidx.media3.exoplayer.trackselection.DefaultTrackSelector(this,adaptive);
  stableAudio=new StableAudio();applyStableAudio();
  var renderers=new androidx.media3.exoplayer.DefaultRenderersFactory(this){
   @Override protected androidx.media3.exoplayer.audio.AudioSink buildAudioSink(Context context,boolean floatOutput,boolean playbackParams){
    return new androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
     .setEnableFloatOutput(false).setEnableAudioOutputPlaybackParameters(playbackParams)
     .setAudioProcessors(new androidx.media3.common.audio.AudioProcessor[]{stableAudio}).build();
   }
  };
  player=new ExoPlayer.Builder(this,renderers).setBandwidthMeter(meter).setTrackSelector(selector)
      .setLoadControl(new androidx.media3.exoplayer.DefaultLoadControl.Builder()
       .setBufferDurationsMs(PlaybackStability.MIN_BUFFER,PlaybackStability.MAX_BUFFER,PlaybackStability.START_BUFFER,PlaybackStability.RESUME_BUFFER)
       .setPrioritizeTimeOverSizeThresholds(true).setBackBuffer(5000,true).build()).build();
  player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
  player.setHandleAudioBecomingNoisy(true);player.setWakeMode(C.WAKE_MODE_LOCAL);
  session=new MediaSession(this,"TubeAIO");
  session.setCallback(new MediaSession.Callback(){
   @Override public void onPlay(){pauseOrPlay(true);}
   @Override public void onPause(){pauseOrPlay(false);}
   @Override public void onSeekTo(long pos){player.seekTo(pos);}
   @Override public void onStop(){stopFromControls();}
   @Override public void onSkipToPrevious(){skip(-1);}
   @Override public void onSkipToNext(){skip(1);}
   @Override public boolean onMediaButtonEvent(Intent event){
    KeyEvent key=event.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
    if(key==null)return super.onMediaButtonEvent(event);
    int code=key.getKeyCode();
    if(code!=KeyEvent.KEYCODE_MEDIA_NEXT&&code!=KeyEvent.KEYCODE_MEDIA_PREVIOUS)
     return super.onMediaButtonEvent(event);
    if(key.getAction()==KeyEvent.ACTION_DOWN&&key.getRepeatCount()==0)
     skip(code==KeyEvent.KEYCODE_MEDIA_NEXT?1:-1);
    return true;
   }
  });session.setActive(true);
  player.addListener(new Player.Listener(){@Override public void onEvents(Player p,Player.Events e){
   if(p.getPlayWhenReady()&&!mayPlay())p.pause();
   if(e.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)&&p.getPlayerError()==null)requestedPlay=p.getPlayWhenReady();
   checkpoint(e.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)||e.contains(Player.EVENT_POSITION_DISCONTINUITY));update();
  }});
  player.addListener(new Player.Listener(){@Override public void onIsPlayingChanged(boolean playing){
   if(playing){diagnostic("PLAYING kind="+(diagnosticEverPlayed?"resumed":"initial")+" buffer_elapsed_ms="+since(diagnosticBufferAt)+" refresh_elapsed_ms="+since(diagnosticRecoveryAt));diagnosticEverPlayed=true;diagnosticBufferAt=-1;diagnosticRecoveryAt=-1;}
   else diagnostic("PLAYING_STOPPED");
   if(playing&&openingAt>0){android.util.Log.d("TubeTiming","playing after "+(SystemClock.elapsedRealtime()-openingAt)+"ms");openingAt=0;}
  }});
  player.addListener(new Player.Listener(){
   @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
    diagnostic("PLAY_INTENT ready="+ready+" reason="+reason);if(!ready&&diagnosticBufferAt>=0){diagnostic("BUFFER_INTERRUPTED elapsed_ms="+since(diagnosticBufferAt));diagnosticBufferAt=-1;}
    if(player.getPlayerError()!=null&&!ready&&reason==Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)requestedPlay=false;
   }
  });
  player.addAnalyticsListener(new androidx.media3.exoplayer.analytics.AnalyticsListener(){
   @Override public void onVideoInputFormatChanged(EventTime time,Format format,androidx.media3.exoplayer.DecoderReuseEvaluation reuse){
    hdrTrack=format.colorInfo!=null&&ColorInfo.isTransferHdr(format.colorInfo);
    if(format.width>0&&format.height>0)height=Math.min(format.width,format.height);
    diagnostic("VIDEO_FORMAT height="+height+" hdr="+hdrTrack+" bitrate_kbps="+(format.averageBitrate>0?format.averageBitrate/1000:-1));
    android.util.Log.d("TubeQuality","video format "+qualityLabel()+" codec="+format.codecs);
    update();
   }
   @Override public void onLoadError(EventTime time,LoadEventInfo event,MediaLoadData data,java.io.IOException error,boolean canceled){
    int code=PlaybackRecovery.status(error);
    diagnostic("LOAD_ERROR track="+data.trackType+" http="+code+" error_type="+error.getClass().getSimpleName()+" canceled="+canceled+" load_ms="+event.loadDurationMs+" request_expiry_s="+PlaybackRecovery.requestExpiryRemaining(error)+" byte_position="+event.dataSpec.position+" byte_length="+event.dataSpec.length+" bytes_loaded="+event.bytesLoaded+" media_start_ms="+data.mediaStartTimeMs+" media_end_ms="+data.mediaEndTimeMs+expiry(activePlay));
    if(PlaybackRecovery.accessDenied(error))diagnostic("ACCESS_REFUSAL_OBSERVED http="+code+" request_expiry_s="+PlaybackRecovery.requestExpiryRemaining(error)+" buffered_playback_unchanged=true");
    android.util.Log.w("TubeBuffer","load track="+data.trackType+" "+error.getClass().getSimpleName()
        +" http="+PlaybackRecovery.status(error)+" at="+player.getCurrentPosition()+" ms, reservoir="+player.getTotalBufferedDuration()+" ms canceled="+canceled);
   }
  });
  player.addListener(new Player.Listener(){
   @Override public void onPlaybackStateChanged(int state){
    if(state==Player.STATE_BUFFERING){if(diagnosticBufferAt<0)diagnosticBufferAt=SystemClock.elapsedRealtime();diagnostic("BUFFER_START kind="+(diagnosticEverPlayed?"rebuffer":"initial"));}
    else if(state==Player.STATE_READY)diagnostic("BUFFER_READY elapsed_ms="+since(diagnosticBufferAt));
    else if(state==Player.STATE_ENDED){diagnostic("ENDED");diagnosticBufferAt=-1;}
    else if(state==Player.STATE_IDLE)diagnostic("IDLE");
    if(state==Player.STATE_ENDED&&bookmark!=null&&!bookmark.shorts()&&!live&&requestedPlay&&!accessBlocked){
     if(!applyMusicRepeat(player,navigationFor(bookmark),true,false))skip(1,false);
    }
    if(state==Player.STATE_BUFFERING&&player.getPlayWhenReady()&&player.getCurrentPosition()>0)
     android.util.Log.d("TubeBuffer","rebuffer at="+player.getCurrentPosition()+" ms, reservoir="+player.getTotalBufferedDuration()+" ms");
   }
   @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition,Player.PositionInfo newPosition,int reason){
    if(reason==Player.DISCONTINUITY_REASON_SEEK)diagnostic("SEEK from_ms="+oldPosition.positionMs+" to_ms="+newPosition.positionMs);
   }
   @Override public void onVideoSizeChanged(VideoSize size){
    if(size.width<=0||size.height<=0)return;
    height=Math.min(size.width,size.height);
    if(adaptiveActive)android.util.Log.d("TubeQuality","adaptive rendition "+height+"p");
   }
   @Override public void onPlayerError(PlaybackException error){
    diagnostic("PLAYER_ERROR code="+error.errorCode+" http="+PlaybackRecovery.status(error)+" segmented="+segmentedActive+expiry(activePlay));
    android.util.Log.w("TubeRecovery","player error="+error.errorCode+" http="+PlaybackRecovery.status(error)+" segmented="+segmentedActive);
    if(PlaybackRecovery.accessDenied(error)){blockAccess(error,"refused");return;}
    if(expiryRenewal.usedFor(PlaybackRecovery.status(error))){blockAccess(error,"expiry_renewal_used");return;}
    if(activePlay!=null&&PlaybackRecovery.status(error)==0&&PlaybackRecovery.transport(error)&&PlayerBytes.useLegacyAfterFailure()){
     diagnostic("TRANSPORT_FALLBACK legacy_http");
     Intent failed=activePlay;long at=player.getCurrentPosition();
     handler.post(()->{if(player!=null&&activePlay==failed&&player.getPlayerError()!=null)startMedia(failed,false,at,requestedPlay);});
     return;
    }
    if(PlaybackRecovery.transport(error)){
     handler.post(()->{if(player!=null&&player.getPlayerError()==error)recoveryTick();});
     return;
    }
    if(!segmentedActive||activePlay==null)return;
    Intent failed=activePlay;long at=player.getCurrentPosition();
    diagnostic("SOURCE_FALLBACK progressive");
    segmentedActive=false;dashActive=false;adaptiveActive=false;
    handler.post(()->{if(player!=null&&activePlay==failed)startMedia(failed,true,at,requestedPlay);});
   }
  });
  handler.post(ticker);
 }
 private PendingIntent action(String action,int id){return PendingIntent.getService(this,id,new Intent(this,PlaybackService.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 private Notification notification(){
  boolean playing=player!=null&&requestedPlay&&!recoveryFailed;
  Notification.Builder notification=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title.isEmpty()?"Tube AIO":title)
   .setContentText(height==0?UiText.t(R.string.ui_music_playback):height+UiText.t(R.string.ui_p_fixed)).setContentIntent(PendingIntent.getActivity(this,4,new Intent(this,MainActivity.class).setAction(RETURN_TO_PLAYER).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT))
   .setVisibility(Notification.VISIBILITY_PUBLIC);
  boolean previous=canSkip(-1),next=canSkip(1);
  if(previous)notification.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,UiText.t(R.string.ui_previous),action("previous",5)).build());
  notification.addAction(new Notification.Action.Builder(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?UiText.t(R.string.ui_pause):UiText.t(R.string.ui_playback),action("toggle",1)).build());
  if(next)notification.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,UiText.t(R.string.ui_next),action("next",6)).build());
  notification.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,UiText.t(R.string.ui_stop),action("stop",2)).build());
  return notification.setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())
   .setShowActionsInCompactView(previous&&next?new int[]{0,1,2}:new int[]{0,1})).build();
 }
 private void update(){
  if(player==null||session==null)return;
  long remaining=player.getDuration()>0?Math.max(0,player.getDuration()-player.getCurrentPosition()):-1;
  boolean wasUrgent=PlaybackPriority.urgent();
  boolean urgent=PlaybackStability.needsPriority(player.getPlaybackState()==Player.STATE_READY,player.getPlaybackState()==Player.STATE_BUFFERING,
    player.getPlayWhenReady()&&player.getPlayerError()==null,player.getTotalBufferedDuration(),remaining,player.getPlaybackParameters().speed,wasUrgent);
  PlaybackPriority.update(urgent);
  if(wasUrgent!=urgent)diagnostic("BUFFER_PRIORITY active="+urgent+" real_buffer_ms="+PlaybackStability.realBuffer(player.getTotalBufferedDuration(),player.getPlaybackParameters().speed));
  session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title).putString(MediaMetadata.METADATA_KEY_ARTIST,artist).putLong(MediaMetadata.METADATA_KEY_DURATION,Math.max(0,player.getDuration())).build());
  session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP|(canSkip(-1)?PlaybackState.ACTION_SKIP_TO_PREVIOUS:0)|(canSkip(1)?PlaybackState.ACTION_SKIP_TO_NEXT:0))
   .setState(player.isPlaying()?PlaybackState.STATE_PLAYING:requestedPlay&&(recoveryJob!=null||!recoveryFailed&&player.getPlaybackState()==Player.STATE_BUFFERING)?PlaybackState.STATE_BUFFERING:PlaybackState.STATE_PAUSED,player.getCurrentPosition(),player.isPlaying()?player.getPlaybackParameters().speed:0f).build());
  if(!title.isEmpty())getSystemService(NotificationManager.class).notify(17,notification());
 }
 private void stopFromControls(){
  MainActivity a=controls.get();if(a!=null&&bookmark!=null)a.discardPlaybackMetadata(bookmark.url());
  clearPlayback(this);stopSelf();
 }
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null)return START_NOT_STICKY;
  String a=i.getAction();
  if("stop".equals(a)){stopFromControls();return START_NOT_STICKY;}
  if("previous".equals(a)||"next".equals(a)){skip("next".equals(a)?1:-1);return START_NOT_STICKY;}
  if("toggle".equals(a)){pauseOrPlay(!requestedPlay||recoveryFailed);return START_NOT_STICKY;}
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
  var http=PlayerBytes.http(this);
  var upstream=live?http:PlayerBytes.source(this);
  var factory=new ProgressiveMediaSource.Factory(upstream).setLoadErrorHandlingPolicy(new PlaybackRecovery.LoadPolicy());
  MediaSource source=null;
  String dash=fallback?null:i.getStringExtra("dash");
  dashActive=false;segmentedActive=false;adaptiveActive=false;
  height=i.getIntExtra("height",0);hdrTrack=false;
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
  if(source==null){diagnostic("SOURCE_UNAVAILABLE");return;}
  diagnostic("SOURCE_START metadata_age_s="+PlaybackDiagnostics.age(streamInfo,System.currentTimeMillis())+" start_ms="+at+" segmented="+segmentedActive+" adaptive="+adaptiveActive+" fallback="+fallback+" height="+height+expiry(i));
  if(i.getBooleanExtra("autoQuality",false)&&!dashActive&&video!=null)
   android.util.Log.d("TubeQuality","single rendition fallback "+height+"p");
  openingAt=SystemClock.elapsedRealtime();requestedPlay=resume&&mayPlay();if(!fallback){Navigation nav=navigationFor(bookmark);boolean loop=i.getBooleanExtra("loopShort",false)||nav!=null&&nav.musicQueue()&&AlbumQueuePolicy.loopCurrent(nav.items().size(),nav.repeat());player.setRepeatMode(loop?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);}player.setMediaSource(source);player.setPlaybackSpeed(live?1f:chosenSpeed(this));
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
    String rate=kbps>0?kbps+" kbps":UiText.t(R.string.ui_bitrate_unavailable);
    return codec.isEmpty()?rate:rate+" "+codec;
   }
  }
  return "";
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){diagnostic("SESSION_END reason=service_stop");diagnosticSession=0;PlaybackPriority.update(false);checkpoint(true);cancelNavigation();cancelRecovery();recoveryIO.shutdownNow();navigationIO.shutdownNow();offered=null;bookmark=null;streamInfo=null;running=null;handler.removeCallbacksAndMessages(null);if(player!=null){player.release();player=null;}if(session!=null){session.release();session=null;}title="";artist="";artwork="";height=0;live=false;musicMode=false;sourceAudioKbps=0;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
