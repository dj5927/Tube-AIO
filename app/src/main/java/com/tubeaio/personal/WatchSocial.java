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
 static String count(long value){return NumberFormat.getIntegerInstance(UiText.locale()).format(value);}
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
  if(!"ko".equals(UiText.locale().getLanguage()))
   return android.icu.text.CompactDecimalFormat.getInstance(UiText.locale(),android.icu.text.CompactDecimalFormat.CompactStyle.SHORT).format(value);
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
  TextView header=text(activity,UiText.t(R.string.ui_live_chat),20,Color.WHITE);header.setTypeface(null,android.graphics.Typeface.BOLD);
  bar.addView(header,new LinearLayout.LayoutParams(0,-2,1));
  bar.addView(PanelUi.close(activity,UiText.t(R.string.ui_close_live_chat),close));
  TextView state=text(activity,UiText.t(R.string.ui_connecting_to_public_chat),13,0xffbbbbbb);sheet.addView(state);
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
        TextLinks.bind(line,body);line.setPadding(0,dp(activity,5),0,dp(activity,5));
        rows.addView(line);if(rows.getChildCount()>90)rows.removeViewAt(0);
       }
       state.setText(batch.more?UiText.t(R.string.ui_public_chat_read_only):rows.getChildCount()==0?UiText.t(R.string.ui_public_chat_is_unavailable_for_this_stream):UiText.t(R.string.ui_chat_connection_ended));
       if(bottom)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
       if(batch.more)handler.postDelayed(this::poll,batch.waitMs);
      });
     }catch(Exception e){activity.runOnUiThread(()->{
      if(!active())return;
      if(++failures<2){state.setText(UiText.t(R.string.ui_reconnecting_to_chat));handler.postDelayed(this::poll,6000);}
      else state.setText(UiText.t(R.string.ui_couldn_t_load_chat_close_and_reopen_it));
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
 static View details(Activity a,FrameLayout host,String title,org.schabi.newpipe.extractor.stream.StreamInfo info,int height,Runnable close,java.util.function.BiConsumer<ImageView,String> photos){
  LinearLayout sheet=stack(a);sheet.setBackground(PanelUi.sheet(a));sheet.setClipToOutline(true);sheet.setElevation(dp(a,14));sheet.setClickable(true);
  sheet.setPadding(dp(a,16),dp(a,8),dp(a,16),dp(a,16));
  View handle=new View(a);handle.setBackground(PanelUi.round(a,0xff666666,3));
  LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(a,38),dp(a,4));hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(a,8);sheet.addView(handle,hp);
  LinearLayout top=new LinearLayout(a);top.setGravity(Gravity.CENTER_VERTICAL);
  TextView heading=text(a,UiText.t(R.string.ui_video_details),19,Color.WHITE);heading.setTypeface(null,android.graphics.Typeface.BOLD);
  top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));top.addView(PanelUi.close(a,UiText.t(R.string.ui_close),close));sheet.addView(top);
  ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);sheet.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout body=stack(a);scroll.addView(body);
  TextView name=text(a,title,19,Color.WHITE);name.setTypeface(null,android.graphics.Typeface.BOLD);name.setPadding(0,dp(a,6),0,dp(a,14));body.addView(name);
  LinearLayout creator=new LinearLayout(a);creator.setGravity(Gravity.CENTER_VERTICAL);body.addView(creator);
  String owner=Objects.toString(info.getUploaderName(),"");String avatar=commentPhoto(info.getUploaderAvatars());
  ImageView face=new ImageView(a);face.setBackground(PanelUi.round(a,0xff343434,18));face.setClipToOutline(true);face.setScaleType(ImageView.ScaleType.CENTER_CROP);
  LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(dp(a,32),dp(a,32));fp.rightMargin=dp(a,10);creator.addView(face,fp);if(!avatar.isEmpty())photos.accept(face,avatar);
  creator.addView(text(a,owner,14,Color.WHITE),new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout stats=new LinearLayout(a);stats.setPadding(0,dp(a,20),0,dp(a,16));body.addView(stats);
  String date=Objects.toString(info.getTextualUploadDate(),"");
  if(info.getUploadDate()!=null)date=java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(UiText.locale()).format(info.getUploadDate().offsetDateTime().toLocalDate());
  stat(a,stats,info.getLikeCount()<0?"—":compact(info.getLikeCount()),UiText.t(R.string.detail_likes));
  stat(a,stats,info.getViewCount()<0?"—":compact(info.getViewCount()),UiText.t(R.string.detail_views));
  stat(a,stats,date.isBlank()?"—":date,UiText.t(R.string.detail_date));
  String description=plain(info.getDescription());
  if(!description.isBlank()){
   View rule=new View(a);rule.setBackgroundColor(0xff393939);body.addView(rule,new LinearLayout.LayoutParams(-1,dp(a,1)));
   TextView desc=text(a,description,15,0xffeeeeee);TextLinks.bind(desc,TextLinks.rich(info.getDescription()),info.getUrl());desc.setPadding(0,dp(a,14),0,dp(a,12));body.addView(desc);
  }
  host.addView(sheet,new FrameLayout.LayoutParams(-1,height,Gravity.BOTTOM));sheet.setTranslationY(height);
  sheet.animate().translationY(0).setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
  return sheet;
 }
 private static void stat(Context c,LinearLayout row,String value,String caption){
  LinearLayout cell=stack(c);cell.setGravity(Gravity.CENTER);cell.setPadding(dp(c,3),0,dp(c,3),0);row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
  TextView v=text(c,value,16,Color.WHITE);v.setGravity(Gravity.CENTER);v.setTypeface(null,android.graphics.Typeface.BOLD);cell.addView(v);
  TextView label=text(c,caption,12,0xffbdbdbd);label.setGravity(Gravity.CENTER);label.setPadding(0,dp(c,3),0,0);cell.addView(label);
 }
 static View channelDetails(Activity a,FrameLayout host,org.schabi.newpipe.extractor.channel.ChannelInfo channel,int height,Runnable close){
  LinearLayout sheet=stack(a);sheet.setBackground(PanelUi.sheet(a));sheet.setClipToOutline(true);sheet.setElevation(dp(a,24));sheet.setClickable(true);
  sheet.setPadding(dp(a,16),dp(a,8),dp(a,16),dp(a,16));
  View handle=new View(a);handle.setBackground(PanelUi.round(a,0xff666666,3));
  LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(a,38),dp(a,4));hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(a,8);sheet.addView(handle,hp);
  LinearLayout top=new LinearLayout(a);top.setGravity(Gravity.CENTER_VERTICAL);
  TextView title=text(a,channel.getName(),20,Color.WHITE);title.setTypeface(null,android.graphics.Typeface.BOLD);
  top.addView(title,new LinearLayout.LayoutParams(0,-2,1));top.addView(PanelUi.close(a,UiText.t(R.string.ui_close),close));sheet.addView(top);
  ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);sheet.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout body=stack(a);scroll.addView(body);
  String desc=Objects.toString(channel.getDescription(),"").trim();
  if(!desc.isEmpty()){
   TextView heading=text(a,UiText.t(R.string.channel_description),18,Color.WHITE);heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setPadding(0,dp(a,12),0,dp(a,10));body.addView(heading);
   TextView words=text(a,"",15,0xffeeeeee);words.setLineSpacing(dp(a,3),1);TextLinks.bind(words,desc);body.addView(words);
  }
  TextView heading=text(a,UiText.t(R.string.channel_additional),18,Color.WHITE);heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setPadding(0,dp(a,24),0,dp(a,10));body.addView(heading);
  LinkedHashSet<String> links=new LinkedHashSet<>();
  if(channel.getId()!=null&&channel.getId().matches("UC[A-Za-z0-9_-]{22}"))links.add("https://www.youtube.com/channel/"+channel.getId());
  if(channel.getDonationLinks()!=null)for(String link:channel.getDonationLinks())if(link!=null&&!link.isBlank())links.add(link);
  for(String link:links){TextView row=text(a,"",14,0xffeeeeee);TextLinks.bind(row,link);row.setPadding(0,0,0,dp(a,12));body.addView(row);}
  host.addView(sheet,new FrameLayout.LayoutParams(-1,height,Gravity.BOTTOM));sheet.setTranslationY(height);
  sheet.animate().translationY(0).setDuration(220).start();return sheet;
 }
 static View comments(Activity activity,FrameLayout host,Executor jobs,String url,int height,boolean compact,Runnable close,java.util.function.BiConsumer<ImageView,String> photos){
  LinearLayout root=stack(activity);
  root.setBackground(PanelUi.sheet(activity));root.setClipToOutline(true);root.setElevation(dp(activity,14));
  root.setClickable(true);
  root.setPadding(dp(activity,16),dp(activity,compact?4:6),dp(activity,16),dp(activity,compact?4:12));
  View handle=new View(activity);
  android.graphics.drawable.GradientDrawable rail=new android.graphics.drawable.GradientDrawable();rail.setColor(0xff666271);rail.setCornerRadius(dp(activity,3));handle.setBackground(rail);
  LinearLayout.LayoutParams handleBox=new LinearLayout.LayoutParams(dp(activity,42),dp(activity,4));
  handleBox.gravity=Gravity.CENTER_HORIZONTAL;handleBox.bottomMargin=dp(activity,4);root.addView(handle,handleBox);
  LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top);
  TextView title=text(activity,UiText.t(R.string.ui_comments_3ae2d),compact?16:22,Color.WHITE);title.setTypeface(null,android.graphics.Typeface.BOLD);
  TextView state=text(activity,UiText.t(R.string.ui_loading_comments),compact?11:14,0xffbdbdbd);
  Switch autoTranslate=new Switch(activity);
  autoTranslate.setText(UiText.t(R.string.ui_auto_translate)+(compact?"":" · "+CommentTranslation.targetName(activity)));
  autoTranslate.setTextColor(Color.WHITE);autoTranslate.setTextSize(compact?12:14);
  autoTranslate.setPadding(0,dp(activity,compact?0:5),0,dp(activity,compact?0:5));
  ImageButton closeButton=PanelUi.close(activity,UiText.t(R.string.ui_close_comments),close);
  if(compact){
   LinearLayout labels=stack(activity);labels.addView(title);state.setSingleLine(true);state.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(state);
   top.addView(labels,new LinearLayout.LayoutParams(0,-2,1));autoTranslate.setSingleLine(true);
   top.addView(autoTranslate,new LinearLayout.LayoutParams(-2,dp(activity,38)));
   closeButton.setPadding(dp(activity,9),dp(activity,9),dp(activity,9),dp(activity,9));
   top.addView(closeButton,new LinearLayout.LayoutParams(dp(activity,38),dp(activity,38)));
  }else{
   top.addView(title,new LinearLayout.LayoutParams(0,dp(activity,45),1));title.setGravity(Gravity.CENTER_VERTICAL);
   top.addView(closeButton);root.addView(state);root.addView(autoTranslate,new LinearLayout.LayoutParams(-1,-2));
  }
  CommentTranslationPanel translation=new CommentTranslationPanel(activity,root,autoTranslate,url);
  ScrollView scroll=new ScrollView(activity);
  root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout rows=stack(activity);scroll.addView(rows);
  FrameLayout.LayoutParams place=new FrameLayout.LayoutParams(-1,height,Gravity.BOTTOM);
  root.setTranslationY(height);
  host.addView(root,place);
  root.animate().translationY(0).setDuration(220).start();
  root.announceForAccessibility(UiText.t(R.string.ui_comments_3ae2d));
  final class Feed{
   CommentsInfo source;
   final Set<String> added=new HashSet<>();
   boolean active(){return !activity.isFinishing()&&!activity.isDestroyed()&&root.isAttachedToWindow()&&root.isEnabled();}
   Page next;
   boolean loading,failed;
   final Set<String> requested=new HashSet<>();
   LinearLayout footer;
   String pageKey(Page page){return Objects.toString(page.getUrl(),"")+"|"+Objects.toString(page.getId(),"")+"|"+Objects.toString(page.getIds(),"");}
   void autoPage(){
    if(!active()||loading||failed||next==null||scroll.getHeight()==0||!scroll.isShown())return;
    int remaining=rows.getHeight()-scroll.getHeight()-scroll.getScrollY();
    if(remaining>dp(activity,180))return;
    Page page=next;String key=pageKey(page);
    if(!requested.add(key)){next=null;removeFooter();return;}
    loading=true;showFooter(false);
    jobs.execute(()->{
     try{
      var data=CommentsInfo.getMoreItems(ContentLocale.YOUTUBE,source,page);
      activity.runOnUiThread(()->{
       if(!active())return;
       loading=false;removeFooter();append(data.getItems(),data.getNextPage(),rows,true);
       android.util.Log.d("TubeComments","auto page loaded "+data.getItems().size());
      });
     }catch(Exception e){activity.runOnUiThread(()->{
      if(!active())return;
      loading=false;failed=true;requested.remove(key);showFooter(true);
     });}
    });
   }
   void removeFooter(){if(footer!=null){rows.removeView(footer);footer=null;}}
   void showFooter(boolean retry){
    removeFooter();footer=stack(activity);footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(activity,12),0,dp(activity,12));
    if(retry){
     Button action=PanelUi.chip(activity);action.setText(UiText.t(R.string.ui_try_again));
     action.setOnClickListener(v->{failed=false;autoPage();});footer.addView(action);
    }else{
     ProgressBar progress=new ProgressBar(activity);progress.setContentDescription(UiText.t(R.string.ui_loading_comments));
     footer.addView(progress,new LinearLayout.LayoutParams(dp(activity,24),dp(activity,24)));
    }
    rows.addView(footer,new LinearLayout.LayoutParams(-1,-2));
   }
   void start(){
    state.setText(UiText.t(R.string.ui_loading_comments));rows.removeAllViews();
    jobs.execute(()->{
     try{
      CommentsInfo data=cachedComments(url);
      activity.runOnUiThread(()->{
       if(!active())return;
       source=data;
       if(data.isCommentsDisabled()){state.setText(UiText.t(R.string.ui_comments_are_disabled_for_this_video));return;}
       int n=data.getCommentsCount();
       state.setText(n>=0?UiText.t(R.string.ui_comments)+count(n)+UiText.t(R.string.ui_items_712bf):data.getRelatedItems().isEmpty()?UiText.t(R.string.ui_no_comments_to_display):UiText.t(R.string.ui_public_comments));
       append(data.getRelatedItems(),data.getNextPage(),rows,true);
      });
     }catch(Exception e){activity.runOnUiThread(()->{
      if(!active())return;state.setText(UiText.t(R.string.ui_couldn_t_load_comments));
      Button retry=PanelUi.chip(activity);retry.setText(UiText.t(R.string.ui_try_again));retry.setOnClickListener(v->start());rows.addView(retry);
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
     TextView translate=text(activity,UiText.t(R.string.ui_translate),12,0xffa9cbff);
     translate.setPadding(0,dp(activity,5),0,dp(activity,5));line.addView(translate);
     translation.add(content,translate,original,TextLinks.rich(entry.getCommentText()));
     LinearLayout actions=new LinearLayout(activity);actions.setGravity(Gravity.CENTER_VERTICAL);
     String likes=entry.getLikeCount()>=0?"♡  "+count(entry.getLikeCount()):"";
     if(entry.isHeartedByUploader())likes+=(likes.isEmpty()?"":"  ·  ")+UiText.t(R.string.ui_creator_heart);
     TextView score=text(activity,likes,12,0xffc4c1cb);
     if(entry.getLikeCount()>=0)score.setContentDescription(UiText.t(R.string.ui_likes)+count(entry.getLikeCount())+UiText.t(R.string.ui_items_712bf));
     actions.addView(score,new LinearLayout.LayoutParams(0,-2,1));
     Page replies=entry.getReplies();
     if(parent&&replies!=null){
      String caption=entry.getReplyCount()>0?UiText.t(R.string.ui_replies)+count(entry.getReplyCount())+UiText.t(R.string.ui_items_712bf):UiText.t(R.string.ui_view_replies);
      Button reply=PanelUi.chip(activity);
      reply.setText(caption+"  ›");reply.setContentDescription(caption+UiText.t(R.string.ui_expand));
      reply.setBackgroundColor(Color.TRANSPARENT);
      reply.setPadding(dp(activity,10),0,dp(activity,2),0);
      actions.addView(reply);
      line.addView(actions);
      LinearLayout thread=stack(activity);thread.setVisibility(View.GONE);
      thread.setPadding(0,0,0,dp(activity,5));line.addView(thread);
      reply.setOnClickListener(v->{
       if(thread.getVisibility()==View.VISIBLE){
        thread.setVisibility(View.GONE);
        reply.setText(caption+"  ›");reply.setContentDescription(caption+UiText.t(R.string.ui_expand));return;
       }
       thread.setVisibility(View.VISIBLE);
       reply.setText(UiText.t(R.string.ui_hide_replies_a4734));reply.setContentDescription(UiText.t(R.string.ui_hide_replies));
       if(thread.getChildCount()>0)return;
       Button pending=PanelUi.chip(activity);thread.addView(pending);
       pending.setOnClickListener(w->load(replies,thread,pending,false));load(replies,thread,pending,false);
      });
     }else if(!likes.isEmpty()){
      score.setPadding(0,dp(activity,6),0,0);line.addView(actions);
     }
     dest.addView(item);
    }
    if(parent){
     next=page;
     scroll.post(this::autoPage);
    }else if(page!=null){
     Button more=PanelUi.chip(activity);more.setText(parent?UiText.t(R.string.ui_more_comments):UiText.t(R.string.ui_more_replies));
     dest.addView(more);more.setOnClickListener(v->load(page,dest,more,parent));
    }
   }
   void load(Page page,LinearLayout dest,Button action,boolean parent){
    action.setEnabled(false);action.setText(UiText.t(R.string.ui_loading_884ca));
    jobs.execute(()->{
     try{
      var data=CommentsInfo.getMoreItems(ContentLocale.YOUTUBE,source,page);
      activity.runOnUiThread(()->{if(active()){dest.removeView(action);append(data.getItems(),data.getNextPage(),dest,parent);}});
     }catch(Exception e){activity.runOnUiThread(()->{if(active()){action.setText(UiText.t(R.string.ui_try_again));action.setEnabled(true);}});}
    });
   }
  }
  Feed feed=new Feed();
  scroll.setOnScrollChangeListener((v,x,y,ox,oy)->{if(y>oy)feed.autoPage();});
  scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->feed.autoPage());
  feed.start(); return root;
 }
}
