package com.tubeaio.personal;

/** A refusal is not evidence of expiry. Only an actually expired, explicit expiry value permits renewal. */
final class PlaybackAccessPolicy {
 private PlaybackAccessPolicy(){}
 static boolean renewalAllowed(int status,long expirySeconds,long nowMillis){
  return status==403&&expirySeconds>0&&expirySeconds<=nowMillis/1000L;
 }
 static boolean denied(int status,long expirySeconds,long nowMillis){
  return status==401||status==403&&!renewalAllowed(status,expirySeconds,nowMillis);
 }
 static boolean oneExpiryRenewalUsed(int status,int attempts){
  return status==403&&attempts>=1;
 }
}
