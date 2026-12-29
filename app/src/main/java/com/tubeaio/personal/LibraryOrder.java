package com.tubeaio.personal;

import java.util.*;
import java.util.function.Function;

/** Stable-ID edits: no positional deletes, no dropped rows if the library changes. */
final class LibraryOrder {
 private LibraryOrder(){}
 static <T> List<T> reorder(List<T> current,List<String> requested,Function<T,String> key){
  LinkedHashMap<String,T> remaining=new LinkedHashMap<>();
  for(T item:current)remaining.putIfAbsent(key.apply(item),item);
  List<T> result=new ArrayList<>(current.size());
  for(String id:requested){T item=remaining.remove(id);if(item!=null)result.add(item);}
  result.addAll(remaining.values());return result;
 }
 static <T> List<T> delete(List<T> current,Set<String> selected,Function<T,String> key){
  List<T> result=new ArrayList<>(current.size());
  for(T item:current)if(!selected.contains(key.apply(item)))result.add(item);
  return result;
 }
}
