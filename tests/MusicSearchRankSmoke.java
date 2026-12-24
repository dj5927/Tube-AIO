package com.tubeaio.personal;

public final class MusicSearchRankSmoke {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  String query="오렌지카라멜";
  int mv=MusicSearchRank.score(query,"Orange Caramel (오렌지카라멜) - Lipstick MV","1theK (원더케이)",true,0,207);
  int song=MusicSearchRank.score(query,"립스틱","오렌지카라멜 - Topic",false,2,203);
  int remix=MusicSearchRank.score(query,"오렌지카라멜 - 마법소녀 리믹스","MEGA REMIX",false,1,240);
  int lyrics=MusicSearchRank.score(query,"오렌지카라멜 립스틱 Color Coded Lyrics","Fan channel",false,0,207);
  int live=MusicSearchRank.score(query,"오렌지카라멜 립스틱 Music Bank","KBS WORLD TV",true,0,204);
  check(mv>remix&&mv>lyrics&&mv>live);
  check(song>mv);
  check(MusicSearchRank.normalize("오렌지 카라멜").equals(MusicSearchRank.normalize(query)));
  check(MusicSearchRank.score(query,null,null,false,0,-1)==0);
  System.out.println("MusicSearchRankSmoke PASS: official signals ahead of remix/lyrics/live");
 }
}
