package com.tubeaio.personal;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** Small persistent ledger for combined video downloads. Never stores signed URLs. */
final class DownloadJobs {
 static final String QUEUED="queued", VIDEO="video", AUDIO="audio", PAIR="pair", MUX="mux", SAVING="saving", FALLBACK="fallback", FAILED="failed";
 private static final String SESSION=UUID.randomUUID().toString();
 record Job(String id,String title,String filename,String phase,long bytes,long total,long created){}
 private DownloadJobs(){}
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("video_download_jobs",Context.MODE_PRIVATE);}
 private static JSONObject read(Context c){
  try{return new JSONObject(prefs(c).getString("jobs","{}"));}catch(JSONException e){return new JSONObject();}
 }
 private static void write(Context c,JSONObject data){prefs(c).edit().putString("jobs",data.toString()).apply();}
 static synchronized String create(Context c,String title,String filename){
  String id=UUID.randomUUID().toString();
  JSONObject data=read(c);
  try{
   data.put(id,new JSONObject().put("title",title).put("filename",filename).put("phase",QUEUED).put("session",SESSION)
      .put("bytes",0).put("total",-1).put("created",System.currentTimeMillis()));
   write(c,data);
  }catch(JSONException e){throw new IllegalStateException(e);}
  return id;
 }
 static synchronized void update(Context c,String id,String phase,long bytes,long total){
  JSONObject data=read(c),entry=data.optJSONObject(id);
  if(entry==null||!SESSION.equals(entry.optString("session"))||FAILED.equals(entry.optString("phase")))return;
  try{entry.put("phase",phase).put("bytes",Math.max(0,bytes)).put("total",total);write(c,data);}
  catch(JSONException ignored){}
 }
 static synchronized boolean remove(Context c,String id){
  JSONObject data=read(c);if(data.remove(id)==null)return false;write(c,data);return true;
 }
 static synchronized List<Job> list(Context c){
  JSONObject data=read(c);ArrayList<Job> jobs=new ArrayList<>();boolean changed=false;
  for(Iterator<String> i=data.keys();i.hasNext();){
   String id=i.next();JSONObject entry=data.optJSONObject(id);if(entry==null)continue;
   String phase=entry.optString("phase",FAILED);
   if(!SESSION.equals(entry.optString("session"))&&!FAILED.equals(phase)){
    phase=FAILED;try{entry.put("phase",phase);changed=true;}catch(JSONException ignored){}
   }
   jobs.add(new Job(id,entry.optString("title"),entry.optString("filename",id),phase,entry.optLong("bytes"),entry.optLong("total",-1),entry.optLong("created")));
  }
  if(changed)write(c,data);
  jobs.sort(Comparator.comparingLong(Job::created).reversed());return jobs;
 }
 static int percent(long bytes,long total){
  if(total<=0)return -1;
  return (int)Math.max(0,Math.min(99,Math.floor((double)bytes*100/total)));
 }
}
