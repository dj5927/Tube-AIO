package com.tubeaio.personal;

import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** Local frequency/recency signals, never transmitted as an account profile. */
final class InterestProfile {
 static final String SEARCH="recommend_search_v2",WATCH="recommend_watch_v2";
 static final String MUSIC_SEARCH="recommend_music_search_v1",MUSIC_ARTIST="recommend_music_artist_v1",MUSIC_TRACK="recommend_music_track_v1",MUSIC_GENRE="recommend_music_genre_v1";
 static final String CONSENT="recommend_consent_v1",RECENT="recommend_recent_ids";
 static boolean enabled(SharedPreferences p){return p.getBoolean(CONSENT,false);}
 static boolean decided(SharedPreferences p){return p.contains(CONSENT);}
 static void setEnabled(SharedPreferences p,boolean on){
  var e=p.edit().putBoolean(CONSENT,on);
  if(!on)for(String k:new String[]{SEARCH,WATCH,MUSIC_SEARCH,MUSIC_ARTIST,MUSIC_TRACK,MUSIC_GENRE,RECENT,"local_interests"})e.remove(k);
  e.apply();
 }
 static Set<String> recentIds(SharedPreferences p){
  Set<String> ids=new HashSet<>();
  try{JSONArray a=new JSONArray(p.getString("history","[]"));for(int i=0;i<a.length();i++){JSONObject row=a.optJSONObject(i);if(row!=null){String id=FeedRotation.publicId(row.optString("url"));if(!id.isEmpty())ids.add(id);}}}catch(JSONException ignored){}
  if(enabled(p))try{JSONArray a=new JSONArray(p.getString(RECENT,"[]"));for(int i=0;i<a.length();i++)ids.add(a.optString(i));}catch(JSONException ignored){}
  return ids;
 }
 static void rememberId(SharedPreferences p,String id){
  if(!enabled(p)||!id.matches("[A-Za-z0-9_-]{11}"))return;
  JSONArray next=new JSONArray().put(id);
  try{JSONArray old=new JSONArray(p.getString(RECENT,"[]"));for(int i=0;i<old.length()&&next.length()<1000;i++){String x=old.optString(i);if(!id.equals(x)&&x.matches("[A-Za-z0-9_-]{11}"))next.put(x);}}catch(JSONException ignored){}
  p.edit().putString(RECENT,next.toString()).apply();
 }
 private InterestProfile(){}
 private record Entry(String term,int count,long time){}
 private static List<Entry> read(SharedPreferences p,String key){
  List<Entry> rows=new ArrayList<>();
  try{
   JSONArray data=new JSONArray(p.getString(key,"[]"));
   for(int i=0;i<Math.min(80,data.length());i++){
    JSONObject o=data.optJSONObject(i);if(o==null)continue;
    String term=FeedRotation.cleanInterest(o.optString("term"));
    if(!term.isEmpty())rows.add(new Entry(term,Math.max(1,Math.min(100,o.optInt("count",1))),o.optLong("time",0)));
   }
  }catch(JSONException ignored){}
  return rows;
 }
 static void note(SharedPreferences p,String key,Collection<String> raw){
  note(p,key,raw,1);
 }
 static void note(SharedPreferences p,String key,Collection<String> raw,int weight){
  if(!enabled(p)||weight<=0)return;
  List<Entry> rows=read(p,key);long now=System.currentTimeMillis();
  LinkedHashSet<String> terms=new LinkedHashSet<>();
  for(String value:raw){String term=FeedRotation.cleanInterest(value);if(!term.isEmpty())terms.add(term);}
  for(String term:terms){
   int count=0;
   for(Iterator<Entry> it=rows.iterator();it.hasNext();){Entry e=it.next();if(term.equalsIgnoreCase(e.term())){count=e.count();it.remove();break;}}
   rows.add(new Entry(term,Math.min(100,count+weight),now));
  }
  rows.sort(Comparator.comparingDouble((Entry e)->score(e,now)).reversed());
  JSONArray data=new JSONArray();
  for(int i=0;i<Math.min(60,rows.size());i++)try{
   Entry e=rows.get(i);data.put(new JSONObject().put("term",e.term()).put("count",e.count()).put("time",e.time()));
  }catch(JSONException ignored){}
  p.edit().putString(key,data.toString()).apply();
 }
 private static double score(Entry e,long now){
  double days=Math.max(0,now-e.time())/86400000.0;
  return Math.log1p(e.count())*3/(1+days/14)+4/(1+days/3);
 }
 static List<String> ranked(SharedPreferences p,String key){
  if(!enabled(p))return new ArrayList<>();
  List<Entry> rows=read(p,key);long now=System.currentTimeMillis();
  rows.sort(Comparator.comparingDouble((Entry e)->score(e,now)).reversed());
  List<String> result=new ArrayList<>();for(Entry e:rows)result.add(e.term());return result;
 }
}
