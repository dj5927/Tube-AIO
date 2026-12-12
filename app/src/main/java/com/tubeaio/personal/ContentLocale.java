package com.tubeaio.personal;

import java.util.Locale;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.localization.*;

final class ContentLocale {
 private static volatile Locale preferred=Locale.US;
 // The stock service silently substitutes its default locale for unsupported languages.
 static final org.schabi.newpipe.extractor.services.youtube.YoutubeService YOUTUBE=
     new org.schabi.newpipe.extractor.services.youtube.YoutubeService(org.schabi.newpipe.extractor.ServiceList.YouTube.getServiceId()){
      @Override public Localization getLocalization(){return localization(preferred);}
      @Override public ContentCountry getContentCountry(){return new ContentCountry(region(preferred));}
     };
 private ContentLocale(){}
 private static Localization localization(Locale locale){
  String code=language(locale);int dash=code.indexOf(45);return dash<0?new Localization(code):new Localization(code.substring(0,dash),code.substring(dash+1));
 }
 static void use(Locale locale){
  if(locale==null||locale.getLanguage().isEmpty())locale=Locale.US;
  preferred=locale;
  NewPipe.setupLocalization(localization(locale),new ContentCountry(region(locale)));
 }
 static Locale current(){return preferred;}
 static String query(Locale locale){return "&hl="+language(locale)+"&gl="+region(locale);}
 static String header(Locale locale){
  String base=locale.getLanguage(),tag=locale.toLanguageTag();
  return tag.equalsIgnoreCase(base)?tag:tag+", "+base+";q=0.9";
 }
 private static String language(Locale locale){
  String lang=locale.getLanguage(),region=region(locale);
  if(lang.equals("zh"))return lang+"-"+region;
  if(lang.equals("pt")&&(region.equals("BR")||region.equals("PT")))return lang+"-"+region;
  if(lang.equals("es")&&region.equals("419"))return "es-419";
  return lang;
 }
 static String region(Locale locale){
  String r=locale.getCountry();
  if(r.matches("[A-Z]{2}"))return r;
  return switch(locale.getLanguage()){
   case "ko"->"KR";case "ja"->"JP";case "zh"->"Hant".equals(locale.getScript())?"TW":"CN";
   case "fr"->"FR";case "de"->"DE";case "es"->"ES";case "pt"->"BR";case "it"->"IT";
   case "id"->"ID";case "vi"->"VN";case "th"->"TH";case "hi","bn"->"IN";case "ru"->"RU";case "tr"->"TR";
   default->"US";
  };
 }
}
