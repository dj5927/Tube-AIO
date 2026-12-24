package com.tubeaio.personal;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.concurrent.Future;

/** Translate visible rows first. Results never overwrite a manually selected original. */
final class CommentTranslationPanel {
 private static final int ACCENT=0xffa9cbff;
 private final Activity activity;
 private final View root;
 private final String videoUrl;
 private final ArrayList<Row> rows=new ArrayList<>();
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final Runnable tick=this::scan;
 private boolean enabled,closed;
 private Future<?> running;
 private Row current;
 private int generation;
 private static final class Row {
  final TextView body,action;
  final String original;
  final CharSequence richOriginal;
  CommentTranslation.Result result;
  boolean originalShown;
  long retryAt;
  Row(TextView body,TextView action,String original,CharSequence richOriginal){this.body=body;this.action=action;this.original=original;this.richOriginal=richOriginal;}
 }
 CommentTranslationPanel(Activity activity,View root,Switch toggle,String videoUrl){
  this.activity=activity;this.root=root;this.videoUrl=videoUrl;
  enabled=CommentTranslation.enabled(activity);
  toggle.setChecked(enabled);
  toggle.setOnCheckedChangeListener((button,on)->{
   enabled=on;CommentTranslation.setEnabled(activity,on);
   for(Row row:rows){row.originalShown=false;render(row);}
   if(on)schedule(0);else stopWork();
  });
  root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   public void onViewAttachedToWindow(View v){schedule(0);}
   public void onViewDetachedFromWindow(View v){closed=true;stopWork();rows.clear();}
  });
  schedule(200);
 }
 void add(TextView body,TextView action,String original,CharSequence richOriginal){
  Row row=new Row(body,action,original,richOriginal);
  row.result=CommentTranslation.cached(activity,original);
  rows.add(row);
  action.setOnClickListener(v->{
   if(!enabled)return;
   if(row.result!=null&&row.result.state()==CommentTranslation.TRANSLATED){
    row.originalShown=!row.originalShown;render(row);
   }else{row.result=null;row.retryAt=0;render(row);schedule(0);}
  });
  render(row);schedule(50);
 }
 private void render(Row row){
  var result=row.result;
  boolean translated=enabled&&result!=null&&result.state()==CommentTranslation.TRANSLATED;
  TextLinks.bind(row.body,translated&&!row.originalShown?TextLinks.translated(row.richOriginal,result.text()):row.richOriginal,videoUrl);
  if(!enabled||!CommentTranslation.hasLetters(row.original)||CommentTranslation.isTargetText(activity,row.original)||
      result!=null&&result.state()==CommentTranslation.ORIGINAL){
   row.action.setVisibility(View.GONE);return;
  }
  row.action.setVisibility(View.VISIBLE);
  row.action.setTextColor(ACCENT);
  if(translated)row.action.setText((row.originalShown?UiText.t(R.string.ui_show_translation):UiText.t(R.string.ui_show_original))+" · "+result.engine());
  else if(result!=null&&result.state()==CommentTranslation.PENDING)row.action.setText(UiText.t(R.string.ui_preparing_translation_model_wi_fi));
  else if(result!=null&&result.state()==CommentTranslation.FAILED)row.action.setText(UiText.t(R.string.ui_retry_translation));
  else row.action.setText(current==row?UiText.t(R.string.ui_translating):UiText.t(R.string.ui_translate));
 }
 private void schedule(long delay){if(closed||!enabled)return;ui.removeCallbacks(tick);ui.postDelayed(tick,delay);}
 private void stopWork(){
  generation++;ui.removeCallbacks(tick);
  if(running!=null)running.cancel(true);
  running=null;
  Row prior=current;current=null;if(prior!=null)render(prior);
 }
 private boolean active(){return !closed&&enabled&&root.isAttachedToWindow()&&root.isShown()&&
   root.isEnabled()&&root.hasWindowFocus()&&!activity.isFinishing()&&!activity.isDestroyed();}
 private void scan(){
  if(closed||!enabled)return;
  if(!active()||current!=null){schedule(400);return;}
  long now=SystemClock.elapsedRealtime();
  rows.removeIf(row->!row.body.isAttachedToWindow());
  for(Row row:rows){
   if(!row.body.isShown()||!row.body.getGlobalVisibleRect(new Rect()))continue;
   if(row.result!=null&&row.result.state()!=CommentTranslation.PENDING)continue;
   if(row.retryAt>now)continue;
   if(!CommentTranslation.hasLetters(row.original)||CommentTranslation.isTargetText(activity,row.original))continue;
   current=row;render(row);
   int ticket=generation;
   final android.content.Context context=activity.getApplicationContext();
   running=CommentTranslation.WORK.submit(()->{
    CommentTranslation.Result result;
    try{result=CommentTranslation.translate(context,row.original);}
    catch(Exception|LinkageError e){result=new CommentTranslation.Result(CommentTranslation.FAILED,row.original,"");}
    final var finished=result;
    ui.post(()->{
     if(closed||ticket!=generation||current!=row)return;
     current=null;running=null;row.result=finished;
     row.retryAt=SystemClock.elapsedRealtime()+15000;
     render(row);schedule(100);
    });
   });
   return;
  }
  schedule(450);
 }
}
