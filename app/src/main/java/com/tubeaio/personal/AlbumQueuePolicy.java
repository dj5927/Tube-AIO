package com.tubeaio.personal;

/** Album repeat is distinct from player repeat and never adds recommendations. */
final class AlbumQueuePolicy {
 static final int OFF=0,ALL=1,ONE=2;
 private AlbumQueuePolicy(){}
 static int nextMode(int mode){return mode==OFF?ALL:mode==ALL?ONE:OFF;}
 static int target(int size,int index,int delta,int mode){
  if(size<=0||index<0||index>=size)return -1;
  long wanted=(long)index+delta;
  if(wanted>=0&&wanted<size)return (int)wanted;
  if(mode==ALL&&size>1&&Math.abs(delta)==1)return wanted<0?size-1:0;
  return -1;
 }
 static boolean loopCurrent(int size,int mode){return size>0&&(mode==ONE||mode==ALL&&size==1);}
 static int nextPlayable(java.util.List<String> items,int index,java.util.Set<String> refused,boolean wrap){
  int size=items.size();if(index<0||index>=size)return -1;
  for(int step=1;step<size;step++){
   int at=index+step;
   if(at>=size){if(!wrap)return -1;at%=size;}
   if(!refused.contains(items.get(at)))return at;
  }
  return -1;
 }
}