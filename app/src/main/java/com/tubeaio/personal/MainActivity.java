package com.tubeaio.personal;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import androidx.media3.ui.PlayerView;
import androidx.media3.common.Player;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.localization.*;
import org.schabi.newpipe.extractor.stream.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

@androidx.media3.common.util.UnstableApi
public class MainActivity extends Activity {
 private static final int HOME=0, SHORTS=1, MUSIC=2, LIBRARY=3;
 private final int bg=0xff0f0f0f, panel=0xff252525, ink=0xfff8f8f8, muted=0xffaaaaaa, accent=0xffff4157;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final StreamWarmup streamWarmup=new StreamWarmup(); private final ExecutorService playbackIO=Executors.newFixedThreadPool(2), preloadIO=Executors.newSingleThreadExecutor(); private Future<?> playbackJob,preloadJob;
 private final ExecutorService mediaWarmIO=Executors.newSingleThreadExecutor();
 private final ExecutorService firstShortIO=Executors.newSingleThreadExecutor();
 private String firstShortTarget;
 private long firstShortAttempt;
 private long warmSeries=-1;
 private String warmTarget;
 private boolean resumeWasPlaying;
 private final ExecutorService io=Executors.newSingleThreadExecutor(), social=Executors.newSingleThreadExecutor(), images=Executors.newFixedThreadPool(3);
 private final ExecutorService downloadIO=Executors.newSingleThreadExecutor();
 private final ExecutorService avatarIO=Executors.newSingleThreadExecutor();
 private final WeakHashMap<ImageView,String> missingAvatars=new WeakHashMap<>();
 private final LruCache<String,String> avatarUrls=new LruCache<>(150);
 private final Set<String> avatarLookups=new HashSet<>();
 private long lastAvatarScan;
 private final LinkedHashMap<String,DownloadRow> downloadRows=new LinkedHashMap<>();
 private boolean downloadsPage,downloadQueryPending;
 private boolean likedLibrary,likedLibraryDirty;
 private long lastDownloadRefresh;
 private final LruCache<String,Bitmap> thumbs=new LruCache<String,Bitmap>(8192){
  @Override protected int sizeOf(String k,Bitmap v){return Math.max(1,v.getByteCount()/1024);}
 };
 private final LinkedHashMap<String,org.schabi.newpipe.extractor.Page> homePages=new LinkedHashMap<>();
 private final ExecutorService discoveryIO=Executors.newFixedThreadPool(4);
 private final ExecutorService searchIO=Executors.newFixedThreadPool(3);
 private ExploreCache explore;
 private final List<CompletableFuture<?>> startupJobs=new ArrayList<>();
 private long startupDeadline;
 private View drawer; private boolean browsingLive,browsingHype,browsingFollows; private final LinkedHashMap<String,org.schabi.newpipe.extractor.Page> livePages=new LinkedHashMap<>(); private final HashSet<String> liveSeen=new HashSet<>();
 private final List<InfoItem> cachedHome=new ArrayList<>(), cachedShorts=new ArrayList<>();
 private final boolean[] landingLoading=new boolean[3],landingSeeded=new boolean[3],landingPrefetched=new boolean[3];
 private final int[] landingScroll=new int[3];
 private CompletableFuture<List<InfoItem>> publicPopular;
 private long popularRequestedAt;
 private long profileSeries=-1,profilePlayed,profileTick;
 private int profileWeight,recommendationRevision;
 private volatile int recommendationEpoch;
 private final int[] landingRevision=new int[3];
 private final long[] landingFetchedAt=new long[3];
 private final Set<String> sessionPlayed=new HashSet<>();
 private AlertDialog recommendationConsentDialog;
 private long lastLandingAt,landingRequest=-1,leftAt=-1;
 private int landingMode=-1;
 private android.app.Dialog officialPlayer;
 private final ArrayList<Button> tabButtons=new ArrayList<>();
 private LinearLayout root,header,searchBar,topics,nav,feed,results,watch,watchTools,related;
 private ScrollView scroll,watchScroll;
 private final PullRefreshGesture feedPull=new PullRefreshGesture();
 private Runnable refreshAction;
 private long refreshTicket=-1;
 private boolean returnRefresh;
 private boolean returnLanding;
 private boolean pullSettling;
 private long pullAnimationId;
 private void bindRefresh(Runnable action){refreshAction=action;refreshTicket=request;}
 private TextView feedPullHint;
 private long pullRequest;
 private TextView status,now,watchStatus,byline,stats,fullTitle,fullChannel,fullLikes,musicQuality;
 private Button watchFollow,shortFollow; private String playingFollowId; private boolean followFeedDirty; private MiniPlayer mini; private FrameLayout mainContent; private ImageView creatorAvatar,shortAvatar; private final LruCache<String,org.schabi.newpipe.extractor.channel.ChannelInfo> creatorCache=new LruCache<>(12); private boolean channelOpen; private String channelShortOwner; private final LruCache<String,Long> subscriberCache=new LruCache<>(24);
 private EditText query;
 private SearchOverlay searchOverlay;
 private View settingsPage;
 private boolean shortRepeat,shortEndPending;
 private static String[] shortEndLabels(){return new String[]{UiText.t(R.string.ui_repeat_automatically),UiText.t(R.string.ui_automatically_play_next)};}
 private FrameLayout scene,videoFrame,fullOverlay; private View commentSheet; private int sheetHeight; private Button shortComments; private TextView longComments,likePill,commentCount,commentPreview; private ImageView commentPreviewAvatar; private Future<?> commentCountJob; private final ExecutorService counts=Executors.newSingleThreadExecutor(); private LinearLayout shortTop; private FrameLayout shortSignal; private ShortScrubber shortProgress;
 private PlayerView view; private WatchControls watchControls; private CaptionController captions;
 private int tab=HOME,selected,shortIndex=-1,feedY,qualityOverride=-1;
 private int shortQualityMode=VideoModes.SHORT_DEFAULT;
 private int playbackQuality(){return shortPlayback?shortQualityMode:qualityOverride<0?selected:qualityOverride;}
 private boolean watching,full,shortPlayback,playingMusic,musicContext,changedPlayback; private Button audioSwitch, watchDownload,albumAdd;
 private long request=0, series=0;
 private String currentUrl;
 private StreamInfo current; private String audioTrackKey,localizedTitle,localizedCreator;
 private final LruCache<String,String> titleCache=new LruCache<>(80);
 private float touchX,touchY,seekX,seekY,lastSeekX,lastSeekY;
 private boolean shortGesture,shortNavGesture,shortScrubGesture,panCommit,longCandidate,longGesture,longSettling; private ShortPan shortPan;
 private int shortDirection;



 private boolean recoveryNotice,resumed;
 private Runnable pendingPlayback;
 private PlaybackBookmark restoring;

 private long lastSeekTap,seekDownAt;
 private int lastSeekZone;
 private Integer orientationBeforeFull;
 private TextView seekHint, mediaSkipHint;
 private long shortsAutoplayRequest=-1;
 private androidx.media3.common.Player videoObserved;
 private final androidx.media3.common.Player.Listener frameEvent=new androidx.media3.common.Player.Listener(){
  @Override public void onPlaybackStateChanged(int state){
   if(state==androidx.media3.common.Player.STATE_ENDED&&shortPlayback&&changedPlayback&&!shortRepeat){
    shortEndPending=true;
    ui.post(MainActivity.this::advanceEndedShort);
   }
  }
  @Override public void onRenderedFirstFrame(){if(shortPan!=null&&changedPlayback&&shortPlayback)shortPan.frameReady();}
 };
 private void setObservedPlayer(androidx.media3.common.Player p){
  if(videoObserved==p)return;
  if(videoObserved!=null)videoObserved.removeListener(frameEvent);
  videoObserved=p;view.setPlayer(p);
  if(p!=null)p.addListener(frameEvent);
 }
 private final Runnable monitor=new Runnable(){public void run(){
  setObservedPlayer(PlaybackService.player);
  watchControls.update(PlaybackService.player,PlaybackService.live,PlaybackService.qualityLabel());
  updateRelatedHandle();
  if(shortQuality!=null&&shortTop.getVisibility()==View.VISIBLE)setIfChanged(shortQuality,PlaybackService.qualityLabel());
  if(resumed&&downloadsPage&&!watching&&tab==LIBRARY&&SystemClock.elapsedRealtime()-lastDownloadRefresh>=1000)refreshDownloads();
  if(resumed&&settingsPage==null&&drawer==null&&searchOverlay==null&&commentSheet==null&&SystemClock.elapsedRealtime()-lastAvatarScan>=800){
   lastAvatarScan=SystemClock.elapsedRealtime();loadVisibleAvatars();
  }
  if(captions!=null){
   if(albumPlayerMode())captions.hideOverlay();
   else{
   PlaybackBookmark active=PlaybackService.active();
   String shown=PlaybackBookmark.publicUrl(currentUrl,shortPlayback,musicContext);
   boolean same=active!=null&&Objects.equals(active.url(),shown);
   captions.update(current,same&&resumed&&watching&&changedPlayback&&!playingMusic&&!PlaybackService.live&&commentSheet==null&&settingsPage==null&&drawer==null&&searchOverlay==null&&!shortGesture&&!shortPan.isSettling()&&!longGesture&&!longSettling,shortPlayback,full,watchControls.visible());
   }
  }
  if(PlaybackService.player!=null){
   observeInterest();
   updateMini();
   if(full&&shortPlayback){
    var p=PlaybackService.player;
    shortProgress.update(p.getCurrentPosition(),p.getDuration(),changedPlayback&&p.isCurrentMediaItemSeekable()&&!PlaybackService.live);
   }
   syncRecoveryStatus();
   advanceEndedShort();
   extendPlayingShorts();
   if(changedPlayback){
    setIfChanged(now,PlaybackService.title);
   }
  } else {
   mini.setVisibility(View.GONE);
  }
  updateAlbumArtwork();
  boolean showQuality=watching&&changedPlayback&&PlaybackService.player!=null&&PlaybackService.musicMode;
  musicQuality.setVisibility(showQuality?View.VISIBLE:View.GONE);
  if(showQuality){
   String format=PlaybackService.musicFormat();
   setIfChanged(musicQuality,UiText.t(R.string.ui_audio_quality_auto_best)+(format.isEmpty()?UiText.t(R.string.ui_checking):format));
  }
  ui.postDelayed(this,500);
 }};
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  Extractor.init();
  PlaybackService.registerControls(this);
  ContentLocale.use(android.content.res.Resources.getSystem().getConfiguration().getLocales().get(0));
  selected=getPreferences(0).getInt("video_quality_mode",VideoModes.ADAPTIVE)==VideoModes.HIGHEST?VideoModes.HIGHEST:VideoModes.ADAPTIVE;
  shortQualityMode=getPreferences(0).getInt("short_quality_mode",VideoModes.SHORT_DEFAULT);
  if(shortQualityMode!=VideoModes.SHORT_AUTO&&shortQualityMode<144)shortQualityMode=VideoModes.SHORT_DEFAULT;
  shortRepeat=getPreferences(0).getBoolean("short_repeat",true);
  getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
  root=column();root.setBackgroundColor(bg);root.setPadding(0,0,0,0);
  root.setFocusableInTouchMode(true);
  scene=new FrameLayout(this);scene.setBackgroundColor(bg);
  scene.addView(root,new FrameLayout.LayoutParams(-1,-1));
  setContentView(scene);
  if(Build.VERSION.SDK_INT>=35)scene.setOnApplyWindowInsetsListener((v,insets)->{
   boolean compact=isInPictureInPictureMode();
   var safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   // Keep the nav area reserved while Android animates in or out of fullscreen.
   if(!hideNavigation()){
    safe=android.graphics.Insets.max(safe,insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()));
   }
   v.setPadding(compact?0:safe.left,compact?0:safe.top,compact?0:safe.right,compact?0:safe.bottom);
   return insets;
  });
  header=row();header.setPadding(dp(8),0,dp(8),0);
  header.addView(topIcon(NavIcon.MENU,UiText.t(R.string.ui_explore),this::explore),new LinearLayout.LayoutParams(dp(48),dp(48)));
  TextView brand=label("Tube AIO",22,ink);brand.setTypeface(null,Typeface.BOLD);brand.setPadding(dp(5),0,0,0);
  brand.setGravity(Gravity.CENTER_VERTICAL);header.addView(brand,new LinearLayout.LayoutParams(0,dp(52),1));
  alertBell=topIcon(NavIcon.BELL,UiText.t(R.string.channel_alert_title),this::openChannelAlerts);
  header.addView(alertBell,new LinearLayout.LayoutParams(dp(48),dp(48)));
  header.addView(topIcon(NavIcon.SEARCH,UiText.t(R.string.ui_search),this::openSearch),new LinearLayout.LayoutParams(dp(48),dp(48)));
  root.addView(header);
  searchBar=row();searchBar.setPadding(dp(12),0,dp(12),dp(3));
  query=new EditText(this);
  query.setSingleLine(true);query.setTextColor(ink);query.setHintTextColor(muted);query.setTextSize(15);
  query.setHint(UiText.t(R.string.ui_search_hint));query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
  query.setBackground(shape(panel,20));query.setPadding(dp(15),0,dp(15),0);
  searchBar.addView(query,new LinearLayout.LayoutParams(0,dp(42),1));button(searchBar,UiText.t(R.string.ui_go),this::submitSearch,false);
  query.setFocusable(false);query.setCursorVisible(false);query.setOnClickListener(v->openSearch());
  query.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_SEARCH||(e!=null&&e.getKeyCode()==KeyEvent.KEYCODE_ENTER&&e.getAction()==KeyEvent.ACTION_UP)){submitSearch();return true;}return false;});
  root.addView(searchBar);

  feed=column();
  HorizontalScrollView chipScroll=new HorizontalScrollView(this);chipScroll.setHorizontalScrollBarEnabled(false);
  topics=row();topics.setPadding(dp(9),dp(5),dp(9),dp(5));chipScroll.addView(topics);feed.addView(chipScroll);
  status=label("",14,muted);status.setPadding(dp(14),dp(5),dp(14),dp(8));feed.addView(status);
  scroll=new ScrollView(this);scroll.setFillViewport(true);
  results=column();scroll.addView(results);
  scroll.setOnScrollChangeListener((v,x,y,ox,oy)->{
   if(watching||y<=oy)return;
   if(tailAt(results)!=null)considerTail(results,false);
   else if(tab==SHORTS&&!channelOpen&&nearEnd(scroll))extendShortsGrid();
  });
  feed.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  mainContent=new FrameLayout(this);
  root.addView(mainContent,new LinearLayout.LayoutParams(-1,0,1));
  mainContent.addView(feed,new FrameLayout.LayoutParams(-1,-1));
  feedPullHint=label("",13,ink);feedPullHint.setGravity(Gravity.CENTER);
  feedPullHint.setPadding(dp(15),dp(6),dp(15),dp(6));feedPullHint.setBackground(shape(panel,18));
  feedPullHint.setElevation(dp(4));feedPullHint.setVisibility(View.GONE);
  feedPullHint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  mainContent.addView(feedPullHint,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));

  watch=column();
  videoFrame=new FrameLayout(this);videoFrame.setBackgroundColor(Color.BLACK);
  view=new PlayerView(this);
  view.setUseController(false);view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
  view.setOnClickListener(v->{if(watching&&commentSheet==null){if(shortPlayback)toggleShort();else watchControls.tap();}});
  videoFrame.addView(view,new FrameLayout.LayoutParams(-1,-1));
  buildAlbumArtwork();
  captions=new CaptionController(this,videoFrame);
  watchControls=new WatchControls(videoFrame,this::pauseAndShowList,()->setFull(!full),this::showAudioOptions,()->jumpLong(-1),()->jumpLong(1),this::retryPlayback,this::openSearch,this::showCaptions,this::showVideoQuality,this::showSpeedMenu);
  watchControls.bindSocial(this::toggleLocalLike,this::toggleFullscreenFollow,this::shareVideo,this::showComments,this::addCurrentToAlbum);
  seekHint=label("",22,ink);seekHint.setGravity(Gravity.CENTER);seekHint.setBackground(shape(0xbb141414,22));
  FrameLayout.LayoutParams hintLayout=new FrameLayout.LayoutParams(dp(100),dp(52),Gravity.CENTER);
  videoFrame.addView(seekHint,hintLayout);seekHint.setVisibility(View.GONE);
  mediaSkipHint=label("",16,ink);
  mediaSkipHint.setGravity(Gravity.CENTER);
  mediaSkipHint.setCompoundDrawablePadding(dp(7));
  mediaSkipHint.setPadding(dp(14),dp(10),dp(14),dp(10));
  mediaSkipHint.setBackground(shape(0xe0202020,18));
  mediaSkipHint.setElevation(dp(6));mediaSkipHint.setVisibility(View.GONE);
  mediaSkipHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  videoFrame.addView(mediaSkipHint,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
  makeFullOverlay();
  shortPan=new ShortPan(videoFrame,view,fullOverlay,new ShortPan.Feed(){
   public boolean bind(int direction,ImageView picture,TextView title){return bindShortPreview(direction,picture,title);}
   public void open(int direction){panCommit=true;try{jumpShort(direction);}finally{panCommit=false;}}
  });
  makeShortTop();
  initSpeedAndRelated();
  watch.addView(videoFrame,new LinearLayout.LayoutParams(-1,dp(210)));
  watchScroll=new ScrollView(this);watchTools=column();watchTools.setPadding(dp(14),dp(8),dp(14),dp(18));watchScroll.addView(watchTools);
  watch.addView(watchScroll,new LinearLayout.LayoutParams(-1,0,1));
  now=label("",19,ink);now.setTypeface(null,Typeface.BOLD);watchTools.addView(now);now.setOnClickListener(v->showDetails());
  LinearLayout meta=row();meta.setPadding(0,dp(4),0,dp(6));watchTools.addView(meta);
  stats=label("",13,muted);stats.setMaxLines(1);stats.setEllipsize(TextUtils.TruncateAt.END);
  meta.addView(stats,new LinearLayout.LayoutParams(0,dp(29),1));
  TextView details=label(UiText.t(R.string.ui_more),13,ink);details.setTypeface(null,Typeface.BOLD);details.setGravity(Gravity.CENTER);
  details.setPadding(dp(10),0,dp(1),0);details.setOnClickListener(v->showDetails());
  meta.addView(details,new LinearLayout.LayoutParams(-2,dp(40)));longDetailsButton=details;
  inlineDetails=column();inlineDetails.setVisibility(View.GONE);watchTools.addView(inlineDetails,new LinearLayout.LayoutParams(-1,-2));
  byline=label("",15,ink);byline.setPadding(0,dp(3),0,dp(3));creatorAvatar=creatorRow(watchTools,byline,false);
  byline.setOnClickListener(v->openCreator());
  HorizontalScrollView actionScroll=new HorizontalScrollView(this);actionScroll.setHorizontalScrollBarEnabled(false);
  watchTools.addView(actionScroll,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout actions=row();actions.setPadding(0,dp(7),0,dp(7));actionScroll.addView(actions);
  likePill=label("—",13,ink);styleWatchPill(likePill,NavIcon.LIKE);actions.addView(likePill,pillSize());
  likePill.setContentDescription(UiText.t(R.string.ui_public_like_count));
  likePill.setOnClickListener(v->toggleLocalLike());
  watchAction(actions,UiText.t(R.string.ui_share_19143),NavIcon.SHARE,this::shareVideo);
  watchDownload=watchAction(actions,UiText.t(R.string.ui_download),NavIcon.DOWNLOAD,this::download);
  watchAction(actions,"PIP",NavIcon.PICTURE_IN_PICTURE,this::pip);
  audioSwitch=watchAction(actions,UiText.t(R.string.ui_audio_only),NavIcon.AUDIO,this::toggleMusicPlayback);audioSwitch.setVisibility(View.GONE);
  albumAdd=watchAction(actions,UiText.t(R.string.album_add),NavIcon.ADD_ALBUM,this::addCurrentToAlbum);albumAdd.setVisibility(View.GONE);
  makeCommentCard();
  musicQuality=label("",14,ink);musicQuality.setPadding(0,dp(8),0,dp(6));
  musicQuality.setVisibility(View.GONE);watchTools.addView(musicQuality);
  watchStatus=label("",13,muted);watchTools.addView(watchStatus);
  related=column();watchTools.addView(related);
  watchScroll.setOnScrollChangeListener((v,x,y,ox,oy)->{if(watching&&y>oy)considerTail(related,false);});
  watch.setBackgroundColor(bg);mainContent.addView(watch,new FrameLayout.LayoutParams(-1,-1));
  watch.setVisibility(View.GONE);

  mini=new MiniPlayer(this,this::openMini,this::openMiniQueue,this::toggleMini,this::stopPlaybackAndReturn,this::loadThumbnail);
  root.addView(mini,new LinearLayout.LayoutParams(-1,-2));mini.setVisibility(View.GONE);
  nav=row();nav.setBackgroundColor(0xff161616);root.addView(nav);
  for(String name:Arrays.asList(UiText.t(R.string.ui_home),UiText.t(R.string.ui_shorts_e9096),UiText.t(R.string.ui_music_9dc3a),UiText.t(R.string.ui_library))){
   int target=tabButtons.size();Button b=button(nav,name,()->{if(target==SHORTS)tapShortsTab();else selectTab(target);},true);b.setGravity(Gravity.CENTER);b.setTextSize(11);b.setCompoundDrawablePadding(dp(0));tabButtons.add(b);
  }
  refreshNav();root.requestFocus();
  FollowJob.schedule(this); updateAlertBell();
  ui.post(monitor);
  boolean returning=PlaybackService.RETURN_TO_PLAYER.equals(getIntent().getAction());
  if(state==null&&!returning&&handleIntent(getIntent()))return;
  if(!InterestProfile.decided(getPreferences(0)))LandingSnapshot.clear(this);
  cachedHome.addAll(LandingSnapshot.read(this,HOME));
  cachedShorts.addAll(LandingSnapshot.read(this,SHORTS));
  musicCache.addAll(LandingSnapshot.read(this,MUSIC));
  selectTab(HOME);
  // A launcher start is always Home. A saved position is not a request to play.
  // Only an explicit media-notification action may reopen the player.
  if(returning)restoreFromCheckpoint();
  else if(PlaybackService.active()==null)PlaybackBookmark.clear(this);
  // Keep the system splash while the first pages prepare. Never block the UI thread.
  if(state==null&&!returning){
   fetchLanding(HOME,false);
   landingPrefetched[SHORTS]=true;fetchLanding(SHORTS,false);
   landingPrefetched[MUSIC]=true;fetchLanding(MUSIC,false);
   preloadExplore();
   holdStartup();
  }
  ui.postDelayed(this::preloadOtherLandings,900);
  ui.post(this::prepareFirstShort);
 }
 private ExploreCache exploreCache(){
  if(explore==null)explore=new ExploreCache(this);
  return explore;
 }
 private List<String> defaultLiveTerms(){
  return Arrays.asList(UiText.t(R.string.ui_24_hour_live),UiText.t(R.string.ui_live_news),"lofi hip hop radio live",UiText.t(R.string.ui_live_gaming_streams));
 }
 private void preloadExplore(){
  ExploreCache cache=exploreCache();
  var live=cache.live(defaultLiveTerms(),true);
  startupJobs.add(live);
  live.thenAccept(data->{if(data!=null)ui.post(()->warmMenuThumbnails(data.items()));});
  for(int key:new int[]{ExploreCache.GAME,ExploreCache.FILM,ExploreCache.PODCAST}){
   String term=key==ExploreCache.GAME?UiText.t(R.string.ui_gaming):key==ExploreCache.FILM?UiText.t(R.string.ui_movie_trailers):UiText.t(R.string.ui_korean_podcasts);
   var job=cache.browse(key,term);startupJobs.add(job);
   job.thenAccept(data->{if(data!=null)ui.post(()->warmMenuThumbnails(data.items()));});
  }
  var hype=cache.hype(ContentLocale.current(),false);startupJobs.add(hype);
  hype.thenAccept(data->{if(data!=null)ui.post(()->{if(!isDestroyed())for(int i=0;i<Math.min(3,data.rows.size());i++)loadThumbnail(new ImageView(this),data.rows.get(i).art());});});
  var follows=cache.follows(FollowStore.all(this),false);startupJobs.add(follows);
  follows.thenAccept(data->{if(data!=null)ui.post(()->{if(!isDestroyed())for(int i=0;i<Math.min(3,data.size());i++)loadThumbnail(new ImageView(this),data.get(i).art());});});
 }
 private void warmMenuThumbnails(List<InfoItem> items){
  if(isDestroyed()||isFinishing())return;
  for(int i=0;i<Math.min(3,items.size());i++)loadThumbnail(new ImageView(this),thumb(items.get(i).getThumbnails()));
 }
 private void holdStartup(){
  startupDeadline=SystemClock.elapsedRealtime()+6500;
  long ticket=request;
  if(Build.VERSION.SDK_INT>=31){
   getSplashScreen().setOnExitAnimationListener(splash->{
    if(isDestroyed()||isFinishing()){splash.remove();return;}
    StartupProgress bar=new StartupProgress(this);
    FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(dp(140),dp(4),Gravity.CENTER);
    splash.addView(bar,params);
    View icon=splash.getIconView();
    Runnable place=()->{
     float bottom=splash.getHeight()/2f+dp(76);
     if(icon!=null&&icon.getHeight()>0){
      int[] a=new int[2],b=new int[2];icon.getLocationOnScreen(a);splash.getLocationOnScreen(b);
      bottom=a[1]-b[1]+icon.getHeight();
     }
     bar.setTranslationY(bottom-splash.getHeight()/2f+dp(20));
    };
    splash.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->place.run());
    splash.post(place);
    splash.setClickable(true);splash.setOnTouchListener((v,e)->true);
    animateStartup(bar,ticket,splash::remove);
   });
  }else{
   FrameLayout cover=new FrameLayout(this);cover.setBackgroundColor(0xff303030);cover.setClickable(true);cover.setElevation(dp(32));
   ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.app_icon);
   cover.addView(icon,new FrameLayout.LayoutParams(dp(152),dp(152),Gravity.CENTER));
   StartupProgress bar=new StartupProgress(this);
   cover.addView(bar,new FrameLayout.LayoutParams(dp(140),dp(4),Gravity.CENTER));bar.setTranslationY(dp(96));
   scene.addView(cover,new FrameLayout.LayoutParams(-1,-1));
   animateStartup(bar,ticket,()->scene.removeView(cover));
  }
 }
 private void animateStartup(StartupProgress bar,long ticket,Runnable release){
  long started=SystemClock.elapsedRealtime();
  final int total=3+startupJobs.size();
  ui.post(new Runnable(){
   float shown=.02f;long completeAt=-1;
   @Override public void run(){
    if(isDestroyed()||isFinishing()){release.run();return;}
    long now=SystemClock.elapsedRealtime();
    int completed=0;
    for(int mode=HOME;mode<=MUSIC;mode++)if(!landingLoading[mode])completed++;
    for(var job:startupJobs)if(job.isDone())completed++;
    boolean done=completed>=total,expired=now>=startupDeadline||!valid(ticket);
    if((done||expired)&&completeAt<0){
     completeAt=now;
     android.util.Log.d("TubeStartup","preloads complete="+done+" finished="+completed+"/"+total+" deadline="+expired);
    }
    float actual=completed/(float)total;
    float elapsed=Math.min(1,(now-started)/6500f);
    float target=completeAt>=0?1:Math.min(.96f,actual+(1-actual)*elapsed*.35f);
    shown=Math.min(target,shown+Math.max(.012f,(target-shown)*.24f));
    bar.fraction(shown);
    if(completeAt>=0&&shown>=.999f&&now-completeAt>=120){
     bar.fraction(1);startupJobs.clear();ui.postDelayed(release,100);return;
    }
    ui.postDelayed(this,32);
   }
  });
 }
 private void prepareFirstShort(){
  if(isDestroyed()||isFinishing()||watching||!resumed||cachedShorts.isEmpty())return;
  var p=PlaybackService.player;
  if(PlaybackPriority.urgent()||p!=null&&p.getPlayWhenReady())return;
  String url=cachedShorts.get(0).getUrl();
  if(url==null||url.isBlank())return;
  long now=SystemClock.elapsedRealtime();
  if(url.equals(firstShortTarget)&&now-firstShortAttempt<240000)return;
  firstShortTarget=url;firstShortAttempt=now;
  final int quality=shortQualityMode;final long epoch=PlayerBytes.epoch();
  firstShortIO.submit(()->{
   try{
    StreamInfo info=streamWarmup.get(url);
    android.util.Log.d("TubeTiming","first Shorts metadata prepared");
    if(epoch!=PlayerBytes.epoch()||PlaybackPriority.urgent()||Thread.currentThread().isInterrupted())return;
    var source=PlaybackSelection.choose(info,false,false,null,quality,true);
    if(source==null||source.liveUrl()!=null)return;
    PlayerBytes.warm(getApplicationContext(),source.audio(),epoch);
    PlayerBytes.warm(getApplicationContext(),source.video(),epoch);
    var video=PlaybackSelection.videoChoice(info,quality,true).video();
    if(video!=null&&video.getIndexStart()>=0&&video.getIndexEnd()>=video.getIndexStart()&&video.getIndexEnd()-video.getIndexStart()<256*1024)
     PlayerBytes.warmRange(getApplicationContext(),source.video(),video.getIndexStart(),video.getIndexEnd()-video.getIndexStart()+1,epoch);
    android.util.Log.d("TubeTiming","first Shorts prefix warmup attempted");
   }catch(Exception ignored){}
  });
 }
 private List<InfoItem> landingItems(int mode){return mode==HOME?cachedHome:mode==SHORTS?cachedShorts:musicCache;}
 private boolean activeLanding(int mode){return tab==mode&&landingMode==mode&&valid(landingRequest);}
 private void preloadOtherLandings(){
  if(isDestroyed()||isFinishing())return;
  for(int mode=HOME;mode<=MUSIC;mode++)if(mode!=tab&&landingItems(mode).isEmpty()&&!landingLoading[mode]&&!landingPrefetched[mode]){
   landingPrefetched[mode]=true;
   fetchLanding(mode,false);
   // Do not queue every tab at once ahead of user-triggered searches.
   ui.postDelayed(this::preloadOtherLandings,2500);return;
  }
 }
 private void seedLanding(int mode,List<? extends InfoItem> candidates){
  if(isDestroyed()||!landingLoading[mode]||!landingItems(mode).isEmpty())return;
  List<InfoItem> list=landingItems(mode);
  Set<String> seen=mode==MUSIC?new HashSet<>():recentPlayedIds();
  for(InfoItem item:candidates)if(seen.add(videoKey(item))){list.add(item);if(list.size()>=16)break;}
  if(list.isEmpty())return;
  landingSeeded[mode]=true;LandingSnapshot.save(this,mode,list);
  if(mode==SHORTS)prepareFirstShort();
  if(activeLanding(mode)&&!watching)presentLanding(mode);
 }
 private void finishLanding(int mode,List<InfoItem> fresh){
  if(isDestroyed())return;
  landingLoading[mode]=false;
  List<InfoItem> list=landingItems(mode);
  if(mode!=MUSIC){Set<String> excluded=recentPlayedIds();list.removeIf(x->excluded.contains(videoKey(x)));fresh=new ArrayList<>(fresh);fresh.removeIf(x->excluded.contains(videoKey(x)));}
  if(!fresh.isEmpty()){
   if(!landingSeeded[mode])list.clear();
   Set<String> seen=videoKeys(list);
   for(InfoItem item:fresh)if(seen.add(videoKey(item)))list.add(item);
   LandingSnapshot.save(this,mode,list);
  }
  landingSeeded[mode]=false;
  if(mode==SHORTS)prepareFirstShort();
  if(activeLanding(mode)&&!watching){
   if(list.isEmpty()){
    results.removeAllViews();
    failed(landingRequest,UiText.t(R.string.ui_couldn_t_load_the_list),()->loadLanding(false));
   }else presentLanding(mode);
  }
 }
 private void presentLanding(int mode){
  if(!activeLanding(mode)||watching)return;
  int y=results.getChildCount()>0?Math.max(landingScroll[mode],scroll.getScrollY()):landingScroll[mode];
  results.removeAllViews();feedY=y;
  if(mode==HOME)showHomeList(landingRequest);
  else if(mode==MUSIC)showMusic();
  else landingResult(mode,new ArrayList<>(cachedShorts));
  if(!watching)scroll.post(()->{if(activeLanding(mode)&&!watching)scroll.scrollTo(0,y);});
 }
 private void landingPlaceholder(int mode){
  // Keep an unobtrusive card skeleton rather than an empty black page.
  if(results.getChildCount()!=0)return;
  status.setText("");
  if(mode==MUSIC){
   for(int i=0;i<7;i++){
    LinearLayout line=row();line.setPadding(dp(14),dp(6),dp(12),dp(6));results.addView(line,new LinearLayout.LayoutParams(-1,dp(71)));
    View art=new View(this);art.setBackground(shape(0xff232629,5));line.addView(art,new LinearLayout.LayoutParams(dp(55),dp(55)));
    LinearLayout text=column();text.setPadding(dp(12),0,dp(20),0);line.addView(text,new LinearLayout.LayoutParams(0,-2,1));
    View name=new View(this);name.setBackground(shape(0xff24272a,4));text.addView(name,new LinearLayout.LayoutParams(-1,dp(12)));
    View sub=new View(this);sub.setBackground(shape(0xff1e2125,4));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(96),dp(9));p.topMargin=dp(7);text.addView(sub,p);
    line.addView(new View(this),new LinearLayout.LayoutParams(dp(44),dp(44)));
   }
   return;
  }
  int n=FeedLayout.columns(getResources().getConfiguration().screenWidthDp);
  for(int r=0;r<2;r++){
   LinearLayout line=row();line.setPadding(dp(12),dp(10),dp(12),dp(10));results.addView(line);
   for(int i=0;i<n;i++){
    LinearLayout card=column();LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,-2,1);slot.setMargins(dp(4),0,dp(4),0);line.addView(card,slot);
    View art=new View(this);art.setBackground(shape(0xff202020,10));card.addView(art,new LinearLayout.LayoutParams(-1,dp(Math.min(230,Math.max(90,(getResources().getConfiguration().screenWidthDp/n-32)*9/16)))));
    View title=new View(this);title.setBackground(shape(0xff252525,6));LinearLayout.LayoutParams t=new LinearLayout.LayoutParams(-1,dp(12));t.topMargin=dp(12);card.addView(title,t);
   }
  }
 }
 private static void setIfChanged(TextView view,String text){if(!TextUtils.equals(view.getText(),text))view.setText(text);}
 private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);return t;}
 private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private Button button(LinearLayout parent,String text,Runnable r,boolean equal){
  Button b=new Button(this);b.setText(text);b.setTextColor(ink);b.setTextSize(14);b.setAllCaps(false);
  b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(11),0,dp(11),0);
  b.setStateListAnimator(null);setIconRipple(b,equal?0xff161616:panel,equal?0:12);b.setOnClickListener(v->r.run());
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(equal?0:-2,dp(equal?55:38),equal?1:0);
  if(!equal)lp.setMargins(dp(4),dp(3),dp(4),dp(3));parent.addView(b,lp);return b;
 }
 private void setIconRipple(View control,int color,int radius){
  control.setBackground(new android.graphics.drawable.RippleDrawable(
      android.content.res.ColorStateList.valueOf(0x25ffffff),shape(color,radius),shape(Color.WHITE,radius)));
 }
 private ImageButton topIcon(int kind,String description,Runnable action){
  ImageButton button=new ImageButton(this);button.setContentDescription(description);
  button.setScaleType(ImageView.ScaleType.FIT_CENTER);button.setPadding(dp(12),dp(12),dp(12),dp(12));
  button.setImageDrawable(new NavIcon(kind,ink));setIconRipple(button,Color.TRANSPARENT,24);
  button.setOnClickListener(v->action.run());return button;
 }
 private LinearLayout.LayoutParams pillSize(){
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(42));p.rightMargin=dp(7);return p;
 }
 private void styleWatchPill(TextView b,int kind){
  b.setGravity(Gravity.CENTER);b.setTextSize(13);b.setTextColor(ink);b.setSingleLine(true);
  b.setPadding(dp(12),0,dp(12),0);b.setCompoundDrawablePadding(dp(6));
  NavIcon icon=new NavIcon(kind,ink);icon.setBounds(0,0,dp(18),dp(18));b.setCompoundDrawables(icon,null,null,null);
  b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));setIconRipple(b,0xff292929,21);
 }
 private Button watchAction(LinearLayout bar,String title,int kind,Runnable action){
  Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);
  b.setMinimumHeight(0);b.setMinHeight(0);b.setStateListAnimator(null);styleWatchPill(b,kind);
  b.setOnClickListener(v->action.run());bar.addView(b,pillSize());return b;
 }
 private void makeCommentCard(){
  LinearLayout card=column();card.setPadding(dp(13),dp(10),dp(13),dp(10));setIconRipple(card,0xff222222,15);
  card.setFocusable(true);card.setOnClickListener(v->showComments());watchTools.addView(card,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout top=row();card.addView(top);longComments=label(UiText.t(R.string.ui_comments_3ae2d),15,ink);longComments.setTypeface(null,Typeface.BOLD);top.addView(longComments);
  commentCount=label("",13,muted);commentCount.setPadding(dp(7),0,0,0);top.addView(commentCount,new LinearLayout.LayoutParams(0,-2,1));
  TextView chevron=label("›",23,muted);chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);top.addView(chevron);
  LinearLayout next=row();next.setPadding(0,dp(6),0,0);card.addView(next);
  commentPreviewAvatar=avatar(25);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(25),dp(25));p.rightMargin=dp(8);
  next.addView(commentPreviewAvatar,p);commentPreviewAvatar.setVisibility(View.GONE);
  commentPreview=label(UiText.t(R.string.ui_view_comments),13,muted);commentPreview.setMaxLines(2);commentPreview.setEllipsize(TextUtils.TruncateAt.END);
  next.addView(commentPreview,new LinearLayout.LayoutParams(0,-2,1));
 }
 private void shareVideo(){
  if(current==null)return;
  String link=SharePanel.publicLink(current.getId(),shortPlayback,musicContext);
  if(!link.isEmpty())SharePanel.show(this,link,displayTitle(current),this::restorePlaybackBars);
 }
 private void updateMini(){
  var p=PlaybackService.player;
  boolean show=!watching&&!isInPictureInPictureMode()&&p!=null&&p.getMediaItemCount()>0&&!PlaybackService.title.isEmpty();
  mini.setVisibility(show?View.VISIBLE:View.GONE);
  if(show){
   mini.content(PlaybackService.title,PlaybackService.artist,PlaybackService.artwork);
   mini.status(p,PlaybackService.live);
  }
 }
 private void openMini(){
  if(PlaybackService.player==null)return;
  if(current==null){
   PlaybackBookmark active=PlaybackService.active();
   if(active!=null)restore(active);
   return;
  }
  if(shortPlayback)full=true;
  displayWatch(true);
  if(current==null){changedPlayback=true;watchStatus.setText("");}
 }
 private void toggleMini(){
  var p=PlaybackService.player;if(p==null)return;
  if(p.getPlayerError()!=null){retryPlayback();return;}
  if(p.getPlaybackState()==androidx.media3.common.Player.STATE_ENDED){p.seekTo(0);p.play();}
  else if(p.getPlayWhenReady())p.pause();else p.play();
  updateMini();
 }
 private void openMiniQueue(){
  if(musicContext){if(!watching)openMini();if(albumPlayerMode())openAlbumQueue();return;}
  if(PlaybackService.player==null)return;
  List<String> labels=new ArrayList<>();
  List<InfoItem> picks=new ArrayList<>();
  labels.add(PlaybackService.title);
  if(shortPlayback&&shortQueue!=null&&shortIndex>=0){
   for(int i=shortIndex+1;i<shortQueue.size()&&picks.size()<12;i++)picks.add(shortQueue.get(i));
  }else if(current!=null){
   for(InfoItem next:current.getRelatedItems()){
    if(next instanceof StreamInfoItem&&!sameVideo(next.getUrl(),currentUrl))picks.add(next);
    if(picks.size()>=12)break;
   }
  }
  for(InfoItem pick:picks)labels.add(pick.getName());
  PanelUi.menu(this,shortPlayback?UiText.t(R.string.ui_queue):UiText.t(R.string.ui_now_playing_up_next),labels.toArray(new String[0]),0,n->{
   if(n==0){openMini();return;}
   InfoItem pick=picks.get(n-1);
   if(shortPlayback&&shortQueue!=null&&shortQueue.contains(pick)){
    open(pick.getUrl(),false,shortQueue,shortQueue.indexOf(pick));
   }else open(pick.getUrl(),musicContext,null,-1);
  },this::restorePlaybackBars);
 }
 void discardPlaybackMetadata(String url){if(url!=null)streamWarmup.invalidate(url);}
 private void stopPlaybackAndReturn(){
  discardPlaybackMetadata(currentUrl);
  boolean wasWatching=watching;
  ++series;
  if(playbackJob!=null)playbackJob.cancel(true);
  if(preloadJob!=null)preloadJob.cancel(false);
  PlayerBytes.cancel();changedPlayback=false;shortEndPending=false;swipeWhenMoreArrives=false;
  current=null;localizedTitle=null;audioTrackKey=null;shortQueue=null;shortIndex=-1;shortPlayback=false;clearLongQueue();
  pendingPlayback=null;restoring=null;currentUrl=null;
  PlaybackService.clearPlayback(this);
  stopService(new Intent(this,PlaybackService.class));
  if(wasWatching&&results.getChildCount()==0)selectTab(HOME);else displayWatch(false);
  mini.setVisibility(View.GONE);
 }
 private void hideKeyboard(){if(searchOverlay!=null){closeSearch();return;}getSystemService(InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(),0);query.clearFocus();}
 private void displayWatch(boolean yes){
  if(!yes&&watching)discardPlaybackMetadata(currentUrl);
  if(!yes&&watching&&returnRefresh){
   refreshTicket=request;
   if(returnLanding)landingRequest=request;
   returnRefresh=false;returnLanding=false;
  }
  if(yes&&!watching)feedY=scroll.getScrollY();
  watching=yes;
  if(!relatedAllowed())resetRelatedPanel();
  if(!yes||isInPictureInPictureMode())cancelSpeedHold();
  if(!yes){musicPanelClosing=false;closeAlbumSheet(false);hideMediaSkipHint();resetLongMotion();closeComments(false);if(shortPan!=null)shortPan.reset();}
  if(!yes&&full)setFull(false);
  boolean pip=isInPictureInPictureMode();
  boolean musicPanel=albumPlayerMode();
  boolean openingMusic=musicPanel&&watch.getParent()!=scene;
  placeMusicPanel(musicPanel);
  boolean chrome=!pip&&!full;
  updateOrientation(yes&&full&&!shortPlayback&&!pip);
  fullOverlay.setVisibility(yes&&full&&shortPlayback&&!pip&&commentSheet==null?View.VISIBLE:View.GONE);
  shortTop.setVisibility(fullOverlay.getVisibility());
  if(fullOverlay.getVisibility()!=View.VISIBLE){hideShortSignal();shortProgress.cancel();}
  restorePlaybackBars();
  header.setVisibility(chrome?View.VISIBLE:View.GONE);
  searchBar.setVisibility(chrome&&(!yes||musicPanel)&&tab!=LIBRARY&&!channelOpen?View.VISIBLE:View.GONE);
  topics.setVisibility(channelOpen?View.GONE:View.VISIBLE);
  nav.setVisibility((chrome||yes&&full&&shortPlayback&&!pip)&&commentSheet==null?View.VISIBLE:View.GONE);
  refreshNav();
  feed.setVisibility((!yes||musicPanel)&&chrome?View.VISIBLE:View.GONE);
  watch.setVisibility(yes?View.VISIBLE:View.GONE);
  watchScroll.setVisibility(chrome&&!musicPanel&&commentSheet==null?View.VISIBLE:View.GONE);
  updateMini();
  watchControls.configure(yes&&!pip&&!shortPlayback&&commentSheet==null&&!albumPlayerMode(),full);
  updateFullscreenActions();updateAlbumArtwork();layoutAlbumPlayer();
  sizeVideo();
  if(openingMusic)animateMusicOpen();
  if(!yes){
   scroll.post(()->scroll.scrollTo(0,feedY));
   if(likedLibrary&&likedLibraryDirty&&tab==LIBRARY){
    likedLibraryDirty=false;long ticket=request;
    ui.post(()->{if(valid(ticket)&&!watching&&likedLibrary&&tab==LIBRARY)libraryPage(2);});
   }
   if(followFeedDirty&&browsingFollows){
    followFeedDirty=false;
    long ticket=request;
    ui.post(()->{if(valid(ticket)&&!watching&&browsingFollows)openFollows();});
   }
  }
 }
 private boolean musicPanelClosing,musicDragCandidate,musicDragging;
 private int musicGestureAxis=MusicPanelGesture.NONE;
 private float musicDragX,musicDragY;
 private void placeMusicPanel(boolean show){
  boolean inScene=watch.getParent()==scene;
  if(show==inScene)return;
  watch.animate().cancel();watch.setTranslationY(0);watch.setScaleX(1);watch.setScaleY(1);
  musicPanelClosing=false;musicDragCandidate=false;musicDragging=false;musicGestureAxis=MusicPanelGesture.NONE;
  if(watch.getParent() instanceof ViewGroup parent)parent.removeView(watch);
  if(show){watch.setElevation(dp(12));watch.setClickable(true);scene.addView(watch,new FrameLayout.LayoutParams(-1,-1));}
  else{watch.setElevation(0);watch.setClickable(false);mainContent.addView(watch,new FrameLayout.LayoutParams(-1,-1));}
 }
 private void animateMusicOpen(){
  watch.animate().cancel();watch.setTranslationY(Math.max(dp(200),scene.getHeight()));
  watch.animate().translationY(0).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
 }
 private void minimizeMusicPlayer(){
  if(!albumPlayerMode()){displayWatch(false);return;}
  if(musicPanelClosing)return;
  closeAlbumSheet(false);musicPanelClosing=true;musicDragCandidate=false;musicDragging=false;musicGestureAxis=MusicPanelGesture.NONE;
  watch.animate().cancel();
  watch.animate().translationY(Math.max(dp(200),scene.getHeight())).setDuration(230)
   .setInterpolator(new android.view.animation.AccelerateInterpolator(1.15f)).withEndAction(()->{
    if(musicPanelClosing){musicPanelClosing=false;displayWatch(false);}
   }).start();
 }
 private boolean musicPanelDrag(MotionEvent e){
  if(!albumPlayerMode()||albumSheet!=null)return false;
  if(musicPanelClosing)return true;
  int action=e.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN){
   musicDragCandidate=false;musicDragging=false;musicGestureAxis=MusicPanelGesture.NONE;
   Rect seek=new Rect(),bounds=new Rect();
   int x=(int)e.getRawX(),y=(int)e.getRawY();
   // Let the timeline consume its own horizontal dragging, and the album sheet
   // consume scrolling. Everywhere else, deliberate swipes may switch tracks.
   if((albumSeek.isShown()&&albumSeek.getGlobalVisibleRect(seek)&&seek.contains(x,y))||(musicFullSeek.isShown()&&musicFullSeek.getGlobalVisibleRect(seek)&&seek.contains(x,y)))return false;
   if(!watch.getGlobalVisibleRect(bounds)||!bounds.contains(x,y))return false;
   musicDragCandidate=true;musicDragX=e.getRawX();musicDragY=e.getRawY();
   return false;
  }
  if(!musicDragCandidate)return false;
  float dy=e.getRawY()-musicDragY,dx=e.getRawX()-musicDragX;
  if(action==MotionEvent.ACTION_MOVE){
   if(musicGestureAxis==MusicPanelGesture.NONE){
    musicGestureAxis=MusicPanelGesture.lock(dx,dy,true,dp(22),dp(15));
    if(musicGestureAxis!=MusicPanelGesture.NONE){
     musicDragging=true;watch.animate().cancel();
     MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
    }
   }
   if(musicGestureAxis==MusicPanelGesture.VERTICAL){watch.setTranslationY(!full?Math.max(0,dy):0);return true;}
   if(musicGestureAxis==MusicPanelGesture.HORIZONTAL){
    watch.setTranslationY(0);
    albumArtwork.setTranslationX(Math.signum(dx)*Math.min(dp(24),Math.abs(dx)*.15f));return true;
   }
  }
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
   int axis=musicGestureAxis;boolean drag=musicDragging;musicDragCandidate=false;musicDragging=false;musicGestureAxis=MusicPanelGesture.NONE;
   if(drag){
    albumArtwork.setTranslationX(0);
    if(axis==MusicPanelGesture.HORIZONTAL){
     if(action==MotionEvent.ACTION_UP){
      int direction=MusicPanelGesture.trackDelta(dx,dy,scene.getWidth(),dp(72),dp(110));
      if(direction!=0)jumpLong(direction);
     }
    }else{
     int vertical=action==MotionEvent.ACTION_UP?MusicPanelGesture.verticalDelta(dx,dy,dp(70)):0;
     if(vertical<0&&!full){watch.setTranslationY(0);setMusicFullscreen(true);}
     else if(vertical>0&&full){watch.setTranslationY(0);setMusicFullscreen(false);}
     else if(vertical>0)minimizeMusicPlayer();
     else watch.animate().translationY(0).setDuration(180).start();
    }
    return true;
   }
  }
  return false;
 }
 private void setMusicFullscreen(boolean yes){
  if(!albumPlayerMode()||yes==full)return;
  closeAlbumSheet(false);musicFullscreenChrome=false;
  watch.animate().cancel();watch.setTranslationY(0);setFull(yes);
 }
 private void flipMusicFullscreenChrome(){
  if(!albumPlayerMode()||!full)return;
  musicFullscreenChrome=!musicFullscreenChrome;layoutAlbumPlayer();positionMusicLyrics();
 }
 private void makeFullOverlay(){
  fullOverlay=new FrameLayout(this);
  videoFrame.addView(fullOverlay,new FrameLayout.LayoutParams(-1,-1));
  fullOverlay.setVisibility(View.GONE);
  LinearLayout bottom=column();
  bottom.setPadding(dp(12),dp(24),dp(12),dp(12));
  bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xe8000000}));
  FrameLayout.LayoutParams bottomParams=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
  fullOverlay.addView(bottom,bottomParams);
  fullTitle=label("",17,ink);fullTitle.setTypeface(null,Typeface.BOLD);fullTitle.setMaxLines(2);fullTitle.setEllipsize(TextUtils.TruncateAt.END);bottom.addView(fullTitle);
  fullTitle.setOnClickListener(v->showDetails());
  fullChannel=label("",14,ink);fullChannel.setMaxLines(1);shortAvatar=creatorRow(bottom,fullChannel,true);
  bottom.setPadding(dp(12),dp(24),dp(68),dp(29));
  LinearLayout right=column();right.setGravity(Gravity.CENTER_HORIZONTAL);
  FrameLayout.LayoutParams rightParams=new FrameLayout.LayoutParams(dp(68),-2,Gravity.RIGHT|Gravity.BOTTOM);
  rightParams.bottomMargin=dp(89);rightParams.rightMargin=dp(5);
  fullOverlay.addView(right,rightParams);
  ImageButton downloadIcon=new ImageButton(this);
  downloadIcon.setBackgroundColor(Color.TRANSPARENT);downloadIcon.setPadding(dp(15),dp(15),dp(15),dp(15));
  downloadIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);downloadIcon.setImageDrawable(new NavIcon(NavIcon.DOWNLOAD,Color.WHITE));
  downloadIcon.setContentDescription(UiText.t(R.string.ui_download));downloadIcon.setOnClickListener(v->download());
  right.addView(downloadIcon,new LinearLayout.LayoutParams(dp(55),dp(55)));
  fullLikes=label("—",13,ink);styleRailItem(fullLikes,RailIcon.HEART);
  fullLikes.setOnClickListener(v->toggleLocalLike());
  right.addView(fullLikes,new LinearLayout.LayoutParams(dp(55),dp(55)));
  shortComments=sideButton(right,"—",UiText.t(R.string.ui_view_comments),RailIcon.COMMENT,this::showComments);
   sideButton(right,UiText.t(R.string.ui_share_19143),UiText.t(R.string.ui_share_short),RailIcon.SHARE,this::shareVideo);
  shortProgress=new ShortScrubber(this,accent,this::seekShortAt);
  fullOverlay.addView(shortProgress,new FrameLayout.LayoutParams(-1,dp(60),Gravity.BOTTOM));
 }
 private void seekShortAt(long at){
  var player=PlaybackService.player;
  if(!watching||!full||!shortPlayback||current==null||!changedPlayback||player==null
      ||PlaybackService.live||!player.isCurrentMediaItemSeekable()||player.getDuration()<=0)return;
  shortEndPending=false;
  player.seekTo(Math.max(0,Math.min(player.getDuration()-1,at)));
  android.util.Log.d("TubeTiming","short seek "+at+" ms");
 }
 private final Runnable fadeShortSignal=()->shortSignal.animate().alpha(0).setDuration(180)
     .withEndAction(()->shortSignal.setVisibility(View.INVISIBLE)).start();
 private TextView shortQuality;
 private boolean detailsSheet,fullscreenComments;
 private boolean channelDetailsSheet;
 private boolean detailsTouch,detailsDragging,detailsHeaderScroll,detailsHandle;
 private float detailsDownX,detailsLastY,detailsTravel,detailsOffset;
 private ScrollView detailsScroll;
 private void resetDetailsDrag(){
  if(commentSheet!=null){commentSheet.animate().cancel();commentSheet.animate().setUpdateListener(null);commentSheet.setTranslationY(0);}
  detailsTouch=detailsDragging=detailsHeaderScroll=detailsHandle=false;detailsTravel=detailsOffset=0;detailsScroll=null;
 }
 private void moveDetails(float offset){
  if(commentSheet==null)return;
  detailsOffset=Math.max(0,Math.min(sheetHeight,offset));
  commentSheet.setTranslationY(detailsOffset);
  if(!channelDetailsSheet)updateSheetVideoSpace();
 }
 private void updateSheetVideoSpace(){
  int space=Math.max(0,sheetHeight-Math.round(commentSheet.getTranslationY()));
  watch.setPadding(0,0,0,fullscreenComments?0:space);
  if(!full&&!isInPictureInPictureMode()){
   int w=getResources().getConfiguration().screenWidthDp,h=getResources().getConfiguration().screenHeightDp;
   int normal=dp(shortPlayback?Math.min(430,h/2):Math.min(250,Math.min(h/2,w*9/16)));
   int height=Math.max(dp(90),Math.min(normal,scene.getHeight()-space-header.getHeight()));
   if(videoFrame.getLayoutParams().height!=height){videoFrame.getLayoutParams().height=height;videoFrame.requestLayout();}
  }
 }
 private void settleDetails(boolean dismiss){
  View panel=commentSheet;if(panel==null)return;
  detailsTouch=detailsDragging=detailsHeaderScroll=false;
  panel.animate().cancel();
  panel.animate().translationY(dismiss?sheetHeight:0).setDuration(190)
   .setInterpolator(new android.view.animation.DecelerateInterpolator())
   .setUpdateListener(a->{if(commentSheet==panel&&!channelDetailsSheet)updateSheetVideoSpace();})
   .withEndAction(()->{
    if(commentSheet!=panel)return;
    panel.animate().setUpdateListener(null);detailsOffset=0;
    if(dismiss){boolean channelPanel=channelDetailsSheet;closeComments(false);if(!channelPanel)displayWatch(watching);}
    else moveDetails(0);
   }).start();
 }
 private boolean handleDetailsDrag(MotionEvent e){
  if(commentSheet==null)return false;
  int action=e.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN){
   Rect hit=new Rect();detailsTouch=commentSheet.getGlobalVisibleRect(hit)&&hit.contains((int)e.getRawX(),(int)e.getRawY());
   detailsDragging=detailsHeaderScroll=detailsHandle=false;detailsTravel=0;
   detailsDownX=e.getRawX();detailsLastY=e.getRawY();detailsOffset=0;detailsScroll=null;
   if(detailsTouch&&commentSheet instanceof ViewGroup group){
    // The centered grip always owns downward drags, even while the content is scrolled.
    if(group.getChildCount()>0){
     View grip=group.getChildAt(0);Rect gripHit=new Rect();
     if(grip.getGlobalVisibleRect(gripHit)&&gripHit.width()>0){
      gripHit.inset(-dp(24),-dp(14));detailsHandle=gripHit.contains((int)e.getRawX(),(int)e.getRawY());
     }
    }
    for(int i=0;i<group.getChildCount();i++)if(group.getChildAt(i) instanceof ScrollView s){detailsScroll=s;break;}
   }
   return false;
  }
  if(!detailsTouch)return false;
  if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
   boolean consumed=detailsDragging||detailsHeaderScroll;
   if(detailsDragging)settleDetails(false);
   detailsTouch=detailsDragging=detailsHeaderScroll=false;return consumed;
  }
  if(action==MotionEvent.ACTION_UP){
   boolean consumed=detailsDragging||detailsHeaderScroll;
   if(detailsDragging)settleDetails(detailsOffset>=Math.min(sheetHeight*2f/3f,fullscreenComments?dp(42):sheetHeight));
   detailsTouch=detailsDragging=detailsHeaderScroll=false;return consumed;
  }
  if(action!=MotionEvent.ACTION_MOVE)return false;
  float delta=e.getRawY()-detailsLastY;detailsLastY=e.getRawY();
  if(detailsDragging){moveDetails(detailsOffset+delta);return true;}
  if(delta<=0){detailsTravel=0;if(detailsHeaderScroll&&detailsScroll!=null)detailsScroll.scrollBy(0,-Math.round(delta));return detailsHeaderScroll;}
  // The scrolling content gets first refusal. Once it reaches its top,
  // only the remaining downward movement is used to drag the panel.
  if(!detailsHandle&&detailsScroll!=null&&detailsScroll.canScrollVertically(-1)){
   detailsTravel=0;
   Rect r=new Rect();
   if(detailsScroll.getGlobalVisibleRect(r)&&r.contains((int)e.getRawX(),(int)e.getRawY())&&!detailsHeaderScroll)return false;
   if(!detailsHeaderScroll){
    MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();detailsHeaderScroll=true;
   }
   int before=detailsScroll.getScrollY();detailsScroll.scrollBy(0,-Math.round(delta));delta=Math.max(0,delta-before);
   if(delta==0)return true;
  }
  detailsTravel+=delta;
  if(detailsTravel<dp(10)||detailsTravel<Math.abs(e.getRawX()-detailsDownX)*.8f)return detailsHeaderScroll;
  if(!detailsHeaderScroll){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();}
  commentSheet.animate().cancel();commentSheet.animate().setUpdateListener(null);
  detailsDragging=true;moveDetails(detailsTravel);return true;
 }
 private LinearLayout inlineDetails;
 private TextView longDetailsButton;
 private boolean inlineExpanded;
 private void resetInlineDetails(){
  inlineExpanded=false;inlineDetails.animate().cancel();inlineDetails.removeAllViews();inlineDetails.setVisibility(View.GONE);
  longDetailsButton.setText(UiText.t(R.string.ui_more));
 }
 private void makeShortTop(){
  shortTop=row();shortTop.setPadding(dp(4),0,dp(4),0);
  shortTop.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xcf000000,0x26000000}));
  videoFrame.addView(shortTop,new FrameLayout.LayoutParams(-1,dp(54),Gravity.TOP));
  shortTop.setVisibility(View.GONE);shortTop.setElevation(dp(2));
  shortAction(NavIcon.BACK,UiText.t(R.string.ui_back),this::pauseAndShowList);
  TextView name=label("Shorts",21,ink);name.setTypeface(null,Typeface.BOLD);
  name.setPadding(dp(7),0,0,0);
  shortTop.addView(name,new LinearLayout.LayoutParams(0,-2,1));
  shortAction(NavIcon.SEARCH,UiText.t(R.string.ui_search),this::openSearch);
  shortAction(NavIcon.CAPTIONS,UiText.t(R.string.cc_title),this::showCaptions);
  shortAction(NavIcon.SPEED,UiText.t(R.string.playback_speed),this::showSpeedMenu);
  shortQuality=label("",13,ink);shortQuality.setSingleLine(true);shortQuality.setGravity(Gravity.CENTER);
  shortQuality.setMinWidth(dp(48));shortQuality.setContentDescription(UiText.t(R.string.playback_quality));
  shortQuality.setOnClickListener(v->showVideoQuality());
  shortTop.addView(shortQuality,new LinearLayout.LayoutParams(-2,dp(48)));
  shortSignal=new FrameLayout(this);
  shortSignal.setBackground(shape(0xa6000000,32));shortSignal.setForegroundGravity(Gravity.FILL);
  shortSignal.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  videoFrame.addView(shortSignal,new FrameLayout.LayoutParams(dp(64),dp(64),Gravity.CENTER));
  shortSignal.setVisibility(View.INVISIBLE);shortSignal.setElevation(dp(1));
 }
 private void shortAction(int icon,String description,Runnable action){
  ImageButton b=new ImageButton(this);
  android.util.TypedValue selectable=new android.util.TypedValue();
  getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,selectable,true);
  if(selectable.resourceId!=0)b.setBackgroundResource(selectable.resourceId);else b.setBackgroundColor(Color.TRANSPARENT);
  b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setScaleType(ImageView.ScaleType.FIT_CENTER);
  b.setImageDrawable(new NavIcon(icon,ink));b.setContentDescription(description);
  b.setOnClickListener(v->action.run());
  shortTop.addView(b,new LinearLayout.LayoutParams(dp(48),dp(48)));
 }
 private void hideShortSignal(){
  ui.removeCallbacks(fadeShortSignal);shortSignal.animate().cancel();shortSignal.setVisibility(View.INVISIBLE);
 }
 private void toggleShort(){
  if(PlaybackService.player==null||PlaybackService.player.getPlayerError()!=null){retryPlayback();return;}
  if(!changedPlayback)return;
  var player=PlaybackService.player;
  boolean ended=player.getPlaybackState()==androidx.media3.common.Player.STATE_ENDED;
  if(ended){shortEndPending=false;player.seekTo(0);}
  boolean paused=!ended&&player.getPlayWhenReady();
  if(paused)PlaybackService.player.pause();else PlaybackService.player.play();
  hideShortSignal();shortSignal.setForeground(new android.graphics.drawable.InsetDrawable(new NavIcon(paused?NavIcon.PAUSE:NavIcon.PLAY,ink),dp(17)));
  shortSignal.setAlpha(1);shortSignal.setVisibility(View.VISIBLE);
  ui.postDelayed(fadeShortSignal,450);
 }
 private void pauseAndShowList(){
  if(PlaybackService.player!=null)PlaybackService.player.pause();
  if(!changedPlayback){
  ++request;++series;
  if(playbackJob!=null)playbackJob.cancel(true);
  }
  lastSeekTap=0;
  if(results.getChildCount()==0)selectTab(HOME);else displayWatch(false);
 }
 private void styleRailItem(TextView button,int iconType){
  button.setGravity(Gravity.CENTER);button.setTextSize(13);button.setTextColor(Color.WHITE);
  button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  button.setShadowLayer(dp(2),0,dp(1),0xc0000000);button.setBackgroundColor(Color.TRANSPARENT);
  RailIcon icon=new RailIcon(iconType);icon.setBounds(0,0,dp(25),dp(25));
  button.setCompoundDrawables(null,icon,null,null);button.setCompoundDrawablePadding(dp(2));
  button.setPadding(0,dp(4),0,0);button.setIncludeFontPadding(false);
 }
 private Button sideButton(LinearLayout parent,String title,String description,int icon,Runnable action){
  Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setContentDescription(description);
  b.setMinimumWidth(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinHeight(0);b.setStateListAnimator(null);
  styleRailItem(b,icon);b.setOnClickListener(v->action.run());
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(55),dp(55));lp.topMargin=dp(6);parent.addView(b,lp);
  return b;
 }
 private String videoDate(StreamInfo i,boolean exact){
  String date=i.getTextualUploadDate();if(date==null)date="";
  if(date.length()>10&&date.charAt(10)=='T')date=date.substring(0,10);
  if(exact)return date;
  var uploaded=i.getUploadDate();
  if(uploaded==null)return date;
  long days=java.time.temporal.ChronoUnit.DAYS.between(uploaded.offsetDateTime().toLocalDate(),java.time.LocalDate.now());
  if(days<0)return date;
  if(days==0)return UiText.t(R.string.ui_today);
  if(days<30)return days+UiText.t(R.string.ui_days_ago);
  if(days<365)return (days/30)+UiText.t(R.string.ui_months_ago);
  return (days/365)+UiText.t(R.string.ui_years_ago);
 }
 private void showDetails(){
  if(current==null)return;
  if(shortPlayback&&watching){
   if(commentSheet!=null)return;
   detailsSheet=true;
   sheetHeight=detailsHeight();
   commentSheet=WatchSocial.details(this,scene,displayTitle(current),current,sheetHeight,()->closeComments(true),this::loadThumbnail);
   displayWatch(true);return;
  }
  if(inlineExpanded){resetInlineDetails();return;}
  inlineExpanded=true;longDetailsButton.setText(UiText.t(R.string.ui_close));
  inlineDetails.setBackground(shape(0xff202020,12));inlineDetails.setPadding(dp(12),dp(10),dp(12),dp(12));
  String likes=current.getLikeCount()<0?"—":WatchSocial.count(current.getLikeCount());
  String views=current.getViewCount()<0?"—":WatchSocial.count(current.getViewCount());
  TextView summary=label(UiText.t(R.string.detail_views)+" "+views+"  ·  "+UiText.t(R.string.detail_likes)+" "+likes+"\n"+videoDate(current,true),13,muted);
  inlineDetails.addView(summary);
  CharSequence body=TextLinks.rich(current.getDescription());
  if(body.length()>0){TextView description=label("",14,ink);description.setPadding(0,dp(10),0,0);TextLinks.bind(description,body,currentUrl);inlineDetails.addView(description);}
  inlineDetails.setVisibility(View.VISIBLE);inlineDetails.setAlpha(0);inlineDetails.animate().alpha(1).setDuration(160).start();
 }
 private void fillSocial(StreamInfo i){
  long likes=i.getLikeCount(),views=i.getViewCount();
  String like=likes>=0?UiText.t(R.string.ui_likes)+WatchSocial.count(likes)+UiText.t(R.string.ui_items_712bf):UiText.t(R.string.ui_public_like_count_unavailable);
  likePill.setText(likes>=0?WatchSocial.compact(likes):"—");likePill.setContentDescription(like);
  String date=videoDate(i,false);
  stats.setText((views>=0?UiText.t(R.string.ui_views_fc950)+WatchSocial.compact(views)+UiText.t(R.string.ui_views):"")+(date.isEmpty()?"":(views>=0?"  ·  ":"")+date));
  fullTitle.setText(displayTitle(i));showCreator(i);
  fullLikes.setText(likes>=0?WatchSocial.compact(likes):"—");fullLikes.setContentDescription(like);
  updateLocalLike();
  if(isLive(i)){longComments.setText(UiText.t(R.string.ui_live_chat));commentPreview.setText(UiText.t(R.string.ui_view_chat));}else requestCommentCount();
 }
 private void updateLocalLike(){
  boolean selected=current!=null&&LocalLikes.contains(this,current.getId());
  int tone=selected?accent:ink;
  NavIcon thumb=new NavIcon(NavIcon.LIKE,tone);thumb.setBounds(0,0,dp(21),dp(21));
  likePill.setCompoundDrawables(thumb,null,null,null);likePill.setSelected(selected);
  RailIcon heart=new RailIcon(RailIcon.HEART,selected?accent:Color.WHITE);heart.setBounds(0,0,dp(25),dp(25));
  fullLikes.setCompoundDrawables(null,heart,null,null);fullLikes.setSelected(selected);
  String action=UiText.t(selected?R.string.local_unlike:R.string.local_like);
  String count=current==null?UiText.t(R.string.ui_public_like_count):current.getLikeCount()<0?UiText.t(R.string.ui_public_like_count_unavailable):UiText.t(R.string.ui_likes)+WatchSocial.count(current.getLikeCount());
  likePill.setContentDescription(count+" · "+action);fullLikes.setContentDescription(count+" · "+action);
  updateFullscreenActions();updateAlbumArtwork();layoutAlbumPlayer();
 }
 private void toggleLocalLike(){
  if(current==null)return;
  String id=current.getId(),url=PlaybackBookmark.publicUrl(currentUrl,shortPlayback,musicContext);
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}")||url==null)return;
  try{
   JSONObject entry=new JSONObject().put("id",id).put("url",url).put("name",displayTitle(current))
    .put("by",Objects.toString(current.getUploaderName(),"")).put("thumb",thumb(current.getThumbnails()))
    .put("audio",musicContext).put("short",shortPlayback).put("duration",current.getDuration());
   boolean liked=LocalLikes.toggle(this,id,entry);updateLocalLike();
   if(liked&&InterestProfile.enabled(getPreferences(0))){InterestProfile.note(getPreferences(0),InterestProfile.WATCH,Arrays.asList(displayTitle(current),current.getUploaderName()),3);recommendationRevision++;}
   if(likedLibrary&&tab==LIBRARY)likedLibraryDirty=true;
   Toast.makeText(this,UiText.t(liked?R.string.local_liked:R.string.local_unliked),Toast.LENGTH_SHORT).show();
  }catch(JSONException ignored){}
 }
 private void requestCommentCount(){
  if(commentCountJob!=null)commentCountJob.cancel(true);
  String url=currentUrl;long ticket=series;
  commentCountJob=counts.submit(()->{
   try{
    var data=WatchSocial.cachedComments(url);
    ui.post(()->{
     if(isDestroyed()||ticket!=series||!Objects.equals(currentUrl,url))return;
     int n=data.getCommentsCount();boolean closed=data.isCommentsDisabled();
     String number=closed||n<0?"":WatchSocial.compact(n);
     shortComments.setText(number.isEmpty()?UiText.t(R.string.ui_comments_3ae2d):number);
     shortComments.setContentDescription(closed?UiText.t(R.string.ui_comments_disabled):n<0?UiText.t(R.string.ui_view_comments):UiText.t(R.string.ui_comments)+WatchSocial.count(n)+UiText.t(R.string.ui_items));
     commentCount.setText(number);commentPreview.setText(closed?UiText.t(R.string.ui_comments_are_disabled):n==0?UiText.t(R.string.ui_no_comments_yet):UiText.t(R.string.ui_view_comments));
     if(closed||shortPlayback)return;
     for(var entry:data.getRelatedItems()){
      String body=WatchSocial.plain(entry.getCommentText()).trim().replaceAll("\\s+"," ");
      if(body.isEmpty())continue;
      commentPreview.setText(body);String photo=thumb(entry.getUploaderAvatars());
      if(!photo.isEmpty()){commentPreviewAvatar.setVisibility(View.VISIBLE);loadThumbnail(commentPreviewAvatar,photo);}
      break;
     }
    });
   }catch(Exception ignored){}
  });
 }
 private void showComments(){
  if(commentSheet!=null)return;
  if(current==null||currentUrl==null){Toast.makeText(this,UiText.t(R.string.ui_comments_are_available_once_the_video_loads),Toast.LENGTH_SHORT).show();return;}
  detailsSheet=false;
  fullscreenComments=full&&!shortPlayback&&!isInPictureInPictureMode();
  sheetHeight=fullscreenComments?commentOverlayHeight():Math.min(dp(570),Math.round(scene.getHeight()*.58f));
  if(sheetHeight<=0)sheetHeight=dp(420);
  commentSheet=isLive(current)
    ? WatchSocial.liveChat(this,scene,social,currentUrl,sheetHeight,()->closeComments(true))
    : WatchSocial.comments(this,scene,social,currentUrl,sheetHeight,fullscreenComments,()->closeComments(true),this::loadThumbnail);
  displayWatch(true);
 }
 private boolean closeComments(boolean animate){
  if(commentSheet==null)return false;
  resetDetailsDrag();
  View panel=commentSheet;boolean channelPanel=channelDetailsSheet;commentSheet=null;detailsSheet=false;channelDetailsSheet=false;fullscreenComments=false;
  panel.setEnabled(false);panel.animate().cancel();
  if(animate)panel.animate().translationY(sheetHeight).setDuration(180).withEndAction(()->scene.removeView(panel)).start();
  else scene.removeView(panel);
  if(animate&&!channelPanel)displayWatch(watching);
  return true;
 }
 private int commentOverlayHeight(){
  int available=scene.getHeight();if(available<=0)available=dp(getResources().getConfiguration().screenHeightDp);
  return Math.max(dp(110),Math.round(available/3f));
 }
 private void updateFullscreenActions(){
  if(watchControls==null)return;
  boolean ready=current!=null&&watching&&!shortPlayback;
  boolean follow=ready&&FollowStore.valid(playingFollowId);
  boolean album=isMusicAlbumContext()&&(current==null||!isLive(current));
  watchControls.socialState(ready,ready&&LocalLikes.contains(this,current.getId()),follow,follow&&FollowStore.has(this,playingFollowId),album);
  if(albumAdd!=null){albumAdd.setVisibility(album?View.VISIBLE:View.GONE);albumAdd.setEnabled(ready);}
 }
 private void toggleFullscreenFollow(){
  if(current!=null&&FollowStore.valid(playingFollowId)&&watchFollow!=null){watchFollow.performClick();updateFullscreenActions();}
 }
 private int detailsHeight(){
  int available=scene.getHeight();
  if(available<=0)available=dp(getResources().getConfiguration().screenHeightDp);
  return Math.max(dp(140),Math.min(dp(490),Math.round(available*.495f)));
 }
 private void showCaptions(){
  if(captions!=null)captions.showOptions(this::restorePlaybackBars);
 }
 private void showVideoQuality(){
  if(current==null||isLive(current)||playingMusic)return;
  VideoCapabilities.updateDisplay(this);
  List<String> labels=new ArrayList<>();List<Integer> values=new ArrayList<>();
  if(shortPlayback){
   labels.add(UiText.t(R.string.short_default_hdr_quality));values.add(VideoModes.SHORT_DEFAULT);
   labels.add(UiText.t(R.string.short_auto_quality));values.add(VideoModes.SHORT_AUTO);
  }
  else{labels.addAll(Arrays.asList(VideoModes.labels()));values.addAll(Arrays.asList(VideoModes.HIGHEST,VideoModes.ADAPTIVE));}
  var available=VideoModes.available(current);
  List<Integer> keys=new ArrayList<>(available.keySet());
  keys.sort(Comparator.<Integer>comparingInt(k->k%VideoModes.HDR_OFFSET).thenComparingInt(k->k).reversed());
  for(int key:keys){
   if(shortPlayback&&key==VideoModes.SHORT_DEFAULT)continue;
   int h=key%VideoModes.HDR_OFFSET;values.add(key);
   labels.add((h==2160?"2160p · 4K":h==4320?"4320p · 8K":h+"p")+(VideoCapabilities.hdrHint(available.get(key))?" HDR":""));
  }
  labels.add(UiText.t(R.string.hdr_diagnostics));values.add(-2);
  long ticket=series;int check=values.indexOf(playbackQuality());
  PanelUi.menu(this,UiText.t(R.string.playback_quality),labels.toArray(new String[0]),check,n->{
   if(ticket!=series||current==null||!watching)return;
   int next=values.get(n);
   if(next==-2){PanelUi.show(this,new AlertDialog.Builder(this).setTitle(UiText.t(R.string.hdr_diagnostics)).setMessage(VideoModes.diagnostics(current)).setPositiveButton(UiText.t(R.string.ui_close),null).setOnDismissListener(d->restorePlaybackBars()));return;}
   if(next==playbackQuality())return;
   if(shortPlayback){shortQualityMode=next;getPreferences(0).edit().putInt("short_quality_mode",next).apply();firstShortTarget=null;}
   else qualityOverride=next;
   startCurrent(true);
  },this::restorePlaybackBars);
 }
 private boolean unobstructedFullscreen(){
  return watching&&full&&!isInPictureInPictureMode()&&settingsPage==null&&commentSheet==null&&searchOverlay==null;
 }
 private boolean hideNavigation(){return watching&&full&&!shortPlayback&&!isInPictureInPictureMode()&&settingsPage==null&&searchOverlay==null&&(commentSheet==null||fullscreenComments);}
 private void restorePlaybackBars(){
  WatchSocial.systemBars(this,hideNavigation(),unobstructedFullscreen()&&shortPlayback);
  scene.requestApplyInsets();
 }
 private void showAudioOptions(){
  if(current==null||isLive(current))return;
  List<AudioStream> choices=AudioTracks.choices(current);
  if(choices.size()<2)return;
  long ticket=series;String[] labels=new String[choices.size()];int check=0;
  for(int i=0;i<choices.size();i++){
   AudioStream track=choices.get(i);labels[i]=AudioTracks.label(track);
   if(AudioTracks.key(track).equals(audioTrackKey))check=i;
  }
  PanelUi.menu(this,UiText.t(R.string.ui_audio_tracks),labels,check,n->{
   if(series!=ticket||!watching)return;
   String key=AudioTracks.key(choices.get(n));
   if(!key.equals(audioTrackKey)){audioTrackKey=key;startCurrent(true);}
  },this::restorePlaybackBars);
 }
 private void sizeVideo(){
  boolean expand=full||isInPictureInPictureMode()||albumPlayerMode();
  int w=getResources().getConfiguration().screenWidthDp;
  int h=getResources().getConfiguration().screenHeightDp;
  int displayHeight=shortPlayback?Math.min(430,h/2):Math.min(250,Math.min(h/2,w*9/16));
  int limited=commentSheet==null?dp(displayHeight):Math.max(dp(90),Math.min(dp(displayHeight),scene.getHeight()-sheetHeight-header.getHeight()));
  watch.setPadding(0,0,0,commentSheet==null||channelDetailsSheet||fullscreenComments?0:sheetHeight);
  videoFrame.setLayoutParams(new LinearLayout.LayoutParams(-1,expand?0:limited,expand?1:0));
 }
 private void updateOrientation(boolean landscape){
  if(landscape&&orientationBeforeFull==null){
   orientationBeforeFull=getRequestedOrientation();
   setRequestedOrientation(getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER)?
     android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:
     android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
  }else if(!landscape&&orientationBeforeFull!=null){
   int previous=orientationBeforeFull;orientationBeforeFull=null;setRequestedOrientation(previous);
  }
 }
 private void setFull(boolean yes){
  cancelSpeedHold();resetRelatedPanel();resetLongMotion();full=yes;displayWatch(watching);if(watching)PlaybackService.changeFullscreen(yes);
 }
 @Override public void onConfigurationChanged(Configuration c){
  super.onConfigurationChanged(c);
  cancelSpeedHold();resetRelatedPanel();
  resetFeedPull();
  reflowShortGrids(results,c.screenWidthDp);
  VideoCapabilities.updateDisplay(this);
  if(longSettling||watch.getTranslationY()!=0)resetLongMotion();
  if(commentSheet!=null){resetDetailsDrag();sheetHeight=fullscreenComments?Math.max(dp(110),dp(Math.round(c.screenHeightDp/3f))):channelDetailsSheet?dp(Math.round(c.screenHeightDp*.88f)):detailsSheet?dp(Math.min(490,Math.round(c.screenHeightDp*.495f))):dp(Math.min(570,c.screenHeightDp*58/100));commentSheet.getLayoutParams().height=sheetHeight;commentSheet.requestLayout();}
  sizeVideo();layoutAlbumPlayer();
 }
 private void refreshNav(){
  int active=watching&&shortPlayback?SHORTS:tab;
  for(int i=0;i<tabButtons.size();i++){
   Button b=tabButtons.get(i);int color=i==active?accent:ink;
   NavIcon icon=new NavIcon(i,color,dp(3));icon.setBounds(0,0,dp(23),dp(23));
   b.setCompoundDrawables(null,icon,null,null);b.setTextColor(color);b.setSelected(i==active);
  }
 }
 private void tapShortsTab(){
  if(watching&&shortPlayback){
   if(tab==SHORTS&&!channelOpen&&results.getChildCount()>0){
    pauseAndShowList();
   }else{
    if(PlaybackService.player!=null)PlaybackService.player.pause();
    if(!changedPlayback){
     ++series;
     if(playbackJob!=null)playbackJob.cancel(true);
    }
    selectTab(SHORTS);
   }
   return;
  }
  if(!watching&&tab==SHORTS&&shortsAutoplayRequest==request){
   // A second press while recommendations are loading requests the list instead.
   shortsAutoplayRequest=-1;
   return;
  }
  selectTab(SHORTS,true);
 }
 private void selectTab(int next){selectTab(next,false);}
 private void selectTab(int next,boolean autoplayShorts){
  resetFeedPull();returnRefresh=false;returnLanding=false;
  likedLibrary=false;likedLibraryDirty=false;
  if(tab>=HOME&&tab<=MUSIC&&activeLanding(tab))landingScroll[tab]=watching?feedY:scroll.getScrollY();
  albumsPage=false;albumShownId=null;++request;channelOpen=false;browsingLive=false;browsingHype=false;browsingFollows=false;tab=next;feedY=0;displayWatch(false);hideKeyboard();query.setText("");
  topics.removeAllViews();results.removeAllViews();scroll.scrollTo(0,0);
  refreshNav();
  if(tab==LIBRARY){library(false);return;}
  query.setHint(tab==MUSIC?UiText.t(R.string.ui_search_music):UiText.t(R.string.ui_search_hint));
  String[] items=tab==SHORTS?new String[]{UiText.t(R.string.ui_recommended_shorts),UiText.t(R.string.ui_pets),UiText.t(R.string.ui_food),UiText.t(R.string.ui_gaming)}:tab==MUSIC?new String[]{UiText.t(R.string.ui_recommended_music),"K-POP",UiText.t(R.string.ui_jazz),UiText.t(R.string.ui_game_ost)}:new String[]{UiText.t(R.string.ui_all),UiText.t(R.string.ui_gaming),UiText.t(R.string.ui_music),UiText.t(R.string.ui_pets),UiText.t(R.string.ui_cooking),UiText.t(R.string.ui_science)};
  if(tab==MUSIC)button(topics,UiText.t(R.string.my_albums),()->showAlbums(null),false);
  for(int i=0;i<items.length;i++){final String topic=items[i];final boolean first=i==0;button(topics,topic,()->{
   if(first){loadLanding(true);return;}
   String term=topic;
   listSearch(term,"videos",true,false);
  },false);}
  loadLanding(true,false,autoplayShorts);
 }
 private boolean valid(long token){return token==request&&!isDestroyed()&&!isFinishing();}
 private InlineLibraryEdit inlineLibrary;
 private void startFeed(String text){if(inlineLibrary!=null){inlineLibrary.dispose();inlineLibrary=null;}albumsPage=false;albumShownId=null;resetFeedPull();returnRefresh=false;returnLanding=false;downloadsPage=false;likedLibrary=false;likedLibraryDirty=false;downloadRows.clear();displayWatch(false);feedY=0;scroll.scrollTo(0,0);results.removeAllViews();status.setText(text);}
 private void failed(long token,String text,Runnable retry){
  if(!valid(token))return;
  if(shortsAutoplayRequest==token)shortsAutoplayRequest=-1;
  status.setText(text);
  LinearLayout line=row();results.addView(line);button(line,UiText.t(R.string.ui_try_again),retry,false);
 }
 private void loadLanding(boolean reuse){loadLanding(reuse,false);}
 private void loadLanding(boolean reuse,boolean pulled){loadLanding(reuse,pulled,false);}
 private void loadLanding(boolean reuse,boolean pulled,boolean autoplayShorts){
  albumsPage=false;albumShownId=null;
  long token=++request;int mode=tab;
  bindRefresh(()->loadLanding(false,true));
  shortsAutoplayRequest=autoplayShorts&&mode==SHORTS?token:-1;
  landingRequest=token;landingMode=mode;
  if(mode<HOME||mode>MUSIC)return;
  if(!reuse){
   landingScroll[mode]=0;
   if(mode==HOME){followHomeReady=false;followHomeLoading=false;followHomeGeneration++;}
  }
  if(mode!=MUSIC){Set<String> seen=recentPlayedIds();landingItems(mode).removeIf(item->seen.contains(videoKey(item)));}
  if(!landingItems(mode).isEmpty()){
   presentLanding(mode);
   if(reuse&&(mode==MUSIC||(!autoplayShorts&&landingRevision[mode]==recommendationRevision&&SystemClock.elapsedRealtime()-landingFetchedAt[mode]<60000)))return;
  }else{
   startFeed("");landingPlaceholder(mode);
  }
  fetchLanding(mode,pulled);
 }
 private void fetchLanding(int mode,boolean pulled){
  if(landingLoading[mode])return;
  landingLoading[mode]=true;landingSeeded[mode]=false;landingFetchedAt[mode]=SystemClock.elapsedRealtime();landingRevision[mode]=recommendationRevision;
  final int epoch=recommendationEpoch;
  if(mode==HOME){loadHome(0,false);return;}
  if(mode==MUSIC){loadMusic(0,false,pulled);return;}
  final List<String> terms=interestTerms(true);
  var popular=popularLane();
  List<CompletableFuture<List<InfoItem>>> jobs=new ArrayList<>();
  for(String term:terms)jobs.add(CompletableFuture.supplyAsync(()->{
   if(epoch!=recommendationEpoch)return Collections.emptyList();
   try{return ShortsCatalog.search(term).stream().filter(MainActivity::isShort).limit(16).collect(java.util.stream.Collectors.toList());}
   catch(Exception ignored){return Collections.emptyList();}
  },discoveryIO));
  for(var job:jobs)job.thenAccept(items->ui.post(()->{if(epoch==recommendationEpoch)seedLanding(SHORTS,items);}));
  CompletableFuture.allOf(jobs.toArray(new CompletableFuture<?>[0])).whenComplete((v,error)->ui.post(()->{
     if(isDestroyed()||epoch!=recommendationEpoch)return;
     List<List<InfoItem>> lanes=new ArrayList<>();
     for(var job:jobs)if(!job.isCompletedExceptionally())lanes.add(job.getNow(Collections.emptyList()));
     List<InfoItem> publicHits=popular.getNow(Collections.emptyList()).stream().filter(MainActivity::isShort).collect(java.util.stream.Collectors.toList());
     if(!publicHits.isEmpty())lanes.add(publicHits);
     List<InfoItem> data=rotateLanding(mode,lanes,32);
     finishLanding(SHORTS,data);
  }));
 }
 private static String[] musicTerms(){return new String[]{UiText.t(R.string.ui_popular_k_pop_music_videos),UiText.t(R.string.ui_korean_ballad_music_videos),UiText.t(R.string.ui_jazz_performances),UiText.t(R.string.ui_official_game_soundtracks),UiText.t(R.string.ui_official_pop_music_videos)};}
 private static final class MusicLane {
  final String term,filter;
  final List<InfoItem> items;
  org.schabi.newpipe.extractor.Page next;
  MusicLane(String term,String filter,org.schabi.newpipe.extractor.search.SearchInfo info){
   this.term=term;this.filter=filter;items=new ArrayList<>(info.getRelatedItems());next=info.getNextPage();
  }
 }
 private final List<InfoItem> musicCache=new ArrayList<>();
 private final ArrayDeque<MusicLane> musicPages=new ArrayDeque<>();
 private boolean musicUsedGeneral;
 private static boolean musicEntry(InfoItem item){
  return item instanceof StreamInfoItem&&!isShort(item)&&item.getUrl()!=null&&videoKey(item).matches("[A-Za-z0-9_-]{11}");
 }
 private MusicLane musicLane(String term,String filter){
  try{return new MusicLane(term,filter,Extractor.searchPage(term,filter));}catch(Exception e){return null;}
 }
 private static boolean musicRecommendation(InfoItem item){
  return musicEntry(item)&&!isLiveItem(item)&&!MusicSearchRank.likelyNonMusic(item.getName());
 }
 private static String musicQuery(String term){
  String suffix=switch(ContentLocale.current().getLanguage()){case "ko"->" 음악";case "ja"->" 音楽";case "zh"->" 音乐";default->" music";};
  return term.endsWith(suffix)?term:term+suffix;
 }
 private void loadMusic(long ticket,boolean reuse,boolean pulled){
  if(reuse&&!musicCache.isEmpty()){showMusic();return;}
  final int epoch=recommendationEpoch;
  List<CompletableFuture<MusicLane>> jobs=new ArrayList<>();
  var prefs=getPreferences(0);
  List<String> artists=InterestProfile.ranked(prefs,InterestProfile.MUSIC_ARTIST),tracks=InterestProfile.ranked(prefs,InterestProfile.MUSIC_TRACK);
  JSONArray old=history();
  for(int i=0;InterestProfile.enabled(prefs)&&i<Math.min(20,old.length());i++){
   JSONObject entry=old.optJSONObject(i);if(entry!=null&&entry.optBoolean("audio")&&!MusicSearchRank.likelyNonMusic(entry.optString("name"))){
    artists.add(entry.optString("by").replaceFirst("(?i)\\s*-\\s*topic$",""));tracks.add(entry.optString("name"));
   }
  }
  List<String> discovery=new ArrayList<>();
  discovery.add(UiText.t(R.string.ui_latest_music_videos));
  Collections.addAll(discovery,musicTerms());
  Collections.addAll(discovery,UiText.t(R.string.ui_indie_music),UiText.t(R.string.ui_korean_r_b_music),UiText.t(R.string.ui_piano_performances),UiText.t(R.string.ui_movie_soundtracks),UiText.t(R.string.ui_new_music_live_performances));
  List<String> terms=FeedRotation.musicTerms(ContentLocale.current(),new Random(),artists,tracks,InterestProfile.ranked(prefs,InterestProfile.MUSIC_GENRE),InterestProfile.ranked(prefs,InterestProfile.MUSIC_SEARCH),discovery);
  android.util.Log.d("TubeFeed","music recommendation lanes="+terms.size()+" personalized="+(!artists.isEmpty()||!tracks.isEmpty()||!InterestProfile.ranked(prefs,InterestProfile.MUSIC_SEARCH).isEmpty()));
  for(String term:terms)jobs.add(CompletableFuture.supplyAsync(()->{
   if(epoch!=recommendationEpoch)return null;
   MusicLane lane=musicLane(term,"music_songs");
   if(lane!=null&&lane.items.stream().filter(MainActivity::musicRecommendation).count()>=8)return lane;
   if(epoch!=recommendationEpoch)return null;
   MusicLane alt=musicLane(musicQuery(term),"videos");
   if(alt==null||alt.items.stream().noneMatch(MainActivity::musicRecommendation))return lane;
   if(lane!=null){
    alt.items.addAll(0,lane.items);
   }
   return alt;
  },discoveryIO));
  for(var job:jobs)job.thenAccept(lane->{if(lane!=null)ui.post(()->{if(epoch==recommendationEpoch)seedLanding(MUSIC,lane.items.stream().filter(MainActivity::musicRecommendation).collect(java.util.stream.Collectors.toList()));});});
  CompletableFuture.allOf(jobs.toArray(new CompletableFuture<?>[0])).whenComplete((v,error)->ui.post(()->{
   if(isDestroyed()||epoch!=recommendationEpoch)return;
   if(error!=null){finishLanding(MUSIC,Collections.emptyList());return;}
   List<List<InfoItem>> lanes=new ArrayList<>();
   ArrayDeque<MusicLane> nextPages=new ArrayDeque<>();boolean general=false;
   for(var job:jobs){
    MusicLane lane=job.getNow(null);if(lane==null)continue;
    List<InfoItem> songs=new ArrayList<>();
    for(InfoItem item:lane.items)if(musicRecommendation(item))songs.add(item);
    if("videos".equals(lane.filter))songs.sort(Comparator.comparingInt((InfoItem item)->{StreamInfoItem s=(StreamInfoItem)item;return MusicSearchRank.score(lane.term,s.getName(),s.getUploaderName(),s.isUploaderVerified(),0,s.getDuration());}).reversed());
    lanes.add(songs);if(org.schabi.newpipe.extractor.Page.isValid(lane.next))nextPages.addLast(lane);
    if("videos".equals(lane.filter)&&!songs.isEmpty())general=true;
   }
   int count=0;for(var lane:lanes)count+=lane.size();
   List<InfoItem> fresh=rotateLanding(MUSIC,lanes,Math.min(60,count));
   if(!fresh.isEmpty()){
    musicPages.clear();musicPages.addAll(nextPages);musicUsedGeneral=general;
   }
   finishLanding(MUSIC,fresh);
  }));
 }
 private boolean albumsPage;
 private String albumShownId;
 private LinearLayout albumArtwork,albumPlayerBody,albumWords,albumTop,albumMode;
 private FrameLayout musicFullControls;
 private ImageButton musicFullPlay,musicFullPrev,musicFullNext;
 private SeekBar musicFullSeek;private TextView musicFullTitle;
 private boolean musicFullscreenChrome,musicFullSeeking;
 private ImageView albumCover;private FrameLayout albumArtSpace,albumVideoSpace;
 private ImageButton albumPlay,albumPrevious,albumNext,albumShuffle,albumRepeat;
 private TextView albumAudioTab,albumVideoTab,albumQueueTab,albumLyricsTab;
 private FrameLayout albumSheet;private LinearLayout albumSheetPanel,albumSheetRows,albumSheetTabs;private ScrollView albumSheetScroll;
 private HorizontalScrollView albumSheetTabScroll;private TextView albumSheetSubtitle;private String albumSheetTabId;
 private final LinkedHashMap<String,TextView> albumSheetTabButtons=new LinkedHashMap<>();
 private boolean albumSheetClosing;private CaptionTimeline albumLyricsTimeline;private TextView albumLyricNow;
 private boolean musicLyricsOn;private String musicLyricsKey="",musicLyricsPlain="",musicLyricsNotice="";
 private Future<?> musicLyricsJob;private long musicLyricsGeneration;
 private final Runnable musicLyricTicker=new Runnable(){public void run(){
  if(albumPlayerMode()&&musicLyricsOn){renderMusicLyrics();ui.postDelayed(this,150);}
 }};
 private int albumRepeatMode=AlbumQueuePolicy.OFF;private boolean albumAudioPreferred=true;
 private SeekBar albumSeek;
 private TextView albumNowTitle,albumNowArtist,albumNowName,albumElapsed,albumDuration,albumStatus;
 private String albumArtworkKey;
 private MusicAlbums.Album albumCached;
 private boolean albumShuffleOn,albumSeeking;
 private boolean isMusicAlbumContext(){return (tab==MUSIC||albumPlaybackId!=null)&&musicContext&&watching&&!shortPlayback;}
 private boolean albumPlayerMode(){return watching&&musicContext&&!shortPlayback&&!isInPictureInPictureMode();}
 private ImageButton albumControl(int icon,String name,Runnable task){
  ImageButton b=new ImageButton(this);
  b.setContentDescription(name);b.setScaleType(ImageView.ScaleType.FIT_CENTER);
  b.setPadding(dp(10),dp(10),dp(10),dp(10));b.setStateListAnimator(null);
  b.setOnClickListener(v->task.run());
  paintAlbumButton(b,icon,name,false,true,false);
  return b;
 }
 private void paintAlbumButton(ImageButton b,int icon,String description,boolean active,boolean enabled,boolean primary){
  String key=icon+":"+active+":"+enabled+":"+primary;
  if(key.equals(b.getTag()))return;
  b.setTag(key);b.setContentDescription(description);b.setEnabled(enabled);b.setSelected(active);
  int tone=!enabled?0xff6b7887:primary?0xff14212c:active?0xff8ceacb:0xffeef4fa;
  int fill=primary?(enabled?0xffe7eef4:0xff394652):active?0xff2c5956:Color.TRANSPARENT;
  b.setImageDrawable(new NavIcon(icon,tone));
  b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(primary?0x5022374b:0x66ffffff),shape(fill,40),shape(Color.WHITE,40)));
 }
 private TextView albumTab(String name,Runnable action){
  TextView v=label(name,13,ink);v.setGravity(Gravity.CENTER);v.setTypeface(null,Typeface.BOLD);v.setSingleLine(true);
  v.setPadding(dp(9),0,dp(9),0);v.setOnClickListener(w->action.run());setIconRipple(v,0xff263745,18);return v;
 }
 private void paintAlbumTab(TextView v,boolean active,boolean enabled){
  String key=active+":"+enabled;if(key.equals(v.getTag()))return;
  v.setTag(key);v.setSelected(active);v.setEnabled(enabled);v.setTextColor(!enabled?0xff82909e:active?Color.WHITE:0xffc9d5e1);
  v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x66ffffff),shape(active?0xff4c6d89:0xff202e3b,18),shape(Color.WHITE,18)));
 }
 private void buildAlbumArtwork(){
  albumArtwork=column();albumArtwork.setPadding(dp(20),dp(8),dp(20),dp(14));
  albumArtwork.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff354353,0xff1b232e,0xff101319}));
  albumArtwork.setClickable(true);albumArtwork.setOnClickListener(v->flipMusicFullscreenChrome());
  videoFrame.addView(albumArtwork,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout top=albumTop=row();top.setGravity(Gravity.CENTER_VERTICAL);albumArtwork.addView(top,new LinearLayout.LayoutParams(-1,dp(48)));
  top.addView(albumControl(NavIcon.CLOSE,UiText.t(R.string.ui_close),this::minimizeMusicPlayer),new LinearLayout.LayoutParams(dp(48),dp(48)));
  albumNowName=label("",13,0xffd0dce9);albumNowName.setGravity(Gravity.CENTER);albumNowName.setMaxLines(2);albumNowName.setEllipsize(TextUtils.TruncateAt.END);
  top.addView(albumNowName,new LinearLayout.LayoutParams(0,-1,1));
  top.addView(new View(this),new LinearLayout.LayoutParams(dp(48),dp(48)));
  LinearLayout mode=albumMode=row();mode.setGravity(Gravity.CENTER);mode.setPadding(0,0,0,dp(8));albumArtwork.addView(mode,new LinearLayout.LayoutParams(-1,dp(46)));
  albumAudioTab=albumTab(UiText.t(R.string.album_song),()->chooseAlbumMedia(true));
  albumVideoTab=albumTab(UiText.t(R.string.album_video),()->chooseAlbumMedia(false));
  LinearLayout.LayoutParams modeA=new LinearLayout.LayoutParams(dp(91),dp(36));modeA.rightMargin=dp(4);mode.addView(albumAudioTab,modeA);
  mode.addView(albumVideoTab,new LinearLayout.LayoutParams(dp(91),dp(36)));
  albumPlayerBody=column();albumPlayerBody.setGravity(Gravity.CENTER);
  albumArtwork.addView(albumPlayerBody,new LinearLayout.LayoutParams(-1,0,1));
  albumArtSpace=new FrameLayout(this);albumArtSpace.setClipChildren(true);albumPlayerBody.addView(albumArtSpace);
  albumCover=new androidx.appcompat.widget.AppCompatImageView(this){
   @Override protected void onMeasure(int width,int height){
    int size=Math.min(View.MeasureSpec.getSize(width),View.MeasureSpec.getSize(height));
    int square=View.MeasureSpec.makeMeasureSpec(Math.max(0,size),View.MeasureSpec.EXACTLY);
    super.onMeasure(square,square);
   }
  };
  albumCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
  albumCover.setBackground(shape(0xff19222b,14));albumCover.setClipToOutline(true);
  albumArtSpace.addView(albumCover,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
  albumVideoSpace=new FrameLayout(this){
   @Override protected void onMeasure(int width,int height){
    int w=View.MeasureSpec.getSize(width),h=View.MeasureSpec.getSize(height);
    if(!full){w=Math.min(w,Math.round(h*16f/9f));h=Math.round(w*9f/16f);}
    super.onMeasure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
   }
  };
  albumVideoSpace.setBackgroundColor(Color.BLACK);albumArtSpace.addView(albumVideoSpace,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));albumVideoSpace.setVisibility(View.GONE);
  albumLyricNow=label("",17,Color.WHITE);albumLyricNow.setGravity(Gravity.CENTER);
  albumLyricNow.setTypeface(null,Typeface.BOLD);albumLyricNow.setMaxLines(2);albumLyricNow.setEllipsize(TextUtils.TruncateAt.END);
  albumLyricNow.setShadowLayer(dp(2),0,dp(1),Color.BLACK);albumLyricNow.setPadding(dp(12),dp(7),dp(12),dp(7));
  albumLyricNow.setBackground(shape(0xa9000000,10));albumLyricNow.setElevation(dp(7));albumLyricNow.setVisibility(View.GONE);
  FrameLayout.LayoutParams lyricPlace=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
  lyricPlace.leftMargin=dp(8);lyricPlace.rightMargin=dp(8);lyricPlace.bottomMargin=dp(10);
  albumArtSpace.addView(albumLyricNow,lyricPlace);
  albumArtSpace.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->positionMusicLyrics());
  albumWords=column();albumWords.setGravity(Gravity.CENTER_VERTICAL);albumWords.setPadding(0,dp(14),0,dp(4));
  albumPlayerBody.addView(albumWords);
  albumNowTitle=label("",23,Color.WHITE);albumNowTitle.setTypeface(null,Typeface.BOLD);albumNowTitle.setMaxLines(2);albumNowTitle.setEllipsize(TextUtils.TruncateAt.END);albumWords.addView(albumNowTitle);
  albumNowArtist=label("",15,0xffb7c5d5);albumNowArtist.setMaxLines(1);albumNowArtist.setEllipsize(TextUtils.TruncateAt.END);albumWords.addView(albumNowArtist);
  albumStatus=label("",12,0xffffbaa8);albumStatus.setMaxLines(3);albumStatus.setVisibility(View.GONE);albumWords.addView(albumStatus);

  albumSeek=new SeekBar(this);albumSeek.setContentDescription(UiText.t(R.string.ui_playback_position));albumSeek.setMax(1000);
  albumSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));albumSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));albumSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff647282));
  albumSeek.setSplitTrack(false);albumSeek.setPadding(0,0,0,0);albumWords.addView(albumSeek,new LinearLayout.LayoutParams(-1,dp(40)));
  albumSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){albumSeeking=true;}
   public void onProgressChanged(SeekBar b,int progress,boolean fromUser){var p=PlaybackService.player;if(fromUser&&p!=null&&p.getDuration()>0)setIfChanged(albumElapsed,formatDuration(p.getDuration()*progress/1000000));}
   public void onStopTrackingTouch(SeekBar b){var p=PlaybackService.player;if(changedPlayback&&p!=null&&p.isCurrentMediaItemSeekable()&&p.getDuration()>0)p.seekTo(p.getDuration()*b.getProgress()/1000);albumSeeking=false;}
  });
  LinearLayout times=row();albumWords.addView(times,new LinearLayout.LayoutParams(-1,dp(22)));
  albumElapsed=label("0:00",12,0xffc0cedb);times.addView(albumElapsed,new LinearLayout.LayoutParams(0,-2,1));
  albumDuration=label("0:00",12,0xffc0cedb);times.addView(albumDuration);
  LinearLayout controls=row();controls.setGravity(Gravity.CENTER);controls.setPadding(0,dp(9),0,dp(6));albumWords.addView(controls,new LinearLayout.LayoutParams(-1,-2));
  albumShuffle=albumControl(NavIcon.SHUFFLE,UiText.t(R.string.album_shuffle),this::toggleAlbumShuffle);
  albumPrevious=albumControl(NavIcon.PREVIOUS,UiText.t(R.string.ui_previous_video),()->jumpLong(-1));
  albumPlay=albumControl(NavIcon.PLAY,UiText.t(R.string.ui_playback),()->{
   if(PlaybackService.accessDenied())return;
   if(!changedPlayback||PlaybackService.player==null)retryPlayback();else toggleMini();
  });
  albumPlay.setPadding(dp(14),dp(14),dp(14),dp(14));
  paintAlbumButton(albumPlay,NavIcon.PLAY,UiText.t(R.string.ui_playback),false,true,true);
  albumNext=albumControl(NavIcon.NEXT,UiText.t(R.string.ui_next_video),()->jumpLong(1));
  albumRepeat=albumControl(NavIcon.REPEAT,UiText.t(R.string.album_repeat_off),this::cycleAlbumRepeat);
  addAlbumSlot(controls,albumShuffle,44);addAlbumSlot(controls,albumPrevious,44);
  controls.addView(albumPlay,new LinearLayout.LayoutParams(dp(60),dp(60)));
  addAlbumSlot(controls,albumNext,44);addAlbumSlot(controls,albumRepeat,44);
  LinearLayout actions=row();actions.setGravity(Gravity.CENTER);actions.setPadding(0,dp(5),0,0);albumWords.addView(actions,new LinearLayout.LayoutParams(-1,dp(48)));
  albumQueueTab=albumTab(UiText.t(R.string.album_queue),this::openAlbumQueue);
  albumLyricsTab=albumTab(UiText.t(R.string.album_lyrics),this::openAlbumLyrics);
  albumLyricsTab.setOnLongClickListener(v->{editMusicLyrics();return true;});
  LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,dp(36),1);a.rightMargin=dp(8);actions.addView(albumQueueTab,a);
  actions.addView(albumLyricsTab,new LinearLayout.LayoutParams(0,dp(36),1));
  buildMusicFullscreenControls();layoutAlbumPlayer();albumArtwork.setVisibility(View.GONE);
 }
 private void buildMusicFullscreenControls(){
  musicFullControls=new FrameLayout(this);musicFullControls.setElevation(dp(10));
  videoFrame.addView(musicFullControls,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(8),dp(6),dp(12),dp(8));
  top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xb9000000,0x00000000}));
  musicFullControls.addView(top,new FrameLayout.LayoutParams(-1,dp(58),Gravity.TOP));
  top.addView(albumControl(NavIcon.CLOSE,UiText.t(R.string.ui_close),()->setMusicFullscreen(false)),new LinearLayout.LayoutParams(dp(44),dp(44)));
  musicFullTitle=label("",15,Color.WHITE);musicFullTitle.setSingleLine(true);musicFullTitle.setEllipsize(TextUtils.TruncateAt.END);
  top.addView(musicFullTitle,new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout bottom=column();bottom.setPadding(dp(20),dp(6),dp(20),dp(8));
  bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xcc000000}));
  musicFullControls.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  musicFullSeek=new SeekBar(this);musicFullSeek.setMax(1000);musicFullSeek.setContentDescription(UiText.t(R.string.ui_playback_position));
  musicFullSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));musicFullSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
  bottom.addView(musicFullSeek,new LinearLayout.LayoutParams(-1,dp(36)));
  musicFullSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){musicFullSeeking=true;}
   public void onProgressChanged(SeekBar b,int progress,boolean fromUser){}
   public void onStopTrackingTouch(SeekBar b){var p=PlaybackService.player;if(changedPlayback&&p!=null&&p.isCurrentMediaItemSeekable()&&p.getDuration()>0)p.seekTo(p.getDuration()*b.getProgress()/1000);musicFullSeeking=false;}
  });
  LinearLayout controls=row();controls.setGravity(Gravity.CENTER);bottom.addView(controls,new LinearLayout.LayoutParams(-1,dp(48)));
  musicFullPrev=albumControl(NavIcon.PREVIOUS,UiText.t(R.string.ui_previous_video),()->jumpLong(-1));
  musicFullPlay=albumControl(NavIcon.PLAY,UiText.t(R.string.ui_playback),()->albumPlay.performClick());
  musicFullNext=albumControl(NavIcon.NEXT,UiText.t(R.string.ui_next_video),()->jumpLong(1));
  for(ImageButton b:new ImageButton[]{musicFullPrev,musicFullPlay,musicFullNext})controls.addView(b,new LinearLayout.LayoutParams(dp(48),dp(48)));
  musicFullControls.setVisibility(View.GONE);
 }
 private void addAlbumSlot(LinearLayout parent,ImageButton b,int size){
  FrameLayout slot=new FrameLayout(this);
  parent.addView(slot,new LinearLayout.LayoutParams(0,dp(60),1));
  slot.addView(b,new FrameLayout.LayoutParams(dp(size),dp(size),Gravity.CENTER));
 }
 private void chooseAlbumMedia(boolean audio){
  if(!albumPlayerMode()||current==null||PlaybackService.accessDenied()||playingMusic==audio)return;
  if(!audio&&Extractor.qualities(current).isEmpty())return;
  albumAudioPreferred=audio;
  toggleMusicPlayback();
 }
 private void cycleAlbumRepeat(){
  if(!musicContext)return;
  albumRepeatMode=AlbumQueuePolicy.nextMode(albumRepeatMode);if(albumRepeatMode==AlbumQueuePolicy.ALL)nextRelated=null;else if(current!=null)bindLongQueue(current,currentUrl);offerMediaNavigation();refreshLongNavigation();updateAlbumArtwork();
 }
 /** Keep the album screen while moving the same PlayerView into its artwork area. */
 private void placeAlbumVideo(boolean inAlbum){
  if(view==null||albumArtSpace==null)return;
  if(inAlbum&&captions!=null)captions.hideOverlay();
  if(view.getSubtitleView()!=null)view.getSubtitleView().setVisibility(inAlbum?View.GONE:View.VISIBLE);
  boolean inline=inAlbum&&!playingMusic;
  boolean already=view.getParent()==albumVideoSpace;
  if(inline!=already){
   if(view.getParent() instanceof ViewGroup parent)parent.removeView(view);
   if(inline){
    albumVideoSpace.addView(view,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
    view.setBackgroundColor(Color.BLACK);view.setOnClickListener(v->flipMusicFullscreenChrome());
   }else{
    videoFrame.addView(view,0,new FrameLayout.LayoutParams(-1,-1));
    view.setOnClickListener(v->{if(watching&&commentSheet==null){if(shortPlayback)toggleShort();else watchControls.tap();}});
   }
  }
  albumCover.setVisibility(inline?View.GONE:View.VISIBLE);
  albumVideoSpace.setVisibility(inline?View.VISIBLE:View.GONE);positionMusicLyrics();
 }
 private LinearLayout beginAlbumSheet(String title,String subtitle,boolean ignored){
  closeAlbumSheet(false);
  if(!albumPlayerMode())return null;
  FrameLayout cover=new FrameLayout(this);cover.setBackgroundColor(0x77040a12);cover.setElevation(dp(22));cover.setOnClickListener(v->closeAlbumSheet(true));
  LinearLayout box=column();box.setPadding(dp(15),dp(6),dp(15),dp(10));box.setClickable(true);box.setElevation(dp(12));
  GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff344759,0xff19232d});
  float radius=dp(24);bg.setCornerRadii(new float[]{radius,radius,radius,radius,0,0,0,0});box.setBackground(bg);
  int h=Math.max(dp(200),Math.round(scene.getHeight()*.60f));
  cover.addView(box,new FrameLayout.LayoutParams(-1,h,Gravity.BOTTOM));
  FrameLayout gripZone=new FrameLayout(this);box.addView(gripZone,new LinearLayout.LayoutParams(-1,dp(26)));
  View grip=new View(this);grip.setBackground(shape(0xffacb9c6,3));gripZone.addView(grip,new FrameLayout.LayoutParams(dp(40),dp(4),Gravity.CENTER));
  gripZone.setContentDescription(UiText.t(R.string.ui_close));
  final float[] y={0};
  gripZone.setOnTouchListener((v,e)->{
   if(e.getActionMasked()==MotionEvent.ACTION_DOWN){y[0]=e.getRawY();box.animate().cancel();return true;}
   if(e.getActionMasked()==MotionEvent.ACTION_MOVE){box.setTranslationY(Math.max(0,e.getRawY()-y[0]));return true;}
   if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){
    if(e.getActionMasked()==MotionEvent.ACTION_UP&&box.getTranslationY()>dp(52))closeAlbumSheet(true);
    else box.animate().translationY(0).setDuration(160).start();return true;
   }
   return true;
  });
  LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(3),0,0,dp(8));box.addView(header);
  LinearLayout words=column();header.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  TextView name=label(title,20,ink);name.setTypeface(null,Typeface.BOLD);words.addView(name);
  TextView sub=label(subtitle,12,0xffafbecd);sub.setMaxLines(1);sub.setEllipsize(TextUtils.TruncateAt.END);words.addView(sub);albumSheetSubtitle=sub;
  header.addView(albumControl(NavIcon.CLOSE,UiText.t(R.string.ui_close),()->closeAlbumSheet(true)),new LinearLayout.LayoutParams(dp(44),dp(44)));

  albumSheetTabScroll=new HorizontalScrollView(this);albumSheetTabScroll.setHorizontalScrollBarEnabled(false);albumSheetTabScroll.setFillViewport(false);
  albumSheetTabs=row();albumSheetTabs.setGravity(Gravity.CENTER_VERTICAL);albumSheetTabs.setPadding(0,0,0,dp(5));
  albumSheetTabScroll.addView(albumSheetTabs,new HorizontalScrollView.LayoutParams(-2,-1));
  box.addView(albumSheetTabScroll,new LinearLayout.LayoutParams(-1,dp(45)));
  ScrollView list=new ScrollView(this);list.setVerticalScrollBarEnabled(false);list.setFillViewport(false);box.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout rows=column();list.addView(rows,new ScrollView.LayoutParams(-1,-2));
  albumSheet=cover;albumSheetPanel=box;albumSheetScroll=list;albumSheetRows=rows;albumSheetClosing=false;
  albumSheetTabId=null;albumSheetTabButtons.clear();
  scene.addView(cover,new FrameLayout.LayoutParams(-1,-1));box.setTranslationY(h);cover.setAlpha(1f);cover.bringToFront();
  box.animate().translationY(0).setDuration(240).setInterpolator(new android.view.animation.DecelerateInterpolator(1.35f)).start();
  paintAlbumTab(albumQueueTab,true,true);paintAlbumTab(albumLyricsTab,musicLyricsOn,true);
  return rows;
 }
 private boolean closeAlbumSheet(boolean animate){
  FrameLayout cover=albumSheet;if(cover==null)return false;
  LinearLayout panel=albumSheetPanel;
  if(animate&&albumSheetClosing)return true;
  if(!animate){cover.animate().cancel();if(panel!=null)panel.animate().cancel();scene.removeView(cover);albumSheet=null;albumSheetPanel=null;albumSheetScroll=null;albumSheetRows=null;albumSheetTabs=null;albumSheetTabScroll=null;albumSheetSubtitle=null;albumSheetTabButtons.clear();albumSheetTabId=null;albumSheetClosing=false;}
  else{
   albumSheetClosing=true;
   cover.animate().alpha(0f).setDuration(190).start();
   panel.animate().translationY(panel.getHeight()).setDuration(210).withEndAction(()->{
    if(albumSheet==cover){scene.removeView(cover);albumSheet=null;albumSheetPanel=null;albumSheetScroll=null;albumSheetRows=null;albumSheetTabs=null;albumSheetTabScroll=null;albumSheetSubtitle=null;albumSheetTabButtons.clear();albumSheetTabId=null;albumSheetClosing=false;}
   }).start();
  }
  if(albumQueueTab!=null){paintAlbumTab(albumQueueTab,false,true);paintAlbumTab(albumLyricsTab,musicLyricsOn,true);}
  return true;
 }
 private void openAlbumQueue(){
  if(!albumPlayerMode())return;
  if(albumSheet!=null&&!albumSheetClosing){closeAlbumSheet(true);return;}
  LinearLayout rows=beginAlbumSheet(UiText.t(R.string.album_queue),"",false);if(rows==null)return;
  addAlbumSheetTab("",UiText.t(R.string.music_now_playing));
  for(var album:MusicAlbums.all(this))addAlbumSheetTab(album.id(),album.name());
  renderAlbumSheetTab("");
 }
 private void addAlbumSheetTab(String key,String name){
  TextView button=albumTab(name,()->renderAlbumSheetTab(key));
  button.setMinWidth(dp(82));button.setMaxWidth(dp(174));button.setEllipsize(TextUtils.TruncateAt.END);button.setSingleLine(true);
  button.setContentDescription(name);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(36));lp.rightMargin=dp(7);
  albumSheetTabs.addView(button,lp);albumSheetTabButtons.put(key,button);
 }
 private void renderAlbumSheetTab(String key){
  if(albumSheetRows==null||albumSheetClosing||!albumSheetTabButtons.containsKey(key))return;
  MusicAlbums.Album chosen=key.isEmpty()?null:MusicAlbums.find(this,key);
  if(!key.isEmpty()&&chosen==null){renderAlbumSheetTab("");return;}
  albumSheetTabId=key;
  for(var pair:albumSheetTabButtons.entrySet())paintAlbumTab(pair.getValue(),pair.getKey().equals(key),true);
  TextView chip=albumSheetTabButtons.get(key);HorizontalScrollView tabs=albumSheetTabScroll;
  tabs.post(()->{if(albumSheetTabScroll==tabs)tabs.smoothScrollTo(Math.max(0,chip.getLeft()-(tabs.getWidth()-chip.getWidth())/2),0);});
  LinearLayout rows=albumSheetRows;rows.removeAllViews();
  View selected=null;
  if(chosen==null){
   var album=MusicAlbums.find(this,albumPlaybackId);
   String name=album==null?UiText.t(R.string.music_now_playing):album.name();
   setIfChanged(albumSheetSubtitle,name+" · "+getString(R.string.album_count,longQueue.size()));
   List<LongEntry> queue=new ArrayList<>(longQueue);
   for(int i=0;i<queue.size();i++){
    final int index=i;LongEntry entry=queue.get(i);MusicAlbums.Track track=null;
    if(album!=null)for(var t:album.tracks())if(sameVideo(t.url(),entry.url())){track=t;break;}
    if(track==null)track=musicQueueInfo(entry.url());
    String title=track==null?(sameVideo(entry.url(),currentUrl)&&current!=null?displayTitle(current):UiText.t(R.string.ui_loading_video)):track.title();
    String artist=track==null?"":track.artist(),art=track==null?"":track.art();
    boolean active=index==longIndex;
    View line=addAlbumSheetTrack(rows,title,artist,art,track==null?-1:track.seconds(),index,active,()->{
     closeAlbumSheet(true);if(index==longIndex||index>=longQueue.size()||!sameVideo(longQueue.get(index).url(),entry.url()))return;
     longIndex=index;open(entry.url(),true,null,-1,false,Boolean.FALSE,true);
    });
    if(active)selected=line;
   }
   if(queue.isEmpty()){TextView empty=label(UiText.t(R.string.album_tracks_empty),14,muted);empty.setPadding(dp(6),dp(20),dp(6),0);rows.addView(empty);}
  }else{
   setIfChanged(albumSheetSubtitle,chosen.name()+" · "+getString(R.string.album_count,chosen.tracks().size()));
   if(chosen.tracks().isEmpty()){
    TextView empty=label(UiText.t(R.string.album_tracks_empty),14,muted);empty.setPadding(dp(6),dp(20),dp(6),0);rows.addView(empty);
   }else{
    LinearLayout controls=row();controls.setPadding(0,dp(2),0,dp(7));rows.addView(controls,new LinearLayout.LayoutParams(-1,dp(47)));
    TextView all=albumTab(UiText.t(R.string.album_play_all),()->startAlbum(chosen,false,0));
    TextView shuffle=albumTab(UiText.t(R.string.album_shuffle),()->startAlbum(chosen,true,0));
    LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(36),1);left.rightMargin=dp(8);
    controls.addView(all,left);controls.addView(shuffle,new LinearLayout.LayoutParams(0,dp(36),1));
    for(int i=0;i<chosen.tracks().size();i++){
     final int index=i;MusicAlbums.Track track=chosen.tracks().get(i);
     boolean active=chosen.id().equals(albumPlaybackId)&&sameVideo(track.url(),currentUrl);
     View line=addAlbumSheetTrack(rows,track.title(),track.artist(),track.art(),track.seconds(),index,active,()->{
      if(active){closeAlbumSheet(true);return;}startAlbum(chosen,false,index);
     });
     if(active)selected=line;
    }
   }
  }
  View target=selected;ScrollView sc=albumSheetScroll;
  sc.scrollTo(0,0);
  if(target!=null&&key.isEmpty())sc.post(()->{if(albumSheetScroll==sc&&albumSheetTabId.isEmpty())sc.smoothScrollTo(0,Math.max(0,target.getTop()-dp(12)));});
 }
 private View addAlbumSheetTrack(LinearLayout rows,String title,String artist,String art,long seconds,int index,boolean active,Runnable tap){
  LinearLayout line=row();line.setPadding(dp(8),dp(6),dp(5),dp(6));line.setGravity(Gravity.CENTER_VERTICAL);
  setIconRipple(line,active?0xff3b5c61:0xff263540,13);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(68));lp.bottomMargin=dp(6);rows.addView(line,lp);
  ImageView image=albumThumb(art);line.addView(image,new LinearLayout.LayoutParams(dp(49),dp(49)));
  LinearLayout text=column();text.setPadding(dp(10),0,dp(5),0);line.addView(text,new LinearLayout.LayoutParams(0,-2,1));
  TextView heading=label(title,14,active?0xffa7f1d8:ink);heading.setTypeface(null,Typeface.BOLD);heading.setMaxLines(2);heading.setEllipsize(TextUtils.TruncateAt.END);text.addView(heading);
  TextView by=label(artist+(seconds>0?" · "+formatDuration(seconds):""),12,0xffb6c3cf);by.setSingleLine(true);by.setEllipsize(TextUtils.TruncateAt.END);text.addView(by);
  TextView badge=label(active?"▶":Integer.toString(index+1),14,active?0xff9eeacb:0xffb6c3cf);badge.setGravity(Gravity.CENTER);line.addView(badge,new LinearLayout.LayoutParams(dp(30),dp(40)));
  line.setSelected(active);line.setOnClickListener(v->tap.run());return line;
 }
 private void positionMusicLyrics(){
  if(albumLyricNow==null||albumArtSpace==null)return;
  View art=playingMusic?albumCover:albumVideoSpace;
  int gap=Math.max(0,(albumArtSpace.getHeight()-art.getHeight())/2);
  FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)albumLyricNow.getLayoutParams();
  int bottom=gap+dp(full&&musicFullscreenChrome?94:9);
  if(p.bottomMargin!=bottom){p.bottomMargin=bottom;albumLyricNow.setLayoutParams(p);}
  if(albumArtSpace.getChildAt(albumArtSpace.getChildCount()-1)!=albumLyricNow)albumLyricNow.bringToFront();
 }
 private void openAlbumLyrics(){
  if(!albumPlayerMode())return;
  musicLyricsOn=!musicLyricsOn;
  if(!musicLyricsOn){cancelMusicLyrics();albumLyricNow.setVisibility(View.GONE);}
  else{musicLyricsKey="";prepareMusicLyrics();ui.removeCallbacks(musicLyricTicker);ui.post(musicLyricTicker);}
  paintAlbumTab(albumLyricsTab,musicLyricsOn,true);
 }
 private void cancelMusicLyrics(){
  musicLyricsGeneration++;
  if(musicLyricsJob!=null)musicLyricsJob.cancel(true);
  musicLyricsJob=null;musicLyricsKey="";albumLyricsTimeline=null;musicLyricsPlain="";musicLyricsNotice="";
  ui.removeCallbacks(musicLyricTicker);
 }
 private void editMusicLyrics(){
  if(!albumPlayerMode()||currentUrl==null)return;
  String id=shortVideoKey(currentUrl);if(!MusicAlbums.validId(id))return;
  EditText input=new EditText(this);input.setGravity(Gravity.TOP);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60000)});input.setMinLines(5);
  input.setHint(UiText.t(R.string.music_lyrics_lrc_hint));input.setText(getSharedPreferences("album_lyrics",0).getString(id,""));
  new AlertDialog.Builder(this).setTitle(UiText.t(R.string.album_lyrics_add)).setView(input).setNegativeButton(UiText.t(R.string.ui_close),null)
    .setPositiveButton(android.R.string.ok,(d,w)->{getSharedPreferences("album_lyrics",0).edit().putString(id,input.getText().toString().strip()).apply();if(albumPlayerMode()&&sameVideo(currentUrl,"https://www.youtube.com/watch?v="+id)){musicLyricsOn=true;cancelMusicLyrics();prepareMusicLyrics();ui.post(musicLyricTicker);}}).show();
 }
 private void prepareMusicLyrics(){
  if(!musicLyricsOn||!albumPlayerMode()||currentUrl==null)return;
  String id=shortVideoKey(currentUrl);if(!MusicAlbums.validId(id))return;
  if(id.equals(musicLyricsKey))return;
  if(current==null){musicLyricsNotice=UiText.t(R.string.album_lyrics_loading);return;}
  cancelMusicLyrics();musicLyricsKey=id;long ticket=musicLyricsGeneration;
  String saved=getSharedPreferences("album_lyrics",0).getString(id,"");
  if(!saved.isBlank()){
   albumLyricsTimeline=MusicLyricLines.parseLrc(saved);
   if(albumLyricsTimeline.size()==0){albumLyricsTimeline=null;musicLyricsPlain=MusicLyricLines.twoLines(saved);}
   return;
  }
  if(current.getSubtitles()==null||current.getSubtitles().isEmpty()||PlaybackService.accessDenied()){
   musicLyricsNotice=UiText.t(R.string.music_lyrics_unavailable);return;
  }
  SubtitlesStream source=null;
  for(var track:current.getSubtitles())if(track!=null&&track.getContent()!=null&&!track.getContent().isBlank()){
   if(source==null||source.isAutoGenerated()&&!track.isAutoGenerated())source=track;
  }
  if(source==null){musicLyricsNotice=UiText.t(R.string.music_lyrics_unavailable);return;}
  SubtitlesStream chosen=source;musicLyricsNotice=UiText.t(R.string.album_lyrics_loading);
  musicLyricsJob=social.submit(()->{
   try{
    CaptionTimeline timeline=CaptionTimeline.parse(CaptionController.fetch(chosen));
    ui.post(()->{if(musicLyricsGeneration!=ticket||!id.equals(musicLyricsKey)||!musicLyricsOn)return;
     albumLyricsTimeline=timeline.size()>0?timeline:null;musicLyricsNotice=timeline.size()>0?"":UiText.t(R.string.music_lyrics_unavailable);renderMusicLyrics();
    });
   }catch(Exception error){ui.post(()->{if(musicLyricsGeneration==ticket&&id.equals(musicLyricsKey)){musicLyricsNotice=UiText.t(R.string.music_lyrics_unavailable);renderMusicLyrics();}});}
  });
 }
 private void renderMusicLyrics(){
  if(albumLyricNow==null)return;
  if(!musicLyricsOn||!albumPlayerMode()){albumLyricNow.setVisibility(View.GONE);return;}
  prepareMusicLyrics();var p=PlaybackService.player;
  String text;
  if(albumLyricsTimeline!=null)text=p!=null&&changedPlayback?MusicLyricLines.current(albumLyricsTimeline,Math.max(0,p.getCurrentPosition())):"";
  else text=!musicLyricsPlain.isBlank()?musicLyricsPlain:musicLyricsNotice;
  setIfChanged(albumLyricNow,text);albumLyricNow.setVisibility(text.isBlank()?View.GONE:View.VISIBLE);positionMusicLyrics();
 }
 private void layoutAlbumPlayer(){
  if(albumArtwork==null)return;
  boolean landscape=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
  boolean cinema=albumPlayerMode()&&full;
  if(!cinema)musicFullscreenChrome=false;
  albumTop.setVisibility(cinema?View.GONE:View.VISIBLE);
  albumMode.setVisibility(cinema?View.GONE:View.VISIBLE);
  albumWords.setVisibility(cinema?View.GONE:View.VISIBLE);
  albumArtwork.setPadding(cinema?0:dp(20),cinema?0:dp(8),cinema?0:dp(20),cinema?0:dp(14));
  albumArtwork.setBackground(cinema?new android.graphics.drawable.ColorDrawable(Color.BLACK):new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff354353,0xff1b232e,0xff101319}));
  musicFullControls.setVisibility(cinema&&musicFullscreenChrome?View.VISIBLE:View.GONE);
  albumPlayerBody.setOrientation(landscape&&!cinema?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
  if(cinema){albumArtSpace.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));return;}
  albumArtSpace.setLayoutParams(new LinearLayout.LayoutParams(landscape?0:-1,landscape?-1:0,1));
  albumWords.setLayoutParams(new LinearLayout.LayoutParams(landscape?0:-1,landscape?-1:-2,landscape?1:0));
  albumWords.setPadding(landscape?dp(18):0,dp(8),0,0);
 }
 private final ArrayList<LongEntry> unshuffledMusic=new ArrayList<>();
 private void toggleAlbumShuffle(){
  if(!musicContext||longIndex<0||longIndex>=longQueue.size()||currentUrl==null||longQueue.size()<2)return;
  if(albumPlaybackId==null){
   LongEntry currentEntry=longQueue.get(longIndex);
   if(!albumShuffleOn){
    unshuffledMusic.clear();unshuffledMusic.addAll(longQueue);
    longQueue.remove(longIndex);Collections.shuffle(longQueue);longQueue.add(0,currentEntry);longIndex=0;albumShuffleOn=true;
   }else{
    ArrayList<LongEntry> next=new ArrayList<>(unshuffledMusic.isEmpty()?longQueue:unshuffledMusic);
    for(LongEntry entry:longQueue)if(next.stream().noneMatch(old->sameVideo(old.url(),entry.url())))next.add(entry);
    longQueue.clear();longQueue.addAll(next);for(int i=0;i<longQueue.size();i++)if(sameVideo(longQueue.get(i).url(),currentEntry.url())){longIndex=i;break;}
    albumShuffleOn=false;unshuffledMusic.clear();
   }
   nextRelated=null;refreshLongNavigation();offerMediaNavigation();albumArtworkKey=null;updateAlbumArtwork();return;
  }
  var album=MusicAlbums.find(this,albumPlaybackId);if(album==null||album.tracks().size()<2)return;
  albumShuffleOn=!albumShuffleOn;
  List<MusicAlbums.Track> tracks=MusicAlbums.order(album,albumShuffleOn,new Random());
  int at=-1;for(int i=0;i<tracks.size();i++)if(sameVideo(tracks.get(i).url(),currentUrl)){at=i;break;}
  if(at<0)return;
  if(albumShuffleOn){var chosen=tracks.remove(at);tracks.add(0,chosen);at=0;}
  longQueue.clear();for(var track:tracks)longQueue.add(new LongEntry(track.url(),true));longIndex=at;
  refreshLongNavigation();offerMediaNavigation();albumArtworkKey=null;updateAlbumArtwork();
 }
 private void updateAlbumArtwork(){
  if(albumArtwork==null)return;
  boolean show=albumPlayerMode();
  albumArtwork.setVisibility(show?View.VISIBLE:View.GONE);
  placeAlbumVideo(show);
  if(!show){albumArtworkKey=null;albumCached=null;closeAlbumSheet(false);albumLyricNow.setVisibility(View.GONE);ui.removeCallbacks(musicLyricTicker);return;}
  String key=albumPlaybackId+":"+longIndex+":"+longQueue.size();
  if(!key.equals(albumArtworkKey)){
   albumArtworkKey=key;albumCached=MusicAlbums.find(this,albumPlaybackId);
   setIfChanged(albumNowName,(albumCached==null?UiText.t(R.string.music_now_playing):albumCached.name())+" · "+Math.max(1,longIndex+1)+"/"+Math.max(1,longQueue.size()));
  }
  MusicAlbums.Track song=null;
  if(albumCached!=null&&currentUrl!=null)for(var t:albumCached.tracks())if(sameVideo(t.url(),currentUrl)){song=t;break;}
  if(song==null&&currentUrl!=null)song=musicQueueInfo(currentUrl);
  setIfChanged(albumNowTitle,current!=null?displayTitle(current):song==null?UiText.t(R.string.ui_loading_video):song.title());
  setIfChanged(albumNowArtist,current!=null?Objects.toString(current.getUploaderName(),""):song==null?"":song.artist());
  String art=current!=null?thumb(current.getThumbnails()):song==null?"":song.art();
  if(!Objects.equals(albumCover.getTag(),art)){albumCover.setImageDrawable(null);loadThumbnail(albumCover,art);}
  var p=PlaybackService.player;
  boolean ready=changedPlayback&&p!=null&&p.getMediaItemCount()>0;
  boolean running=ready&&p.getPlayWhenReady()&&p.getPlaybackState()!=Player.STATE_ENDED&&p.getPlayerError()==null;
  boolean refused=PlaybackService.accessDenied();
  paintAlbumButton(albumPlay,running?NavIcon.PAUSE:NavIcon.PLAY,UiText.t(R.string.ui_playback),false,!refused&&(ready||current!=null),true);
  paintAlbumButton(albumPrevious,NavIcon.PREVIOUS,UiText.t(R.string.ui_previous_video),false,AlbumQueuePolicy.target(longQueue.size(),longIndex,-1,albumRepeatMode)>=0,false);
  paintAlbumButton(albumNext,NavIcon.NEXT,UiText.t(R.string.ui_next_video),false,AlbumQueuePolicy.target(longQueue.size(),longIndex,1,albumRepeatMode)>=0||albumPlaybackId==null&&albumRepeatMode!=AlbumQueuePolicy.ALL&&nextRelated!=null,false);
  paintAlbumButton(albumShuffle,NavIcon.SHUFFLE,UiText.t(albumShuffleOn?R.string.album_shuffle_on:R.string.album_shuffle_off),albumShuffleOn,longQueue.size()>1,false);
  paintAlbumButton(albumRepeat,albumRepeatMode==AlbumQueuePolicy.ONE?NavIcon.REPEAT_ONE:NavIcon.REPEAT,UiText.t(albumRepeatMode==AlbumQueuePolicy.ONE?R.string.album_repeat_one:albumRepeatMode==AlbumQueuePolicy.ALL?R.string.album_repeat_all:R.string.album_repeat_off),albumRepeatMode!=AlbumQueuePolicy.OFF,true,false);
  boolean modeReady=current!=null&&!refused&&audioSwitch.getVisibility()==View.VISIBLE;
  paintAlbumTab(albumQueueTab,albumSheet!=null&&!albumSheetClosing,true);
  paintAlbumTab(albumLyricsTab,musicLyricsOn,true);
  paintAlbumTab(albumAudioTab,playingMusic,modeReady||playingMusic);
  paintAlbumTab(albumVideoTab,!playingMusic,modeReady||!playingMusic);
  long duration=ready&&p.getDuration()>0?p.getDuration():song==null?0:Math.max(0,song.seconds())*1000;
  long position=ready?Math.max(0,p.getCurrentPosition()):0;
  albumSeek.setEnabled(ready&&duration>0&&p.isCurrentMediaItemSeekable());
  musicFullSeek.setEnabled(albumSeek.isEnabled());
  if(!musicFullSeeking)musicFullSeek.setProgress(duration>0?(int)Math.min(1000,position*1000/duration):0);
  setIfChanged(musicFullTitle,albumNowTitle.getText().toString());
  paintAlbumButton(musicFullPlay,running?NavIcon.PAUSE:NavIcon.PLAY,UiText.t(R.string.ui_playback),false,albumPlay.isEnabled(),true);
  paintAlbumButton(musicFullPrev,NavIcon.PREVIOUS,UiText.t(R.string.ui_previous_video),false,albumPrevious.isEnabled(),false);
  paintAlbumButton(musicFullNext,NavIcon.NEXT,UiText.t(R.string.ui_next_video),false,albumNext.isEnabled(),false);
  if(!albumSeeking){
   albumSeek.setProgress(duration>0?(int)Math.min(1000,position*1000/duration):0);
   setIfChanged(albumElapsed,formatDuration(position/1000));
  }
  setIfChanged(albumDuration,formatDuration(duration/1000));
  String message=watchStatus==null?"":watchStatus.getText().toString();
  if(message.equals(UiText.t(R.string.ui_audio_only_playback)))message="";
  if(refused)message=UiText.t(PlaybackService.advancingAfterRefusal()?R.string.album_refused_advancing:PlaybackService.accessExpiryExhausted()?R.string.album_expired_saved:R.string.album_refused_saved);
  albumStatus.setVisibility(message.isBlank()?View.GONE:View.VISIBLE);setIfChanged(albumStatus,message);
  if(musicLyricsOn){renderMusicLyrics();ui.removeCallbacks(musicLyricTicker);ui.postDelayed(musicLyricTicker,150);}
 }
 private MusicAlbums.Track musicTrack(StreamInfoItem item){
  String id=shortVideoKey(item.getUrl());
  return !MusicAlbums.validId(id)||isLiveItem(item)||isShort(item)?null:
      new MusicAlbums.Track(id,item.getName(),item.getUploaderName(),thumb(item.getThumbnails()),item.getDuration());
 }
 private ImageButton albumIcon(StreamInfoItem item){
  ImageButton b=topIcon(NavIcon.ADD_ALBUM,UiText.t(R.string.album_add),()->{
   if(tab==MUSIC)chooseAlbum(musicTrack(item));
  });
  b.setPadding(dp(10),dp(10),dp(10),dp(10));return b;
 }
 private void addCurrentToAlbum(){
  if(!isMusicAlbumContext()||current==null||isLive(current)||!MusicAlbums.validId(current.getId()))return;
  chooseAlbum(new MusicAlbums.Track(current.getId(),displayTitle(current),current.getUploaderName(),thumb(current.getThumbnails()),current.getDuration()));
 }
 private void chooseAlbum(MusicAlbums.Track track){
  if(tab!=MUSIC||track==null)return;
  List<MusicAlbums.Album> albums=MusicAlbums.all(this);
  String[] choices=new String[albums.size()+1];choices[0]="+  "+UiText.t(R.string.album_new);
  for(int i=0;i<albums.size();i++)choices[i+1]=albums.get(i).name()+"  ·  "+getString(R.string.album_count,albums.get(i).tracks().size());
  PanelUi.menu(this,UiText.t(R.string.album_choose),choices,-1,i->{
   if(i==0){albumNameDialog(null,track);return;}
   boolean added=MusicAlbums.add(this,albums.get(i-1).id(),track);
   Toast.makeText(this,UiText.t(added?R.string.album_added:R.string.album_exists),Toast.LENGTH_SHORT).show();
   refreshAlbumBrowser();
  },this::restorePlaybackBars);
 }
 private void albumNameDialog(MusicAlbums.Album existing,MusicAlbums.Track first){
  EditText input=new EditText(this);input.setSingleLine(true);input.setHint(UiText.t(R.string.album_name));input.setTextColor(ink);input.setHintTextColor(muted);
  input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
  if(existing!=null){input.setText(existing.name());input.selectAll();}
  LinearLayout box=column();box.setPadding(dp(18),dp(8),dp(18),0);box.addView(input,new LinearLayout.LayoutParams(-1,-2));
  AlertDialog d=new AlertDialog.Builder(this).setTitle(UiText.t(existing==null?R.string.album_new:R.string.album_rename)).setView(box)
     .setNegativeButton(UiText.t(R.string.ui_close),null).setPositiveButton(UiText.t(existing==null?R.string.album_create:R.string.album_rename),null).create();
  d.setOnDismissListener(x->restorePlaybackBars());d.show();
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String name=input.getText().toString();
   boolean ok=existing==null?MusicAlbums.create(this,name,first)!=null:MusicAlbums.rename(this,existing.id(),name);
   if(!ok){input.setError(UiText.t(R.string.album_bad_name));return;}
   d.dismiss();if(first!=null)Toast.makeText(this,UiText.t(R.string.album_added),Toast.LENGTH_SHORT).show();refreshAlbumBrowser();
  });
 }
 private void refreshAlbumBrowser(){if(albumsPage&&tab==MUSIC&&!watching)showAlbums(albumShownId);}
 private void showAlbums(String id){
  if(tab!=MUSIC)return;
  ++request;startFeed("");albumsPage=true;albumShownId=id;bindRefresh(()->showAlbums(albumShownId));
  channelOpen=false;browsingFollows=false;browsingHype=false;browsingLive=false;
  MusicAlbums.Album chosen=id==null?null:MusicAlbums.find(this,id);
  if(id!=null&&chosen==null){showAlbums(null);return;}
  LinearLayout body=column();body.setPadding(dp(12),dp(7),dp(12),dp(18));results.addView(body,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout top=row();body.addView(top);
  top.addView(topIcon(NavIcon.BACK,UiText.t(R.string.ui_back),()->{if(chosen==null)selectTab(MUSIC);else showAlbums(null);}),new LinearLayout.LayoutParams(dp(42),dp(42)));
  TextView heading=label(chosen==null?UiText.t(R.string.my_albums):chosen.name(),23,ink);heading.setTypeface(null,Typeface.BOLD);heading.setMaxLines(2);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
  if(chosen==null){
   top.addView(topIcon(NavIcon.ADD_ALBUM,UiText.t(R.string.album_new),()->albumNameDialog(null,null)),new LinearLayout.LayoutParams(dp(48),dp(48)));
   List<MusicAlbums.Album> albums=MusicAlbums.all(this);
   if(albums.isEmpty()){TextView empty=label(UiText.t(R.string.album_empty),15,muted);empty.setGravity(Gravity.CENTER);empty.setPadding(0,dp(46),0,dp(15));body.addView(empty);button(body,"+ "+UiText.t(R.string.album_new),()->albumNameDialog(null,null),false);}
   LinearLayout listing=column();body.addView(listing);
   inlineLibrary=new InlineLibraryEdit(this,scroll,listing,feed,null,ids->MusicAlbums.deleteAll(this,ids),ids->MusicAlbums.reorder(this,ids),this::refreshInlineAlbums);
   for(var a:albums){
    LinearLayout line=row();line.setPadding(dp(5),dp(10),dp(5),dp(10));setIconRipple(line,Color.TRANSPARENT,13);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(3);listing.addView(line,lp);
    line.addView(albumThumb(a.tracks().isEmpty()?"":a.tracks().get(0).art()),new LinearLayout.LayoutParams(dp(72),dp(72)));
    LinearLayout words=column();words.setPadding(dp(12),0,dp(7),0);line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
    TextView title=label(a.name(),17,ink);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);words.addView(title);words.addView(label(getString(R.string.album_count,a.tracks().size()),13,muted));
    inlineLibrary.add(a.id(),line,()->showAlbums(a.id()));
   }
   return;
  }
  top.addView(topIcon(NavIcon.MORE,UiText.t(R.string.album_rename),()->albumMenu(chosen)),new LinearLayout.LayoutParams(dp(44),dp(44)));
  LinearLayout hero=row();hero.setGravity(Gravity.CENTER_VERTICAL);hero.setPadding(dp(14),dp(14),dp(14),dp(14));
  hero.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff483044,0xff22212c}));hero.setClipToOutline(true);
  LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(8);hp.bottomMargin=dp(10);body.addView(hero,hp);
  hero.addView(albumThumb(chosen.tracks().isEmpty()?"":chosen.tracks().get(0).art()),new LinearLayout.LayoutParams(dp(110),dp(110)));
  LinearLayout words=column();words.setPadding(dp(14),0,0,0);hero.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  TextView name=label(chosen.name(),20,Color.WHITE);name.setTypeface(null,Typeface.BOLD);name.setMaxLines(3);words.addView(name);words.addView(label(getString(R.string.album_count,chosen.tracks().size()),14,0xffded2e4));
  LinearLayout controls=row();body.addView(controls);Button all=albumPlayButton(controls,NavIcon.PLAY,R.string.album_play_all,()->{var latest=MusicAlbums.find(this,chosen.id());if(latest!=null)startAlbum(latest,false,0);},true);
  Button shuffle=albumPlayButton(controls,NavIcon.SHUFFLE,R.string.album_shuffle,()->{var latest=MusicAlbums.find(this,chosen.id());if(latest!=null)startAlbum(latest,true,0);},false);
  all.setEnabled(!chosen.tracks().isEmpty());shuffle.setEnabled(!chosen.tracks().isEmpty());
  if(chosen.tracks().isEmpty())body.addView(label(UiText.t(R.string.album_tracks_empty),14,muted));
  LinearLayout listing=column();body.addView(listing);
  inlineLibrary=new InlineLibraryEdit(this,scroll,listing,feed,chosen.id(),ids->MusicAlbums.removeAll(this,chosen.id(),ids),ids->MusicAlbums.reorderTracks(this,chosen.id(),ids),this::refreshInlineAlbums);
  for(int i=0;i<chosen.tracks().size();i++){
   MusicAlbums.Track track=chosen.tracks().get(i);
   Runnable open=()->{var latest=MusicAlbums.find(this,chosen.id());if(latest!=null)for(int j=0;j<latest.tracks().size();j++)if(latest.tracks().get(j).id().equals(track.id())){startAlbum(latest,false,j);break;}};
   LinearLayout line=albumTrackRow(listing,track,i+1,open);
   inlineLibrary.add(track.id(),line,open);
  }
 }
 private void refreshInlineAlbums(){int y=scroll.getScrollY();albumCached=null;albumArtworkKey=null;refreshAlbumBrowser();scroll.post(()->scroll.scrollTo(0,y));}
 private void openAlbumManager(String id){
  List<LibraryManager.Entry> rows=new ArrayList<>();
  if(id==null){
   for(var a:MusicAlbums.all(this))rows.add(new LibraryManager.Entry(a.id(),a.name(),getString(R.string.album_count,a.tracks().size())));
   LibraryManager.show(this,UiText.t(R.string.manage_albums),rows,false,ids->MusicAlbums.deleteAll(this,ids),
     ids->MusicAlbums.reorder(this,ids),this::refreshAlbumManager);
  }else{
   MusicAlbums.Album album=MusicAlbums.find(this,id);if(album==null)return;
   for(var t:album.tracks())rows.add(new LibraryManager.Entry(t.id(),t.title(),t.artist()));
   LibraryManager.show(this,UiText.t(R.string.manage_tracks),rows,false,ids->MusicAlbums.removeAll(this,id,ids),
     ids->MusicAlbums.reorderTracks(this,id,ids),this::refreshAlbumManager);
  }
 }
 private void refreshAlbumManager(){albumCached=null;albumArtworkKey=null;refreshAlbumBrowser();restorePlaybackBars();}
 private ImageView albumThumb(String art){
  ImageView image=new ImageView(this);image.setBackground(shape(0xff39313e,10));image.setClipToOutline(true);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
  if(art==null||art.isBlank()){image.setImageDrawable(new NavIcon(NavIcon.ALBUM,0xffbda9c2));image.setPadding(dp(10),dp(10),dp(10),dp(10));image.setScaleType(ImageView.ScaleType.FIT_CENTER);}
  else loadThumbnail(image,art);
  return image;
 }
 private Button albumPlayButton(LinearLayout parent,int kind,int text,Runnable action,boolean primary){
  Button b=button(parent,UiText.t(text),action,true);b.setTextSize(14);b.setTextColor(Color.WHITE);setIconRipple(b,primary?0xffba425e:0xff34303c,24);
  NavIcon icon=new NavIcon(kind,Color.WHITE);icon.setBounds(0,0,dp(21),dp(21));b.setCompoundDrawables(icon,null,null,null);b.setCompoundDrawablePadding(dp(7));
  b.setGravity(Gravity.CENTER);LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)b.getLayoutParams();lp.height=dp(48);lp.weight=1;lp.width=0;lp.setMargins(dp(3),dp(2),dp(3),dp(8));return b;
 }
 private LinearLayout albumTrackRow(LinearLayout parent,MusicAlbums.Track track,int n,Runnable play){
  LinearLayout row=row();row.setPadding(0,dp(7),0,dp(7));row.setMinimumHeight(dp(64));parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
  TextView index=label(Integer.toString(n),12,muted);index.setGravity(Gravity.CENTER);row.addView(index,new LinearLayout.LayoutParams(dp(25),-2));
  row.addView(albumThumb(track.art()),new LinearLayout.LayoutParams(dp(55),dp(55)));
  LinearLayout words=column();words.setPadding(dp(9),0,dp(5),0);row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  TextView title=label(track.title(),15,ink);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);words.addView(title);
  TextView sub=label(track.artist(),12,muted);sub.setSingleLine();sub.setEllipsize(TextUtils.TruncateAt.END);words.addView(sub);
  if(track.seconds()>0){TextView time=label(formatDuration(track.seconds()),12,muted);row.addView(time);}
  setIconRipple(row,Color.TRANSPARENT,9);row.setFocusable(true);row.setOnClickListener(v->play.run());return row;
 }
 private void albumMenu(MusicAlbums.Album album){
  PanelUi.menu(this,album.name(),new String[]{UiText.t(R.string.album_rename),UiText.t(R.string.album_delete)},-1,i->{
   if(i==0)albumNameDialog(album,null);
   else PanelUi.show(this,new AlertDialog.Builder(this).setTitle(UiText.t(R.string.album_delete)).setMessage(UiText.t(R.string.album_delete_confirm))
     .setNegativeButton(UiText.t(R.string.ui_close),null).setPositiveButton(UiText.t(R.string.album_delete),(d,w)->{MusicAlbums.delete(this,album.id());showAlbums(null);}).setOnDismissListener(d->restorePlaybackBars()));
  },this::restorePlaybackBars);
 }
 private void startAlbum(MusicAlbums.Album album,boolean shuffle,int index){
  if((tab!=MUSIC&&!albumPlayerMode())||album.tracks().isEmpty())return;
  List<MusicAlbums.Track> tracks=MusicAlbums.order(album,shuffle,new Random());
  if(index<0||index>=tracks.size())return;
  boolean preferred=albumPlayerMode()?albumAudioPreferred:true;
  closeAlbumSheet(false);PlaybackService.resetAlbumRefusals();
  clearLongQueue();albumAudioPreferred=preferred;albumPlaybackId=album.id();albumShuffleOn=shuffle;
  for(var song:tracks)longQueue.add(new LongEntry(song.url(),true));longIndex=index;
  open(longQueue.get(index).url(),true,null,-1,false,Boolean.FALSE,true);
 }
 private void renderAlbumQueue(){
  var album=MusicAlbums.find(this,albumPlaybackId);
  TextView heading=label(album==null?UiText.t(R.string.album_queue):album.name()+" · "+UiText.t(R.string.album_queue),18,ink);
  heading.setTypeface(null,Typeface.BOLD);heading.setPadding(0,dp(16),0,dp(6));related.addView(heading);
  for(int i=0;i<longQueue.size();i++){
   int index=i;LongEntry e=longQueue.get(i);MusicAlbums.Track track=null;
   if(album!=null)for(var x:album.tracks())if(sameVideo(x.url(),e.url())){track=x;break;}
   if(track==null)continue;
   LinearLayout line=albumTrackRow(related,track,i+1,()->{longIndex=index;open(e.url(),true,null,-1,false,Boolean.FALSE,true);});
   if(i==longIndex){line.setBackground(shape(0xff352635,9));line.setSelected(true);}
  }
 }
 private void showMusic(){
  status.setText(musicUsedGeneral?UiText.t(R.string.ui_recommended_music_includes_videos):UiText.t(R.string.ui_recommended_music));
  renderMusicBatch(0,0);
 }
 private void renderMusicBatch(int first,int emptyPages){
  int end=Math.min(musicCache.size(),first+20);
  if(first<end)render(results,musicCache.subList(first,end),null,true,true);
  if(end<musicCache.size())new AutoTail(results,scroll,tail->{
   tail.remove();renderMusicBatch(end,emptyPages);
  });
  else appendMusicPages(emptyPages);
 }
 private void appendMusicPages(int emptyPages){
  if(musicPages.isEmpty()||emptyPages>=Math.max(3,musicPages.size()))return;
  new AutoTail(results,scroll,tail->{
   MusicLane lane=musicPages.peekFirst();
   if(lane==null){tail.remove();return;}
   var page=lane.next;
   final int epoch=recommendationEpoch;
   discoveryIO.execute(()->{
    if(epoch!=recommendationEpoch)return;
    try{
     var data=Extractor.more(lane.term,lane.filter,page);
     ui.post(()->{
      if(epoch!=recommendationEpoch||!tail.alive()||tab!=MUSIC||musicPages.peekFirst()!=lane)return;
      tail.remove();musicPages.removeFirst();
      if(nextDistinct(page,data.getNextPage())){lane.next=data.getNextPage();musicPages.addLast(lane);}
      Set<String> seen=videoKeys(musicCache);
      List<InfoItem> more=new ArrayList<>();
      for(InfoItem item:data.getItems())if(musicRecommendation(item)&&seen.add(videoKey(item)))more.add(item);
      int first=musicCache.size();musicCache.addAll(more);LandingSnapshot.save(this,MUSIC,musicCache);renderMusicBatch(first,more.isEmpty()?emptyPages+1:0);
     });
    }catch(Exception e){ui.post(tail::failed);}
   });
  });
 }
 private BackupPanel backupPanel;
 private void showUserDataBackup(){if(backupPanel==null)backupPanel=new BackupPanel(this);backupPanel.show();}
 void onSubscriptionsImported(){
  recommendationRevision++;recommendationEpoch++;followFeedDirty=browsingFollows;
  followHomeKey="";followHomeReady=false;followHomeLoading=false;followHomeGeneration++;
  FollowJob.schedule(this);updateAlertBell();updateFullscreenActions();
  // Refresh the existing visible home/subscription view without clearing stored history or albums.
  if(!watching&&(browsingFollows||(tab==HOME&&activeLanding(HOME)))){
   closeSettings();if(browsingFollows)openFollows(false);else selectTab(HOME);
  }
 }
 void onUserDataRestored(){
  recommendationRevision++;recommendationEpoch++;sessionPlayed.clear();
  Arrays.fill(landingLoading,false);Arrays.fill(landingFetchedAt,0);cachedHome.clear();cachedShorts.clear();musicCache.clear();homeUnshown.clear();homePages.clear();musicPages.clear();LandingSnapshot.clear(this);
  shortMoreFlow=null;shortRetryFlow=null;albumCached=null;albumArtworkKey=null;
  FollowJob.schedule(this);updateAlertBell();updateFullscreenActions();
  closeSettings();if(!watching)selectTab(tab);
 }
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
  super.onActivityResult(requestCode,resultCode,data);
  if(backupPanel==null&&(requestCode==BackupPanel.IMPORT||requestCode==BackupPanel.EXPORT||requestCode==BackupPanel.SCAN||requestCode==BackupPanel.NEWPIPE))backupPanel=new BackupPanel(this);
  if(backupPanel!=null)backupPanel.result(requestCode,resultCode,data);
 }
 private void maybeRecommendationConsent(){
  if(isFinishing()||isDestroyed()||!resumed||InterestProfile.decided(getPreferences(0))||recommendationConsentDialog!=null)return;
  recommendationConsentDialog=new AlertDialog.Builder(this).setTitle(UiText.t(R.string.recommend_consent_title)).setMessage(UiText.t(R.string.recommend_consent_detail))
    .setNegativeButton(UiText.t(R.string.recommend_no),(d,w)->setRecommendationConsent(false))
    .setPositiveButton(UiText.t(R.string.recommend_yes),(d,w)->setRecommendationConsent(true)).setCancelable(false).create();
  recommendationConsentDialog.setOnDismissListener(d->recommendationConsentDialog=null);recommendationConsentDialog.show();
 }
 private void setRecommendationConsent(boolean on){
  InterestProfile.setEnabled(getPreferences(0),on);recommendationRevision++;recommendationEpoch++;
  Arrays.fill(landingLoading,false);Arrays.fill(landingFetchedAt,0);cachedHome.clear();cachedShorts.clear();musicCache.clear();homeUnshown.clear();homePages.clear();musicPages.clear();LandingSnapshot.clear(this);
  shortMoreFlow=null;shortRetryFlow=null;
  if(!watching&&settingsPage==null&&tab>=HOME&&tab<=MUSIC&&activeLanding(tab))loadLanding(false);
 }
 private Set<String> recentPlayedIds(){Set<String> ids=InterestProfile.recentIds(getPreferences(0));ids.addAll(sessionPlayed);return ids;}
 private void rememberRecommendedId(String url){String id=FeedRotation.publicId(url);if(id.isEmpty())return;sessionPlayed.add(id);InterestProfile.rememberId(getPreferences(0),id);}
 private List<InfoItem> recommendRelated(StreamInfo info){
  Set<String> seen=recentPlayedIds();seen.add(FeedRotation.publicId(info.getUrl()));
  return FeedRotation.unseen(List.of(distinct(info.getRelatedItems())),seen,Collections.emptySet(),MainActivity::videoKey,60);
 }
 private void recordInterest(String term){
  if(!InterestProfile.enabled(getPreferences(0)))return;
  recommendationRevision++;
  term=FeedRotation.cleanInterest(term);
  if(term.isEmpty())return;
  if(tab==MUSIC){InterestProfile.note(getPreferences(0),InterestProfile.MUSIC_SEARCH,Collections.singletonList(term));return;}
  InterestProfile.note(getPreferences(0),InterestProfile.SEARCH,Collections.singletonList(term));
  String key="local_interests";
  try{
   JSONArray old=new JSONArray(getPreferences(0).getString(key,"[]")),next=new JSONArray();
   next.put(term);
   for(int i=0;i<old.length()&&next.length()<20;i++){
    String prior=old.optString(i);
    if(!prior.equalsIgnoreCase(term))next.put(prior);
   }
   getPreferences(0).edit().putString(key,next.toString()).apply();
  }catch(JSONException ignored){}
 }
 private List<String> interestTerms(boolean shorts){
  if(!InterestProfile.enabled(getPreferences(0)))return FeedRotation.blendedTerms(shorts,ContentLocale.current(),new Random(),List.of(),List.of(),List.of());
  List<String> searched=InterestProfile.ranked(getPreferences(0),InterestProfile.SEARCH);
  List<String> personal=InterestProfile.ranked(getPreferences(0),InterestProfile.WATCH);
    List<FollowStore.Channel> followed=FollowStore.all(this);if(followed.size()>FollowBatch.SIZE)Collections.shuffle(followed,new Random());
  List<String> follows=new ArrayList<>();for(int i=0;i<Math.min(FollowBatch.SIZE,followed.size());i++)follows.add(followed.get(i).name);
  try{
   JSONArray saved=new JSONArray(getPreferences(0).getString("local_interests","[]"));
   if(searched.isEmpty())for(int i=0;i<saved.length();i++)searched.add(saved.optString(i));
  }catch(JSONException ignored){}
    return FeedRotation.blendedTerms(shorts,ContentLocale.current(),new Random(),personal,searched,follows);
 }
 private void observeInterest(){
  long now=SystemClock.elapsedRealtime();
  if(profileSeries!=series){profileSeries=series;profilePlayed=0;profileWeight=0;profileTick=now;}
  long dt=Math.min(1000,Math.max(0,now-profileTick));profileTick=now;
  if(!InterestProfile.enabled(getPreferences(0))||!resumed||!watching||musicContext||!changedPlayback||current==null||PlaybackService.player==null||!PlaybackService.player.isPlaying())return;
  var point=PlaybackService.active();
  if(point==null||!sameVideo(point.url(),currentUrl))return;
  profilePlayed+=dt;int weight=FeedRotation.watchWeight(profilePlayed,current.getDuration()*1000L,shortPlayback);if(weight<=profileWeight)return;int delta=weight-profileWeight;profileWeight=weight;recommendationRevision++;
  List<String> topics=new ArrayList<>();
  topics.add(displayTitle(current));topics.add(current.getUploaderName());
  if(current.getTags()!=null){int count=0;for(String tag:current.getTags()){if(FeedRotation.cleanInterest(tag).length()<3)continue;topics.add(tag);if(++count>=3)break;}}
  InterestProfile.note(getPreferences(0),InterestProfile.WATCH,topics,delta);
 }
 private CompletableFuture<List<InfoItem>> popularLane(){
  long now=SystemClock.elapsedRealtime();
  if(publicPopular!=null&&now-popularRequestedAt<120000)return publicPopular;
  popularRequestedAt=now;
  publicPopular=CompletableFuture.supplyAsync(()->{
   try{
    var kiosks=ContentLocale.YOUTUBE.getKioskList();
    List<String> candidates=new ArrayList<>();candidates.add("Trending");
    List<String> specific=new ArrayList<>(Arrays.asList("trending_gaming","trending_movies_and_shows","trending_podcasts_episodes"));
    Collections.shuffle(specific);candidates.add(specific.get(0));
    for(String id:candidates)try{
     if(!kiosks.getAvailableKiosks().contains(id))continue;
     var info=org.schabi.newpipe.extractor.kiosk.KioskInfo.getInfo(kiosks.getExtractorById(id,null));
     List<InfoItem> hits=new ArrayList<>(info.getRelatedItems());
     hits.removeIf(x->!(x instanceof StreamInfoItem)||isLiveItem(x));
     if(!hits.isEmpty()){android.util.Log.d("TubeFeed","public popular lane "+id+" items="+hits.size());return hits;}
    }catch(Exception ignored){}
   }catch(Exception ignored){}
   android.util.Log.d("TubeFeed","public popular feed unavailable; using popular search");
   return Collections.emptyList();
  },discoveryIO);
  return publicPopular;
 }
 private List<InfoItem> rotateLanding(int mode,List<List<InfoItem>> lanes,int count){
  String key="landing_last_ids_"+mode+"_"+ContentLocale.current().toLanguageTag();
  Set<String> previous=new HashSet<>(getPreferences(0).getStringSet(key,Collections.emptySet()));
  previous.addAll(videoKeys(landingItems(mode)));
  JSONArray watched=history();
  for(int i=0;i<watched.length();i++){
   JSONObject entry=watched.optJSONObject(i);
   if(entry!=null)previous.add(shortVideoKey(entry.optString("url")));
  }
  List<InfoItem> ranked=mode==MUSIC?FeedRotation.mix(lanes,previous,MainActivity::videoKey,count):FeedRotation.unseen(lanes,recentPlayedIds(),previous,MainActivity::videoKey,count);
  // When the public candidate pool repeats, vary the repeated tail without
  // displacing genuinely unseen items.
  int boundary=0;while(boundary<ranked.size()&&!previous.contains(videoKey(ranked.get(boundary))))boundary++;
  Collections.shuffle(ranked.subList(boundary,ranked.size()));
  if(!ranked.isEmpty()){
   Set<String> top=videoKeys(ranked);
   if(previous.size()<80)top.addAll(previous);
   getPreferences(0).edit().putStringSet(key,top).apply();
  }
  return ranked;
 }
 private void loadHome(long token,boolean reuse){
  if(reuse&&!cachedHome.isEmpty()){showHomeList(token);return;}
  final int epoch=recommendationEpoch;
  List<String> terms=interestTerms(false);
  var popular=popularLane();
  List<CompletableFuture<org.schabi.newpipe.extractor.search.SearchInfo>> jobs=new ArrayList<>();
  for(String term:terms)jobs.add(CompletableFuture.supplyAsync(()->{
   if(epoch!=recommendationEpoch)return null;
   try{return Extractor.searchPage(term,"videos");}catch(Exception e){return null;}
  },discoveryIO));
  for(var job:jobs)job.thenAccept(data->{if(data!=null)ui.post(()->{if(epoch==recommendationEpoch)seedLanding(HOME,data.getRelatedItems().stream().filter(item->item instanceof StreamInfoItem&&!isShort(item)).collect(java.util.stream.Collectors.toList()));});});
  CompletableFuture.allOf(jobs.toArray(new CompletableFuture<?>[0])).whenComplete((v,error)->ui.post(()->{
   if(isDestroyed()||epoch!=recommendationEpoch)return;
   if(error!=null){finishLanding(HOME,Collections.emptyList());return;}
   List<List<InfoItem>> lanes=new ArrayList<>();
   var pages=new LinkedHashMap<String,org.schabi.newpipe.extractor.Page>();
   for(int j=0;j<jobs.size();j++){
    var data=jobs.get(j).getNow(null);
    if(data==null)continue;
    List<InfoItem> entries=new ArrayList<>();
    for(InfoItem item:data.getRelatedItems()){
     if(item instanceof StreamInfoItem&&!isShort(item))entries.add(item);
     if(entries.size()>=28)break;
    }
    lanes.add(entries);
    if(data.hasNextPage())pages.put(terms.get(j),data.getNextPage());
   }
   List<InfoItem> publicHits=popular.getNow(Collections.emptyList()).stream().filter(x->x instanceof StreamInfoItem&&!isShort(x)).collect(java.util.stream.Collectors.toList());
   if(!publicHits.isEmpty())lanes.add(publicHits);
   List<InfoItem> fresh=rotateLanding(HOME,lanes,28);
   if(!fresh.isEmpty()){
    // Keep first-page results not chosen for the visible batch before paging.
    List<InfoItem> rest=FeedRotation.unseen(lanes,recentPlayedIds(),videoKeys(fresh),MainActivity::videoKey,196);
    Set<String> shown=videoKeys(fresh);if(landingSeeded[HOME])shown.addAll(videoKeys(cachedHome));rest.removeIf(item->shown.contains(videoKey(item)));
    homeUnshown.clear();homeUnshown.addAll(rest);
    homePages.clear();homePages.putAll(pages);lastLandingAt=SystemClock.elapsedRealtime();
   }
   finishLanding(HOME,fresh);
  }));
 }
 private void showHomeList(long token){
  status.setText(UiText.t(R.string.ui_recommended_videos_by_topic));
  addFollowHome();
  for(int i=0;i<cachedHome.size();i+=24)render(results,cachedHome.subList(i,Math.min(i+24,cachedHome.size())),null,false,true);
  appendHomePages(0);
 }
 private final List<InfoItem> homeUnshown=new ArrayList<>();
 private void appendHomePages(int blanks){
  if(!homeUnshown.isEmpty()){
   new AutoTail(results,scroll,tail->{
    tail.remove();
    int end=Math.min(24,homeUnshown.size());
    List<InfoItem> batch=new ArrayList<>(homeUnshown.subList(0,end));
    homeUnshown.subList(0,end).clear();
    Set<String> excluded=recentPlayedIds();batch.removeIf(x->excluded.contains(videoKey(x)));cachedHome.addAll(batch);LandingSnapshot.save(this,HOME,cachedHome);render(results,batch,null,false,true);appendHomePages(0);
   });
   return;
  }
  if(homePages.isEmpty()||blanks>=3)return;
  new AutoTail(results,scroll,tail->{
   if(homePages.isEmpty()){tail.remove();return;}
   String term=homePages.keySet().iterator().next();var page=homePages.get(term);
   final int epoch=recommendationEpoch;
   discoveryIO.execute(()->{
    if(epoch!=recommendationEpoch)return;
    try{
     var data=Extractor.more(term,"videos",page);
     ui.post(()->{
      if(epoch!=recommendationEpoch||!tail.alive()||!homePages.containsKey(term))return;
      tail.remove();homePages.remove(term);
      if(nextDistinct(page,data.getNextPage()))homePages.put(term,data.getNextPage());
      Set<String> already=videoKeys(cachedHome);already.addAll(recentPlayedIds());
      List<InfoItem> extra=new ArrayList<>();
      for(InfoItem item:data.getItems())if(item instanceof StreamInfoItem&&!isShort(item)&&already.add(videoKey(item)))extra.add(item);
      cachedHome.addAll(extra);LandingSnapshot.save(this,HOME,cachedHome);render(results,extra,null,false,true);appendHomePages(extra.isEmpty()?blanks+1:0);
     });
    }catch(Exception e){ui.post(tail::failed);}
   });
  });
 }
 private void renderRelated(LinearLayout dest,List<InfoItem> data,int start,boolean audio){
  int end=Math.min(data.size(),start+20);
  if(start>=end)return;
  render(dest,data.subList(start,end),null,audio,false);
  if(end<data.size())new AutoTail(dest,watchScroll,tail->{
   tail.remove();renderRelated(dest,data,end,audio);
  });
 }
 private boolean nearEnd(ScrollView v){
  View child=v.getChildCount()==0?null:v.getChildAt(0);
  return child!=null&&v.getHeight()>0&&child.getHeight()>0
      &&child.getHeight()-v.getHeight()-v.getScrollY()<=dp(210);
 }
 private AutoTail tailAt(LinearLayout list){
  int n=list.getChildCount();if(n==0)return null;
  Object tag=list.getChildAt(n-1).getTag();return tag instanceof AutoTail t?t:null;
 }
 private void considerTail(LinearLayout list,boolean swipe){
  AutoTail tail=tailAt(list);if(tail!=null)tail.consider(swipe);
 }
 private final class AutoTail {
  final LinearLayout list;final ScrollView viewport;final TextView marker;
  final java.util.function.Consumer<AutoTail> requestNext;
  boolean loading,error;
  long retryAfter;
  AutoTail(LinearLayout list,ScrollView viewport,java.util.function.Consumer<AutoTail> requestNext){
   this.list=list;this.viewport=viewport;this.requestNext=requestNext;
   marker=label("",13,muted);marker.setGravity(Gravity.CENTER);marker.setTag(this);marker.setVisibility(View.GONE);
   list.addView(marker,new LinearLayout.LayoutParams(-1,dp(38)));
   // Also handle a first page shorter than the viewport.
   viewport.postDelayed(()->consider(false),100);
  }
  boolean alive(){return !isDestroyed()&&marker.getParent()==list;}
  void consider(boolean swipe){
   if(!alive()||loading||!viewport.isShown()||drawer!=null||settingsPage!=null||commentSheet!=null||!nearEnd(viewport)
       ||error&&(!swipe||SystemClock.elapsedRealtime()<retryAfter))return;
   loading=true;error=false;marker.setText(UiText.t(R.string.ui_loading_next_video));marker.setVisibility(View.VISIBLE);
   requestNext.accept(this);
  }
  void remove(){list.removeView(marker);}
  void failed(){
   if(!alive())return;
   loading=false;error=true;retryAfter=SystemClock.elapsedRealtime()+1000;
   marker.setText(UiText.t(R.string.ui_couldn_t_load_swipe_up_to_retry));
  }
 }
 private static String videoKey(InfoItem item){
  String url=item.getUrl(),id=item instanceof StreamInfoItem?shortVideoKey(url):"";
  return id.matches("[A-Za-z0-9_-]{11}")?id:Objects.toString(url,item.getName());
 }
 private static Set<String> videoKeys(List<? extends InfoItem> items){
  Set<String> keys=new HashSet<>();for(InfoItem x:items)keys.add(videoKey(x));return keys;
 }
 private static boolean nextDistinct(org.schabi.newpipe.extractor.Page old,org.schabi.newpipe.extractor.Page page){
  return org.schabi.newpipe.extractor.Page.isValid(page)
      &&!(Objects.equals(old.getUrl(),page.getUrl())&&Objects.equals(old.getId(),page.getId())
           &&Objects.equals(old.getIds(),page.getIds())&&Arrays.equals(old.getBody(),page.getBody()));
 }
 private void explore(){
  if(drawer!=null){closeDrawer();return;}
  if(settingsPage!=null){closeSettings();return;}
  hideKeyboard();
  FrameLayout cover=new FrameLayout(this);
  cover.setBackgroundColor(0x92000000);cover.setElevation(dp(18));cover.setOnClickListener(v->closeDrawer());
  int width=Math.min(312,getResources().getConfiguration().screenWidthDp*80/100);
  LinearLayout panelView=column();panelView.setOnClickListener(v->{});
  GradientDrawable backdrop=new GradientDrawable();backdrop.setColor(0xff1b1b1b);
  float radius=dp(23);backdrop.setCornerRadii(new float[]{0,0,radius,radius,radius,radius,0,0});
  panelView.setBackground(backdrop);panelView.setClipToOutline(true);
  cover.addView(panelView,new FrameLayout.LayoutParams(dp(width),-1,Gravity.START));
  panelView.setPadding(dp(13),dp(8),dp(13),dp(8));
  LinearLayout title=row();title.setPadding(dp(9),0,0,0);
  TextView brand=label("Tube AIO",22,ink);brand.setTypeface(null,Typeface.BOLD);
  title.addView(brand,new LinearLayout.LayoutParams(0,dp(49),1));brand.setGravity(Gravity.CENTER_VERTICAL);
  title.addView(topIcon(NavIcon.CLOSE,UiText.t(R.string.ui_close_menu),this::closeDrawer),new LinearLayout.LayoutParams(dp(45),dp(45)));
  panelView.addView(title);
  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
  panelView.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout links=column();scroll.addView(links);
  drawerGroup(links,UiText.t(R.string.ui_open));
  drawerLink(links,0,UiText.t(R.string.ui_home),tab==HOME&&!browsingLive&&!browsingHype&&!browsingFollows&&!channelOpen,()->selectTab(HOME));
  drawerLink(links,1,UiText.t(R.string.ui_shorts_e9096),tab==SHORTS,this::tapShortsTab);
  drawerLink(links,2,UiText.t(R.string.ui_music_9dc3a),tab==MUSIC&&!albumsPage,()->selectTab(MUSIC));
  drawerLink(links,NavIcon.ALBUM,UiText.t(R.string.my_albums),tab==MUSIC&&albumsPage,()->{if(tab!=MUSIC)selectTab(MUSIC);showAlbums(null);});
  drawerGroup(links,UiText.t(R.string.ui_explore));
  drawerLink(links,NavIcon.FOLLOWS,UiText.t(R.string.ui_subscription_videos),browsingFollows,this::openFollows);
  drawerLink(links,NavIcon.GAME,UiText.t(R.string.ui_gaming),false,()->openBrowse(UiText.t(R.string.ui_gaming)));
  drawerLink(links,NavIcon.FILM,UiText.t(R.string.ui_movies_shows),false,()->openBrowse(UiText.t(R.string.ui_movie_trailers)));
  drawerLink(links,NavIcon.PODCAST,UiText.t(R.string.ui_podcasts),false,()->openBrowse(UiText.t(R.string.ui_korean_podcasts)));
  drawerLink(links,NavIcon.HYPE,UiText.t(R.string.ui_hype_rankings),browsingHype,this::openHype);
  drawerLink(links,NavIcon.LIVE,UiText.t(R.string.ui_all_live_streams),browsingLive,()->openLive(null));
  drawerGroup(links,UiText.t(R.string.ui_library));
  drawerLink(links,NavIcon.HISTORY,UiText.t(R.string.ui_watch_history),false,()->selectTab(LIBRARY));
  drawerLink(links,NavIcon.DOWNLOAD,UiText.t(R.string.ui_download),false,()->{selectTab(LIBRARY);library(true);});
  View divider=new View(this);divider.setBackgroundColor(0xff333333);
  panelView.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
  LinearLayout footer=row();footer.setPadding(dp(4),dp(5),0,0);panelView.addView(footer);
  footer.addView(topIcon(NavIcon.SETTINGS,UiText.t(R.string.ui_settings),()->{closeDrawer();openSettings();}),
      new LinearLayout.LayoutParams(dp(48),dp(48)));
  drawer=cover;scene.addView(cover,new FrameLayout.LayoutParams(-1,-1));panelView.requestApplyInsets();
  panelView.setTranslationX(-dp(width));panelView.animate().translationX(0).setDuration(190).start();
 }
 private void drawerGroup(LinearLayout links,String name){
  TextView caption=label(name,12,0xffbdbdbd);caption.setTypeface(null,Typeface.BOLD);
  caption.setPadding(dp(11),dp(10),0,dp(4));links.addView(caption);
 }
 private void drawerLink(LinearLayout links,int icon,String name,boolean active,Runnable action){
  int tone=ink;TextView link=label(name,15,tone);link.setGravity(Gravity.CENTER_VERTICAL);
  NavIcon glyph=new NavIcon(icon,tone);glyph.setBounds(0,0,dp(21),dp(21));
  link.setCompoundDrawables(glyph,null,null,null);link.setCompoundDrawablePadding(dp(13));
  link.setPadding(dp(11),0,dp(9),0);link.setSingleLine();link.setEllipsize(TextUtils.TruncateAt.END);
  if(active)link.setTypeface(null,Typeface.BOLD);
  setIconRipple(link,active?0xff383838:Color.TRANSPARENT,12);link.setSelected(active);
  links.addView(link,new LinearLayout.LayoutParams(-1,dp(48)));link.setFocusable(true);
  link.setOnClickListener(v->{closeDrawer();action.run();});
 }
 private void closeDrawer(){if(drawer!=null){scene.removeView(drawer);drawer=null;}}
 private static final int FOLLOW_NOTICE_REQUEST=902;
 private void openFollows(){
  openFollows(false);
 }
 private void openFollows(boolean refresh){
  followFeedDirty=false;long token=++request;channelOpen=false;browsingHype=false;browsingLive=false;browsingFollows=true;tab=HOME;
  hideKeyboard();query.setText("");startFeed(UiText.t(R.string.ui_only_videos_from_subscribed_channels));topics.removeAllViews();
  List<FollowStore.Channel> channels=FollowStore.all(this);
  bindRefresh(()->openFollows(true));
  if(channels.isEmpty()){
   followHeading(results,UiText.t(R.string.ui_no_subscriptions_yet));
   TextView note=label(UiText.t(R.string.ui_open_a_video_s_channel_profile_and_tap_subscribe_to_see_new_video),14,muted);
   note.setPadding(dp(14),0,dp(14),dp(10));results.addView(note);return;
  }
  HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
  LinearLayout bar=row();strip.addView(bar);results.addView(strip);
  button(bar,UiText.t(R.string.manage_subscriptions),this::openSubscriptionManager,false);
  if(channels.size()>FollowBatch.SIZE)button(bar,getString(R.string.follow_all_channels,channels.size()),()->showAllFollowChannels(channels),false);
  for(var ch:channels.subList(0,Math.min(channels.size(),channels.size()>FollowBatch.SIZE?12:channels.size())))button(bar,ch.name,()->openChannel(ch.url(),ch.name),false);
  var future=exploreCache().follows(channels,refresh);
  Button nextBatch=null;var batch=exploreCache().followWindow();
  if(batch!=null&&batch.total()>FollowBatch.SIZE){
   LinearLayout paging=row();paging.setGravity(Gravity.CENTER_VERTICAL);paging.setPadding(dp(12),0,dp(8),0);results.addView(paging);
   TextView status=label(getString(R.string.follow_batch_range,batch.start()+1,batch.end(),batch.total()),12,muted);paging.addView(status,new LinearLayout.LayoutParams(0,-2,1));
   nextBatch=button(paging,UiText.t(R.string.follow_next_batch),()->openFollows(true),false);nextBatch.setEnabled(future.isDone());
  }
  final Button next=nextBatch;
  LinearLayout listing=column();results.addView(listing);
  List<FollowFeed.Post> saved=exploreCache().savedFollows(channels);
  if(future.isDone()){renderFollowMenu(listing,future.getNow(null),saved);return;}
  if(!saved.isEmpty())showFollowBatch(listing,saved,0,followReel(saved));
  else followHeading(listing,UiText.t(R.string.ui_loading_new_videos));
  future.whenComplete((posts,error)->ui.post(()->{
   if(!valid(token)||!browsingFollows||listing.getParent()!=results)return;
   if(next!=null)next.setEnabled(true);
   renderFollowMenu(listing,error==null?posts:null,saved);
  }));
 }
 private void openSubscriptionManager(){
  List<LibraryManager.Entry> rows=new ArrayList<>();
  for(var ch:FollowStore.all(this))rows.add(new LibraryManager.Entry(ch.id,ch.name,""));
  LibraryManager.show(this,UiText.t(R.string.manage_subscriptions),rows,true,
    ids->FollowStore.removeAll(this,ids),null,()->{onSubscriptionsImported();restorePlaybackBars();});
 }
 private void showAllFollowChannels(List<FollowStore.Channel> channels){
  final AlertDialog[] holder={null};
  LinearLayout body=FollowChannelPicker.build(this,channels,null,ch->{if(holder[0]!=null)holder[0].dismiss();openChannel(ch.url(),ch.name);});
  body.setPadding(dp(16),0,dp(16),dp(8));
  holder[0]=new AlertDialog.Builder(this).setTitle(getString(R.string.follow_all_channels,channels.size())).setView(body).setNegativeButton(android.R.string.cancel,null).create();
  holder[0].show();
 }
 private void renderFollowMenu(LinearLayout listing,List<FollowFeed.Post> posts,List<FollowFeed.Post> saved){
  AutoTail tail=tailAt(results);if(tail!=null)tail.remove();
  listing.removeAllViews();
  if(posts==null){
   if(!saved.isEmpty())showFollowBatch(listing,saved,0,followReel(saved));
   else followHeading(listing,UiText.t(R.string.ui_couldn_t_load_subscription_videos));
  }else if(posts.isEmpty())followHeading(listing,UiText.t(R.string.ui_no_new_public_videos));
  else showFollowBatch(listing,posts,0,followReel(posts));
 }
 private ImageButton alertBell;
 private void updateAlertBell(){
  if(alertBell==null)return;
  boolean enabled=FollowStore.alerts(this)&&FollowJob.permitted(this);
  alertBell.setImageDrawable(new NavIcon(enabled?NavIcon.BELL:NavIcon.BELL_OFF,ink));
  alertBell.setSelected(enabled);
  alertBell.setContentDescription(UiText.t(R.string.channel_alert_title)+" · "+(enabled?UiText.t(R.string.channel_alert_on):UiText.t(R.string.channel_alert_off)));
 }
 private void openChannelAlerts(){
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
   requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},FOLLOW_NOTICE_REQUEST);return;
  }
  showChannelAlerts();
 }
 private void showChannelAlerts(){
  if(isFinishing()||isDestroyed())return;
  List<FollowStore.Channel> channels=FollowStore.all(this);
  Set<String> chosen=FollowStore.selectedIds(this);
  LinearLayout body=column();body.setPadding(dp(18),0,dp(18),dp(8));
  TextView note=label(UiText.t(R.string.channel_alert_hint),14,muted);note.setPadding(0,dp(8),0,dp(10));body.addView(note);
  if(!FollowJob.permitted(this)){
   TextView blocked=label(UiText.t(R.string.channel_alert_blocked),13,muted);body.addView(blocked);
   Button settings=PanelUi.chip(this);settings.setText(UiText.t(R.string.channel_alert_settings));
   settings.setOnClickListener(v->{try{
    startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));
   }catch(ActivityNotFoundException ignored){}});body.addView(settings);
  }
  if(channels.isEmpty())body.addView(label(UiText.t(R.string.ui_no_subscriptions_yet),15,ink));
  else if(channels.size()>FollowBatch.SIZE){
   body.addView(label(UiText.t(R.string.follow_alert_batch_hint),12,muted));
   body.addView(FollowChannelPicker.build(this,channels,chosen,null));
  }else{
   ScrollView list=new ScrollView(this);LinearLayout rows=column();list.addView(rows);
   for(var ch:channels){
    LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);line.setMinimumHeight(dp(54));
    ImageView photo=avatar(34);line.addView(photo,new LinearLayout.LayoutParams(dp(34),dp(34)));loadThumbnail(photo,ch.avatar);
    CheckBox check=new CheckBox(this);check.setText(ch.name);check.setTextColor(ink);check.setTextSize(15);
    check.setButtonTintList(android.content.res.ColorStateList.valueOf(ink));check.setChecked(chosen.contains(ch.id));
    check.setMinHeight(dp(52));line.addView(check,new LinearLayout.LayoutParams(0,-2,1));
    check.setOnCheckedChangeListener((b,on)->{if(on)chosen.add(ch.id);else chosen.remove(ch.id);});
    photo.setOnClickListener(v->check.setChecked(!check.isChecked()));rows.addView(line,new LinearLayout.LayoutParams(-1,-2));
   }
   body.addView(list,new LinearLayout.LayoutParams(-1,Math.min(dp(channels.size()*54),dp(Math.max(110,getResources().getConfiguration().screenHeightDp/3)))));
  }
  PanelUi.showCompact(this,new AlertDialog.Builder(this).setTitle(UiText.t(R.string.channel_alert_title)).setView(body)
   .setNegativeButton(UiText.t(R.string.ui_cancel),null)
   .setPositiveButton(UiText.t(R.string.channel_alert_save),(d,w)->{
    FollowStore.setAlertChannels(this,chosen);FollowJob.schedule(this);updateAlertBell();
   }));
 }
 @Override public void onRequestPermissionsResult(int code,String[] perms,int[] grants){
  super.onRequestPermissionsResult(code,perms,grants);
  if(code!=FOLLOW_NOTICE_REQUEST)return;
  updateAlertBell();showChannelAlerts();
 }
 private void followHeading(LinearLayout dest,String title){
  TextView t=label(title,17,ink);t.setTypeface(null,Typeface.BOLD);t.setPadding(dp(14),dp(13),dp(13),dp(5));dest.addView(t);
 }
 private List<InfoItem> followReel(List<FollowFeed.Post> posts){
  List<InfoItem> reel=new ChannelShortQueue("local-subscriptions");
  for(var post:posts)if(post.shorts){
   StreamInfoItem item=new StreamInfoItem(0,post.url(),post.title,StreamType.VIDEO_STREAM);
   item.setShortFormContent(true);item.setUploaderName(post.channel);
   item.setThumbnails(Collections.singletonList(new Image(post.art(),180,320,Image.ResolutionLevel.MEDIUM)));
   reel.add(item);
  }
  return reel;
 }
 private void followCard(LinearLayout dest,FollowFeed.Post post,List<InfoItem> reel){
  long days=Math.max(0,(System.currentTimeMillis()-post.published)/86400000L);
  String sub=post.channel+"  ·  "+(days==0?UiText.t(R.string.ui_today):days+UiText.t(R.string.ui_days_ago))+(post.shorts?UiText.t(R.string.ui_shorts_7f690):"");
  String ownerUrl="",photo="";
  FollowStore.Channel ch=FollowStore.findByName(this,post.channel);if(ch!=null){ownerUrl=ch.url();photo=ch.avatar;}
  addFeedCard(dest,post.title,post.channel,sub,post.art(),photo,ownerUrl,"",()->{
   if(post.shorts)for(int i=0;i<reel.size();i++)if(sameVideo(reel.get(i).getUrl(),post.url())){open(post.url(),false,reel,i);return;}
   open(post.url(),false,null,-1);
  });
 }
 private void showFollowBatch(LinearLayout listing,List<FollowFeed.Post> posts,int start,List<InfoItem> reel){
  int end=Math.min(start+24,posts.size());
  for(int i=start;i<end;i++)followCard(listing,posts.get(i),reel);
  if(end<posts.size())new AutoTail(results,scroll,tail->{tail.remove();showFollowBatch(listing,posts,end,reel);});
 }
 private final LruCache<String,List<InfoItem>> followedRelated=new LruCache<>(6);
 private List<FollowFeed.Post> followHomePosts=Collections.emptyList();
 private List<InfoItem> followHomeSuggestions=Collections.emptyList();
 private String followHomeKey="";
 private long followHomeGeneration;
 private boolean followHomeLoading,followHomeReady;
 private LinearLayout followHomePanel;
 private void bindFollowHome(){
  LinearLayout panel=followHomePanel;
  if(panel==null||panel.getParent()!=results||!activeLanding(HOME))return;
  panel.removeAllViews();
  if(followHomePosts.isEmpty())return;
  LinearLayout line=row();panel.addView(line);TextView header=label(UiText.t(R.string.home_subscription_videos),17,ink);
  header.setTypeface(null,Typeface.BOLD);header.setPadding(dp(14),0,0,0);
  line.addView(header,new LinearLayout.LayoutParams(0,-2,1));button(line,UiText.t(R.string.ui_subscription_videos),this::openFollows,false);
  List<InfoItem> reel=followReel(followHomePosts);
  for(int i=0;i<Math.min(followHomePosts.size(),4);i++)followCard(panel,followHomePosts.get(i),reel);
  if(!followHomeSuggestions.isEmpty()){
   followHeading(panel,UiText.t(R.string.ui_similar_to_your_subscriptions));render(panel,followHomeSuggestions,null,false,false);
  }
 }
 private void addFollowHome(){
  List<FollowStore.Channel> channels=FollowStore.all(this);if(channels.isEmpty())return;
  String key=FollowBatch.key(channels);
  if(!key.equals(followHomeKey)){
   followHomeKey=key;followHomePosts=Collections.emptyList();followHomeSuggestions=Collections.emptyList();
   followHomeReady=false;followHomeLoading=false;followHomeGeneration++;
  }
  followHomePanel=column();results.addView(followHomePanel,0);bindFollowHome();
  if(followHomeReady||followHomeLoading)return;
  followHomeLoading=true;long generation=++followHomeGeneration;
  var feedFuture=exploreCache().follows(channels,false);
  discoveryIO.submit(()->{
   try{
    List<FollowFeed.Post> posts=feedFuture.get();
    if(posts==null)throw new IOException("Subscription feed unavailable");
    List<FollowFeed.Post> rotated=SubscriptionRotation.rotate(posts,
     new HashSet<>(getPreferences(0).getStringSet("home_follow_preview_ids",Collections.emptySet())),x->x.id,new Random());
    ui.post(()->{
     if(isDestroyed()||generation!=followHomeGeneration)return;
     Set<String> visible=new HashSet<>();for(int i=0;i<Math.min(4,rotated.size());i++)visible.add(rotated.get(i).id);
     getPreferences(0).edit().putStringSet("home_follow_preview_ids",visible).apply();
     followHomePosts=rotated;followHomeSuggestions=Collections.emptyList();followHomeReady=true;followHomeLoading=false;bindFollowHome();
    });
    if(posts.isEmpty())return;
    FollowFeed.Post seed=rotated.stream().filter(x->!x.shorts).findFirst().orElse(rotated.get(0));
    List<InfoItem> suggestions=followedRelated.get(seed.id);
    if(suggestions==null){
     List<InfoItem> similar;
     try{similar=distinct(streamWarmup.get(seed.url()).getRelatedItems());}
     catch(Exception e){similar=Collections.emptyList();}
     Set<String> used=new HashSet<>();for(var post:posts)used.add(post.id);
     List<InfoItem> shortlist=new ArrayList<>();
     for(InfoItem item:similar)if(item instanceof StreamInfoItem&&!isShort(item)&&used.add(videoKey(item))){
      shortlist.add(item);if(shortlist.size()==3)break;
     }
     suggestions=shortlist;followedRelated.put(seed.id,suggestions);
    }
    final List<InfoItem> picked=suggestions;
    if(!picked.isEmpty())ui.post(()->{
     if(!isDestroyed()&&generation==followHomeGeneration){followHomeSuggestions=picked;bindFollowHome();}
    });
   }catch(Exception ignored){ui.post(()->{if(generation==followHomeGeneration){followHomeLoading=false;followHomeReady=true;}});}
  });
 }
 private void openHype(){
  openHype(false);
 }
 private void openHype(boolean refresh){
  long ticket=++request;
  Locale locale=ContentLocale.current();
  browsingHype=true;browsingFollows=false;browsingLive=false;channelOpen=false;tab=HOME;hideKeyboard();query.setText("");
  startFeed(UiText.t(R.string.ui_official_hype_ranking));topics.removeAllViews();
  bindRefresh(()->openHype(true));
  query.setHint(UiText.t(R.string.ui_search_hint));refreshNav();
  var future=exploreCache().hype(locale,refresh);var saved=exploreCache().savedHype();
  if(future.isDone()){finishHype(future.getNow(null),saved,locale);return;}
  if(saved!=null)renderHype(saved,0,locale);else landingPlaceholder(HOME);
  future.whenComplete((chart,error)->ui.post(()->{
   if(valid(ticket)&&browsingHype)finishHype(error==null?chart:null,saved,locale);
  }));
 }
 private void finishHype(HypeChart.Listing chart,HypeChart.Listing saved,Locale locale){
  if(chart!=null){renderHype(chart,0,locale);return;}
  if(saved!=null){renderHype(saved,0,locale);return;}
  results.removeAllViews();
  status.setText(UiText.t(R.string.ui_couldn_t_load_official_hype_rankings_for_this_region));
  LinearLayout actions=row();results.addView(actions);
  button(actions,UiText.t(R.string.ui_try_again),()->openHype(true),false);
  button(actions,UiText.t(R.string.ui_watch_on_source),()->openHypeOfficial(locale),false);
 }
 private void openHypeOfficial(Locale locale){
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(HypeChart.official(locale))));}
  catch(ActivityNotFoundException e){Toast.makeText(this,UiText.t(R.string.ui_no_app_available_to_open_page),Toast.LENGTH_SHORT).show();}
 }
 private void renderHype(HypeChart.Listing listing,int page,Locale locale){
  List<HypeChart.Row> chart=listing.rows;
  if(!browsingHype)return;
  results.removeAllViews();topics.removeAllViews();feedY=0;scroll.scrollTo(0,0);
  status.setText((listing.name.isEmpty()?UiText.t(R.string.ui_official_hype_ranking):listing.name)+(chart.size()==100?"":" · "+chart.size()+UiText.t(R.string.ui_found)));
  for(int i=0;i<4;i++){
   final int target=i,from=1+i*25,to=(i+1)*25;
   if(chart.stream().noneMatch(x->x.rank>=from&&x.rank<=to))continue;
   Button b=button(topics,from+"–"+to,()->renderHype(listing,target,locale),false);
   if(i==page){b.setTextColor(accent);b.setSelected(true);}
  }
  LinearLayout toolbar=row();toolbar.setPadding(dp(8),0,dp(8),dp(5));results.addView(toolbar);
  button(toolbar,UiText.t(R.string.ui_watch_on_source),()->openHypeOfficial(locale),false);
  for(HypeChart.Row entry:chart){
   if(entry.rank<=page*25||entry.rank>(page+1)*25)continue;
   addCard(results,entry.rank+UiText.t(R.string.ui_text)+entry.title,entry.channel,entry.art(),entry.duration,false,false,
       ()->open(entry.url(),false,null,-1));
  }
 }
 private void openSettings(){
  if(settingsPage!=null)return;
  closeDrawer();hideKeyboard();hideShortSignal();
  LinearLayout page=column();page.setBackgroundColor(bg);page.setElevation(dp(26));page.setClickable(true);
  page.setFocusableInTouchMode(true);
  settingsPage=page;
  root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  scene.addView(page,new FrameLayout.LayoutParams(-1,-1));page.requestFocus();
  restorePlaybackBars();
  LinearLayout top=row();top.setPadding(dp(12),dp(5),dp(16),dp(5));
  ImageButton back=new ImageButton(this);back.setContentDescription(UiText.t(R.string.ui_back_from_settings));
  back.setScaleType(ImageView.ScaleType.FIT_CENTER);back.setPadding(dp(12),dp(12),dp(12),dp(12));
  back.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff),null,shape(Color.WHITE,20)));back.setImageDrawable(new NavIcon(NavIcon.BACK,ink));
  back.setOnClickListener(v->closeSettings());top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
  TextView title=label(UiText.t(R.string.ui_settings),23,ink);title.setTypeface(null,Typeface.BOLD);title.setPadding(dp(9),0,0,0);
  top.addView(title);page.addView(top);
  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);LinearLayout body=column();body.setPadding(dp(18),dp(5),dp(18),dp(28));
  scroll.addView(body);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout playback=settingsSection(body,UiText.t(R.string.ui_playback));
  final TextView[] video={null};
  video[0]=settingsRow(playback,NavIcon.FILM,UiText.t(R.string.ui_default_video_quality),VideoModes.labels()[selected],()->{
   PanelUi.menu(this,UiText.t(R.string.ui_default_video_quality),VideoModes.labels(),selected,next->{
    if(next==selected)return;
    selected=next;qualityOverride=-1;getPreferences(0).edit().putInt("video_quality_mode",next).apply();
    video[0].setText(VideoModes.labels()[next]);
    if(watching&&current!=null&&!shortPlayback&&!playingMusic&&!isLive(current))startCurrent(true);
   },null);
  });
  final TextView[] end={null};
  end[0]=settingsRow(playback,1,UiText.t(R.string.ui_when_a_short_ends),shortEndLabels()[shortRepeat?0:1],()->{
   PanelUi.menu(this,UiText.t(R.string.ui_when_a_short_ends),shortEndLabels(),shortRepeat?0:1,next->{
    shortRepeat=next==0;getPreferences(0).edit().putBoolean("short_repeat",shortRepeat).apply();
    end[0].setText(shortEndLabels()[next]);
    var p=PlaybackService.player;
    if(watching&&shortPlayback&&changedPlayback&&p!=null){
     p.setRepeatMode(shortRepeat?androidx.media3.common.Player.REPEAT_MODE_ONE:androidx.media3.common.Player.REPEAT_MODE_OFF);
     shortEndPending=!shortRepeat&&p.getPlaybackState()==androidx.media3.common.Player.STATE_ENDED;
    }
   },null);
  });
  settingsRow(playback,NavIcon.AUDIO,UiText.t(R.string.ui_audio_quality),UiText.t(R.string.ui_auto_best_quality_shown_during_playback),null);
  settingsToggle(playback,NavIcon.AUDIO,UiText.t(R.string.stable_volume),UiText.t(R.string.stable_volume_detail),StableAudio.enabled(this),on->PlaybackService.setStableAudio(this,on));
  String[] tones={UiText.t(R.string.tone_original),UiText.t(R.string.tone_clarity),UiText.t(R.string.tone_bass),UiText.t(R.string.tone_warm)};
  final TextView[] toneRow={null};
  toneRow[0]=settingsRow(playback,NavIcon.AUDIO,UiText.t(R.string.music_tone),tones[StableAudio.tone(this)],()->{
   PanelUi.menu(this,UiText.t(R.string.music_tone),tones,StableAudio.tone(this),next->{PlaybackService.setMusicTone(this,next);toneRow[0].setText(tones[next]);},null);
  });
  settingsToggle(playback,NavIcon.HISTORY,UiText.t(R.string.diagnostics_record),UiText.t(R.string.diagnostics_record_detail),PlaybackDiagnostics.enabled(this),on->PlaybackDiagnostics.setEnabled(this,on));
  settingsRow(playback,NavIcon.HISTORY,UiText.t(R.string.diagnostics_title),UiText.t(R.string.diagnostics_detail),this::showPlaybackDiagnostics);
  LinearLayout subtitle=settingsSection(body,UiText.t(R.string.cc_title));
  settingsToggle(subtitle,NavIcon.CAPTIONS,UiText.t(R.string.cc_enable),UiText.t(R.string.cc_enable_detail),captions.enabled(),captions::setEnabled);
  final TextView[] captionLanguage={null};
  captionLanguage[0]=settingsRow(subtitle,NavIcon.GLOBE,UiText.t(R.string.cc_language),captions.languageLabel(),()->captions.chooseLanguage(()->captionLanguage[0].setText(captions.languageLabel()),this::restorePlaybackBars));
  LinearLayout language=settingsSection(body,UiText.t(R.string.ui_language_translation));
  settingsRow(language,NavIcon.GLOBE,UiText.t(R.string.ui_app_language),UiText.languageName()+" · "+UiText.t(R.string.ui_follow_system_language),null);
  settingsRow(language,NavIcon.GLOBE,UiText.t(R.string.ui_translation_language),CommentTranslation.targetName(this)+" · "+UiText.t(R.string.ui_follow_system_language),null);
  settingsToggle(language,NavIcon.QUEUE,UiText.t(R.string.ui_auto_translate_comments),"Gemini Nano / ML Kit",CommentTranslation.enabled(this),on->CommentTranslation.setEnabled(this,on));
  LinearLayout data=settingsSection(body,UiText.t(R.string.ui_data));
  settingsRow(data,NavIcon.DOWNLOAD,UiText.t(R.string.backup_title),UiText.t(R.string.backup_detail),this::showUserDataBackup);
  settingsToggle(data,NavIcon.HISTORY,UiText.t(R.string.recommend_consent_title),UiText.t(R.string.recommend_settings_detail),InterestProfile.enabled(getPreferences(0)),this::setRecommendationConsent);
  settingsRow(data,NavIcon.HISTORY,UiText.t(R.string.ui_clear_watch_history),UiText.t(R.string.ui_downloaded_files_are_kept),()->PanelUi.show(this,
   new AlertDialog.Builder(this).setTitle(UiText.t(R.string.ui_clear_watch_history)).setMessage(UiText.t(R.string.ui_clear_only_this_app_s_watch_history))
    .setNegativeButton(UiText.t(R.string.ui_cancel),null).setPositiveButton(UiText.t(R.string.ui_clear),(d,w)->{
     sessionPlayed.clear();getPreferences(0).edit().remove("history").remove(InterestProfile.RECENT).remove(InterestProfile.WATCH).remove(InterestProfile.MUSIC_ARTIST).remove(InterestProfile.MUSIC_TRACK).remove(InterestProfile.MUSIC_GENRE).apply();
     if(!watching&&tab==LIBRARY)library(false);
     Toast.makeText(this,UiText.t(R.string.ui_watch_history_cleared),Toast.LENGTH_SHORT).show();
    })));
  LinearLayout about=settingsSection(body,UiText.t(R.string.ui_about));
  settingsRow(about,NavIcon.DOWNLOAD,UiText.t(R.string.ui_app_update),UiText.t(R.string.ui_check_github_releases),()->PrivateUpdates.show(this));
  String version="";
  try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}
  settingsRow(about,NavIcon.SETTINGS,UiText.t(R.string.ui_app_version),version,null);
  settingsRow(about,NavIcon.GLOBE,UiText.t(R.string.open_source_licenses),"GNU GPL v3",this::showLicenses);
 }
 private static String licenseText(InputStream in)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];
  for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
  return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
 }
 private void showPlaybackDiagnostics(){
  LinearLayout body=column();body.setPadding(dp(12),dp(4),dp(12),dp(8));
  TextView info=label(UiText.t(R.string.diagnostics_detail),12,muted);body.addView(info);
  LinearLayout buttons=row();body.addView(buttons);
  ScrollView logScroll=new ScrollView(this);
  TextView log=label("",11,ink);log.setTypeface(Typeface.MONOSPACE);log.setTextIsSelectable(true);log.setPadding(dp(4),dp(8),dp(4),dp(8));
  logScroll.addView(log,new ScrollView.LayoutParams(-1,-2));
  body.addView(logScroll,new LinearLayout.LayoutParams(-1,dp(Math.min(420,Math.max(140,getResources().getConfiguration().screenHeightDp/2)))));
  Runnable refresh=()->{String text=PlaybackDiagnostics.snapshot(this);log.setText(text.isEmpty()?UiText.t(R.string.diagnostics_empty):text);logScroll.post(()->logScroll.fullScroll(View.FOCUS_DOWN));};
  button(buttons,UiText.t(R.string.ui_refresh),refresh,true);
  button(buttons,UiText.t(R.string.ui_share_19143),()->{
   String text=PlaybackDiagnostics.snapshot(this);if(text.isEmpty()){refresh.run();return;}
   startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),UiText.t(R.string.diagnostics_title)));
  },true);
  button(buttons,UiText.t(R.string.ui_clear),()->new AlertDialog.Builder(this).setTitle(UiText.t(R.string.diagnostics_clear_confirm))
   .setNegativeButton(UiText.t(R.string.ui_cancel),null).setPositiveButton(UiText.t(R.string.ui_clear),(d,w)->{PlaybackDiagnostics.clear(this);refresh.run();}).show(),true);
  new AlertDialog.Builder(this).setTitle(UiText.t(R.string.diagnostics_title)).setView(body).setPositiveButton(UiText.t(R.string.ui_close),null).show();refresh.run();
 }
 private void showLicenses(){
  try(InputStream in=getAssets().open("licenses/THIRD_PARTY_NOTICES.md")){
   String notices=licenseText(in);
   PanelUi.show(this,new AlertDialog.Builder(this).setTitle(UiText.t(R.string.open_source_licenses)).setMessage(notices)
    .setNeutralButton("GPL v3",(d,i)->{
     try(InputStream license=getAssets().open("licenses/LICENSE")){
      PanelUi.show(this,new AlertDialog.Builder(this).setTitle("GNU GPL v3").setMessage(licenseText(license)).setPositiveButton(UiText.t(R.string.ui_close),null));
     }catch(IOException ignored){}
    }).setPositiveButton(UiText.t(R.string.ui_close),null));
  }catch(IOException ignored){}
 }
 private LinearLayout settingsSection(LinearLayout body,String name){
  TextView title=label(name,13,muted);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  title.setPadding(dp(3),dp(17),0,dp(9));body.addView(title);
  LinearLayout group=column();group.setBackground(shape(0xff1c1c1c,16));group.setClipToOutline(true);
  body.addView(group,new LinearLayout.LayoutParams(-1,-2));return group;
 }
 private LinearLayout settingsLine(LinearLayout group,int icon){
  if(group.getChildCount()>0){View divider=new View(this);divider.setBackgroundColor(0xff303030);LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));line.leftMargin=dp(52);group.addView(divider,line);}
  LinearLayout card=row();card.setPadding(dp(14),dp(12),dp(14),dp(12));card.setMinimumHeight(dp(64));
  group.addView(card,new LinearLayout.LayoutParams(-1,-2));
  ImageView glyph=new ImageView(this);glyph.setImageDrawable(new NavIcon(icon,ink));glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
  glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(23),dp(23));gp.rightMargin=dp(15);card.addView(glyph,gp);
  return card;
 }
 private TextView settingsText(LinearLayout card,String name,String value){
  LinearLayout words=column();card.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  TextView title=label(name,16,ink);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));words.addView(title);
  TextView detail=label(value,13,muted);detail.setPadding(0,dp(4),0,0);words.addView(detail);
  return detail;
 }
 private TextView settingsRow(LinearLayout body,int icon,String name,String value,Runnable click){
  LinearLayout card=settingsLine(body,icon);TextView detail=settingsText(card,name,value);
  if(click!=null){
   TextView arrow=label("›",24,muted);arrow.setPadding(dp(12),0,0,0);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);card.addView(arrow);
   card.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x18ffffff),null,shape(Color.WHITE,0)));
   card.setFocusable(true);card.setOnClickListener(v->click.run());
  }
  return detail;
 }
 private void settingsToggle(LinearLayout body,int icon,String name,String value,boolean checked,java.util.function.Consumer<Boolean> action){
  LinearLayout card=settingsLine(body,icon);settingsText(card,name,value);
  Switch toggle=new Switch(this);toggle.setContentDescription(name);toggle.setChecked(checked);
  toggle.setThumbTintList(android.content.res.ColorStateList.valueOf(0xffeeeeee));
  toggle.setTrackTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xff687d6d,0xff515151}));
  card.addView(toggle,new LinearLayout.LayoutParams(-2,-2));toggle.setOnCheckedChangeListener((b,on)->action.accept(on));
  card.setOnClickListener(v->toggle.setChecked(!toggle.isChecked()));
 }
 private void closeSettings(){
  if(settingsPage==null)return;
  scene.removeView(settingsPage);settingsPage=null;
  root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
  restorePlaybackBars();
 }
  private static boolean isLiveItem(InfoItem item){
  if(!(item instanceof StreamInfoItem))return false;
  StreamType t=((StreamInfoItem)item).getStreamType();
  return t==StreamType.LIVE_STREAM||t==StreamType.AUDIO_LIVE_STREAM;
 }
 private void openLive(String term){
  long token=++request;
  browsingHype=false;browsingFollows=false;browsingLive=true;channelOpen=false;tab=HOME;refreshNav();
  startFeed(term==null?UiText.t(R.string.ui_all_live_streams):UiText.t(R.string.ui_live)+term);
  query.setHint(UiText.t(R.string.ui_search_live_streams));query.setText(term==null?"":term);
  topics.removeAllViews();
  button(topics,UiText.t(R.string.ui_all),()->openLive(null),false);
  button(topics,UiText.t(R.string.ui_news),()->openLive(UiText.t(R.string.ui_live_news)),false);
  button(topics,UiText.t(R.string.ui_music),()->openLive("lofi hip hop radio live"),false);
  button(topics,UiText.t(R.string.ui_gaming),()->openLive(UiText.t(R.string.ui_live_gaming_streams)),false);
  bindRefresh(()->{exploreCache().retryLive();openLive(term);});
  livePages.clear();liveSeen.clear();
  List<String> terms=term==null?defaultLiveTerms():Collections.singletonList(defaultLiveTerms().contains(term)||term.contains("라이브")||term.toLowerCase(Locale.ROOT).contains("live")?term:term+UiText.t(R.string.ui_live_a0d4b));
  var future=exploreCache().live(terms,term==null);
  List<InfoItem> saved=term==null?exploreCache().savedLive():Collections.emptyList();
  if(future.isDone()){renderLiveMenu(term,future.getNow(null),saved);return;}
  if(!saved.isEmpty())renderSearchBatch(saved,false,false);else landingPlaceholder(HOME);
  future.whenComplete((data,error)->ui.post(()->{
   if(valid(token)&&browsingLive)renderLiveMenu(term,error==null?data:null,saved);
  }));
 }
 private void renderLiveMenu(String term,ExploreCache.Live data,List<InfoItem> saved){
  results.removeAllViews();livePages.clear();liveSeen.clear();
  List<InfoItem> items=data==null?saved:data.items();
  if(data!=null)livePages.putAll(data.pages());
  for(var item:items)liveSeen.add(item.getUrl());
  status.setText(items.isEmpty()?UiText.t(R.string.ui_no_live_streams_found_in_these_results):term==null?UiText.t(R.string.ui_all_live_streams):UiText.t(R.string.ui_live)+term);
  for(int i=0;i<items.size();i+=24)render(results,items.subList(i,Math.min(i+24,items.size())),null,false,true);
  appendLiveMore(0);
 }
 private void appendLiveMore(int blanks){
  if(livePages.isEmpty()||blanks>=3)return;
  new AutoTail(results,scroll,tail->{
   if(livePages.isEmpty()){tail.remove();return;}
   String term=livePages.keySet().iterator().next();var page=livePages.get(term);
   discoveryIO.execute(()->{
    try{
     var result=Extractor.more(term,"videos",page);
     ui.post(()->{
      if(!tail.alive())return;
      tail.remove();livePages.remove(term);
      if(nextDistinct(page,result.getNextPage()))livePages.put(term,result.getNextPage());
      List<InfoItem> extra=new ArrayList<>();
      for(InfoItem item:result.getItems())if(isLiveItem(item)&&liveSeen.add(item.getUrl()))extra.add(item);
      if(!extra.isEmpty())render(results,extra,null,false,true);
      appendLiveMore(extra.isEmpty()?blanks+1:0);
     });
    }catch(Exception e){ui.post(tail::failed);}
   });
  });
 }
 private void openBrowse(String term){
  openBrowse(term,false);
 }
 private void openBrowse(String term,boolean refresh){
  int key=term.equals(UiText.t(R.string.ui_gaming))?ExploreCache.GAME:term.equals(UiText.t(R.string.ui_movie_trailers))?ExploreCache.FILM:ExploreCache.PODCAST;
  long ticket=++request;
  browsingHype=false;browsingFollows=false;browsingLive=false;channelOpen=false;tab=HOME;hideKeyboard();
  startFeed(term);topics.removeAllViews();refreshNav();
  query.setHint(UiText.t(R.string.ui_search_hint));query.setText(term);
  bindRefresh(()->openBrowse(term,true));
  if(refresh)exploreCache().retryBrowse(key);
  var future=exploreCache().browse(key,term);List<InfoItem> saved=exploreCache().savedBrowse(key);
  if(future.isDone()){renderBrowseMenu(term,future.getNow(null),saved,ticket);return;}
  if(!saved.isEmpty())renderSearchBatch(saved,false,false);else landingPlaceholder(HOME);
  future.whenComplete((data,error)->ui.post(()->{
   if(valid(ticket))renderBrowseMenu(term,error==null?data:null,saved,ticket);
  }));
 }
 private void renderBrowseMenu(String term,ExploreCache.Browse data,List<InfoItem> saved,long ticket){
  results.removeAllViews();
  List<InfoItem> items=data==null?saved:data.items();
  status.setText(items.isEmpty()?term+UiText.t(R.string.ui_no_results):term);
  renderSearchBatch(items,false,false);
  if(data!=null&&org.schabi.newpipe.extractor.Page.isValid(data.next())){
   ArrayDeque<SearchCursor> pages=new ArrayDeque<>();pages.add(new SearchCursor(term,"videos",data.next(),0));
   addSearchPages(term,"videos",new SearchResult(items,pages,"",false,false,new HashMap<>()),videoKeys(items),ticket);
  }
 }
 private void landingResult(int mode,List<InfoItem> data){
  status.setText(mode==SHORTS?UiText.t(R.string.ui_recommended_shorts):mode==MUSIC?UiText.t(R.string.ui_recommended_music):UiText.t(R.string.ui_recommended_videos));
  render(results,data,mode==SHORTS?data:null,mode==MUSIC,true);
  if(mode!=SHORTS||shortsAutoplayRequest!=request||!valid(request))return;
  shortsAutoplayRequest=-1;
  if(!resumed||watching||tab!=SHORTS||settingsPage!=null||drawer!=null)return;
  ShortsTiles tiles=tilesForQueue(null);
  if(tiles!=null&&!tiles.queue.isEmpty())open(tiles.queue.get(0).getUrl(),false,tiles.queue,0);
 }
 private static List<InfoItem> distinct(List<? extends InfoItem> list){
  LinkedHashMap<String,InfoItem> m=new LinkedHashMap<>();
  for(InfoItem item:list)if(item.getUrl()!=null)m.putIfAbsent(item.getUrl(),item);
  return new ArrayList<>(m.values());
 }
 private static boolean isShort(InfoItem item){return item instanceof StreamInfoItem&&(((StreamInfoItem)item).isShortFormContent()||(item.getUrl()!=null&&item.getUrl().contains("/shorts/")));}
 private void submitSearch(){
  if(query.getText().toString().trim().isEmpty()){openSearch();return;}
  String value=query.getText().toString().trim();
  if(value.isEmpty())return;
  hideKeyboard();
  if(value.startsWith("https://")){open(value,tab==MUSIC,null,-1);return;}
  if(browsingLive){openLive(value);return;}
  listSearch(value,"all",false,false);
 }
 private void openSearch(){
  if(searchOverlay!=null){searchOverlay.focus();return;}if(isInPictureInPictureMode())return;
  boolean shorts=watching&&shortPlayback||tab==SHORTS;
  boolean music=!shorts&&(watching?musicContext:tab==MUSIC);
  String hint=music?UiText.t(R.string.ui_search_music):UiText.t(R.string.ui_search_hint);
  String initial=watching?"":query.getText().toString();
  boolean inline=!watching&&searchBar.getVisibility()==View.VISIBLE;
  searchOverlay=new SearchOverlay(this,initial,hint,term->{
   closeSearch();
   if(watching||tab==LIBRARY){tab=shorts?SHORTS:music?MUSIC:HOME;refreshNav();}
   query.setText(term);submitSearch();
  },this::closeSearch,inline?query:null);
  (inline?mainContent:scene).addView(searchOverlay,new FrameLayout.LayoutParams(-1,-1));
  restorePlaybackBars();searchOverlay.focus();
 }
 private void closeSearch(){
  if(searchOverlay==null)return;
  SearchOverlay old=searchOverlay;searchOverlay=null;old.dispose();
  if(old.getParent() instanceof ViewGroup group)group.removeView(old);
  restorePlaybackBars();
 }
 private void listSearch(String term,String filter,boolean topic,boolean ignored){
  if(!ignored)recordInterest(term);
  browsingHype=false;browsingFollows=false;channelOpen=false;long token=++request;final int mode=tab;
  startFeed("‘"+term+UiText.t(R.string.ui_searching));
  bindRefresh(()->listSearch(term,filter,topic,true));
  io.execute(()->{
   try{
    final SearchResult sr=searchResult(term,filter,mode);
    ui.post(()->{if(valid(token))presentSearch(term,filter,topic,mode,sr,token);});
   }catch(Exception e){ui.post(()->failed(token,UiText.t(R.string.ui_search_failed_please_try_again_shortly),()->listSearch(term,filter,topic,false)));}
  });
 }
 private record SearchCursor(String term,String filter,org.schabi.newpipe.extractor.Page page,int blanks){}
 private record SearchLane(String term,String filter,org.schabi.newpipe.extractor.search.SearchInfo data){}
 private record SearchResult(List<InfoItem> items,ArrayDeque<SearchCursor> pages,String suggestion,boolean shorts,boolean music,Map<String,Integer> musicSources){}
 private SearchLane queryLane(String term,String filter){
  try{return new SearchLane(term,filter,Extractor.searchPage(term,filter));}catch(Exception ignored){return null;}
 }
 private List<InfoItem> catalogLane(String term){
  try{return ShortsCatalog.search(term);}catch(Exception ignored){return Collections.emptyList();}
 }
 private static boolean searchAccept(InfoItem item,boolean shorts,boolean music,String filter){
  if(shorts)return isShort(item);
  if(music)return musicEntry(item)&&!isLiveItem(item);
  return !"videos".equals(filter)||!isShort(item);
 }
 private static int musicSource(String filter){return "music_songs".equals(filter)?2:"music_videos".equals(filter)?1:0;}
 private static void rankMusic(List<InfoItem> items,String term,Map<String,Integer> sources){
  items.sort(Comparator.comparingInt((InfoItem item)->{
   StreamInfoItem s=(StreamInfoItem)item;
   return MusicSearchRank.score(term,s.getName(),s.getUploaderName(),s.isUploaderVerified(),sources.getOrDefault(videoKey(s),0),s.getDuration());
  }).reversed());
 }
 private SearchResult searchResult(String term,String filter,int mode)throws Exception{
  boolean shorts=mode==SHORTS||"shorts".equals(filter),music=mode==MUSIC;
  List<CompletableFuture<SearchLane>> jobs=new ArrayList<>();
  // The regular video lane is always retained, even if Music returned hits.
  for(String f:music?Arrays.asList("videos","music_songs","music_videos"):Collections.singletonList(shorts?"all":filter))
   jobs.add(CompletableFuture.supplyAsync(()->queryLane(term,f),searchIO));
  CompletableFuture<List<InfoItem>> catalog=(!music&&(shorts||"all".equals(filter)))?CompletableFuture.supplyAsync(()->catalogLane(term),searchIO):CompletableFuture.completedFuture(Collections.emptyList());
  List<SearchLane> lanes=new ArrayList<>();for(var job:jobs){SearchLane lane=job.get();if(lane!=null)lanes.add(lane);}
  List<InfoItem> shelf=catalog.get();
  if(shorts){
   Set<String> initial=new HashSet<>();for(var lane:lanes)for(InfoItem item:lane.data().getRelatedItems())if(isShort(item))initial.add(videoKey(item));
   initial.addAll(videoKeys(shelf));
   if(initial.size()<8){
    String extra=term+FeedRotation.shortSuffix(ContentLocale.current());
    var other=CompletableFuture.supplyAsync(()->queryLane(extra,"all"),searchIO);
    var extraShelf=CompletableFuture.supplyAsync(()->catalogLane(extra),searchIO);
    SearchLane lane=other.get();if(lane!=null)lanes.add(lane);
    List<InfoItem> joined=new ArrayList<>(shelf);joined.addAll(extraShelf.get());shelf=joined;
   }
  }
  if(lanes.isEmpty()&&shelf.isEmpty())throw new java.io.IOException("Search unavailable");
  LinkedHashMap<String,InfoItem> merged=new LinkedHashMap<>();
  Map<String,Integer> sources=new HashMap<>();
  ArrayDeque<SearchCursor> pages=new ArrayDeque<>();String suggestion="";
  for(SearchLane lane:lanes){
   var data=lane.data();
   for(InfoItem item:data.getRelatedItems())if(searchAccept(item,shorts,music,filter)){
    String key=videoKey(item);merged.putIfAbsent(key,item);
    if(music)sources.merge(key,musicSource(lane.filter()),Math::max);
   }
   if(suggestion.isEmpty()&&data.getSearchSuggestion()!=null)suggestion=data.getSearchSuggestion();
   if(data.hasNextPage())pages.add(new SearchCursor(lane.term(),lane.filter(),data.getNextPage(),0));
  }
  for(InfoItem item:shelf)if(searchAccept(item,shorts,music,filter))merged.putIfAbsent(videoKey(item),item);
  List<InfoItem> items=new ArrayList<>(merged.values());if(music)rankMusic(items,term,sources);
  return new SearchResult(items,pages,suggestion,shorts,music,sources);
 }
 private void presentSearch(String term,String filter,boolean topic,int mode,SearchResult sr,long token){
  List<InfoItem> source=sr.items();
  String searchTitle=(topic?"":UiText.t(R.string.ui_search_results))+term;
  status.setText(source.isEmpty()?searchTitle+UiText.t(R.string.ui_no_results):searchTitle);
  if(!topic&&mode==HOME)filters(term);
  String suggestion=sr.suggestion();
  if(suggestion!=null&&!suggestion.isEmpty()&&!suggestion.equalsIgnoreCase(term)){
   LinearLayout line=row();results.addView(line);button(line,suggestion+UiText.t(R.string.ui_search_1aa8d),()->{query.setText(suggestion);listSearch(suggestion,filter,false,false);},false);
  }
  renderSearchBatch(source,sr.shorts(),sr.music());
  android.util.Log.d("TubeSearch","mode="+mode+" items="+source.size()+" continuation lanes="+sr.pages().size());
  addSearchPages(term,filter,sr,videoKeys(source),token);
 }
 private void renderSearchBatch(List<InfoItem> items,boolean shorts,boolean music){
  for(int i=0;i<items.size();i+=24){List<InfoItem> batch=items.subList(i,Math.min(i+24,items.size()));render(results,batch,shorts?batch:null,music,false);}
 }
 private void addSearchPages(String term,String filter,SearchResult sr,Set<String> seen,long token){
  if(sr.pages().isEmpty())return;
  new AutoTail(results,scroll,tail->io.execute(()->{
   SearchCursor cursor=sr.pages().peekFirst();if(cursor==null){ui.post(tail::remove);return;}
   try{
    var next=Extractor.more(cursor.term(),cursor.filter(),cursor.page());
    List<InfoItem> list=new ArrayList<>();
    for(InfoItem item:next.getItems())if(searchAccept(item,sr.shorts(),sr.music(),filter))list.add(item);
    ui.post(()->{
     if(!valid(token)||!tail.alive())return;
     tail.remove();sr.pages().removeFirst();
     list.removeIf(x->!seen.add(videoKey(x)));
     if(sr.music()){for(InfoItem item:list)sr.musicSources().merge(videoKey(item),musicSource(cursor.filter()),Math::max);rankMusic(list,term,sr.musicSources());}
     int blanks=list.isEmpty()?cursor.blanks()+1:0;
     if(blanks<3&&nextDistinct(cursor.page(),next.getNextPage()))sr.pages().addLast(new SearchCursor(cursor.term(),cursor.filter(),next.getNextPage(),blanks));
     renderSearchBatch(list,sr.shorts(),sr.music());
     android.util.Log.d("TubeSearch","page appended "+list.size()+" items");
     addSearchPages(term,filter,sr,seen,token);
    });
   }catch(Exception e){ui.post(()->{
    if(!valid(token)||!tail.alive())return;
    if(sr.pages().size()>1){tail.remove();sr.pages().removeFirst();addSearchPages(term,filter,sr,seen,token);}
    else tail.failed();
   });}
  }));
 }
 private void filters(String term){
  HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
  LinearLayout bar=row();strip.addView(bar);results.addView(strip);
  button(bar,UiText.t(R.string.ui_all),()->listSearch(term,"all",false,false),false);
  button(bar,UiText.t(R.string.ui_video),()->listSearch(term,"videos",false,false),false);
  button(bar,UiText.t(R.string.ui_shorts_e9096),()->listSearch(term,"shorts",false,false),false);
  button(bar,UiText.t(R.string.ui_channel),()->listSearch(term,"channels",false,false),false);
  button(bar,UiText.t(R.string.ui_playlists),()->listSearch(term,"playlists",false,false),false);
 }
 private static List<InfoItem> mixResults(List<InfoItem> main,List<InfoItem> shortHits){
  Map<String,InfoItem> m=new LinkedHashMap<>();int j=0;
  for(int i=0;i<main.size();i++){
   InfoItem item=main.get(i);m.putIfAbsent(item.getUrl(),item);
   if(i%2==1&&j<Math.min(shortHits.size(),8)){InfoItem shortItem=shortHits.get(j++);m.putIfAbsent(shortItem.getUrl(),shortItem);}
  }
  while(j<Math.min(shortHits.size(),8)){InfoItem shortItem=shortHits.get(j++);m.putIfAbsent(shortItem.getUrl(),shortItem);}
  return new ArrayList<>(m.values());
 }
 private void addMore(String term,String filter,int mode,org.schabi.newpipe.extractor.Page page,Set<String> seen,int blanks){
  if(blanks>=3)return;
  new AutoTail(results,scroll,tail->io.execute(()->{
   try{
    var next=Extractor.more(term,filter,page);
    List<InfoItem> list=distinct(next.getItems());
    if(mode==SHORTS)list.removeIf(x->!isShort(x));
    if(mode==HOME&&"videos".equals(filter))list.removeIf(MainActivity::isShort);
    if(mode==MUSIC)list.removeIf(x->!(x instanceof StreamInfoItem));
    ui.post(()->{
     if(!tail.alive())return;
     tail.remove();list.removeIf(x->!seen.add(videoKey(x)));
     render(results,list,mode==SHORTS?list:null,mode==MUSIC,false);
     android.util.Log.d("TubePaging","search appended "+list.size()+" item(s)");
     if(nextDistinct(page,next.getNextPage()))addMore(term,filter,mode,next.getNextPage(),seen,list.isEmpty()?blanks+1:0);
    });
   }catch(Exception e){ui.post(tail::failed);}
  }));
 }
 private void openCollection(String url,String title,boolean playlist){
  if(!playlist){openChannel(url,title);return;}
  long token=++request;startFeed(title+UiText.t(R.string.ui_loading));bindRefresh(()->openCollection(url,title,playlist));
  io.execute(()->{
   try{
    List<InfoItem> items=new ArrayList<>(playlist?Extractor.playlist(url):Extractor.channel(url));
    ui.post(()->{if(valid(token)){status.setText(items.isEmpty()?title+UiText.t(R.string.ui_no_videos):title);render(results,items,null,false,false);}});
   }catch(Exception e){ui.post(()->failed(token,UiText.t(R.string.ui_couldn_t_open_the_list),()->openCollection(url,title,playlist)));}
  });
 }
 private ImageView avatar(int size){
  ImageView picture=new ImageView(this);
  picture.setBackground(shape(panel,size/2));picture.setClipToOutline(true);
  picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
  resetAvatar(picture);return picture;
 }
 private void resetAvatar(ImageView picture){
  picture.setTag(null);picture.setImageResource(android.R.drawable.ic_menu_myplaces);
 }
 private ImageView creatorRow(LinearLayout target,TextView name,boolean overlay){
  LinearLayout r=overlay?new LinearLayout(this){
   @Override protected void onMeasure(int width,int height){
    if(getChildCount()>=3&&View.MeasureSpec.getMode(width)!=View.MeasureSpec.UNSPECIFIED){
     View button=getChildAt(2);
     int available=View.MeasureSpec.getSize(width)-getPaddingLeft()-getPaddingRight()-dp(32+8+7);
     int buttonWidth=0;
     if(button.getVisibility()!=View.GONE){
      button.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0,available),View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(dp(38),View.MeasureSpec.EXACTLY));
      buttonWidth=button.getMeasuredWidth();
     }
     int max=Math.max(0,available-buttonWidth);if(name.getMaxWidth()!=max)name.setMaxWidth(max);
    }
    super.onMeasure(width,height);
   }
  }:row();r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(3),0,dp(4));
  target.addView(r,new LinearLayout.LayoutParams(-1,-2));
  int size=overlay?32:36;ImageView picture=avatar(size);r.addView(picture,new LinearLayout.LayoutParams(dp(size),dp(size)));
  picture.setContentDescription(UiText.t(R.string.ui_creator_profile));
  LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(overlay?-2:0,-2,overlay?0:1);right.leftMargin=dp(8);
  name.setGravity(Gravity.CENTER_VERTICAL);name.setPadding(0,0,0,0);name.setTypeface(null,Typeface.BOLD);r.addView(name,right);
  r.setFocusable(true);r.setOnClickListener(v->openCreator());picture.setOnClickListener(v->openCreator());name.setOnClickListener(v->openCreator());
  name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);
  Button follow=followPill(r,overlay);
  if(overlay)shortFollow=follow;else watchFollow=follow;
  return picture;
 }
 private Button followPill(LinearLayout target,boolean overlay){
  Button b=button(target,UiText.t(R.string.ui_subscribe),()->{},false);
  b.setTextSize(overlay?12:13);b.setSingleLine(true);b.setMinHeight(0);b.setMinimumHeight(0);
  b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  b.setStateListAnimator(null);b.setMinWidth(dp(56));
  LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)b.getLayoutParams();
  lp.height=dp(overlay?38:48);lp.leftMargin=dp(7);lp.rightMargin=0;lp.topMargin=0;lp.bottomMargin=0;
  b.setVisibility(View.GONE);return b;
 }
 private void bindFollow(Button b,String id,String name,String avatar,StreamInfo owner){
  if(!FollowStore.valid(id)){b.setVisibility(View.GONE);b.setOnClickListener(null);return;}
  boolean followed=FollowStore.has(this,id);
  b.setVisibility(View.VISIBLE);b.setText(followed?UiText.t(R.string.ui_subscribed):UiText.t(R.string.ui_subscribe));
  b.setTextColor(followed?ink:bg);
  b.setContentDescription((followed?UiText.t(R.string.ui_subscribed_d2029):UiText.t(R.string.ui_subscribe_cf6a9))+name);
  android.graphics.drawable.Drawable face=shape(followed?0xff363636:ink,18);
  b.setBackground(new android.graphics.drawable.RippleDrawable(
      android.content.res.ColorStateList.valueOf(followed?0x2affffff:0x28000000),
      new android.graphics.drawable.InsetDrawable(face,0,dp(5),0,dp(5)),
      new android.graphics.drawable.InsetDrawable(shape(Color.WHITE,18),0,dp(5),0,dp(5))));
  b.setPadding(dp(b==shortFollow?9:13),0,dp(b==shortFollow?9:13),0);
  b.setOnClickListener(v->{
   if(owner!=null&&(owner!=current||!watching))return;
   if(FollowStore.has(this,id))FollowStore.remove(this,id);
   else if(!FollowStore.add(this,id,name,avatar)){
    Toast.makeText(this,getString(R.string.follow_limit_dynamic,FollowStore.MAX_CHANNELS),Toast.LENGTH_SHORT).show();return;
   }
   FollowJob.schedule(this); updateAlertBell();
   if(owner!=null){
    followFeedDirty=browsingFollows;bindPlaybackFollow(id,name,avatar,owner);
   }else{
    bindFollow(b,id,name,avatar,null);
    if(current!=null&&id.equals(playingFollowId))bindPlaybackFollow(id,name,avatar,current);
   }
  });
 }
 private void bindPlaybackFollow(String id,String name,String avatar,StreamInfo owner){
  playingFollowId=id;
  bindFollow(watchFollow,id,name,avatar,owner);bindFollow(shortFollow,id,name,avatar,owner);
  updateFullscreenActions();updateAlbumArtwork();layoutAlbumPlayer();
 }
 private static String channelId(String url){
  if(url==null||url.isEmpty())return null;
  Uri uri=Uri.parse(url);String host=uri.getHost();List<String> parts=uri.getPathSegments();
  if(host!=null&&(host.equals("youtube.com")||host.endsWith(".youtube.com"))&&parts.size()>=2
      &&"channel".equals(parts.get(0))&&FollowStore.valid(parts.get(1)))return parts.get(1);
  return null;
 }
 private void showCreator(StreamInfo i){
  String url=i.getUploaderUrl(), name=i.getUploaderName();
  name=name==null||name.isEmpty()?UiText.t(R.string.ui_creator_info_unavailable):name;
  localizedCreator=null;byline.setText(name);fullChannel.setText(name);
  String image=thumb(i.getUploaderAvatars());
  if(!image.isEmpty()){loadThumbnail(creatorAvatar,image);loadThumbnail(shortAvatar,image);}
  if(url==null||url.isEmpty())return;
  final String knownName=name;
  bindPlaybackFollow(channelId(url),knownName,image,i);
  final long ticket=series;
  discoveryIO.submit(()->{
   try{
    var profile=getChannel(url);
    final String photo=thumb(profile.getAvatars());
    ui.post(()->{
     if(isDestroyed()||ticket!=series||current!=i)return;
      if(profile.getName()!=null&&!profile.getName().trim().isEmpty()){
       localizedCreator=profile.getName();byline.setText(localizedCreator);fullChannel.setText(localizedCreator);
       if(changedPlayback){PlaybackService.artist=localizedCreator;updateMini();}
      }
     if(!photo.isEmpty()){loadThumbnail(creatorAvatar,photo);loadThumbnail(shortAvatar,photo);}
     if(FollowStore.valid(profile.getId()))bindPlaybackFollow(profile.getId(),
         localizedCreator==null?knownName:localizedCreator,photo.isEmpty()?image:photo,i);
    });
   }catch(Exception ignored){}
  });
 }
 private void openCreator(){
  if(current==null||current.getUploaderUrl()==null||current.getUploaderUrl().isEmpty())return;
  openChannel(current.getUploaderUrl(),current.getUploaderName());
 }
 private org.schabi.newpipe.extractor.channel.ChannelInfo getChannel(String url)throws Exception{
  var existing=creatorCache.get(url);
  if(existing!=null)return existing;
  var found=org.schabi.newpipe.extractor.channel.ChannelInfo.getInfo(ContentLocale.YOUTUBE,url);
  creatorCache.put(url,found);return found;
 }
 private void openChannel(String url,String name){
  long ticket=++request;browsingHype=false;browsingFollows=false;channelOpen=true;
  startFeed((name==null?UiText.t(R.string.ui_channel):name)+UiText.t(R.string.ui_loading));
  bindRefresh(()->openChannel(url,name));
  discoveryIO.execute(()->{
   try{
    var channel=getChannel(url);
    ui.post(()->{if(valid(ticket))channelTab(channel,channel.getTabs().stream().noneMatch(t->t.getContentFilters().contains("videos"))&&channel.getTabs().stream().anyMatch(t->t.getContentFilters().contains("shorts")));});
   }catch(Exception e){ui.post(()->failed(ticket,UiText.t(R.string.ui_couldn_t_load_channel),()->openChannel(url,name)));}
  });
 }
 private void channelTab(org.schabi.newpipe.extractor.channel.ChannelInfo channel,boolean shorts){
  long ticket=++request;browsingHype=false;browsingFollows=false;channelOpen=true;channelShortOwner=shorts?channel.getId():null;startFeed(shorts?UiText.t(R.string.ui_shorts_e9096):UiText.t(R.string.ui_videos));
  bindRefresh(()->channelTab(channel,shorts));
  LinearLayout section=column();section.setGravity(Gravity.CENTER_HORIZONTAL);section.setPadding(dp(16),dp(4),dp(16),dp(14));
  LinearLayout top=row();section.addView(top,new LinearLayout.LayoutParams(-1,-2));
  ImageButton back=new ImageButton(this);back.setImageDrawable(new NavIcon(NavIcon.BACK,ink));back.setContentDescription(UiText.t(R.string.ui_back));back.setBackgroundColor(Color.TRANSPARENT);back.setPadding(dp(12),dp(12),dp(12),dp(12));back.setOnClickListener(v->onBackPressed());top.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
  ImageView profile=avatar(80);section.addView(profile,new LinearLayout.LayoutParams(dp(80),dp(80)));loadThumbnail(profile,thumb(channel.getAvatars()));
  TextView title=label(channel.getName(),26,ink);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER);title.setPadding(0,dp(10),0,dp(5));section.addView(title);
  String handle=channelHandle(channel);
  if(!handle.isEmpty()){TextView id=label(handle,13,ink);id.setGravity(Gravity.CENTER);section.addView(id);}
  TextView followers=label("",13,muted);followers.setGravity(Gravity.CENTER);followers.setPadding(0,dp(4),0,0);followers.setVisibility(View.GONE);section.addView(followers);
  showSubscribers(channel,followers);
  String desc=Objects.toString(channel.getDescription(),"").trim();
  if(!desc.isEmpty()){
   TextView preview=label(desc.replaceAll("\\s+"," "),14,muted);preview.setMaxLines(2);preview.setEllipsize(TextUtils.TruncateAt.END);preview.setGravity(Gravity.CENTER);preview.setPadding(0,dp(12),0,0);section.addView(preview,new LinearLayout.LayoutParams(-1,-2));
   preview.setOnClickListener(v->showChannelDetails(channel));
   TextView more=label(UiText.t(R.string.ui_more),13,ink);more.setGravity(Gravity.CENTER);more.setTypeface(null,Typeface.BOLD);more.setOnClickListener(v->showChannelDetails(channel));section.addView(more,new LinearLayout.LayoutParams(-1,dp(36)));
  }
  Button follow=followPill(section,false);
  LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,dp(50));fp.topMargin=dp(8);follow.setLayoutParams(fp);
  bindFollow(follow,channel.getId(),channel.getName(),thumb(channel.getAvatars()),null);
  results.addView(section);
  LinearLayout pills=row();pills.setPadding(dp(12),0,dp(12),0);results.addView(pills);
  channelTabButton(pills,UiText.t(R.string.ui_videos),!shorts,()->channelTab(channel,false));
  channelTabButton(pills,UiText.t(R.string.ui_shorts_e9096),shorts,()->channelTab(channel,true));
  View rule=new View(this);rule.setBackgroundColor(0xff333333);results.addView(rule,new LinearLayout.LayoutParams(-1,dp(1)));
  String type=shorts?"shorts":"videos";
  var tabItem=channel.getTabs().stream().filter(t->t.getContentFilters().contains(type)).findFirst().orElse(null);
  if(tabItem==null){status.setText(shorts?UiText.t(R.string.ui_no_shorts_posted):UiText.t(R.string.ui_no_regular_videos_posted));return;}
  discoveryIO.execute(()->{
   try{
    var data=org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo.getInfo(ContentLocale.YOUTUBE,tabItem);
    List<InfoItem> items=new ArrayList<>(data.getRelatedItems());
    filterChannelItems(items,shorts,tabItem.getId());
    ui.post(()->{
     if(!valid(ticket))return;
     status.setText(items.isEmpty()?UiText.t(R.string.ui_no_videos_to_display):shorts?UiText.t(R.string.ui_channel_shorts):UiText.t(R.string.ui_channel_videos));
     render(results,items,shorts?items:null,false,false);
     if(data.hasNextPage())channelMore(tabItem,data.getNextPage(),shorts,videoKeys(items),0);
    });
   }catch(Exception e){ui.post(()->failed(ticket,UiText.t(R.string.ui_couldn_t_load_channel_list),()->channelTab(channel,shorts)));}
  });
 }
 private String channelHandle(org.schabi.newpipe.extractor.channel.ChannelInfo c){
  for(String url:new String[]{c.getOriginalUrl(),c.getUrl()}){
   if(url==null)continue;String path=Uri.parse(url).getPath();
   if(path!=null&&path.startsWith("/@"))return path.substring(1).split("/",2)[0];
  }
  return "";
 }
 private void channelTabButton(LinearLayout tabs,String title,boolean selected,Runnable click){
  LinearLayout item=column();item.setGravity(Gravity.CENTER);tabs.addView(item,new LinearLayout.LayoutParams(0,dp(46),1));
  TextView t=label(title,15,selected?ink:muted);t.setGravity(Gravity.CENTER);t.setTypeface(null,selected?Typeface.BOLD:Typeface.NORMAL);item.addView(t,new LinearLayout.LayoutParams(-1,0,1));
  View line=new View(this);line.setBackgroundColor(selected?ink:Color.TRANSPARENT);item.addView(line,new LinearLayout.LayoutParams(dp(56),dp(3)));
  item.setOnClickListener(v->click.run());item.setSelected(selected);
 }
 private void showChannelDetails(org.schabi.newpipe.extractor.channel.ChannelInfo channel){
  if(commentSheet!=null||watching||!channelOpen)return;
  channelDetailsSheet=true;detailsSheet=false;
  sheetHeight=Math.round(scene.getHeight()*.88f);
  if(sheetHeight<=0)sheetHeight=dp(Math.round(getResources().getConfiguration().screenHeightDp*.88f));
  commentSheet=WatchSocial.channelDetails(this,scene,channel,sheetHeight,()->closeComments(true));
 }
 private void showSubscribers(org.schabi.newpipe.extractor.channel.ChannelInfo channel,TextView view){
  // NewPipe's counter parser handles English K/M suffixes but misreads e.g. Korean "12.9만".
  String id=channel.getId();
  if(id==null||!id.matches("UC[A-Za-z0-9_-]{22}"))return;
  Long cached=subscriberCache.get(id);
  if(cached!=null){setSubscribers(view,cached);return;}
  if("en".equals(ContentLocale.current().getLanguage())){
   long n=channel.getSubscriberCount();subscriberCache.put(id,n);setSubscribers(view,n);return;
  }
  discoveryIO.submit(()->{
   try{
    var raw=org.schabi.newpipe.extractor.ServiceList.YouTube.getChannelExtractor("https://www.youtube.com/channel/"+id);
    raw.forceLocalization(new Localization("en"));raw.fetchPage();
    long n=raw.getSubscriberCount();subscriberCache.put(id,n);
    ui.post(()->{if(!isDestroyed())setSubscribers(view,n);});
   }catch(Exception ignored){}
  });
 }
 private void setSubscribers(TextView view,long n){
  if(n<0)return;
  view.setText(UiText.t(R.string.ui_subscribers)+WatchSocial.compact(n)+UiText.t(R.string.ui_subscribers_22cc0));view.setVisibility(View.VISIBLE);
 }
 private void channelMore(org.schabi.newpipe.extractor.linkhandler.ListLinkHandler tabItem,org.schabi.newpipe.extractor.Page page,boolean shorts,Set<String> seen,int blanks){
  if(blanks>=3)return;
  new AutoTail(results,scroll,tail->discoveryIO.submit(()->{
   try{
    var delta=org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo.getMoreItems(ContentLocale.YOUTUBE,tabItem,page);
    List<InfoItem> items=new ArrayList<>(delta.getItems());filterChannelItems(items,shorts,tabItem.getId());
    ui.post(()->{
     if(!tail.alive())return;
     tail.remove();items.removeIf(x->!seen.add(videoKey(x)));
     render(results,items,shorts?items:null,false,false);
     if(nextDistinct(page,delta.getNextPage()))channelMore(tabItem,delta.getNextPage(),shorts,seen,items.isEmpty()?blanks+1:0);
    });
   }catch(Exception e){ui.post(tail::failed);}
  }));
 }
 private static void filterChannelItems(List<InfoItem> items,boolean shorts,String owner){
  items.removeIf(x->{
   if(!(x instanceof StreamInfoItem s)||shorts!=isShort(x))return true;
   String url=s.getUploaderUrl();
   if(url==null||url.isEmpty())return false; // The tab already establishes provenance.
   String path=Uri.parse(url).getPath();
   if(path==null||!path.startsWith("/channel/"))return false;
   String id=path.substring("/channel/".length()).split("/",2)[0];
   return id.matches("UC[A-Za-z0-9_-]{22}")&&!id.equals(owner);
  });
 }
 private static final class ChannelShortQueue extends ArrayList<InfoItem>{
  final String owner;
  ChannelShortQueue(String owner){this.owner=owner;}
 }
 private void render(LinearLayout dest,List<? extends InfoItem> list,List<InfoItem> reel,boolean audio,boolean big){
  if(reel!=null&&!audio){renderShortGrid(dest,list);return;}
  List<InfoItem> shorts=new ArrayList<>();
  if(!audio)for(InfoItem candidate:list)if(isShort(candidate))shorts.add(candidate);
  boolean renderedShorts=false;
  int limit=Math.min(30,list.size());
  for(int i=0;i<limit;i++){
   final InfoItem item=list.get(i);
   boolean video=item instanceof StreamInfoItem;
   if(video&&!audio&&isShort(item)){
    if(!renderedShorts){renderShortGrid(dest,shorts);renderedShorts=true;}
    continue;
   }
   String type=item.getInfoType().name();
   boolean channel="CHANNEL".equals(type),playlist="PLAYLIST".equals(type);
   if(!video&&!channel&&!playlist)continue;
   StreamInfoItem s=video?(StreamInfoItem)item:null;
   String sub=video?(s.getUploaderName()==null?"":s.getUploaderName()):channel?UiText.t(R.string.ui_channel):UiText.t(R.string.ui_playlists);
   String duration=isLiveItem(item)?"LIVE":s!=null&&s.getDuration()>0?formatDuration(s.getDuration()):"";
   Runnable click=()->{
    if(video){
     if(longCandidate(item))openFromLongList(dest,item.getUrl(),audio);
     else open(item.getUrl(),audio,null,-1);
    }else openCollection(item.getUrl(),item.getName(),playlist);
   };
   View card=video&&!audio?addFeedVideo(dest,s,duration,click):video&&audio?addMusicCard(dest,s,duration,big,click):addCard(dest,item.getName(),sub,thumb(item.getThumbnails()),duration,false,false,click);
   if(longCandidate(item))card.setTag(new LongEntry(item.getUrl(),audio));
  }
 }
 /** Rows retain their child cards on fold/unfold, preserving pagination and playback queues. */
 private final class VideoPair extends LinearLayout {
  private int columns;
  VideoPair(){super(MainActivity.this);setGravity(Gravity.TOP);setPadding(dp(7),0,dp(7),0);}
  @Override protected void onMeasure(int w,int h){
   int next=FeedLayout.columns(Math.round(View.MeasureSpec.getSize(w)/getResources().getDisplayMetrics().density));
   if(next!=columns){
    columns=next;setOrientation(next==2?HORIZONTAL:VERTICAL);setWeightSum(next==2?2f:-1f);
    for(int i=0;i<getChildCount();i++)configure(getChildAt(i));
   }
   super.onMeasure(w,h);
  }
  private void configure(View child){
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(columns==2?0:-1,-2,columns==2?1:0);
   p.leftMargin=dp(5);p.rightMargin=dp(5);child.setLayoutParams(p);
  }
  void append(View card){addView(card);configure(card);}
 }
 private View addFeedVideo(LinearLayout dest,StreamInfoItem item,String duration,Runnable click){
  String owner=Objects.toString(item.getUploaderName(),"");
  String detail=owner;
  if(item.getViewCount()>=0)detail+=(detail.isEmpty()?"":" · ")+WatchSocial.compact(item.getViewCount())+UiText.t(R.string.ui_views);
  String date=item.getTextualUploadDate();
  if(item.getUploadDate()!=null){
   long days=java.time.temporal.ChronoUnit.DAYS.between(item.getUploadDate().offsetDateTime().toLocalDate(),java.time.LocalDate.now());
   if(days>=0)date=days==0?UiText.t(R.string.ui_today):days<30?days+UiText.t(R.string.ui_days_ago):days<365?(days/30)+UiText.t(R.string.ui_months_ago):(days/365)+UiText.t(R.string.ui_years_ago);
  }
  if(date!=null&&!date.isBlank())detail+=(detail.isEmpty()?"":" · ")+date;
  return addFeedCard(dest,item.getName(),owner,detail,thumb(item.getThumbnails()),thumb(item.getUploaderAvatars()),item.getUploaderUrl(),duration,click);
 }
 private final LruCache<String,MusicAlbums.Track> musicQueueMeta=new LruCache<>(350);
 private void rememberMusicRow(StreamInfoItem item){
  MusicAlbums.Track track=musicTrack(item);if(track!=null)musicQueueMeta.put(track.id(),track);
 }
 private MusicAlbums.Track musicQueueInfo(String url){
  String id=shortVideoKey(url);if(id==null||id.isEmpty())return null;
  return musicQueueMeta.get(id);
 }
 private View addMusicCard(LinearLayout dest,StreamInfoItem item,String duration,boolean big,Runnable click){
  rememberMusicRow(item);
  LinearLayout card=column();card.setPadding(dp(14),0,dp(12),0);
  LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);
  line.setPadding(0,dp(5),0,dp(5));card.addView(line,new LinearLayout.LayoutParams(-1,dp(70)));
  ImageView art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
  art.setBackground(shape(0xff272b31,5));art.setClipToOutline(true);
  line.addView(art,new LinearLayout.LayoutParams(dp(55),dp(55)));
  loadThumbnail(art,thumb(item.getThumbnails()));
  LinearLayout words=column();words.setGravity(Gravity.CENTER_VERTICAL);words.setPadding(dp(12),0,dp(7),0);
  line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  TextView title=label(item.getName(),15,ink);
  title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);words.addView(title);
  String author=Objects.toString(item.getUploaderName(),"");
  TextView owner=label(author+(duration.isEmpty()?"":(author.isEmpty()?"":" · ")+duration),12,muted);
  owner.setMaxLines(1);owner.setEllipsize(TextUtils.TruncateAt.END);owner.setPadding(0,dp(2),0,0);words.addView(owner);
  if(tab==MUSIC&&musicTrack(item)!=null)line.addView(albumIcon(item),new LinearLayout.LayoutParams(dp(44),dp(44)));
  else line.addView(new View(this),new LinearLayout.LayoutParams(dp(44),dp(44)));
  View rule=new View(this);rule.setBackgroundColor(0xff24272a);
  LinearLayout.LayoutParams divider=new LinearLayout.LayoutParams(-1,dp(1));divider.leftMargin=dp(67);card.addView(rule,divider);
  card.setFocusable(true);setIconRipple(card,Color.TRANSPARENT,0);card.setOnClickListener(v->click.run());
  dest.addView(card,new LinearLayout.LayoutParams(-1,-2));return card;
 }
 private View addFeedCard(LinearLayout dest,String title,String owner,String detail,String preview,String avatarUrl,String ownerUrl,String duration,Runnable click){
  boolean compact=dest==related;
  LinearLayout card=compact?row():column();card.setGravity(Gravity.TOP);card.setPadding(compact?dp(4):0,dp(6),compact?dp(4):0,dp(14));
  FrameLayout picture=new FrameLayout(this){
   @Override protected void onMeasure(int w,int h){
    if(View.MeasureSpec.getMode(w)!=View.MeasureSpec.UNSPECIFIED)h=View.MeasureSpec.makeMeasureSpec(FeedLayout.thumbnailHeight(View.MeasureSpec.getSize(w)),View.MeasureSpec.EXACTLY);
    super.onMeasure(w,h);
   }
  };
  picture.setBackground(shape(panel,10));picture.setClipToOutline(true);
  ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);picture.addView(image,new FrameLayout.LayoutParams(-1,-1));
  if(!duration.isEmpty()){
   TextView length=label(duration,12,Color.WHITE);length.setGravity(Gravity.CENTER);length.setPadding(dp(5),0,dp(5),0);length.setBackground(shape("LIVE".equals(duration)?0xffdb2132:0xe6000000,5));
   FrameLayout.LayoutParams at=new FrameLayout.LayoutParams(-2,dp(21),Gravity.BOTTOM|Gravity.RIGHT);at.setMargins(0,0,dp(6),dp(6));picture.addView(length,at);
  }
  card.addView(picture,new LinearLayout.LayoutParams(compact?dp(136):-1,-2));
  LinearLayout meta=row();meta.setGravity(Gravity.TOP);meta.setPadding(dp(compact?10:2),dp(compact?0:10),dp(2),0);
  card.addView(meta,compact?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
  FrameLayout faceBox=new FrameLayout(this);faceBox.setBackground(shape(0xff343434,20));faceBox.setClipToOutline(true);
  String initial=Objects.toString(owner,"").trim();initial=initial.isEmpty()?"?":new String(Character.toChars(initial.codePointAt(0)));
  TextView placeholder=label(initial,15,ink);placeholder.setGravity(Gravity.CENTER);faceBox.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
  ImageView face=new ImageView(this);face.setScaleType(ImageView.ScaleType.CENTER_CROP);faceBox.addView(face,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(dp(compact?28:36),dp(compact?28:36));fp.rightMargin=dp(compact?7:10);meta.addView(faceBox,fp);
  if(avatarUrl!=null&&!avatarUrl.isBlank())loadThumbnail(face,avatarUrl);
  else if(ownerUrl!=null&&!ownerUrl.isBlank()){
   var profile=creatorCache.get(ownerUrl);
   String cached=profile==null?avatarUrls.get(ownerUrl):thumb(profile.getAvatars());
   if(cached!=null&&!cached.isBlank())loadThumbnail(face,cached);
   else if(cached==null)missingAvatars.put(face,ownerUrl);
  }
  if(ownerUrl!=null&&!ownerUrl.isBlank()){faceBox.setContentDescription(owner);faceBox.setOnClickListener(v->openChannel(ownerUrl,owner));}
  LinearLayout words=column();meta.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  TextView name=label(title,compact?14:16,ink);name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));name.setMaxLines(compact?3:2);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
  TextView datum=label(detail,12,muted);datum.setPadding(0,dp(5),0,0);datum.setMaxLines(2);datum.setEllipsize(TextUtils.TruncateAt.END);words.addView(datum);
  card.setFocusable(true);setIconRipple(card,Color.TRANSPARENT,10);card.setOnClickListener(v->click.run());
  // Keep related videos compact enough for the playback page, and pair other lists.
  if(dest==related){dest.addView(card,new LinearLayout.LayoutParams(-1,-2));}
  else{
   View last=dest.getChildCount()==0?null:dest.getChildAt(dest.getChildCount()-1);
   VideoPair pair=last instanceof VideoPair existing&&existing.getChildCount()<2?existing:new VideoPair();
   if(pair.getParent()==null)dest.addView(pair,new LinearLayout.LayoutParams(-1,-2));
   pair.append(card);
  }
  loadThumbnail(image,preview);return card;
 }
 private void loadVisibleAvatars(){
  if(PlaybackPriority.urgent()||avatarLookups.size()>=1||missingAvatars.isEmpty())return;
  Rect visible=new Rect();
  for(var item:new ArrayList<>(missingAvatars.entrySet())){
   ImageView face=item.getKey();String url=item.getValue();
   if(face==null||!face.isAttachedToWindow()||!face.isShown()||!face.getGlobalVisibleRect(visible))continue;
   String cached=avatarUrls.get(url);
   if(cached!=null){missingAvatars.remove(face);if(!cached.isEmpty())loadThumbnail(face,cached);continue;}
   if(!avatarLookups.add(url))continue;
   avatarIO.execute(()->{
    String photo="";
    try{photo=thumb(getChannel(url).getAvatars());}catch(Exception ignored){}
    final String result=photo;
    ui.post(()->{
     avatarLookups.remove(url);if(isDestroyed())return;
     avatarUrls.put(url,result);
     for(var pending:new ArrayList<>(missingAvatars.entrySet())){
      ImageView view=pending.getKey();
      if(view!=null&&url.equals(pending.getValue())){
       missingAvatars.remove(view);if(view.isAttachedToWindow()&&!result.isEmpty())loadThumbnail(view,result);
      }
     }
    });
   });
   break;
  }
 }
 private final class ShortsTiles {
  final LinearLayout grid=column();
  final ArrayList<InfoItem> queue=channelOpen&&channelShortOwner!=null?new ChannelShortQueue(channelShortOwner):new ArrayList<>();
  LinearLayout partial;
  final List<View> gaps=new ArrayList<>();
  final List<View> tiles=new ArrayList<>();
  int columns=FeedLayout.shortsColumns(getResources().getConfiguration().screenWidthDp,queue instanceof ChannelShortQueue);
  ShortsTiles(){grid.setTag(this);grid.setPadding(dp(10),dp(3),dp(10),0);}
  void add(StreamInfoItem item){
   for(InfoItem previous:queue)if(sameVideo(previous.getUrl(),item.getUrl()))return;
   int index=queue.size();queue.add(item);
   View tile=shortTile(item,()->open(item.getUrl(),false,queue,index));
   tiles.add(tile);place(tile,index);
  }
  void reflow(int width){
   int next=FeedLayout.shortsColumns(width,queue instanceof ChannelShortQueue);
   if(next==columns)return;
   columns=next;
   for(View tile:tiles)if(tile.getParent() instanceof ViewGroup parent)parent.removeView(tile);
   grid.removeAllViews();partial=null;gaps.clear();
   for(int i=0;i<tiles.size();i++)place(tiles.get(i),i);
  }
  private void place(View tile,int index){
   int slot=index%columns;
   if(slot==0){partial=row();partial.setGravity(Gravity.TOP);grid.addView(partial);gaps.clear();}
   else if(!gaps.isEmpty()){partial.removeView(gaps.remove(0));}
   LinearLayout.LayoutParams shape=new LinearLayout.LayoutParams(0,-2,1);
   if(slot<columns-1)shape.rightMargin=dp(columns>=3?5:7);
   partial.addView(tile,slot,shape);
   if(slot==0)for(int i=1;i<columns;i++){View gap=new View(MainActivity.this);gaps.add(gap);LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(0,1,1);if(i<columns-1)gp.rightMargin=dp(columns>=3?5:7);partial.addView(gap,gp);}
  }
 }
 private void reflowShortGrids(View view,int width){
  if(view==null)return;
  if(view.getTag() instanceof ShortsTiles tiles){tiles.reflow(width);return;}
  if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)reflowShortGrids(group.getChildAt(i),width);
 }
 private void renderShortGrid(LinearLayout dest,List<? extends InfoItem> entries){
  ShortsTiles tiles=null;
  View last=dest.getChildCount()==0?null:dest.getChildAt(dest.getChildCount()-1);
  if(last!=null&&last.getTag() instanceof ShortsTiles)tiles=(ShortsTiles)last.getTag();
  if(tiles==null){tiles=new ShortsTiles();dest.addView(tiles.grid,new LinearLayout.LayoutParams(-1,-2));}
  int added=0;
  for(InfoItem item:entries){
   if(!(item instanceof StreamInfoItem)||!isShort(item))continue;
   tiles.add((StreamInfoItem)item);
   if(++added==30&&!(tiles.queue instanceof ChannelShortQueue))break;
  }
  if(tiles.queue.isEmpty())dest.removeView(tiles.grid);
 }
 private final LruCache<String,Long> shortDetailViews=new LruCache<>(180);
 private final WeakHashMap<TextView,StreamInfoItem> shortCountLabels=new WeakHashMap<>();
 private String shortCountText(long count){return UiText.t(R.string.ui_views_fc950)+WatchSocial.compact(count)+UiText.t(R.string.ui_views);}
 private void rememberShortViewCount(StreamInfo info){
  if(info==null||!shortPlayback||info.getViewCount()<0)return;
  String key=shortVideoKey(info.getUrl());if(key==null||key.isBlank())return;
  long count=info.getViewCount();shortDetailViews.put(key,count);
  for(var entry:shortCountLabels.entrySet()){
   StreamInfoItem item=entry.getValue();if(!Objects.equals(shortVideoKey(item.getUrl()),key))continue;
   item.setViewCount(count);TextView text=entry.getKey();if(text==null)continue;
   text.setText(shortCountText(count));text.setVisibility(View.VISIBLE);
   if(text.getParent() instanceof View caption&&caption.getParent() instanceof View poster&&poster.getParent() instanceof View tile)tile.setContentDescription(item.getName()+" · "+text.getText());
  }
 }
 private View shortTile(StreamInfoItem item,Runnable click){
  boolean channelTile=channelOpen&&channelShortOwner!=null;
  LinearLayout tile=column();tile.setPadding(0,0,0,dp(12));
  tile.setFocusable(true);tile.setOnClickListener(v->click.run());
  tile.setContentDescription(item.getName());
  FrameLayout poster=new FrameLayout(this){
   @Override protected void onMeasure(int w,int h){
    int px=View.MeasureSpec.getSize(w);
    if(px>0&&View.MeasureSpec.getMode(w)!=View.MeasureSpec.UNSPECIFIED)
     h=View.MeasureSpec.makeMeasureSpec(Math.min(dp(getResources().getConfiguration().screenWidthDp>=600?320:490),Math.round(px*(channelTile?16f/9:1.50f))),View.MeasureSpec.EXACTLY);
    super.onMeasure(w,h);
   }
  };
  poster.setBackground(shape(0xff232229,10));poster.setClipToOutline(true);
  tile.addView(poster,new LinearLayout.LayoutParams(-1,-2));
  ImageView art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
  poster.addView(art,new FrameLayout.LayoutParams(-1,-1));
  loadThumbnail(art,thumb(item.getThumbnails()));
  LinearLayout caption=column();caption.setPadding(dp(9),dp(21),dp(9),dp(8));
  caption.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xf2000000}));
  TextView title=label(item.getName(),channelTile?12:15,Color.WHITE);
  title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
  title.setShadowLayer(dp(2),0,dp(1),0xc0000000);caption.addView(title);
  long listedViews=item.getViewCount();
  String key=shortVideoKey(item.getUrl());Long known=key==null?null:shortDetailViews.get(key);
  if(known!=null)listedViews=known;
  if(listedViews<0)listedViews=ShortsCatalog.viewCount(item.getShortDescription());
  TextView count=label(listedViews>=0?shortCountText(listedViews):"",12,0xffececec);
  count.setPadding(0,dp(3),0,0);count.setSingleLine(true);count.setShadowLayer(dp(2),0,dp(1),0xc0000000);caption.addView(count);
  shortCountLabels.put(count,item);count.setVisibility(listedViews>=0?View.VISIBLE:View.GONE);
  if(listedViews>=0){item.setViewCount(listedViews);tile.setContentDescription(item.getName()+" · "+count.getText());}
  poster.addView(caption,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  if(channelTile)return tile;
  String who=item.getUploaderName();
  if("쇼츠".equals(who))who=null;
  String extra=item.getViewCount()>=0?"":item.getShortDescription();
  String date=item.getTextualUploadDate();
  if(item.getViewCount()>=0&&date!=null&&!date.isEmpty())extra=date;
  if((who!=null&&!who.isEmpty())||(extra!=null&&!extra.isEmpty())){
   LinearLayout meta=row();meta.setPadding(0,dp(6),0,0);tile.addView(meta);
   String avatarUrl=thumb(item.getUploaderAvatars());
   if(!avatarUrl.isEmpty()){
    ImageView face=avatar(29);LinearLayout.LayoutParams facePlace=new LinearLayout.LayoutParams(dp(29),dp(29));
    facePlace.rightMargin=dp(6);meta.addView(face,facePlace);loadThumbnail(face,avatarUrl);
   }
   LinearLayout texts=column();meta.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
   if(who!=null&&!who.isEmpty()){
    TextView name=label(who,12,ink);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);texts.addView(name);
   }
   if(extra!=null&&!extra.isEmpty()){
    TextView datum=label(extra,11,muted);datum.setSingleLine();datum.setEllipsize(TextUtils.TruncateAt.END);texts.addView(datum);
   }
  }
  return tile;
 }
 private String formatDuration(long t){return t>=3600?String.format(Locale.US,"%d:%02d:%02d",t/3600,t/60%60,t%60):String.format(Locale.US,"%d:%02d",t/60,t%60);}
 private String thumb(List<Image> list){
  if(list==null||list.isEmpty())return "";
  for(Image i:list)if(i.getWidth()>=240&&i.getWidth()<=720)return i.getUrl();
  return list.get(list.size()-1).getUrl();
 }
 private View addCard(LinearLayout dest,String title,String subtitle,String preview,String duration,boolean wide,boolean portrait,Runnable click){
  LinearLayout card=wide?column():row();card.setPadding(dp(12),dp(wide?6:8),dp(12),dp(wide?14:8));
  FrameLayout picture=new FrameLayout(this);picture.setBackground(shape(panel,12));picture.setClipToOutline(true);
  ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
  picture.addView(image,new FrameLayout.LayoutParams(-1,-1));
  if(!duration.isEmpty()){TextView length=label(duration,12,ink);length.setGravity(Gravity.CENTER);
   length.setPadding(dp(4),0,dp(4),0);length.setBackground(shape("LIVE".equals(duration)?0xffdb2132:0xe6000000,4));
   FrameLayout.LayoutParams at=new FrameLayout.LayoutParams(-2,dp(21),Gravity.BOTTOM|Gravity.RIGHT);at.setMargins(0,0,dp(6),dp(6));picture.addView(length,at);
  }
  int w=getResources().getConfiguration().screenWidthDp;
  card.addView(picture,new LinearLayout.LayoutParams(wide?-1:dp(portrait?86:138),dp(wide?Math.min(275,Math.max(1,w-24)*9/16):portrait?132:78)));
  LinearLayout words=column();words.setPadding(dp(wide?2:12),dp(wide?9:4),dp(wide?2:6),0);card.addView(words,wide?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
  TextView name=label(title,wide?16:15,ink);name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));name.setMaxLines(wide?2:3);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
  TextView detail=label(subtitle,13,muted);detail.setMaxLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);words.addView(detail);
  card.setFocusable(true);setIconRipple(card,Color.TRANSPARENT,12);card.setOnClickListener(v->click.run());dest.addView(card);
  loadThumbnail(image,preview);return card;
 }
 private void loadThumbnail(ImageView view,String url){
  view.setTag(url);if(url==null||url.isEmpty())return;
  Bitmap cached=thumbs.get(url);if(cached!=null){view.setImageBitmap(cached);return;}
  images.execute(()->{
   HttpURLConnection c=null;
   try{
    URL u=new URL(url);
    String h=u.getHost();
    if(!"https".equals(u.getProtocol())||!(h.endsWith(".ytimg.com")||h.endsWith(".ggpht.com")||h.endsWith(".googleusercontent.com")))return;
    byte[] bytes=ThumbnailDisk.read(getApplicationContext(),url);
    boolean fromDisk=bytes!=null;
    if(!fromDisk){
     c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(5000);
     if(c.getResponseCode()!=200||c.getContentLengthLong()>2_000_000L)return;
     try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
      byte[] buf=new byte[8192];int n;
      while((n=in.read(buf))!=-1){if(out.size()+n>2_000_000)return;out.write(buf,0,n);}
      bytes=out.toByteArray();
     }
    }
    BitmapFactory.Options b=new BitmapFactory.Options();b.inJustDecodeBounds=true;
    BitmapFactory.decodeByteArray(bytes,0,bytes.length,b);
    if(b.outWidth<=0||b.outHeight<=0||b.outWidth>8192||b.outHeight>8192)return;
    b.inJustDecodeBounds=false;b.inSampleSize=1;
    while(Math.max(b.outWidth,b.outHeight)/b.inSampleSize>720)b.inSampleSize*=2;
    Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,b);
    if(bitmap!=null){if(!fromDisk)ThumbnailDisk.put(getApplicationContext(),url,bytes);thumbs.put(url,bitmap);ui.post(()->{if(!isDestroyed()&&Objects.equals(view.getTag(),url))view.setImageBitmap(bitmap);});}
   }catch(Exception ignored){}finally{if(c!=null)c.disconnect();}
  });
 }
 private List<InfoItem> shortQueue,shortMoreFlow,shortRetryFlow;
 private long shortMoreRetryAt;
 private String shortMoreSeed;
 private int shortMoreEmpty;
 private boolean swipeWhenMoreArrives;
 private Boolean currentHistoryKind;
 private record LongEntry(String url,boolean audio){}
 private final ArrayList<LongEntry> longQueue=new ArrayList<>();
 private int longIndex=-1;private String albumPlaybackId;
 private LongEntry nextRelated;
 private static boolean longCandidate(InfoItem item){
  return item instanceof StreamInfoItem&&!isShort(item)&&!isLiveItem(item)&&item.getUrl()!=null;
 }
 private void clearLongQueue(){unshuffledMusic.clear();albumShuffleOn=false;albumRepeatMode=AlbumQueuePolicy.OFF;albumAudioPreferred=true;albumPlaybackId=null;longQueue.clear();longIndex=-1;nextRelated=null;refreshLongNavigation();}
 private void refreshLongNavigation(){
  watchControls.setNavigation(!shortPlayback&&longIndex>0,
    !shortPlayback&&(longIndex>=0&&longIndex+1<longQueue.size()||nextRelated!=null));
 }
 private boolean containsLong(String url){
  for(LongEntry entry:longQueue)if(sameVideo(entry.url(),url))return true;
  return false;
 }
 private void openFromLongList(LinearLayout list,String url,boolean audio){
  if(albumPlaybackId!=null)clearLongQueue();
  if(audio&&list!=related)PlaybackService.resetAlbumRefusals();
  if(list==related){
   while(longQueue.size()>longIndex+1)longQueue.remove(longQueue.size()-1);
  }else clearLongQueue();
  int chosen=-1;
  List<LongEntry> visibleEntries=new ArrayList<>();
  for(int i=0;i<list.getChildCount();i++){
   View child=list.getChildAt(i);
   if(child.getTag() instanceof LongEntry entry)visibleEntries.add(entry);
   else if(child instanceof VideoPair pair)for(int j=0;j<pair.getChildCount();j++)if(pair.getChildAt(j).getTag() instanceof LongEntry entry)visibleEntries.add(entry);
  }
  for(LongEntry entry:visibleEntries){
   if(entry.audio()!=audio)continue;
   if(list==related&&chosen<0&&!sameVideo(entry.url(),url))continue;
   if(!containsLong(entry.url()))longQueue.add(entry);
   if(sameVideo(entry.url(),url)){
    for(int j=0;j<longQueue.size();j++)if(sameVideo(longQueue.get(j).url(),url)){chosen=j;break;}
   }
  }
  if(chosen<0){longQueue.add(new LongEntry(url,audio));chosen=longQueue.size()-1;}
  longIndex=chosen;
  open(url,audio,null,-1,false,Boolean.FALSE,true);
 }
 private void offerMediaNavigation(){
  if(currentUrl==null)return;
  String url=PlaybackBookmark.publicUrl(currentUrl,shortPlayback,musicContext);
  List<String> items=new ArrayList<>();
  int at=shortPlayback?shortIndex:longIndex;
  if(shortPlayback){
   if(shortQueue==null)return;
   if(shortIndex<0||shortIndex>=shortQueue.size())return;
   int start=Math.max(0,shortIndex-1);
   for(int i=start;i<Math.min(shortQueue.size(),shortIndex+2);i++)
    items.add(PlaybackBookmark.publicUrl(shortQueue.get(i).getUrl(),true,false));
   at=shortIndex-start;
  }else{
   for(LongEntry item:longQueue)items.add(PlaybackBookmark.publicUrl(item.url(),false,musicContext));
   if(nextRelated!=null&&(!musicContext||albumRepeatMode!=AlbumQueuePolicy.ALL))items.add(PlaybackBookmark.publicUrl(nextRelated.url(),false,musicContext));
  }
  for(int i=items.size()-1;i>=0;i--)if(items.get(i)==null){items.remove(i);if(i<at)at--;else if(i==at)return;}
  PlaybackService.offerNavigation(url,items,at,playbackQuality(),musicContext?albumPlaybackId:null,albumRepeatMode,albumShuffleOn,albumAudioPreferred,musicContext);
 }
 void skipShortFromMedia(int delta){
  if(resumed&&shortPlayback&&!isInPictureInPictureMode()&&changedPlayback){
   android.util.Log.d("TubeMediaKeys","shorts skip");
   jumpShort(delta);
  }
 }
 private final Runnable dismissMediaSkipHint=()->hideMediaSkipHint();
 private void hideMediaSkipHint(){
  ui.removeCallbacks(dismissMediaSkipHint);
  if(mediaSkipHint!=null)mediaSkipHint.setVisibility(View.GONE);
 }
 StreamInfo readyForMediaSkip(String url){return streamWarmup.ready(url);}
 void showMediaSkip(int direction){
  if(!resumed||!watching||shortPlayback||musicContext||isInPictureInPictureMode()||isFinishing()||isDestroyed())return;
  ui.removeCallbacks(dismissMediaSkipHint);
  NavIcon icon=new NavIcon(direction<0?NavIcon.PREVIOUS:NavIcon.NEXT,ink);
  icon.setBounds(0,0,dp(22),dp(22));
  mediaSkipHint.setCompoundDrawables(icon,null,null,null);
  mediaSkipHint.setText(direction<0?UiText.t(R.string.ui_previous_video):UiText.t(R.string.ui_next_video));
  mediaSkipHint.setVisibility(View.VISIBLE);
  ui.postDelayed(dismissMediaSkipHint,1100);
 }
 void mediaItemChanged(PlaybackBookmark point){
  if(isDestroyed()||isFinishing())return;
  if(!resumed){return;}
  boolean visible=watching;
  restore(point);
  if(!visible)displayWatch(false);
 }
 private void jumpLong(int direction){
  if(!watching||shortPlayback||longIndex<0)return;
  int index=musicContext?AlbumQueuePolicy.target(longQueue.size(),longIndex,direction,albumRepeatMode):longIndex+direction;
  if(index<0&&musicContext&&direction>0&&albumPlaybackId==null&&albumRepeatMode!=AlbumQueuePolicy.ALL&&nextRelated!=null)index=longQueue.size();
  if(index<0)return;
  if(index>=longQueue.size()){
   if(nextRelated==null)return;
   longQueue.add(nextRelated);
  }
  longIndex=index;
  LongEntry target=longQueue.get(index);
  showMediaSkip(direction);
  open(target.url(),target.audio(),null,-1,false,Boolean.FALSE,true);
 }
 private void bindLongQueue(StreamInfo info,String url){
  if(shortPlayback){clearLongQueue();return;}
  if(albumPlaybackId!=null||musicContext&&albumRepeatMode==AlbumQueuePolicy.ALL){nextRelated=null;refreshLongNavigation();return;}
  if(longIndex<0){longQueue.add(new LongEntry(url,musicContext));longIndex=0;}
  for(InfoItem candidate:musicContext?info.getRelatedItems():recommendRelated(info)){
   if(longCandidate(candidate)&&!containsLong(candidate.getUrl())&&(!musicContext||!MusicSearchRank.likelyNonMusic(candidate.getName()))){
    if(musicContext&&candidate instanceof StreamInfoItem s)rememberMusicRow(s);
    nextRelated=new LongEntry(candidate.getUrl(),musicContext);break;
   }
  }
  if(musicContext&&nextRelated==null){
   List<InfoItem> candidates=musicCache.isEmpty()?LandingSnapshot.read(this,MUSIC):musicCache;
   for(InfoItem candidate:candidates)if(musicRecommendation(candidate)&&!containsLong(candidate.getUrl())){
    if(candidate instanceof StreamInfoItem s)rememberMusicRow(s);
    nextRelated=new LongEntry(candidate.getUrl(),true);break;
   }
  }
  refreshLongNavigation();
 }
 private void open(String url,boolean audio,List<InfoItem> reel,int at){
  open(url,audio,reel,at,false,null);
 }
 private void openHistory(JSONObject entry){
  Boolean kind=entry.opt("short") instanceof Boolean?(Boolean)entry.opt("short"):null;
  open(entry.optString("url"),entry.optBoolean("audio"),null,-1,true,kind);
 }
 private void open(String url,boolean audio,List<InfoItem> reel,int at,boolean historyOpen,Boolean knownKind){
  open(url,audio,reel,at,historyOpen,knownKind,false);
 }
 private void open(String url,boolean audio,List<InfoItem> reel,int at,boolean historyOpen,Boolean knownKind,boolean keepLongQueue){
  open(url,audio,reel,at,historyOpen,knownKind,keepLongQueue,null);
 }
 private void open(String url,boolean audio,List<InfoItem> reel,int at,boolean historyOpen,Boolean knownKind,boolean keepLongQueue,PlaybackBookmark resume){
  open(url,audio,reel,at,historyOpen,knownKind,keepLongQueue,resume,0);
 }
 void openVideoLink(VideoLink link){
  var p=PlaybackService.player;
  if(watching&&changedPlayback&&current!=null&&link.id().equals(current.getId())&&p!=null){
   if(link.milliseconds()<0)return;
   if(!p.isCurrentMediaItemSeekable()||!p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)){
    Toast.makeText(this,UiText.t(R.string.timestamp_unavailable),Toast.LENGTH_SHORT).show();return;
   }
   long at=link.milliseconds(),duration=p.getDuration();
   if(duration>0)at=Math.min(at,Math.max(0,duration-1));
   shortEndPending=false;
   p.seekTo(at);PlaybackService.checkpoint();
   android.util.Log.d("TubeTiming","timestamp seek "+at);
   return;
  }
  closeSearch();closeSettings();closeDrawer();
  open(link.url(),link.music(),null,-1,false,link.shorts()?Boolean.TRUE:null,false,null,Math.max(0,link.milliseconds()));
 }
 void openHashtag(String tag){
  if(!HashtagLink.valid(tag))return;
  closeSearch();closeSettings();closeDrawer();closeComments(false);
  browsingLive=false;tab=HOME;
  String term="#"+tag;
  query.setText(term);
  listSearch(term,"all",false,false);
  android.util.Log.d("TubeTiming","hashtag search opened");
 }
 private void open(String url,boolean audio,List<InfoItem> reel,int at,boolean historyOpen,Boolean knownKind,boolean keepLongQueue,PlaybackBookmark resume,long initialPosition){
  Uri u=Uri.parse(url);String host=u.getHost();
  if(!"https".equals(u.getScheme())||host==null||u.getUserInfo()!=null||!(host.equals("youtu.be")||host.equals("youtube.com")||host.endsWith(".youtube.com"))){status.setText(UiText.t(R.string.ui_enter_a_video_link));return;}
  cancelSpeedHold();resetRelatedPanel();closeAlbumSheet(false);
  closeComments(false);resetInlineDetails();clearShortFailure();hideShortSignal();shortProgress.reset();if(shortPan!=null&&!panCommit)shortPan.reset();if(captions!=null)captions.reset();
  if(commentCountJob!=null)commentCountJob.cancel(true);
  likePill.setText("?");likePill.setContentDescription(UiText.t(R.string.ui_loading_likes));
  commentCount.setText("");commentPreview.setText(UiText.t(R.string.ui_view_comments));resetAvatar(commentPreviewAvatar);
  commentPreviewAvatar.setVisibility(View.GONE);
  shortComments.setText("—");shortComments.setContentDescription(UiText.t(R.string.ui_view_comments));longComments.setText(UiText.t(R.string.ui_comments_3ae2d));
  if(!watching){returnRefresh=refreshAction!=null&&valid(refreshTicket);returnLanding=activeLanding(tab);}
  resetFeedPull();
  ++request;long openSeries=++series; if(playbackJob!=null)playbackJob.cancel(true);if(preloadJob!=null)preloadJob.cancel(false);
  pendingPlayback=null;restoring=resume;qualityOverride=-1;cancelMusicLyrics();if(albumLyricNow!=null)albumLyricNow.setVisibility(View.GONE);
  boolean attached=resume!=null&&resume.matches(PlaybackService.active());
  StreamInfo attachedInfo=attached?PlaybackService.activeInfo(resume):null;
  if(resume==null){
   // New explicit selections never reuse the stopped/failed session's metadata.
   // Do not turn the current session's access refusal into an automatic retry.
   if(PlaybackService.accessDenied()&&sameVideo(currentUrl,url))discardPlaybackMetadata(url);
   PlaybackService.clearPlayback(this);
  }
  shortQueue=reel;shortIndex=at>=0&&reel!=null?at:-1;
  shortPlayback=(reel!=null&&at>=0)||(u.getPath()!=null&&u.getPath().startsWith("/shorts/"))||Boolean.TRUE.equals(knownKind);
  currentHistoryKind=shortPlayback?Boolean.TRUE:knownKind;
  boolean checkHistoryKind=historyOpen&&!audio&&currentHistoryKind==null&&!"music.youtube.com".equals(host);
  full=shortPlayback||(resume!=null&&resume.full())||(keepLongQueue&&watching&&full);
  if(!keepLongQueue)clearLongQueue();else{nextRelated=null;refreshLongNavigation();}
  PlaybackService.Navigation albumResume=resume==null?null:PlaybackService.navigationFor(resume);
  if(albumResume!=null&&resume.music()){
   albumPlaybackId=albumResume.albumId();albumRepeatMode=albumResume.repeat();albumShuffleOn=albumResume.shuffled();albumAudioPreferred=albumResume.audioPreferred();
   longQueue.clear();for(String item:albumResume.items())longQueue.add(new LongEntry(item,true));longIndex=albumResume.index();
  }
  lastSeekTap=0;
  musicContext=!shortPlayback&&(audio||"music.youtube.com".equals(host));playingMusic=resume!=null?resume.audioOnly():musicContext&&albumAudioPreferred;
  audioSwitch.setVisibility(View.GONE);musicQuality.setVisibility(View.GONE);watchDownload.setEnabled(true);
  stats.setText("");fullTitle.setText(UiText.t(R.string.ui_loading_884ca));fullChannel.setText("");fullLikes.setText("—");
  bindPlaybackFollow(null,"","",null);changedPlayback=attached;shortEndPending=false;swipeWhenMoreArrives=false;current=null;currentUrl=url;updateLocalLike();
  audioTrackKey=resume==null?null:resume.audioTrack();localizedTitle=null;localizedCreator=null;
  watchControls.setAudioOptions(false,null);PlayerBytes.cancel();
  related.removeAllViews();byline.setText("");resetAvatar(creatorAvatar);resetAvatar(shortAvatar);now.setText(UiText.t(R.string.ui_loading_video));watchStatus.setText("");if(resume!=null&&!resume.title().isEmpty()){now.setText(resume.title());fullTitle.setText(resume.title());}
  displayWatch(true);watchScroll.scrollTo(0,0);hideKeyboard();
  if(shortPlayback&&!panCommit&&reel!=null&&at>=0&&at<reel.size()&&shortPan!=null){
   InfoItem preview=reel.get(at);fullTitle.setText(preview.getName());
   if(preview instanceof StreamInfoItem s){fullChannel.setText(s.getUploaderName());loadThumbnail(shortAvatar,thumb(s.getUploaderAvatars()));}
   shortPan.showInitial((picture,title)->{loadThumbnail(picture,thumb(preview.getThumbnails()));title.setText("");});
  }
  long started=SystemClock.elapsedRealtime();final boolean warm=streamWarmup.isWarm(url);
  playbackJob=playbackIO.submit(()->{
   if(checkHistoryKind){
    Boolean recovered=HistoryVideoKind.lookup(shortVideoKey(url));
    if(Thread.currentThread().isInterrupted())return;
    if(recovered!=null)ui.post(()->{
     if(!validPlayback(openSeries))return;
     currentHistoryKind=recovered;
     if(recovered){shortPlayback=true;full=true;musicContext=false;displayWatch(true);}
    });
   }
   try{
    StreamInfo info=attachedInfo!=null?attachedInfo:streamWarmup.loadForPlayback(getApplicationContext(),url,resume!=null);
    android.util.Log.d("TubeTiming","stream info "+(SystemClock.elapsedRealtime()-started)+"ms warm="+warm);
    ui.post(()->{
     if(!validPlayback(openSeries))return;
     if(!shortPlayback&&!musicContext&&info.isShortFormContent()){
      currentHistoryKind=true;shortPlayback=true;full=true;musicContext=false;displayWatch(true);
     }
     current=info;rememberShortViewCount(info);currentUrl=url;
     String key=shortVideoKey(url);
     localizedTitle=titleCache.get(ContentLocale.current().toLanguageTag()+":"+key);
     now.setText(displayTitle(info));byline.setText(info.getUploaderName());fillSocial(info);
     if(localizedTitle==null)scheduleLocalizedTitle(info,key,openSeries);
     PlaybackService.Navigation saved=resume==null||shortPlayback?null:PlaybackService.navigationFor(resume);
     if(saved!=null){
      albumPlaybackId=saved.albumId();albumRepeatMode=saved.repeat();albumShuffleOn=saved.shuffled();albumAudioPreferred=saved.audioPreferred();longQueue.clear();
      for(String item:saved.items())longQueue.add(new LongEntry(item,musicContext));
      longIndex=saved.index();
      if(albumPlayerMode())displayWatch(true);
     }
     bindLongQueue(info,url);
     if(resume!=null&&resume.matches(PlaybackService.active())){
      changedPlayback=true;setObservedPlayer(PlaybackService.player);syncAudioOptions();offerMediaNavigation();
     }else if(resume!=null)startAt(resume.position(),false);
     else if(initialPosition>0&&!isLive(info))startAt(info.getDuration()>0?Math.min(initialPosition,info.getDuration()*1000-1):initialPosition,true);
     else startCurrent(false);
     if(resume==null)remember(info,musicContext);
     if(shortPlayback&&shortQueue==null)loadSharedShortQueue(info,openSeries);else warmNext(info,openSeries);
     if(shortQueue!=null){
      LinearLayout row=row();related.addView(row);
      if(shortIndex>0)button(row,UiText.t(R.string.ui_previous_short),()->jumpShort(-1),false);
      if(shortIndex+1<shortQueue.size())button(row,UiText.t(R.string.ui_next_short),()->jumpShort(1),false);
     }
     if(albumPlaybackId!=null&&musicContext){renderAlbumQueue();}
     else if(shortQueue==null&&!info.getRelatedItems().isEmpty()){
      TextView sub=label(UiText.t(R.string.ui_up_next),17,ink);sub.setPadding(0,dp(14),0,dp(4));related.addView(sub);
      renderRelated(related,musicContext?distinct(info.getRelatedItems()):recommendRelated(info),0,musicContext);
     }
    });
   }catch(Exception e){ui.post(()->{if(validPlayback(openSeries)){
    if(resume!=null){
     watchStatus.setText(UiText.t(R.string.ui_previous_playback_information_is_unavailable_press_play_to_retry));
     button(related,UiText.t(R.string.ui_try_again),()->restore(resume),false);return;
    }
    now.setText(UiText.t(R.string.ui_can_t_play));fullTitle.setText(UiText.t(R.string.ui_can_t_play));
    watchStatus.setText(UiText.metadataFailure(e));
    LinearLayout r=row();related.addView(r);button(r,UiText.t(R.string.ui_try_again),()->open(url,audio,reel,at,historyOpen,knownKind,keepLongQueue),false);
    String id=shortVideoKey(url);
    if(id.matches("[A-Za-z0-9_-]{11}")){
     if(shortPlayback)showShortFailure(id,()->open(url,audio,reel,at,historyOpen,knownKind));
     else button(r,UiText.t(R.string.ui_watch_in_official_player),()->openOfficialPlayer(id),false);
    }
   }});}
  });
 }
 private boolean validPlayback(long ticket){return ticket==series&&!isDestroyed()&&!isFinishing();}
 private void restoreFromCheckpoint(){
  PlaybackBookmark point=PlaybackService.active();
  if(point==null)point=PlaybackBookmark.read(this);
  if(point!=null)restore(point);
 }
 private void restore(PlaybackBookmark point){
  open(point.url(),point.music(),null,-1,false,point.shorts(),false,point);
 }
 @Override protected void onResume(){
  super.onResume();resumed=true;
  ui.postDelayed(this::maybeRecommendationConsent,Math.max(350,startupDeadline-SystemClock.elapsedRealtime()+350));
  FollowJob.schedule(this); updateAlertBell();
  VideoCapabilities.updateDisplay(this);
  PlaybackService.setAppResumed(true);
  PlaybackBookmark active=PlaybackService.active();
  String shown=PlaybackBookmark.publicUrl(currentUrl,shortPlayback,musicContext);
  if(changedPlayback&&active!=null&&!active.url().equals(shown))mediaItemChanged(active);
  long now=SystemClock.elapsedRealtime(),away=leftAt<0?0:now-leftAt;
  leftAt=-1;
  // A foreground return is not a request to refresh the user's feed.
  Runnable pending=pendingPlayback;pendingPlayback=null;
  if(pending!=null){pending.run();return;}
  if(watching&&changedPlayback){
   var p=PlaybackService.player;
   if(p==null||p.getMediaItemCount()==0){restoreFromCheckpoint();}
   else if(p.getPlayerError()==null&&resumeWasPlaying&&shortPlayback&&p.getPlaybackState()!=Player.STATE_ENDED)p.play();
   if(current!=null)warmNext(current,series);
  }
 }
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!focused)cancelSpeedHold();}
 @Override protected void onPause(){if(backupPanel!=null)backupPanel.stopLan();
  cancelSpeedHold();resetRelatedPanel();
  if(captions!=null)captions.hide();
  var player=PlaybackService.player;
  resumeWasPlaying=player!=null&&(player.getPlayWhenReady()||PlaybackService.wantsPlay());
  resumed=false;shortsAutoplayRequest=-1;hideMediaSkipHint();leftAt=SystemClock.elapsedRealtime();
  PlaybackService.setAppResumed(false);
  PlaybackService.checkpoint();
  if(shortPlayback&&officialPlayer!=null)officialPlayer.dismiss();
  super.onPause();
 }
 @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("player_visible",watching);super.onSaveInstanceState(out);}
 private View shortFailure;
 private void showShortFailure(String id,Runnable retry){
  LinearLayout box=column();box.setGravity(Gravity.CENTER);box.setPadding(dp(12),dp(10),dp(12),dp(10));
  box.setBackground(shape(0xe8202020,16));
  button(box,UiText.t(R.string.ui_watch_in_official_player),()->openOfficialPlayer(id),false);
  button(box,UiText.t(R.string.ui_try_again),retry,false);
  shortFailure=box;
  fullOverlay.addView(box,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
 }
 private void clearShortFailure(){
  if(shortFailure!=null){fullOverlay.removeView(shortFailure);shortFailure=null;}
 }
 private void openOfficialPlayer(String id){
  officialPlayer=OfficialPlayback.show(this,id,()->{officialPlayer=null;restorePlaybackBars();});
 }
 private String displayTitle(StreamInfo info){
  return localizedTitle!=null&&!localizedTitle.isEmpty()?localizedTitle:info.getName();
 }
 private void scheduleLocalizedTitle(StreamInfo info,String id,long ticket){
  if(!id.matches("[A-Za-z0-9_-]{11}"))return;
  Locale locale=ContentLocale.current();
  String cacheKey=locale.toLanguageTag()+":"+id;
  ui.postDelayed(()->{
   if(ticket!=series||isDestroyed()||!watching||current!=info)return;
   discoveryIO.submit(()->{
    String title="";
    try{title=LocalizedTitle.lookup(id,locale);}catch(Exception ignored){}
    if(title.isEmpty())return;
    final String found=title;
    ui.post(()->{
     if(isDestroyed())return;
     titleCache.put(cacheKey,found);
     if(series!=ticket||current!=info)return;
     localizedTitle=found;
     now.setText(found);fullTitle.setText(found);
     if(changedPlayback)PlaybackService.title=found;
     if(!found.equals(info.getName())){
      android.util.Log.d("TubeLocale","translated title available for "+locale.toLanguageTag());
      remember(info,musicContext);
     }
    });
   });
  },1200);
 }
  private ShortsTiles tilesForQueue(List<InfoItem> list){
  for(int i=results.getChildCount()-1;i>=0;i--){
   Object marker=results.getChildAt(i).getTag();
   if(marker instanceof ShortsTiles){
    ShortsTiles tiles=(ShortsTiles)marker;
    if(list==null||list==tiles.queue)return tiles;
   }
  }
  return null;
 }
 private void extendShortsGrid(){
  ShortsTiles tiles=tilesForQueue(null);
  if(tiles==null||tiles.queue.isEmpty())return;
  InfoItem last=tiles.queue.get(tiles.queue.size()-1);
  requestMoreShorts(tiles.queue,last.getName(),last.getUrl(),
      last instanceof StreamInfoItem?((StreamInfoItem)last).getUploaderName():null,Collections.emptyList(),false);
 }
 private void extendPlayingShorts(){
  if(shortPlayback&&changedPlayback&&shortQueue!=null)offerMediaNavigation();
  if(!watching||!shortPlayback||!changedPlayback||current==null||shortQueue==null||shortIndex<0
     ||shortQueue.size()-shortIndex-1>5||isInPictureInPictureMode()||!hasWindowFocus())return;
  requestMoreShorts(shortQueue,displayTitle(current),currentUrl,current.getUploaderName(),current.getRelatedItems(),false);
 }
 private void requestMoreShorts(List<InfoItem> list,String title,String url,String author,List<InfoItem> related,boolean force){
  if(list instanceof ChannelShortQueue||list.isEmpty()||shortMoreFlow==list||isDestroyed())return;
  long now=SystemClock.elapsedRealtime();
  if(list!=shortRetryFlow){shortRetryFlow=list;shortMoreRetryAt=0;shortMoreSeed=null;shortMoreEmpty=0;}
  if(!Objects.equals(url,shortMoreSeed)){shortMoreSeed=url;shortMoreEmpty=0;}
  if(now<shortMoreRetryAt)return;
  shortMoreFlow=list;
  final String term=query.getText().toString().trim();
  Set<String> seen=recentPlayedIds();seen.addAll(videoKeys(list));
  final int epoch=recommendationEpoch;
  final List<InfoItem> initial=new ArrayList<>(related);
  LinkedHashSet<String> hints=new LinkedHashSet<>();
  List<String> contextual=ShortSuggestions.terms(term,title,author,url);if(!contextual.isEmpty())hints.add(contextual.get(0));
  hints.addAll(interestTerms(true));hints.addAll(contextual);
  final List<String> lanesToFetch=new ArrayList<>(hints);
  discoveryIO.submit(()->{
   List<List<InfoItem>> lanes=new ArrayList<>();lanes.add(initial.stream().filter(MainActivity::isShort).collect(java.util.stream.Collectors.toList()));
   int fetched=0;for(String hint:lanesToFetch){
    if(epoch!=recommendationEpoch)return;
    try{lanes.add(ShortsCatalog.search(hint).stream().filter(MainActivity::isShort).collect(java.util.stream.Collectors.toList()));}catch(Exception ignored){}
    if(++fetched>=4)break;
   }
   List<InfoItem> more=FeedRotation.unseen(lanes,seen,Collections.emptySet(),MainActivity::videoKey,14);
   ui.post(()->{
    if(epoch!=recommendationEpoch||shortMoreFlow!=list)return;
    shortMoreFlow=null;
    if(isDestroyed())return;
    ShortsTiles tiles=tilesForQueue(list);
    if(list!=shortQueue&&tiles==null)return;
    if(shortRetryFlow==list){
     shortMoreRetryAt=SystemClock.elapsedRealtime()+(more.isEmpty()?17000:2600);
     if(more.isEmpty()&&Objects.equals(shortMoreSeed,url))shortMoreEmpty++;else shortMoreEmpty=0;
    }
    Set<String> excluded=recentPlayedIds();excluded.addAll(videoKeys(list));more.removeIf(x->excluded.contains(videoKey(x)));
    if(more.isEmpty())return;
    int before=list.size();
    for(InfoItem item:more){
     if(tiles!=null)tiles.add((StreamInfoItem)item);else list.add(item);
    }
    android.util.Log.d("TubeShorts","recommended more "+(list.size()-before)+" total="+list.size());
    if(list==shortQueue&&watching&&shortPlayback){
     offerMediaNavigation();
     if(swipeWhenMoreArrives&&shortIndex+1<list.size()&&!shortGesture&&!shortPan.isSettling()&&commentSheet==null){
      swipeWhenMoreArrives=false;shortPan.begin(1);shortPan.finish(true);
     }else{
      advanceEndedShort();
      if(current!=null)warmNext(current,series);
     }
    }
   });
  });
 }
 private static void collectNewShorts(List<InfoItem> from,Set<String> seen,List<InfoItem> into){
  for(InfoItem item:from){
   if(!(item instanceof StreamInfoItem)||!isShort(item))continue;
   String key=shortVideoKey(item.getUrl());
   if(!key.isEmpty()&&seen.add(key))into.add(item);
   if(into.size()>=14)return;
  }
 }
 private static String shortVideoKey(String raw){
  if(raw==null||raw.isEmpty())return "";
  Uri u=Uri.parse(raw);String id=u.getQueryParameter("v");
  if(id==null)id=u.getLastPathSegment();
  return id==null?"":id;
 }
 private void trySwipeBeyondShorts(){
  if(shortQueue==null||current==null||shortQueue instanceof ChannelShortQueue)return;
  swipeWhenMoreArrives=true;
  requestMoreShorts(shortQueue,displayTitle(current),currentUrl,current.getUploaderName(),current.getRelatedItems(),true);
 }
 private void loadSharedShortQueue(StreamInfo info,long ticket){
  final String url=currentUrl;
  final List<InfoItem> fallback=new ArrayList<>(cachedShorts);
  final Set<String> seen=recentPlayedIds();
  discoveryIO.submit(()->{
   List<InfoItem> candidates=new ArrayList<>();
   try{
    String channelUrl=info.getUploaderUrl();
    if(channelUrl!=null&&!channelUrl.isEmpty())candidates.addAll(Extractor.channelShorts(getChannel(channelUrl).getId()));
   }catch(Exception ignored){}
   candidates.addAll(fallback);
   candidates.removeIf(it->!isShort(it)||sameVideo(it.getUrl(),url)||seen.contains(videoKey(it)));
   StreamInfoItem first=new StreamInfoItem(0,url,info.getName(),StreamType.VIDEO_STREAM);
   first.setShortFormContent(true);
   candidates.add(0,first);
   final List<InfoItem> items=distinct(candidates);
   ui.post(()->{
    if(isDestroyed()||series!=ticket||!shortPlayback||shortQueue!=null)return;
    if(!items.isEmpty()){shortQueue=new ArrayList<>(items);shortIndex=0;offerMediaNavigation();warmNext(info,ticket);extendPlayingShorts();}
   });
  });
 }
 private boolean sameVideo(String a,String b){
  if(a==null||b==null)return false;
  Uri x=Uri.parse(a),y=Uri.parse(b);
  String left=x.getQueryParameter("v"),right=y.getQueryParameter("v");
  if(left==null)left=x.getLastPathSegment();if(right==null)right=y.getLastPathSegment();
  return left!=null&&left.equals(right);
 }
 private void warmNext(StreamInfo info,long ticket){
  final String to;
  if(shortQueue!=null&&shortIndex>=0&&shortIndex+1<shortQueue.size())to=shortQueue.get(shortIndex+1).getUrl();
  else if(!shortPlayback)to=longIndex>=0&&longIndex+1<longQueue.size()?longQueue.get(longIndex+1).url():nextRelated==null?null:nextRelated.url();
  else to=null;
  if(to==null||warmSeries==ticket&&Objects.equals(warmTarget,to))return;
  warmSeries=ticket;warmTarget=to;
  final boolean warmMedia=shortPlayback;
  final int qualityHint=shortPlayback?shortQualityMode:selected;final long epoch=PlayerBytes.epoch();
  final String second=warmMedia&&shortQueue!=null&&shortIndex+2<shortQueue.size()?shortQueue.get(shortIndex+2).getUrl():null;
  final boolean music=musicContext,audioOnly=playingMusic;
  ui.postDelayed(()->{
   if(isDestroyed()||ticket!=series||!watching)return;
   preloadJob=preloadIO.submit(()->{
    try{
     StreamInfo next=streamWarmup.get(to);
     if(warmMedia)ui.post(()->warmMediaWhenReady(next,ticket,epoch,qualityHint,music,audioOnly,0));
     if(second!=null&&!PlaybackPriority.urgent()&&!Thread.currentThread().isInterrupted())streamWarmup.get(second);
    }catch(Exception ignored){}
   });
  },100);
 }
 private void warmMediaWhenReady(StreamInfo info,long ticket,long epoch,int quality,boolean music,boolean audioOnly,int attempts){
  if(ticket!=series||!watching||!shortPlayback||!resumed||isDestroyed())return;
  var p=PlaybackService.player;
  if(p==null||PlaybackPriority.urgent()||!PlaybackStability.mayPrefetch(p.getPlaybackState()==Player.STATE_READY,p.isPlaying(),p.getTotalBufferedDuration(),p.getDuration()-p.getCurrentPosition(),p.getPlaybackParameters().speed)){
   if(attempts<40)ui.postDelayed(()->warmMediaWhenReady(info,ticket,epoch,quality,music,audioOnly,attempts+1),500);
   return;
  }
  final long activeEpoch=PlayerBytes.epoch();
  mediaWarmIO.submit(()->{
   if(PlaybackPriority.urgent()||activeEpoch!=PlayerBytes.epoch())return;
   var source=PlaybackSelection.choose(info,music,audioOnly,null,quality,true);
   if(source==null||source.liveUrl()!=null)return;
   PlayerBytes.warm(getApplicationContext(),source.audio(),activeEpoch);
   PlayerBytes.warm(getApplicationContext(),source.video(),activeEpoch);
   var video=source.audioOnly()?null:PlaybackSelection.videoChoice(info,quality,true).video();
   if(video!=null&&video.getIndexStart()>=0&&video.getIndexEnd()>=video.getIndexStart()&&video.getIndexEnd()-video.getIndexStart()<256*1024)
    PlayerBytes.warmRange(getApplicationContext(),source.video(),video.getIndexStart(),video.getIndexEnd()-video.getIndexStart()+1,activeEpoch);
  });
 }
 private void retryPlayback(){
  if(PlaybackService.accessDenied()){
   Toast.makeText(this,UiText.t(R.string.access_refused),Toast.LENGTH_SHORT).show();return;
  }
  if(PlaybackService.active()!=null){PlaybackService.retry();return;}
  PlaybackBookmark point=restoring!=null?restoring:PlaybackBookmark.read(this);
  if(point!=null)restore(point);
 }
 private void syncRecoveryStatus(){
  if(!changedPlayback||current==null||PlaybackService.player==null)return;
  PlaybackBookmark active=PlaybackService.active();
  if(active==null||!Objects.equals(active.url(),PlaybackBookmark.publicUrl(currentUrl,shortPlayback,musicContext)))return;
  StreamInfo fresh=PlaybackService.activeInfo(active);
  if(fresh!=null&&fresh!=current){current=fresh;syncAudioOptions();}
  var error=PlaybackService.player.getPlayerError();
  if(PlaybackService.accessDenied()){
   recoveryNotice=true;setIfChanged(watchStatus,UiText.t(R.string.access_refused));
  }else if(PlaybackService.recovering()){
   recoveryNotice=true;setIfChanged(watchStatus,UiText.t(R.string.ui_reconnecting));
  }else if(PlaybackService.recoveryExhausted()||error!=null&&!PlaybackRecovery.transport(error)){
   recoveryNotice=true;setIfChanged(watchStatus,UiText.t(R.string.ui_connection_lost_press_play_to_reconnect));
  }else if(recoveryNotice&&error==null&&PlaybackService.player.getPlaybackState()==Player.STATE_READY){
   recoveryNotice=false;watchStatus.setText("");
  }
 }
 private boolean bindShortPreview(int direction,ImageView picture,TextView title){
  if(shortQueue==null||shortIndex+direction<0||shortIndex+direction>=shortQueue.size())return false;
  InfoItem item=shortQueue.get(shortIndex+direction);
  title.setText(item.getName());
  String url=thumb(item.getThumbnails());
  if(url.isEmpty()){
   Uri link=Uri.parse(item.getUrl());String id=link.getQueryParameter("v");if(id==null)id=link.getLastPathSegment();
   if(id!=null&&id.matches("[A-Za-z0-9_-]{11}"))url="https://i.ytimg.com/vi/"+id+"/hqdefault.jpg";
  }
  if(!url.isEmpty())loadThumbnail(picture,url);
  return true;
 }
 private void advanceEndedShort(){
  var player=PlaybackService.player;
  if(!shortEndPending||shortRepeat||!watching||!shortPlayback||!changedPlayback||
      settingsPage!=null||drawer!=null||commentSheet!=null||shortGesture||shortProgress.isHeld()||shortPan.isSettling()||
      isInPictureInPictureMode()||!hasWindowFocus()||player==null||
      player.getPlaybackState()!=androidx.media3.common.Player.STATE_ENDED||!player.getPlayWhenReady())return;
  if(shortQueue==null||shortIndex<0||shortIndex+1>=shortQueue.size())return;
  shortEndPending=false;
  android.util.Log.d("TubeShorts","advance at end "+shortIndex+" -> "+(shortIndex+1));
  shortPan.begin(1);shortPan.finish(true);
 }
 private void jumpShort(int delta){
  if(shortQueue==null||shortIndex+delta<0||shortIndex+delta>=shortQueue.size())return;
  int next=shortIndex+delta;open(shortQueue.get(next).getUrl(),false,shortQueue,next);
 }
 private boolean maybeDoubleTap(MotionEvent e){
  if(!watching||shortPlayback||playingMusic||commentSheet!=null||isInPictureInPictureMode()||!changedPlayback||PlaybackService.player==null)return false;
  if(watchControls.hitsPlaybackButton(e.getRawX(),e.getRawY())||watchControls.hitsSocial(e.getRawX(),e.getRawY())){lastSeekTap=0;seekDownAt=-1;return false;}
  if(e.getActionMasked()==MotionEvent.ACTION_DOWN){seekX=e.getRawX();seekY=e.getRawY();seekDownAt=e.getEventTime();return false;}
  if(seekDownAt<0)return false;
  if(e.getActionMasked()!=MotionEvent.ACTION_UP)return false;
  if(Math.abs(e.getRawX()-seekX)>dp(22)||Math.abs(e.getRawY()-seekY)>dp(22)||e.getEventTime()-seekDownAt>260)return false;
  int[] at=new int[2];videoFrame.getLocationOnScreen(at);
  float x=e.getRawX()-at[0],y=e.getRawY()-at[1];
  if(x<0||x>videoFrame.getWidth()||y<0||y>videoFrame.getHeight()-dp(40))return false;
  int zone=x<videoFrame.getWidth()*.38f?-1:x>videoFrame.getWidth()*.62f?1:0;
  if(zone==0){lastSeekTap=0;return false;}
  long now=e.getEventTime();
  boolean twice=zone==lastSeekZone&&now-lastSeekTap<=340&&Math.abs(lastSeekX-x)<dp(65)&&Math.abs(lastSeekY-y)<dp(65);
  lastSeekTap=now;lastSeekZone=zone;lastSeekX=x;lastSeekY=y;
  var player=PlaybackService.player;
  if(!twice||!player.isCurrentMediaItemSeekable())return false;
  lastSeekTap=0;
  long pos=Math.max(0,player.getCurrentPosition()+zone*10000L);
  long duration=player.getDuration();
  if(duration>0)pos=Math.min(pos,Math.max(0,duration-150));
  player.seekTo(pos);
  seekHint.animate().cancel();seekHint.setText(zone>0?UiText.t(R.string.ui_10s):UiText.t(R.string.ui_10s_6d041));seekHint.setAlpha(1);
  seekHint.setVisibility(View.VISIBLE);
  seekHint.setTranslationX(zone*videoFrame.getWidth()*.24f);
  seekHint.animate().alpha(0).setStartDelay(280).setDuration(190).withEndAction(()->seekHint.setVisibility(View.GONE)).start();
  android.util.Log.d("TubeTiming","double tap seek "+zone+" -> "+pos);
  return true;
 }
 private ScrollView pagingSwipe;
 private float pagingX,pagingY;
 private void markPagingSwipe(MotionEvent e){
  int action=e.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN){
   pagingSwipe=null;
   ScrollView candidate=watching?watchScroll:scroll;
   Rect bounds=new Rect();
   if(candidate.isShown()&&candidate.getGlobalVisibleRect(bounds)
       &&bounds.contains((int)e.getRawX(),(int)e.getRawY())){
    pagingSwipe=candidate;pagingX=e.getRawX();pagingY=e.getRawY();
   }
  }else if(action==MotionEvent.ACTION_UP){
   ScrollView source=pagingSwipe;pagingSwipe=null;
   float dy=pagingY-e.getRawY();
   if(source!=null&&dy>=dp(36)&&dy>Math.abs(e.getRawX()-pagingX)){
    considerTail(source==watchScroll?related:results,true);
    if(source==scroll&&tab==SHORTS&&!channelOpen&&tailAt(results)==null&&nearEnd(scroll))extendShortsGrid();
   }
  }else if(action==MotionEvent.ACTION_CANCEL){pagingSwipe=null;}
 }
 private boolean pullFeedReady(){
  return !watching&&!full&&!isInPictureInPictureMode()&&drawer==null&&settingsPage==null&&!albumsPage
      &&refreshAction!=null&&valid(refreshTicket)
      &&scroll.isShown()&&!scroll.canScrollVertically(-1);
 }
 private void resetFeedPull(){
  ++pullAnimationId;pullSettling=false;feedPull.reset();
  if(scroll!=null){scroll.animate().cancel();scroll.setTranslationY(0);}
  if(feedPullHint!=null)feedPullHint.setVisibility(View.GONE);
 }
 private void settleFeedPull(boolean refresh){
  long id=++pullAnimationId;long ticket=request;
  Runnable action=refresh?refreshAction:null;
  pullSettling=true;
  scroll.animate().cancel();
  scroll.animate().translationY(0).setDuration(260)
   .setInterpolator(new android.view.animation.OvershootInterpolator(.65f))
   .withEndAction(()->{
    if(id!=pullAnimationId)return;
    pullSettling=false;scroll.setTranslationY(0);feedPullHint.setVisibility(View.GONE);
    if(action!=null&&valid(ticket)&&pullFeedReady())action.run();
   }).start();
 }
 private boolean handleFeedPull(MotionEvent e){
  int action=e.getActionMasked();
  float x=e.getRawX(),y=e.getRawY();
  if(pullSettling)return true;
  if(action==MotionEvent.ACTION_DOWN){
   feedPullHint.setVisibility(View.GONE);
   Rect hit=new Rect();
   pullRequest=request;
   feedPull.begin(pullFeedReady()&&scroll.getGlobalVisibleRect(hit)&&hit.contains((int)x,(int)y),x,y);
   return false;
  }
  if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP){
   boolean owned=feedPull.ownsGesture();feedPull.reset();if(owned)settleFeedPull(false);else resetFeedPull();return owned;
  }
  boolean eligible=pullRequest==request&&pullFeedReady();
  if(action==MotionEvent.ACTION_MOVE){
   PullRefreshGesture.Move move=feedPull.move(x,y,dp(12),dp(24),eligible);
   if(move==PullRefreshGesture.Move.PASS)return false;
   if(move==PullRefreshGesture.Move.CAPTURE){
    MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
    super.dispatchTouchEvent(cancel);cancel.recycle();
   }
   if(eligible){
    feedPullHint.setText(feedPull.ready(x,y,dp(78))?UiText.t(R.string.ui_release_to_refresh):UiText.t(R.string.ui_pull_to_refresh));
    float offset=Math.min(dp(92),feedPull.distance(y)*.48f);
    scroll.setTranslationY(offset);
    feedPullHint.setTranslationY(scroll.getTop()+Math.max(0,(offset-feedPullHint.getHeight())/2));
    feedPullHint.setVisibility(View.VISIBLE);
   }else {scroll.setTranslationY(0);feedPullHint.setVisibility(View.GONE);}
   return true;
  }
  if(action==MotionEvent.ACTION_UP){
   boolean owned=feedPull.ownsGesture();
   boolean refresh=feedPull.end(x,y,dp(78),eligible);
   if(refresh){
    status.announceForAccessibility(UiText.t(R.string.ui_refresh_recommendations));
    android.util.Log.d("TubeRefresh","pull accepted");
   }
   if(owned)settleFeedPull(refresh);else resetFeedPull();
   return owned;
  }
  return feedPull.ownsGesture();
 }

 // Temporary hold speed belongs to the current touch, not the saved preference.
 private TextView speedHint;
 private FrameLayout relatedLayer;
 private View relatedScrim;
 private LinearLayout relatedSheet;
 private boolean holdOwned,relatedShown,relatedCandidate,relatedDragging,relatedWasOpen;
 private float holdX,holdY,relatedX,relatedY;
 private long holdSeries,relatedAnimation;
 private int relatedHeight;
 private MotionEvent holdDown;
 private Player heldPlayer;
 private final Runnable fireSpeedHold=()->{
  if(holdDown==null||series!=holdSeries||!speedHoldAllowed()||!PlaybackService.player.getPlayWhenReady()){
   clearHoldPending();return;
  }
  MotionEvent cancel=MotionEvent.obtain(holdDown);cancel.setAction(MotionEvent.ACTION_CANCEL);
  super.dispatchTouchEvent(cancel);cancel.recycle();clearHoldPending();
  shortGesture=false;longCandidate=false;longGesture=false;lastSeekTap=0;seekDownAt=-1;
  heldPlayer=PlaybackService.player;holdOwned=true;heldPlayer.setPlaybackSpeed(PlaybackSpeed.HOLD);
  speedHint.setText("»  "+PlaybackSpeed.label(PlaybackSpeed.HOLD));speedHint.setVisibility(View.VISIBLE);
  if(!shortPlayback)watchControls.hideForGesture();
  android.util.Log.d("TubeSpeed","hold start 3x");
 };
 private void initSpeedAndRelated(){
  speedHint=label("",15,Color.WHITE);speedHint.setGravity(Gravity.CENTER);
  speedHint.setPadding(dp(15),dp(8),dp(15),dp(8));speedHint.setBackground(shape(0xd9232323,20));
  speedHint.setElevation(dp(10));speedHint.setVisibility(View.GONE);
  FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);sp.topMargin=dp(58);
  videoFrame.addView(speedHint,sp);
  relatedLayer=new FrameLayout(this);relatedLayer.setElevation(dp(9));relatedLayer.setVisibility(View.GONE);
  videoFrame.addView(relatedLayer,new FrameLayout.LayoutParams(-1,-1));
  relatedScrim=new View(this);relatedScrim.setBackgroundColor(0xbb000000);relatedScrim.setOnClickListener(v->settleRelated(false));
  relatedLayer.addView(relatedScrim,new FrameLayout.LayoutParams(-1,-1));
  relatedSheet=column();relatedSheet.setBackgroundColor(0xf51b1b1b);relatedSheet.setClickable(true);
  relatedLayer.addView(relatedSheet,new FrameLayout.LayoutParams(-1,dp(200),Gravity.BOTTOM));
 }
 private void showSpeedMenu(){
  if(!watching||PlaybackService.player==null||PlaybackService.live)return;
  cancelSpeedHold();
  String[] labels=new String[PlaybackSpeed.COUNT];
  for(int i=0;i<labels.length;i++)labels[i]=PlaybackSpeed.label(PlaybackSpeed.at(i));
  long ticket=series;
  PanelUi.menu(this,UiText.t(R.string.playback_speed),labels,PlaybackSpeed.index(PlaybackService.chosenSpeed(this)),n->{
   if(series!=ticket||!watching||PlaybackService.live)return;
   PlaybackService.chooseSpeed(this,PlaybackSpeed.at(n));
   android.util.Log.d("TubeSpeed","chosen "+PlaybackSpeed.at(n));
  },this::restorePlaybackBars);
 }
 private boolean speedHoldAllowed(){
  return watching&&changedPlayback&&!playingMusic&&!PlaybackService.live&&PlaybackService.player!=null
    &&commentSheet==null&&searchOverlay==null&&settingsPage==null&&drawer==null&&!relatedShown
    &&!isInPictureInPictureMode()&&!longSettling&&!shortGesture&&!shortPan.isSettling();
 }
 private boolean inside(View v,float x,float y){
  if(v==null||!v.isShown())return false;
  Rect r=new Rect();return v.getGlobalVisibleRect(r)&&r.contains((int)x,(int)y);
 }
 private void clearHoldPending(){
  ui.removeCallbacks(fireSpeedHold);
  if(holdDown!=null){holdDown.recycle();holdDown=null;}
 }
 private void restoreHoldSpeed(){
  if(heldPlayer!=null&&heldPlayer==PlaybackService.player){
   heldPlayer.setPlaybackSpeed(PlaybackService.live?1f:PlaybackService.chosenSpeed(this));
   android.util.Log.d("TubeSpeed","hold restored "+heldPlayer.getPlaybackParameters().speed);
  }
  heldPlayer=null;if(speedHint!=null)speedHint.setVisibility(View.GONE);
 }
 private void cancelSpeedHold(){
  clearHoldPending();restoreHoldSpeed();holdOwned=false;
 }
 private boolean handleSpeedHold(MotionEvent e){
  int a=e.getActionMasked();float x=e.getRawX(),y=e.getRawY();
  if(a==MotionEvent.ACTION_DOWN){
   cancelSpeedHold();
   if(!speedHoldAllowed()||relatedCandidate||!inside(videoFrame,x,y)||!PlaybackService.player.getPlayWhenReady())return false;
   if(shortPlayback){
    Rect b=new Rect();videoFrame.getGlobalVisibleRect(b);
    if(y<b.top+dp(58)||y>b.bottom-dp(142)||x>b.right-dp(72))return false;
   }else if(watchControls.hitsControls(x,y))return false;
   holdX=x;holdY=y;holdSeries=series;holdDown=MotionEvent.obtain(e);
   ui.postDelayed(fireSpeedHold,400);return false;
  }
  if(holdOwned){
   if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){cancelSpeedHold();return true;}
   if(a==MotionEvent.ACTION_POINTER_DOWN||!speedHoldAllowed()||series!=holdSeries
       ||Math.abs(x-holdX)>dp(32)||Math.abs(y-holdY)>dp(32))restoreHoldSpeed();
   return true;
  }
  if(holdDown!=null&&(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_POINTER_DOWN
      ||Math.abs(x-holdX)>dp(12)||Math.abs(y-holdY)>dp(12)))clearHoldPending();
  return false;
 }
 private boolean relatedAllowed(){
  return watching&&full&&!shortPlayback&&!playingMusic&&current!=null&&commentSheet==null
    &&searchOverlay==null&&drawer==null&&settingsPage==null&&!isInPictureInPictureMode();
 }
 private void updateRelatedHandle(){
  if(relatedLayer==null)return;
  if(relatedShown&&!relatedAllowed())resetRelatedPanel();
  if(heldPlayer!=null&&(!speedHoldAllowed()||!heldPlayer.getPlayWhenReady()))restoreHoldSpeed();
 }
 private void resetRelatedPanel(){
  ++relatedAnimation;relatedShown=false;relatedCandidate=false;relatedDragging=false;
  if(relatedSheet!=null){relatedSheet.animate().cancel();relatedSheet.setTranslationY(0);}
  if(relatedScrim!=null)relatedScrim.animate().cancel();
  if(relatedLayer!=null)relatedLayer.setVisibility(View.GONE);
 }
 private void prepareRelated(){
  if(relatedShown||!relatedAllowed())return;
  cancelSpeedHold();watchControls.hideForGesture();
  relatedShown=true;
  relatedHeight=Math.min(dp(310),Math.max(dp(145),Math.round(videoFrame.getHeight()*.60f)));
  relatedSheet.getLayoutParams().height=relatedHeight;relatedSheet.requestLayout();
  relatedSheet.removeAllViews();
  LinearLayout top=row();top.setPadding(dp(16),0,dp(8),0);
  TextView heading=label(UiText.t(R.string.related_videos),17,Color.WHITE);heading.setTypeface(null,Typeface.BOLD);
  top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
  TextView close=label("×",24,Color.WHITE);close.setGravity(Gravity.CENTER);close.setContentDescription(UiText.t(R.string.ui_close));close.setOnClickListener(v->settleRelated(false));
  top.addView(close,new LinearLayout.LayoutParams(dp(44),dp(40)));relatedSheet.addView(top,new LinearLayout.LayoutParams(-1,dp(40)));
  HorizontalScrollView scroller=new HorizontalScrollView(this);scroller.setHorizontalScrollBarEnabled(false);scroller.setFillViewport(false);
  LinearLayout cards=row();cards.setGravity(Gravity.TOP);cards.setPadding(dp(16),0,dp(10),dp(8));scroller.addView(cards,new FrameLayout.LayoutParams(-2,-1));
  relatedSheet.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
  int cardHeight=Math.max(dp(55),Math.min(dp(140),relatedHeight-dp(98)));
  int cardWidth=Math.round(cardHeight*16f/9f);
  int added=0;
  for(InfoItem item:recommendRelated(current)){
   if(!longCandidate(item)||sameVideo(item.getUrl(),currentUrl))continue;
   StreamInfoItem s=(StreamInfoItem)item;
   LinearLayout card=column();card.setPadding(0,0,0,0);
   LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(cardWidth,-2);cp.rightMargin=dp(12);cards.addView(card,cp);
   FrameLayout art=new FrameLayout(this);art.setBackground(shape(0xff333333,5));art.setClipToOutline(true);
   ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
   art.addView(image,new FrameLayout.LayoutParams(-1,-1));loadThumbnail(image,thumb(s.getThumbnails()));
   if(s.getDuration()>0){
    TextView len=label(formatDuration(s.getDuration()),11,Color.WHITE);len.setPadding(dp(4),dp(2),dp(4),dp(2));len.setBackground(shape(0xd9000000,4));
    FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);lp.setMargins(0,0,dp(4),dp(4));art.addView(len,lp);
   }
   card.addView(art,new LinearLayout.LayoutParams(-1,cardHeight));
   TextView name=label(s.getName(),13,Color.WHITE);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);name.setPadding(0,dp(4),0,0);card.addView(name);
   TextView channel=label(s.getUploaderName()==null?"":s.getUploaderName(),11,muted);channel.setSingleLine();channel.setEllipsize(TextUtils.TruncateAt.END);card.addView(channel);
   card.setFocusable(true);card.setOnClickListener(v->{resetRelatedPanel();openFromLongList(related,item.getUrl(),musicContext);});
   if(++added>=30)break;
  }
  if(added==0){TextView empty=label(UiText.t(R.string.ui_no_videos_to_display),14,muted);cards.addView(empty);}
  relatedLayer.setVisibility(View.VISIBLE);drawRelated(relatedHeight);
  android.util.Log.d("TubeRelated","prepared "+added+" cards");
 }
 private void drawRelated(float translation){
  float y=Math.max(0,Math.min(relatedHeight,translation));relatedSheet.setTranslationY(y);
  relatedScrim.setAlpha(relatedHeight>0?1f-y/relatedHeight:0f);
 }
 private void settleRelated(boolean show){
  if(!relatedShown)return;
  long ticket=++relatedAnimation;relatedDragging=false;relatedCandidate=false;
  relatedSheet.animate().cancel();relatedScrim.animate().cancel();
  relatedScrim.animate().alpha(show?1:0).setDuration(180).start();
  relatedSheet.animate().translationY(show?0:relatedHeight).setDuration(210)
    .setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(()->{
      if(ticket!=relatedAnimation)return;
      if(!show)resetRelatedPanel();else drawRelated(0);
      updateRelatedHandle();
    }).start();
  android.util.Log.d("TubeRelated",show?"opened":"closed");
 }
 private boolean handleRelatedTouch(MotionEvent e){
  int a=e.getActionMasked();float x=e.getRawX(),y=e.getRawY();
  if(a==MotionEvent.ACTION_DOWN){
   relatedCandidate=false;relatedDragging=false;
   if(!relatedAllowed())return false;
   relatedWasOpen=relatedShown;
   if(relatedShown)relatedCandidate=inside(relatedSheet,x,y);
   else {
    Rect b=new Rect();
    // Keep the swipe area above the seek bar when playback controls are visible.
    int bottomInset=watchControls.visible()?dp(46):0;
    relatedCandidate=videoFrame.getGlobalVisibleRect(b)&&b.contains((int)x,(int)y)
      &&y>=b.bottom-bottomInset-dp(84)&&y<b.bottom-bottomInset;
   }
   relatedX=x;relatedY=y;return false;
  }
  if(!relatedCandidate&&!relatedDragging)return false;
  if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_POINTER_DOWN){
   boolean owned=relatedDragging;relatedCandidate=false;relatedDragging=false;
   if(owned)settleRelated(relatedWasOpen);return owned;
  }
  if(a!=MotionEvent.ACTION_MOVE&&a!=MotionEvent.ACTION_UP)return relatedDragging;
  float dx=x-relatedX,dy=y-relatedY;
  if(!relatedDragging){
   if(Math.abs(dx)>dp(14)&&Math.abs(dx)>=Math.abs(dy)){relatedCandidate=false;return false;}
   if((relatedWasOpen?dy:-dy)>=dp(14)&&Math.abs(dy)>Math.abs(dx)*1.3f){
    MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
    longCandidate=false;longGesture=false;lastSeekTap=0;seekDownAt=-1;
    if(!relatedWasOpen)prepareRelated();
    if(!relatedShown){relatedCandidate=false;return false;}
    ++relatedAnimation;relatedSheet.animate().cancel();relatedScrim.animate().cancel();
    relatedDragging=true;relatedCandidate=true;
   }
  }
  if(relatedDragging){
   drawRelated(relatedWasOpen?dy:relatedHeight+dy);
   if(a==MotionEvent.ACTION_UP){
    boolean show=relatedWasOpen?dy<dp(42):-dy>=dp(42);
    settleRelated(show);
   }
   return true;
  }
  if(a==MotionEvent.ACTION_UP)relatedCandidate=false;
  return false;
 }

 private boolean socialGesture;
 @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){
  if(e.getActionMasked()==MotionEvent.ACTION_DOWN)socialGesture=watchControls!=null&&watchControls.hitsSocial(e.getRawX(),e.getRawY());
  if(socialGesture){boolean handled=super.dispatchTouchEvent(e);if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)socialGesture=false;return handled;}
  if(albumPlayerMode()&&commentSheet==null){if(musicPanelDrag(e))return true;return super.dispatchTouchEvent(e);}
  if(handleRelatedTouch(e))return true;
  if(relatedShown)return super.dispatchTouchEvent(e);
  if(handleSpeedHold(e))return true;
  if(commentSheet!=null){if(handleDetailsDrag(e))return true;if(channelDetailsSheet&&!detailsTouch&&e.getActionMasked()==MotionEvent.ACTION_DOWN){closeComments(true);return true;}return super.dispatchTouchEvent(e);}
  if(searchOverlay!=null)return super.dispatchTouchEvent(e);
  markPagingSwipe(e);
  if(handleFeedPull(e))return true;
  if(settingsPage!=null)return super.dispatchTouchEvent(e);
  if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
   Rect hit=new Rect();
   shortNavGesture=watching&&shortPlayback&&nav.getVisibility()==View.VISIBLE
       &&nav.getGlobalVisibleRect(hit)&&hit.contains((int)e.getRawX(),(int)e.getRawY());
  }
  if(shortNavGesture)return super.dispatchTouchEvent(e);
  if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
   shortScrubGesture=watching&&full&&shortPlayback&&changedPlayback&&commentSheet==null&&!isInPictureInPictureMode()
       &&!shortPan.isSettling()&&shortProgress.begin(e);
   if(shortScrubGesture){hideShortSignal();shortGesture=false;return true;}
  }
  if(shortScrubGesture){
   shortProgress.handle(e);
   int action=e.getActionMasked();
   if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)shortScrubGesture=false;
   return true;
  }
  if(watching&&commentSheet==null&&shortPlayback&&!isInPictureInPictureMode()){
   if(shortPan.isSettling())return true;
   int action=e.getActionMasked();
   if(action==MotionEvent.ACTION_DOWN){touchX=e.getRawX();touchY=e.getRawY();shortGesture=false;shortDirection=0;}
   if(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP){
    float dy=e.getRawY()-touchY,dx=e.getRawX()-touchX;
    if(!shortGesture&&Math.abs(dy)>=dp(15)&&Math.abs(dy)>Math.abs(dx)*1.13f){
     shortGesture=true;shortDirection=dy<0?1:-1;hideShortSignal();
     MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
     shortPan.begin(shortDirection);
    }
    if(shortGesture){
     shortPan.drag(dy);
     if(action==MotionEvent.ACTION_UP){
      shortGesture=false;boolean commit=-dy*shortDirection>=dp(15);
      shortPan.finish(commit);
      if(commit&&shortDirection==1&&shortQueue!=null&&shortIndex+1>=shortQueue.size())trySwipeBeyondShorts();
     }
     return true;
    }
   }
   if(action==MotionEvent.ACTION_CANCEL){if(shortGesture)shortPan.finish(false);shortGesture=false;}
  }
  if(handleLongSwipe(e))return true;
  if(maybeDoubleTap(e)){
   MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();return true;
  }
  return super.dispatchTouchEvent(e);
 }
 private void resetLongMotion(){
  longSettling=false;
  watch.animate().cancel();watch.setTranslationY(0);watch.setScaleX(1);watch.setScaleY(1);
  if(watching)feed.setVisibility(View.GONE);
 }
 private boolean reachedDismissDistance(float y){
  int[] origin=new int[2];root.getLocationOnScreen(origin);
  float bottom=origin[1]+root.getHeight()-root.getPaddingBottom();
  float remaining=Math.max(dp(42),bottom-touchY);
  return y-touchY>=remaining*.5f;
 }
 private void drawLongPull(float dy){
  float pull=Math.max(0,dy);
  watch.setPivotX(watch.getWidth()/2f);watch.setPivotY(0);
  if(!full){
   if(pull>0&&feed.getVisibility()!=View.VISIBLE){
    feed.setVisibility(View.VISIBLE);
    scroll.post(()->{if(watching&&watch.getTranslationY()>0)scroll.scrollTo(0,feedY);});
   }
   watch.setTranslationY(Math.min(mainContent.getHeight(),pull));
   return;
  }
  float cap=dp(156),shift=cap*pull/(cap+pull),scale=1f-.115f*(shift/cap);
  watch.setTranslationY(shift);watch.setScaleX(scale);watch.setScaleY(scale);
 }
 private void settleLongPull(boolean commit){
  boolean wasFull=full;
  float translate=watch.getTranslationY();
  if(!commit&&translate<=0){resetLongMotion();return;}
  longSettling=true;
  float to=commit?(wasFull?Math.max(dp(96),translate+dp(24)):mainContent.getHeight()+dp(3)):0;
  float scale=commit&&wasFull?.9f:1f;
  watch.animate().translationY(to).scaleX(scale).scaleY(scale)
      .setInterpolator(new android.view.animation.DecelerateInterpolator(1.35f))
      .setStartDelay(0).setDuration(commit?165:205).withEndAction(()->{
       if(!longSettling)return;
       resetLongMotion();
       if(!commit||!watching||shortPlayback||full!=wasFull)return;
       if(wasFull)setFull(false);else stopPlaybackAndReturn();
      }).start();
 }
 private boolean handleLongSwipe(MotionEvent e){
  int action=e.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN){longCandidate=false;longGesture=false;}
  if(!watching||shortPlayback||commentSheet!=null||drawer!=null||isInPictureInPictureMode())return false;
  if(longSettling)return true;
  if(action==MotionEvent.ACTION_DOWN){
   int[] at=new int[2];videoFrame.getLocationOnScreen(at);
   Rect bounds=new Rect(at[0],at[1],at[0]+videoFrame.getWidth(),at[1]+videoFrame.getHeight());
   if(!bounds.contains((int)e.getRawX(),(int)e.getRawY()))return false;
   if(watchControls.hitsControls(e.getRawX(),e.getRawY())||watchControls.visible()&&e.getRawY()>=bounds.bottom-dp(42))return false;
   touchX=e.getRawX();touchY=e.getRawY();longCandidate=true;
   return false;
  }
  if(!longCandidate)return false;
  if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
   boolean wasDragging=longGesture;longCandidate=false;longGesture=false;
   if(wasDragging)settleLongPull(false);
   return wasDragging;
  }
  if(action!=MotionEvent.ACTION_MOVE&&action!=MotionEvent.ACTION_UP)return false;
  float dx=e.getRawX()-touchX,dy=e.getRawY()-touchY;
  if(!longGesture&&Math.abs(dx)>dp(14)&&Math.abs(dx)>=Math.abs(dy)){longCandidate=false;return false;}
  if(!longGesture&&Math.abs(dy)>=dp(18)&&Math.abs(dy)>Math.abs(dx)*1.3f){
   longGesture=true;lastSeekTap=0;
   MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
  }
  if(longGesture)drawLongPull(dy);
  if(action==MotionEvent.ACTION_UP){
   boolean wasDragging=longGesture;longCandidate=false;longGesture=false;
   if(wasDragging){
    boolean commit=Math.abs(dy)>=dp(42)&&Math.abs(dy)>Math.abs(dx)*1.25f;
    if(commit&&dy<0&&!full)setFull(true);
    else settleLongPull(commit&&dy>0&&(full||reachedDismissDistance(e.getRawY())));
   }
   return wasDragging;
  }
  return longGesture;
 }
 private static boolean isLive(StreamInfo i){
  return i.getStreamType()==StreamType.LIVE_STREAM||i.getStreamType()==StreamType.AUDIO_LIVE_STREAM;
 }
 private void toggleMusicPlayback(){
  if(!musicContext||current==null||isLive(current)||PlaybackService.accessDenied())return;
  playingMusic=!playingMusic;
  if(musicContext)albumAudioPreferred=playingMusic;
  if(musicContext)displayWatch(true);
  startCurrent(true);
 }
 private void startCurrent(boolean preserve){
  var p=PlaybackService.player;boolean existing=preserve&&changedPlayback&&p!=null;
  startAt(existing?p.getCurrentPosition():0,!existing||p.getPlayWhenReady());
 }
 private void syncAudioOptions(){
  AudioStream a=AudioTracks.pick(current,audioTrackKey);
  SortedSet<Integer> available=Extractor.qualities(current);
  watchControls.setAudioOptions(a!=null&&AudioTracks.choices(current).size()>1,a==null?null:AudioTracks.label(a));
  audioSwitch.setVisibility(musicContext&&a!=null&&!available.isEmpty()?View.VISIBLE:View.GONE);
  audioSwitch.setText(playingMusic?UiText.t(R.string.ui_video):UiText.t(R.string.ui_audio_only));
  watchDownload.setEnabled(!isLive(current));
 }
 private void startAt(long pos,boolean playWhenReady){
   if(current==null)return;
   boolean allowed=playWhenReady&&(!shortPlayback||resumed);
   if(!resumed&&!PlaybackService.available()){
    long ticket=series;pendingPlayback=()->{if(validPlayback(ticket))startAt(pos,allowed);};return;
   }
   recoveryNotice=false;
   String publicUrl=PlaybackBookmark.publicUrl(currentUrl,shortPlayback,musicContext);
   String owner=localizedCreator!=null?localizedCreator:current.getUploaderName();
   var source=PlaybackSelection.choose(current,musicContext,playingMusic,audioTrackKey,playbackQuality(),shortPlayback);
   if(shortPlayback&&source!=null&&source.liveUrl()==null)
    android.util.Log.d("TubeQuality","short selected "+source.height()+"p adaptive="+source.adaptive()+" preference="+playbackQuality());
  PlaybackService.artist=owner==null?"":owner;
  PlaybackService.artwork=thumb(current.getThumbnails());
  if(isLive(current)){
   watchDownload.setEnabled(false);audioSwitch.setVisibility(View.GONE);
   String url=current.getHlsUrl();
   if(url==null||!url.startsWith("https://")){
    watchStatus.setText(UiText.t(R.string.ui_the_stream_hasn_t_started_or_its_playback_url_is_unavailable));return;
   }
   PlaybackService.playLive(this,bookmark(publicUrl,0),current,displayTitle(current),url,allowed);
   changedPlayback=true;offerMediaNavigation();updateAlbumArtwork();watchStatus.setText(UiText.t(R.string.ui_live_automatic_quality));return;
  }
  AudioStream a=AudioTracks.pick(current,audioTrackKey);
  watchControls.setAudioOptions(a!=null&&AudioTracks.choices(current).size()>1,a==null?null:AudioTracks.label(a));
  SortedSet<Integer> available=Extractor.qualities(current);
  if(musicContext&&source!=null&&playingMusic!=source.audioOnly()&&!isLive(current)){playingMusic=source.audioOnly();displayWatch(true);}
  audioSwitch.setVisibility(musicContext&&a!=null&&!available.isEmpty()?View.VISIBLE:View.GONE);
  audioSwitch.setText(playingMusic?UiText.t(R.string.ui_video):UiText.t(R.string.ui_audio_only));
  if(source==null&&playingMusic){watchStatus.setText(UiText.t(R.string.ui_couldn_t_find_an_audio_stream_for_this_video));return;}
  if(source==null){watchStatus.setText(UiText.t(R.string.ui_no_playable_video_found));return;}
  PlaybackService.play(this,bookmark(publicUrl,pos),current,displayTitle(current),source.video(),source.audio(),
      source.height(),pos,musicContext,source.kbps(),source.dash(),source.audioDash(),source.adaptive(),source.ladder(),allowed,shortPlayback&&shortRepeat,playbackQuality());
  changedPlayback=true;offerMediaNavigation();updateAlbumArtwork();
  watchStatus.setText(playingMusic?(available.isEmpty()?UiText.t(R.string.ui_this_track_plays_as_audio_only):UiText.t(R.string.ui_audio_only_playback)):
      (source.adaptive()&&!source.ladder()?UiText.t(R.string.ui_adaptive_switching_is_unavailable_playing_at_a_stable_quality):""));
 }
 private PlaybackBookmark bookmark(String url,long pos){
  return url==null?null:new PlaybackBookmark(url,displayTitle(current),Math.max(0,pos),shortPlayback,musicContext,playingMusic,full,audioTrackKey);
 }
 private void remember(StreamInfo i,boolean audio){
  if(!audio)rememberRecommendedId(currentUrl);
  try{
   JSONArray old=history(),fresh=new JSONArray();
   JSONObject entry=new JSONObject().put("name",displayTitle(i)).put("url",currentUrl).put("by",i.getUploaderName()).put("thumb",thumb(i.getThumbnails())).put("audio",audio);
   Boolean kind=currentHistoryKind;
   if(kind==null&&!audio){
    for(int j=0;j<old.length();j++){
     JSONObject previous=old.optJSONObject(j);
     if(previous!=null&&sameVideo(currentUrl,previous.optString("url"))&&previous.opt("short") instanceof Boolean){
      kind=(Boolean)previous.opt("short");break;
     }
    }
   }
   if(kind!=null)entry.put("short",kind);
   fresh.put(entry);
   for(int j=0;j<old.length()&&fresh.length()<40;j++){
    JSONObject it=old.optJSONObject(j);if(it!=null&&!currentUrl.equals(it.optString("url"))&&!sameVideo(currentUrl,it.optString("url")))fresh.put(it);
   }
   getPreferences(0).edit().putString("history",fresh.toString()).apply();
  }catch(JSONException ignored){}
 }
 private JSONArray history(){try{return new JSONArray(getPreferences(0).getString("history","[]"));}catch(JSONException e){return new JSONArray();}}
 private void library(boolean downloads){libraryPage(downloads?1:0);}
 private void libraryPage(int page){
  boolean downloads=page==1,likes=page==2;
  ++request;
  startFeed(likes?UiText.t(R.string.local_likes_title):downloads?UiText.t(R.string.ui_download):UiText.t(R.string.ui_watch_history));
  bindRefresh(()->{if(downloads)refreshDownloads();else libraryPage(page);});
  likedLibrary=likes;
  topics.removeAllViews();Button historyTab=button(topics,UiText.t(R.string.ui_watch_history),()->library(false),false);
  Button downloadTab=button(topics,UiText.t(R.string.ui_download),()->library(true),false);
  Button likedTab=button(topics,UiText.t(R.string.local_likes_title),()->libraryPage(2),false);
  (likes?likedTab:downloads?downloadTab:historyTab).setTextColor(accent);
  if(downloads){
   downloadsPage=true;lastDownloadRefresh=0;
   refreshDownloads();return;
  }else{
   JSONArray a=likes?LocalLikes.read(this):history();
   for(int j=0;j<a.length();j++){
    JSONObject it=a.optJSONObject(j);if(it==null)continue;
    View card=addCard(results,it.optString("name"),it.optString("by"),it.optString("thumb"),"",false,false,()->openHistory(it));
    if(likes)card.setOnLongClickListener(v->{
     PanelUi.show(this,new AlertDialog.Builder(this).setTitle(UiText.t(R.string.local_unlike)).setMessage(it.optString("name"))
      .setNegativeButton(UiText.t(R.string.ui_cancel),null).setPositiveButton(UiText.t(R.string.local_unlike),(d,w)->{
       if(LocalLikes.contains(this,it.optString("id")))LocalLikes.toggle(this,it.optString("id"),null);
       libraryPage(2);
      }));return true;
    });
   }
  }
  if(results.getChildCount()==0)status.setText(likes?UiText.t(R.string.local_likes_empty):downloads?UiText.t(R.string.ui_no_saved_video_or_audio):UiText.t(R.string.ui_no_watch_history_yet));
 }
 private void refreshDownloads(){
  if(!downloadsPage||watching||tab!=LIBRARY||downloadQueryPending||isDestroyed())return;
  long ticket=request;downloadQueryPending=true;lastDownloadRefresh=SystemClock.elapsedRealtime();
  Context app=getApplicationContext();
  downloadIO.execute(()->{
   List<DownloadList.Item> items=DownloadList.read(app);
   ui.post(()->{
    downloadQueryPending=false;
    if(!valid(ticket)||!downloadsPage||watching||tab!=LIBRARY)return;
    Set<String> seen=new HashSet<>();
    int at=0;
    for(DownloadList.Item item:items){
     seen.add(item.key());
     DownloadRow r=downloadRows.get(item.key());
     if(r==null){r=new DownloadRow();downloadRows.put(item.key(),r);}
     r.bind(item);
     int old=results.indexOfChild(r.root);
     if(old!=at){if(old>=0)results.removeView(r.root);results.addView(r.root,Math.min(at,results.getChildCount()),new LinearLayout.LayoutParams(-1,-2));}
     at++;
    }
    for(Iterator<Map.Entry<String,DownloadRow>> i=downloadRows.entrySet().iterator();i.hasNext();){
     var row=i.next();if(!seen.contains(row.getKey())){results.removeView(row.getValue().root);i.remove();}
    }
    setIfChanged(status,items.isEmpty()?UiText.t(R.string.ui_no_saved_video_or_audio):UiText.t(R.string.dl_title));
   });
  });
 }
 private final class DownloadRow {
  final LinearLayout root,words;
  final TextView title,detail,check;
  final ProgressBar progress;
  final ImageButton remove;
  DownloadList.Item item;
  DownloadRow(){
   root=row();root.setPadding(dp(14),dp(8),dp(10),dp(8));root.setMinimumHeight(dp(70));
   words=column();words.setPadding(dp(8),dp(6),dp(8),dp(6));root.addView(words,new LinearLayout.LayoutParams(0,-2,1));
   title=label("",15,ink);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);words.addView(title);
   detail=label("",12,muted);detail.setPadding(0,dp(4),0,0);words.addView(detail);
   progress=new ProgressBar(MainActivity.this,null,android.R.attr.progressBarStyleHorizontal);
   progress.setMax(100);
   progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffdedede));
   progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xffdedede));
   LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,dp(5));bar.topMargin=dp(8);words.addView(progress,bar);
   check=label("✓",25,0xff8fc99c);check.setGravity(Gravity.CENTER);
   root.addView(check,new LinearLayout.LayoutParams(dp(32),dp(44)));
   remove=topIcon(NavIcon.TRASH,UiText.t(R.string.ui_delete_download),()->{
    DownloadList.Item selected=item;
    if(selected!=null&&!selected.busy())confirmDownloadDelete(root,selected.title(),()->deleteDownload(selected));
   });
   root.addView(remove,new LinearLayout.LayoutParams(dp(44),dp(44)));
   words.setOnClickListener(v->{
    DownloadList.Item selected=item;
    if(selected==null||!selected.done())return;
    if(selected.downloadId()>=0){
     DownloadManager dm=getSystemService(DownloadManager.class);
     openDownloaded(dm.getUriForDownloadedFile(selected.downloadId()),dm.getMimeTypeForDownloadedFile(selected.downloadId()));
    }else openDownloaded(selected.uri(),selected.mime());
   });
   setIconRipple(words,Color.TRANSPARENT,10);
  }
  void bind(DownloadList.Item next){
   item=next;setIfChanged(title,next.title()==null?"":next.title());
   int percent=DownloadJobs.percent(next.bytes(),next.total());
   String text=next.detail();
   if(next.busy()){
    if(percent>=0)text+=" · "+percent+"%";
    if(next.bytes()>0||next.total()>0){
     text+=" · "+android.text.format.Formatter.formatShortFileSize(MainActivity.this,Math.max(0,next.bytes()));
     if(next.total()>0)text+=" / "+android.text.format.Formatter.formatShortFileSize(MainActivity.this,next.total());
    }
   }
   setIfChanged(detail,text);detail.setTextColor(next.done()?0xff8fc99c:muted);
   progress.setVisibility(next.busy()?View.VISIBLE:View.GONE);
   if(next.busy()){
    progress.setIndeterminate(percent<0);
    if(percent>=0)progress.setProgress(percent);
    progress.setContentDescription(text);
   }
   check.setVisibility(next.done()?View.VISIBLE:View.GONE);
   check.setContentDescription(UiText.t(R.string.ui_download_complete));
   remove.setVisibility(next.busy()?View.GONE:View.VISIBLE);
   words.setClickable(next.done());words.setFocusable(next.done());
  }
 }
 private boolean deleteDownload(DownloadList.Item item){
  if(item.downloadId()>=0)return getSystemService(DownloadManager.class).remove(item.downloadId())>0;
  if(item.uri()!=null)return getContentResolver().delete(item.uri(),null,null)>0;
  return item.jobId()!=null&&DownloadJobs.remove(getApplicationContext(),item.jobId());
 }
 private void openDownloaded(Uri file,String mime){
  try{
   if(file==null)throw new FileNotFoundException();
   startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(file,mime==null?"*/*":mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
  }catch(Exception e){status.setText(UiText.t(R.string.ui_couldn_t_open_this_file));}
 }
 private void confirmDownloadDelete(View r,String title,java.util.function.BooleanSupplier delete){
  PanelUi.show(this,new AlertDialog.Builder(this).setTitle(UiText.t(R.string.ui_delete_download))
      .setMessage(UiText.t(R.string.ui_delete_this_file_from_your_device_n_n)+title)
      .setNegativeButton(UiText.t(R.string.ui_cancel),null)
      .setPositiveButton(UiText.t(R.string.ui_delete),(dialog,which)->{
       long ticket=request;
       downloadIO.execute(()->{
        boolean removed;
        try{removed=delete.getAsBoolean();}catch(RuntimeException e){removed=false;}
        final boolean done=removed;
        ui.post(()->{
         if(isDestroyed())return;
         Toast.makeText(this,done?UiText.t(R.string.ui_download_deleted):UiText.t(R.string.ui_couldn_t_delete_the_file_refresh_the_list),Toast.LENGTH_SHORT).show();
         if(done&&valid(ticket)&&!watching&&r.getParent()==results){
          results.removeView(r);
          if(results.getChildCount()==0)status.setText(UiText.t(R.string.ui_no_downloaded_files));
          refreshDownloads();
         }
        });
       });
      }));
 }
 private void download(){
  if(current==null){watchStatus.setText(UiText.t(R.string.ui_you_can_save_once_the_video_is_ready));return;}
  if(isLive(current)){watchStatus.setText(UiText.t(R.string.ui_live_streams_cannot_be_downloaded_while_broadcasting));return;}
  final StreamInfo info=current;final boolean music=playingMusic;final String title=displayTitle(info);
  DownloadChoices.Choice audio=music?DownloadChoices.forAudio(info,audioTrackKey):null;
  List<DownloadChoices.Choice> choices=music?(audio==null?List.of():List.of(audio)):DownloadChoices.forVideo(info,audioTrackKey);
  if(choices.isEmpty()){
   watchStatus.setText(UiText.t(R.string.ui_no_format_found_that_can_be_saved_with_audio));return;
  }
  DownloadSheet.show(this,title,choices,DownloadChoices.recommended(choices),choice->{
    try{
     if(choice.joined()){
      DownloadService.enqueue(this,title,choice.video().getContent(),choice.audio().getContent(),null,downloadName(title,"-"+choice.height()+"p-with-audio","mp4"));
     }else enqueue(choice.direct(),title,music?"-audio":"-"+choice.height()+"p");
     watchStatus.setText(UiText.t(R.string.dl_started_background));
     Toast.makeText(this,UiText.t(R.string.dl_started_background),Toast.LENGTH_SHORT).show();
    }catch(Exception e){watchStatus.setText(UiText.t(R.string.ui_couldn_t_start_download));}
   },this::restorePlaybackBars);
 }
 private String downloadName(String title,String suffix,String ext){
  String safe=title.replaceAll("[^\\p{L}\\p{N} ._-]","_");if(safe.length()>80)safe=safe.substring(0,80);
  return safe+"-"+System.currentTimeMillis()+suffix+"."+ext;
 }
 private void enqueue(Stream s,String title,String suffix){
  String ext=s.getFormat()==null?"bin":s.getFormat().getSuffix();
  String name=downloadName(title,suffix,ext);
  DownloadManager.Request r=new DownloadManager.Request(Uri.parse(s.getContent())).setTitle(title+suffix).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).addRequestHeader("User-Agent","Mozilla/5.0");
  if(Build.VERSION.SDK_INT>=29)r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"TubeAIO/"+name);
  else r.setDestinationInExternalFilesDir(this,Environment.DIRECTORY_DOWNLOADS,name);
  getSystemService(DownloadManager.class).enqueue(r);
 }
 private void pip(){
  if(shortPlayback||PlaybackService.player==null||(PlaybackService.height==0&&!PlaybackService.live)||!getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))return;
  Rect bounds=new Rect();view.getGlobalVisibleRect(bounds);
  enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16,9)).setSourceRectHint(bounds).build());
 }
 @Override public void onPictureInPictureModeChanged(boolean in,Configuration c){super.onPictureInPictureModeChanged(in,c);displayWatch(true);}
 @Override public void onBackPressed(){
  if(closeAlbumSheet(true))return;
  if(relatedShown){settleRelated(false);return;}
  if(searchOverlay!=null){closeSearch();return;}
  if(settingsPage!=null){closeSettings();return;}
  if(closeComments(true))return;
  if(watching&&!shortPlayback&&inlineExpanded){resetInlineDetails();return;}
  if(drawer!=null){closeDrawer();return;}
  if(albumPlayerMode()){if(full)setMusicFullscreen(false);else minimizeMusicPlayer();return;}
  if(full&&shortPlayback){pauseAndShowList();return;}
  if(full){setFull(false);return;}
  if(watching){if(results.getChildCount()==0)selectTab(HOME);else displayWatch(false);return;}
  if(tab==MUSIC&&albumsPage){if(inlineLibrary!=null&&inlineLibrary.back())return;if(albumShownId!=null)showAlbums(null);else selectTab(MUSIC);return;}
  if(channelOpen||browsingLive||browsingHype||browsingFollows){channelOpen=false;browsingLive=false;selectTab(HOME);return;}
  if(tab!=HOME||!query.getText().toString().isEmpty()){selectTab(HOME);return;}
  super.onBackPressed();
 }
 @Override protected void onNewIntent(Intent i){
  super.onNewIntent(i);setIntent(i);
  if(PlaybackService.RETURN_TO_PLAYER.equals(i.getAction())){
   if(current!=null&&PlaybackService.active()!=null)openMini();else restoreFromCheckpoint();
  }else handleIntent(i);
 }
 private boolean handleIntent(Intent i){
  if("com.tubeaio.personal.SHOW_DOWNLOADS".equals(i.getAction())){
   closeSearch();closeSettings();closeDrawer();selectTab(LIBRARY);library(true);return true;
  }
  if(!Intent.ACTION_SEND.equals(i.getAction()))return false;
  String s=i.getStringExtra(Intent.EXTRA_TEXT);
  if(s==null)return false;
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("https://[^\\s]+").matcher(s);
  if(!m.find())return false;
  VideoLink link=VideoLink.parse(m.group());
  if(link!=null)openVideoLink(link);else open(m.group(),false,null,-1);return true;
 }
 @Override protected void onDestroy(){if(backupPanel!=null)backupPanel.destroy();cancelMusicLyrics();closeAlbumSheet(false);cancelSpeedHold();resetRelatedPanel();if(captions!=null)captions.close();closeSearch();PlaybackService.unregisterControls(this);ui.removeCallbacksAndMessages(null);PlayerBytes.cancel();setObservedPlayer(null);if(explore!=null)explore.close();io.shutdownNow();downloadIO.shutdownNow();avatarIO.shutdownNow();playbackIO.shutdownNow();preloadIO.shutdownNow();mediaWarmIO.shutdownNow();firstShortIO.shutdownNow();social.shutdownNow();counts.shutdownNow();images.shutdownNow();discoveryIO.shutdownNow();searchIO.shutdownNow();super.onDestroy();}
}
