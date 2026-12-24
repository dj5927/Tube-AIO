package com.tubeaio.personal;

import java.util.*;
import java.util.function.Function;

final class FeedRotation {
 private FeedRotation(){}
 private static final String[] KR={"\ucd5c\uadfc \uc778\uae30 \uc601\uc0c1","\uc624\ub298\uc758 \ub274\uc2a4","\ucd5c\uadfc \uc601\ud654 \ub9ac\ubdf0","\uc0c8 \uac8c\uc784 \ub9ac\ubdf0","\uc0c8\ub85c \ub098\uc628 \uc74c\uc545","\uacfc\ud559 \uc774\uc57c\uae30","\ucd5c\uadfc \uc5ec\ud589 \ube0c\uc774\ub85c\uadf8","\uc694\ub9ac \ub808\uc2dc\ud53c","\ub3d9\ubb3c \ub2e4\ud050","\uc2a4\ud3ec\uce20 \ud558\uc774\ub77c\uc774\ud2b8","\uc2e0\uae30\ud55c \uae30\uc220","\ud55c\uad6d \ud31f\uce90\uc2a4\ud2b8","\ucd5c\uadfc \uacf5\uc5f0 \ub77c\uc774\ube0c","\uc0c8\ub85c\uc6b4 \ub4dc\ub77c\ub9c8 \ub9ac\ubdf0"};
 private static final String[] EN={"popular videos this week","today news","recent movie reviews","new game reviews","new music releases","science stories","recent travel vlogs","cooking recipes","animal documentaries","sports highlights","new technology","podcast highlights","live music performances","recent TV reviews"};
 private static final String[] KSHORT={"\uc778\uae30 \uc1fc\uce20","\uc6c3\uae34 \ub3d9\ubb3c","\uac04\ub2e8 \uc694\ub9ac","\uac8c\uc784 \uba85\uc7a5\uba74","\uacfc\ud559 \uc0c1\uc2dd","\uc5ec\ud589 \uc21c\uac04","\uc2a4\ud3ec\uce20 \uba85\uc7a5\uba74","\uc0dd\ud65c\ub178\ud558\uc6b0","\uc624\ub298\uc758 \ucf54\ubbf8\ub514","\uc74c\uc545 \ucc4c\ub9b0\uc9c0"};
 private static final String[] ESHORT={"popular shorts","funny animals","quick recipes","gaming highlights","science facts","travel moments","sports moments","life tips","comedy shorts","music challenge"};
 static List<String> terms(boolean shorts,Locale locale,Random random){
  boolean korean="ko".equals(locale.getLanguage());
  var pool=new ArrayList<>(Arrays.asList(shorts?(korean?KSHORT:ESHORT):(korean?KR:EN)));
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
   if(!term.endsWith("쇼츠")&&!term.toLowerCase(Locale.ROOT).endsWith("shorts"))result.set(i,term+("ko".equals(locale.getLanguage())?" 쇼츠":" shorts"));
  }
  for(String term:terms(shorts,locale,random)){
   if(!result.contains(term))result.add(term);
   if(result.size()>=(shorts?5:6))break;
  }
  return result;
 }
 // Interleave topics. Previously visible items move behind new candidates,
 // but remain a fallback when a topic has few results.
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
