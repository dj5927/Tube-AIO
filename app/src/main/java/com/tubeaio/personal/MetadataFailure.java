package com.tubeaio.personal;

import java.io.*;
import java.net.*;
import javax.net.ssl.SSLException;

/** A metadata error report containing only a numeric HTTP status and exception type. */
final class MetadataFailure extends IOException {
 private static final long serialVersionUID=1L;
 final int http;
 final boolean rejected;
 MetadataFailure(Throwable cause,int http,boolean rejected){
  super("Metadata request failed",cause);this.http=http;this.rejected=rejected;
 }
 static MetadataFailure find(Throwable error){
  for(int i=0;error!=null&&i<16;i++,error=error.getCause())if(error instanceof MetadataFailure m)return m;
  return null;
 }
 static int status(Throwable error){var m=find(error);return m==null?0:m.http;}
 static boolean retryable(Throwable error){
  var m=find(error);
  if(m==null||m.rejected||m.http!=0)return false;
  boolean transientNetwork=false;
  for(int i=0;error!=null&&i<16;i++,error=error.getCause()){
   if(error instanceof SSLException||error instanceof InterruptedException||error instanceof java.util.concurrent.CancellationException)return false;
   if(error instanceof SocketTimeoutException||error instanceof UnknownHostException||error instanceof ConnectException||error instanceof NoRouteToHostException)transientNetwork=true;
  }
  return transientNetwork;
 }
 static String label(Throwable error){
  Throwable last=error;
  for(int i=0;error!=null&&i<16;i++,error=error.getCause())last=error;
  String type=last==null?"unknown":last.getClass().getSimpleName();
  return type.isEmpty()?"unknown":type;
 }
 static String description(Throwable error){int code=status(error);return code>0?"HTTP "+code+" / "+label(error):label(error);}
}
