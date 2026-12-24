package com.tubeaio.personal;
public class MusicToneSmoke {
 public static void main(String[] args){
  for(int rate:new int[]{44100,48000,96000})for(int mode=1;mode<=3;mode++){
   MusicTone tone=new MusicTone(rate,2,mode);long energy=0;
   for(int n=0;n<rate;n++){
    short sample=(short)Math.round(32000*Math.sin(2*Math.PI*100*n/rate));
    short out=tone.process(sample,0);energy+=(long)out*out;
    if(Math.abs((int)out)>32700||tone.process((short)0,1)!=0)throw new AssertionError();
   }
   if(energy==0)throw new AssertionError();
  }
  System.out.println("MusicToneSmoke PASS: bounded samples, independent channels");
 }
}
