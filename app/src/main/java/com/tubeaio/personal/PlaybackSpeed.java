package com.tubeaio.personal;

/** Playback speed policy shared by the player and the speed menu. */
final class PlaybackSpeed {
 static final float MIN=.5f, MAX=3f, HOLD=3f;
 static final int COUNT=11;
 static float normalize(float v){
  if(!Float.isFinite(v))return 1f;
  return Math.max(MIN,Math.min(MAX,Math.round(v*4f)/4f));
 }
 static float at(int i){return MIN+Math.max(0,Math.min(COUNT-1,i))*.25f;}
 static int index(float v){return Math.round((normalize(v)-MIN)*4f);}
 static String label(float v){
  float s=normalize(v);
  return java.math.BigDecimal.valueOf(s).stripTrailingZeros().toPlainString()+"×";
 }
}
