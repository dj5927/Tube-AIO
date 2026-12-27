package com.tubeaio.personal;
import java.net.*;
import javax.net.ssl.SSLException;
import java.util.concurrent.ExecutionException;
public final class MetadataFailureSmoke {
 private static void check(boolean yes){if(!yes)throw new AssertionError();}
 public static void main(String[] args){
  check(MetadataFailure.retryable(new ExecutionException(new MetadataFailure(new SocketTimeoutException("private"),0,false))));
  check(MetadataFailure.retryable(new MetadataFailure(new UnknownHostException("private"),0,false)));
  check(!MetadataFailure.retryable(new MetadataFailure(new SSLException("private"),0,false)));
  check(!MetadataFailure.retryable(new MetadataFailure(new SocketTimeoutException(),403,true)));
  check(!MetadataFailure.retryable(new MetadataFailure(new SocketTimeoutException(),429,true)));
  check(!MetadataFailure.retryable(new MetadataFailure(new IllegalStateException(),0,false)));
  check(!MetadataFailure.retryable(new SocketTimeoutException()));
  check(MetadataFailure.description(new MetadataFailure(new SocketTimeoutException("secret URL"),403,true)).equals("HTTP 403 / SocketTimeoutException"));
  System.out.println("PASS metadata transient-network retry and sanitized errors");
 }
}
