package com.tubeaio.personal;
public class SoundDynamicsSmoke {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  for(int rate:new int[]{44100,48000,96000}){
   SoundDynamics d=new SoundDynamics(rate);
   check(d.gainFor(1000)==1);
   double gain=1;
   for(int i=0;i<rate;i++){gain=d.gainFor(32768);check(Math.abs((int)SoundDynamics.sample((short)-32768,gain))<=29164);}
   check(gain<.7&&gain>.4);
   double compressed=gain;
   for(int i=0;i<rate;i++)gain=d.gainFor(1000);
   check(gain>compressed&&gain<=1&&gain>.95);
   d.reset();check(d.gainFor(1000)==1);
  }
  System.out.println("SoundDynamicsSmoke PASS: quiet unchanged, peak headroom, smooth compression/release");
 }
}
