package com.tubeaio.personal;

import android.content.Context;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.view.Display;
import android.view.WindowManager;
import java.util.*;
import org.schabi.newpipe.extractor.stream.VideoStream;

/** Select only advertised decoder sizes and avoid known HDR tracks on SDR displays. */
final class VideoCapabilities {
 private static volatile Context app;
 private static volatile Boolean activeHdr;
 private static final Map<String,Boolean> cache=new java.util.concurrent.ConcurrentHashMap<>();
 private static volatile MediaCodecInfo[] decoders;
 private VideoCapabilities(){}
 static void init(Context c){app=c.getApplicationContext();}
 static void updateDisplay(android.app.Activity activity){
  try{
   Display d=activity.getWindowManager().getDefaultDisplay();
   activeHdr=hasHdr(d);
   android.util.Log.d("TubeQuality","active display HDR="+activeHdr+" types="+Arrays.toString(d.getHdrCapabilities().getSupportedHdrTypes()));
  }catch(RuntimeException e){activeHdr=null;}
 }
 private static boolean hasHdr(Display d){
  if(d==null)return false;
  for(int type:d.getHdrCapabilities().getSupportedHdrTypes()){
   if(type==Display.HdrCapabilities.HDR_TYPE_HDR10||type==Display.HdrCapabilities.HDR_TYPE_HLG||
      type==Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS)return true;
  }
  return false;
 }
 static String codecFamily(VideoStream v){
  String c=Objects.toString(v.getCodec(),"").toLowerCase(Locale.ROOT);
  if(c.startsWith("avc"))return "avc";
  if(c.startsWith("vp9")||c.startsWith("vp09"))return "vp9";
  if(c.startsWith("av01"))return "av1";
  if(c.startsWith("hev1")||c.startsWith("hvc1"))return "hevc";
  if(c.startsWith("vp8")||c.startsWith("vp08"))return "vp8";
  return "";
 }
 static boolean hdrHint(VideoStream v){
  String quality=Objects.toString(v.getQuality(),"")+" "+Objects.toString(v.getResolution(),"");
  if(quality.toLowerCase(Locale.ROOT).contains("hdr")||v.getItag()>=330&&v.getItag()<=337)return true;
  String[] c=Objects.toString(v.getCodec(),"").split("\\.");
  // RFC codec strings include transfer characteristics when the optional fields exist.
  if(c.length>=8&&("vp09".equals(c[0])||"av01".equals(c[0]))){
   int index="vp09".equals(c[0])?6:7;
   return "16".equals(c[index])||"18".equals(c[index]);
  }
  return false;
 }
 static boolean hdrDisplay(){
  Boolean actual=activeHdr;if(actual!=null)return actual;
  Context c=app;if(c==null)return false;
  try{
   Display d=c.getSystemService(WindowManager.class).getDefaultDisplay();
   return hasHdr(d);
  }catch(RuntimeException ignored){}
  return false;
 }
 static String mime(VideoStream v){
  return switch(codecFamily(v)){
   case "avc"->"video/avc";case "vp9"->"video/x-vnd.on2.vp9";case "av1"->"video/av01";
   case "hevc"->"video/hevc";case "vp8"->"video/x-vnd.on2.vp8";default->"";
  };
 }
 static boolean supported(VideoStream v){
  if(hdrHint(v)&&!hdrDisplay())return false;
  String mime=mime(v);
  if(mime.isEmpty()||v.getWidth()<=0||v.getHeight()<=0)return true; // Media3 validates unknown formats.
  boolean hdr=hdrHint(v);
  String key=mime+":"+v.getWidth()+"x"+v.getHeight()+"@"+v.getFps()+":"+hdr;
  return cache.computeIfAbsent(key,k->supports(mime,v.getWidth(),v.getHeight(),v.getFps(),hdr));
 }
 private static boolean supports(String mime,int width,int height,int fps,boolean hdr){
  try{
   MediaCodecInfo[] list=decoders;
   if(list==null){list=new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();decoders=list;}
   for(MediaCodecInfo codec:list){
    if(codec.isEncoder())continue;
    try{
     var caps=codec.getCapabilitiesForType(mime);
     var video=caps.getVideoCapabilities();
     if(video==null||!(fps>0?video.areSizeAndRateSupported(width,height,fps):video.isSizeSupported(width,height)))continue;
     if(hdr){
      boolean tenBit=false;
      for(var p:caps.profileLevels){
       if(mime.equals("video/x-vnd.on2.vp9")&&(p.profile==MediaCodecInfo.CodecProfileLevel.VP9Profile2||p.profile==MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR||p.profile==MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR10Plus))tenBit=true;
       if(mime.equals("video/hevc")&&(p.profile==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10||p.profile==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10||p.profile==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus))tenBit=true;
       if(mime.equals("video/av01")&&(p.profile==MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10||p.profile==MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10||p.profile==MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus))tenBit=true;
      }
      if(!tenBit)continue;
     }
     return true;
    }catch(RuntimeException ignored){}
   }
   return false;
  }catch(RuntimeException e){return !hdr;}
 }
}
