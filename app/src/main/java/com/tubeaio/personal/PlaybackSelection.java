package com.tubeaio.personal;

import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamType;

/** Select the same sources for screen controls and system media controls. */
record PlaybackSelection(String liveUrl,String video,String audio,int height,int kbps,
                         String dash,String audioDash,boolean adaptive,boolean ladder,boolean audioOnly) {
 static PlaybackSelection choose(StreamInfo info,boolean music,boolean audioOnly,String track,int quality){
  return choose(info,music,audioOnly,track,quality,false);
 }
 static VideoStreamChoice videoChoice(StreamInfo info,int quality,boolean shorts){
  boolean adaptive=quality==VideoModes.ADAPTIVE||quality==VideoModes.SHORT_AUTO;
  int maximum=quality==VideoModes.SHORT_AUTO?VideoModes.SHORT_AUTO_MAX:Integer.MAX_VALUE;
  if(shorts&&(quality==VideoModes.SHORT_DEFAULT||quality==VideoModes.SHORT_AUTO)){
   var choices=VideoModes.available(info);
   int hdr=ShortHdrPolicy.preferHdr(choices.navigableKeySet(),quality);
   if(hdr>=0)return new VideoStreamChoice(choices.get(hdr),false,maximum,false);
   if(quality==VideoModes.SHORT_DEFAULT){
    int sdr=ShortHdrPolicy.sdr(choices.navigableKeySet(),VideoModes.SHORT_DEFAULT);
    return new VideoStreamChoice(choices.get(sdr),false,VideoModes.SHORT_DEFAULT,true);
   }
   return new VideoStreamChoice(VideoModes.fallback(info,maximum,true),true,maximum,true);
  }
  return new VideoStreamChoice(adaptive?VideoModes.fallback(info,maximum):quality>1?VideoModes.fixed(info,quality):VideoModes.highest(info),adaptive,maximum,false);
 }
 record VideoStreamChoice(org.schabi.newpipe.extractor.stream.VideoStream video,boolean adaptive,int maximum,boolean sdrOnly){}
 static PlaybackSelection choose(StreamInfo info,boolean music,boolean audioOnly,String track,int quality,boolean shorts){
  if(info.getStreamType()==StreamType.LIVE_STREAM||info.getStreamType()==StreamType.AUDIO_LIVE_STREAM){
   String url=info.getHlsUrl();
   return url==null||!url.startsWith("https://")?null:new PlaybackSelection(url,null,null,0,0,null,null,false,false,false);
  }
  var a=AudioTracks.pick(info,track);
  if(music&&a!=null&&Extractor.qualities(info).isEmpty())audioOnly=true;
  else if(music&&audioOnly&&a==null)audioOnly=false;
  var choice=audioOnly?null:videoChoice(info,quality,shorts);
  boolean adaptive=choice!=null&&choice.adaptive();
  var v=choice==null?null:choice.video();
  if(audioOnly?a==null:v==null)return null;
  String ladder=adaptive&&a!=null?VideoModes.manifest(info,choice.maximum(),choice.sdrOnly()):null;
  String dash=ladder!=null?ladder:v!=null&&v.isVideoOnly()?VideoModes.segmented(info,v):null;
  return new PlaybackSelection(null,v==null?null:v.getContent(),a==null?null:a.getContent(),
   v==null?0:Extractor.height(v),a==null?0:AudioTracks.bitrate(a),dash,
   a==null?null:VideoModes.segmented(info,a),adaptive,ladder!=null,audioOnly);
 }
}
