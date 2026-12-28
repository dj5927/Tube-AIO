package com.tubeaio.personal;

import org.json.*;
import java.net.URI;
import java.util.*;

/** NewPipe subscriptions-only export. No URL fetching or full app database import. */
final class NewPipeSubscriptions {
 static final int MAX_ROWS=10000;
 record Entry(String id,String name){}
 record Preview(List<Entry> candidates,int duplicates,int otherServices,int invalid,int remaining){
  Preview{candidates=List.copyOf(candidates);}
 }
 record Parsed(List<Entry> entries,int duplicates,int otherServices,int invalid){
  Parsed{entries=List.copyOf(entries);}
  Preview preview(List<FollowStore.Channel> existing){
   Set<String> ids=new HashSet<>();for(var ch:existing)ids.add(ch.id);
   List<Entry> candidates=new ArrayList<>();int skipped=duplicates;
   for(var e:entries)if(ids.contains(e.id()))skipped++;else candidates.add(e);
   return new Preview(candidates,skipped,otherServices,invalid,Math.max(0,FollowStore.MAX_CHANNELS-existing.size()));
  }
 }
 private NewPipeSubscriptions(){}
 static Parsed decode(byte[] bytes)throws JSONException{
  JSONObject root=UserDataBackup.parseObject(bytes);
  // Tube-AIO full backup must remain on the separate restore path.
  if(root.has("format")||!root.has("subscriptions"))throw new JSONException("NewPipe subscriptions");
  JSONArray rows=root.getJSONArray("subscriptions");if(rows.length()>MAX_ROWS)throw new JSONException("size");
  Map<String,Entry> entries=new LinkedHashMap<>();int duplicates=0,other=0,invalid=0;
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.optJSONObject(i);if(row==null){invalid++;continue;}
   Object service=row.opt("service_id");
   if(!(service instanceof Number n)||n.doubleValue()!=n.intValue()||n.intValue()<0){invalid++;continue;}
   if(n.intValue()!=0){other++;continue;}
   Object url=row.opt("url");String id=url instanceof String s?channelId(s):"";
   if(id.isEmpty()){invalid++;continue;}
   Object raw=row.opt("name");String name=raw instanceof String s?s.replaceAll("[\\p{Cntrl}]"," ").strip():"";
   if(name.length()>2048){invalid++;continue;}
   if(name.isEmpty())name=id;
   if(entries.putIfAbsent(id,new Entry(id,name))!=null)duplicates++;
  }
  return new Parsed(new ArrayList<>(entries.values()),duplicates,other,invalid);
 }
 static String channelId(String url){
  if(url.length()>4096)return "";
  try{
   URI u=URI.create(url.strip());String host=u.getHost(),scheme=u.getScheme(),path=u.getRawPath();
   if(host==null||scheme==null||path==null||u.getUserInfo()!=null||u.getPort()!=-1)return "";
   if(!"https".equalsIgnoreCase(scheme)&&!"http".equalsIgnoreCase(scheme))return "";
   if(!Set.of("www.youtube.com","youtube.com","m.youtube.com","music.youtube.com").contains(host.toLowerCase(Locale.ROOT)))return "";
   if(!path.matches("/channel/UC[A-Za-z0-9_-]{22}/?"))return "";
   return path.substring(9,33);
  }catch(IllegalArgumentException e){return "";}
 }
}
