package com.tubeaio.personal;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/** Public hashtag targets only; preserve Unicode tag names. */
final class HashtagLink {
 private HashtagLink(){}
 private static final String NAME="[\\p{L}\\p{M}\\p{N}_]{1,100}";
 static final Pattern PLAIN=Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_/#])#("+NAME+")(?![\\p{L}\\p{M}\\p{N}_])");
 static boolean valid(String tag){return tag!=null&&tag.matches(NAME)&&tag.codePoints().anyMatch(Character::isLetterOrDigit);}
 static String parse(String raw){
  if(raw==null||raw.isBlank())return null;
  try{
   URI uri=URI.create(raw.startsWith("/hashtag/")?"https://www.youtube.com"+raw:raw);
   String host=uri.getHost(),scheme=uri.getScheme();
   if(host==null||uri.getUserInfo()!=null||uri.getPort()!=-1||!("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme)))return null;
   host=host.toLowerCase(Locale.ROOT);
   if(!host.equals("youtube.com")&&!host.endsWith(".youtube.com"))return null;
   String path=uri.getPath();
   if(path==null||!path.startsWith("/hashtag/"))return null;
   String tag=path.substring(9);
   if(tag.endsWith("/"))tag=tag.substring(0,tag.length()-1);
   return valid(tag)?tag:null;
  }catch(IllegalArgumentException e){return null;}
 }
}
