package com.tubeaio.personal;
import java.util.*;
import java.util.regex.*;
/** Show at most two lines from provided timed text. */
final class MusicLyricLines {
 private static final Pattern LRC=Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
 private MusicLyricLines(){}
 static CaptionTimeline parseLrc(String text){
  TreeMap<Long,String> start=new TreeMap<>();
  if(text!=null)for(String line:text.split("\\R")){
   Matcher m=LRC.matcher(line);ArrayList<Long> times=new ArrayList<>();int end=0;
   while(m.find()){
    if(m.start()!=end)break;
    int minute=Integer.parseInt(m.group(1)),second=Integer.parseInt(m.group(2));
    String frac=m.group(3);int ms=frac==null?0:Integer.parseInt((frac+"000").substring(0,3));
    if(second<60)times.add(minute*60000L+second*1000L+ms);
    end=m.end();
   }
   String lyric=line.substring(Math.min(end,line.length())).strip();
   if(!lyric.isBlank())for(long time:times)if(start.size()<3000)start.put(time,lyric);
  }
  ArrayList<CaptionTimeline.Cue> cues=new ArrayList<>();
  for(var pair:start.entrySet()){
   Long next=start.higherKey(pair.getKey());cues.add(new CaptionTimeline.Cue(pair.getKey(),next==null?pair.getKey()+5000:next,pair.getValue()));
  }
  return new CaptionTimeline(cues);
 }
 static String current(CaptionTimeline timeline,long position){
  if(timeline==null)return "";
  LinkedHashSet<String> lines=new LinkedHashSet<>();
  for(var cue:timeline.active(position))for(String line:cue.text().split("\\R")){
   String trimmed=line.strip();if(!trimmed.isBlank())lines.add(trimmed);
  }
  return twoLines(String.join("\n",lines));
 }
 static String twoLines(String text){
  if(text==null)return "";
  return java.util.Arrays.stream(text.split("\\R")).map(String::strip).filter(s->!s.isBlank()).limit(2).collect(java.util.stream.Collectors.joining("\n"));
 }
}