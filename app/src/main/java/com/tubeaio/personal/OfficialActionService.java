package com.tubeaio.personal;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;
import java.text.Normalizer;
import java.util.*;
import java.util.function.Predicate;

/**
 * Optional, foreground, single-request UI assistance. No account credentials,
 * clipboard, coordinate taps, background posting, retries or batch actions.
 */
@androidx.media3.common.util.UnstableApi
public final class OfficialActionService extends AccessibilityService {
 private static final String YOUTUBE="com.google.android.youtube";
 private static volatile OfficialActionService connected;
 private static int lastResult;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private Request request;
 private static final int VERIFY=0, OPEN_COMMENTS=1, EDIT=2, SEND=3, CHECK_LIKE=4, CHECK_COMMENT=5;
 private static final long TIMEOUT=12000;
 private static final class Request {
  final String id,title,channel,draft;
  final String alternateTitle,alternateChannel;
  final long until=SystemClock.elapsedRealtime()+TIMEOUT;
  int stage=VERIFY,window=-1;
  boolean entered;
  long awaySince;
  int reason=R.string.auto_diag_open;
  Request(String id,String title,String channel,String draft,String alternateTitle,String alternateChannel){
   this.id=id;this.title=norm(title);this.channel=norm(channel);this.draft=draft;
   this.alternateTitle=norm(alternateTitle);this.alternateChannel=norm(alternateChannel);
  }
 }
 static boolean ready(){return connected!=null;}
 static boolean inProgress(){return connected!=null&&connected.request!=null;}
 static int consumeResult(){int result=lastResult;lastResult=0;return result;}
 static boolean begin(String id,String title,String channel,String draft,String alternateTitle,String alternateChannel){
  OfficialActionService s=connected;
  if(s==null||s.request!=null||id==null||!id.matches("[A-Za-z0-9_-]{11}")||norm(title).isEmpty()||norm(channel).isEmpty())return false;
  lastResult=0;s.request=new Request(id,title,channel,draft,alternateTitle,alternateChannel);s.ui.postDelayed(s.tick,120);
  android.util.Log.i("TubeOfficialAction","request started");
  return true;
 }
 static void cancel(){OfficialActionService s=connected;if(s!=null&&s.request!=null){
  lastResult=s.request.reason==R.string.auto_diag_result?R.string.auto_diag_result:R.string.auto_diag_returned;
  android.util.Log.i("TubeOfficialAction","request canceled on return");
  s.clear();
 }}
 private void clear(){request=null;ui.removeCallbacks(tick);}
 @Override protected void onServiceConnected(){connected=this;}
 @Override public void onInterrupt(){if(request!=null){lastResult=request.reason==R.string.auto_diag_result?R.string.auto_diag_result:R.string.auto_diag_service;android.util.Log.i("TubeOfficialAction","service interrupted");}clear();}
 @Override public void onDestroy(){if(request!=null)lastResult=request.reason==R.string.auto_diag_result?R.string.auto_diag_result:R.string.auto_diag_service;clear();if(connected==this)connected=null;super.onDestroy();}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){
  if(request==null||e==null||!YOUTUBE.contentEquals(Objects.toString(e.getPackageName(),"")))return;
  // Keep the polling deadline independent of the stream of window events.
 }
 private final Runnable tick=new Runnable(){@Override public void run(){
  Request r=request;if(r==null)return;
  long now=SystemClock.elapsedRealtime();
  if(now>=r.until){finish(r.reason,r.entered);return;}
  AccessibilityNodeInfo root=youtubeRoot();
  if(root!=null){
   if(!r.entered)android.util.Log.i("TubeOfficialAction","YouTube window entered");
   r.entered=true;r.awaySince=0;
   try{step(root,r);}catch(RuntimeException e){finish(R.string.auto_action_unconfirmed,true);}
  }else if(r.entered){
   AccessibilityNodeInfo active=getRootInActiveWindow();
   if(active!=null&&!YOUTUBE.contentEquals(Objects.toString(active.getPackageName(),""))){
    if(r.awaySince==0)r.awaySince=now;
    // Notification and keyboard overlays may temporarily own focus. Never
    // operate behind them; wait within the original request deadline.
    String pkg=Objects.toString(active.getPackageName(),"");
    if(!"com.android.systemui".equals(pkg)&&now-r.awaySince>=1800){
     finish(r.reason==R.string.auto_diag_result?R.string.auto_diag_result:R.string.auto_diag_returned,false);return;
    }
   }
  }
  if(request==r)ui.postDelayed(this,150);
 }};
 private AccessibilityNodeInfo youtubeRoot(){
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root!=null&&YOUTUBE.contentEquals(Objects.toString(root.getPackageName(),"")))return root;
  // During IME display Android may briefly make the input-method window active.
  // Only use the focused application window, never a background YouTube task.
  boolean ime=false;
  for(var w:getWindows())if(w.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD&&(w.isActive()||w.isFocused()))ime=true;
  if(ime)for(var w:getWindows())if(w.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION&&(w.isFocused()||w.isActive())){
   var candidate=w.getRoot();
   if(candidate!=null&&YOUTUBE.contentEquals(Objects.toString(candidate.getPackageName(),"")))return candidate;
  }
  return null;
 }
 private static String norm(CharSequence text){
  return Normalizer.normalize(Objects.toString(text,""),Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").trim();
 }
 private static String desc(AccessibilityNodeInfo n){return norm(n.getContentDescription());}
 private static String txt(AccessibilityNodeInfo n){return norm(n.getText());}
 private static boolean label(AccessibilityNodeInfo n,String... names){
  for(String name:names){String v=norm(name);if(v.equals(desc(n))||v.equals(txt(n)))return true;}
  return false;
 }
 private static List<AccessibilityNodeInfo> nodes(AccessibilityNodeInfo root){
  ArrayList<AccessibilityNodeInfo> result=new ArrayList<>();
  ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();queue.add(root);
  while(!queue.isEmpty()&&result.size()<800){
   AccessibilityNodeInfo n=queue.removeFirst();
   if(!YOUTUBE.contentEquals(Objects.toString(n.getPackageName(),"")))continue;
   if(n.isVisibleToUser())result.add(n);
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)queue.addLast(c);}
  }
  return result;
 }
 private static AccessibilityNodeInfo unique(List<AccessibilityNodeInfo> all,Predicate<AccessibilityNodeInfo> match){
  AccessibilityNodeInfo found=null;
  for(AccessibilityNodeInfo n:all)if(match.test(n)){if(found!=null&&!found.equals(n))return null;found=n;}
  return found;
 }
 private static boolean click(AccessibilityNodeInfo n){
  return n!=null&&n.isEnabled()&&n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
 }
 private static boolean watch(List<AccessibilityNodeInfo> all){
  return all.stream().anyMatch(n->(YOUTUBE+":id/watch_player").equals(n.getViewIdResourceName()));
 }
 private static boolean identity(List<AccessibilityNodeInfo> all,Request r){
  if(!watch(all))return false;
  boolean title=all.stream().anyMatch(n->exact(n,r.title)||exact(n,r.alternateTitle));
  boolean channel=all.stream().anyMatch(n->channelLabel(n,r.channel)||channelLabel(n,r.alternateChannel));
  return title&&channel;
 }
 private static boolean exact(AccessibilityNodeInfo n,String value){
  return !value.isEmpty()&&(value.equals(txt(n))||value.equals(desc(n)));
 }
 private static boolean channelLabel(AccessibilityNodeInfo n,String channel){
  if(channel.isEmpty())return false;
  String d=desc(n);
  return exact(n,channel)||(d.startsWith(channel+" ")&&(d.contains("subscribers")||d.contains("구독자")||d.contains("登録者")))||
   d.equals("subscribe to "+channel+".")||d.equals(channel+"을(를) 구독합니다.");
 }
 private static boolean signIn(List<AccessibilityNodeInfo> all){
  return all.stream().anyMatch(n->label(n,"Sign in","Log in","로그인","ログイン","登录","Sign in to like videos","Sign in to comment","댓글을 작성하려면 로그인하세요"));
 }
 private static boolean likeLabel(AccessibilityNodeInfo n){
  String d=desc(n);
  return d.startsWith("like this video along with ")||d.equals("like this video")||
    d.equals("이 동영상에 좋아요 표시")||d.startsWith("이 동영상에 좋아요를 표시")||
    d.matches("다른 사용자 [0-9,.]+명과 함께 이 동영상에 좋아요 표시")||
    d.equals("この動画を高く評価")||d.equals("赞此视频");
 }
 private static boolean unliked(AccessibilityNodeInfo n){
  return n.isClickable()&&n.isEnabled()&&!n.isChecked()&&!n.isSelected()&&!liked(n)&&likeLabel(n);
 }
 private static boolean liked(AccessibilityNodeInfo n){
  String d=desc(n);
  return n.isClickable()&&((n.isCheckable()&&n.isChecked()&&likeLabel(n))||d.startsWith("unlike this video")||d.startsWith("remove like")||
   d.contains("좋아요 취소")||d.contains("좋아요 표시 취소")||d.contains("高評価を取り消")||d.contains("取消赞"));
 }
 private static boolean commentEntry(AccessibilityNodeInfo n){
  return label(n,"Comments","댓글","コメント","评论","Add a comment...","댓글 추가...","댓글 추가…","コメントを追加…","添加评论…")||
    desc(n).matches("^(comments|댓글|コメント|评论)\\s*[0-9][0-9,.km만천 ]*$");
 }
 private static AccessibilityNodeInfo commentControl(List<AccessibilityNodeInfo> all){
  AccessibilityNodeInfo found=null;
  for(AccessibilityNodeInfo label:all){
   if(!commentEntry(label))continue;
   AccessibilityNodeInfo candidate=label;
   for(int depth=0;candidate!=null&&depth<=2;depth++,candidate=candidate.getParent()){
    if(!YOUTUBE.contentEquals(Objects.toString(candidate.getPackageName(),""))||!candidate.isVisibleToUser())break;
    if(candidate.isClickable()&&candidate.isEnabled()){
     if(found!=null&&!found.equals(candidate))return null;
     found=candidate;break;
    }
   }
  }
  return found;
 }
 private static boolean editor(AccessibilityNodeInfo n){
  return n.isEnabled()&&n.isEditable()&&"android.widget.EditText".contentEquals(Objects.toString(n.getClassName(),""));
 }
 private void step(AccessibilityNodeInfo root,Request r){
  List<AccessibilityNodeInfo> all=nodes(root);
  if(signIn(all)){finish(R.string.auto_action_signin,true);return;}
  if(r.stage==VERIFY){
   r.reason=R.string.auto_diag_target;
   if(!identity(all,r))return;
   r.window=root.getWindowId();
   r.reason=R.string.auto_diag_control;
   if(r.draft==null){
    if(unique(all,OfficialActionService::liked)!=null){finish(R.string.auto_action_already,true);return;}
    AccessibilityNodeInfo n=unique(all,OfficialActionService::unliked);
    if(n!=null){r.stage=CHECK_LIKE;r.reason=R.string.auto_diag_result;if(!click(n))finish(R.string.auto_action_unconfirmed,true);}
   }else{
    AccessibilityNodeInfo n=commentControl(all);
    if(n!=null){r.stage=OPEN_COMMENTS;r.reason=R.string.auto_diag_editor;if(!click(n))finish(R.string.auto_action_unconfirmed,true);}
   }
   return;
  }
  if(root.getWindowId()!=r.window)return;
  if(r.stage==CHECK_LIKE){
   if(identity(all,r)&&unique(all,OfficialActionService::liked)!=null)finish(R.string.auto_action_liked,true);
   return;
  }
  // Preserve the confirmed watch context. Stop instead of posting into an
  // unknown screen or a pre-existing user draft.
  if(!identity(all,r))return;
  if(r.stage==OPEN_COMMENTS){
   AccessibilityNodeInfo n=unique(all,OfficialActionService::editor);
   if(n!=null){
    if(!txt(n).isEmpty()&&!label(n,"Add a comment...","댓글 추가...","댓글 추가…","コメントを追加…","添加评论…")){
     finish(R.string.auto_action_unconfirmed,true);return;
    }
    Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,r.draft);
    r.stage=EDIT;r.reason=R.string.auto_diag_submit;
    if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))finish(R.string.auto_action_unconfirmed,true);
   }else{
    AccessibilityNodeInfo field=unique(all,n1->n1.isClickable()&&label(n1,"Add a comment...","Add a comment…","댓글 추가...","댓글 추가…","コメントを追加…","添加评论…"));
    if(field!=null){r.stage=SEND;if(!click(field))finish(R.string.auto_action_unconfirmed,true);}
   }
   return;
  }
  if(r.stage==SEND){
   AccessibilityNodeInfo n=unique(all,OfficialActionService::editor);
   if(n==null)return;
   if(!txt(n).isEmpty()&&!label(n,"Add a comment...","댓글 추가...","댓글 추가…","コメントを追加…","添加评论…")){finish(R.string.auto_action_unconfirmed,true);return;}
   Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,r.draft);
   r.stage=EDIT;r.reason=R.string.auto_diag_submit;
   if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))finish(R.string.auto_action_unconfirmed,true);
   return;
  }
  if(r.stage==EDIT){
   AccessibilityNodeInfo field=unique(all,OfficialActionService::editor);
   if(field==null||!r.draft.contentEquals(Objects.toString(field.getText(),"")))return;
   // Only an unambiguous comment-specific submit action, never generic Send.
   AccessibilityNodeInfo send=unique(all,n->n.isClickable()&&n.isEnabled()&&label(n,"Post comment","Submit comment","댓글 게시","댓글 등록","コメントを投稿","发布评论"));
   if(send==null)return;
   r.stage=CHECK_COMMENT;r.reason=R.string.auto_diag_result;if(!click(send))finish(R.string.auto_action_unconfirmed,true);
   return;
  }
  if(r.stage==CHECK_COMMENT){
   AccessibilityNodeInfo visible=unique(all,n->!n.isEditable()&&r.draft.contentEquals(Objects.toString(n.getText(),"")));
   if(visible!=null&&unique(all,OfficialActionService::editor)==null)finish(R.string.auto_action_comment_visible,true);
  }
 }
 private void finish(int message,boolean returnToApp){
  lastResult=message;
  android.util.Log.i("TubeOfficialAction","finished status="+getResources().getResourceEntryName(message));
  clear();
  Toast.makeText(this,UiText.t(message),Toast.LENGTH_LONG).show();
  if(returnToApp){
   if(youtubeRoot()!=null){
    try{startActivity(new Intent(this,MainActivity.class).setAction("com.tubeaio.personal.RETURN_FROM_ACTION")
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));}
    catch(RuntimeException ignored){}
   }
  }
 }
}
