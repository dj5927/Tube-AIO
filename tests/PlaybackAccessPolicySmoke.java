package com.tubeaio.personal;
public final class PlaybackAccessPolicySmoke {
 private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
 public static void main(String[] args){
  long now=1_800_000_000_000L;
  check(PlaybackAccessPolicy.denied(403,1_800_021_598L,now),"unexpired 403 is refusal");
  check(PlaybackAccessPolicy.denied(403,-1,now),"unknown expiry is refusal");
  check(PlaybackAccessPolicy.denied(401,1_799_999_999L,now),"authentication required");
  check(PlaybackAccessPolicy.renewalAllowed(403,1_799_999_999L,now),"known expired URL");
  check(!PlaybackAccessPolicy.renewalAllowed(403,1_800_000_001L,now),"not expired");
  check(!PlaybackAccessPolicy.denied(503,-1,now)&&!PlaybackAccessPolicy.denied(429,-1,now),"transient errors separate");
  var budget=new PlaybackAccessPolicy.ExpiryRenewalBudget();
  check(budget.begin(503,-1,now),"ordinary transient retry");
  check(budget.begin(0,-1,now),"ordinary buffering retry");
  check(!budget.usedFor(403),"ordinary recovery did not consume expiry allowance");
  check(!budget.begin(401,1_799_999_999L,now),"401 never allowed");
  check(!budget.begin(403,-1,now),"unknown expiry never allowed");
  check(!budget.begin(403,1_800_000_001L,now),"unexpired refusal never allowed");
  check(budget.begin(403,1_799_999_999L,now),"one demonstrated expired grant renewal");
  check(budget.usedFor(403),"single expiry allowance consumed");
  check(!budget.begin(403,1_799_999_999L,now),"no duplicate expiry renewal");
  check(budget.begin(503,-1,now),"ordinary retry separate from expiry allowance");
  check(!budget.begin(403,1_799_999_999L,now),"ordinary retry cannot reset allowance");
  budget.resetAfterHealthyPlayback();
  check(!budget.begin(403,-1,now),"healthy playback cannot authorize refusal");
  check(budget.begin(403,1_799_999_999L,now),"later explicitly expired grant after healthy playback");
  budget.resetForNewSession();
  check(!budget.usedFor(403),"new session resets ledger");
  check(!budget.begin(403,1_800_000_001L,now),"new session cannot authorize refusal");
  System.out.println("PASS access refusal, explicit expiry, and retry separation");
 }
}
