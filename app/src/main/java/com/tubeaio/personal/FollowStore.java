package com.tubeaio.personal;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

final class FollowStore {
 static final int MAX_CHANNELS=5000;
 private static String cachedRaw; private static List<Channel> cached=Collections.emptyList(); private static Map<String,Channel> byId=Collections.emptyMap(),byName=Collections.emptyMap();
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
 private static void load(Context c){
  String raw=prefs(c).getString("channels","[]");
  if(Objects.equals(raw,cachedRaw))return;
  List<Channel> out=new ArrayList<>();
  try{
   JSONArray a=new JSONArray(raw);
   for(int i=0;i<a.length();i++){
    JSONObject j=a.optJSONObject(i);if(j==null)continue;
    String id=j.optString("id");
    if(valid(id))out.add(new Channel(id,j.optString("name",UiText.t(R.string.ui_channel)),j.optString("avatar"),j.optLong("added"),j.optLong("seen")));
   }
  }catch(JSONException ignored){}
    cachedRaw=raw;cached=List.copyOf(out);Map<String,Channel> index=new HashMap<>(),names=new HashMap<>();
  for(Channel row:out){index.putIfAbsent(row.id,row);names.putIfAbsent(row.name,row);}
  byId=Collections.unmodifiableMap(index);byName=Collections.unmodifiableMap(names);
 }
 static synchronized List<Channel> all(Context c){load(c);return new ArrayList<>(cached);}
 static synchronized boolean has(Context c,String id){load(c);return byId.containsKey(id);}
 static synchronized Channel findByName(Context c,String name){load(c);return byName.get(name);}
 static synchronized boolean isCurrent(Context c,Channel checked){
  if(!selectedIds(c).contains(checked.id))return false;
  load(c);Channel ch=byId.get(checked.id);return ch!=null&&ch.added==checked.added&&ch.seen==checked.seen;
 }
 static synchronized boolean add(Context c,String id,String name,String avatar){
  selectedIds(c);
  List<Channel> list=all(c);if(!valid(id)||list.size()>=MAX_CHANNELS||has(c,id))return false;
  long now=System.currentTimeMillis();list.add(new Channel(id,name,avatar,now,now));save(c,list);return true;
 }
 static synchronized void remove(Context c,String id){removeAll(c,Set.of(id));}
 static synchronized void removeAll(Context c,Set<String> ids){
  Set<String> selected=selectedIds(c);
  List<Channel> list=all(c);Set<String> removed=new HashSet<>();
  list.removeIf(ch->{if(!ids.contains(ch.id))return false;removed.add(ch.id);return true;});
  if(removed.isEmpty())return;
  selected.removeAll(removed);
  // Update channels and notification preferences in one write, so alert jobs
  // cannot retain a removed channel in a half-updated store.
  prefs(c).edit().putString("channels",encode(list)).putStringSet("alert_channels",selected).apply();
  android.app.NotificationManager manager=c.getSystemService(android.app.NotificationManager.class);
  if(manager!=null)for(String id:removed)manager.cancel("follow_"+id,1);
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
 static synchronized int importSubscriptions(Context c,List<NewPipeSubscriptions.Entry> chosen)throws java.io.IOException{
  List<Channel> list=all(c);Set<String> ids=new HashSet<>();for(Channel ch:list)ids.add(ch.id);
  List<Channel> additions=new ArrayList<>();long now=System.currentTimeMillis();
  for(var row:chosen){
   if(!valid(row.id())||row.name()==null||row.name().isBlank()||row.name().length()>2048)throw new java.io.IOException("channel");
   if(ids.add(row.id()))additions.add(new Channel(row.id(),row.name(),"",now,now));
  }
  if(list.size()+additions.size()>MAX_CHANNELS)throw new java.io.IOException("capacity");
  if(additions.isEmpty())return 0;
  // Migrate legacy alert settings using the old list, not the newly added channels.
  selectedIds(c);SharedPreferences p=prefs(c);String previous=p.getString("channels",null);
  list.addAll(additions);
  if(!p.edit().putString("channels",encode(list)).commit()){
   SharedPreferences.Editor e=p.edit();if(previous==null)e.remove("channels");else e.putString("channels",previous);e.commit();
   throw new java.io.IOException("save");
  }return additions.size();
 }
 private static String encode(List<Channel> list){
  JSONArray a=new JSONArray();
  for(Channel ch:list)try{a.put(new JSONObject().put("id",ch.id).put("name",ch.name)
      .put("avatar",ch.avatar).put("added",ch.added).put("seen",ch.seen));}catch(JSONException ignored){}
  return a.toString();
 }
 private static void save(Context c,List<Channel> list){prefs(c).edit().putString("channels",encode(list)).apply();
 }
 static synchronized Set<String> selectedIds(Context c){
  SharedPreferences p=prefs(c);
  load(c);Set<String> valid=byId.keySet();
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
