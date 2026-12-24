package com.tubeaio.personal;

import java.util.*;
import org.schabi.newpipe.extractor.stream.*;

/** Actual available formats, never invent a resolution or an exact file size. */
@androidx.media3.common.util.UnstableApi
final class DownloadChoices {
 record Choice(int height,Stream direct,VideoStream video,AudioStream audio,long estimatedBytes){
  boolean joined(){return video!=null&&audio!=null;}
 }
 private DownloadChoices(){}
 static List<Choice> forVideo(StreamInfo info,String active){
  TreeMap<Integer,Choice> choices=new TreeMap<>();
  AudioStream audio=VideoDownload.m4a(info,active);
  for(VideoStream v:info.getVideoStreams()){
   if(!Extractor.direct(v)||v.isVideoOnly()||v.getFormat()==null||!"mp4".equals(v.getFormat().getSuffix()))continue;
   int h=Extractor.height(v);if(h<=0)continue;
   Choice candidate=new Choice(h,v,null,null,estimate(info.getDuration(),v.getBitrate()));
   Choice old=choices.get(h);
   if(old==null||v.getFps()>((VideoStream)old.direct()).getFps())choices.put(h,candidate);
  }
  if(audio!=null)for(VideoStream v:info.getVideoOnlyStreams()){
   if(!Extractor.direct(v)||v.getFormat()==null||!"mp4".equals(v.getFormat().getSuffix())||v.getCodec()!=null&&!v.getCodec().startsWith("avc"))continue;
   int h=Extractor.height(v);if(h<=0)continue;
   Choice old=choices.get(h);
   if(old!=null&&old.direct()!=null&&active==null)continue;
   if(old!=null&&old.joined()&&old.video().getFps()>=v.getFps()&&old.video().getBitrate()>=v.getBitrate())continue;
   long bitrate=Math.max(0,v.getBitrate())+Math.max(0,AudioTracks.bitrate(audio))*1000L;
   choices.put(h,new Choice(h,null,v,audio,estimate(info.getDuration(),bitrate)));
  }
  return new ArrayList<>(choices.descendingMap().values());
 }
 static Choice forAudio(StreamInfo info,String active){
  AudioStream a=AudioTracks.pick(info,active);
  return a==null?null:new Choice(0,a,null,null,estimate(info.getDuration(),AudioTracks.bitrate(a)*1000L));
 }
 static int recommended(List<Choice> choices){
  for(int i=0;i<choices.size();i++)if(choices.get(i).height()<=720)return i;
  return choices.size()-1;
 }
 private static long estimate(long seconds,long bps){
  return seconds>0&&bps>0&&seconds<864000?seconds*bps/8:-1;
 }
}
