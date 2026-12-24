package com.tubeaio.personal;

public final class CaptionTimelineSmoke {
 private static void check(boolean condition,String message){
  if(!condition)throw new AssertionError(message);
 }
 public static void main(String[] args)throws Exception{
  String sample="<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>"+
    "<p begin=\"00:00:02.000\" end=\"00:00:04.500\"><span>Hello &amp; welcome.</span><br/><span>Second line.</span></p>"+
    "<p begin=\"500ms\" dur=\"1.5s\">First cue</p>"+
    "<p begin=\"3s\" end=\"5s\">Overlap</p>"+
    "<p begin=\"7s\" end=\"6s\">Invalid</p></div></body></tt>";
  CaptionTimeline timeline=CaptionTimeline.parse(sample);
  check(timeline.size()==3,"valid cues only");
  check(timeline.active(499).isEmpty(),"before first cue");
  check(timeline.active(500).get(0).text().equals("First cue"),"offset start and duration");
  check(timeline.active(2000).get(0).text().equals("Hello & welcome.\nSecond line."),"TTML entity and span/br");
  check(timeline.active(3200).size()==2,"overlap");
  check(timeline.active(4500).size()==1,"exclusive end");
  check(timeline.active(5000).isEmpty(),"after last cue");
  check(timeline.active(800).get(0).text().equals("First cue"),"seek backward");
  check(timeline.next(500)==1,"next cue");
  check(CaptionTimeline.millis("01:02:03.125")==3723125,"clock format");
  check(CaptionTimeline.millis("NaNs")==-1,"invalid clock");
  boolean rejected=false;
  try{CaptionTimeline.parse("<!DOCTYPE tt [<!ENTITY evil SYSTEM 'file:///test'>]><tt/>");}catch(Exception expected){rejected=true;}
  check(rejected,"reject external entities");
  System.out.println("PASS: caption timeline timing, overlap, seek, text and XML safety");
 }
}
