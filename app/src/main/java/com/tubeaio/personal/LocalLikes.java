package com.tubeaio.personal;

import android.content.Context;
import org.json.*;

/** Device-local favorites. Never modifies the public YouTube like count. */
final class LocalLikes {
 private static final String STORE="local_liked_videos", KEY="videos";
 private LocalLikes(){}
 static JSONArray read(Context c){
  try{return new JSONArray(c.getSharedPreferences(STORE,0).getString(KEY,"[]"));}
  catch(JSONException e){return new JSONArray();}
 }
 static boolean contains(Context c,String id){
  if(id==null||id.isEmpty())return false;
  JSONArray a=read(c);
  for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&id.equals(o.optString("id")))return true;}
  return false;
 }
 static boolean toggle(Context c,String id,JSONObject video){
  JSONArray old=read(c),next=new JSONArray();
  boolean liked=contains(c,id);
  if(!liked&&video!=null)next.put(video);
  for(int i=0;i<old.length();i++){
   JSONObject o=old.optJSONObject(i);if(o!=null&&!id.equals(o.optString("id")))next.put(o);
  }
  c.getSharedPreferences(STORE,0).edit().putString(KEY,next.toString()).apply();
  return !liked&&video!=null;
 }
}
