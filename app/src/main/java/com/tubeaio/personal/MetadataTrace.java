package com.tubeaio.personal;

/** Per lookup, on the synchronous extractor thread. Never retain a URL, header or body. */
final class MetadataTrace {
 enum Request { NONE, SETUP, PLAYER, DETAILS, NEXT, OTHER }
 Request request=Request.NONE;
 int status,lastHttp,playerHttp;
 boolean rejected,redirected,streamInterrupted,retryAfter;
 private boolean seenPlayer;

 void begin(String path){
  if(path.endsWith("/player")){
   request=seenPlayer?Request.DETAILS:Request.PLAYER;
   seenPlayer=true;
  }else if(path.endsWith("/visitor_id")||path.endsWith("/guide"))request=Request.SETUP;
  else if(path.endsWith("/next"))request=Request.NEXT;
  else request=Request.OTHER;
  lastHttp=0;redirected=false;streamInterrupted=false;retryAfter=false;
 }
 void response(int code,boolean moved,boolean wait){
  lastHttp=code;redirected=moved;retryAfter=wait;
  if(request==Request.PLAYER)playerHttp=code;
  if(code>=400){
   if(status==0||code==401||code==403||code==429)status=code;
   if(code<500)rejected=true;
  }
 }
}
