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
 private boolean music,screenOff,denied,ota,metadata,metadataFixture,viewCountFixture;
 private String candidate,locale;
 @Override public void onCreate(Bundle args){
  super.onCreate(args);
  music="true".equals(args.getString("music"));screenOff="true".equals(args.getString("screenOff"));
  denied="true".equals(args.getString("denied"));ota="true".equals(args.getString("ota"));
  metadata="true".equals(args.getString("metadata"));locale=args.getString("locale","ko-KR");
  metadataFixture="true".equals(args.getString("metadataFixture"));
  viewCountFixture="true".equals(args.getString("viewCountFixture"));
  candidate=args.getString("candidate");
  start();
 }
 private void check(boolean value,String message){if(!value)throw new AssertionError(message);}
 private boolean await(java.util.function.BooleanSupplier condition,long timeout){
  long end=SystemClock.elapsedRealtime()+timeout;
  while(SystemClock.elapsedRealtime()<end){
   boolean[] result={false};runOnMainSync(()->result[0]=condition.getAsBoolean());
   if(result[0])return true;SystemClock.sleep(250);
  }return false;
 }
 @SuppressWarnings("deprecation")
 private void verifyOta(Bundle result)throws Exception{
  Context c=getTargetContext();
  var pm=c.getPackageManager();
  var archive=new java.io.File(c.getApplicationInfo().sourceDir);
  var legacy=pm.getPackageArchiveInfo(archive.getAbsolutePath(),android.content.pm.PackageManager.GET_SIGNATURES);
  var installed=pm.getPackageInfo(c.getPackageName(),android.content.pm.PackageManager.GET_SIGNATURES);
  check(legacy!=null&&legacy.signatures!=null&&installed.signatures!=null&&legacy.signatures.length==1&&installed.signatures.length==1&&legacy.signatures[0].equals(installed.signatures[0]),"legacy package signatures match");
  var verify=PrivateUpdates.class.getDeclaredMethod("verifyPackage",Context.class,java.io.File.class,String.class);verify.setAccessible(true);
  try{verify.invoke(null,c,archive,legacy.versionName);throw new AssertionError("accepted equal version");}
  catch(java.lang.reflect.InvocationTargetException expected){
   check(UiText.t(R.string.ui_this_version_is_not_newer_than_the_installed_app).equals(expected.getCause().getMessage()),"real APK verified before equal-version rejection");
  }
  if(candidate!=null){
   var newer=new java.io.File(c.getCacheDir(),"qa-update.apk");
   check(newer.isFile(),"missing staged QA archive");
   verify.invoke(null,c,newer,candidate);
   result.putString("stream","PASS: installed app validated staged upgrade and rejected equal version");
  }else result.putString("stream","PASS: real installed APK legacy signature lookup and strict OTA identity/version check");
 }
 private static com.grack.nanojson.JsonObject obj(String key,Object value){
  var o=new com.grack.nanojson.JsonObject();o.put(key,value);return o;
 }
 private static com.grack.nanojson.JsonArray arr(Object... values){
  var a=new com.grack.nanojson.JsonArray();for(Object v:values)a.add(v);return a;
 }
 private void verifyViewCount(Bundle result)throws Exception{
  String raw="조회수 1.5만회";
  var full=new org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamInfoItemExtractor(obj("viewCountText",obj("simpleText",raw)),null);
  var shortCount=new org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamInfoItemExtractor(obj("shortViewCountText",obj("simpleText",raw)),null);
  var reel=new org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeReelInfoItemExtractor(obj("viewCountText",obj("simpleText",raw)));
  var type=Class.forName("org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeShortsLockupInfoItemExtractor");
  var ctor=type.getDeclaredConstructor(com.grack.nanojson.JsonObject.class);ctor.setAccessible(true);
  var shorts=(org.schabi.newpipe.extractor.stream.StreamInfoItemExtractor)ctor.newInstance(obj("overlayMetadata",obj("secondaryText",obj("content",raw))));
  var rows=arr(obj("metadataParts",arr(obj("text",obj("content","Test")))),
    obj("metadataParts",arr(obj("text",obj("content",raw)),obj("text",obj("content","1 day ago")))));
  var lockup=obj("metadata",obj("lockupMetadataViewModel",obj("metadata",obj("contentMetadataViewModel",obj("metadataRows",rows)))));
  lockup.put("contentImage",obj("thumbnailViewModel",obj("overlays",arr())));
  var modern=new org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamInfoItemLockupExtractor(lockup,null);
  var musicItem=new org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeMusicSongOrVideoInfoItemExtractor(obj("unused",""),arr(obj("text",raw),obj("text",""),obj("text","")),"music_videos");
  var config=new android.content.res.Configuration(getTargetContext().getResources().getConfiguration());
  config.setLocale(java.util.Locale.KOREA);
  var contextField=UiText.class.getDeclaredField("context");contextField.setAccessible(true);
  Object previous=contextField.get(null);
  contextField.set(null,getTargetContext().createConfigurationContext(config));
  try{
   for(var renderer:java.util.List.of(full,shortCount,reel,shorts,modern,musicItem)){
    long value=renderer.getViewCount();
    check(value==15000,renderer.getClass().getSimpleName()+" count="+value);
    check("1.5만회".equals(WatchSocial.compact(value)+UiText.t(R.string.ui_views)),"Korean list label");
   }
   check("1회".equals(WatchSocial.compact(1)+UiText.t(R.string.ui_views)),"real one view preserved");
   result.putString("stream","PASS: six Android list renderers, Korean 1.5만회 and actual 1회");
  }finally{contextField.set(null,previous);}
 }
 private void verifyMetadata(Bundle result)throws Exception{
  Extractor.init();
  ContentLocale.use(java.util.Locale.forLanguageTag(locale));
  String url="https://www.youtube.com/watch?v=aqz-KE-bpKQ";
  StreamWarmup warmup=new StreamWarmup();
  var info=warmup.loadForPlayback(getTargetContext(),url,false);
  check("aqz-KE-bpKQ".equals(info.getId()),"metadata identity");
  check(Extractor.audio(info)!=null&&!Extractor.qualities(info).isEmpty(),"playable tracks");
  check(warmup.ready(url)==info,"warm cache");
  result.putString("stream","PASS: cold metadata, audio + video tracks and warm cache, sdk="+Build.VERSION.SDK_INT+" locale="+locale);
 }
 private void verifyMetadataFixture(Bundle result)throws Exception{
  // An isolated downloader drives the real extractor on Android without contacting a service.
  var url=new java.net.URL("https://example.invalid/");
  var previous=url.openConnection();
  previous.setRequestProperty("User-Agent","default");previous.addRequestProperty("User-Agent","library");
  var current=url.openConnection();
  ExtractorHeaders.apply(current,java.util.Map.of("User-Agent",java.util.List.of("library"),
    "Accept-Language",java.util.List.of("ko")),"en-US");
  int oldCount=previous.getRequestProperties().get("User-Agent").size();
  check(current.getRequestProperties().get("User-Agent").equals(java.util.List.of("library")),"Android single header");
  check("ko".equals(current.getRequestProperty("Accept-Language")),"Android locale");
  int[] requests={0},players={0};
  var scripted=new org.schabi.newpipe.extractor.downloader.Downloader(){
   @Override public org.schabi.newpipe.extractor.downloader.Response execute(org.schabi.newpipe.extractor.downloader.Request r)throws java.io.IOException{
    if(++requests[0]==1)throw new java.net.SocketTimeoutException("QA_PRIVATE");
    boolean player=new java.net.URL(r.url()).getPath().endsWith("/player");
    if(player)players[0]++;
    String body=player?"{\"playabilityStatus\":{\"status\":\"LOGIN_REQUIRED\",\"reason\":\"QA_PRIVATE\"}}"
      :"{\"responseContext\":{\"visitorData\":\"QA_PLACEHOLDER_FOR_OFFLINE_TEST_ONLY\"}}";
    return new org.schabi.newpipe.extractor.downloader.Response(200,"OK",null,body,r.url());
   }
  };
  try{
   org.schabi.newpipe.extractor.NewPipe.init(scripted);ContentLocale.use(java.util.Locale.KOREA);
   try{
    new StreamWarmup().loadForPlayback(getTargetContext(),"https://www.youtube.com/watch?v=aqz-KE-bpKQ",false);
    throw new AssertionError("accepted unavailable content");
   }catch(MetadataFailure ex){
    String details=MetadataFailure.diagnostics(ex);
    check(details.contains("stage=PLAYABILITY reason=LOGIN_REQUIRED")&&!details.contains("QA_PRIVATE"),"safe classification "+details);
    check(!MetadataFailure.retryable(ex)&&players[0]==1&&requests[0]==3,"retry budget");
    check(!PlaybackDiagnostics.snapshot(getTargetContext()).contains("QA_PRIVATE"),"log redaction");
   }
   result.putString("stream","PASS: Android header entries "+oldCount+" -> 1, transient timeout retried, LOGIN_REQUIRED stopped, no private text");
  }finally{Extractor.init();}
 }
 @Override public void onStart(){
  Bundle result=new Bundle();
  try{
   if(ota){verifyOta(result);finish(Activity.RESULT_OK,result);return;}
   if(viewCountFixture){verifyViewCount(result);finish(Activity.RESULT_OK,result);return;}
   if(metadataFixture){verifyMetadataFixture(result);finish(Activity.RESULT_OK,result);return;}
   if(metadata){verifyMetadata(result);finish(Activity.RESULT_OK,result);return;}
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
