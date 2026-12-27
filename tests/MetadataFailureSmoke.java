package com.tubeaio.personal;
import java.net.*;
import javax.net.ssl.SSLException;
import java.util.concurrent.ExecutionException;
public final class MetadataFailureSmoke {
 private static void check(boolean yes){if(!yes)throw new AssertionError();}
 private static MetadataFailure failure(Throwable cause,int code){
  var t=new MetadataTrace();t.begin("/player");if(code!=0)t.response(code,false,false);
  return new MetadataFailure(cause,t);
 }
 public static void main(String[] args){
  check(MetadataFailure.retryable(new ExecutionException(failure(new SocketTimeoutException("private"),0))));
  check(MetadataFailure.retryable(failure(new UnknownHostException("private"),0)));
  check(!MetadataFailure.retryable(failure(new SSLException("private"),0)));
  check(!MetadataFailure.retryable(failure(new SocketTimeoutException(),403)));
  check(!MetadataFailure.retryable(failure(new SocketTimeoutException(),429)));
  check(!MetadataFailure.retryable(failure(new IllegalStateException(),0)));
  check(!MetadataFailure.retryable(new SocketTimeoutException()));
  check(MetadataFailure.description(failure(new SocketTimeoutException("secret URL"),403)).equals("HTTP 403 / FETCH / DENIED"));
  System.out.println("PASS metadata transient-network retry and sanitized errors");
 }
}
