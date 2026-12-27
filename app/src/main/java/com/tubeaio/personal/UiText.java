package com.tubeaio.personal;

import android.content.Context;
import java.util.Locale;

/** Android resource lookup for programmatically created views and services. */
final class UiText {
 private static volatile Context context;
 private UiText(){}
 static void init(Context c){context=c.getApplicationContext();}
 static String t(int id){return context==null?"":context.getString(id);}
 static String metadataFailure(Throwable error){
  MetadataFailure m=MetadataFailure.find(error);
  int id=m==null||!m.refused()?R.string.ui_couldn_t_load_video_information:switch(m.detail){
   case LOGIN->R.string.metadata_login;
   case AGE->R.string.metadata_age;
   case REGION->R.string.metadata_region;
   case PRIVATE->R.string.metadata_private;
   case MEMBERSHIP->R.string.metadata_member;
   case DEVICE->R.string.metadata_device;
   case REMOVED->R.string.metadata_removed;
   case LATER,RELOAD->R.string.metadata_later;
   case NONE->R.string.metadata_unavailable;
  };
  return t(id)+" ("+MetadataFailure.description(error)+")";
 }
 static String languageName(){
  Locale language=Locale.forLanguageTag(t(R.string.ui_language_code));
  return language.getDisplayLanguage(language);
 }
 static Locale locale(){
  if(context==null)return Locale.getDefault();
  var locales=context.getResources().getConfiguration().getLocales();
  return locales.isEmpty()?Locale.ENGLISH:locales.get(0);
 }
}
