package com.tubeaio.personal;

import java.util.*;
import java.util.function.Function;

final class FeedRotation {
 private FeedRotation(){}
 private static final String[] KR={"\ucd5c\uadfc \uc778\uae30 \uc601\uc0c1","\uc624\ub298\uc758 \ub274\uc2a4","\ucd5c\uadfc \uc601\ud654 \ub9ac\ubdf0","\uc0c8 \uac8c\uc784 \ub9ac\ubdf0","\uc0c8\ub85c \ub098\uc628 \uc74c\uc545","\uacfc\ud559 \uc774\uc57c\uae30","\ucd5c\uadfc \uc5ec\ud589 \ube0c\uc774\ub85c\uadf8","\uc694\ub9ac \ub808\uc2dc\ud53c","\ub3d9\ubb3c \ub2e4\ud050","\uc2a4\ud3ec\uce20 \ud558\uc774\ub77c\uc774\ud2b8","\uc2e0\uae30\ud55c \uae30\uc220","\ud55c\uad6d \ud31f\uce90\uc2a4\ud2b8","\ucd5c\uadfc \uacf5\uc5f0 \ub77c\uc774\ube0c","\uc0c8\ub85c\uc6b4 \ub4dc\ub77c\ub9c8 \ub9ac\ubdf0"};
 private static final String[] EN={"popular videos this week","today news","recent movie reviews","new game reviews","new music releases","science stories","recent travel vlogs","cooking recipes","animal documentaries","sports highlights","new technology","podcast highlights","live music performances","recent TV reviews"};
 private static final String[] KSHORT={"\uc778\uae30 \uc1fc\uce20","\uc6c3\uae34 \ub3d9\ubb3c","\uac04\ub2e8 \uc694\ub9ac","\uac8c\uc784 \uba85\uc7a5\uba74","\uacfc\ud559 \uc0c1\uc2dd","\uc5ec\ud589 \uc21c\uac04","\uc2a4\ud3ec\uce20 \uba85\uc7a5\uba74","\uc0dd\ud65c\ub178\ud558\uc6b0","\uc624\ub298\uc758 \ucf54\ubbf8\ub514","\uc74c\uc545 \ucc4c\ub9b0\uc9c0"};
 private static final String[] ESHORT={"popular shorts","funny animals","quick recipes","gaming highlights","science facts","travel moments","sports moments","life tips","comedy shorts","music challenge"};
 private static final String[] JA={"今週の人気動画","今日のニュース","映画レビュー","新作ゲームレビュー","新曲","科学の話","旅行 Vlog","料理レシピ","動物ドキュメンタリー","スポーツハイライト","最新技術","ポッドキャスト","ライブ演奏","ドラマレビュー"};
 private static final String[] ZH={"本周热门视频","今日新闻","电影解说","新游戏评测","新歌","科学知识","旅行 Vlog","美食教程","动物纪录片","体育精彩集锦","最新科技","播客","现场音乐","电视剧解说"};
 private static final String[] JSHORT={"人気ショート","面白い動物","簡単料理","ゲーム名場面","科学豆知識","旅行ショート","スポーツ名場面","生活の知恵","コメディ","音楽チャレンジ"};
 private static final String[] ZSHORT={"热门短视频","搞笑动物","简单美食","游戏精彩片段","科学知识","旅行短视频","体育精彩瞬间","生活技巧","搞笑短视频","音乐挑战"};
 static List<String> terms(boolean shorts,Locale locale,Random random){
  String[] topics=switch(locale.getLanguage()){
   case "ko" -> shorts?KSHORT:KR;
   case "ja" -> shorts?JSHORT:JA;
   case "zh" -> shorts?ZSHORT:ZH;
   default -> shorts?ESHORT:EN;
  };
  var pool=new ArrayList<>(Arrays.asList(topics));
  String anchor=pool.remove(0);
  Collections.shuffle(pool,random);
  List<String> selected=new ArrayList<>(pool.subList(0,shorts?3:5));
  selected.add(random.nextInt(selected.size()+1),anchor);
  return selected;
 }
 // Interleave topics. Previously visible items move behind new candidates,
 static String cleanInterest(String raw){
  if(raw==null)return "";
  String clean=raw.replaceAll("https?://\\S+"," ").replaceAll("[^\\p{L}\\p{N} ]"," ").replaceAll("\\s+"," ").trim();
  if(clean.length()<2)return "";
  String[] words=clean.split(" ");
  String term=String.join(" ",Arrays.copyOf(words,Math.min(words.length,7)));
  return term.length()>65?term.substring(0,65).trim():term;
 }
 static List<String> personalTerms(boolean shorts,Locale locale,Random random,List<String> history){
  LinkedHashMap<String,String> recent=new LinkedHashMap<>();
  for(String raw:history){
   String term=cleanInterest(raw);
   if(!term.isEmpty())recent.putIfAbsent(term.toLowerCase(Locale.ROOT),term);
  }
  List<String> pool=new ArrayList<>(recent.values());
  List<String> result=new ArrayList<>();
  if(!pool.isEmpty())result.add(pool.remove(0));
  Collections.shuffle(pool,random);
  for(String term:pool){if(result.size()>=3)break;result.add(term);}
  if(shorts)for(int i=0;i<result.size();i++){
   String term=result.get(i);
   if(!term.endsWith("쇼츠")&&!term.endsWith("ショート")&&!term.endsWith("短视频")&&!term.toLowerCase(Locale.ROOT).endsWith("shorts"))result.set(i,term+shortSuffix(locale));
  }
  for(String term:terms(shorts,locale,random)){
   if(!result.contains(term))result.add(term);
   if(result.size()>=(shorts?5:6))break;
  }
  return result;
 }
 static String shortSuffix(Locale locale){return switch(locale.getLanguage()){case "ko"->" 쇼츠";case "ja"->" ショート";case "zh"->" 短视频";default->" shorts";};}
 static List<String> blendedTerms(boolean shorts,Locale locale,Random random,List<String> watched,List<String> searched,List<String> followed){
  LinkedHashSet<String> selected=new LinkedHashSet<>();
  addLane(selected,watched,shorts,locale,random,true);
  addLane(selected,searched,shorts,locale,random,true);
  addLane(selected,followed,shorts,locale,random,false);
  if(!shorts||watched.size()>1){List<String> extra=new ArrayList<>(watched);if(extra.size()>1)extra.remove(0);addLane(selected,extra,shorts,locale,random,false);}
  String anchor=switch(locale.getLanguage()){case "ko"->shorts?KSHORT[0]:KR[0];case "ja"->shorts?JSHORT[0]:JA[0];case "zh"->shorts?ZSHORT[0]:ZH[0];default->shorts?ESHORT[0]:EN[0];};
  selected.add(anchor);
  for(String topic:terms(shorts,locale,random)){
   if(selected.size()>=(shorts?5:6))break;selected.add(topic);
  }
  return new ArrayList<>(selected);
 }
 private static void addLane(Set<String> selected,List<String> candidates,boolean shorts,Locale locale,Random random,boolean ranked){
  List<String> choices=new ArrayList<>();
  for(String raw:candidates){String term=cleanInterest(raw);if(term.isEmpty())continue;
   if(shorts&&!term.endsWith("쇼츠")&&!term.endsWith("ショート")&&!term.endsWith("短视频")&&!term.toLowerCase(Locale.ROOT).endsWith("shorts"))term+=shortSuffix(locale);
   if(!selected.contains(term)&&!choices.contains(term))choices.add(term);
  }
  if(!choices.isEmpty())selected.add(choices.get(ranked&&random.nextBoolean()?0:random.nextInt(Math.min(choices.size(),ranked?4:choices.size()))));
 }
 static List<String> musicTerms(Locale locale,Random random,List<String> artists,List<String> tracks,List<String> genres,List<String> searched,List<String> discovery){
  LinkedHashSet<String> result=new LinkedHashSet<>();
  addLane(result,artists,false,locale,random,true);
  addLane(result,searched,false,locale,random,true);
  addLane(result,genres,false,locale,random,true);
  addLane(result,tracks,false,locale,random,true);
  if(!discovery.isEmpty())result.add(discovery.get(0));
  List<String> rest=new ArrayList<>(discovery);Collections.shuffle(rest,random);
  for(String term:rest){if(result.size()>=6)break;result.add(term);}
  return new ArrayList<>(result);
 }
 static String publicId(String url){
  if(url==null)return "";
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:[?&]v=|/shorts/|youtu\\.be/)([A-Za-z0-9_-]{11})(?:[^A-Za-z0-9_-]|$)").matcher(url);
  return m.find()?m.group(1):"";
 }
 static int watchWeight(long played,long duration,boolean shorts){
  if(played<5000)return 0;
  int w=1;for(long milestone:new long[]{15000,30000,60000,120000,300000})if(played>=milestone)w++;
  if(shorts&&duration>0&&played>=duration*.8)w+=2;
  return Math.min(8,w);
 }
 static <T> List<T> unseen(List<? extends List<T>> lanes,Set<String> excluded,Set<String> previous,Function<T,String> key,int limit){
  List<List<T>> filtered=new ArrayList<>();
  for(var lane:lanes){List<T> list=new ArrayList<>();for(T item:lane)if(!excluded.contains(key.apply(item)))list.add(item);filtered.add(list);}
  return mix(filtered,previous,key,limit);
 }
 // Previously visible but unwatched items may be used if fresh candidates run out.
 static <T> List<T> mix(List<? extends List<T>> lanes,Set<String> previous,
                        Function<T,String> key,int limit){
  List<T> fresh=new ArrayList<>(),repeat=new ArrayList<>();
  Set<String> seen=new HashSet<>();
  int max=0;for(var lane:lanes)max=Math.max(max,lane.size());
  for(int i=0;i<max&&fresh.size()<limit;i++)for(var lane:lanes){
   if(i>=lane.size())continue;
   T item=lane.get(i);String id=key.apply(item);
   if(!seen.add(id))continue;
   if(previous.contains(id))repeat.add(item);else if(fresh.size()<limit)fresh.add(item);
  }
  for(T item:repeat){if(fresh.size()>=limit)break;fresh.add(item);}
  return fresh;
 }
}
