package com.tubeaio.personal;

import com.grack.nanojson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class HypeChart {
 private static final String BASE="https://www.youtube.com";
 private static final String FEED=BASE+"/feed/hype";
 private static final int MAX_CHARS=4_000_000;
 private static final Pattern INITIAL=Pattern.compile("\\bytInitialData\\s*=\\s*(?=\\{)");
 private static final Pattern DIGITS=Pattern.compile("[0-9]{1,3}");
 private static final Pattern DURATION=Pattern.compile("[0-9]{1,3}(?::[0-9]{2}){1,2}");
 private HypeChart(){}
 static final class Row{
  final int rank; final String id,title,channel,duration;
  Row(int rank,String id,String title,String channel,String duration){this.rank=rank;this.id=id;this.title=title;this.channel=channel;this.duration=duration;}
  String url(){return BASE+"/watch?v="+id;}
  String art(){return "https://i.ytimg.com/vi/"+id+"/mqdefault.jpg";}
 }
 static final class Listing{
  final String name;final List<Row> rows;
  Listing(String name,List<Row> rows){this.name=name;this.rows=rows;}
 }
 static String official(Locale locale){return FEED+"?"+ContentLocale.query(locale).substring(1);}
 static Listing load(Locale locale)throws IOException{
  String id=playlistId(fetch(official(locale),locale));
  if(id.isEmpty())throw new IOException("Top 100 is unavailable for this region");
  JsonObject page=fetch(BASE+"/playlist?list="+id+ContentLocale.query(locale),locale);
  List<Row> rows=parsePlaylist(page,id);
  if(rows.isEmpty())throw new IOException("No verified ranks in chart");
  return new Listing(page.getObject("metadata").getObject("playlistMetadataRenderer").getString("title","").trim(),rows);
 }
 static String playlistId(JsonObject json){
  for(Object section:sections(json)){
   if(!(section instanceof JsonObject obj))continue;
   for(Object child:obj.getObject("itemSectionRenderer").getArray("contents")){
    if(!(child instanceof JsonObject item))continue;
    var shelf=item.getObject("shelfRenderer");
    String title=text(shelf.getObject("title"));
    if(!title.matches(".*(?:^|[^0-9])100(?:[^0-9]|$).*"))continue;
    var buttons=shelf.getObject("menu").getObject("menuRenderer").getArray("topLevelButtons");
    for(Object candidate:buttons){
     if(!(candidate instanceof JsonObject button))continue;
     String browse=button.getObject("buttonRenderer").getObject("navigationEndpoint").getObject("browseEndpoint").getString("browseId","");
     if(browse.matches("VLOLH[A-Za-z0-9_-]{5,80}"))return browse.substring(2);
    }
   }
  }
  return "";
 }
 static List<Row> parsePlaylist(JsonObject data,String id){
  if(!id.matches("OLH[A-Za-z0-9_-]{5,80}"))return Collections.emptyList();
  TreeMap<Integer,Row> ranks=new TreeMap<>();
  Set<String> seen=new HashSet<>();
  for(Object section:sections(data)){
   if(!(section instanceof JsonObject part))continue;
   for(Object item:part.getObject("itemSectionRenderer").getArray("contents")){
    if(!(item instanceof JsonObject entry))continue;
    JsonObject lockup=entry.getObject("lockupViewModel");
    var command=lockup.getObject("rendererContext").getObject("commandContext").getObject("onTap")
        .getObject("innertubeCommand").getObject("watchEndpoint");
    String video=lockup.getString("contentId","");
    if(!"LOCKUP_CONTENT_TYPE_VIDEO".equals(lockup.getString("contentType",""))
        ||!video.matches("[A-Za-z0-9_-]{11}")||!id.equals(command.getString("playlistId",""))
        ||!video.equals(command.getString("videoId","")))continue;
    var meta=lockup.getObject("metadata").getObject("lockupMetadataViewModel");
    String title=text(meta.getObject("title"));if(title.isEmpty())continue;
    var parts=meta.getObject("metadata").getObject("contentMetadataViewModel").getArray("metadataRows");
    int index=command.getInt("index",-1);
    int rank=rankBadge(parts);
    if(rank<1&&index>=0&&index<100)rank=index+1; // The endpoint belongs to the verified official chart.
    if(rank<1||rank>100||ranks.containsKey(rank)||!seen.add(video))continue;
    String owner=text(parts.getObject(0).getArray("metadataParts").getObject(0).getObject("text"));
    String duration="";
    var overlays=lockup.getObject("contentImage").getObject("thumbnailViewModel").getArray("overlays");
    for(Object o:overlays)if(o instanceof JsonObject overlay){
     String badge=overlay.getObject("thumbnailBottomOverlayViewModel").getArray("badges").getObject(0)
         .getObject("thumbnailBadgeViewModel").getString("text","");
     if(DURATION.matcher(badge).matches()){duration=badge;break;}
    }
    ranks.put(rank,new Row(rank,video,title,owner,duration));
   }
  }
  return new ArrayList<>(ranks.values());
 }
 private static int rankBadge(JsonArray rows){
  for(Object row:rows)if(row instanceof JsonObject item)
   for(Object b:item.getArray("badges"))if(b instanceof JsonObject wrap){
    var badge=wrap.getObject("badgeViewModel");
    if(!"STAR_SHOOTING".equals(badge.getString("iconName","")))continue;
    Matcher m=DIGITS.matcher(badge.getString("badgeText",""));if(m.find())return Integer.parseInt(m.group());
   }
  return -1;
 }
 private static JsonArray sections(JsonObject json){
  var tabs=json.getObject("contents").getObject("twoColumnBrowseResultsRenderer").getArray("tabs");
  for(Object t:tabs)if(t instanceof JsonObject item){
   var tab=item.getObject("tabRenderer");
   if(tab.getBoolean("selected",false))return tab.getObject("content").getObject("sectionListRenderer").getArray("contents");
  }
  return new JsonArray();
 }
 private static String text(JsonObject value){
  String s=value.getString("content",value.getString("simpleText",""));
  if(!s.isEmpty())return s.trim();
  StringBuilder b=new StringBuilder();
  for(Object part:value.getArray("runs"))if(part instanceof JsonObject piece)b.append(piece.getString("text",""));
  return b.toString().trim();
 }
 static JsonObject initialData(String html)throws IOException{
  Matcher m=INITIAL.matcher(html);
  if(!m.find())throw new IOException("Official chart content unavailable");
  int at=m.end(),depth=0;boolean quoted=false,escape=false;
  for(int i=at;i<html.length();i++){
   char c=html.charAt(i);
   if(quoted){if(escape)escape=false;else if(c=='\\')escape=true;else if(c=='"')quoted=false;}
   else if(c=='"')quoted=true;
   else if(c=='{')depth++;
   else if(c=='}'&&--depth==0){
    try{return JsonParser.object().from(html.substring(at,i+1));}
    catch(JsonParserException e){throw new IOException("Official chart response has changed",e);}
   }
  }
  throw new IOException("Incomplete official chart response");
 }
 private static JsonObject fetch(String url,Locale locale)throws IOException{
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
  c.setInstanceFollowRedirects(false);c.setConnectTimeout(6500);c.setReadTimeout(8000);
  c.setRequestProperty("User-Agent","Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36");
  c.setRequestProperty("Accept-Language",ContentLocale.header(locale));
  try{
   if(c.getResponseCode()!=200)throw new IOException("Chart request failed");
   long start=System.nanoTime();
   try(Reader r=new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8)){
    StringBuilder out=new StringBuilder(160000);
    char[] buf=new char[16384];
    while(out.length()<MAX_CHARS&&System.nanoTime()-start<12_000_000_000L){
     int n=r.read(buf);if(n<0)break;out.append(buf,0,n);
    }
    return initialData(out.toString());
   }
  }finally{c.disconnect();}
 }
}
