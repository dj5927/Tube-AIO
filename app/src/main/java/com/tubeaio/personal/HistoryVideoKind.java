package com.tubeaio.personal;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Recover the video type of a legacy history entry using its public Shorts page. */
final class HistoryVideoKind {
 private HistoryVideoKind(){}
 static Boolean lookup(String id){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return null;
  HttpURLConnection c=null;
  try{
   String shorts="https://www.youtube.com/shorts/"+id;
   c=(HttpURLConnection)new URL(shorts).openConnection();
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(2500);c.setReadTimeout(2200);
   c.setRequestProperty("User-Agent","Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36");
   int code=c.getResponseCode();
   if(code>=300&&code<400){
    String location=c.getHeaderField("Location");
    if(location==null)return null;
    URI to=URI.create(shorts).resolve(location);
    String host=to.getHost();
    return host!=null&&(host.equals("youtube.com")||host.endsWith(".youtube.com"))
      &&"/watch".equals(to.getPath())&&("v="+id).equals(to.getQuery())?Boolean.FALSE:null;
   }
   if(code!=200)return null;
   String canonical="<link rel=\"canonical\" href=\""+shorts+"\"";
   String og="<meta property=\"og:url\" content=\""+shorts+"\"";
   long until=System.nanoTime()+3_500_000_000L;
   try(Reader r=new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8)){
    StringBuilder head=new StringBuilder();char[] buf=new char[4096];
    while(head.length()<1_500_000&&System.nanoTime()<until){
     int count=r.read(buf);if(count<0)break;
     head.append(buf,0,count);
     if(head.indexOf(canonical)>=0||head.indexOf(og)>=0)return true;
     if(head.indexOf("</head>")>=0)break;
    }
   }
  }catch(IOException|IllegalArgumentException ignored){}
  finally{if(c!=null)c.disconnect();}
  return null;
 }
}