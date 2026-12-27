package com.tubeaio.personal;

import java.io.*;
import java.net.*;
import javax.net.ssl.SSLException;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException;

/** Report fixed categories only. Exception messages may contain sensitive response details. */
final class MetadataFailure extends IOException {
 private static final long serialVersionUID=1L;
 private final MetadataTrace trace;
 private final String stage,reason;
 enum Detail { NONE, LOGIN, AGE, REGION, PRIVATE, MEMBERSHIP, DEVICE, REMOVED, LATER, RELOAD }
 final Detail detail;
 MetadataFailure(Throwable cause,MetadataTrace trace){
  super("Metadata request failed",cause);
  this.trace=trace;
  stage=stageOf(cause,trace);
  reason=reasonOf(cause,trace,stage);
  detail=stage.equals("PLAYABILITY")?detailOf(cause):Detail.NONE;
 }
 static MetadataFailure find(Throwable error){
  for(int i=0;error!=null&&i<16;i++,error=error.getCause())if(error instanceof MetadataFailure m)return m;
  return null;
 }
 static int status(Throwable error){var m=find(error);return m==null?0:m.trace.status;}
 boolean refused(){
  return stage.equals("PLAYABILITY")||reason.equals("DENIED")||reason.equals("CHALLENGE");
 }
 // Display hints only. Never derive retry eligibility from translated service messages.
 private Detail detailOf(Throwable cause){
  if(reason.equals("CHALLENGE"))return Detail.LOGIN;
  if(reason.equals("AGE_CHECK_REQUIRED"))return Detail.AGE;
  for(int i=0;cause!=null&&i<16;i++,cause=cause.getCause()){
   if(!(cause instanceof ContentNotAvailableException))continue;
   switch(cause.getClass().getSimpleName()){
    case "AgeRestrictedContentException":return Detail.AGE;
    case "GeographicRestrictionException":return Detail.REGION;
    case "PrivateContentException":return Detail.PRIVATE;
    case "PaidContentException":case "YoutubeMusicPremiumContentException":return Detail.MEMBERSHIP;
    case "AccountTerminatedException":return Detail.REMOVED;
   }
   String msg=cause.getMessage();
   if(msg==null||!msg.startsWith("Got error ")||msg.length()>2048)continue;
   String s=msg.toLowerCase(java.util.Locale.ROOT);
   if(s.contains("confirm your age")||s.contains("age-restricted")||s.contains("연령 제한")||s.contains("성인 인증"))return Detail.AGE;
   if(s.contains("your country")||s.contains("your region")||s.contains("거주 국가")||s.contains("해당 국가"))return Detail.REGION;
   if(s.contains("private video")||s.contains("비공개 동영상"))return Detail.PRIVATE;
   if(s.contains("members only")||s.contains("members-only")||s.contains("회원 전용")||s.contains("멤버십"))return Detail.MEMBERSHIP;
   if(s.contains("sign in")||s.contains("로그인"))return Detail.LOGIN;
   if(s.contains("on this app")||s.contains("on this device")||s.contains("latest version")||s.contains("이 앱에서")||s.contains("이 기기에서")||s.contains("최신 버전"))return Detail.DEVICE;
   if(s.contains("has been removed")||s.contains("삭제된 동영상")||s.contains("삭제되었습니다"))return Detail.REMOVED;
   if(s.contains("try again later")||s.contains("나중에 다시")||s.contains("잠시 후 다시"))return Detail.LATER;
   if(s.contains("reload")||s.contains("새로고침")||s.contains("다시 로드"))return Detail.RELOAD;
  }
  return reason.equals("LOGIN_REQUIRED")?Detail.LOGIN:Detail.NONE;
 }
 // The pinned library wraps some extraction errors. Walk the entire chain before classifying.
 private static String stageOf(Throwable error,MetadataTrace t){
  String stage=t.request==MetadataTrace.Request.NONE?"LINK":"FETCH";
  for(int i=0;error!=null&&i<16;i++,error=error.getCause()){
   for(StackTraceElement frame:error.getStackTrace()){
    String owner=frame.getClassName(),method=frame.getMethodName();
    if(!owner.startsWith("org.schabi.newpipe.extractor."))continue;
    if(owner.endsWith(".YoutubeStreamExtractor")&&method.equals("checkPlayabilityStatus"))return "PLAYABILITY";
    if(owner.endsWith(".YoutubeParsingHelper")&&method.equals("getValidJsonResponseBody"))return "RESPONSE";
    if(owner.endsWith(".StreamInfo")){
     switch(method){
      case "extractImportantData":return "BASIC";
      case "extractStreams":return "STREAMS";
      case "extractOptionalData":return "OPTIONAL";
      case "getInfo":if(error instanceof ContentNotAvailableException&&error.getCause()!=null)stage="EXTRACT";
     }
    }
   }
  }
  return stage;
 }
 private static String reasonOf(Throwable error,MetadataTrace t,String stage){
  if(t.lastHttp==401||t.lastHttp==403)return "DENIED";
  if(t.lastHttp==429)return "RATE_LIMIT";
  if(t.lastHttp==404)return "NOT_FOUND";
  String result="UNKNOWN";
  for(int i=0;error!=null&&i<16;i++,error=error.getCause()){
   if(error instanceof SSLException)return "TLS";
   if(error instanceof ReCaptchaException||error instanceof SignInConfirmNotBotException)return "CHALLENGE";
   if(error instanceof ContentNotAvailableException){
    if(stage.equals("RESPONSE")&&t.redirected)return "REDIRECT";
    if(stage.equals("PLAYABILITY")){
     // Only recognize the fixed status prefix. Never append the service-supplied reason.
     String message=error.getMessage();
     for(String status:new String[]{"LOGIN_REQUIRED","UNPLAYABLE","ERROR","LIVE_STREAM_OFFLINE","AGE_CHECK_REQUIRED","CONTENT_CHECK_REQUIRED"}){
      String prefix="Got error "+status+":";
      if(message!=null&&message.regionMatches(true,0,prefix,0,prefix.length()))return status;
     }
    }
    result="UNAVAILABLE";
   }else if(error instanceof UnknownHostException)return "DNS";
   else if(error instanceof SocketTimeoutException)return "TIMEOUT";
   else if(error instanceof SocketException||error instanceof EOFException&&t.streamInterrupted)return "CONNECTION";
   else if(error instanceof ParsingException)result="PARSE";
  }
  return t.lastHttp>=500?"SERVER":result;
 }
 static String diagnostics(Throwable error){
  var m=find(error);
  String base="http="+status(error)+" error_type="+label(error);
  if(m==null)return base+" stage=LOCAL";
  var t=m.trace;
  return base+" stage="+m.stage+" reason="+m.reason+" detail="+m.detail+" request="+t.request
   +" player_http="+t.playerHttp+" last_http="+t.lastHttp+" redirected="+t.redirected
   +" outer="+m.getCause().getClass().getSimpleName();
 }
 static boolean retryable(Throwable error){
  var m=find(error);
  if(m==null||m.trace.rejected||m.trace.redirected||m.trace.retryAfter||m.refused())return false;
  var t=m.trace;
  boolean temporaryServer=(m.stage.equals("FETCH")||m.stage.equals("RESPONSE"))
    &&t.status==t.lastHttp&&(t.status==502||t.status==503||t.status==504);
  if(t.status!=0&&!temporaryServer)return false;
  boolean transientNetwork=false;
  for(int i=0;error!=null&&i<16;i++,error=error.getCause()){
   if(error instanceof SSLException||error instanceof InterruptedException||error instanceof java.util.concurrent.CancellationException
     ||error instanceof ContentNotAvailableException||error instanceof ReCaptchaException||error instanceof SignInConfirmNotBotException
     ||(error instanceof InterruptedIOException&&!(error instanceof SocketTimeoutException)))return false;
   if(error instanceof SocketTimeoutException||error instanceof UnknownHostException||error instanceof ConnectException||error instanceof NoRouteToHostException
     ||(t.streamInterrupted&&(error instanceof SocketException||error instanceof EOFException)))transientNetwork=true;
  }
  return transientNetwork||temporaryServer;
 }
 static String label(Throwable error){
  Throwable last=error;
  for(int i=0;error!=null&&i<16;i++,error=error.getCause())last=error;
  String type=last==null?"unknown":last.getClass().getSimpleName();
  return type.isEmpty()?"unknown":type;
 }
 static String description(Throwable error){
  var m=find(error);
  if(m==null)return label(error);
  String summary=m.stage+" / "+(m.reason.equals("UNKNOWN")?label(error):m.reason);
  if(m.detail!=Detail.NONE)summary+=" / "+m.detail;
  return m.trace.lastHttp>=400?"HTTP "+m.trace.lastHttp+" / "+summary:summary;
 }
}
