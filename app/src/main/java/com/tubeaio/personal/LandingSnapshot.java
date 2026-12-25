package com.tubeaio.personal;

import android.content.Context;
import org.json.*;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.stream.*;
import org.schabi.newpipe.extractor.localization.DateWrapper;
import java.util.*;

/** A small local display snapshot, not a cache of playable URLs or credentials. */
final class LandingSnapshot {
 private static final int LIMIT=60;
 private static String key(int mode){return "v1_"+mode+"_"+ContentLocale.current().toLanguageTag();}
 private static String image(List<Image> images){
  if(images==null||images.isEmpty())return "";
  for(Image i:images)if(i.getWidth()>=240&&i.getWidth()<=720)return i.getUrl();
  return images.get(images.size()-1).getUrl();
 }
 private static List<Image> photo(String url){
  return url.isBlank()?Collections.emptyList():Collections.singletonList(new Image(url,180,320,Image.ResolutionLevel.MEDIUM));
 }
 static void clear(Context c){c.getSharedPreferences("landing_snapshot",0).edit().clear().apply();}
 static void save(Context c,int mode,List<InfoItem> items){
  JSONArray data=new JSONArray();
  for(InfoItem item:items){
   if(!(item instanceof StreamInfoItem s))continue;
   try{
    JSONObject o=new JSONObject().put("url",s.getUrl()).put("title",s.getName()).put("type",s.getStreamType().name())
     .put("owner",s.getUploaderName()).put("channel",s.getUploaderUrl()).put("views",s.getViewCount())
     .put("duration",s.getDuration()).put("short",s.isShortFormContent()).put("date",s.getTextualUploadDate())
     .put("thumb",image(s.getThumbnails())).put("avatar",image(s.getUploaderAvatars()));
    if(s.getUploadDate()!=null)o.put("uploaded",s.getUploadDate().offsetDateTime().toString());
    data.put(o);if(data.length()>=LIMIT)break;
   }catch(Exception ignored){}
  }
  c.getSharedPreferences("landing_snapshot",0).edit().putString(key(mode),data.toString()).apply();
 }
 static List<InfoItem> read(Context c,int mode){
  List<InfoItem> out=new ArrayList<>();
  try{
   JSONArray data=new JSONArray(c.getSharedPreferences("landing_snapshot",0).getString(key(mode),"[]"));
   for(int i=0;i<Math.min(LIMIT,data.length());i++){
    try{
     JSONObject o=data.getJSONObject(i);
     StreamInfoItem s=new StreamInfoItem(0,o.getString("url"),o.getString("title"),StreamType.valueOf(o.getString("type")));
     s.setUploaderName(o.optString("owner",""));s.setUploaderUrl(o.optString("channel",""));
     s.setViewCount(o.optLong("views",-1));s.setDuration(o.optLong("duration",-1));s.setShortFormContent(o.optBoolean("short"));
     s.setTextualUploadDate(o.optString("date",""));s.setThumbnails(photo(o.optString("thumb","")));s.setUploaderAvatars(photo(o.optString("avatar","")));
     if(o.has("uploaded"))s.setUploadDate(new DateWrapper(java.time.OffsetDateTime.parse(o.getString("uploaded"))));
     out.add(s);
    }catch(Exception ignored){}
   }
  }catch(Exception ignored){}
  return out;
 }
}
