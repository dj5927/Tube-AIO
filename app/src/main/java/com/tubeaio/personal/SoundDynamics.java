package com.tubeaio.personal;

/** Gentle stereo-linked compression with headroom, no added gain. */
final class SoundDynamics {
 static final double CEILING=0.89;
 private double gain=1, envelope=0,attack,release,peakRelease;
 SoundDynamics(int sampleRate){
  int rate=Math.max(8000,sampleRate);
  attack=1-Math.exp(-1.0/(rate*.008));
  release=1-Math.exp(-1.0/(rate*.20));
  peakRelease=1-Math.exp(-1.0/(rate*.045));
 }
 void reset(){gain=1;envelope=0;}
 double gainFor(int peak){
  double level=Math.min(1.0,peak/32768.0);
  envelope=level>envelope?level:envelope+(level-envelope)*peakRelease;
  // Above -10 dBFS, compress gradually rather than hard clipping.
  double desired=envelope<=.32?1:(.32+(envelope-.32)/2.4)/envelope;
  gain+=(desired-gain)*(desired<gain?attack:release);
  return Math.min(gain,level>CEILING?CEILING/level:1);
 }
 static short sample(short value,double gain){
  return (short)Math.max(Short.MIN_VALUE,Math.min(Short.MAX_VALUE,Math.round(value*gain)));
 }
}
