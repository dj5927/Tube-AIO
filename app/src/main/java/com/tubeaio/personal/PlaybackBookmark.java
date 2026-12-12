package com.tubeaio.personal;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.Objects;

/** One local playback checkpoint. Never store signed media URLs here. */
record PlaybackBookmark(String url,String title,long position,boolean shorts,boolean music,
                        boolean audioOnly,boolean full,String audioTrack) {
 private static final long MAX_AGE_MS=24L*60*60*1000;
 static String publicUrl(String url,boolean shorts,boolean music){
  if(url==null)return null;
  Uri u=Uri.parse(url);String host=u.getHost();
  if(!"https".equals(u.getScheme())||host==null||u.getUserInfo()!=null||
      !(host.equals("youtu.be")||host.equals("youtube.com")||host.endsWith(".youtube.com")))return null;
  String id=u.getQueryParameter("v");
  if(id==null)id=u.getLastPathSegment();
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return null;
  return shorts?"https://www.youtube.com/shorts/"+id:
      "https://"+(music?"music":"www")+".youtube.com/watch?v="+id;
 }
 boolean matches(PlaybackBookmark b){return b!=null&&Objects.equals(url,b.url);}
 PlaybackBookmark at(long at){
  return new PlaybackBookmark(url,title,Math.max(0,at),shorts,music,audioOnly,full,audioTrack);
 }
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("active_playback",Context.MODE_PRIVATE);}
 static void save(Context c,PlaybackBookmark b){
  if(b==null)return;
  prefs(c).edit().putString("url",b.url()).putString("title",b.title())
    .putLong("position",b.position()).putBoolean("shorts",b.shorts()).putBoolean("music",b.music())
    .putBoolean("audio_only",b.audioOnly()).putBoolean("full",b.full()).putString("audio_track",b.audioTrack())
    .putLong("saved",System.currentTimeMillis()).apply();
 }
 static PlaybackBookmark read(Context c){
  SharedPreferences p=prefs(c);long age=System.currentTimeMillis()-p.getLong("saved",0);
  if(age<0||age>MAX_AGE_MS)return null;
  boolean shorts=p.getBoolean("shorts",false),music=p.getBoolean("music",false);
  String url=publicUrl(p.getString("url",null),shorts,music);
  if(url==null)return null;
  return new PlaybackBookmark(url,p.getString("title",""),Math.max(0,p.getLong("position",0)),shorts,music,
    p.getBoolean("audio_only",false),p.getBoolean("full",false),p.getString("audio_track",null));
 }
 static void clear(Context c){prefs(c).edit().clear().apply();}
}
