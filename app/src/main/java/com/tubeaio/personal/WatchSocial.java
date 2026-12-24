package com.tubeaio.personal;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.Build;
import android.text.Html;
import android.view.*;
import android.widget.*;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.comments.*;
import org.schabi.newpipe.extractor.stream.Description;
import java.text.NumberFormat;
import java.util.*;
import java.util.concurrent.Executor;

final class WatchSocial {
 private WatchSocial(){}
 static String count(long value){return NumberFormat.getIntegerInstance(Locale.KOREA).format(value);}
 static String plain(Description d){
  if(d==null||d.content()==null)return "";
  String s=d.content();
  return "HTML".equals(d.type().name())?Html.fromHtml(s,Html.FROM_HTML_MODE_LEGACY).toString().trim():s.trim();
 }
 static void systemBars(Activity a,boolean hideNavigation,boolean hideStatusOnly){
  boolean hideStatus=hideNavigation||hideStatusOnly;
  if(Build.VERSION.SDK_INT>=30){
   WindowInsetsController ic=a.getWindow().getInsetsController();
   if(ic==null)return;
   ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
   if(hideStatus)ic.hide(WindowInsets.Type.statusBars());else ic.show(WindowInsets.Type.statusBars());
   if(hideNavigation)ic.hide(WindowInsets.Type.navigationBars());else ic.show(WindowInsets.Type.navigationBars());
  }else{
   int flags=hideStatus?View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY:View.SYSTEM_UI_FLAG_VISIBLE;
   if(hideNavigation)flags|=View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
   a.getWindow().getDecorView().setSystemUiVisibility(flags);
  }
 }
 private static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 private static TextView text(Context c,String message,int size,int color){TextView v=new TextView(c);v.setText(message);v.setTextSize(size);v.setTextColor(color);return v;}
 private static LinearLayout stack(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private static final class CachedComments{
  final CommentsInfo data;
  final long saved=android.os.SystemClock.elapsedRealtime();
  CachedComments(CommentsInfo data){this.data=data;}
 }
 private static final android.util.LruCache<String,CachedComments> commentCache=new android.util.LruCache<>(12);
 static CommentsInfo cachedComments(String url)throws Exception{
  CachedComments entry=commentCache.get(url);
  if(entry!=null&&android.os.SystemClock.elapsedRealtime()-entry.saved<180000)return entry.data;
  CommentsInfo fresh=CommentsInfo.getInfo(ContentLocale.YOUTUBE,url);
  commentCache.put(url,new CachedComments(fresh));return fresh;
 }
 static String compact(long value){
  long unit=value>=10000?10000:value>=1000?1000:1;
  if(unit==1)return count(value);
  String n=String.format(Locale.KOREA,"%.1f",value/(double)unit);
  if(n.endsWith(".0"))n=n.substring(0,n.length()-2);
  return n+(unit==10000?"만":"천");
 }
 static View liveChat(Activity activity,FrameLayout host,Executor jobs,String url,int height,Runnable close){
  LinearLayout sheet=stack(activity);
  sheet.setBackground(PanelUi.sheet(activity));sheet.setElevation(dp(activity,15));sheet.setClickable(true);
  sheet.setPadding(dp(activity,16),dp(activity,8),dp(activity,16),dp(activity,14));
  LinearLayout bar=new LinearLayout(activity);bar.setGravity(Gravity.CENTER_VERTICAL);sheet.addView(bar);
  TextView header=text(activity,"실시간 채팅",20,Color.WHITE);header.setTypeface(null,android.graphics.Typeface.BOLD);
  bar.addView(header,new LinearLayout.LayoutParams(0,-2,1));
  bar.addView(PanelUi.close(activity,"실시간 채팅 닫기",close));
  TextView state=text(activity,"공개 채팅 연결 중…",13,0xffbbbbbb);sheet.addView(state);
  ScrollView scroll=new ScrollView(activity);
  sheet.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout rows=stack(activity);scroll.addView(rows);
  host.addView(sheet,new FrameLayout.LayoutParams(-1,height,Gravity.BOTTOM));
  sheet.setTranslationY(height);sheet.animate().translationY(0).setDuration(220).start();
  android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
  LinkedHashSet<String> seen=new LinkedHashSet<>();
  final class ChatFeed {
   LiveChatClient client;int failures;boolean initial=true;
   boolean active(){return sheet.isAttachedToWindow()&&sheet.isEnabled()&&!activity.isFinishing()&&!activity.isDestroyed();}
   void poll(){
    if(!active())return;
    jobs.execute(()->{
     try{
      if(client==null)client=new LiveChatClient(url);
      var batch=initial?client.first():client.next();
      activity.runOnUiThread(()->{
       if(!active())return;
       initial=false;failures=0;
       boolean bottom=!scroll.canScrollVertically(1);
       for(var msg:batch.messages){
        if(!seen.add(msg.key))continue;
        if(seen.size()>250)seen.remove(seen.iterator().next());
        TextView line=text(activity,"",14,Color.WHITE);
        android.text.SpannableStringBuilder body=new android.text.SpannableStringBuilder();
        if(!msg.author.isEmpty()){
         body.append(msg.author+"  ");
         body.setSpan(new android.text.style.ForegroundColorSpan(0xffacbad0),0,body.length(),0);
        }
        body.append(msg.text);
        line.setText(body);line.setPadding(0,dp(activity,5),0,dp(activity,5));
        rows.addView(line);if(rows.getChildCount()>90)rows.removeViewAt(0);
       }
       state.setText(batch.more?"공개 채팅 · 읽기 전용":rows.getChildCount()==0?"공개 채팅을 사용할 수 없는 방송이야.":"채팅 연결이 끝났어.");
       if(bottom)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
       if(batch.more)handler.postDelayed(this::poll,batch.waitMs);
      });
     }catch(Exception e){activity.runOnUiThread(()->{
      if(!active())return;
      if(++failures<2){state.setText("채팅 연결 재시도 중…");handler.postDelayed(this::poll,6000);}
      else state.setText("채팅을 불러오지 못했어. 닫고 다시 열어봐.");
     });}
    });
   }
  }
  ChatFeed feed=new ChatFeed();handler.post(feed::poll);
  sheet.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   public void onViewAttachedToWindow(View v){}
   public void onViewDetachedFromWindow(View v){handler.removeCallbacksAndMessages(null);}
  });
  return sheet;
 }
 private static String commentPhoto(List<Image> photos){
  if(photos==null)return "";
  Image match=null;
  for(Image i:photos){
   if(i==null||i.getUrl()==null||i.getUrl().isEmpty())continue;
   if(match==null||(match.getWidth()<64?i.getWidth()>match.getWidth():i.getWidth()>=64&&i.getWidth()<match.getWidth()))match=i;
  }
  return match==null?"":match.getUrl();
 }
 static View comments(Activity activity,FrameLayout host,Executor jobs,String url,int height,Runnable close,java.util.function.BiConsumer<ImageView,String> photos){
  LinearLayout root=stack(activity);
  root.setBackground(PanelUi.sheet(activity));root.setClipToOutline(true);root.setElevation(dp(activity,14));
  root.setClickable(true);
  root.setPadding(dp(activity,16),dp(activity,6),dp(activity,16),dp(activity,12));
  View handle=new View(activity);
  android.graphics.drawable.GradientDrawable rail=new android.graphics.drawable.GradientDrawable();rail.setColor(0xff666271);rail.setCornerRadius(dp(activity,3));handle.setBackground(rail);
  LinearLayout.LayoutParams handleBox=new LinearLayout.LayoutParams(dp(activity,42),dp(activity,4));
  handleBox.gravity=Gravity.CENTER_HORIZONTAL;handleBox.bottomMargin=dp(activity,4);root.addView(handle,handleBox);
  LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top);
  TextView title=text(activity,"댓글",22,Color.WHITE);title.setTypeface(null,android.graphics.Typeface.BOLD);
  top.addView(title,new LinearLayout.LayoutParams(0,dp(activity,45),1));title.setGravity(Gravity.CENTER_VERTICAL);
  top.addView(PanelUi.close(activity,"댓글 닫기",close));
  final float[] tap={0};
  top.setOnTouchListener((v,event)->{
   switch(event.getActionMasked()){
    case MotionEvent.ACTION_DOWN: tap[0]=event.getRawY();return true;
    case MotionEvent.ACTION_UP: if(event.getRawY()-tap[0]>dp(activity,60))close.run();return true;
    default:return true;
   }
  });
  TextView state=text(activity,"댓글 불러오는 중…",14,0xffbdbdbd);
  root.addView(state);
  Switch autoTranslate=new Switch(activity);
  autoTranslate.setText("한국어 자동 번역");
  autoTranslate.setTextColor(Color.WHITE);
  autoTranslate.setTextSize(14);
  autoTranslate.setPadding(0,dp(activity,5),0,dp(activity,5));
  root.addView(autoTranslate,new LinearLayout.LayoutParams(-1,-2));
  CommentTranslationPanel translation=new CommentTranslationPanel(activity,root,autoTranslate);
  ScrollView scroll=new ScrollView(activity);
  root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout rows=stack(activity);scroll.addView(rows);
  FrameLayout.LayoutParams place=new FrameLayout.LayoutParams(-1,height,Gravity.BOTTOM);
  root.setTranslationY(height);
  host.addView(root,place);
  root.animate().translationY(0).setDuration(220).start();
  root.announceForAccessibility("댓글");
  final class Feed{
   CommentsInfo source;
   final Set<String> added=new HashSet<>();
   boolean active(){return !activity.isFinishing()&&!activity.isDestroyed()&&root.isAttachedToWindow();}
   void start(){
    state.setText("댓글 불러오는 중…");rows.removeAllViews();
    jobs.execute(()->{
     try{
      CommentsInfo data=cachedComments(url);
      activity.runOnUiThread(()->{
       if(!active())return;
       source=data;
       if(data.isCommentsDisabled()){state.setText("댓글이 꺼진 영상이야.");return;}
       int n=data.getCommentsCount();
       state.setText(n>=0?"댓글 "+count(n)+"개":data.getRelatedItems().isEmpty()?"표시할 댓글이 없어.":"공개 댓글");
       append(data.getRelatedItems(),data.getNextPage(),rows,true);
      });
     }catch(Exception e){activity.runOnUiThread(()->{
      if(!active())return;state.setText("댓글을 불러오지 못했어.");
      Button retry=PanelUi.chip(activity);retry.setText("다시 시도");retry.setOnClickListener(v->start());rows.addView(retry);
     });}
    });
   }
   void append(List<CommentsInfoItem> list,Page page,LinearLayout dest,boolean parent){
    for(CommentsInfoItem entry:list){
     String id=entry.getCommentId();
     if(id!=null&&!id.isEmpty()&&!added.add(id))continue;
     LinearLayout item=new LinearLayout(activity);item.setGravity(Gravity.TOP);
     item.setPadding(dp(activity,parent?0:12),dp(activity,12),0,dp(activity,12));
     String author=entry.getUploaderName();if(author==null)author="";
     FrameLayout portrait=new FrameLayout(activity);
     int tint=new int[]{0xff405472,0xff624d76,0xff3a615b,0xff715061}[Math.floorMod(author.hashCode(),4)];
     portrait.setBackground(PanelUi.round(activity,tint,22));portrait.setClipToOutline(true);
     portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
     int size=dp(activity,parent?34:27);
     LinearLayout.LayoutParams portraitBox=new LinearLayout.LayoutParams(size,size);portraitBox.rightMargin=dp(activity,11);
     item.addView(portrait,portraitBox);
     String initial=author.replaceFirst("^@+","").trim();
     String mark=initial.isEmpty()?"?":new String(Character.toChars(initial.codePointAt(0))).toUpperCase(Locale.ROOT);
     TextView placeholder=text(activity,mark,parent?14:12,Color.WHITE);placeholder.setGravity(Gravity.CENTER);
     portrait.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
     String avatar=commentPhoto(entry.getUploaderAvatars());
     if(!avatar.isEmpty()){
      ImageView photo=new ImageView(activity);photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
      portrait.addView(photo,new FrameLayout.LayoutParams(-1,-1));photos.accept(photo,avatar);
     }
     LinearLayout line=stack(activity);item.addView(line,new LinearLayout.LayoutParams(0,-2,1));
     String timestamp=entry.getTextualUploadDate();
     TextView by=text(activity,author+(timestamp==null||timestamp.isEmpty()?"":"  ·  "+timestamp),13,0xffbdbdbd);
     line.addView(by);
     String original=plain(entry.getCommentText());
     TextView content=text(activity,original,15,Color.WHITE);line.addView(content);
     TextView translate=text(activity,"한국어 번역",12,0xffa9cbff);
     translate.setPadding(0,dp(activity,5),0,dp(activity,5));line.addView(translate);
     translation.add(content,translate,original);
     LinearLayout actions=new LinearLayout(activity);actions.setGravity(Gravity.CENTER_VERTICAL);
     String likes=entry.getLikeCount()>=0?"♡  "+count(entry.getLikeCount()):"";
     if(entry.isHeartedByUploader())likes+=(likes.isEmpty()?"":"  ·  ")+"크리에이터 하트";
     TextView score=text(activity,likes,12,0xffc4c1cb);
     if(entry.getLikeCount()>=0)score.setContentDescription("좋아요 "+count(entry.getLikeCount())+"개");
     actions.addView(score,new LinearLayout.LayoutParams(0,-2,1));
     Page replies=entry.getReplies();
     if(parent&&replies!=null){
      String caption=entry.getReplyCount()>0?"답글 "+count(entry.getReplyCount())+"개":"답글 보기";
      Button reply=PanelUi.chip(activity);
      reply.setText(caption+"  ›");reply.setContentDescription(caption+" 펼치기");
      reply.setBackgroundColor(Color.TRANSPARENT);
      reply.setPadding(dp(activity,10),0,dp(activity,2),0);
      actions.addView(reply);
      line.addView(actions);
      LinearLayout thread=stack(activity);thread.setVisibility(View.GONE);
      thread.setPadding(0,0,0,dp(activity,5));line.addView(thread);
      reply.setOnClickListener(v->{
       if(thread.getVisibility()==View.VISIBLE){
        thread.setVisibility(View.GONE);
        reply.setText(caption+"  ›");reply.setContentDescription(caption+" 펼치기");return;
       }
       thread.setVisibility(View.VISIBLE);
       reply.setText("답글 접기  ︿");reply.setContentDescription("답글 접기");
       if(thread.getChildCount()>0)return;
       Button pending=PanelUi.chip(activity);thread.addView(pending);
       pending.setOnClickListener(w->load(replies,thread,pending,false));load(replies,thread,pending,false);
      });
     }else if(!likes.isEmpty()){
      score.setPadding(0,dp(activity,6),0,0);line.addView(actions);
     }
     dest.addView(item);
    }
    if(page!=null){
     Button more=PanelUi.chip(activity);more.setText(parent?"댓글 더 보기":"답글 더 보기");
     dest.addView(more);more.setOnClickListener(v->load(page,dest,more,parent));
    }
   }
   void load(Page page,LinearLayout dest,Button action,boolean parent){
    action.setEnabled(false);action.setText("불러오는 중…");
    jobs.execute(()->{
     try{
      var data=CommentsInfo.getMoreItems(ContentLocale.YOUTUBE,source,page);
      activity.runOnUiThread(()->{if(active()){dest.removeView(action);append(data.getItems(),data.getNextPage(),dest,parent);}});
     }catch(Exception e){activity.runOnUiThread(()->{if(active()){action.setText("다시 시도");action.setEnabled(true);}});}
    });
   }
  }
  new Feed().start(); return root;
 }
}
