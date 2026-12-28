package com.tubeaio.personal;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.*;
import java.util.*;
import java.util.concurrent.*;

/** One shared in-flight request per menu; persist only public display metadata. */
final class ExploreCache implements AutoCloseable {
 static final int GAME=10,FILM=11,PODCAST=12,LIVE=13;
 record Browse(List<InfoItem> items,Page next){}
 record Live(List<InfoItem> items,Map<String,Page> pages){}
 private final Context context;
 private final ExecutorService workers=Executors.newFixedThreadPool(4);
 private final Map<Integer,CompletableFuture<Browse>> browses=new HashMap<>();
 private final LinkedHashMap<String,CompletableFuture<SearchInfo>> liveLanes=new LinkedHashMap<>();
 private CompletableFuture<Live> liveAll;
 private CompletableFuture<HypeChart.Listing> hype;
 private CompletableFuture<List<FollowFeed.Post>> follows;
 private String followKey="";
 private volatile long followGeneration; private volatile FollowBatch.Window<FollowStore.Channel> followWindow;
 ExploreCache(Context c){context=c.getApplicationContext();}
 private SharedPreferences prefs(){return context.getSharedPreferences("explore_snapshot",0);}
 private String region(String key){return key+"_"+ContentLocale.current().toLanguageTag();}
 List<InfoItem> savedBrowse(int key){return LandingSnapshot.read(context,key);}
 CompletableFuture<Browse> browse(int key,String term){
  return browses.computeIfAbsent(key,k->CompletableFuture.supplyAsync(()->{
   try{
    var data=Extractor.searchPage(term,"videos");
    List<InfoItem> list=new ArrayList<>();
    for(InfoItem x:data.getRelatedItems())if(x instanceof StreamInfoItem s&&!s.isShortFormContent())list.add(x);
    if(!list.isEmpty())LandingSnapshot.save(context,key,list);
    return new Browse(List.copyOf(list),data.getNextPage());
   }catch(Exception e){return null;}
  },workers));
 }
 void retryBrowse(int key){var old=browses.get(key);if(old!=null&&old.isDone())browses.remove(key);}
 private static boolean isLive(InfoItem x){return x instanceof StreamInfoItem s&&(s.getStreamType()==StreamType.LIVE_STREAM||s.getStreamType()==StreamType.AUDIO_LIVE_STREAM);}
 private CompletableFuture<SearchInfo> liveLane(String term){
  var cached=liveLanes.get(term);if(cached!=null)return cached;
  if(liveLanes.size()>=16){var it=liveLanes.entrySet().iterator();while(it.hasNext()){if(it.next().getValue().isDone()){it.remove();break;}}}
  var task=CompletableFuture.supplyAsync(()->{try{return Extractor.searchPage(term,"videos");}catch(Exception e){return null;}},workers);
  liveLanes.put(term,task);return task;
 }
 List<InfoItem> savedLive(){
  long age=System.currentTimeMillis()-prefs().getLong(region("live_time"),0);
  return age>=0&&age<10*60_000?LandingSnapshot.read(context,LIVE):Collections.emptyList();
 }
 CompletableFuture<Live> live(List<String> terms,boolean all){
  if(all&&liveAll!=null)return liveAll;
  List<CompletableFuture<SearchInfo>> jobs=new ArrayList<>();for(String term:terms)jobs.add(liveLane(term));
  var future=CompletableFuture.allOf(jobs.toArray(new CompletableFuture<?>[0])).thenApply(ignored->{
   List<List<InfoItem>> groups=new ArrayList<>();Map<String,Page> pages=new LinkedHashMap<>();boolean any=false;
   for(int j=0;j<jobs.size();j++){
    var data=jobs.get(j).getNow(null);if(data==null)continue;any=true;
    List<InfoItem> group=new ArrayList<>();
    for(InfoItem item:data.getRelatedItems())if(isLive(item)&&group.size()<(all?7:24))group.add(item);
    groups.add(group);if(data.hasNextPage())pages.put(terms.get(j),data.getNextPage());
   }
   if(!any)return null;
   List<InfoItem> items=new ArrayList<>();Set<String> seen=new HashSet<>();
   for(int i=0;i<24;i++)for(var group:groups)if(i<group.size()&&seen.add(group.get(i).getUrl()))items.add(group.get(i));
   if(all&&!items.isEmpty()){
    LandingSnapshot.save(context,LIVE,items);prefs().edit().putLong(region("live_time"),System.currentTimeMillis()).apply();
   }
   return new Live(List.copyOf(items),Collections.unmodifiableMap(pages));
  });
  if(all)liveAll=future;return future;
 }
 void retryLive(){
  if(liveAll!=null&&liveAll.isDone())liveAll=null;
  liveLanes.entrySet().removeIf(e->e.getValue().isDone());
 }
 HypeChart.Listing savedHype(){
  String key=region("hype");long age=System.currentTimeMillis()-prefs().getLong(key+"_time",0);
  if(age<0||age>6*3600_000)return null;
  try{
   JSONObject o=new JSONObject(prefs().getString(key,"{}"));JSONArray a=o.getJSONArray("rows");List<HypeChart.Row> rows=new ArrayList<>();
   for(int i=0;i<Math.min(100,a.length());i++){JSONObject r=a.getJSONObject(i);String id=r.getString("id");int rank=r.getInt("rank");if(id.matches("[A-Za-z0-9_-]{11}")&&rank>0&&rank<=100)rows.add(new HypeChart.Row(rank,id,r.getString("title"),r.optString("channel"),r.optString("duration")));}
   return rows.isEmpty()?null:new HypeChart.Listing(o.optString("name"),rows);
  }catch(Exception e){return null;}
 }
 CompletableFuture<HypeChart.Listing> hype(Locale locale,boolean refresh){
  if(hype!=null&&(!refresh||!hype.isDone()))return hype;
  String key=region("hype");
  hype=CompletableFuture.supplyAsync(()->{
   try{
    var chart=HypeChart.load(locale);JSONArray a=new JSONArray();
    for(var r:chart.rows)a.put(new JSONObject().put("rank",r.rank).put("id",r.id).put("title",r.title).put("channel",r.channel).put("duration",r.duration));
    String json=new JSONObject().put("name",chart.name).put("rows",a).toString();
    prefs().edit().putString(key,json).putLong(key+"_time",System.currentTimeMillis()).apply();
    return chart;
   }catch(Exception e){return null;}
  },workers);return hype;
 }
 FollowBatch.Window<FollowStore.Channel> followWindow(){return followWindow;}
 List<FollowFeed.Post> savedFollows(List<FollowStore.Channel> channels){
  return savedFollows(FollowBatch.key(channels));
 }
 private List<FollowFeed.Post> savedFollows(String key){
  if(!key.equals(prefs().getString("follow_key","")))return Collections.emptyList();
  try{
   JSONArray a=new JSONArray(prefs().getString("follow_posts","[]"));List<FollowFeed.Post> posts=new ArrayList<>();
   for(int i=0;i<Math.min(FollowBatch.POST_CAP,a.length());i++){JSONObject r=a.getJSONObject(i);String id=r.getString("id");if(id.matches("[A-Za-z0-9_-]{11}"))posts.add(new FollowFeed.Post(id,r.getString("title"),r.optString("channel"),r.getLong("published"),r.optBoolean("shorts")));}
   return posts;
  }catch(Exception e){return Collections.emptyList();}
 }
 CompletableFuture<List<FollowFeed.Post>> follows(List<FollowStore.Channel> channels,boolean refresh){
  String key=FollowBatch.key(channels);
  if(channels.isEmpty())return CompletableFuture.completedFuture(Collections.emptyList());
  if(follows!=null&&key.equals(followKey)&&(!refresh||!follows.isDone()))return follows;
  followKey=key;long generation=++followGeneration;
  SharedPreferences p=prefs();int offset=key.equals(p.getString("follow_scan_key",""))?p.getInt("follow_scan_next",0):0;
  var batch=FollowBatch.window(channels,offset);followWindow=batch;
  follows=CompletableFuture.supplyAsync(()->{
   try{
    var current=FollowFeed.latest(batch.entries(),refresh);
    List<FollowFeed.Post> posts=batch.total()>FollowBatch.SIZE?FollowBatch.merge(savedFollows(key),current):List.copyOf(current);
    JSONArray a=new JSONArray();
    for(int i=0;i<Math.min(FollowBatch.POST_CAP,posts.size());i++){var r=posts.get(i);a.put(new JSONObject().put("id",r.id).put("title",r.title).put("channel",r.channel).put("published",r.published).put("shorts",r.shorts));}
    if(generation==followGeneration)p.edit().putString("follow_key",key).putString("follow_posts",a.toString()).apply();
    return posts;
   }catch(Exception e){return null;}
   finally{
    // A failed group must not block the remaining groups. Next explicit refresh advances.
    if(generation==followGeneration)p.edit().putString("follow_scan_key",key).putInt("follow_scan_next",batch.next()).apply();
   }
  },workers);return follows;
 }
 @Override public void close(){workers.shutdownNow();}
}
