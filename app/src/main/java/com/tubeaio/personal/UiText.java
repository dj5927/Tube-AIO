package com.tubeaio.personal;

import android.content.Context;
import java.util.Locale;

/** Android resource lookup for programmatically created views and services. */
final class UiText {
 private static volatile Context context;
 private UiText(){}
 static void init(Context c){context=c.getApplicationContext();}
 static String t(int id){return context==null?"":context.getString(id);}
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
