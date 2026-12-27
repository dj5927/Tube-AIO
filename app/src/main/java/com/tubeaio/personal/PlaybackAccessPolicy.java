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
 /** Independent from ordinary transport backoff. A 503/stall never consumes the
  * single renewal opportunity for a demonstrably expired grant. A refusal
  * (401, unknown or unexpired 403) remains ineligible, even on manual retry. */
 static final class ExpiryRenewalBudget {
  private boolean used;
  boolean usedFor(int status){return status==403&&used;}
  boolean begin(int status,long expirySeconds,long nowMillis){
   if(denied(status,expirySeconds,nowMillis))return false;
   if(status!=403)return true;
   if(used)return false;
   used=true;return true;
  }
  void resetAfterHealthyPlayback(){used=false;}
  void resetForNewSession(){used=false;}
 }
}
