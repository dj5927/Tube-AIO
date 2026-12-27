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
 interface Loader { StreamInfo load(String url)throws Exception; }
 private final Loader loader;
 private final java.util.function.Predicate<StreamInfo> cacheable;
 private final java.util.HashMap<String,CompletableFuture<StreamInfo>> inFlight=new java.util.HashMap<>();
 private final LruCache<String,Boolean> invalidated=new LruCache<>(32);
 StreamWarmup(){this(Extractor::info,s->Extractor.audio(s)!=null||!Extractor.qualities(s).isEmpty());}
 StreamWarmup(Loader loader,java.util.function.Predicate<StreamInfo> cacheable){this.loader=loader;this.cacheable=cacheable;}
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
 synchronized void invalidate(String url){String k=key(url);cache.remove(k);inFlight.remove(k);invalidated.put(k,true);}
 StreamInfo loadForPlayback(android.content.Context context,String url,boolean refresh)throws Exception{
  synchronized(this){boolean stale=invalidated.remove(key(url))!=null;refresh=refresh||stale;}
  long started=SystemClock.elapsedRealtime();
  for(int attempt=1;;attempt++){
   try{
    StreamInfo result=refresh?refresh(url):get(url);
    PlaybackDiagnostics.add(context,"METADATA_READY attempt="+attempt+" elapsed_ms="+(SystemClock.elapsedRealtime()-started)+" sdk="+android.os.Build.VERSION.SDK_INT);
    return result;
   }catch(Exception failure){
    boolean retry=attempt==1&&!Thread.currentThread().isInterrupted()&&MetadataFailure.retryable(failure);
    PlaybackDiagnostics.add(context,"METADATA_FAILED attempt="+attempt+" elapsed_ms="+(SystemClock.elapsedRealtime()-started)+" sdk="+android.os.Build.VERSION.SDK_INT+" "+MetadataFailure.diagnostics(failure)+" retry="+retry);
    if(!retry)throw failure;
    Thread.sleep(500);
   }
  }
 }
 StreamInfo refresh(String url)throws Exception{
  String k=key(url);var mine=new CompletableFuture<StreamInfo>();
  synchronized(this){cache.remove(k);inFlight.put(k,mine);}
  // Fresh user selection or a permitted refresh never joins obsolete prefetch.
  return load(url,k,mine);
 }
 StreamInfo get(String url)throws Exception{
  String k=key(url);var mine=new CompletableFuture<StreamInfo>();CompletableFuture<StreamInfo> old;
  synchronized(this){
   Entry e=cache.get(k);if(e!=null&&SystemClock.elapsedRealtime()-e.at<TTL)return e.info;
   old=inFlight.get(k);if(old==null)inFlight.put(k,mine);
  }
  if(old!=null)return old.get();
  return load(url,k,mine);
 }
 private StreamInfo load(String url,String k,CompletableFuture<StreamInfo> mine)throws Exception{
  try{
   StreamInfo s=loader.load(url);
   synchronized(this){if(inFlight.get(k)==mine&&cacheable.test(s))cache.put(k,new Entry(s));}
   mine.complete(s);return s;
  }catch(Exception failure){mine.completeExceptionally(failure);throw failure;}
  finally{synchronized(this){inFlight.remove(k,mine);}}
 }
}
