package com.tubeaio.personal;

import java.io.StringReader;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

/** Bounded TTML timeline. Caption timing is expressed in media milliseconds. */
final class CaptionTimeline {
 record Cue(long start,long end,String text){}
 private static final int MAX_CUES=30000,MAX_TEXT=2000;
 private final List<Cue> cues;
 private final long[] endMax;
 CaptionTimeline(List<Cue> input){
  ArrayList<Cue> sorted=new ArrayList<>(input);
  sorted.sort(Comparator.comparingLong(Cue::start).thenComparingLong(Cue::end));
  cues=List.copyOf(sorted);endMax=new long[cues.size()];
  long end=0;for(int i=0;i<cues.size();i++){end=Math.max(end,cues.get(i).end());endMax[i]=end;}
 }
 int size(){return cues.size();}
 Cue at(int index){return cues.get(index);}
 int next(long position){
  int lo=0,hi=cues.size();
  while(lo<hi){int mid=(lo+hi)>>>1;if(cues.get(mid).start()<=position)lo=mid+1;else hi=mid;}
  return lo;
 }
 List<Cue> active(long position){
  ArrayList<Cue> result=new ArrayList<>();
  for(int i=next(position)-1;i>=0&&endMax[i]>position;i--){
   Cue cue=cues.get(i);if(cue.end()>position)result.add(cue);
   if(result.size()>=8)break;
  }
  Collections.reverse(result);return result;
 }
 static long millis(String raw){
  if(raw==null)return -1;
  String s=raw.trim();
  try{
   double seconds;
   if(s.contains(":")){
    String[] parts=s.split(":");
    if(parts.length!=3)return -1;
    seconds=Double.parseDouble(parts[0])*3600+Double.parseDouble(parts[1])*60+Double.parseDouble(parts[2]);
   }else if(s.endsWith("ms"))seconds=Double.parseDouble(s.substring(0,s.length()-2))/1000;
   else if(s.endsWith("s"))seconds=Double.parseDouble(s.substring(0,s.length()-1));
   else if(s.endsWith("m"))seconds=Double.parseDouble(s.substring(0,s.length()-1))*60;
   else if(s.endsWith("h"))seconds=Double.parseDouble(s.substring(0,s.length()-1))*3600;
   else return -1;
   if(!Double.isFinite(seconds)||seconds<0||seconds>864000)return -1;
   return Math.round(seconds*1000);
  }catch(NumberFormatException e){return -1;}
 }
 static CaptionTimeline parse(String xml)throws Exception{
  if(xml==null||xml.isBlank()||xml.length()>8*1024*1024||xml.toUpperCase(Locale.ROOT).contains("<!DOCTYPE")||
      xml.toUpperCase(Locale.ROOT).contains("<!ENTITY"))throw new IllegalArgumentException("Invalid caption document");
  DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
  factory.setNamespaceAware(true);factory.setExpandEntityReferences(false);
  var builder=factory.newDocumentBuilder();
  builder.setEntityResolver((publicId,systemId)->new InputSource(new StringReader("")));
  Document doc=builder.parse(new InputSource(new StringReader(xml)));
  NodeList paragraphs=doc.getElementsByTagNameNS("*","p");
  if(paragraphs.getLength()==0)paragraphs=doc.getElementsByTagName("p");
  ArrayList<Cue> cues=new ArrayList<>();
  for(int i=0;i<paragraphs.getLength()&&cues.size()<MAX_CUES;i++){
   Element p=(Element)paragraphs.item(i);
   long start=millis(p.getAttribute("begin")),end=millis(p.getAttribute("end")),duration=millis(p.getAttribute("dur"));
   if(start<0)continue;if(end<0&&duration>0)end=start+duration;
   if(end<=start)continue;
   StringBuilder body=new StringBuilder();collect(p,body,0);
   String text=body.toString().replaceAll("[\\t\\r ]+"," ").replaceAll(" *\\n *","\n").trim();
   if(!text.isEmpty())cues.add(new Cue(start,end,text));
  }
  return new CaptionTimeline(cues);
 }
 private static void collect(Node node,StringBuilder text,int depth){
  if(depth>24||text.length()>=MAX_TEXT)return;
  for(Node child=node.getFirstChild();child!=null&&text.length()<MAX_TEXT;child=child.getNextSibling()){
   if(child.getNodeType()==Node.TEXT_NODE||child.getNodeType()==Node.CDATA_SECTION_NODE){
    String value=child.getNodeValue();if(value!=null)text.append(value,0,Math.min(value.length(),MAX_TEXT-text.length()));
   }else if(child.getNodeType()==Node.ELEMENT_NODE){
    String name=child.getLocalName();if(name==null)name=child.getNodeName();
    if("br".equalsIgnoreCase(name))text.append('\n');else collect(child,text,depth+1);
   }
  }
 }
}
