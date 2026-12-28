package com.tubeaio.personal;

import android.app.Activity;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Export only app-owned preferences. Never include accounts, tokens, stream URLs or downloads. */
final class UserDataBackup {
 static final int MAX_BYTES=16*1024*1024;
 static final String[] SIGNALS={InterestProfile.SEARCH,InterestProfile.WATCH,InterestProfile.MUSIC_SEARCH,
  InterestProfile.MUSIC_ARTIST,InterestProfile.MUSIC_TRACK,InterestProfile.MUSIC_GENRE};
 private UserDataBackup(){}
 record Backup(JSONObject data) {
  int channels() throws JSONException {return data.getJSONArray("subscriptions").length();}
  int albums() throws JSONException {return data.getJSONArray("albums").length();}
  int tracks() throws JSONException {int n=0;JSONArray a=data.getJSONArray("albums");for(int i=0;i<a.length();i++)n+=a.getJSONObject(i).getJSONArray("tracks").length();return n;}
  boolean personalized() throws JSONException {return data.getJSONObject("recommendation").getBoolean("enabled");}
  byte[] bytes(){return data.toString().getBytes(StandardCharsets.UTF_8);}
 }
 static byte[] read(InputStream in,int max)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];
  for(int n;(n=in.read(buf))!=-1;){if(out.size()+n>max)throw new IOException("size");out.write(buf,0,n);}
  return out.toByteArray();
 }
 static Backup capture(Activity a)throws Exception{
  SharedPreferences p=a.getPreferences(0);
  JSONObject signals=new JSONObject().put("enabled",InterestProfile.enabled(p));
  for(String k:SIGNALS)signals.put(k,new JSONArray(p.getString(k,"[]")));
  signals.put("recent",new JSONArray(p.getString(InterestProfile.RECENT,"[]")));
  signals.put("history",new JSONArray(p.getString("history","[]")));
  JSONArray channels=new JSONArray(),alerts=new JSONArray();
  synchronized(FollowStore.class){
   for(var c:FollowStore.all(a))channels.put(new JSONObject().put("id",c.id).put("name",c.name).put("avatar",c.avatar).put("added",c.added).put("seen",c.seen));
   for(String id:FollowStore.selectedIds(a))alerts.put(id);
  }
  JSONObject raw=new JSONObject().put("format","tube-aio-user-data").put("version",1).put("recommendation",signals)
   .put("subscriptions",channels).put("alerts",alerts).put("albums",new JSONArray(MusicAlbums.encode(MusicAlbums.all(a))));
  return decode(raw.toString().getBytes(StandardCharsets.UTF_8));
 }
 private static String str(JSONObject o,String k,int max)throws JSONException{
  Object v=o.opt(k);if(v==null||v==JSONObject.NULL)return "";if(!(v instanceof String s)||s.length()>max)throw new JSONException(k);return s;
 }
 private static long number(JSONObject o,String k,long min,long max)throws JSONException{
  Object v=o.get(k);if(!(v instanceof Number n))throw new JSONException(k);long x=n.longValue();if(n.doubleValue()!=x||x<min||x>max)throw new JSONException(k);return x;
 }
 private static JSONArray arr(JSONObject o,String k,int max)throws JSONException{
  JSONArray a=o.getJSONArray(k);if(a.length()>max)throw new JSONException(k);return a;
 }
 private static boolean bool(JSONObject o,String k)throws JSONException{Object r=o.get(k);if(!(r instanceof Boolean))throw new JSONException(k);return (Boolean)r;}
 private static String photo(String s){
  if(s.isEmpty())return s;
  try{URI u=URI.create(s);String h=u.getHost();if("https".equalsIgnoreCase(u.getScheme())&&u.getUserInfo()==null&&u.getPort()==-1&&h!=null&&
   (h.equals("i.ytimg.com")||h.endsWith(".ytimg.com")||h.equals("yt3.ggpht.com")||h.endsWith(".googleusercontent.com")))return s;}catch(Exception ignored){}
  return "";
 }
 static JSONObject parseObject(byte[] bytes)throws JSONException{
  if(bytes.length==0||bytes.length>MAX_BYTES)throw new JSONException("size");
    String text;
  try{text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();}
  catch(java.nio.charset.CharacterCodingException e){throw new JSONException("UTF-8");}
  // Bound nesting before invoking the recursive Android JSON parser.
  int depth=0;boolean quoted=false,escaped=false;
  for(int i=0;i<text.length();i++){
   char ch=text.charAt(i);
   if(quoted){if(escaped)escaped=false;else if(ch=='\\')escaped=true;else if(ch=='"')quoted=false;}
   else if(ch=='"')quoted=true;
   else if(ch=='{'||ch=='['){if(++depth>24)throw new JSONException("depth");}
   else if(ch=='}'||ch==']'){if(--depth<0)throw new JSONException("depth");}
  }
  if(quoted||depth!=0)throw new JSONException("syntax");
  JSONTokener tokener=new JSONTokener(text);Object object=tokener.nextValue();
  if(!(object instanceof JSONObject root)||tokener.nextClean()!=0)throw new JSONException("syntax");
  return root;
 }
 static Backup decode(byte[] bytes)throws JSONException{
  JSONObject root=parseObject(bytes);
  if(!"tube-aio-user-data".equals(root.optString("format"))||number(root,"version",1,1)!=1)throw new JSONException("format");
  JSONObject src=root.getJSONObject("recommendation");boolean enabled=bool(src,"enabled");
  JSONObject rec=new JSONObject().put("enabled",enabled);
  for(String k:SIGNALS){
   JSONArray rows=arr(src,k,80),out=new JSONArray();Set<String> seen=new HashSet<>();
   for(int i=0;i<rows.length();i++){
    JSONObject r=rows.getJSONObject(i);String t=FeedRotation.cleanInterest(str(r,"term",128));
    long count=number(r,"count",1,100),time=number(r,"time",0,Long.MAX_VALUE);
    if(!t.isEmpty()&&seen.add(t.toLowerCase(Locale.ROOT))&&enabled)out.put(new JSONObject().put("term",t).put("count",count).put("time",time));
   }rec.put(k,out);
  }
  JSONArray recent=arr(src,"recent",1000),valid=new JSONArray();Set<String> seen=new HashSet<>();
  for(int i=0;i<recent.length();i++){Object v=recent.get(i);if(!(v instanceof String id)||!MusicAlbums.validId(id))throw new JSONException("recent");if(seen.add(id)&&enabled)valid.put(id);}
  rec.put("recent",valid);
  JSONArray history=arr(src,"history",40),hist=new JSONArray();seen.clear();
  for(int i=0;i<history.length();i++){
   JSONObject h=history.getJSONObject(i);String url=str(h,"url",4096),id=FeedRotation.publicId(url);
   if(!MusicAlbums.validId(id))continue;
   if(!seen.add(id))continue;
   boolean audio=bool(h,"audio"),shorts=h.has("short")&&bool(h,"short");
   JSONObject z=new JSONObject().put("url",audio?"https://music.youtube.com/watch?v="+id:shorts?"https://www.youtube.com/shorts/"+id:"https://www.youtube.com/watch?v="+id)
    .put("name",str(h,"name",2048)).put("by",str(h,"by",2048)).put("thumb",photo(str(h,"thumb",4096))).put("audio",audio);
   if(h.has("short"))z.put("short",shorts);hist.put(z);
  }rec.put("history",hist);
  JSONArray channels=arr(root,"subscriptions",FollowStore.MAX_CHANNELS),subs=new JSONArray();Set<String> channelIds=new HashSet<>();
  for(int i=0;i<channels.length();i++){
   JSONObject c=channels.getJSONObject(i);String id=str(c,"id",24);
   if(!FollowStore.valid(id)||!channelIds.add(id))throw new JSONException("channel");
   subs.put(new JSONObject().put("id",id).put("name",str(c,"name",2048)).put("avatar",photo(str(c,"avatar",4096)))
    .put("added",number(c,"added",0,Long.MAX_VALUE)).put("seen",number(c,"seen",0,Long.MAX_VALUE)));
  }
  JSONArray alerts=arr(root,"alerts",FollowStore.MAX_CHANNELS),alert=new JSONArray();seen.clear();
  for(int i=0;i<alerts.length();i++){String id=alerts.getString(i);if(!channelIds.contains(id))throw new JSONException("alerts");if(seen.add(id))alert.put(id);}
  JSONArray albums=arr(root,"albums",500),library=new JSONArray();Set<String> albumIds=new HashSet<>(),names=new HashSet<>();
  int count=0;
  for(int i=0;i<albums.length();i++){
   JSONObject a=albums.getJSONObject(i);String id=str(a,"id",80),name=MusicAlbums.cleanName(str(a,"name",80));
   if(!id.matches("[A-Za-z0-9_-]{1,80}")||name.isBlank()||!albumIds.add(id)||!names.add(name.toLowerCase(Locale.ROOT)))throw new JSONException("album");
   JSONArray tracks=arr(a,"tracks",10000),songs=new JSONArray();seen.clear();
   for(int j=0;j<tracks.length();j++){
    if(++count>15000)throw new JSONException("tracks");
    JSONObject t=tracks.getJSONObject(j);String tid=str(t,"id",11);
    if(!MusicAlbums.validId(tid)||!seen.add(tid))throw new JSONException("track");
    songs.put(new JSONObject().put("id",tid).put("title",str(t,"title",2048)).put("artist",str(t,"artist",2048)).put("art",photo(str(t,"art",4096))).put("seconds",number(t,"seconds",-1,Long.MAX_VALUE)));
   }library.put(new JSONObject().put("id",id).put("name",name).put("tracks",songs));
  }
  return new Backup(new JSONObject().put("format","tube-aio-user-data").put("version",1).put("recommendation",rec).put("subscriptions",subs).put("alerts",alert).put("albums",library));
 }
 /** Explicit replace; snapshot existing values and roll back on a write error. */
 static void restore(Activity a,Backup backup)throws Exception{
  synchronized(FollowStore.class){synchronized(MusicAlbums.class){
   SharedPreferences p=a.getPreferences(0),f=a.getSharedPreferences("local_follows",0),m=a.getSharedPreferences(MusicAlbums.PREF,0);
   ArrayList<String> keys=new ArrayList<>(Arrays.asList(SIGNALS));keys.addAll(List.of(InterestProfile.CONSENT,InterestProfile.RECENT,"history","local_interests"));
   List<String> fk=List.of("channels","alert_channels","alerts"),mk=List.of(MusicAlbums.KEY);
   Map<String,?> oldP=p.getAll(),oldF=f.getAll(),oldM=m.getAll();
   JSONObject d=backup.data(),r=d.getJSONObject("recommendation");
   SharedPreferences.Editor pe=p.edit().putBoolean(InterestProfile.CONSENT,r.getBoolean("enabled")).remove("local_interests");
   for(String k:SIGNALS)pe.putString(k,r.getJSONArray(k).toString());
   pe.putString(InterestProfile.RECENT,r.getJSONArray("recent").toString()).putString("history",r.getJSONArray("history").toString());
   Set<String> alerts=new HashSet<>();JSONArray ar=d.getJSONArray("alerts");for(int i=0;i<ar.length();i++)alerts.add(ar.getString(i));
   // Alert delivery consent belongs to the receiving phone, not the backup.
   alerts.retainAll(FollowStore.selectedIds(a));
   SharedPreferences.Editor fe=f.edit().putString("channels",d.getJSONArray("subscriptions").toString()).putStringSet("alert_channels",alerts).remove("alerts");
   SharedPreferences.Editor me=m.edit().putString(MusicAlbums.KEY,d.getJSONArray("albums").toString());
   if(!(pe.commit()&&fe.commit()&&me.commit())){
    restoreKeys(p,oldP,keys);restoreKeys(f,oldF,fk);restoreKeys(m,oldM,mk);throw new IOException("restore");
   }
  }}
 }
 @SuppressWarnings("unchecked") private static void restoreKeys(SharedPreferences p,Map<String,?> old,List<String> keys){
  SharedPreferences.Editor e=p.edit();for(String k:keys){Object v=old.get(k);if(v==null)e.remove(k);else if(v instanceof String s)e.putString(k,s);else if(v instanceof Boolean b)e.putBoolean(k,b);else if(v instanceof Set<?> s)e.putStringSet(k,(Set<String>)s);}e.commit();
 }
}
