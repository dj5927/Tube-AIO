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
 private boolean music,screenOff,denied,ota,metadata,metadataFixture,viewCountFixture,albumUiFixture;
 private String candidate,locale; private boolean backupFixture,newPipeFixture,libraryFixture,pinFixture;
 @Override public void onCreate(Bundle args){
  super.onCreate(args);
  music="true".equals(args.getString("music"));screenOff="true".equals(args.getString("screenOff"));
  denied="true".equals(args.getString("denied"));ota="true".equals(args.getString("ota"));
  metadata="true".equals(args.getString("metadata"));locale=args.getString("locale","ko-KR");
  metadataFixture="true".equals(args.getString("metadataFixture"));
  viewCountFixture="true".equals(args.getString("viewCountFixture"));
  albumUiFixture="true".equals(args.getString("albumUiFixture"));
  candidate=args.getString("candidate");backupFixture="true".equals(args.getString("backupFixture"));newPipeFixture="true".equals(args.getString("newPipeFixture"));
  libraryFixture="true".equals(args.getString("libraryFixture"));pinFixture="true".equals(args.getString("pinFixture"));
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
 private static Object field(Object o,String name)throws Exception{
  var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
 }
 private static void put(Object o,String name,Object value)throws Exception{
  var f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);
 }
 private static Object invoke(Object o,String name,Class<?>[] types,Object... args)throws Exception{
  var m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(o,args);
 }
 private void mainCheck(Checked action)throws Exception{
  Throwable[] error={null};runOnMainSync(()->{try{action.run();}catch(Throwable t){error[0]=t;}});
  if(error[0]!=null)throw new AssertionError("UI check: "+error[0],error[0]);
 }
 private interface Checked{void run()throws Exception;}
 private static android.view.View findText(android.view.View root,String text){
  if(root instanceof android.widget.TextView t&&text.contentEquals(t.getText()))return t;
  if(root instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++){var hit=findText(g.getChildAt(i),text);if(hit!=null)return hit;}
  return null;
 }
 private static android.widget.ScrollView findScroll(android.view.View root){
  if(root instanceof android.widget.ScrollView s)return s;
  if(root instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++){var hit=findScroll(g.getChildAt(i));if(hit!=null)return hit;}
  return null;
 }
 private void sendMusicSwipe(int x,int y,int dx,int dy){
  long down=SystemClock.uptimeMillis();
  sendPointerSync(android.view.MotionEvent.obtain(down,down,android.view.MotionEvent.ACTION_DOWN,x,y,0));
  for(int i=1;i<=6;i++){SystemClock.sleep(30);sendPointerSync(android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_MOVE,x+dx*i/6,y+dy*i/6,0));}
  sendPointerSync(android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_UP,x+dx,y+dy,0));
 }
 private void verifyMetadataInvalidation()throws Exception{
  String url="https://www.youtube.com/watch?v=qaAlbum0001";
  String musicUrl="https://music.youtube.com/watch?v=qaAlbum0001";
  String shortUrl="https://www.youtube.com/shorts/qaAlbum0001";
  var old=new org.schabi.newpipe.extractor.stream.StreamInfo(0,url,url,org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA old",0);
  var fresh=new org.schabi.newpipe.extractor.stream.StreamInfo(0,url,url,org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA fresh",0);
  var count=new java.util.concurrent.atomic.AtomicInteger();
  var first=new java.util.concurrent.CountDownLatch(1);var finish=new java.util.concurrent.CountDownLatch(1);
  var warmup=new StreamWarmup(u->{if(count.incrementAndGet()==1){first.countDown();if(!finish.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new java.io.IOException("fixture timeout");return old;}return fresh;},s->true);
  var previous=java.util.concurrent.CompletableFuture.supplyAsync(()->{try{return warmup.get(url);}catch(Exception e){throw new java.util.concurrent.CompletionException(e);}});
  try{
   check(first.await(5,java.util.concurrent.TimeUnit.SECONDS),"old metadata prefetch started");
   warmup.invalidate(musicUrl);
   check(count.get()==1&&warmup.ready(url)==null,"invalidate does not request service or reuse old metadata");
   check(warmup.loadForPlayback(getTargetContext(),shortUrl,false)==fresh&&count.get()==2,"new selection resolves independently across all video types");
  }finally{finish.countDown();}
  check(previous.get(5,java.util.concurrent.TimeUnit.SECONDS)==old&&warmup.ready(musicUrl)==fresh,"late old prefetch cannot overwrite fresh data");
  check(warmup.loadForPlayback(getTargetContext(),url,false)==fresh&&count.get()==2,"uninterrupted cache reuse");
  for(String target:java.util.List.of(url,musicUrl,shortUrl)){
   int before=count.get();warmup.invalidate(target);check(count.get()==before,"stop alone has no request");
   check(warmup.loadForPlayback(getTargetContext(),target,false)==fresh&&count.get()==before+1,"explicit reopen reloads metadata for "+target);
  }
 }
 private void verifyAlbumUi(Bundle result)throws Exception{
  Context c=getTargetContext();verifyMetadataInvalidation();
  // Offline synthetic content only; do not start a real media stream.
  c.getSharedPreferences("MainActivity",0).edit().putBoolean(InterestProfile.CONSENT,false).apply();
  var songs=java.util.List.of(new MusicAlbums.Track("qaAlbum0001","QA 곡 하나","QA 가수","",180),new MusicAlbums.Track("qaAlbum0002","QA 곡 둘","QA 가수","",200),new MusicAlbums.Track("qaAlbum0003","QA 곡 셋","QA 가수","",220));
  var album=MusicAlbums.create(c,"QA 마이앨범 "+SystemClock.elapsedRealtime(),songs.get(0));
  check(album!=null,"album create");
  var extraAlbums=new java.util.ArrayList<MusicAlbums.Album>();
  for(int i=1;i<=6;i++){
   var track=new MusicAlbums.Track(String.format(java.util.Locale.ROOT,"qaOther%04d",i),"QA 앨범 전용 곡 "+i,"QA artist","",200);
   var extra=MusicAlbums.create(c,"QA 마이앨범 "+i+" · "+SystemClock.elapsedRealtime(),track);
   check(extra!=null,"extra album");extraAlbums.add(extra);
  }
  check(MusicAlbums.add(c,album.id(),songs.get(1)),"add");check(!MusicAlbums.add(c,album.id(),songs.get(1)),"duplicate");check(MusicAlbums.add(c,album.id(),songs.get(2)),"add third");
  check(MusicAlbums.find(c,album.id()).tracks().equals(songs),"persist tracks");
  MainActivity a=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  try{
   SystemClock.sleep(7500);
   mainCheck(()->{
    invoke(a,"selectTab",new Class<?>[]{int.class},2);
    var topics=(android.view.View)field(a,"topics");check(findText(topics,UiText.t(R.string.my_albums))!=null,"Music tab album button");
    invoke(a,"showAlbums",new Class<?>[]{String.class},album.id());
    var resultsView=(android.view.View)field(a,"results");
    check(findText(resultsView,album.name())!=null,"album name visible");
    check(findText(resultsView,songs.get(0).title())!=null,"song visible");
    check(findText(resultsView,UiText.t(R.string.album_play_all))!=null&&findText(resultsView,UiText.t(R.string.album_shuffle))!=null,"play/shuffle buttons");
    // Exercise the separate HTML catalog path used by the Shorts feed, not just NewPipe.
    String raw="{\"contents\":{\"twoColumnSearchResultsRenderer\":{\"primaryContents\":{\"sectionListRenderer\":{\"contents\":[{\"shortsLockupViewModel\":{\"onTap\":{\"innertubeCommand\":{\"reelWatchEndpoint\":{\"videoId\":\"qaAlbum0001\"}}},\"overlayMetadata\":{\"primaryText\":{\"content\":\"QA catalog\"},\"secondaryText\":{\"content\":\"조회수 1.5만회\"}}}}]}}}}}";
    var extracted=ShortsCatalog.parse("var ytInitialData = "+raw+";");
    check(extracted.size()==1&&((org.schabi.newpipe.extractor.stream.StreamInfoItem)extracted.get(0)).getViewCount()==15000,"HTML Shorts catalog view count");
    check(ShortsCatalog.viewCount("조회수 없음")==0&&ShortsCatalog.viewCount("1.2K views")==1200&&ShortsCatalog.viewCount("2 days ago")==-1&&ShortsCatalog.viewCount("3 comments 2 views")==-1,"catalog no fabricated count");
    var catalogTile=(android.view.View)invoke(a,"shortTile",new Class<?>[]{org.schabi.newpipe.extractor.stream.StreamInfoItem.class,Runnable.class},extracted.get(0),(Runnable)()->{});
    check(findText(catalogTile,UiText.t(R.string.ui_views_fc950)+WatchSocial.compact(15000)+UiText.t(R.string.ui_views))!=null,"catalog rendered count");
    invoke(a,"explore",new Class<?>[]{});
    check(findText((android.view.View)field(a,"drawer"),UiText.t(R.string.my_albums))!=null,"drawer album entry");
    invoke(a,"closeDrawer",new Class<?>[]{});
    // Verify the actual Shorts poster view, including zero counts.
    var row=new org.schabi.newpipe.extractor.stream.StreamInfoItem(0,"https://www.youtube.com/shorts/qaAlbum0001","QA Shorts title",org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM);
    row.setShortFormContent(true);row.setViewCount(15000);
    var tile=(android.view.View)invoke(a,"shortTile",new Class<?>[]{org.schabi.newpipe.extractor.stream.StreamInfoItem.class,Runnable.class},row,(Runnable)()->{});
    check(findText(tile,"QA Shorts title")!=null,"Shorts title");
    check(findText(tile,UiText.t(R.string.ui_views_fc950)+WatchSocial.compact(15000)+UiText.t(R.string.ui_views))!=null,"Shorts count below title");
    row.setViewCount(0);tile=(android.view.View)invoke(a,"shortTile",new Class<?>[]{org.schabi.newpipe.extractor.stream.StreamInfoItem.class,Runnable.class},row,(Runnable)()->{});
    check(findText(tile,UiText.t(R.string.ui_views_fc950)+WatchSocial.compact(0)+UiText.t(R.string.ui_views))!=null,"zero views visible");
    row.setViewCount(-1);
    tile=(android.view.View)invoke(a,"shortTile",new Class<?>[]{org.schabi.newpipe.extractor.stream.StreamInfoItem.class,Runnable.class},row,(Runnable)()->{});
    var detail=new org.schabi.newpipe.extractor.stream.StreamInfo(0,row.getUrl(),row.getUrl(),org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA Shorts",0);
    detail.setViewCount(22000);put(a,"shortPlayback",true);
    invoke(a,"rememberShortViewCount",new Class<?>[]{org.schabi.newpipe.extractor.stream.StreamInfo.class},detail);
    check(findText(tile,UiText.t(R.string.ui_views_fc950)+WatchSocial.compact(22000)+UiText.t(R.string.ui_views))!=null,"detail count refreshes existing tile");
    put(a,"shortPlayback",false);
    // Populate the normal navigation path with an album and verify the terminal item cannot advance.
    PlaybackService.offerNavigation(songs.get(2).url(),songs.stream().map(MusicAlbums.Track::url).toList(),2,0,album.id());
    var mark=new PlaybackBookmark(songs.get(2).url(),songs.get(2).title(),0,false,true,true,false,null);
    var nav=PlaybackService.navigationFor(mark);check(nav!=null&&album.id().equals(nav.albumId())&&!nav.has(1)&&nav.has(-1),"finite album navigation");
    // Synthetic video and comments, injected only into the test process.
    String url="https://www.youtube.com/watch?v=qaAlbum0001";
    var info=new org.schabi.newpipe.extractor.stream.StreamInfo(0,url,url,org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA video",0);
    info.setUploaderName("QA 가수");info.setViewCount(15000);info.setLikeCount(7);info.setDuration(180);
    put(a,"current",info);put(a,"currentUrl",url);put(a,"shortPlayback",false);put(a,"musicContext",false);put(a,"playingMusic",false);
    invoke(a,"displayWatch",new Class<?>[]{boolean.class},true);
    invoke(a,"setFull",new Class<?>[]{boolean.class},true);
    invoke(a,"updateFullscreenActions",new Class<?>[]{});
   });
   check(await(()->{try{var scene=(android.view.View)field(a,"scene");return scene.getWidth()>scene.getHeight()&&scene.getHeight()>0;}catch(Exception e){return false;}},8000),"landscape");
   int[] before={0};String url="https://www.youtube.com/watch?v=qaAlbum0001";
   mainCheck(()->{
    var frame=(android.view.View)field(a,"videoFrame");before[0]=frame.getHeight();
    var controls=field(a,"watchControls");invoke(controls,"show",new Class<?>[]{});
    var bar=(android.view.ViewGroup)field(controls,"socialBar");check(bar.isShown()&&bar.getChildCount()==5,"fullscreen social buttons");check(!bar.getChildAt(4).isShown(),"long form has no music-only add action");
    var cls=org.schabi.newpipe.extractor.comments.CommentsInfo.class;
    var link=new org.schabi.newpipe.extractor.linkhandler.ListLinkHandler(url,url,"qaAlbum0001",java.util.List.of(),"");
    var constructor=cls.getDeclaredConstructor(int.class,org.schabi.newpipe.extractor.linkhandler.ListLinkHandler.class,String.class);constructor.setAccessible(true);
    var info=constructor.newInstance(0,link,"QA");
    java.util.ArrayList<org.schabi.newpipe.extractor.comments.CommentsInfoItem> comments=new java.util.ArrayList<>();
    for(int i=0;i<16;i++){
     var item=new org.schabi.newpipe.extractor.comments.CommentsInfoItem(0,url,"QA "+i);
     item.setCommentId("qa"+i);item.setUploaderName("QA "+i);item.setCommentText(new org.schabi.newpipe.extractor.stream.Description("QA local synthetic comment "+i,org.schabi.newpipe.extractor.stream.Description.Type.PLAIN_TEXT));comments.add(item);
    }
    info.setCommentsCount(comments.size());info.setRelatedItems(comments);
    var cachedClass=Class.forName("com.tubeaio.personal.WatchSocial$CachedComments");var cachedCtor=cachedClass.getDeclaredConstructor(cls);cachedCtor.setAccessible(true);
    var cacheField=WatchSocial.class.getDeclaredField("commentCache");cacheField.setAccessible(true);
    @SuppressWarnings("unchecked") android.util.LruCache<String,Object> cache=(android.util.LruCache<String,Object>)cacheField.get(null);cache.put(url,cachedCtor.newInstance(info));
    bar.getChildAt(3).performClick();
   });
   SystemClock.sleep(600);int[] gesture={0,0,0};
   mainCheck(()->{
    var sheet=(android.view.View)field(a,"commentSheet");var frame=(android.view.View)field(a,"videoFrame");var scene=(android.view.View)field(a,"scene");
    check(sheet!=null&&Boolean.TRUE.equals(field(a,"fullscreenComments")),"fullscreen comment opens");
    check(Math.abs(frame.getHeight()-before[0])<=2,"video does not resize");
    check(sheet.getHeight()>=scene.getHeight()*.30f&&sheet.getHeight()<=scene.getHeight()*.43f,"one-third sheet height");
    var scroll=findScroll(sheet);check(scroll!=null&&scroll.getHeight()>0&&scroll.canScrollVertically(1),"comments scroll");
    scroll.scrollBy(0,Math.max(1,scroll.getHeight()/2));check(scroll.getScrollY()>0,"actual scroll moves");
    var grip=((android.view.ViewGroup)sheet).getChildAt(0);int[] at=new int[2];grip.getLocationOnScreen(at);
    gesture[0]=at[0]+grip.getWidth()/2;gesture[1]=at[1]+grip.getHeight()/2;
    gesture[2]=Math.round(65*a.getResources().getDisplayMetrics().density);
   });
   long down=SystemClock.uptimeMillis();
   sendPointerSync(android.view.MotionEvent.obtain(down,down,android.view.MotionEvent.ACTION_DOWN,gesture[0],gesture[1],0));
   for(int i=1;i<=5;i++){SystemClock.sleep(35);sendPointerSync(android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_MOVE,gesture[0],gesture[1]+gesture[2]*i/5,0));}
   sendPointerSync(android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_UP,gesture[0],gesture[1]+gesture[2],0));
   SystemClock.sleep(450);
   mainCheck(()->{check(field(a,"commentSheet")==null&&Boolean.TRUE.equals(field(a,"full")),"drag dismissal keeps fullscreen");});
   mainCheck(()->{
    invoke(a,"setFull",new Class<?>[]{boolean.class},false);
    invoke(a,"displayWatch",new Class<?>[]{boolean.class},false);
    invoke(a,"selectTab",new Class<?>[]{int.class},2);
    // Prevent an offline landing result from replacing this synthetic data.
    put(a,"request",((Long)field(a,"request"))+1L);
    ((android.widget.TextView)field(a,"status")).setText(UiText.t(R.string.ui_recommended_music));
    var resultList=(android.widget.LinearLayout)field(a,"results");resultList.removeAllViews();
    java.util.ArrayList<org.schabi.newpipe.extractor.InfoItem> musicRows=new java.util.ArrayList<>();
    var examples=new java.util.ArrayList<>(songs);
    for(int i=1;i<=5;i++)examples.add(new MusicAlbums.Track(String.format(java.util.Locale.ROOT,"qaMusic%04d",i),i==2?"QA 긴 음악 제목 - 두 줄까지만 표시되는 노래 목록 디자인 확인용 테스트 제목":"QA 추천 곡 "+i,"QA 아티스트 "+i,"",150+i*17));
    for(var song:examples){
     var item=new org.schabi.newpipe.extractor.stream.StreamInfoItem(0,song.url(),song.title(),org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM);
     item.setUploaderName(song.artist());item.setDuration(song.seconds());item.setThumbnails(java.util.List.of());musicRows.add(item);
    }
    invoke(a,"render",new Class<?>[]{android.widget.LinearLayout.class,java.util.List.class,java.util.List.class,boolean.class,boolean.class},resultList,musicRows,null,true,true);
    check(resultList.getChildCount()==8,"music list direct rows not cards");
   });
   check(await(()->{try{var scene=(android.view.View)field(a,"scene");return scene.getWidth()>0&&scene.getHeight()>scene.getWidth();}catch(Exception e){return false;}},8000),"portrait Music list");
   SystemClock.sleep(900);
   mainCheck(()->{
    var list=(android.view.ViewGroup)field(a,"results");var row=(android.view.ViewGroup)((android.view.ViewGroup)list.getChildAt(0)).getChildAt(0);
    var thumb=row.getChildAt(0);var title=(android.widget.TextView)((android.view.ViewGroup)row.getChildAt(1)).getChildAt(0);
    check(thumb.getWidth()==thumb.getHeight()&&thumb.getWidth()<list.getWidth()*.2f&&title.getMaxLines()==2&&row.getChildAt(2) instanceof android.widget.ImageButton,"compact square art, two-line title, trailing add");
    for(int i=0;i<list.getChildCount();i++){
     var line=(android.view.ViewGroup)((android.view.ViewGroup)list.getChildAt(i)).getChildAt(0);
     var bmp=android.graphics.Bitmap.createBitmap(112,112,android.graphics.Bitmap.Config.ARGB_8888);
     var cv=new android.graphics.Canvas(bmp);var paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
     int[] palette={0xff597e9b,0xffbf7454,0xff688b66,0xff9b728f,0xff607387,0xffc6a45b,0xff8b574c,0xff46666d};
     paint.setShader(new android.graphics.LinearGradient(0,0,112,112,palette[i%palette.length],0xff1e2934,android.graphics.Shader.TileMode.CLAMP));cv.drawRect(0,0,112,112,paint);
     paint.setShader(null);paint.setColor(0x88ffffff);cv.drawCircle(56,56,31,paint);paint.setColor(palette[i%palette.length]);cv.drawCircle(56,56,24,paint);paint.setColor(0xfff0f0f0);cv.drawCircle(56,56,5,paint);
     ((android.widget.ImageView)line.getChildAt(0)).setImageBitmap(bmp);
    }
   });
   var musicShot=getUiAutomation().takeScreenshot();
   if(musicShot!=null)try(var output=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"music-list-1.0.24.png"))){musicShot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}
   mainCheck(()->{
    var list=(android.view.ViewGroup)field(a,"results");list.getChildAt(0).performClick();
    check(Boolean.TRUE.equals(field(a,"musicContext"))&&Boolean.TRUE.equals(field(a,"playingMusic"))&&field(a,"albumPlaybackId")==null,"general music starts in music player audio mode");
    var watch=(android.view.View)field(a,"watch");check(watch.getParent()==field(a,"scene")&&watch.getTranslationY()>0,"player slides above list");
    var job=(java.util.concurrent.Future<?>)field(a,"playbackJob");if(job!=null)job.cancel(true);
    put(a,"series",((Long)field(a,"series"))+1L);
    var info=new org.schabi.newpipe.extractor.stream.StreamInfo(0,url,url,org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA video",0);
    info.setUploaderName("QA 가수");info.setDuration(180);put(a,"current",info);put(a,"currentUrl",url);put(a,"watching",true);
    check(((java.util.List<?>)field(a,"longQueue")).size()==8,"general list queue");
    // Test capability-only source choice with synthetic metadata, without fetching it.
    var fallback=new org.schabi.newpipe.extractor.stream.StreamInfo(0,url,url,org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA fallback",0);
    var muxed=new org.schabi.newpipe.extractor.stream.VideoStream.Builder().setId("qa").setContent("https://example.invalid/qa.mp4",true).setMediaFormat(org.schabi.newpipe.extractor.MediaFormat.MPEG_4).setDeliveryMethod(org.schabi.newpipe.extractor.stream.DeliveryMethod.PROGRESSIVE_HTTP).setIsVideoOnly(false).setResolution("360p").build();
    fallback.setVideoStreams(java.util.List.of(muxed));fallback.setVideoOnlyStreams(java.util.List.of());fallback.setAudioStreams(java.util.List.of());
    var chosen=PlaybackSelection.choose(fallback,true,true,null,VideoModes.HIGHEST);
    check(chosen!=null&&!chosen.audioOnly()&&chosen.video().equals("https://example.invalid/qa.mp4"),"no separate audio preflight fallback");
    put(a,"albumPlaybackId",album.id());put(a,"musicContext",true);put(a,"playingMusic",true);put(a,"longIndex",0);
    var entry=Class.forName("com.tubeaio.personal.MainActivity$LongEntry").getDeclaredConstructor(String.class,boolean.class);entry.setAccessible(true);
    @SuppressWarnings("unchecked") java.util.List<Object> queue=(java.util.List<Object>)field(a,"longQueue");
    queue.clear();for(var song:songs)queue.add(entry.newInstance(song.url(),true));
    invoke(a,"displayWatch",new Class<?>[]{boolean.class},true);
   });
   check(await(()->{try{var scene=(android.view.View)field(a,"scene");return scene.getHeight()>scene.getWidth()&&scene.getWidth()>0;}catch(Exception e){return false;}},8000),"album portrait");
   SystemClock.sleep(300);
   mainCheck(()->{
    var player=(android.view.View)field(a,"albumArtwork");var scene=(android.view.View)field(a,"scene");
    var cover=(android.view.View)field(a,"albumCover");
    check(player.isShown()&&player.getHeight()>=scene.getHeight()*.9f,"dedicated album occupies player area");
    check(cover.getHeight()>scene.getHeight()*.36f&&cover.getWidth()>scene.getWidth()*.78f&&Math.abs(cover.getWidth()-cover.getHeight())<=2,"large square cover");
    check(((android.view.View)field(a,"watch")).getParent()==field(a,"scene")&&!((android.view.View)field(a,"watchScroll")).isShown(),"player overlay hides regular video UI");
    check(((android.view.View)field(a,"albumSeek")).isShown()&&((android.view.View)field(a,"albumPlay")).isShown()&&((android.view.View)field(a,"albumNext")).isShown(),"seek and transport visible");
    var art=android.graphics.Bitmap.createBitmap(480,480,android.graphics.Bitmap.Config.ARGB_8888);
    var canvas=new android.graphics.Canvas(art);
    var paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    paint.setShader(new android.graphics.LinearGradient(0,0,480,480,0xff598cbc,0xff1a334b,android.graphics.Shader.TileMode.CLAMP));canvas.drawRect(0,0,480,480,paint);
    paint.setShader(null);paint.setColor(0xffd9e7f2);canvas.drawCircle(240,240,130,paint);
    paint.setColor(0xff437491);canvas.drawCircle(240,240,105,paint);paint.setColor(0xffe0eff4);canvas.drawCircle(240,240,22,paint);
    ((android.widget.ImageView)cover).setImageBitmap(art);
    var shuffle=(android.view.View)field(a,"albumShuffle");shuffle.performClick();
    check(Boolean.TRUE.equals(field(a,"albumShuffleOn"))&&Integer.valueOf(0).equals(field(a,"longIndex")),"live shuffle retains current");
    check(shuffle.isSelected()&&shuffle.getBackground() instanceof android.graphics.drawable.RippleDrawable,"shuffle selected and press feedback");
    check(shuffle.getWidth()==shuffle.getHeight(),"square shuffle touch target");
    shuffle.performClick();check(Boolean.FALSE.equals(field(a,"albumShuffleOn"))&&!shuffle.isSelected(),"shuffle off");
    var repeat=(android.view.View)field(a,"albumRepeat");
    repeat.performClick();check(Integer.valueOf(AlbumQueuePolicy.ALL).equals(field(a,"albumRepeatMode"))&&repeat.isSelected(),"repeat all");
    repeat.performClick();check(Integer.valueOf(AlbumQueuePolicy.ONE).equals(field(a,"albumRepeatMode"))&&repeat.isSelected()&&repeat.getContentDescription().equals(UiText.t(R.string.album_repeat_one)),"repeat one icon state");
    repeat.performClick();check(Integer.valueOf(AlbumQueuePolicy.OFF).equals(field(a,"albumRepeatMode"))&&!repeat.isSelected(),"repeat off");
    check(findText(player,UiText.t(R.string.album_song))!=null&&findText(player,UiText.t(R.string.album_video))!=null,"mode selector");
    check(findText(player,UiText.t(R.string.album_queue))!=null&&findText(player,UiText.t(R.string.album_lyrics))!=null,"single queue and lyrics");
   });
   SystemClock.sleep(400);
   var screenshot=getUiAutomation().takeScreenshot();
   if(screenshot!=null)try(var output=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"album-player-1.0.24.png"))){screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}
   // Exercise the real bottom sheet and real drag on its handle.
   mainCheck(()->((android.view.View)field(a,"albumQueueTab")).performClick());
   SystemClock.sleep(850);
   int[] albumDrag={0,0,0};
   mainCheck(()->{
    var sheet=(android.view.View)field(a,"albumSheet");var panel=(android.view.ViewGroup)field(a,"albumSheetPanel");var scene=(android.view.View)field(a,"scene");
    check(sheet!=null&&sheet.isShown()&&sheet.getAlpha()>.99f&&panel.getHeight()>scene.getHeight()*.5f&&Math.abs(panel.getTranslationY())<2,"queue slides up");
    var tabs=(android.widget.HorizontalScrollView)field(a,"albumSheetTabScroll");
    check(tabs.canScrollHorizontally(1)&&((android.view.ViewGroup)field(a,"albumSheetTabs")).getChildCount()>=8,"horizontal album tabs overflow and scroll");
    @SuppressWarnings("unchecked") java.util.Map<String,android.widget.TextView> buttons=(java.util.Map<String,android.widget.TextView>)field(a,"albumSheetTabButtons");
    check(buttons.get("").isSelected(),"current playing tab default");
    String previous=(String)field(a,"currentUrl");int prior=(Integer)field(a,"longIndex");
    buttons.get(extraAlbums.get(0).id()).performClick();
    check(buttons.get(extraAlbums.get(0).id()).isSelected()&&!buttons.get("").isSelected(),"selected album tab");
    check(findText(sheet,extraAlbums.get(0).tracks().get(0).title())!=null&&findText(sheet,UiText.t(R.string.album_play_all))!=null,"album tracks and play all inside sheet");
    check(previous.equals(field(a,"currentUrl"))&&Integer.valueOf(prior).equals(field(a,"longIndex")),"browsing album does not interrupt track");
    buttons.get("").performClick();
    check(buttons.get("").isSelected()&&findText(sheet,songs.get(0).title())!=null,"back to current queue");
    check(findText(sheet,songs.get(0).title())!=null&&findText(sheet,songs.get(1).title())!=null,"queue track rows");
    var grip=panel.getChildAt(0);int[] at=new int[2];grip.getLocationOnScreen(at);albumDrag[0]=at[0]+grip.getWidth()/2;albumDrag[1]=at[1]+grip.getHeight()/2;albumDrag[2]=Math.round(92*a.getResources().getDisplayMetrics().density);
   });
   SystemClock.sleep(500);
   var listShot=getUiAutomation().takeScreenshot();
   if(listShot!=null)try(var output=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"album-queue-1.0.24.png"))){listShot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}
   long adown=SystemClock.uptimeMillis();
   sendPointerSync(android.view.MotionEvent.obtain(adown,adown,android.view.MotionEvent.ACTION_DOWN,albumDrag[0],albumDrag[1],0));
   for(int i=1;i<=5;i++){SystemClock.sleep(30);sendPointerSync(android.view.MotionEvent.obtain(adown,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_MOVE,albumDrag[0],albumDrag[1]+albumDrag[2]*i/5,0));}
   sendPointerSync(android.view.MotionEvent.obtain(adown,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_UP,albumDrag[0],albumDrag[1]+albumDrag[2],0));
   SystemClock.sleep(370);
   mainCheck(()->{
    check(field(a,"albumSheet")==null,"queue drag closes");
    ((android.view.View)field(a,"albumQueueTab")).performClick();
   });
   SystemClock.sleep(450);
   mainCheck(()->{
    @SuppressWarnings("unchecked") java.util.Map<String,android.widget.TextView> buttons=(java.util.Map<String,android.widget.TextView>)field(a,"albumSheetTabButtons");
    buttons.get(extraAlbums.get(0).id()).performClick();
   });
   SystemClock.sleep(450);
   var tabShot=getUiAutomation().takeScreenshot();
   if(tabShot!=null)try(var output=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"album-tabs-1.0.24.png"))){tabShot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}
   mainCheck(()->{
    var rows=(android.view.ViewGroup)field(a,"albumSheetRows");rows.getChildAt(1).performClick();
    check(extraAlbums.get(0).id().equals(field(a,"albumPlaybackId"))&&((java.util.List<?>)field(a,"longQueue")).size()==1,"choose album song from tabs");
    var job=(java.util.concurrent.Future<?>)field(a,"playbackJob");if(job!=null)job.cancel(true);put(a,"series",((Long)field(a,"series"))+1L);
    ((android.view.View)field(a,"albumQueueTab")).performClick();
    @SuppressWarnings("unchecked") java.util.Map<String,android.widget.TextView> buttons=(java.util.Map<String,android.widget.TextView>)field(a,"albumSheetTabButtons");
    buttons.get(album.id()).performClick();((android.view.ViewGroup)field(a,"albumSheetRows")).getChildAt(1).performClick();
    check(album.id().equals(field(a,"albumPlaybackId"))&&((java.util.List<?>)field(a,"longQueue")).size()==3,"switch back to first album");
    job=(java.util.concurrent.Future<?>)field(a,"playbackJob");if(job!=null)job.cancel(true);put(a,"series",((Long)field(a,"series"))+1L);
    put(a,"currentUrl",url);
    var info=new org.schabi.newpipe.extractor.stream.StreamInfo(0,url,url,org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA video",0);
    info.setUploaderName("QA 가수");info.setDuration(180);put(a,"current",info);
   });
   SystemClock.sleep(450);
   int[] horizontal={0,0,0,0};
   mainCheck(()->{
    var art=(android.view.View)field(a,"albumArtSpace");int[] at=new int[2];art.getLocationOnScreen(at);
    horizontal[0]=at[0]+art.getWidth()/2;horizontal[1]=at[1]+art.getHeight()/3;
    horizontal[2]=Math.round(128*a.getResources().getDisplayMetrics().density);horizontal[3]=Math.round(32*a.getResources().getDisplayMetrics().density);
   });
   sendMusicSwipe(horizontal[0],horizontal[1],horizontal[3],0);
   mainCheck(()->check(Integer.valueOf(0).equals(field(a,"longIndex")),"short swipe no skip"));
   sendMusicSwipe(horizontal[0],horizontal[1],horizontal[2],0);
   mainCheck(()->{
    check(Integer.valueOf(1).equals(field(a,"longIndex")),"right swipe next");
    var job=(java.util.concurrent.Future<?>)field(a,"playbackJob");if(job!=null)job.cancel(true);put(a,"series",((Long)field(a,"series"))+1L);
   });
   SystemClock.sleep(320);
   sendMusicSwipe(horizontal[0],horizontal[1],-horizontal[2],0);
   mainCheck(()->{
    check(Integer.valueOf(0).equals(field(a,"longIndex")),"left swipe previous");
    var job=(java.util.concurrent.Future<?>)field(a,"playbackJob");if(job!=null)job.cancel(true);put(a,"series",((Long)field(a,"series"))+1L);
    put(a,"currentUrl",url);
    var info=new org.schabi.newpipe.extractor.stream.StreamInfo(0,url,url,org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,"qaAlbum0001","QA video",0);
    info.setUploaderName("QA 가수");info.setDuration(180);put(a,"current",info);
    // Plain user-provided lyric text stays local and can be viewed without a service.
    c.getSharedPreferences("album_lyrics",0).edit().putString("qaAlbum0001","QA original line one\nQA original line two").apply();
    ((android.view.View)field(a,"albumLyricsTab")).performClick();
   });
   SystemClock.sleep(360);
   mainCheck(()->{
    var lyric=(android.widget.TextView)field(a,"albumLyricNow");
    check(field(a,"albumSheet")==null&&lyric.isShown()&&lyric.getMaxLines()==2&&lyric.getText().toString().equals("QA original line one\nQA original line two"),"local lyrics overlay not sheet");
    ((android.view.View)field(a,"albumLyricsTab")).performClick();check(!lyric.isShown(),"lyric off");
    c.getSharedPreferences("album_lyrics",0).edit().remove("qaAlbum0001").apply();
    var info=(org.schabi.newpipe.extractor.stream.StreamInfo)field(a,"current");
    var track=new org.schabi.newpipe.extractor.stream.SubtitlesStream.Builder().setId("qa").setContent("<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"0s\" end=\"2s\">QA caption one</p><p begin=\"2s\" end=\"4s\">QA caption two</p></div></body></tt>",false).setMediaFormat(org.schabi.newpipe.extractor.MediaFormat.TTML).setLanguageCode("en").setAutoGenerated(false).build();
    info.setSubtitles(java.util.List.of(track));((android.view.View)field(a,"albumLyricsTab")).performClick();
   });
   check(await(()->{try{return field(a,"albumLyricsTimeline")!=null;}catch(Exception ex){return false;}},5000),"provided caption lyric text");
   mainCheck(()->{check(field(a,"albumSheet")==null,"caption lyric does not open sheet");});
   // Real local synthetic video (no audio, no network) on the same PlayerView.
   java.io.File clip=new java.io.File(c.getCacheDir(),"qa-album-inline.mp4");
   try(var in=getContext().getAssets().open("qa-album-inline.mp4");var out=new java.io.FileOutputStream(clip)){in.transferTo(out);}
   final androidx.media3.exoplayer.ExoPlayer[] local={null};final boolean[] firstFrame={false};
   try{
    mainCheck(()->{
     check(PlaybackService.player==null,"isolated playback fixture");
     local[0]=new androidx.media3.exoplayer.ExoPlayer.Builder(a).build();
     local[0].addListener(new androidx.media3.common.Player.Listener(){@Override public void onRenderedFirstFrame(){firstFrame[0]=true;}});
     PlaybackService.player=local[0];put(a,"changedPlayback",true);put(a,"playingMusic",false);invoke(a,"displayWatch",new Class<?>[]{boolean.class},true);
     local[0].setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(clip)));local[0].setRepeatMode(androidx.media3.common.Player.REPEAT_MODE_ONE);local[0].prepare();local[0].play();
    });
    check(await(()->firstFrame[0],8000),"real inline frame");
    String singleUrl=songs.get(0).url();
    var all=new PlaybackService.Navigation(singleUrl,java.util.List.of(singleUrl),0,0,album.id(),AlbumQueuePolicy.ALL,false,false,true);
    var one=new PlaybackService.Navigation(singleUrl,java.util.List.of(singleUrl),0,0,album.id(),AlbumQueuePolicy.ONE,false,false,true);
    var off=new PlaybackService.Navigation(singleUrl,java.util.List.of(singleUrl),0,0,album.id(),AlbumQueuePolicy.OFF,false,false,true);
    for(var repeat:java.util.List.of(all,one)){
     mainCheck(()->{
      check(PlaybackService.applyMusicRepeat(local[0],repeat,true,false)&&local[0].getRepeatMode()==Player.REPEAT_MODE_ONE,"single track loop set");
      local[0].seekTo(Math.max(0,local[0].getDuration()-150));local[0].play();
     });
     check(await(()->local[0].isPlaying()&&local[0].getCurrentPosition()<1500,5000),"single track actually loops at end");
    }
    mainCheck(()->{PlaybackService.applyMusicRepeat(local[0],off,true,false);local[0].seekTo(Math.max(0,local[0].getDuration()-100));});
    check(await(()->local[0].getPlaybackState()==Player.STATE_ENDED,5000),"repeat off reaches natural end");
    mainCheck(()->{
     check(!PlaybackService.applyMusicRepeat(local[0],one,true,true)&&local[0].getPlaybackState()==Player.STATE_ENDED,"blocked playback cannot restart through loop");
     check(PlaybackService.applyMusicRepeat(local[0],all,true,false),"repeat after healthy natural end");
    });
    check(await(()->local[0].isPlaying()&&local[0].getCurrentPosition()<1500,5000),"repeat enabled after natural end resumes");
    mainCheck(()->PlaybackService.applyMusicRepeat(local[0],one,true,false));
    mainCheck(()->{local[0].pause();local[0].seekTo(500);});
    check(await(()->{try{return "QA caption one".contentEquals(((android.widget.TextView)field(a,"albumLyricNow")).getText());}catch(Exception ex){return false;}},5000),"timed lyric at half second");
    mainCheck(()->{local[0].seekTo(2200);});
    check(await(()->{try{return "QA caption two".contentEquals(((android.widget.TextView)field(a,"albumLyricNow")).getText());}catch(Exception ex){return false;}},5000),"timed lyric after seek");
    mainCheck(()->{
     var pv=(android.view.View)field(a,"view");var slot=(android.view.View)field(a,"albumVideoSpace");var main=(android.view.View)field(a,"albumArtwork");
     check(pv.getParent()==slot&&slot.isShown()&&main.isShown(),"video stays in player");
     check(Math.abs(slot.getWidth()*9f/16f-slot.getHeight())<3,"inline 16:9");
     check(((android.view.View)field(a,"albumVideoTab")).isSelected(),"video tab active");
     var captions=(CaptionController)field(a,"captions");
     boolean pref=captions.enabled();captions.setEnabled(true);
     var caption=(android.view.View)field(captions,"label");
     var nativeSubtitle=((androidx.media3.ui.PlayerView)pv).getSubtitleView();
     caption.setVisibility(android.view.View.VISIBLE);if(nativeSubtitle!=null)nativeSubtitle.setVisibility(android.view.View.VISIBLE);
     invoke(a,"updateAlbumArtwork",new Class<?>[]{});
     check(captions.enabled()&&caption.getVisibility()==android.view.View.GONE&&(nativeSubtitle==null||nativeSubtitle.getVisibility()==android.view.View.GONE),"music hides ordinary subtitle layers without changing preference");
     check(((android.view.View)field(a,"albumLyricNow")).isShown(),"separate lyrics remains visible");
     captions.setEnabled(pref);
    });
    int[] fullGesture={0,0,0};
    mainCheck(()->{var art=(android.view.View)field(a,"albumArtSpace");int[] spot=new int[2];art.getLocationOnScreen(spot);fullGesture[0]=spot[0]+art.getWidth()/2;fullGesture[1]=spot[1]+art.getHeight()*2/3;fullGesture[2]=Math.round(110*a.getResources().getDisplayMetrics().density);});
    sendMusicSwipe(fullGesture[0],fullGesture[1],0,-fullGesture[2]);
    check(await(()->{try{return Boolean.TRUE.equals(field(a,"full"))&&a.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;}catch(Exception ex){return false;}},8000),"music swipe up rotates landscape");
    SystemClock.sleep(450);
    mainCheck(()->{
     var art=(android.view.View)field(a,"albumArtSpace");var frame=(android.view.View)field(a,"videoFrame");var slot=(android.view.View)field(a,"albumVideoSpace");
     check(PlaybackService.player==local[0]&&Math.abs(local[0].getCurrentPosition()-2200)<300&&!local[0].getPlayWhenReady(),"fullscreen preserves player position and pause");
     check(slot.getWidth()==art.getWidth()&&slot.getHeight()==art.getHeight()&&art.getWidth()>=frame.getWidth()-3,"fullscreen video fills frame");
     check(!((android.view.View)field(a,"albumWords")).isShown()&&((android.view.View)field(a,"albumLyricNow")).isShown(),"fullscreen hides ordinary music chrome, keeps lyric");
     int[] spot=new int[2];art.getLocationOnScreen(spot);fullGesture[0]=spot[0]+art.getWidth()/2;fullGesture[1]=spot[1]+art.getHeight()/3;fullGesture[2]=Math.round(110*a.getResources().getDisplayMetrics().density);
    });
    var fullscreenShot=getUiAutomation().takeScreenshot();
    if(fullscreenShot!=null)try(var output=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"music-fullscreen-1.0.25.png"))){fullscreenShot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}
    sendMusicSwipe(fullGesture[0],fullGesture[1],0,0);
    mainCheck(()->{check(((android.view.View)field(a,"musicFullControls")).isShown(),"fullscreen tap reveals controls");local[0].play();});
    sendMusicSwipe(fullGesture[0],fullGesture[1],0,fullGesture[2]);
    check(await(()->{try{return Boolean.FALSE.equals(field(a,"full"))&&a.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_PORTRAIT;}catch(Exception ex){return false;}},8000),"music swipe down restores portrait");
    SystemClock.sleep(450);
    mainCheck(()->{
     check(PlaybackService.player==local[0]&&local[0].getPlayWhenReady()&&((android.view.View)field(a,"albumWords")).isShown(),"restore same music player and position");
     local[0].pause();local[0].seekTo(2200);
    });
    int[] seekGesture={0,0,0};
    mainCheck(()->{
     var seek=(android.view.View)field(a,"albumSeek");int[] at=new int[2];seek.getLocationOnScreen(at);
     seekGesture[0]=at[0]+seek.getWidth()/3;seekGesture[1]=at[1]+seek.getHeight()/2;seekGesture[2]=seek.getWidth()/3;
    });
    sendMusicSwipe(seekGesture[0],seekGesture[1],seekGesture[2],0);
    mainCheck(()->{check(Integer.valueOf(0).equals(field(a,"longIndex")),"seek bar swipe never skips");local[0].seekTo(2200);});
    SystemClock.sleep(280);
    var videoShot=getUiAutomation().takeScreenshot();
    if(videoShot!=null)try(var output=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"album-video-1.0.24.png"))){videoShot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}
    mainCheck(()->{
     put(a,"playingMusic",true);invoke(a,"displayWatch",new Class<?>[]{boolean.class},true);
     var pv=(android.view.View)field(a,"view");check(pv.getParent()==field(a,"videoFrame")&&((android.view.View)field(a,"albumCover")).isShown(),"audio cover restores");
     PlaybackService.title="QA playing";PlaybackService.artist="QA singer";local[0].play();
    });
    int[] swipe={0,0,0};
    mainCheck(()->{var art=(android.view.View)field(a,"albumArtSpace");int[] spot=new int[2];art.getLocationOnScreen(spot);swipe[0]=spot[0]+art.getWidth()/2;swipe[1]=spot[1]+art.getHeight()/3;swipe[2]=Math.round(125*a.getResources().getDisplayMetrics().density);});
    long mdown=SystemClock.uptimeMillis();sendPointerSync(android.view.MotionEvent.obtain(mdown,mdown,android.view.MotionEvent.ACTION_DOWN,swipe[0],swipe[1],0));
    for(int i=1;i<=6;i++){SystemClock.sleep(35);sendPointerSync(android.view.MotionEvent.obtain(mdown,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_MOVE,swipe[0],swipe[1]+swipe[2]*i/6,0));}
    sendPointerSync(android.view.MotionEvent.obtain(mdown,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_UP,swipe[0],swipe[1]+swipe[2],0));
    SystemClock.sleep(520);
    mainCheck(()->{check(Boolean.FALSE.equals(field(a,"watching"))&&((android.view.View)field(a,"mini")).isShown()&&local[0].getPlayWhenReady(),"drag minimizes with playback ongoing");});
    SystemClock.sleep(250);
    var miniShot=getUiAutomation().takeScreenshot();
    if(miniShot!=null)try(var output=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"music-mini-1.0.24.png"))){miniShot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}
    mainCheck(()->invoke(a,"openMini",new Class<?>[]{}));
    SystemClock.sleep(380);
    mainCheck(()->{check(Boolean.TRUE.equals(field(a,"watching"))&&((android.view.View)field(a,"watch")).getParent()==field(a,"scene"),"mini reopens overlay");var top=(android.view.ViewGroup)((android.view.ViewGroup)field(a,"albumArtwork")).getChildAt(0);top.getChildAt(0).performClick();});
    SystemClock.sleep(420);
    mainCheck(()->{check(Boolean.FALSE.equals(field(a,"watching"))&&((android.view.View)field(a,"mini")).isShown()&&local[0].getPlayWhenReady(),"X minimizes without pausing");});
   }finally{mainCheck(()->{PlaybackService.player=null;PlaybackService.title="";PlaybackService.artist="";invoke(a,"setObservedPlayer",new Class<?>[]{androidx.media3.common.Player.class},(Object)null);if(local[0]!=null)local[0].release();put(a,"changedPlayback",false);});}
   mainCheck(()->{
    var player=(android.view.View)field(a,"albumArtwork");
    invoke(a,"displayWatch",new Class<?>[]{boolean.class},false);
    check(!player.isShown(),"album player minimizes");
   });
   MusicAlbums.remove(c,album.id(),songs.get(1).id());check(MusicAlbums.find(c,album.id()).tracks().size()==2,"remove track");
   check(MusicAlbums.rename(c,album.id(),album.name()+" renamed"),"rename");
   result.putString("stream","PASS: single track ALL/ONE actual looping, OFF ended and blocked no restart, fresh metadata after stop and stale in-flight exclusion for all video types; music fullscreen rotation, same player, captions/lyrics, album tabs, gestures and Shorts regressions");
  }finally{MusicAlbums.delete(c,album.id());for(var extra:extraAlbums)MusicAlbums.delete(c,extra.id());runOnMainSync(a::finish);}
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
 private static String qaChannel(int i){return String.format(java.util.Locale.ROOT,"UC%022d",i);}
 private static org.json.JSONObject newPipeRow(int service,String url,String name)throws Exception{
  return new org.json.JSONObject().put("service_id",service).put("url",url).put("name",name);
 }
 private boolean clickUiText(String title,long deadline){
  while(SystemClock.elapsedRealtime()<deadline){
   var root=getUiAutomation().getRootInActiveWindow();
   if(root!=null)for(var n:root.findAccessibilityNodeInfosByText(title)){
    if(n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))return true;
    var parent=n.getParent();if(parent!=null&&parent.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))return true;
   }
   SystemClock.sleep(200);
  }return false;
 }
 private void verifyNewPipeImport(Bundle result)throws Exception{
  Context c=getTargetContext();MainActivity a=(MainActivity)startActivitySync(new Intent().setClass(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  var prefs=c.getSharedPreferences("local_follows",0);
  String saved=prefs.getString("channels",null);java.util.Set<String> alerts=prefs.contains("alert_channels")?new java.util.HashSet<>(prefs.getStringSet("alert_channels",java.util.Set.of())):null;
  boolean oldAlert=prefs.getBoolean("alerts",false),hadAlerts=prefs.contains("alerts");
  BackupPanel[] panel={null};int limit=FollowStore.MAX_CHANNELS;
  try{
   org.json.JSONArray seed=new org.json.JSONArray();
   for(int i=0;i<limit-1;i++)seed.put(new org.json.JSONObject().put("id",qaChannel(i)).put("name","Existing "+i).put("avatar","").put("added",7).put("seen",8));
   org.json.JSONArray rows=new org.json.JSONArray().put(newPipeRow(0,"https://www.youtube.com/channel/"+qaChannel(0),"Do not overwrite"))
    .put(newPipeRow(0,"https://www.youtube.com/channel/"+qaChannel(limit-1),"새 채널 A"))
    .put(newPipeRow(0,"http://m.youtube.com/channel/"+qaChannel(limit)+"/","새 채널 B"))
    .put(newPipeRow(0,"https://www.youtube.com/channel/"+qaChannel(limit-1),"Duplicate"))
    .put(newPipeRow(1,"https://soundcloud.com/fixture","Other service"))
    .put(newPipeRow(0,"https://www.youtube.com.example.test/channel/"+qaChannel(limit+1),"Bad host"))
    .put(newPipeRow(0,"https://www.youtube.com/@fixture","Unresolved handle"));
   byte[] payload=new org.json.JSONObject().put("app_version","0.28.5").put("app_version_int",1010).put("subscriptions",rows).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
   var parsed=NewPipeSubscriptions.decode(payload);
   check(parsed.entries().size()==3&&parsed.duplicates()==1&&parsed.otherServices()==1&&parsed.invalid()==2,"NewPipe dataset counts");
   mainCheck(()->{
    prefs.edit().putString("channels","[]").putStringSet("alert_channels",java.util.Set.of()).remove("alerts").commit();
    org.json.JSONArray bulk=new org.json.JSONArray();for(int i=0;i<limit;i++)bulk.put(newPipeRow(0,"https://www.youtube.com/channel/"+qaChannel(i),"Bulk "+i));
    var large=NewPipeSubscriptions.decode(new org.json.JSONObject().put("subscriptions",bulk).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).preview(FollowStore.all(c)).candidates();
    check(FollowStore.importSubscriptions(c,large)==limit&&FollowStore.all(c).size()==limit,"5000-channel JSON import in one operation");
    check(FollowStore.findByName(c,"Bulk "+(limit-1)).id.equals(qaChannel(limit-1)),"indexed channel lookup");
    var all=FollowStore.all(c).subList(0,225);java.util.Set<String> covered=new java.util.HashSet<>();int cursor=0,groups=0;
    do{var w=FollowBatch.window(all,cursor);check(w.entries().size()<=50,"request group bound");for(var row:w.entries())check(covered.add(row.id),"no skipped or repeated channel");cursor=w.next();groups++;}while(cursor!=0);
    check(covered.size()==225&&groups==5,"all channels covered in bounded groups");
    check(FollowBatch.key(all).equals(FollowBatch.key(FollowStore.all(c).subList(0,225))),"stable subscription group key");
    try{FollowFeed.latest(all);throw new AssertionError("unbounded feed accepted");}catch(java.io.IOException expected){}
    var p1=new FollowFeed.Post("abc123XYZ_1","one","c",1,false);var p2=new FollowFeed.Post("abc123XYZ_2","two","c",2,false);
    check(FollowBatch.merge(java.util.List.of(p1),java.util.List.of(p1,p2)).get(0).id.equals(p2.id)&&FollowBatch.merge(java.util.List.of(p1),java.util.List.of(p1,p2)).size()==2,"merge recent feed groups");
    prefs.edit().putString("channels",seed.toString()).putStringSet("alert_channels",java.util.Set.of(qaChannel(0))).remove("alerts").commit();
    var preview=parsed.preview(FollowStore.all(c));
    check(preview.candidates().size()==2&&preview.duplicates()==2&&preview.remaining()==1,"capacity minus one + duplicate + two new boundary");
    try{FollowStore.importSubscriptions(c,preview.candidates());throw new AssertionError("overflow accepted");}catch(java.io.IOException expected){}
    check(FollowStore.all(c).size()==limit-1,"overflow no write");
    var before=UserDataBackup.capture(a);
    check(FollowStore.importSubscriptions(c,java.util.List.of(preview.candidates().get(0)))==1,"selected channel imported");
    check(FollowStore.importSubscriptions(c,java.util.List.of(preview.candidates().get(0)))==0,"idempotent reimport");
    check(FollowStore.all(c).size()==limit&&FollowStore.all(c).get(0).name.equals("Existing 0")&&FollowStore.all(c).get(0).seen==8,"existing fields preserved");
    check(FollowStore.selectedIds(c).equals(java.util.Set.of(qaChannel(0))),"new alerts off, original alert kept");
    var after=UserDataBackup.capture(a);
    check(after.channels()==limit&&after.data().getJSONArray("albums").toString().equals(before.data().getJSONArray("albums").toString())&&after.data().getJSONObject("recommendation").toString().equals(before.data().getJSONObject("recommendation").toString()),"other backup groups unchanged");
    check(UserDataBackup.decode(after.bytes()).channels()==limit,"full backup at expanded limit");
    try{NewPipeSubscriptions.decode(after.bytes());throw new AssertionError("whole backup accepted as NewPipe");}catch(org.json.JSONException expected){}
    // Reset to one free slot for the actual overflow selection UI.
    prefs.edit().putString("channels",seed.toString()).commit();
    invoke(a,"openSettings",new Class<?>[]{});
    invoke(a,"showUserDataBackup",new Class<?>[]{});
   });
   check(clickUiText(UiText.t(R.string.backup_options),SystemClock.elapsedRealtime()+5000),"backup options");
   check(clickUiText(UiText.t(R.string.newpipe_import),SystemClock.elapsedRealtime()+5000),"NewPipe item launches picker");
   boolean picker=false;long stop=SystemClock.elapsedRealtime()+6000;
   while(SystemClock.elapsedRealtime()<stop){
    var root=getUiAutomation().getRootInActiveWindow();
    if(root!=null&&root.getPackageName()!=null&&root.getPackageName().toString().toLowerCase(java.util.Locale.ROOT).contains("documentsui")){picker=true;break;}
    SystemClock.sleep(200);
   }
   check(picker,"actual Android document picker opened");
   getUiAutomation().executeShellCommand("input keyevent 4").close();
   check(await(()->a.hasWindowFocus(),6000),"returned from picker");
   java.io.File doc=new java.io.File(c.getCacheDir(),"qa-newpipe-"+System.nanoTime()+".json");java.nio.file.Files.write(doc.toPath(),payload);
   mainCheck(()->{panel[0]=new BackupPanel(a);check(panel[0].result(BackupPanel.NEWPIPE,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(doc))),"document result");});
   check(clickUiText("새 채널 B · "+qaChannel(limit),SystemClock.elapsedRealtime()+6000),"choose intended overflow row");
   check(clickUiText(a.getString(R.string.newpipe_add_count,1),SystemClock.elapsedRealtime()+5000),"confirm one selected channel");
   check(await(()->FollowStore.has(c,qaChannel(limit))&&!FollowStore.has(c,qaChannel(limit-1))&&FollowStore.all(c).size()==limit,10000),"only explicitly chosen new channel imported");
   check(await(()->{try{return field(panel[0],"applying")==null;}catch(Exception e){return false;}},6000),"import progress finished");
   mainCheck(()->{
    var channels=FollowStore.all(c);check(channels.size()==limit,"expanded collection");
    java.util.Set<String> chosen=new java.util.HashSet<>();
    long start=SystemClock.elapsedRealtime();
    android.widget.LinearLayout pickerUi=FollowChannelPicker.build(a,channels,chosen,null);
    var search=(android.widget.EditText)pickerUi.getChildAt(0);var list=(android.widget.ListView)pickerUi.getChildAt(1);
    check(list.getAdapter().getCount()==limit&&list.getChildCount()<100,"large list virtualized");
    search.setText("Existing "+(limit-2));check(list.getAdapter().getCount()==1,"search all 5000 channels");
    var row=list.getAdapter().getView(0,null,list);list.performItemClick(row,0,0);
    check(chosen.contains(qaChannel(limit-2)),"large list selection");
    result.putString("largePickerMillis",Long.toString(SystemClock.elapsedRealtime()-start));
    invoke(a,"openFollows",new Class<?>[]{boolean.class},false);
    ExploreCache ec=(ExploreCache)invoke(a,"exploreCache",new Class<?>[]{});
    var window=ec.followWindow();check(window!=null&&window.total()==limit&&window.entries().size()<=50,"actual screen loads one bounded group only");
    check(findText(a.getWindow().getDecorView(),a.getString(R.string.follow_all_channels,limit))!=null,"all channels menu visible");
   });
   check(await(()->{var next=findText(a.getWindow().getDecorView(),UiText.t(R.string.follow_next_batch));return next!=null&&next.isEnabled();},15000),"next batch control ready");
   int[] expectedNext={0};
   mainCheck(()->{
    ExploreCache ec=(ExploreCache)invoke(a,"exploreCache",new Class<?>[]{});
    expectedNext[0]=ec.followWindow().next();
    check(findText(a.getWindow().getDecorView(),UiText.t(R.string.follow_next_batch)).performClick(),"actual next group button");
    check(ec.followWindow().start()==expectedNext[0]&&ec.followWindow().entries().size()<=50,"next group advances with bounded request count");
   });
   // The combined album + subscription payload can exceed the old independent 4 MiB ceiling.
   org.json.JSONObject mixed=new org.json.JSONObject(UserDataBackup.capture(a).data().toString());
   org.json.JSONArray tracks=new org.json.JSONArray();
   for(int i=0;i<10000;i++){
    String id=String.format(java.util.Locale.ROOT,"T%010d",i);
    tracks.put(new org.json.JSONObject().put("id",id).put("title","테스트 곡 "+i).put("artist","테스트 가수")
     .put("art","https://i.ytimg.com/vi/"+id+"/default.jpg?x="+"x".repeat(300)).put("seconds",123));
   }
   mixed.put("albums",new org.json.JSONArray().put(new org.json.JSONObject().put("id","mixed_fixture").put("name","Combined fixture").put("tracks",tracks)));
   var combined=UserDataBackup.decode(mixed.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
   byte[] mixedBytes=combined.bytes();check(mixedBytes.length>4*1024*1024&&mixedBytes.length<=UserDataBackup.MAX_BYTES&&combined.channels()==limit&&combined.tracks()==10000,"large combined library exceeds old cap but fits new cap");
   try{UserDataBackup.decode(new byte[UserDataBackup.MAX_BYTES+1]);throw new AssertionError("oversize accepted");}catch(org.json.JSONException expected){check("size".equals(expected.getMessage()),"clear oversize error");}
   var loop=(java.net.Inet4Address)java.net.InetAddress.getByAddress(new byte[]{127,0,0,1});
   try(var server=new BackupLan(loop,mixedBytes)){
    String[] parts=server.code().split(":");var pool=java.util.concurrent.Executors.newSingleThreadExecutor();
    try{
     var job=pool.submit(server::send);var endpoint=new BackupLan.Address(loop,Integer.parseInt(parts[1]),java.util.Base64.getUrlDecoder().decode(parts[2]));
     check(java.util.Arrays.equals(mixedBytes,BackupLan.receive(endpoint,new java.net.Socket()))&&job.get(10,java.util.concurrent.TimeUnit.SECONDS),"large encrypted transfer matches producer limit");
    }finally{pool.shutdownNow();}
   }
   result.putString("stream","PASS: 5000-channel JSON import, 225-channel batch coverage, 5000-channel virtualized/searchable picker and bounded next-group feed; actual Android NewPipe file picker and selected overflow import; duplicate/other-service/invalid counts; large-library boundary, 5000-channel + 10000-track combined backup, large encrypted transfer; no overwrite, alerts/history/albums unchanged, repeat idempotent");
  }finally{mainCheck(()->{
   if(panel[0]!=null)panel[0].destroy();
   var e=prefs.edit();if(saved==null)e.remove("channels");else e.putString("channels",saved);
   if(alerts==null)e.remove("alert_channels");else e.putStringSet("alert_channels",alerts);
   if(hadAlerts)e.putBoolean("alerts",oldAlert);else e.remove("alerts");e.commit();a.finish();
  });}
 }

 private void verifyBackup(Bundle result)throws Exception{
  Context c=getTargetContext();
  MainActivity a=(MainActivity)startActivitySync(new Intent().setClass(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  UserDataBackup.Backup[] before={null},snapshot={null};
  try{
   mainCheck(()->{
    before[0]=UserDataBackup.capture(a);
    InterestProfile.setEnabled(a.getPreferences(0),true);
    InterestProfile.note(a.getPreferences(0),InterestProfile.SEARCH,java.util.List.of("테스트 검색"),4);
    InterestProfile.note(a.getPreferences(0),InterestProfile.MUSIC_ARTIST,java.util.List.of("테스트 아티스트"),3);
    InterestProfile.rememberId(a.getPreferences(0),"abc123XYZ_1");
    String cid="UC"+ "A".repeat(22);
    FollowStore.add(a,cid,"테스트 구독","https://yt3.ggpht.com/fixture");
    MusicAlbums.create(a,"백업 검증 앨범",new MusicAlbums.Track("abc123XYZ_1","테스트 곡","가수","https://i.ytimg.com/vi/abc123XYZ_1/default.jpg",12));
    a.getPreferences(0).edit().putString("qa_private_not_export","not-for-backup").commit();
    snapshot[0]=UserDataBackup.capture(a);
    check(snapshot[0].personalized(),"recommendation consent");
    check(!snapshot[0].data().toString().contains("not-for-backup"),"no unrelated prefs");
    check(snapshot[0].tracks()>0&&snapshot[0].channels()>0,"all groups");
    InterestProfile.setEnabled(a.getPreferences(0),false);
    FollowStore.remove(a,cid);
    for(var album:MusicAlbums.all(a))if(album.name().equals("백업 검증 앨범"))MusicAlbums.delete(a,album.id());
    UserDataBackup.restore(a,UserDataBackup.decode(snapshot[0].bytes()));
    check(InterestProfile.enabled(a.getPreferences(0))&&InterestProfile.ranked(a.getPreferences(0),InterestProfile.SEARCH).contains("테스트 검색"),"restored algorithm");
    check(FollowStore.has(a,cid),"restored subscriptions");
    check(MusicAlbums.all(a).stream().anyMatch(x->x.name().equals("백업 검증 앨범")&&x.tracks().get(0).id().equals("abc123XYZ_1")),"restored ordered album");
    check("not-for-backup".equals(a.getPreferences(0).getString("qa_private_not_export","")),"unrelated data preserved");
    invoke(a,"openSettings",new Class<?>[]{});
    check(findText(a.getWindow().getDecorView(),UiText.t(R.string.backup_title))!=null,"real settings entry");
   });
   // Exercise the production document-result path with an isolated fixture URI.
   java.io.File doc=new java.io.File(c.getCacheDir(),"qa-user-backup-"+System.nanoTime()+".json");
   BackupPanel[] panel={null};
   mainCheck(()->{panel[0]=new BackupPanel(a);check(panel[0].result(BackupPanel.EXPORT,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(doc))),"export result handled");});
   check(await(()->doc.isFile()&&doc.length()>0,6000),"file export written");
   check(UserDataBackup.decode(java.nio.file.Files.readAllBytes(doc.toPath())).tracks()==snapshot[0].tracks(),"file export roundtrip");
   mainCheck(()->{check(panel[0].result(BackupPanel.IMPORT,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(doc))),"import result handled");});
   long dialogEnd=SystemClock.elapsedRealtime()+6000;boolean dialog=false;
   while(SystemClock.elapsedRealtime()<dialogEnd){
    var root=getUiAutomation().getRootInActiveWindow();
    if(root!=null&&!root.findAccessibilityNodeInfosByText(UiText.t(R.string.backup_replace)).isEmpty()){dialog=true;break;}
    SystemClock.sleep(200);
   }
   check(dialog,"import confirmation shown before changing data");
   getUiAutomation().executeShellCommand("input keyevent 4").close();
   mainCheck(()->{
    InterestProfile.setEnabled(a.getPreferences(0),false);
    check(panel[0].result(BackupPanel.IMPORT,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(doc))),"second import");
   });
   long acceptEnd=SystemClock.elapsedRealtime()+6000;boolean clicked=false;
   while(SystemClock.elapsedRealtime()<acceptEnd){
    var root=getUiAutomation().getRootInActiveWindow();
    if(root!=null)for(var node:root.findAccessibilityNodeInfosByText(UiText.t(R.string.backup_replace))){
     if(node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)){clicked=true;break;}
    }
    if(clicked)break;SystemClock.sleep(200);
   }
   check(clicked&&await(()->InterestProfile.enabled(a.getPreferences(0)),6000),"confirmed import restores actual preferences");
   check(await(()->{try{return field(panel[0],"applying")==null;}catch(Exception e){return false;}},6000),"restoration work completed");
   mainCheck(()->panel[0].destroy());
   byte[] bytes=snapshot[0].bytes();
   try{UserDataBackup.decode("{\"version\":2}".getBytes(java.nio.charset.StandardCharsets.UTF_8));throw new AssertionError("invalid backup accepted");}catch(org.json.JSONException expected){}
   try{UserDataBackup.read(new java.io.ByteArrayInputStream(new byte[5]),4);throw new AssertionError("oversized backup accepted");}catch(java.io.IOException expected){}
   var ip=(java.net.Inet4Address)java.net.InetAddress.getByAddress(new byte[]{127,0,0,1});
   try(var server=new BackupLan(ip,bytes)){
    String code=server.code();String[] parts=code.split(":");
    check(BackupPanel.decodeQr(BackupPanel.qr(code)).equals(code),"exact QR payload");
    int port=Integer.parseInt(parts[1]);byte[] key=java.util.Base64.getUrlDecoder().decode(parts[2]);
    var peer=(java.net.Inet4Address)java.net.InetAddress.getByName("192.168.1.254");var local=(java.net.Inet4Address)java.net.InetAddress.getByName("192.168.1.2");var other=(java.net.Inet4Address)java.net.InetAddress.getByName("192.168.2.2");check(BackupLan.sameSubnet(local,peer,24)&&!BackupLan.sameSubnet(local,other,24),"same subnet only");
    check(BackupLan.parse("192.168.1.2:"+parts[1]+":"+parts[2]).port()==port,"private endpoint");
    try{BackupLan.parse("8.8.8.8:"+parts[1]+":"+parts[2]);throw new AssertionError("public endpoint accepted");}catch(java.io.IOException expected){}
    var executor=java.util.concurrent.Executors.newSingleThreadExecutor();
    try{
     var pending=executor.submit(server::send);
     byte[] wrong=key.clone();wrong[0]^=1;
     try{BackupLan.receive(new BackupLan.Address(ip,port,wrong),new java.net.Socket());throw new AssertionError("wrong key accepted");}catch(java.io.IOException expected){}
     check(java.util.Arrays.equals(bytes,BackupLan.receive(new BackupLan.Address(ip,port,key),new java.net.Socket())),"authenticated actual socket transfer");
     check(pending.get(10,java.util.concurrent.TimeUnit.SECONDS),"authenticated recipient acknowledgement");
     try{BackupLan.receive(new BackupLan.Address(ip,port,key),new java.net.Socket());throw new AssertionError("second transfer accepted");}catch(java.io.IOException expected){}
    }finally{executor.shutdownNow();}
   }
   result.putString("stream","PASS: 3-group backup/restore, private fields excluded, UI entry, document path + confirmation, malformed/oversize rejection, QR roundtrip, authenticated encrypted loopback, wrong-key and one-shot checks");
  }finally{mainCheck(()->{if(before[0]!=null)UserDataBackup.restore(a,before[0]);a.getPreferences(0).edit().remove("qa_private_not_export").apply();a.finish();});}
 }

 @Override public void onStart(){
  Bundle result=new Bundle();
  try{
   if(pinFixture){BackupPinProbe.run();result.putString("stream","PASS: PIN pairing, encryption, approval, wrong PIN, denial, one-use, attempts and subnet scope");finish(Activity.RESULT_OK,result);return;}
   if(libraryFixture){LibraryManagerProbe.run(this,result);finish(Activity.RESULT_OK,result);return;}
   if(newPipeFixture){verifyNewPipeImport(result);finish(Activity.RESULT_OK,result);return;}
   if(backupFixture){verifyBackup(result);finish(Activity.RESULT_OK,result);return;}
   if(ota){verifyOta(result);finish(Activity.RESULT_OK,result);return;}
   if(albumUiFixture){verifyAlbumUi(result);finish(Activity.RESULT_OK,result);return;}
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
  }catch(Throwable failure){java.io.StringWriter trace=new java.io.StringWriter();failure.printStackTrace(new java.io.PrintWriter(trace));result.putString("stream","\nFAIL "+trace+"\n");finish(Activity.RESULT_CANCELED,result);}
 }
}
