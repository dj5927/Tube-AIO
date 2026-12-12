package com.tubeaio.personal;
import android.net.Uri;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class LiveChatClient {
 private static final String SITE="https://www.youtube.com";
 private static final String UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36";
 private static final Pattern INIT=Pattern.compile("\\bytInitialData(?:[\"']\\s*\\])?\\s*=\\s*");
 private static final Pattern CTX=Pattern.compile("\"INNERTUBE_CONTEXT\"\\s*:\\s*");
 private static final Pattern KEY=Pattern.compile("\"INNERTUBE_API_KEY\"\\s*:\\s*\"([A-Za-z0-9_-]+)\"");
 private final String id;
 private JSONObject context;
 private String token,publicKey;
 LiveChatClient(String url)throws IOException{
  Uri u=Uri.parse(url);String v=u.getQueryParameter("v");
  if(v==null)v=u.getLastPathSegment();
  if(v==null||!v.matches("[A-Za-z0-9_-]{11}"))throw new IOException("Invalid video ID");
  id=v;
 }
 static final class Message {
  final String key,author,text;
  Message(String k,String a,String t){key=k;author=a;text=t;}
 }
 static final class Batch {
  final List<Message> messages; final int waitMs; final boolean more;
  Batch(List<Message> m,int wait,boolean hasMore){messages=m;waitMs=wait;more=hasMore;}
 }
 Batch first()throws Exception{
  String html=request(SITE+"/live_chat?is_popout=1&v="+id+ContentLocale.query(ContentLocale.current()),null);
  JSONObject data=embedded(html,INIT);
  context=embedded(html,CTX);Matcher key=KEY.matcher(html);publicKey=key.find()?key.group(1):null;
  JSONObject chat=via(data,"contents","liveChatRenderer");
  if(chat==null){token=null;return new Batch(Collections.emptyList(),3500,false);}
  return parse(chat);
 }
 Batch next()throws Exception{
  if(context==null||token==null)return new Batch(Collections.emptyList(),3500,false);
  JSONObject body=new JSONObject().put("context",context).put("continuation",token);
  String suffix=publicKey==null?"":"&key="+publicKey;
  String raw=request(SITE+"/youtubei/v1/live_chat/get_live_chat?prettyPrint=false"+suffix,body);
  JSONObject chat=via(new JSONObject(raw),"continuationContents","liveChatContinuation");
  if(chat==null){token=null;return new Batch(Collections.emptyList(),3500,false);}
  return parse(chat);
 }
 private Batch parse(JSONObject chat){
  List<Message> messages=new ArrayList<>();
  JSONArray actions=chat.optJSONArray("actions");
  if(actions!=null)for(int i=0;i<actions.length();i++){
   JSONObject item=via(actions.optJSONObject(i),"addChatItemAction","item");
   if(item==null)continue;
   for(String k:Arrays.asList("liveChatTextMessageRenderer","liveChatPaidMessageRenderer","liveChatMembershipItemRenderer")){
    JSONObject entry=item.optJSONObject(k);
    if(entry==null)continue;
    String author=readText(entry.optJSONObject("authorName"));
    String text=readText(entry.optJSONObject("message"));
    if(text.isEmpty())text=readText(entry.optJSONObject("headerSubtext"));
    String id=entry.optString("id");
    if(!text.isEmpty())messages.add(new Message(id.isEmpty()?author+"\u001f"+text:id,author,text));
    break;
   }
  }
  token=null;int ms=3500;
  JSONArray cont=chat.optJSONArray("continuations");
  if(cont!=null)for(int i=0;i<cont.length()&&token==null;i++){
   JSONObject c=cont.optJSONObject(i);
   if(c==null)continue;
   for(String k:Arrays.asList("invalidationContinuationData","timedContinuationData","reloadContinuationData")){
    JSONObject d=c.optJSONObject(k);
    if(d!=null&&!d.optString("continuation").isEmpty()){
     token=d.optString("continuation");ms=d.optInt("timeoutMs",3500);break;
    }
   }
  }
  return new Batch(messages,Math.max(2000,Math.min(15000,ms)),token!=null);
 }
 private String request(String address,JSONObject body)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
  c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);
  c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Accept-Language","ko-KR,ko;q=0.9");
  try{
   if(body!=null){
    byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
    c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.length);
    c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Origin",SITE);
    c.setRequestProperty("Referer",SITE+"/live_chat?is_popout=1&v="+id);
    try(OutputStream out=c.getOutputStream()){out.write(bytes);}
   }
   int status=c.getResponseCode();
   if(status!=200)throw new IOException("Chat HTTP "+status);
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("Chat response too large");out.write(b,0,n);}
    return out.toString(StandardCharsets.UTF_8.name());
   }
  }finally{c.disconnect();}
 }
 private static JSONObject via(JSONObject a,String... chain){for(String key:chain){if(a==null)return null;a=a.optJSONObject(key);}return a;}
 private static JSONObject embedded(String html,Pattern p){
  try{Matcher m=p.matcher(html);if(m.find()){Object x=new JSONTokener(html.substring(m.end())).nextValue();if(x instanceof JSONObject)return (JSONObject)x;}}
  catch(Exception ignored){}
  return null;
 }
 private static String readText(JSONObject v){
  if(v==null)return "";
  String plain=v.optString("simpleText");
  if(!plain.isEmpty())return plain;
  JSONArray runs=v.optJSONArray("runs");StringBuilder sb=new StringBuilder();
  if(runs!=null)for(int i=0;i<runs.length()&&sb.length()<1700;i++){
   JSONObject run=runs.optJSONObject(i);if(run==null)continue;
   if(run.has("text"))sb.append(run.optString("text"));
   else{JSONObject emoji=run.optJSONObject("emoji");JSONArray names=emoji==null?null:emoji.optJSONArray("shortcuts");if(names!=null)sb.append(names.optString(0));}
  }
  return sb.toString();
 }
}
