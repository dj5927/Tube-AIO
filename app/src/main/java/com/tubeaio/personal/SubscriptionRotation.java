package com.tubeaio.personal;

import java.util.*;
import java.util.function.Function;

/** Fresh home previews, keeping previously visible IDs behind other candidates. */
final class SubscriptionRotation {
 private SubscriptionRotation(){}
 static <T> List<T> rotate(List<T> items,Set<String> previous,Function<T,String> key,Random random){
  List<T> fresh=new ArrayList<>(),repeat=new ArrayList<>();
  Set<String> seen=new HashSet<>();
  for(T item:items){String id=key.apply(item);if(!seen.add(id))continue;(previous.contains(id)?repeat:fresh).add(item);}
  Collections.shuffle(fresh,random);Collections.shuffle(repeat,random);
  fresh.addAll(repeat);return fresh;
 }
}
