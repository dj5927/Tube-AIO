package com.tubeaio.personal;
import java.text.Normalizer;
import java.util.Locale;

/** Heuristic priority, not an assertion of official artist status. */
final class MusicSearchRank {
 private MusicSearchRank(){}
 static String normalize(String value){
  return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
 }
 static boolean likelyNonMusic(String title){
  String s=(title==null?"":title).toLowerCase(Locale.ROOT);
  boolean music=s.matches("(?s).*\\b(music|song|soundtrack|ost|mv|lyrics|remix|concert|album|playlist|piano|jazz|k-pop|pop|symphony)\\b.*")||s.contains("음악")||s.contains("노래")||s.contains("뮤직")||s.contains("가사")||s.contains("발라드")||s.contains("演奏");
  return !music&&(s.matches("(?s).*\\b(tutorial|unboxing|gameplay|benchmark|review|documentary|trailer|how to|short film)\\b.*")||s.contains("사용법")||s.contains("리뷰")||s.contains("언박싱")||s.contains("영화 예고편"));
 }
 static int score(String term,String title,String owner,boolean verified,int musicSource,long duration){
  String q=normalize(term),t=normalize(title),o=normalize(owner);
  String raw=(title==null?"":title).toLowerCase(Locale.ROOT),channel=(owner==null?"":owner).toLowerCase(Locale.ROOT);
  int score=musicSource==2?36:musicSource==1?22:0;
  if(!q.isEmpty()){if(t.contains(q))score+=24;if(o.contains(q))score+=28;}
  boolean topic=channel.endsWith(" - topic")||channel.endsWith(" - 주제");
  boolean mv=raw.matches("(?s).*\\b(official|m\\s*/\\s*v|mv)\\b.*")||raw.contains("공식")||raw.contains("뮤직비디오");
  boolean release=channel.contains("1thek")||channel.contains("vevo")||channel.contains("official")||channel.contains("official artist");
  if(topic)score+=48;
  if(verified)score+=12;
  if(mv)score+=22;
  if(release)score+=20;
  if(duration>=90&&duration<=480)score+=10;
  if(raw.contains("remix")||raw.contains("리믹스")||raw.contains("cover")||raw.contains("커버")||raw.contains("reaction")||raw.contains("리액션")||raw.contains("karaoke")||raw.contains("노래방"))score-=35;
  if(raw.contains("lyrics")||raw.contains("가사")||raw.contains("color coded"))score-=12;
  if(raw.contains("live")||raw.contains("직캠")||raw.contains("music bank")||raw.contains("뮤직뱅크")||raw.contains("mcountdown")||raw.contains("엠카운트다운"))score-=8;
  return score;
 }
}
