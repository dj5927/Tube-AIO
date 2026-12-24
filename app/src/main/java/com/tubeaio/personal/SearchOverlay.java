package com.tubeaio.personal;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** In-activity overlay: opening the IME never changes the player or navigation state. */
final class SearchOverlay extends FrameLayout {
 private final Activity activity;
 private final EditText input;
 private final boolean inline;
 private TextWatcher watcher;
 private final LinearLayout suggestions;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newFixedThreadPool(2);
 private final Consumer<String> submit;
 private final Runnable close;
 private Future<?> pending;
 private long generation;
 private boolean disposed;
 private final Runnable lookup=this::lookup;
 SearchOverlay(Activity a,String initial,String hint,Consumer<String> submit,Runnable close){
  this(a,initial,hint,submit,close,null);
 }
 SearchOverlay(Activity a,String initial,String hint,Consumer<String> submit,Runnable close,EditText existing){
  super(a);activity=a;this.submit=submit;this.close=close;
  inline=existing!=null;
  setElevation(dp(24));setClickable(true);
  setOnClickListener(v->close.run());
  LinearLayout card=new LinearLayout(a);card.setOrientation(LinearLayout.VERTICAL);
  card.setBackgroundColor(0xff151515);card.setClickable(true);
  addView(card,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
  if(inline){input=existing;input.setFocusableInTouchMode(true);input.setCursorVisible(true);}
  else{
  LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(5),dp(4),dp(5),dp(4));
  card.addView(bar,new LinearLayout.LayoutParams(-1,dp(56)));
  ImageButton back=icon(NavIcon.BACK,UiText.t(R.string.ui_close_search),close);
  bar.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
  input=new EditText(a);input.setSingleLine(true);input.setTextSize(16);input.setTextColor(Color.WHITE);input.setHintTextColor(0xffb0b0b0);
  input.setHint(hint);input.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
  input.setBackground(PanelUi.round(a,0xff292929,20));input.setPadding(dp(12),0,dp(12),0);
  bar.addView(input,new LinearLayout.LayoutParams(0,dp(43),1));
  bar.addView(icon(NavIcon.SEARCH,UiText.t(R.string.ui_run_search),()->accept(input.getText().toString())),new LinearLayout.LayoutParams(dp(44),dp(44)));
  }
  input.setOnEditorActionListener((v,action,event)->{
   if(action==EditorInfo.IME_ACTION_SEARCH||event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER&&event.getAction()==KeyEvent.ACTION_UP){accept(input.getText().toString());return true;}
   return false;
  });
  ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);
  suggestions=new LinearLayout(a);suggestions.setOrientation(LinearLayout.VERTICAL);
  scroll.addView(suggestions);
  card.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
  // Constrain the list to the visible area above the IME on compact screens.
  addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   int max=Math.max(dp(40),getHeight()-(inline?0:dp(60))),height=Math.min(suggestions.getChildCount()*dp(44),max);
   if(scroll.getLayoutParams().height!=height){scroll.getLayoutParams().height=height;scroll.requestLayout();}
  });
  watcher=new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){changed();}
   public void afterTextChanged(Editable s){}
  };
  input.addTextChangedListener(watcher);
  if(!inline)input.setText(initial);input.setSelection(input.length());
  changed();
 }
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private ImageButton icon(int type,String desc,Runnable action){
  ImageButton b=new ImageButton(activity);b.setContentDescription(desc);b.setImageDrawable(new NavIcon(type,Color.WHITE));
  b.setBackgroundColor(Color.TRANSPARENT);b.setPadding(dp(11),dp(11),dp(11),dp(11));b.setScaleType(ImageView.ScaleType.FIT_CENTER);
  b.setOnClickListener(v->action.run());return b;
 }
 void focus(){
  input.requestFocus();input.post(()->{if(!disposed)activity.getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);});
 }
 private void accept(String s){String term=s.trim();if(!term.isEmpty())submit.accept(term);}
 private void changed(){
  generation++;ui.removeCallbacks(lookup);
  if(pending!=null)pending.cancel(true);
  suggestions.removeAllViews();
  String term=input.getText().toString().trim();
  if(!term.isEmpty()&&term.length()<=180&&!term.startsWith("https://"))ui.postDelayed(lookup,180);
 }
 private void lookup(){
  if(disposed)return;
  final long ticket=generation;final String term=input.getText().toString().trim();
  pending=worker.submit(()->{
   List<String> data;
   try{data=ContentLocale.YOUTUBE.getSuggestionExtractor().suggestionList(term);}
   catch(Exception e){data=Collections.emptyList();}
   final List<String> ranked=data;
   ui.post(()->{
    if(disposed||ticket!=generation||!term.equals(input.getText().toString().trim()))return;
    suggestions.removeAllViews();
    LinkedHashSet<String> unique=new LinkedHashSet<>();
    for(String value:ranked){
     if(value==null||value.isBlank()||!unique.add(value))continue;
     TextView line=new TextView(activity);line.setText("⌕   "+value);line.setTextColor(Color.WHITE);line.setTextSize(15);
     line.setSingleLine(true);line.setEllipsize(TextUtils.TruncateAt.END);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(18),0,dp(10),0);
     line.setContentDescription(value);line.setOnClickListener(v->accept(value));
     suggestions.addView(line,new LinearLayout.LayoutParams(-1,dp(44)));
     if(unique.size()==8)break;
    }
    ScrollView scroll=(ScrollView)suggestions.getParent();
    scroll.getLayoutParams().height=Math.min(suggestions.getChildCount()*dp(44),Math.max(dp(40),getHeight()-(inline?0:dp(60))));
    scroll.requestLayout();
    android.util.Log.d("TubeSuggest","received="+unique.size());
   });
  });
 }
 void dispose(){
  if(disposed)return;disposed=true;generation++;
  ui.removeCallbacksAndMessages(null);
  if(pending!=null)pending.cancel(true);worker.shutdownNow();
  if(watcher!=null)input.removeTextChangedListener(watcher);
  activity.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
  input.clearFocus();
  if(inline){input.setFocusable(false);input.setCursorVisible(false);input.setOnEditorActionListener(null);}
 }
}
