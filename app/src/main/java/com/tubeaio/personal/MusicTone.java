package com.tubeaio.personal;

/** Small three-band parametric EQ. Filter state is independent for each channel. */
final class MusicTone {
 static final int ORIGINAL=0,CLARITY=1,BASS=2,WARM=3;
 private final Biquad[][] filters;
 private final double headroom;
 MusicTone(int rate,int channels,int preset){
  double[] gain=preset==CLARITY?new double[]{-1,1.5,2}:preset==BASS?new double[]{3,0,-.5}:new double[]{1.5,-1,-1.5};
  headroom=Math.pow(10,-(Math.max(0,gain[0])+Math.max(0,gain[1])+Math.max(0,gain[2])+1.5)/20);
  filters=new Biquad[channels][3];
  for(int ch=0;ch<channels;ch++){
   filters[ch][0]=new Biquad(rate,100,gain[0],.7);
   filters[ch][1]=new Biquad(rate,1800,gain[1],.85);
   filters[ch][2]=new Biquad(rate,Math.min(6500,rate*.35),gain[2],.75);
  }
 }
 short process(short value,int channel){
  double x=value*headroom;
  for(Biquad f:filters[channel])x=f.apply(x);
  return (short)Math.round(Math.max(-32700,Math.min(32700,x)));
 }
 private static final class Biquad {
  double b0,b1,b2,a1,a2,z1,z2;
  Biquad(int rate,double hz,double db,double q){
   double a=Math.pow(10,db/40),w=2*Math.PI*hz/rate,alpha=Math.sin(w)/(2*q),a0=1+alpha/a;
   b0=(1+alpha*a)/a0;b1=-2*Math.cos(w)/a0;b2=(1-alpha*a)/a0;a1=b1;a2=(1-alpha/a)/a0;
  }
  double apply(double x){double y=b0*x+z1;z1=b1*x-a1*y+z2;z2=b2*x-a2*y;return y;}
 }
}
