package com.tubeaio.personal;

import java.util.*;
import java.util.regex.*;

/** Only numeric expiration metadata is extracted; the URL never enters the log. */
final class PlaybackDiagnosticPolicy {
 private static final Pattern EXPIRY=Pattern.compile("(?:[?&]expire=|/expire/)([0-9]{9,12})(?:[&#/]|$)");
 static final long RETENTION_MS=24L*60*60*1000;
 static final int MAX_EVENTS=600;
 private PlaybackDiagnosticPolicy(){}
 static long expirySeconds(String url){
  if(url==null)return -1;
  Matcher m=EXPIRY.matcher(url);
  if(!m.find())return -1;
  try{return Long.parseLong(m.group(1));}catch(NumberFormatException ignored){return -1;}
 }
 static String remaining(String url,long now){
  if(url==null||url.isEmpty())return "absent";
  long seconds=expirySeconds(url);
  return seconds<0?"unknown":Long.toString(seconds-now/1000);
 }
 static List<String> retained(String raw,long now){
  ArrayList<String> result=new ArrayList<>();
  if(raw!=null)for(String line:raw.split("\\n")){
   int sep=line.indexOf('|');if(sep<1)continue;
   try{
    long stamp=Long.parseLong(line.substring(0,sep));
    if(stamp>=now-RETENTION_MS&&stamp<=now+60_000L)result.add(line);
   }catch(NumberFormatException ignored){}
  }
  if(result.size()>MAX_EVENTS)return new ArrayList<>(result.subList(result.size()-MAX_EVENTS,result.size()));
  return result;
 }
}
