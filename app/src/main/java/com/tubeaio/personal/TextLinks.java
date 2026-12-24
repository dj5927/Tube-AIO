package com.tubeaio.personal;

import android.content.*;
import android.net.Uri;
import android.text.*;
import android.text.style.*;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.View;
import android.widget.TextView;
import java.util.Objects;
import org.schabi.newpipe.extractor.stream.Description;

/** Open web links and plain email addresses; never launch arbitrary intent schemes. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class TextLinks {
 private TextLinks(){}
 static CharSequence rich(Description d){
  if(d==null||d.content()==null)return "";
  return "HTML".equals(d.type().name())?Html.fromHtml(d.content(),Html.FROM_HTML_MODE_LEGACY):d.content();
 }
 static void bind(TextView v,CharSequence content){
  bind(v,content,null);
 }
 static void bind(TextView v,CharSequence content,String videoUrl){
  SpannableString s=new SpannableString(content==null?"":content);
  // Linkify plain URLs without losing existing HTML anchor targets.
  SpannableString detected=new SpannableString(s.toString());
  Linkify.addLinks(detected,Linkify.WEB_URLS|Linkify.EMAIL_ADDRESSES);
  for(URLSpan span:detected.getSpans(0,detected.length(),URLSpan.class)){
   int start=detected.getSpanStart(span),end=detected.getSpanEnd(span);
   if(s.getSpans(start,end,URLSpan.class).length==0)s.setSpan(span,start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  }
  VideoLink owner=VideoLink.parse(videoUrl);
  var tags=HashtagLink.PLAIN.matcher(s);
  while(tags.find()){
   String tag=tags.group(1);
   if(!HashtagLink.valid(tag)||s.getSpans(tags.start(),tags.end(),URLSpan.class).length>0)continue;
   s.setSpan(new URLSpan("https://www.youtube.com/hashtag/"+Uri.encode(tag)),tags.start(),tags.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  }
  if(owner!=null){
   var times=VideoLink.TIMECODE.matcher(s);
   while(times.find()){
    long ms=VideoLink.millis(times.group());
    if(ms<0||s.getSpans(times.start(),times.end(),URLSpan.class).length>0)continue;
    s.setSpan(new URLSpan(owner.url()+(owner.shorts()?"?":"&")+"t="+(ms/1000)),times.start(),times.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
   }
  }
  for(URLSpan span:s.getSpans(0,s.length(),URLSpan.class)){
   int start=s.getSpanStart(span),end=s.getSpanEnd(span);s.removeSpan(span);
   String url=span.getURL();
   String hashtag=HashtagLink.parse(url);
   if(hashtag!=null){
    s.setSpan(new ClickableSpan(){
     @Override public void onClick(View widget){
      if(widget.getContext() instanceof MainActivity a)a.openHashtag(hashtag);
     }
    },start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    continue;
   }
   if(owner!=null&&url!=null&&url.startsWith("/watch?"))url="https://www.youtube.com"+url;
   if(owner!=null&&url!=null&&url.startsWith("#t="))url=owner.url()+url;
   Uri uri=Uri.parse(url==null?"":url);
   VideoLink video=VideoLink.parse(url);
   String scheme=uri.getScheme();
   boolean email="mailto".equalsIgnoreCase(scheme)&&android.util.Patterns.EMAIL_ADDRESS.matcher(Objects.toString(uri.getSchemeSpecificPart(),"")).matches();
   if(!email&&(!("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme))||uri.getHost()==null||uri.getUserInfo()!=null))continue;
   s.setSpan(new ClickableSpan(){
    @Override public void onClick(View widget){
     if(video!=null&&widget.getContext() instanceof MainActivity a){a.openVideoLink(video);return;}
     try{widget.getContext().startActivity(email?new Intent(Intent.ACTION_SENDTO,uri):new Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE));}
     catch(ActivityNotFoundException|SecurityException ignored){}
    }
   },start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  }
  v.setLinkTextColor(0xffa9cbff);
  v.setText(s);
  v.setMovementMethod(s.getSpans(0,s.length(),ClickableSpan.class).length>0?LinkMovementMethod.getInstance():null);
 }
 static CharSequence translated(CharSequence original,String translation){
  SpannableStringBuilder result=new SpannableStringBuilder(translation);
  if(original instanceof Spanned source){
   for(URLSpan link:source.getSpans(0,source.length(),URLSpan.class)){
    String url=link.getURL();if(url!=null&&!result.toString().contains(url))result.append("\n").append(url);
   }
  }
  SpannableString detected=new SpannableString(original.toString());Linkify.addLinks(detected,Linkify.WEB_URLS);
  for(URLSpan link:detected.getSpans(0,detected.length(),URLSpan.class)){
   String url=link.getURL();if(url!=null&&!result.toString().contains(url))result.append("\n").append(url);
  }
  return result;
 }
}
