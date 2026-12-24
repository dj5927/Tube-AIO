package com.tubeaio.personal;

import java.util.*;
import org.schabi.newpipe.extractor.stream.*;

final class VideoModes {
 static final int HIGHEST=0, ADAPTIVE=1;
 static String[] labels(){return new String[]{UiText.t(R.string.ui_auto_best),UiText.t(R.string.ui_adaptive_quality)};}
 private VideoModes(){}
 static VideoStream fallback(StreamInfo info){
  SortedSet<Integer> q=Extractor.qualities(info);
  int at=0;
  for(int n:q){if(n<=480)at=n;else break;}
  return Extractor.video(info,at==0&&!q.isEmpty()?q.first():at);
 }
 // A DASH adaptation set must contain switch-compatible, indexed video tracks.
 // Audio is kept separately, so a video rendition change does not downgrade it.
 static String manifest(StreamInfo info){
  if(info.getDuration()<=0)return null;
  TreeMap<Integer,VideoStream> rungs=new TreeMap<>();
  for(VideoStream v:info.getVideoOnlyStreams()){
   if(!Extractor.direct(v)||v.getCodec()==null||!v.getCodec().startsWith("avc1.")||
       v.getWidth()<=0||v.getHeight()<=0||v.getBitrate()<=0||
       v.getInitStart()<0||v.getInitEnd()<v.getInitStart()||
       v.getIndexStart()<0||v.getIndexEnd()<=v.getIndexStart())continue;
   int h=Extractor.height(v);VideoStream previous=rungs.get(h);
   if(previous==null||v.getBitrate()<previous.getBitrate())rungs.put(h,v);
  }
  if(rungs.size()<2)return null;
  long duration=info.getDuration()*1000;
  var top=rungs.lastEntry().getValue().getItagItem();
  if(top!=null&&top.getApproxDurationMs()>0&&Math.abs(top.getApproxDurationMs()-duration)<2500)
   duration=top.getApproxDurationMs();
  StringBuilder xml=new StringBuilder(4096);
  xml.append("<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" minBufferTime=\"PT1.5S\" mediaPresentationDuration=\"PT")
    .append(duration/1000.0).append("S\"><Period start=\"PT0S\"><AdaptationSet mimeType=\"video/mp4\" contentType=\"video\" segmentAlignment=\"true\" startWithSAP=\"1\">");
  for(VideoStream v:rungs.values()){
   xml.append("<Representation id=\"").append(v.getItag()).append("\" bandwidth=\"").append(v.getBitrate())
    .append("\" codecs=\"").append(escape(v.getCodec())).append("\" width=\"").append(v.getWidth())
    .append("\" height=\"").append(v.getHeight()).append("\"");
   if(v.getFps()>0)xml.append(" frameRate=\"").append(v.getFps()).append("\"");
   xml.append("><BaseURL>").append(escape(v.getContent())).append("</BaseURL><SegmentBase indexRange=\"")
    .append(v.getIndexStart()).append('-').append(v.getIndexEnd()).append("\"><Initialization range=\"")
    .append(v.getInitStart()).append('-').append(v.getInitEnd()).append("\"/></SegmentBase></Representation>");
  }
  return xml.append("</AdaptationSet></Period></MPD>").toString();
 }
 static String segmented(StreamInfo info,Stream stream){
  if(stream==null||info.getDuration()<=0||!Extractor.direct(stream))return null;
  try{
   return org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
       .fromProgressiveStreamingUrl(stream.getContent(),stream.getItagItem(),info.getDuration());
  }catch(Exception ignored){return null;}
 }
 private static String escape(String value){return value.replace("&","&amp;").replace("<","&lt;").replace("\"","&quot;");}
}
