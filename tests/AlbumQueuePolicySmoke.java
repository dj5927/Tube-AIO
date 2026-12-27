package com.tubeaio.personal;
public final class AlbumQueuePolicySmoke {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  check(AlbumQueuePolicy.nextMode(0)==1&&AlbumQueuePolicy.nextMode(1)==2&&AlbumQueuePolicy.nextMode(2)==0);
  for(int size=1;size<=25;size++)for(int index=0;index<size;index++)for(int mode=0;mode<=2;mode++)for(int delta:new int[]{-1,1}){
   int expected=index+delta;
   if(expected<0||expected>=size)expected=mode==1&&size>1?(expected<0?size-1:0):-1;
   check(AlbumQueuePolicy.target(size,index,delta,mode)==expected);
  }
  check(AlbumQueuePolicy.loopCurrent(1,1)&&AlbumQueuePolicy.loopCurrent(3,2)&&!AlbumQueuePolicy.loopCurrent(2,1)&&!AlbumQueuePolicy.loopCurrent(1,0));
  var songs=java.util.List.of("a","b","c");
  check(AlbumQueuePolicy.nextPlayable(songs,0,java.util.Set.of("a"),false)==1);
  check(AlbumQueuePolicy.nextPlayable(songs,1,java.util.Set.of("a","b"),false)==2);
  check(AlbumQueuePolicy.nextPlayable(songs,2,java.util.Set.of("a","b","c"),true)==-1);
  check(AlbumQueuePolicy.nextPlayable(songs,2,java.util.Set.of("c"),false)==-1);
  check(AlbumQueuePolicy.nextPlayable(songs,2,java.util.Set.of("a"),true)==1);
  check(AlbumQueuePolicy.nextPlayable(java.util.List.of("a"),0,java.util.Set.of("a"),true)==-1);
  System.out.println("PASS 1950 album transition checks, repeat mode, bounded refusal skip");
 }
}