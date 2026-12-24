package com.tubeaio.personal;
import java.util.*;
public final class ShortHdrPolicySmoke {
 static NavigableSet<Integer> keys(Integer... values){return new TreeSet<>(Arrays.asList(values));}
 static void eq(int actual,int expected){if(actual!=expected)throw new AssertionError(actual+" != "+expected);}
 public static void main(String[] args){
  for(int mode:new int[]{720,2}){
   eq(ShortHdrPolicy.preferHdr(keys(360,720,1080,10720,11080,12160),mode),10720);
   eq(ShortHdrPolicy.preferHdr(keys(360,720,1080,11080),mode),11080);
   eq(ShortHdrPolicy.preferHdr(keys(720,1080,10480,12160),mode),-1);
   eq(ShortHdrPolicy.preferHdr(keys(360,720,1080),mode),-1);
   eq(ShortHdrPolicy.preferHdr(keys(),mode),-1);
  }
  eq(ShortHdrPolicy.preferHdr(keys(10720,11080),480),-1);
  eq(ShortHdrPolicy.preferHdr(keys(10720,11080),1080),-1);
  eq(ShortHdrPolicy.preferHdr(keys(10720,11080),11080),-1);
  eq(ShortHdrPolicy.sdr(keys(360,480,720,1080,11080),720),720);
  eq(ShortHdrPolicy.sdr(keys(360,480,1080,11080),720),480);
  eq(ShortHdrPolicy.sdr(keys(1080,11080),720),-1);
  eq(ShortHdrPolicy.sdr(keys(10720,11080),720),-1);
  System.out.println("ShortHdrPolicySmoke PASS: 720 HDR first, 1080 HDR exception, SDR cap and manual modes");
 }
}
