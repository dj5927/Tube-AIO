package com.tubeaio.personal;
public class VideoLinkSmoke {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  String base="https://www.youtube.com/watch?v=jNQXAC9IVRw";
  check(VideoLink.parse(base+"&t=39").milliseconds()==39000);
  check(VideoLink.parse(base+"&t=1h5m42s").milliseconds()==3942000);
  check(VideoLink.parse("https://youtu.be/jNQXAC9IVRw?t=634s").milliseconds()==634000);
  check(VideoLink.parse(base+"#t=01:05:42").milliseconds()==3942000);
  check(VideoLink.parse("https://www.youtube.com/embed/jNQXAC9IVRw?start=20").milliseconds()==20000);
  check(VideoLink.parse("https://www.youtube.com/shorts/jNQXAC9IVRw").shorts());
  check(VideoLink.parse("https://music.youtube.com/watch?v=jNQXAC9IVRw").music());
  check(VideoLink.parse(base).milliseconds()==-1);
  check(VideoLink.millis("10:34")==634000);
  check(VideoLink.millis("00:00")==0);
  check(VideoLink.millis("1:60")==-1);
  check(VideoLink.millis("999999999999999h")==-1);
  check(VideoLink.parse("https://youtube.com.evil.test/watch?v=jNQXAC9IVRw")==null);
  check(VideoLink.parse("https://www.youtube.com/@Blender")==null);
  check(VideoLink.parse("https://evil.test/watch?v=jNQXAC9IVRw")==null);
  check(VideoLink.parse("https://youtube.com@evil.test/watch?v=jNQXAC9IVRw")==null);
  check(VideoLink.TIMECODE.matcher("01:05:42 chapter").find());
  check(!VideoLink.TIMECODE.matcher("12:99").find());
  System.out.println("VideoLinkSmoke PASS");
 }
}
