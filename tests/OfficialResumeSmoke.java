package com.tubeaio.personal;
public final class OfficialResumeSmoke {
 private static void check(boolean x){if(!x)throw new AssertionError();}
 public static void main(String[] args){
  String id="aqz-KE-bpKQ";
  check(OfficialResume.embed(id,59858).equals("https://www.youtube.com/embed/"+id+"?start=59"));
  check(OfficialResume.external(id,59858).equals("https://www.youtube.com/watch?v="+id+"&t=59"));
  check(OfficialResume.seconds(-1)==0);
  check(OfficialResume.embed(id,0).endsWith(id));
  check(OfficialResume.time(59).equals("0:59"));
  try{OfficialResume.embed("bad/id",1);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("PASS public official player resume links");
 }
}
