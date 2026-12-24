package com.tubeaio.personal;

import java.net.URI;
import java.net.URLDecoder;
import java.util.Locale;
import java.util.regex.*;

/** Strict public YouTube video links and chapter timecodes, without Android dependencies. */
record VideoLink(String id,boolean shorts,boolean music,long milliseconds) {
 static final Pattern TIMECODE=Pattern.compile("(?<![0-9:/\\.])(?:[0-9]{1,3}:)?[0-9]{1,4}:[0-5][0-9](?![0-9:/\\.])");
 private static final Pattern UNITS=Pattern.compile("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?");
 private static final long MAX_SECONDS=7L*24*3600;
 String url(){return shorts?"https://www.youtube.com/shorts/"+id:"https://"+(music?"music":"www")+".youtube.com/watch?v="+id;}
 static VideoLink parse(String raw){
  if(raw==null||raw.isBlank())return null;
  try{
   URI uri=URI.create(raw);
   String host=uri.getHost(),scheme=uri.getScheme();
   if(host==null||uri.getUserInfo()!=null||uri.getPort()!=-1||!("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme)))return null;
   host=host.toLowerCase(Locale.ROOT);
   boolean shortHost=host.equals("youtu.be")||host.equals("www.youtu.be");
   if(!shortHost&&!host.equals("youtube.com")&&!host.endsWith(".youtube.com"))return null;
   String path=uri.getPath();if(path==null)return null;
   String id=null;boolean shorts=path.startsWith("/shorts/");
   if(shortHost)id=path.substring(1);
   else if(path.equals("/watch"))id=param(uri.getRawQuery(),"v");
   else if(shorts||path.startsWith("/live/")||path.startsWith("/embed/")||path.startsWith("/v/"))id=path.substring(path.indexOf('/',1)+1);
   if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return null;
   String time=param(uri.getRawQuery(),"t");if(time==null)time=param(uri.getRawQuery(),"start");
   if(time==null)time=param(uri.getRawFragment(),"t");
   if(time==null&&uri.getRawFragment()!=null&&!uri.getRawFragment().contains("="))time=uri.getRawFragment();
   return new VideoLink(id,shorts,host.equals("music.youtube.com"),millis(time));
  }catch(IllegalArgumentException e){return null;}
 }
 private static String param(String query,String name){
  if(query==null)return null;
  for(String pair:query.split("&")){
   int at=pair.indexOf('=');if(at>0&&decode(pair.substring(0,at)).equals(name))
    return decode(pair.substring(at+1));
  }
  return null;
 }
 private static String decode(String s){
  try{return URLDecoder.decode(s,"UTF-8");}catch(java.io.UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
 }
 static long millis(String time){
  if(time==null||time.isBlank())return -1;
  try{
   String s=time.trim().toLowerCase(Locale.ROOT);long seconds;
   if(s.matches("[0-9]+"))seconds=Long.parseLong(s);
   else if(s.matches("[0-9]{1,4}:[0-5][0-9]")||s.matches("[0-9]{1,3}:[0-5][0-9]:[0-5][0-9]")){
    seconds=0;for(String part:s.split(":"))seconds=seconds*60+Integer.parseInt(part);
   }else{
    Matcher m=UNITS.matcher(s);if(!m.matches())return -1;
    seconds=Math.addExact(Math.addExact(Math.multiplyExact(number(m.group(1)),3600),Math.multiplyExact(number(m.group(2)),60)),number(m.group(3)));
   }
   return seconds>=0&&seconds<=MAX_SECONDS?seconds*1000:-1;
  }catch(ArithmeticException|NumberFormatException e){return -1;}
 }
 private static long number(String s){return s==null?0:Long.parseLong(s);}
}
