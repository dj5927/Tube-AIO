package com.tubeaio.personal;
import java.util.*;
public final class MusicAlbumsSmoke {
 private static int checks;
 private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
 public static void main(String[] args){
  var a=new MusicAlbums.Track("abcdefghijk","한글 노래","Artist","",180);
  var b=new MusicAlbums.Track("123456789ab","Song B","Band","",200);
  var c=new MusicAlbums.Track("xyzXYZabcDE","Song C","Band","",210);
  var list=new MusicAlbums.Album("id-1","내 앨범",List.of(a,b,c));
  var second=new MusicAlbums.Album("id-2","다른 앨범",List.of(b));
  check(MusicAlbums.decode(MusicAlbums.encode(List.of(list,second))).equals(List.of(list,second)),"lossless Unicode round trip");
  check(MusicAlbums.decode("bad").isEmpty(),"corrupt metadata");
  check(MusicAlbums.decode("[{\"id\":\"x\",\"name\":\" \"}]").isEmpty(),"blank name");
  check(MusicAlbums.decode(MusicAlbums.encode(List.of(new MusicAlbums.Album("x","dup",List.of(a,a,b))))).get(0).tracks().equals(List.of(a,b)),"dedup");
  check(!MusicAlbums.nameAvailable(List.of(list,second),"내 앨범",null),"duplicate");
  check(MusicAlbums.nameAvailable(List.of(list,second),"내 앨범","id-1"),"rename itself");
  check(MusicAlbums.nameAvailable(List.of(list,second),"새 앨범",null),"new name");
  check(MusicAlbums.cleanName("  테스트  ").equals("테스트"),"trim");
  check(!MusicAlbums.validId("https://foo"),"invalid id");
  check(a.url().equals("https://music.youtube.com/watch?v=abcdefghijk"),"canonical music reference");
  check(MusicAlbums.order(list,false,new Random(1)).equals(list.tracks()),"stored order");
  Set<List<MusicAlbums.Track>> orders=new HashSet<>();
  Random random=new Random(99);
  for(int i=0;i<100;i++){
   var order=MusicAlbums.order(list,true,random);orders.add(List.copyOf(order));
   check(order.size()==3&&new HashSet<>(order).equals(new HashSet<>(list.tracks())),"shuffle exactly once");
  }
  check(orders.size()==6,"all permutations");
  check(list.tracks().equals(List.of(a,b,c)),"stored order unchanged");
  System.out.println("PASS "+checks+" music album model checks");
 }
}