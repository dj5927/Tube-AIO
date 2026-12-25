package com.tubeaio.personal;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Collections;

final class OfficialPlayback {
 private OfficialPlayback(){}
 static Dialog show(Activity activity,String id,Runnable close){return show(activity,id,0,close);}
 static Dialog show(Activity activity,String id,long positionMs,Runnable close){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))return null;
  long seconds=OfficialResume.seconds(positionMs);
  String embed=OfficialResume.embed(id,positionMs);
  Uri external=Uri.parse(OfficialResume.external(id,positionMs));
  Dialog dialog=new Dialog(activity);
  dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  FrameLayout parent=new FrameLayout(activity);
  parent.setBackgroundColor(0xff161616);
  LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);
  parent.addView(body,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
  LinearLayout bar=new LinearLayout(activity);bar.setGravity(Gravity.CENTER_VERTICAL);
  TextView title=new TextView(activity);title.setTextColor(Color.WHITE);title.setTextSize(16);
  title.setPadding(PanelUi.dp(activity,12),0,0,0);title.setText(UiText.t(R.string.ui_official_player)+(seconds>0?" · "+OfficialResume.time(seconds):""));
  bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  bar.addView(PanelUi.close(activity,UiText.t(R.string.ui_close),dialog::dismiss));
  body.addView(bar,new LinearLayout.LayoutParams(-1,-2));
  WebView web=new WebView(activity);
  web.setBackgroundColor(Color.BLACK);
  web.getSettings().setJavaScriptEnabled(true);
  web.getSettings().setDomStorageEnabled(true);
  web.getSettings().setAllowFileAccess(false);
  web.getSettings().setAllowContentAccess(false);
  web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  web.getSettings().setMediaPlaybackRequiresUserGesture(true);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
    if(!request.isForMainFrame())return false;
    Uri u=request.getUrl();
    return !("https".equals(u.getScheme())&&"www.youtube.com".equals(u.getHost())&&u.getPath()!=null
        &&u.getPath().startsWith("/embed/"));
   }
  });
  int screen=activity.getResources().getConfiguration().screenWidthDp;
  int maxHeight=Math.max(160,activity.getResources().getConfiguration().screenHeightDp-124);
  body.addView(web,new LinearLayout.LayoutParams(-1,PanelUi.dp(activity,Math.min(maxHeight,Math.max(200,(screen-24)*9/16)))));
  Button inYoutube=new Button(activity);inYoutube.setAllCaps(false);inYoutube.setText(UiText.t(R.string.ui_open_in_external_app_or_browser));
  inYoutube.setOnClickListener(v->{
   try{activity.startActivity(new Intent(Intent.ACTION_VIEW,external));dialog.dismiss();}
   catch(android.content.ActivityNotFoundException e){
    Toast.makeText(activity,UiText.t(R.string.ui_no_app_available_to_open_video_link),Toast.LENGTH_SHORT).show();
   }
  });
  body.addView(inYoutube,new LinearLayout.LayoutParams(-1,PanelUi.dp(activity,48)));
  WebChromeClient chrome=new WebChromeClient(){
   View custom;CustomViewCallback callback;
   @Override public void onShowCustomView(View view,CustomViewCallback cb){
    if(custom!=null){cb.onCustomViewHidden();return;}
    custom=view;callback=cb;body.setVisibility(View.GONE);
    parent.addView(view,new FrameLayout.LayoutParams(-1,-1));
    if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);
   }
   @Override public void onHideCustomView(){
    if(custom==null)return;
    parent.removeView(custom);custom=null;body.setVisibility(View.VISIBLE);
    if(callback!=null){callback.onCustomViewHidden();callback=null;}
    if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-2);
   }
  };
  web.setWebChromeClient(chrome);
  dialog.setContentView(parent);
  dialog.setOnDismissListener(d->{
   chrome.onHideCustomView();web.stopLoading();web.onPause();body.removeView(web);web.destroy();close.run();
  });
  dialog.show();
  if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-2);
  web.loadUrl(embed,Collections.singletonMap("Referer","https://"+activity.getPackageName()+"/"));
  return dialog;
 }
}
