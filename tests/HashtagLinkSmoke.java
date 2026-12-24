package com.tubeaio.personal;
public class HashtagLinkSmoke {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  check("강아지".equals(HashtagLink.parse("https://www.youtube.com/hashtag/%EA%B0%95%EC%95%84%EC%A7%80")));
  check("게임".equals(HashtagLink.parse("/hashtag/게임")));
  check("Shorts".equals(HashtagLink.parse("https://m.youtube.com/hashtag/Shorts?si=abc")));
  check("foo_bar".equals(HashtagLink.parse("https://youtube.com/hashtag/foo_bar/")));
  check(HashtagLink.parse("https://youtube.com.evil.test/hashtag/foo")==null);
  check(HashtagLink.parse("https://youtube.com/hashtag/foo%2Fbar")==null);
  check(HashtagLink.parse("https://youtube.com/hashtag/foo%20bar")==null);
  check(HashtagLink.parse("https://youtube.com@evil.test/hashtag/foo")==null);
  check(HashtagLink.parse("https://youtube.com/watch?v=abcdefghijk")==null);
  var m=HashtagLink.PLAIN.matcher("#강아지 #BichonFrise #犬 #123");
  int count=0;while(m.find())count++;check(count==4);
  check(!HashtagLink.PLAIN.matcher("abc#tag").find());
  check(!HashtagLink.PLAIN.matcher("https://example.org/#anchor").find());
  check(!HashtagLink.valid("_"));
  System.out.println("HashtagLinkSmoke PASS");
 }
}
