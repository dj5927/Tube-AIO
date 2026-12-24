package com.tubeaio.personal;

import java.util.*;
import java.util.regex.*;

final class ShortSuggestions {
 private static final Pattern TAG=Pattern.compile("#([\\p{L}\\p{N}_]{2,28})");
 private static String[] explore(){return switch(ContentLocale.current().getLanguage()){
  case "ko"->new String[]{"인기 쇼츠","반려동물 쇼츠","요리 쇼츠","게임 쇼츠","일상 쇼츠","스포츠 쇼츠"};
  case "ja"->new String[]{"人気ショート","ペット ショート","料理 ショート","ゲーム ショート","日常 ショート","スポーツ ショート"};
  case "zh"->new String[]{"热门短视频","宠物短视频","美食短视频","游戏短视频","日常短视频","体育短视频"};
  default->new String[]{"popular shorts","pet shorts","cooking shorts","gaming shorts","daily life shorts","sports shorts"};
 };}
 private static final Set<String> GENERIC=new HashSet<>(Arrays.asList("shorts","쇼츠","유튜브쇼츠","viral","fyp","추천","ytshorts","youtube"));
 private ShortSuggestions(){}
 static List<String> terms(String search,String title,String creator,String seed){
  LinkedHashSet<String> keys=new LinkedHashSet<>();
  hint(keys,search);
  if(title!=null){
   Matcher m=TAG.matcher(title);StringBuilder tags=new StringBuilder();
   while(m.find()){
    String t=m.group(1);if(GENERIC.contains(t.toLowerCase(Locale.ROOT)))continue;
    if(tags.length()>0)tags.append(' ');
    tags.append(t.replace('_',' '));if(tags.length()>=42)break;
   }
   hint(keys,tags.toString());
   String clean=title.replaceAll("#[\\p{L}\\p{N}_]+"," ").replaceAll("[^\\p{L}\\p{N} ]"," ").trim();
   String[] words=clean.split("\\s+");if(words.length>=2)hint(keys,String.join(" ",Arrays.copyOf(words,Math.min(words.length,5))));
  }
  if(creator!=null&&!GENERIC.contains(creator.toLowerCase(Locale.ROOT)))hint(keys,creator);
  String[] topics=explore();
  int offset=Math.floorMod(seed==null?0:seed.hashCode(),topics.length);
  keys.add(topics[offset]);keys.add(topics[(offset+1)%topics.length]);
  return new ArrayList<>(keys);
 }
 private static void hint(Set<String> out,String q){
  if(q==null)return;
  String text=q.replaceAll("\\s+"," ").trim();if(text.length()<2)return;
  if(text.length()>70)text=text.substring(0,text.offsetByCodePoints(0,Math.min(67,text.codePointCount(0,text.length()))));
  if(!text.toLowerCase(Locale.ROOT).endsWith("shorts")&&!text.endsWith("쇼츠")&&!text.endsWith("ショート")&&!text.endsWith("短视频"))text+=FeedRotation.shortSuffix(ContentLocale.current());
  out.add(text);
 }
}
