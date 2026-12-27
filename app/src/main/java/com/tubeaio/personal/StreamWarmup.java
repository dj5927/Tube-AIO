package com.tubeaio.personal;
import android.os.SystemClock;
import android.util.LruCache;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import java.util.concurrent.*;

final class StreamWarmup {
 private static class Entry {
  final StreamInfo info; final long at=SystemClock.elapsedRealtime();
  Entry(StreamInfo info){this.info=info;}
 }
 private static final long TTL=300000;
 private final LruCache<String,Entry> cache=new LruCache<>(24);
 private final ConcurrentHashMap<String,CompletableFuture<StreamInfo>> inFlight=new ConcurrentHashMap<>();
 private static String key(String url){
  android.net.Uri u=android.net.Uri.parse(url);
  String path=u.getPath(),id=u.getQueryParameter("v");
  if(id==null&&path!=null&&(path.startsWith("/shorts/")||"youtu.be".equals(u.getHost())))id=u.getLastPathSegment();
  return id!=null&&id.matches("[a-zA-Z0-9_-]{11}")?id:url;
 }
 StreamInfo ready(String url){
  Entry e=cache.get(key(url));
  return e!=null&&SystemClock.elapsedRealtime()-e.at<TTL?e.info:null;
 }
 boolean isWarm(String url){return ready(url)!=null;}
 StreamInfo loadForPlayback(android.content.Context context,String url,boolean refresh)throws Exception{
  long started=SystemClock.elapsedRealtime();
  for(int attempt=1;;attempt++){
   try{
    StreamInfo result=refresh?refresh(url):get(url);
    PlaybackDiagnostics.add(context,"METADATA_READY attempt="+attempt+" elapsed_ms="+(SystemClock.elapsedRealtime()-started)+" sdk="+android.os.Build.VERSION.SDK_INT);
    return result;
   }catch(Exception failure){
    boolean retry=attempt==1&&!Thread.currentThread().isInterrupted()&&MetadataFailure.retryable(failure);
    PlaybackDiagnostics.add(context,"METADATA_FAILED attempt="+attempt+" elapsed_ms="+(SystemClock.elapsedRealtime()-started)+" sdk="+android.os.Build.VERSION.SDK_INT+" http="+MetadataFailure.status(failure)+" error_type="+MetadataFailure.label(failure)+" retry="+retry);
    if(!retry)throw failure;
    Thread.sleep(500);
   }
  }
 }
 StreamInfo refresh(String url)throws Exception{
  String k=key(url);cache.remove(k);
  // A prefetch may still be running with the expired address. Do not join it.
  StreamInfo fresh=Extractor.info(url);
  if(Extractor.audio(fresh)!=null||!Extractor.qualities(fresh).isEmpty())cache.put(k,new Entry(fresh));
  return fresh;
 }
 StreamInfo get(String url)throws Exception{
  String k=key(url);
  Entry e=cache.get(k);if(e!=null&&SystemClock.elapsedRealtime()-e.at<TTL)return e.info;
  CompletableFuture<StreamInfo> mine=new CompletableFuture<>();
  CompletableFuture<StreamInfo> old=inFlight.putIfAbsent(k,mine);
  if(old!=null)return old.get();
  try{
   StreamInfo s=Extractor.info(url);
   if(Extractor.audio(s)!=null||!Extractor.qualities(s).isEmpty())cache.put(k,new Entry(s));
   mine.complete(s);return s;
  }catch(Exception failure){mine.completeExceptionally(failure);throw failure;}
  finally{inFlight.remove(k,mine);}
 }
}
