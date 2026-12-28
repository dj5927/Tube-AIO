package com.tubeaio.personal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Keep large subscription libraries cheap to browse; one bounded request group at a time. */
final class FollowBatch {
 static final int SIZE=50,POST_CAP=120;
 record Window<T>(List<T> entries,int start,int end,int total,int next){
  Window{entries=List.copyOf(entries);}
 }
 private FollowBatch(){}
 static <T> Window<T> window(List<T> rows,int offset){
  int size=rows.size(),start=size<=SIZE||offset<0||offset>=size?0:offset,end=Math.min(size,start+SIZE);
  return new Window<>(rows.subList(start,end),start,end,size,end==size?0:end);
 }
 static String key(List<FollowStore.Channel> rows){
  try{
   MessageDigest digest=MessageDigest.getInstance("SHA-256");
   for(var c:rows){digest.update(c.id.getBytes(StandardCharsets.US_ASCII));digest.update((byte)0);}
   byte[] hash=digest.digest();StringBuilder hex=new StringBuilder(hash.length*2);for(byte b:hash)hex.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return hex.toString();
  }catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
 }
 static List<FollowFeed.Post> merge(List<FollowFeed.Post> older,List<FollowFeed.Post> newer){
  LinkedHashMap<String,FollowFeed.Post> result=new LinkedHashMap<>();
  for(var p:older)result.put(p.id,p);for(var p:newer)result.put(p.id,p);
  List<FollowFeed.Post> posts=new ArrayList<>(result.values());posts.sort(Comparator.comparingLong((FollowFeed.Post p)->p.published).reversed());
  return List.copyOf(posts.subList(0,Math.min(POST_CAP,posts.size())));
 }
}
