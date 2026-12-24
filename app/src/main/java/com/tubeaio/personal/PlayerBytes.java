package com.tubeaio.personal;
import android.content.Context;
import android.net.Uri;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.datasource.*;
import androidx.media3.datasource.cache.*;
import androidx.media3.common.util.UnstableApi;
import java.io.File;

@UnstableApi
final class PlayerBytes {
 private static final long CACHE_LIMIT=128L*1024*1024;
 private static final int PREFIX=768*1024;
 private static SimpleCache cache;
 private static HttpDataSource.Factory network;
 private static boolean modernDisabled;
 private static boolean modernActive;
 private static volatile CacheWriter writing;
 private static long ticket;
 private PlayerBytes(){}
 private static synchronized SimpleCache cache(Context c){
  if(cache!=null)return cache;
  try{
   Context app=c.getApplicationContext();
   cache=new SimpleCache(new File(app.getCacheDir(),"playback-window"),new LeastRecentlyUsedCacheEvictor(CACHE_LIMIT),new StandaloneDatabaseProvider(app));
   return cache;
  }catch(RuntimeException e){return null;}
 }
 private static DefaultHttpDataSource.Factory legacy(){
  return new DefaultHttpDataSource.Factory().setUserAgent("Mozilla/5.0").setConnectTimeoutMs(11000).setReadTimeoutMs(12500);
 }
 static synchronized HttpDataSource.Factory http(Context c){
  if(network!=null)return network;
  if(!modernDisabled&&android.os.Build.VERSION.SDK_INT>=34&&
      android.os.ext.SdkExtensions.getExtensionVersion(android.os.Build.VERSION_CODES.S)>=7){
   try{
    network=ModernHttp.create(c.getApplicationContext());modernActive=true;
    android.util.Log.i("TubeNetwork","HttpEngine initialized; HTTP/2 and QUIC enabled");
    return network;
   }catch(RuntimeException|LinkageError e){modernDisabled=true;}
  }
  modernActive=false;network=legacy();
  android.util.Log.i("TubeNetwork","DefaultHttpDataSource");
  return network;
 }
 static synchronized boolean useLegacyAfterFailure(){
  if(!modernActive)return false;
  modernDisabled=true;modernActive=false;network=legacy();
  cancel();android.util.Log.w("TubeNetwork","Transport fallback to DefaultHttpDataSource");
  return true;
 }
 // The only caller checks API 34 and S extension 7 before class loading.
 @android.annotation.SuppressLint("NewApi")
 private static final class ModernHttp {
  private static android.net.http.HttpEngine engine;
  static HttpDataSource.Factory create(Context c){
   if(engine==null)engine=new android.net.http.HttpEngine.Builder(c)
      .setEnableHttp2(true).setEnableQuic(true)
      .setEnableHttpCache(android.net.http.HttpEngine.Builder.HTTP_CACHE_DISABLED,0).build();
   return new HttpEngineDataSource.Factory(engine,Runnable::run)
      .setUserAgent("Mozilla/5.0").setConnectionTimeoutMs(11000).setReadTimeoutMs(12500);
  }
 }
 static DataSource.Factory source(Context c){
  SimpleCache s=cache(c);
  if(s==null)return http(c);
  return new CacheDataSource.Factory().setCache(s).setUpstreamDataSourceFactory(http(c)).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
 }
 static synchronized long epoch(){return ticket;}
 static synchronized void cancel(){
  ++ticket;
  CacheWriter w=writing;
  if(w!=null)w.cancel();
 }
 static void warm(Context c,String address,long expected){
  warmRange(c,address,0,PREFIX,expected);
 }
 static void warmRange(Context c,String address,long position,long length,long expected){
  if(PlaybackPriority.urgent()||address==null||!address.startsWith("https://"))return;
  SimpleCache s=cache(c);
  if(s==null||length<=0||s.isCached(address,position,length))return;
  CacheDataSource.Factory f=new CacheDataSource.Factory().setCache(s).setUpstreamDataSourceFactory(http(c)).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
  DataSpec spec=new DataSpec.Builder().setUri(Uri.parse(address)).setPosition(position).setLength(length).build();
  CacheWriter writer=new CacheWriter(f.createDataSourceForDownloading(),spec,null,null);
  synchronized(PlayerBytes.class){if(expected!=ticket||PlaybackPriority.urgent())return;writing=writer;}
  try{
   writer.cache();
   android.util.Log.d("TubeTiming","prepared media prefix <= "+PREFIX+" bytes");
  }catch(Exception ignored){}finally{synchronized(PlayerBytes.class){if(writing==writer)writing=null;}}
 }
}

