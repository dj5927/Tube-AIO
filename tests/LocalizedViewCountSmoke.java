package org.schabi.newpipe.extractor.services.youtube.extractors;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonArray;
import org.schabi.newpipe.extractor.utils.Utils;

public final class LocalizedViewCountSmoke {
 private static int checks;
 private static void eq(long got,long expected,String text){
  if(got!=expected)throw new AssertionError(text+": "+got+" != "+expected);
  checks++;
 }
 private static JsonObject obj(String key,Object value){var o=new JsonObject();o.put(key,value);return o;}
 private static JsonArray arr(Object... values){var a=new JsonArray();for(Object v:values)a.add(v);return a;}
 private static JsonObject lockup(String v){
  var rows=arr(obj("metadataParts",arr(obj("text",obj("content","Test")))),
         obj("metadataParts",arr(obj("text",obj("content",v)),obj("text",obj("content","1 day ago")))));
  var lockup=obj("metadata",obj("lockupMetadataViewModel",obj("metadata",obj("contentMetadataViewModel",obj("metadataRows",rows)))));
  lockup.put("contentImage",obj("thumbnailViewModel",obj("overlays",arr())));
  return lockup;
 }
 public static void main(String[] args)throws Exception {
  String[] values={"1.5만회","조회수 1.5만회","1.5만 회","15,000회","1.5万回視聴","1.5萬次觀看","1.5万次观看","15K views","15,000 views","1.5천회","2.3억회","1.2천만회","0회","조회수 없음","1회","３．５万回","조회수 4회","12명 시청 중","추천 동영상 5일 전","1.5회"};
  long[] expected={15000,15000,15000,15000,15000,15000,15000,15000,15000,1500,230000000L,12000000,0,0,1,35000,4,12,-1,-1};
  eq(Utils.mixedNumberWordToLong("1.5만회"),1,"reproduce upstream bug");
  for(int i=0;i<values.length;i++){
   String v=values[i];long count=expected[i];
   eq(LocalizedViewCount.parse(v,true),count,v);
   eq(LocalizedViewCount.parse(v,false),count,v+" exact field");
   eq(new YoutubeStreamInfoItemExtractor(obj("shortViewCountText",obj("simpleText",v)),null).getViewCount(),count,v+" short field");
   eq(new YoutubeStreamInfoItemExtractor(obj("viewCountText",obj("simpleText",v)),null).getViewCount(),count,v+" full field");
   eq(new YoutubeReelInfoItemExtractor(obj("viewCountText",obj("simpleText",v))).getViewCount(),count,v+" reel");
   eq(new YoutubeShortsLockupInfoItemExtractor(obj("overlayMetadata",obj("secondaryText",obj("content",v)))).getViewCount(),count,v+" shorts lockup");
   eq(new YoutubeStreamInfoItemLockupExtractor(lockup(v),null).getViewCount(),count,v+" video lockup");
   eq(new YoutubeMusicSongOrVideoInfoItemExtractor(obj("unused",""),arr(obj("text",v),obj("text",""),obj("text","")),"music_videos").getViewCount(),count,v+" music video");
  }
  System.out.println("PASS "+checks+" metadata parser checks");
 }
}