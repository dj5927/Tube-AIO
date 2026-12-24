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
  System.out.println("PASS personal topics, Shorts terms, unique lanes, unseen-first ranking");
 }
}
