package com.tubeaio.personal;

import java.util.*;
import org.schabi.newpipe.extractor.stream.*;

final class VideoModes {
 static final int HIGHEST=0, ADAPTIVE=1;
 static final int SHORT_AUTO=2, SHORT_DEFAULT=720, SHORT_AUTO_MAX=1080;
 static final int HDR_OFFSET=10000;
 static String[] labels(){return new String[]{UiText.t(R.string.ui_auto_best),UiText.t(R.string.ui_adaptive_quality)};}
 private VideoModes(){}
 static TreeMap<Integer,VideoStream> available(StreamInfo info){
  TreeMap<Integer,VideoStream> result=new TreeMap<>();
  List<VideoStream> all=new ArrayList<>();all.addAll(info.getVideoStreams());all.addAll(info.getVideoOnlyStreams());
  boolean audio=Extractor.audio(info)!=null;
  Comparator<VideoStream> rank=Comparator.comparingInt((VideoStream v)->VideoCapabilities.hdrHint(v)?1:0)
      .thenComparingInt(VideoStream::getFps).thenComparingInt(v->"avc".equals(VideoCapabilities.codecFamily(v))?1:0)
      .thenComparingInt(VideoStream::getBitrate);
  for(VideoStream v:all){
   int h=Extractor.height(v);
   if(h<=0||!Extractor.direct(v)||(v.isVideoOnly()&&!audio)||!VideoCapabilities.supported(v))continue;
   result.merge(h+(VideoCapabilities.hdrHint(v)?HDR_OFFSET:0),v,(a,b)->rank.compare(a,b)>=0?a:b);
  }
  return result;
 }
 static VideoStream fixed(StreamInfo info,int height){
  var choices=available(info);VideoStream exact=choices.get(height);
  if(exact!=null)return exact;
  var entry=choices.headMap(HDR_OFFSET,false).floorEntry(height%HDR_OFFSET);
  if(entry==null)entry=choices.headMap(HDR_OFFSET,false).firstEntry();
  return entry==null?highest(info):entry.getValue();
 }
 static String diagnostics(StreamInfo info){
  int hdr=0,usable=0,max=0;
  List<VideoStream> all=new ArrayList<>();all.addAll(info.getVideoStreams());all.addAll(info.getVideoOnlyStreams());
  for(VideoStream v:all){
   if(!Extractor.direct(v))continue;
   max=Math.max(max,Extractor.height(v));
   if(VideoCapabilities.hdrHint(v)){hdr++;if(VideoCapabilities.supported(v))usable++;}
  }
  return UiText.t(R.string.hdr_display)+": "+UiText.t(VideoCapabilities.hdrDisplay()?R.string.hdr_supported:R.string.hdr_unavailable)
    +"\n"+UiText.t(R.string.hdr_tracks)+": "+hdr
    +"\n"+UiText.t(R.string.hdr_usable)+": "+usable
    +"\n"+UiText.t(R.string.hdr_max)+": "+max+"p";
 }
 static VideoStream highest(StreamInfo info){
  List<VideoStream> all=new ArrayList<>();all.addAll(info.getVideoStreams());all.addAll(info.getVideoOnlyStreams());
  boolean audio=Extractor.audio(info)!=null;
  return all.stream().filter(Extractor::direct).filter(v->Extractor.height(v)>0&&(!v.isVideoOnly()||audio))
      .filter(VideoCapabilities::supported)
      .max(Comparator.comparingInt(Extractor::height).thenComparingInt(v->VideoCapabilities.hdrHint(v)?1:0)
      .thenComparingInt(VideoStream::getFps).thenComparingInt(v->"avc".equals(VideoCapabilities.codecFamily(v))?1:0)
      .thenComparingInt(VideoStream::getBitrate)).orElseGet(()->Extractor.video(info,0));
 }
 static VideoStream fallback(StreamInfo info){return fallback(info,Integer.MAX_VALUE);}
 static VideoStream fallback(StreamInfo info,int maximum){
  return fallback(info,maximum,false);
 }
 static VideoStream fallback(StreamInfo info,int maximum,boolean sdrOnly){
  TreeMap<Integer,VideoStream> rungs=ladder(info,maximum,sdrOnly);
  if(rungs.size()>=2){var entry=rungs.floorEntry(480);return entry==null?rungs.firstEntry().getValue():entry.getValue();}
  List<VideoStream> all=new ArrayList<>();all.addAll(info.getVideoStreams());all.addAll(info.getVideoOnlyStreams());
  boolean audio=Extractor.audio(info)!=null;
  return all.stream().filter(Extractor::direct).filter(v->Extractor.height(v)>0&&Extractor.height(v)<=480&&(!v.isVideoOnly()||audio))
      .filter(VideoCapabilities::supported).filter(v->!sdrOnly||!VideoCapabilities.hdrHint(v)).max(Comparator.comparingInt(Extractor::height)
      .thenComparingInt(v->"avc".equals(VideoCapabilities.codecFamily(v))?1:0)).orElseGet(()->{
       if(maximum==Integer.MAX_VALUE)return highest(info);
       return available(info).values().stream().filter(v->Extractor.height(v)<=maximum&&(!sdrOnly||!VideoCapabilities.hdrHint(v))).min(Comparator.comparingInt(Extractor::height)).orElse(null);
      });
 }
 // A DASH adaptation set must contain switch-compatible, indexed video tracks.
 // Audio is kept separately, so a video rendition change does not downgrade it.
 private static TreeMap<Integer,VideoStream> ladder(StreamInfo info,int maximum,boolean sdrOnly){
  Map<String,TreeMap<Integer,VideoStream>> groups=new LinkedHashMap<>();
  for(VideoStream v:info.getVideoOnlyStreams()){
   if(sdrOnly&&VideoCapabilities.hdrHint(v))continue;
   String family=VideoCapabilities.codecFamily(v);
   if(!Extractor.direct(v)||family.isEmpty()||v.getFormat()==null||!VideoCapabilities.supported(v)||
       v.getWidth()<=0||v.getHeight()<=0||v.getBitrate()<=0||
       v.getInitStart()<0||v.getInitEnd()<v.getInitStart()||
       v.getIndexStart()<0||v.getIndexEnd()<=v.getIndexStart())continue;
   String suffix=v.getFormat().getSuffix();
   if(!"mp4".equals(suffix)&&!"webm".equals(suffix))continue;
   String key=family+"|"+suffix+"|"+VideoCapabilities.hdrHint(v);
   TreeMap<Integer,VideoStream> rungs=groups.computeIfAbsent(key,k->new TreeMap<>());
   int h=Extractor.height(v);if(h<=0||h>maximum)continue;VideoStream previous=rungs.get(h);
   if(previous==null||v.getBitrate()<previous.getBitrate())rungs.put(h,v);
  }
  TreeMap<Integer,VideoStream> best=new TreeMap<>();long score=-1;
  for(var entry:groups.entrySet()){
   var group=entry.getValue();if(group.size()<2)continue;
   long rank=group.lastKey()*100L+(entry.getKey().endsWith("|true")?50:0)+(entry.getKey().startsWith("avc|")?20:0)+Math.min(19,group.size());
   if(rank>score){score=rank;best=group;}
  }
  return best;
 }
 static String manifest(StreamInfo info){return manifest(info,Integer.MAX_VALUE);}
 static String manifest(StreamInfo info,int maximum){
  return manifest(info,maximum,false);
 }
 static String manifest(StreamInfo info,int maximum,boolean sdrOnly){
  if(info.getDuration()<=0)return null;
  TreeMap<Integer,VideoStream> rungs=ladder(info,maximum,sdrOnly);
  if(rungs.size()<2)return null;
  String mime="webm".equals(rungs.firstEntry().getValue().getFormat().getSuffix())?"video/webm":"video/mp4";
  long duration=info.getDuration()*1000;
  var top=rungs.lastEntry().getValue().getItagItem();
  if(top!=null&&top.getApproxDurationMs()>0&&Math.abs(top.getApproxDurationMs()-duration)<2500)
   duration=top.getApproxDurationMs();
  StringBuilder xml=new StringBuilder(4096);
  xml.append("<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" minBufferTime=\"PT1.5S\" mediaPresentationDuration=\"PT")
    .append(duration/1000.0).append("S\"><Period start=\"PT0S\"><AdaptationSet mimeType=\"").append(mime).append("\" contentType=\"video\" segmentAlignment=\"true\" startWithSAP=\"1\">");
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
