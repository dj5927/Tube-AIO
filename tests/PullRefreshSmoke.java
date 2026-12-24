package com.tubeaio.personal;

import static com.tubeaio.personal.PullRefreshGesture.Move.*;

public final class PullRefreshSmoke {
 private static void equal(Object actual,Object expected){
  if(!expected.equals(actual))throw new AssertionError("Expected "+expected+", got "+actual);
 }
 public static void main(String[] args){
  PullRefreshGesture g=new PullRefreshGesture();
  g.begin(true,100,100);
  equal(g.move(102,117,12,24,true),PASS);
  equal(g.move(105,139,12,24,true),CAPTURE);
  equal(g.distance(139),39f);
  equal(g.ready(113,170,78),false);
  equal(g.move(110,204,12,24,true),HELD);
  equal(g.end(110,204,78,true),true);
  equal(g.distance(204),0f);
  equal(g.end(110,204,78,true),false);
  g.begin(false,0,0);equal(g.move(0,200,12,24,true),PASS);
  g.begin(true,0,0);equal(g.move(0,-35,12,24,true),PASS);equal(g.move(0,170,12,24,true),PASS);
  g.begin(true,0,0);equal(g.move(55,8,12,24,true),PASS);equal(g.move(60,170,12,24,true),PASS);
  g.begin(true,0,0);equal(g.move(0,35,12,24,true),CAPTURE);equal(g.end(0,14,78,true),false);
  g.begin(true,0,0);equal(g.move(0,35,12,24,true),CAPTURE);equal(g.end(0,120,78,false),false);
  g.begin(true,0,0);equal(g.move(0,35,12,24,true),CAPTURE);g.reset();equal(g.end(0,120,78,true),false);
  g.begin(true,0,0);equal(g.move(0,40,12,24,false),PASS);
  System.out.println("PASS pull gesture scope, threshold, horizontal/upward rejection, cancellation, and single trigger");
 }
}
