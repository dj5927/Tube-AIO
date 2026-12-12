package com.tubeaio.personal;

import com.grack.nanojson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class LocalizedTitle {
 private static final String KEY="\"videoPrimaryInfoRenderer\"";
 private static final int LIMIT=1_800_000;
 private LocalizedTitle(){}
 static String lookup(String id,Locale locale)throws IOException{
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return "";
  HttpURLConnection c=(HttpURLConnection)new URL("https://www.youtube.com/watch?v="+id+ContentLocale.query(locale)).openConnection();
  c.setInstanceFollowRedirects(false);c.setConnectTimeout(4500);c.setReadTimeout(4500);
  c.setRequestProperty("User-Agent","Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36");
  c.setRequestProperty("Accept-Language",ContentLocale.header(locale));
  try{
   if(c.getResponseCode()!=200)return "";
   long start=System.nanoTime();
   try(Reader reader=new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8)){
    char[] chunk=new char[8192];StringBuilder html=new StringBuilder(65536);
    int offset=0,pending=-1;
    while(html.length()<LIMIT&&System.nanoTime()-start<7_000_000_000L){
     int count=reader.read(chunk);if(count<0)break;
     html.append(chunk,0,count);
     if(pending<0){
      pending=html.indexOf(KEY,offset);
      offset=Math.max(0,html.length()-KEY.length());
     }
     if(pending>=0){
      int at=pending+KEY.length();
      while(at<html.length()&&(Character.isWhitespace(html.charAt(at))||html.charAt(at)==':'))at++;
      if(at==html.length())continue;
      if(html.charAt(at)!='{'){offset=pending+1;pending=-1;continue;}
      int end=objectEnd(html,at);
      if(end<=0)continue;
      try{
       JsonObject primary=JsonParser.object().from(html.substring(at,end));
       JsonObject t=primary.getObject("title");
       String text=t.getString("simpleText","");
       if(text.isEmpty()){
        StringBuilder runs=new StringBuilder();
        for(Object row:t.getArray("runs"))if(row instanceof JsonObject)runs.append(((JsonObject)row).getString("text",""));
        text=runs.toString();
       }
       if(!text.trim().isEmpty())return text.trim();
      }catch(JsonParserException ignored){}
      offset=end;pending=-1;
     }
    }
   }
  }finally{c.disconnect();}
  return "";
 }
 private static int objectEnd(CharSequence in,int at){
  boolean quote=false,escape=false;int depth=0;
  for(int i=at;i<in.length();i++){
   char c=in.charAt(i);
   if(quote){if(escape)escape=false;else if(c=='\\')escape=true;else if(c=='"')quote=false;}
   else if(c=='"')quote=true;
   else if(c=='{')depth++;
   else if(c=='}'&&--depth==0)return i+1;
  }
  return -1;
 }
}
