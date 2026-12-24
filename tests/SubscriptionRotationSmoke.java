package com.tubeaio.personal;
import java.util.*;
public final class SubscriptionRotationSmoke {
 public static void main(String[] args){
  List<String> all=List.of("a","b","c","d","e","f","g","h","a");
  Set<String> old=Set.of("a","b","c","d");
  var first=SubscriptionRotation.rotate(all,old,x->x,new Random(1));
  if(first.size()!=8||!Collections.disjoint(first.subList(0,4),old))throw new AssertionError(first);
  var second=SubscriptionRotation.rotate(all,new HashSet<>(first.subList(0,4)),x->x,new Random(2));
  if(!Collections.disjoint(second.subList(0,4),first.subList(0,4)))throw new AssertionError(second);
  if(SubscriptionRotation.rotate(List.of("x","y"),Set.of("x","y"),x->x,new Random(1)).size()!=2)throw new AssertionError();
  System.out.println("SubscriptionRotationSmoke PASS");
 }
}
