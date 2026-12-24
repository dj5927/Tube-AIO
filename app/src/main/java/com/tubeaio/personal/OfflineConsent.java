package com.tubeaio.personal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Explicit consent before starting a user-requested offline save. */
final class OfflineConsent {
 private static final String PREF="offline_playback";
 private static final String ACCEPTED="accepted_notice_v1";
 private OfflineConsent(){}
 static void confirm(Activity a,Runnable agreed){
  if(a.isFinishing()||a.isDestroyed())return;
  var prefs=a.getSharedPreferences(PREF,Context.MODE_PRIVATE);
  if(prefs.getBoolean(ACCEPTED,false)){agreed.run();return;}
  LinearLayout content=new LinearLayout(a);
  content.setOrientation(LinearLayout.VERTICAL);
  int padding=PanelUi.dp(a,24);
  content.setPadding(padding,PanelUi.dp(a,8),padding,PanelUi.dp(a,8));
  TextView message=new TextView(a);
  message.setText(UiText.t(R.string.offline_consent_message));
  message.setTextSize(15);message.setTextColor(0xffeeeeee);
  message.setLineSpacing(PanelUi.dp(a,4),1);
  content.addView(message,new LinearLayout.LayoutParams(-1,-2));
  CheckBox remember=new CheckBox(a);
  remember.setText(UiText.t(R.string.offline_consent_remember));
  remember.setTextColor(0xffeeeeee);remember.setTextSize(14);
  remember.setButtonTintList(ColorStateList.valueOf(0xffeeeeee));
  remember.setChecked(false);remember.setMinHeight(PanelUi.dp(a,48));
  LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
  cp.topMargin=PanelUi.dp(a,12);content.addView(remember,cp);
  PanelUi.show(a,new AlertDialog.Builder(a)
    .setTitle(UiText.t(R.string.offline_consent_title)).setView(content)
    .setNegativeButton(UiText.t(R.string.ui_cancel),null)
    .setPositiveButton(UiText.t(R.string.offline_consent_agree),(d,w)->{
     if(a.isFinishing()||a.isDestroyed())return;
     if(remember.isChecked())prefs.edit().putBoolean(ACCEPTED,true).apply();
     agreed.run();
    }));
 }
}
