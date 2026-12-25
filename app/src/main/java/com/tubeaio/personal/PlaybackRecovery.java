package com.tubeaio.personal;

import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy;

/** Bounded retries for transport failures; stale addresses require fresh stream metadata. */
@UnstableApi
final class PlaybackRecovery {
 private PlaybackRecovery(){}
 static int status(Throwable error){
  for(int i=0;error!=null&&i<12;i++,error=error.getCause())
   if(error instanceof HttpDataSource.InvalidResponseCodeException http)return http.responseCode;
  return 0;
 }
 static boolean stale(int code){return code==401||code==403||code==404||code==410||code==416;}
 static long requestExpiry(Throwable error){
  for(int i=0;error!=null&&i<12;i++,error=error.getCause())
   if(error instanceof HttpDataSource.InvalidResponseCodeException http&&http.dataSpec!=null)
    return PlaybackDiagnosticPolicy.expirySeconds(http.dataSpec.uri.toString());
  return -1;
 }
 static boolean accessDenied(Throwable error){return PlaybackAccessPolicy.denied(status(error),requestExpiry(error),System.currentTimeMillis());}
 static String requestExpiryRemaining(Throwable error){long at=requestExpiry(error);return at<0?"unknown":Long.toString(at-System.currentTimeMillis()/1000L);}
 static boolean transientStatus(int code){return code==408||code==425||code==429||code>=500&&code<=599;}
 static boolean transport(PlaybackException e){
  if(e==null||accessDenied(e))return false;
  int code=status(e);
  if(code!=0)return stale(code)||transientStatus(code);
  return e.errorCode==PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
      ||e.errorCode==PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
      ||e.errorCode==PlaybackException.ERROR_CODE_IO_UNSPECIFIED
      ||e.errorCode==PlaybackException.ERROR_CODE_TIMEOUT;
 }
 static final class LoadPolicy extends DefaultLoadErrorHandlingPolicy {
  LoadPolicy(){super(3);}
  @Override public long getRetryDelayMsFor(LoadErrorHandlingPolicy.LoadErrorInfo info){
   int code=status(info.exception);
   if(stale(code))return C.TIME_UNSET;
   if(transientStatus(code)){
    if(info.errorCount>3)return C.TIME_UNSET;
    return code==429?4000L*info.errorCount:500L<<Math.max(0,info.errorCount-1);
   }
   return super.getRetryDelayMsFor(info);
  }
 }
}
