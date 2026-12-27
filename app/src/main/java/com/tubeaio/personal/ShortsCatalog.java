package com.tubeaio.personal;
import org.json.*;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.stream.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class ShortsCatalog {
 private static final Pattern DATA=Pattern.compile("\\bytInitialData\\s*=\\s*");
 private static final Pattern ID=Pattern.compile("[a-zA-Z0-9_-]{11}");
 static List<InfoItem> search(String term)throws Exception{
  String path="https://www.youtube.com/results?search_query="+URLEncoder.encode(term,"UTF-8")+ContentLocale.query(ContentLocale.current());
  HttpURLConnection c=(HttpURLConnection)new URL(path).openConnection();
  c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);
  c.setRequestProperty("Accept-Language",ContentLocale.header(ContentLocale.current()));
  c.setRequestProperty("User-Agent","Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36");
  try{
   if(c.getResponseCode()!=200)throw new IOException("Shorts catalog unavailable");
   try(InputStream in=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){
    byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1){if(b.size()+n>6*1024*1024)throw new IOException("Response too large");b.write(buf,0,n);}
    return parse(b.toString(StandardCharsets.UTF_8.name()));
   }
  }finally{c.disconnect();}
 }
 static List<InfoItem> parse(String html)throws Exception{
  Matcher m=DATA.matcher(html);if(!m.find())return Collections.emptyList();
  JSONObject obj=(JSONObject)new JSONTokener(html.substring(m.end())).nextValue();
  JSONObject primary=object(obj,"contents","twoColumnSearchResultsRenderer","primaryContents","sectionListRenderer");
  Map<String,InfoItem> result=new LinkedHashMap<>();
  collect(primary,result,0);return new ArrayList<>(result.values());
 }
 private static JSONObject object(JSONObject a,String... keys){
  for(String k:keys){if(a==null)return null;a=a.optJSONObject(k);}return a;
 }
 private static void collect(Object o,Map<String,InfoItem> out,int depth){
  if(depth>22||out.size()>=30||o==null)return;
  if(o instanceof JSONArray){
   JSONArray a=(JSONArray)o;
   for(int i=0;i<a.length()&&out.size()<30;i++)collect(a.opt(i),out,depth+1);
  }else if(o instanceof JSONObject){
   JSONObject a=(JSONObject)o;
   JSONObject s=a.optJSONObject("shortsLockupViewModel");
   if(s!=null){add(s,out);return;}
   JSONArray children=a.optJSONArray("contents");
   if(children!=null)collect(children,out,depth+1);
   for(String key:Arrays.asList("itemSectionRenderer","gridShelfViewModel","richShelfRenderer","richItemRenderer","content","reelShelfRenderer"))
    collect(a.optJSONObject(key),out,depth+1);
  }
 }
 // Only a labelled count from the existing catalog response is a view count.
 static long viewCount(String text){
  if(text==null||text.isBlank()||text.contains("✪"))return -1;
  String normalized=java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFKC).trim();
  if(!Pattern.compile("(?i)^(?:조회\\s*수\\s*없음|조회\\s*없음|視聴回数なし|暂无观看|暫無觀看|no views|(?:조회\\s*수|視聴回数|观看次数|觀看次數|views?)\\s*[:：]?\\s*[0-9][0-9.,\\s]*(?:천만|백만|[천만억조千万萬億兆KMB])?\\s*(?:회|回|次)?|[0-9][0-9.,\\s]*(?:천만|백만|[천만억조千万萬億兆KMB])?\\s*(?:회(?:\\s*조회)?|views?|回視聴|次观看|次觀看|次播放))$").matcher(normalized).matches())return -1;
  try{return org.schabi.newpipe.extractor.services.youtube.extractors.LocalizedViewCount.parse(normalized,true);}
  catch(Exception ignored){return -1;}
 }
 private static void add(JSONObject s,Map<String,InfoItem> out){
  JSONObject e=object(s,"onTap","innertubeCommand","reelWatchEndpoint"), title=object(s,"overlayMetadata","primaryText");
  if(e==null||title==null)return;
  String id=e.optString("videoId"), name=title.optString("content");
  if(!ID.matcher(id).matches()||name.isEmpty()||out.containsKey(id))return;
  StreamInfoItem i=new StreamInfoItem(0,"https://www.youtube.com/watch?v="+id,name,StreamType.VIDEO_STREAM);
  i.setShortFormContent(true);i.setUploaderName("");i.setDuration(-1);i.setViewCount(-1);
  JSONObject v=object(s,"thumbnailViewModel","thumbnailViewModel","image");
  JSONArray a=v==null?null:v.optJSONArray("sources");JSONObject thumb=a==null?null:a.optJSONObject(0);
  String url=thumb==null?"https://i.ytimg.com/vi/"+id+"/hqdefault.jpg":thumb.optString("url");
  JSONObject detail=object(s,"overlayMetadata","secondaryText");
  if(detail!=null){
   String text=detail.optString("content","");
   i.setShortDescription(text);
   i.setViewCount(viewCount(text));
  }
  i.setThumbnails(Collections.singletonList(new Image(url,thumb==null?480:thumb.optInt("width"),thumb==null?360:thumb.optInt("height"),Image.ResolutionLevel.MEDIUM)));
  out.put(id,i);
 }
}

