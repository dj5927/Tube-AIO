package com.tubeaio.personal;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

final class FollowStore {
 private FollowStore(){}
 static final class Channel{
  final String id,name,avatar;final long added,seen;
  Channel(String id,String name,String avatar,long added,long seen){
   this.id=id;this.name=name;this.avatar=avatar;this.added=added;this.seen=seen;
  }
  String url(){return "https://www.youtube.com/channel/"+id;}
 }
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("local_follows",Context.MODE_PRIVATE);}
 static boolean valid(String id){return id!=null&&id.matches("UC[A-Za-z0-9_-]{22}");}
 static synchronized List<Channel> all(Context c){
  List<Channel> out=new ArrayList<>();
  try{
   JSONArray a=new JSONArray(prefs(c).getString("channels","[]"));
   for(int i=0;i<a.length();i++){
    JSONObject j=a.optJSONObject(i);if(j==null)continue;
    String id=j.optString("id");
    if(valid(id))out.add(new Channel(id,j.optString("name",UiText.t(R.string.ui_channel)),j.optString("avatar"),j.optLong("added"),j.optLong("seen")));
   }
  }catch(JSONException ignored){}
  return out;
 }
 static synchronized boolean has(Context c,String id){for(Channel row:all(c))if(row.id.equals(id))return true;return false;}
 static synchronized boolean isCurrent(Context c,Channel checked){
  if(!selectedIds(c).contains(checked.id))return false;
  for(Channel ch:all(c))if(ch.id.equals(checked.id)&&ch.added==checked.added&&ch.seen==checked.seen)return true;
  return false;
 }
 static synchronized boolean add(Context c,String id,String name,String avatar){
  selectedIds(c);
  List<Channel> list=all(c);if(!valid(id)||list.size()>=50||has(c,id))return false;
  long now=System.currentTimeMillis();list.add(new Channel(id,name,avatar,now,now));save(c,list);return true;
 }
 static synchronized void remove(Context c,String id){
  Set<String> selected=selectedIds(c);
  List<Channel> list=all(c);if(list.removeIf(ch->ch.id.equals(id))){
   selected.remove(id);save(c,list);prefs(c).edit().putStringSet("alert_channels",selected).apply();
   c.getSystemService(android.app.NotificationManager.class).cancel("follow_"+id,1);
  }
 }
 static synchronized boolean record(Context c,Channel checked,long last){
  List<Channel> list=all(c);
  for(int i=0;i<list.size();i++){
   Channel ch=list.get(i);
   if(ch.id.equals(checked.id)&&ch.added==checked.added&&last>ch.seen){
    list.set(i,new Channel(ch.id,ch.name,ch.avatar,ch.added,last));save(c,list);return true;
   }
  }
  return false;
 }
 private static void save(Context c,List<Channel> list){
  JSONArray a=new JSONArray();
  for(Channel ch:list)try{a.put(new JSONObject().put("id",ch.id).put("name",ch.name)
      .put("avatar",ch.avatar).put("added",ch.added).put("seen",ch.seen));}catch(JSONException ignored){}
  prefs(c).edit().putString("channels",a.toString()).apply();
 }
 static synchronized Set<String> selectedIds(Context c){
  SharedPreferences p=prefs(c);
  Set<String> valid=new HashSet<>();for(Channel ch:all(c))valid.add(ch.id);
  if(!p.contains("alert_channels")){
   Set<String> migrated=p.getBoolean("alerts",false)?new HashSet<>(valid):new HashSet<>();
   p.edit().putStringSet("alert_channels",migrated).remove("alerts").apply();
   return migrated;
  }
  Set<String> chosen=new HashSet<>(p.getStringSet("alert_channels",Collections.emptySet()));
  chosen.retainAll(valid);return chosen;
 }
 static synchronized List<Channel> alertChannels(Context c){
  Set<String> chosen=selectedIds(c);List<Channel> list=all(c);
  list.removeIf(ch->!chosen.contains(ch.id));return list;
 }
 static synchronized boolean alerts(Context c){return !selectedIds(c).isEmpty();}
 static synchronized void setAlertChannels(Context c,Set<String> requested){
  Set<String> old=selectedIds(c),chosen=new HashSet<>();
  List<Channel> list=all(c);long now=System.currentTimeMillis();
  for(int i=0;i<list.size();i++){
   Channel ch=list.get(i);if(!requested.contains(ch.id))continue;
   chosen.add(ch.id);
   if(!old.contains(ch.id))list.set(i,new Channel(ch.id,ch.name,ch.avatar,ch.added,Math.max(now,ch.seen)));
  }
  save(c,list);prefs(c).edit().putStringSet("alert_channels",chosen).remove("alerts").apply();
  android.app.NotificationManager manager=c.getSystemService(android.app.NotificationManager.class);
  for(String id:old)if(!chosen.contains(id))manager.cancel("follow_"+id,1);
 }
}
