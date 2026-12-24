package com.tubeaio.personal;

import java.util.NavigableSet;

/** Select only already validated, playable quality keys. */
final class ShortHdrPolicy {
 private ShortHdrPolicy(){}
 static int preferHdr(NavigableSet<Integer> keys,int quality){
  if(quality!=720&&quality!=2)return -1;
  if(keys.contains(10720))return 10720;
  if(keys.contains(11080))return 11080;
  return -1;
 }
 static int sdr(NavigableSet<Integer> keys,int maximum){
  Integer key=keys.floor(Math.min(maximum,9999));
  return key==null?-1:key;
 }
}
