package com.tubeaio.personal;

import java.util.*;

public final class FeedRotationSmoke {
 private static void check(boolean condition,String message){
  if(!condition)throw new AssertionError(message);
 }
 public static void main(String[] args){
  var history=List.of("retro handheld games","dog training","PC hardware","cooking","retro handheld games");
  var longTerms=FeedRotation.personalTerms(false,Locale.ENGLISH,new Random(7),history);
  var shortTerms=FeedRotation.personalTerms(true,Locale.ENGLISH,new Random(7),history);
  check(longTerms.get(0).equals("retro handheld games"),"latest interest first");
  check(shortTerms.get(0).equals("retro handheld games shorts"),"Shorts interest first");
  check(new HashSet<>(longTerms).size()==longTerms.size(),"unique terms");
  check(longTerms.size()==6&&shortTerms.size()==5,"bounded topic lanes");
  var lanes=List.of(List.of("seen","a","b"),List.of("a","c","seen"));
  var mixed=FeedRotation.mix(lanes,Set.of("seen"),s->s,4);
  check(mixed.equals(List.of("a","c","b","seen")),"fresh items before repeated items");
  check(FeedRotation.cleanInterest("https://www.youtube.com/watch?v=test").isEmpty(),"discard link");
  for(boolean shortForm:new boolean[]{false,true}){
   var blend=FeedRotation.blendedTerms(shortForm,Locale.ENGLISH,new Random(3),List.of("dog training"),List.of("retro hardware"),List.of("Blender"));
   String suffix=shortForm?" shorts":"";
   check(blend.contains("dog training"+suffix),"watch lane");
   check(blend.contains("retro hardware"+suffix),"search lane");
   check(blend.contains("Blender"+suffix),"subscription lane");
   check(blend.contains(shortForm?"popular shorts":"popular videos this week"),"popularity lane");
   check(blend.size()==(shortForm?5:6),"bounded blended lanes");
  }
  var unseen=FeedRotation.unseen(lanes,Set.of("seen"),Set.of("a"),s->s,10); check(unseen.size()==3&&new HashSet<>(unseen).equals(Set.of("a","b","c"))&&unseen.get(2).equals("a"),"watched never reinserted, fresh before prior recommendations");
  check(FeedRotation.watchWeight(2000,60000,true)==0,"quick skip");
  check(FeedRotation.watchWeight(30000,60000,true)>FeedRotation.watchWeight(5000,60000,true),"longer viewing weight");
  check(FeedRotation.watchWeight(48000,60000,true)>FeedRotation.watchWeight(30000,60000,true),"completion weight");
  check(FeedRotation.publicId("https://www.youtube.com/shorts/aqz-KE-bpKQ").equals("aqz-KE-bpKQ"),"canonical ID");
  System.out.println("PASS weighted interests and strict watched exclusion");
  var music=FeedRotation.musicTerms(Locale.ENGLISH,new Random(4),List.of("Orange Caramel"),List.of("Lipstick"),List.of("K-pop"),List.of("IU"),List.of("latest music","jazz","classical","OST","indie","rock"));
  check(music.containsAll(List.of("Orange Caramel","Lipstick","K pop","IU","latest music"))&&music.size()==6,"music personalization");
 }
}
