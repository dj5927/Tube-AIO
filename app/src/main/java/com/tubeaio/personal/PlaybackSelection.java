package com.tubeaio.personal;

import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamType;

/** Select the same sources for screen controls and system media controls. */
record PlaybackSelection(String liveUrl,String video,String audio,int height,int kbps,
                         String dash,String audioDash,boolean adaptive,boolean ladder,boolean audioOnly) {
 static PlaybackSelection choose(StreamInfo info,boolean music,boolean audioOnly,String track,int quality){
  if(info.getStreamType()==StreamType.LIVE_STREAM||info.getStreamType()==StreamType.AUDIO_LIVE_STREAM){
   String url=info.getHlsUrl();
   return url==null||!url.startsWith("https://")?null:new PlaybackSelection(url,null,null,0,0,null,null,false,false,false);
  }
  var a=AudioTracks.pick(info,track);
  if(music&&a!=null&&Extractor.qualities(info).isEmpty())audioOnly=true;
  boolean adaptive=!audioOnly&&(quality==VideoModes.ADAPTIVE||quality==VideoModes.SHORT_AUTO);
  int maximum=quality==VideoModes.SHORT_AUTO?VideoModes.SHORT_AUTO_MAX:Integer.MAX_VALUE;
  var v=audioOnly?null:(adaptive?VideoModes.fallback(info,maximum):quality>1?VideoModes.fixed(info,quality):VideoModes.highest(info));
  if(audioOnly?a==null:v==null)return null;
  String ladder=adaptive&&a!=null?VideoModes.manifest(info,maximum):null;
  String dash=ladder!=null?ladder:v!=null&&v.isVideoOnly()?VideoModes.segmented(info,v):null;
  return new PlaybackSelection(null,v==null?null:v.getContent(),a==null?null:a.getContent(),
   v==null?0:Extractor.height(v),a==null?0:AudioTracks.bitrate(a),dash,
   a==null?null:VideoModes.segmented(info,a),adaptive,ladder!=null,audioOnly);
 }
}
