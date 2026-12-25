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
  check(PlaybackAccessPolicy.oneExpiryRenewalUsed(403,1)&&!PlaybackAccessPolicy.oneExpiryRenewalUsed(503,1),"single expiry renewal");
  System.out.println("PASS access refusal, explicit expiry, and retry separation");
 }
}
