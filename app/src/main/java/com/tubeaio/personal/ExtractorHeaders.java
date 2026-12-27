package com.tubeaio.personal;

import java.net.URLConnection;
import java.util.List;
import java.util.Map;

/** Request.headers() takes precedence over downloader defaults, including localization. */
final class ExtractorHeaders {
 private ExtractorHeaders(){}
 static void apply(URLConnection connection,Map<String,List<String>> headers,String language){
  boolean agentSet=false,languageSet=false;
  for(var entry:headers.entrySet()){
   String key=entry.getKey();
   boolean agent="User-Agent".equalsIgnoreCase(key);
   boolean localized="Accept-Language".equalsIgnoreCase(key);
   for(String value:entry.getValue()){
    if(agent||localized){
     if(value==null||value.trim().isEmpty()||(agent?agentSet:languageSet))continue;
     connection.setRequestProperty(agent?"User-Agent":"Accept-Language",value);
     if(agent)agentSet=true;else languageSet=true;
    }else connection.addRequestProperty(key,value);
   }
  }
  if(!agentSet)connection.setRequestProperty("User-Agent","Mozilla/5.0");
  if(!languageSet)connection.setRequestProperty("Accept-Language",language);
 }
}
