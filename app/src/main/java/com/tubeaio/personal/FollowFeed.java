package com.tubeaio.personal;

import android.os.SystemClock;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;
import java.io.*;
import java.net.*;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.*;

final class FollowFeed{
 static final class Post{
  final String id,title,channel;final long published;final boolean shorts;
  Post(String id,String title,String channel,long published,boolean shorts){
   this.id=id;this.title=title;this.channel=channel;this.published=published;this.shorts=shorts;
  }
  String url(){return "https://www.youtube.com/"+(shorts?"shorts/":"watch?v=")+id;}
  String art(){return "https://i.ytimg.com/vi/"+id+"/mqdefault.jpg";}
 }
 private record Entry(long at,List<Post> posts){}
 private static final Map<String,Entry> CACHE=new LinkedHashMap<>();
 private static final ExecutorService NET=Executors.newFixedThreadPool(4);
 private FollowFeed(){}
 static List<Post> latest(List<FollowStore.Channel> channels)throws Exception{
  return latest(channels,false);
 }
 static List<Post> latest(List<FollowStore.Channel> channels,boolean fresh)throws Exception{
  if(channels.size()>FollowBatch.SIZE)throw new IOException("Subscription fetch batch limit");
  List<CompletableFuture<List<Post>>> jobs=new ArrayList<>();
  for(var ch:channels)jobs.add(CompletableFuture.supplyAsync(()->{
   try{return fetch(ch,fresh);}catch(Exception e){return null;}
  },NET));
  List<Post> all=new ArrayList<>();boolean any=channels.isEmpty();
  for(var job:jobs){
   List<Post> list=job.get();
   if(list!=null){all.addAll(list);any=true;}
  }
  if(!any)throw new IOException("Public feeds not reachable");
  all.sort(Comparator.comparingLong((Post x)->x.published).reversed());
  Set<String> ids=new HashSet<>();all.removeIf(x->!ids.add(x.id));
  return all;
 }
 static List<Post> fetch(FollowStore.Channel ch,boolean fresh)throws Exception{
  synchronized(CACHE){
   Entry e=CACHE.get(ch.id);if(!fresh&&e!=null&&SystemClock.elapsedRealtime()-e.at<120000)return e.posts;
  }
  if(!FollowStore.valid(ch.id))throw new IOException("Invalid channel ID");
  HttpURLConnection c=(HttpURLConnection)new URL("https://www.youtube.com/feeds/videos.xml?channel_id="+ch.id).openConnection();
  c.setConnectTimeout(6500);c.setReadTimeout(6500);c.setInstanceFollowRedirects(false);
  c.setRequestProperty("User-Agent","Mozilla/5.0");c.setRequestProperty("Accept","application/atom+xml, text/xml;q=0.9");
  List<Post> out;
  try{
   if(c.getResponseCode()!=200)throw new IOException("Public upload feed unavailable");
   try(InputStream in=c.getInputStream()){out=parse(in,ch);}
  }finally{c.disconnect();}
  synchronized(CACHE){
   if(CACHE.size()>=64&&!CACHE.containsKey(ch.id))CACHE.remove(CACHE.keySet().iterator().next());
   CACHE.put(ch.id,new Entry(SystemClock.elapsedRealtime(),out));
  }
  return out;
 }
 static List<Post> parse(InputStream stream,FollowStore.Channel ch)throws Exception{
  XmlPullParserFactory factory=XmlPullParserFactory.newInstance();factory.setNamespaceAware(true);
  XmlPullParser parser=factory.newPullParser();parser.setInput(stream,"UTF-8");
  List<Post> list=new ArrayList<>();
  String id="",title="",owner="";long published=0;boolean shorts=false;int depth=0;
  for(int event=parser.getEventType();event!=XmlPullParser.END_DOCUMENT;event=parser.next()){
   if(event==XmlPullParser.START_TAG){
    String n=parser.getName();
    if("entry".equals(n)){depth=parser.getDepth();id="";title="";owner="";published=0;shorts=false;continue;}
    if(depth==0||parser.getDepth()!=depth+1)continue;
    switch(n){
     case "videoId":id=parser.nextText();break;
     case "channelId":owner=parser.nextText();break;
     case "title":title=parser.nextText();break;
     case "published":
      try{published=OffsetDateTime.parse(parser.nextText()).toInstant().toEpochMilli();}catch(Exception ignored){}
      break;
     case "link":
      String link=parser.getAttributeValue(null,"href");
      if(link!=null&&link.startsWith("https://www.youtube.com/shorts/"))shorts=true;
      break;
    }
   }else if(event==XmlPullParser.END_TAG&&"entry".equals(parser.getName())&&parser.getDepth()==depth){
    if(ch.id.equals(owner)&&id.matches("[A-Za-z0-9_-]{11}")&&!title.isEmpty()&&published>0)
     list.add(new Post(id,title,ch.name,published,shorts));
    depth=0;if(list.size()>=20)break;
   }
  }
  list.sort(Comparator.comparingLong((Post x)->x.published).reversed());return list;
 }
}
