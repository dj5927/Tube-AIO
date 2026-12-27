package com.tubeaio.personal;

import java.io.EOFException;
import java.lang.reflect.InvocationTargetException;
import java.net.*;
import java.util.*;
import java.util.concurrent.ExecutionException;
import javax.net.ssl.SSLException;
import com.grack.nanojson.JsonObject;
import org.schabi.newpipe.extractor.exceptions.*;
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor;

/** No network traffic. Exercise the exact status-check method in the pinned extractor. */
public final class MetadataCompatibilitySmoke {
 private static void check(boolean yes,String name){if(!yes)throw new AssertionError(name);}
 private static MetadataTrace player(int code){
  MetadataTrace t=new MetadataTrace();
  t.begin("/v1/visitor_id");t.response(200,false,false);
  t.begin("/v1/player");t.response(code,false,false);
  return t;
 }
 private static Throwable status(String status,String reason)throws Exception{
  JsonObject json=new JsonObject();json.put("status",status);json.put("reason",reason);
  var method=YoutubeStreamExtractor.class.getDeclaredMethod("checkPlayabilityStatus",JsonObject.class);
  method.setAccessible(true);
  try{method.invoke(null,json);return null;}catch(InvocationTargetException ex){return ex.getCause();}
 }
 private static void headers()throws Exception{
  URL url=new URL("https://example.invalid/");
  var c=url.openConnection();
  Map<String,List<String>> request=new LinkedHashMap<>();
  request.put("user-agent",List.of("library"));request.put("User-Agent",List.of("duplicate"));
  request.put("ACCEPT-language",List.of("ko"));request.put("X-Multi",List.of("a","b"));
  ExtractorHeaders.apply(c,request,"en-US");
  check(c.getRequestProperties().get("User-Agent").equals(List.of("library")),"single agent");
  check(c.getRequestProperties().get("Accept-Language").equals(List.of("ko")),"requested locale");
  check(c.getRequestProperties().get("X-Multi").size()==2,"multivalue");
  var fallback=url.openConnection();ExtractorHeaders.apply(fallback,Map.of(),"ko-KR");
  check(fallback.getRequestProperty("User-Agent")!=null&&"ko-KR".equals(fallback.getRequestProperty("Accept-Language")),"fallback");
 }
 public static void main(String[] args)throws Exception{
  headers();
  check(status("OK","")==null,"allowed");
  for(String value:new String[]{"ERROR","UNPLAYABLE","LOGIN_REQUIRED","NEW_UNKNOWN"}){
   var ex=new ExecutionException(new MetadataFailure(status(value,"secret https://example.invalid/test"),player(200)));
   String s=MetadataFailure.diagnostics(ex);
   check(s.contains("stage=PLAYABILITY")&&s.contains("player_http=200")&&s.contains("http=0 "),"playability vs transport");
   check(s.contains("reason="+(value.equals("NEW_UNKNOWN")?"UNAVAILABLE":value)),"allowlisted status");
   check(!s.contains("secret")&&!s.contains("https")&&!s.contains("NEW_UNKNOWN"),"redaction");
   check(!MetadataFailure.retryable(ex)&&MetadataFailure.find(ex).refused(),"no status retry");
  }
  var restricted=new MetadataFailure(status("LOGIN_REQUIRED","confirm you are not a bot"),player(200));
  check(!MetadataFailure.retryable(restricted),"sign-in challenge");
  check(restricted.detail==MetadataFailure.Detail.LOGIN,"sign-in detail");
  for(var item:Map.of("이 앱에서는 재생할 수 없습니다","DEVICE","거주 국가에서 볼 수 없습니다","REGION",
    "나중에 다시 시도해 주세요","LATER","private video","PRIVATE","멤버십 회원 전용","MEMBERSHIP",
    "unknown service text","NONE").entrySet()){
   var f=new MetadataFailure(status("UNPLAYABLE",item.getKey()+" secret"),player(200));
   check(f.detail.name().equals(item.getValue())&&!MetadataFailure.retryable(f),"display-only detail "+item.getValue());
   check(!MetadataFailure.description(f).contains("secret")&&!MetadataFailure.diagnostics(f).contains("secret"),"hint privacy");
  }
  var wrapped=new ParsingException("private",new SocketTimeoutException("secret"));
  wrapped.setStackTrace(new StackTraceElement[]{new StackTraceElement("org.schabi.newpipe.extractor.stream.StreamInfo","extractStreams","StreamInfo.java",192)});
  var w=new MetadataFailure(new ContentNotAvailableException("secret",wrapped),player(200));
  String log=MetadataFailure.diagnostics(w);
  check(log.contains("stage=STREAMS")&&log.contains("outer=ContentNotAvailableException")&&!log.contains("secret"),"nested error");
  check(!MetadataFailure.retryable(w),"wrapped unavailable");
  check(!w.refused(),"wrapped stream error is not a playability decision");
  for(int code:new int[]{401,403,404,429,502,503,504}){
   var failure=new MetadataFailure(new ParsingException("synthetic"),player(code));
   check(MetadataFailure.retryable(failure)==(code>=502),"server retry "+code);
   check(failure.refused()==(code==401||code==403),"service refusal "+code);
  }
  MetadataTrace t=player(200);t.begin("/next");t.streamInterrupted=true;
  check(MetadataFailure.retryable(new MetadataFailure(new EOFException(),t)),"interrupted read");
  check(!MetadataFailure.retryable(new MetadataFailure(new SSLException(new SocketException()),t)),"TLS");
  t.response(503,false,true);
  check(!MetadataFailure.retryable(new MetadataFailure(new ParsingException("busy"),t)),"server wait");
  t=player(403);t.begin("/next");t.response(503,false,false);
  check(!MetadataFailure.retryable(new MetadataFailure(new SocketTimeoutException(),t)),"earlier refusal");
  System.out.println("PASS metadata headers, library status handling, diagnostics, privacy and recovery boundaries");
 }
}
