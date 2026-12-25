package com.tubeaio.personal;
import java.util.Locale;

/** Public playback links only; the original service determines availability. */
final class OfficialResume {
 private OfficialResume(){}
 static long seconds(long positionMs){return Math.max(0,positionMs)/1000L;}
 static String embed(String id,long positionMs){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))throw new IllegalArgumentException("Invalid video ID");
  long s=seconds(positionMs);
  return "https://www.youtube.com/embed/"+id+(s>0?"?start="+s:"");
 }
 static String external(String id,long positionMs){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))throw new IllegalArgumentException("Invalid video ID");
  long s=seconds(positionMs);
  return "https://www.youtube.com/watch?v="+id+(s>0?"&t="+s:"");
 }
 static String time(long seconds){return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
}
