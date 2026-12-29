package com.tubeaio.personal;

import android.content.Context;
import org.json.*;
import java.util.*;

/** Local album library. Only video identifiers and display metadata are stored. */
final class MusicAlbums {
 static final String PREF="music_albums", KEY="albums_v1";
 record Track(String id,String title,String artist,String art,long seconds) {
  Track {if(!validId(id))throw new IllegalArgumentException("video ID");title=Objects.toString(title,"");artist=Objects.toString(artist,"");art=Objects.toString(art,"");}
  String url(){return "https://music.youtube.com/watch?v="+id;}
 }
 record Album(String id,String name,List<Track> tracks) {
  Album {tracks=List.copyOf(tracks);}
 }
 private MusicAlbums(){}
 static boolean validId(String id){return id!=null&&id.matches("[A-Za-z0-9_-]{11}");}
 static String cleanName(String name){if(name==null)return "";String n=name.strip();return n.length()>80?n.substring(0,80):n;}
 static List<Album> decode(String data){
  ArrayList<Album> out=new ArrayList<>();Set<String> seen=new HashSet<>();
  try {
   JSONArray a=new JSONArray(data);
   for(int i=0;i<a.length();i++){
    JSONObject o=a.optJSONObject(i);if(o==null)continue;
    String id=o.optString("id"),name=cleanName(o.optString("name"));
    if(id.isBlank()||name.isBlank()||!seen.add(id))continue;
    ArrayList<Track> t=new ArrayList<>();Set<String> ids=new HashSet<>();JSONArray rows=o.optJSONArray("tracks");
    if(rows!=null)for(int j=0;j<rows.length();j++){
     JSONObject r=rows.optJSONObject(j);if(r==null)continue;String key=r.optString("id");
     if(validId(key)&&ids.add(key))t.add(new Track(key,r.optString("title"),r.optString("artist"),r.optString("art"),r.optLong("seconds",-1)));
    }
    out.add(new Album(id,name,t));
   }
  }catch(JSONException ignored){}
  return out;
 }
 static String encode(List<Album> list){
  JSONArray a=new JSONArray();
  try{for(Album x:list){
   JSONArray t=new JSONArray();
   for(Track r:x.tracks())t.put(new JSONObject().put("id",r.id()).put("title",r.title()).put("artist",r.artist()).put("art",r.art()).put("seconds",r.seconds()));
   a.put(new JSONObject().put("id",x.id()).put("name",x.name()).put("tracks",t));
  }}catch(JSONException e){throw new IllegalStateException(e);}
  return a.toString();
 }
 static synchronized List<Album> all(Context c){return decode(c.getSharedPreferences(PREF,0).getString(KEY,"[]"));}
 private static void save(Context c,List<Album> list){c.getSharedPreferences(PREF,0).edit().putString(KEY,encode(list)).apply();}
 static Album find(Context c,String id){for(Album a:all(c))if(a.id().equals(id))return a;return null;}
 static boolean nameAvailable(List<Album> list,String name,String except){
  if(name.isBlank())return false;for(Album a:list)if(!a.id().equals(except)&&a.name().equalsIgnoreCase(name))return false;return true;
 }
 static synchronized Album create(Context c,String name,Track first){
  List<Album> list=all(c);name=cleanName(name);if(!nameAvailable(list,name,null))return null;
  Album a=new Album(UUID.randomUUID().toString(),name,first==null?List.of():List.of(first));list.add(a);save(c,list);return a;
 }
 static synchronized boolean rename(Context c,String id,String name){
  List<Album> list=all(c);name=cleanName(name);if(!nameAvailable(list,name,id))return false;
  for(int i=0;i<list.size();i++){Album a=list.get(i);if(a.id().equals(id)){list.set(i,new Album(id,name,a.tracks()));save(c,list);return true;}}return false;
 }
 static synchronized boolean add(Context c,String album,Track track){
  if(track==null)return false;
  List<Album> list=all(c);
  for(int i=0;i<list.size();i++){Album a=list.get(i);if(!a.id().equals(album))continue;
   List<Track> songs=new ArrayList<>(a.tracks());for(Track t:songs)if(t.id().equals(track.id()))return false;
   songs.add(track);list.set(i,new Album(a.id(),a.name(),songs));save(c,list);return true;}
  return false;
 }
 static synchronized void remove(Context c,String album,String id){removeAll(c,album,Set.of(id));}
 static synchronized void delete(Context c,String album){deleteAll(c,Set.of(album));}
 static synchronized void deleteAll(Context c,Set<String> ids){
  List<Album> list=all(c),kept=LibraryOrder.delete(list,ids,Album::id);
  if(!list.equals(kept))save(c,kept);
 }
 static synchronized void removeAll(Context c,String album,Set<String> ids){
  List<Album> list=all(c);
  for(int i=0;i<list.size();i++){
   Album a=list.get(i);if(!a.id().equals(album))continue;
   List<Track> kept=LibraryOrder.delete(a.tracks(),ids,Track::id);
   if(!a.tracks().equals(kept)){list.set(i,new Album(a.id(),a.name(),kept));save(c,list);}return;
  }
 }
 static synchronized void reorder(Context c,List<String> ids){
  List<Album> list=all(c),ordered=LibraryOrder.reorder(list,ids,Album::id);
  if(!list.equals(ordered))save(c,ordered);
 }
 /** Move atomically, retaining source order and not duplicating existing tracks. */
 static synchronized boolean moveTracks(Context c,String source,String destination,Set<String> ids){
  if(source==null||destination==null||source.equals(destination)||ids.isEmpty())return false;
  List<Album> list=all(c);int src=-1,dst=-1;
  for(int i=0;i<list.size();i++){if(list.get(i).id().equals(source))src=i;if(list.get(i).id().equals(destination))dst=i;}
  if(src<0||dst<0)return false;
  Album s=list.get(src),d=list.get(dst);List<Track> keep=new ArrayList<>(),next=new ArrayList<>(d.tracks());
  Set<String> existing=new HashSet<>();for(Track t:next)existing.add(t.id());
  boolean moved=false;
  for(Track t:s.tracks()){if(ids.contains(t.id())){if(existing.add(t.id()))next.add(t);moved=true;}else keep.add(t);}
  if(!moved)return false;
  list.set(src,new Album(s.id(),s.name(),keep));list.set(dst,new Album(d.id(),d.name(),next));save(c,list);return true;
 }
 static synchronized void reorderTracks(Context c,String album,List<String> ids){
  List<Album> list=all(c);
  for(int i=0;i<list.size();i++){
   Album a=list.get(i);if(!a.id().equals(album))continue;
   List<Track> ordered=LibraryOrder.reorder(a.tracks(),ids,Track::id);
   if(!a.tracks().equals(ordered)){list.set(i,new Album(a.id(),a.name(),ordered));save(c,list);}return;
  }
 }
 static List<Track> order(Album a,boolean shuffle,Random random){
  List<Track> selected=new ArrayList<>(a.tracks());if(shuffle)Collections.shuffle(selected,random);return selected;
 }
}