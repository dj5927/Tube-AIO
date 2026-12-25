package com.tubeaio.personal;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.*;
import org.schabi.newpipe.extractor.stream.StreamInfo;

/** Device-local, bounded technical events. No URLs, titles, IDs, search terms or credentials. */
final class PlaybackDiagnostics {
 private static final String STORE="playback_diagnostics",KEY="events",ENABLED="enabled";
 private static final Map<StreamInfo,Long> acquired=Collections.synchronizedMap(new WeakHashMap<>());
 private PlaybackDiagnostics(){}
 private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences(STORE,Context.MODE_PRIVATE);}
 static boolean enabled(Context c){return prefs(c).getBoolean(ENABLED,true);}
 static synchronized void setEnabled(Context c,boolean on){prefs(c).edit().putBoolean(ENABLED,on).apply();}
 static synchronized void clear(Context c){prefs(c).edit().remove(KEY).apply();}
 static void acquired(StreamInfo info){if(info!=null)acquired.put(info,System.currentTimeMillis());}
 static String age(StreamInfo info,long now){
  Long stamp=info==null?null:acquired.get(info);
  return stamp==null?"unknown":Long.toString(Math.max(0,(now-stamp)/1000));
 }
 static synchronized void add(Context c,String event){
  if(!enabled(c))return;
  long now=System.currentTimeMillis();
  List<String> rows=PlaybackDiagnosticPolicy.retained(prefs(c).getString(KEY,""),now);
  // Callers construct events from fixed labels and numeric/player state metadata only.
  rows.add(now+"|"+event.replace('\n',' ').replace('\r',' '));
  if(rows.size()>PlaybackDiagnosticPolicy.MAX_EVENTS)rows.remove(0);
  prefs(c).edit().putString(KEY,String.join("\n",rows)).apply();
 }
 static synchronized String snapshot(Context c){
  List<String> rows=PlaybackDiagnosticPolicy.retained(prefs(c).getString(KEY,""),System.currentTimeMillis());
  prefs(c).edit().putString(KEY,String.join("\n",rows)).apply();
  if(rows.isEmpty())return "";
  SimpleDateFormat date=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.ROOT);
  StringBuilder out=new StringBuilder("Tube AIO | playback diagnostics | local time | ms / s / kbps\n");
  for(String line:rows){
   int sep=line.indexOf('|');
   out.append(date.format(new Date(Long.parseLong(line.substring(0,sep))))).append("  ").append(line.substring(sep+1)).append('\n');
  }
  return out.toString();
 }
}
