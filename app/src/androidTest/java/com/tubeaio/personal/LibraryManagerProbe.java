package com.tubeaio.personal;

import android.app.*;
import android.content.*;
import android.graphics.Rect;
import android.os.*;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

/** Isolated synthetic-library regression, driven via actual management controls. */
final class LibraryManagerProbe {
 private final Instrumentation test;
 private final Context context;
 private MainActivity activity;
 private LibraryManagerProbe(Instrumentation test){this.test=test;context=test.getTargetContext();}
 static void run(Instrumentation test,Bundle result)throws Exception{new LibraryManagerProbe(test).verify(result);}
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 @FunctionalInterface private interface Checked{void run()throws Exception;}
 private void main(Checked task){
  Throwable[] problem={null};test.runOnMainSync(()->{try{task.run();}catch(Throwable t){problem[0]=t;}});
  if(problem[0]!=null)throw new AssertionError(problem[0]);
 }
 private static void invoke(Object o,String name,Class<?>[] types,Object...args)throws Exception{
  var m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(o,args);
 }
 private String string(int res,Object...args){return context.getString(res,args);}
 private AccessibilityNodeInfo node(java.util.function.Predicate<AccessibilityNodeInfo> criteria){
  long end=SystemClock.elapsedRealtime()+6000;
  do{
   AccessibilityNodeInfo root=test.getUiAutomation().getRootInActiveWindow();
   AccessibilityNodeInfo found=walk(root,criteria);if(found!=null)return found;
   SystemClock.sleep(100);
  }while(SystemClock.elapsedRealtime()<end);
  StringBuilder tree=new StringBuilder(); dump(test.getUiAutomation().getRootInActiveWindow(),tree);throw new AssertionError("UI item not found: "+tree);
 }
 private static void dump(AccessibilityNodeInfo n,StringBuilder s){if(n==null||s.length()>3000)return;s.append(n.getClassName()).append(":").append(n.getText()).append("/").append(n.getContentDescription()).append(";");for(int i=0;i<n.getChildCount();i++)dump(n.getChild(i),s);}
 private static AccessibilityNodeInfo walk(AccessibilityNodeInfo root,java.util.function.Predicate<AccessibilityNodeInfo> criteria){
  if(root==null)return null;if(criteria.test(root))return root;
  for(int i=0;i<root.getChildCount();i++){var found=walk(root.getChild(i),criteria);if(found!=null)return found;}
  return null;
 }
 private AccessibilityNodeInfo exact(String value){return node(n->value.equals(Objects.toString(n.getText(),""))||Objects.toString(n.getContentDescription(),"").startsWith(value+", "));}
 private Rect bounds(AccessibilityNodeInfo n){Rect r=new Rect();n.getBoundsInScreen(r);return r;}
 private void tap(String value){
  tapNode(exact(value),value);
 }
 private void tapButton(String value){
  var button=node(n->value.equals(Objects.toString(n.getText(),""))&&n.isClickable());
  check(button.performAction(AccessibilityNodeInfo.ACTION_CLICK),"button click "+value);
  test.waitForIdleSync();SystemClock.sleep(120);
 }
 private AccessibilityNodeInfo managerList(){
  return node(n->"android.widget.ListView".contentEquals(n.getClassName()));
 }
 private void showManager(int title){
  tapButton(string(title));
  check(managerList()!=null,"management dialog opened");
  exact(string(R.string.manage_delete_count,0));
 }
 private void selectRow(String name,int expected){
  managerList();tapNode(node(n->Objects.toString(n.getContentDescription(),"").startsWith(name+", ")&&n.isClickable()),name);
  exact(string(R.string.manage_delete_count,expected));
 }
 private void tapNode(AccessibilityNodeInfo target,String value){
  Rect r=bounds(target);check(!r.isEmpty(),"empty bounds "+value);
  long now=SystemClock.uptimeMillis();
  test.sendPointerSync(MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,r.centerX(),r.centerY(),0));
  test.sendPointerSync(MotionEvent.obtain(now,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,r.centerX(),r.centerY(),0));
  test.waitForIdleSync();SystemClock.sleep(80);
 }
 private void search(String query){
  managerList();
  var field=node(n->"android.widget.EditText".contentEquals(n.getClassName()));
  Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query);
  check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"search text input");
  test.waitForIdleSync();SystemClock.sleep(100);
 }
 private void drag(String from,String to){
  Rect list=bounds(managerList());
  Rect a=bounds(exact(from)),b=bounds(exact(to));
  int x=list.right-Math.round(24*context.getResources().getDisplayMetrics().density);
  int start=a.centerY(),end=b.centerY();check(list.contains(x,start)&&list.contains(x,end),"drag handles visible");
  long down=SystemClock.uptimeMillis();test.sendPointerSync(MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,x,start,0));
  for(int i=1;i<=10;i++){SystemClock.sleep(35);test.sendPointerSync(MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_MOVE,x,start+(end-start)*i/10,0));}
  test.sendPointerSync(MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,end,0));
  test.waitForIdleSync();SystemClock.sleep(180);
 }
 private void close(){
  String value=string(R.string.ui_close);
  var button=node(n->value.equals(Objects.toString(n.getContentDescription(),""))&&n.isClickable());
  check(button.performAction(AccessibilityNodeInfo.ACTION_CLICK),"close manager");
  test.waitForIdleSync();SystemClock.sleep(150);
 }
 private void hold(String title,int expected,int total){
  Rect r=bounds(exact(title));long now=SystemClock.uptimeMillis();
  test.sendPointerSync(MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,r.centerX(),r.centerY(),0));
  SystemClock.sleep(650);test.sendPointerSync(MotionEvent.obtain(now,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,r.centerX(),r.centerY(),0));
  test.waitForIdleSync();SystemClock.sleep(300);exact(string(R.string.manage_selected_count,expected,total));
 }
 private void dragInline(String from,String to){
  Rect a=bounds(exact(from)),b=bounds(exact(to));
  var grip=node(n->string(R.string.manage_drag_hint).equals(Objects.toString(n.getContentDescription(),""))&&Math.abs(bounds(n).centerY()-a.centerY())<80);
  Rect g=bounds(grip);int x=g.centerX(),start=g.centerY(),end=b.centerY()+Integer.signum(b.centerY()-a.centerY())*24;
  long down=SystemClock.uptimeMillis();test.sendPointerSync(MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,x,start,0));
  android.util.Log.i("TubeInlineQA","drag "+from+" "+a+" grip="+g+" target="+b+" state="+editState());
  for(int i=1;i<=15;i++){SystemClock.sleep(25);test.sendPointerSync(MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_MOVE,x,start+(end-start)*i/15,0));}
  android.util.Log.i("TubeInlineQA","before release "+editState());
  test.sendPointerSync(MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,end,0));test.waitForIdleSync();SystemClock.sleep(350);
  android.util.Log.i("TubeInlineQA","after release "+editState()+" albums="+MusicAlbums.all(context));
 }
 private String editState(){try{var f=MainActivity.class.getDeclaredField("inlineLibrary");f.setAccessible(true);Object edit=f.get(activity);StringBuilder b=new StringBuilder();for(String key:List.of("dragging","from","target","settling")){var row=edit.getClass().getDeclaredField(key);row.setAccessible(true);b.append(key).append("=").append(row.get(edit)).append(" ");}return b.toString();}catch(Exception e){return e.toString();}}
 private static String channel(int n){return String.format(Locale.ROOT,"UC%022d",n);}
 private void verify(Bundle result)throws Exception{
  SharedPreferences follows=context.getSharedPreferences("local_follows",0),albums=context.getSharedPreferences(MusicAlbums.PREF,0);
  String prevFollows=follows.getString("channels",null),prevAlbums=albums.getString(MusicAlbums.KEY,null);
  Set<String> prevAlerts=follows.contains("alert_channels")?new HashSet<>(follows.getStringSet("alert_channels",Set.of())):null;
  boolean prevLegacy=follows.getBoolean("alerts",false),hadLegacy=follows.contains("alerts");
  SharedPreferences mainPrefs=context.getSharedPreferences("MainActivity",0);
  boolean hadConsent=mainPrefs.contains(InterestProfile.CONSENT),oldConsent=mainPrefs.getBoolean(InterestProfile.CONSENT,false);
  try{
   mainPrefs.edit().putBoolean(InterestProfile.CONSENT,false).commit();
   org.json.JSONArray rows=new org.json.JSONArray();
   for(int i=0;i<5000;i++)rows.put(new org.json.JSONObject().put("id",channel(i)).put("name",String.format(Locale.ROOT,"QA Channel %04d",i)).put("avatar","").put("added",7).put("seen",8));
   follows.edit().putString("channels",rows.toString()).putStringSet("alert_channels",Set.of(channel(0),channel(4998),channel(4999))).remove("alerts").commit();
   var a=new MusicAlbums.Album("qa-manager-a","QA Album A",List.of(
    new MusicAlbums.Track("qaManager01","QA Track One","", "",10),
    new MusicAlbums.Track("qaManager02","QA Track Two","", "",20),
    new MusicAlbums.Track("qaManager03","QA Track Three","", "",30)));
   var b=new MusicAlbums.Album("qa-manager-b","QA Album B",List.of());
   var c=new MusicAlbums.Album("qa-manager-c","QA Album C",List.of());
   albums.edit().putString(MusicAlbums.KEY,MusicAlbums.encode(List.of(a,b,c))).commit();
   Intent launch=new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   activity=(MainActivity)test.startActivitySync(launch);
   main(()->invoke(activity,"openFollows",new Class<?>[]{boolean.class},false));
   showManager(R.string.manage_subscriptions);
   // Selection retained across filters. The confirmation applies stable IDs only.
   search("QA Channel 4999");selectRow("QA Channel 4999",1);
   search("QA Channel 4998");selectRow("QA Channel 4998",2);
   tapButton(string(R.string.manage_delete_count,2));tapButton(string(R.string.ui_delete));
   check(FollowStore.all(context).size()==4998,"selected subscription count");
   check(!FollowStore.has(context,channel(4998))&&!FollowStore.has(context,channel(4999))&&FollowStore.has(context,channel(0)),"only selected subscriptions deleted");
   check(FollowStore.selectedIds(context).equals(Set.of(channel(0))),"alert selection removed atomically");
   check(FollowStore.all(context).get(0).seen==8,"unselected metadata preserved");
   close();main(()->{invoke(activity,"selectTab",new Class<?>[]{int.class},2);invoke(activity,"showAlbums",new Class<?>[]{String.class},(String)null);});
   dragInline("QA Album A","QA Album C");
   check(MusicAlbums.all(context).stream().map(MusicAlbums.Album::id).collect(java.util.stream.Collectors.toList()).equals(List.of(b.id(),c.id(),a.id())),"album drag order persisted");
   dragInline("QA Album A","QA Album B");
   check(MusicAlbums.all(context).equals(List.of(a,b,c)),"upward album drag persisted");
   dragInline("QA Album A","QA Album C");
   hold("QA Album C",1,3);tapButton(string(R.string.ui_delete));tapButton(string(R.string.ui_delete));
   check(MusicAlbums.all(context).equals(List.of(b,a)),"selected album deleted without changing tracks");
   main(()->invoke(activity,"showAlbums",new Class<?>[]{String.class},a.id()));
   dragInline("QA Track One","QA Track Three");
   check(MusicAlbums.find(context,a.id()).tracks().stream().map(MusicAlbums.Track::id).collect(java.util.stream.Collectors.toList()).equals(List.of("qaManager02","qaManager03","qaManager01")),"track drag persisted");
   dragInline("QA Track One","QA Track Two");
   check(MusicAlbums.find(context,a.id()).tracks().equals(a.tracks()),"upward track drag persisted");
   dragInline("QA Track One","QA Track Three");
   hold("QA Track Two",1,3);tap("QA Track Three");exact(string(R.string.manage_selected_count,2,3));
   tapButton(string(R.string.manage_move));tapButton("QA Album B");
   check(MusicAlbums.find(context,b.id()).tracks().equals(List.of(a.tracks().get(1),a.tracks().get(2))),"selected track move retains ordering");
   check(MusicAlbums.find(context,a.id()).tracks().equals(List.of(a.tracks().get(0))),"bulk track deletion local to album");
   hold("QA Track One",1,1);tapButton(string(R.string.ui_delete));tapButton(string(R.string.ui_delete));
   check(MusicAlbums.find(context,a.id()).tracks().isEmpty(),"inline track delete");
   MusicAlbums.add(context,a.id(),a.tracks().get(1));
   check(MusicAlbums.moveTracks(context,a.id(),b.id(),Set.of(a.tracks().get(1).id())),"move existing destination track");
   check(MusicAlbums.find(context,a.id()).tracks().isEmpty()&&MusicAlbums.find(context,b.id()).tracks().size()==2,"duplicate destination preserved once");
   check(!MusicAlbums.moveTracks(context,b.id(),"missing",Set.of(a.tracks().get(1).id()))&&MusicAlbums.find(context,b.id()).tracks().size()==2,"invalid move leaves data intact");
   result.putString("stream","PASS: subscription manager, inline album/track drag, long-press selection, inline move and delete");
  }finally{
   if(activity!=null)test.runOnMainSync(activity::finish);
   var editor=follows.edit();
   if(prevFollows==null)editor.remove("channels");else editor.putString("channels",prevFollows);
   if(prevAlerts==null)editor.remove("alert_channels");else editor.putStringSet("alert_channels",prevAlerts);
   if(hadLegacy)editor.putBoolean("alerts",prevLegacy);else editor.remove("alerts");editor.commit();
   var albumEditor=albums.edit();if(prevAlbums==null)albumEditor.remove(MusicAlbums.KEY);else albumEditor.putString(MusicAlbums.KEY,prevAlbums);albumEditor.commit();
   var consent=mainPrefs.edit();if(hadConsent)consent.putBoolean(InterestProfile.CONSENT,oldConsent);else consent.remove(InterestProfile.CONSENT);consent.commit();
  }
 }
}
