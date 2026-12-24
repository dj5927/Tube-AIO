package com.tubeaio.personal;
public final class FeedLayoutSmoke {
 public static void main(String[] args){
  if(FeedLayout.shortsColumns(360,false)!=2||FeedLayout.shortsColumns(360,true)!=3||
     FeedLayout.shortsColumns(600,false)!=4||FeedLayout.shortsColumns(840,true)!=4||
     FeedLayout.columns(599)!=1||FeedLayout.columns(600)!=2)throw new AssertionError();
  System.out.println("FeedLayoutSmoke PASS");
 }
}
