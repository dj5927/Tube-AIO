package com.tubeaio.personal;
import java.util.List;
final class MusicLyricLinesSmoke {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  var cue=MusicLyricLines.parseLrc("[00:00.50]First\n[00:02.25]Second\n[00:04.000][00:08.000]Third");
  check(cue.size()==4);check(MusicLyricLines.current(cue,100).isEmpty());
  check(MusicLyricLines.current(cue,500).equals("First"));
  check(MusicLyricLines.current(cue,2250).equals("Second"));
  check(MusicLyricLines.current(cue,8000).equals("Third"));
  check(MusicLyricLines.current(cue,13500).isEmpty());
  check(MusicLyricLines.twoLines("a\nb\nc").equals("a\nb"));
  var duplicates=new CaptionTimeline(List.of(new CaptionTimeline.Cue(0,5000,"first\nsecond"),new CaptionTimeline.Cue(0,5000,"first\nthird")));
  check(MusicLyricLines.current(duplicates,1000).equals("first\nsecond"));
  System.out.println("PASS timed LRC and maximum two distinct lyric lines");
 }
}