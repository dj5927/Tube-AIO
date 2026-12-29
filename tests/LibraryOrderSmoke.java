package com.tubeaio.personal;

import java.util.*;

public final class LibraryOrderSmoke {
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 public static void main(String[] args){
  List<String> values=List.of("a","b","c","d");
  check(LibraryOrder.reorder(values,List.of("c","a","d","b"),x->x).equals(List.of("c","a","d","b")),"reorder full list");
  check(LibraryOrder.reorder(values,List.of("c","a","c","missing"),x->x).equals(List.of("c","a","b","d")),"partial stale order retains others");
  check(LibraryOrder.delete(values,Set.of("a","c","missing"),x->x).equals(List.of("b","d")),"delete only stable IDs");
  check(LibraryOrder.delete(values,Set.of(),x->x).equals(values),"empty selection");
  check(values.equals(List.of("a","b","c","d")),"input immutable");
  List<String> large=new ArrayList<>();for(int n=0;n<10000;n++)large.add("song "+n);
  List<String> reversed=new ArrayList<>(large);Collections.reverse(reversed);
  check(LibraryOrder.reorder(large,reversed,x->x).equals(reversed),"large library reverse");
  check(LibraryOrder.delete(large,new HashSet<>(reversed.subList(0,5000)),x->x).equals(large.subList(0,5000)),"large bulk delete");
  System.out.println("PASS 7 library order checks");
 }
}
