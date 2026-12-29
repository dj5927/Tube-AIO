package com.tubeaio.personal;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Editing stays inside the original album browser; no dialog or duplicate list. */
final class InlineLibraryEdit {
 private final Activity a;
 private final ScrollView scroll;
 private final LinearLayout list,footer,bar,extra;
 private final ArrayList<Row> rows=new ArrayList<>();
 private final LinkedHashSet<String> selected=new LinkedHashSet<>();
 private final Consumer<Set<String>> delete;
 private final Consumer<List<String>> reorder;
 private final String albumId;
 private final Runnable changed;
 private final TextView count;
 private final Button all,remove,move,rename;
 private Row dragging;
 private int from,target;
 private float grab,rawY;
 private boolean settling,closed;
 private final int ink=0xfff8f8f8,muted=0xffbdbdbd,accent=0xffec6686;
 private int dp(float n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
 private record Row(String id,LinearLayout view,ImageButton grip,CheckBox check){}
 InlineLibraryEdit(Activity a,ScrollView scroll,LinearLayout list,LinearLayout feed,String albumId,
                   Consumer<Set<String>> delete,Consumer<List<String>> reorder,Runnable changed){
  this.a=a;this.scroll=scroll;this.list=list;this.albumId=albumId;this.delete=delete;this.reorder=reorder;this.changed=changed;
  footer=new LinearLayout(a);footer.setOrientation(LinearLayout.VERTICAL);footer.setPadding(dp(12),dp(8),dp(12),dp(8));
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xff252329);bg.setCornerRadii(new float[]{dp(18),dp(18),dp(18),dp(18),0,0,0,0});footer.setBackground(bg);footer.setElevation(dp(8));
  footer.setVisibility(View.GONE);feed.addView(footer,new LinearLayout.LayoutParams(-1,-2));
  extra=new LinearLayout(a);extra.setOrientation(LinearLayout.VERTICAL);extra.setVisibility(View.GONE);footer.addView(extra);
  LinearLayout header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);footer.addView(header);
  count=new TextView(a);count.setTextColor(ink);count.setTextSize(14);count.setTypeface(null,Typeface.BOLD);header.addView(count,new LinearLayout.LayoutParams(0,-2,1));
  all=chip(R.string.manage_select_all);header.addView(all);all.setOnClickListener(v->{if(selected.size()==rows.size())selected.clear();else for(Row r:rows)selected.add(r.id());refresh();});
  ImageButton cancel=new ImageButton(a);cancel.setImageDrawable(new NavIcon(NavIcon.CLOSE,ink));cancel.setScaleType(ImageView.ScaleType.CENTER_INSIDE);cancel.setBackgroundColor(Color.TRANSPARENT);cancel.setContentDescription(a.getString(R.string.ui_cancel));header.addView(cancel,new LinearLayout.LayoutParams(dp(44),dp(44)));cancel.setOnClickListener(v->clear());
  bar=new LinearLayout(a);footer.addView(bar);
  remove=chip(R.string.ui_delete);remove.setTextColor(accent);bar.addView(remove,new LinearLayout.LayoutParams(0,dp(46),1));remove.setOnClickListener(v->confirmDelete());
  move=chip(R.string.manage_move);bar.addView(move,new LinearLayout.LayoutParams(0,dp(46),1));move.setOnClickListener(v->chooseDestination());
  rename=chip(R.string.album_rename);bar.addView(rename,new LinearLayout.LayoutParams(0,dp(46),1));rename.setOnClickListener(v->rename());
 }
 private Button chip(int label){Button b=PanelUi.chip(a);b.setText(label);b.setTextSize(13);b.setTextColor(ink);b.setMinWidth(0);b.setMinimumWidth(0);return b;}
 void add(String id,LinearLayout line,Runnable open){
  FrameLayout action=new FrameLayout(a);line.addView(action,new LinearLayout.LayoutParams(dp(48),dp(48)));
  ImageButton grip=new ImageButton(a);grip.setImageDrawable(new NavIcon(NavIcon.GRIP,muted));grip.setScaleType(ImageView.ScaleType.CENTER_INSIDE);grip.setPadding(dp(12),dp(12),dp(12),dp(12));grip.setBackgroundColor(Color.TRANSPARENT);grip.setContentDescription(a.getString(R.string.manage_drag_hint));action.addView(grip,new FrameLayout.LayoutParams(-1,-1));
  CheckBox check=new CheckBox(a);check.setButtonTintList(ColorStateList.valueOf(accent));check.setGravity(Gravity.CENTER);check.setVisibility(View.GONE);action.addView(check,new FrameLayout.LayoutParams(-1,-1));
  Row r=new Row(id,line,grip,check);rows.add(r);
  line.setOnClickListener(v->{if(!selected.isEmpty())toggle(r);else if(!settling&&dragging==null)open.run();});
  line.setOnLongClickListener(v->{if(dragging!=null||settling)return false;toggle(r);return true;});
  check.setOnClickListener(v->toggle(r));
  grip.setOnTouchListener((v,e)->drag(r,e));
  grip.setOnClickListener(v->toggle(r));
 }
 private void toggle(Row r){if(!selected.add(r.id()))selected.remove(r.id());hideExtra();refresh();}
 boolean active(){return !selected.isEmpty()||dragging!=null||settling;}
 boolean back(){if(dragging!=null){finishDrag(false);return true;}if(!selected.isEmpty()){if(extra.getVisibility()==View.VISIBLE)hideExtra();else clear();return true;}return false;}
 private void clear(){selected.clear();hideExtra();refresh();}
 private void refresh(){
  boolean active=!selected.isEmpty();
  for(Row r:rows){r.check().setVisibility(active?View.VISIBLE:View.GONE);r.grip().setVisibility(active?View.GONE:View.VISIBLE);r.check().setChecked(selected.contains(r.id()));r.view().setSelected(selected.contains(r.id()));r.view().setAlpha(active&&!selected.contains(r.id())?.76f:1f);}
  count.setText(a.getString(R.string.manage_selected_count,selected.size(),rows.size()));
  all.setText(selected.size()==rows.size()?R.string.manage_unselect_all:R.string.manage_select_all);
  move.setVisibility(albumId==null?View.GONE:View.VISIBLE);move.setEnabled(MusicAlbums.all(a).stream().anyMatch(x->!x.id().equals(albumId)));
  rename.setVisibility(albumId==null&&selected.size()==1?View.VISIBLE:View.GONE);
  if(active&&footer.getVisibility()!=View.VISIBLE){footer.animate().cancel();footer.setVisibility(View.VISIBLE);footer.post(()->{if(!closed&&!selected.isEmpty()){footer.setTranslationY(footer.getHeight());footer.animate().translationY(0).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();}});}
  else if(!active&&footer.getVisibility()==View.VISIBLE){footer.animate().cancel();footer.animate().translationY(footer.getHeight()).setDuration(170).withEndAction(()->{if(selected.isEmpty()){footer.setVisibility(View.GONE);footer.setTranslationY(0);}}).start();}
 }
 private void hideExtra(){extra.removeAllViews();extra.setVisibility(View.GONE);bar.setVisibility(View.VISIBLE);}
 private void showExtra(String title){
  extra.removeAllViews();extra.setVisibility(View.VISIBLE);bar.setVisibility(View.GONE);
  TextView text=new TextView(a);text.setText(title);text.setTextColor(ink);text.setTextSize(15);text.setPadding(dp(5),dp(8),dp(5),dp(8));extra.addView(text);
  extra.setAlpha(0);extra.animate().alpha(1).setDuration(180).start();
 }
 private void confirmDelete(){
  showExtra(a.getString(R.string.manage_delete_confirm,selected.size()));Button b=chip(R.string.ui_delete);b.setTextColor(accent);extra.addView(b);b.setOnClickListener(v->{delete.accept(Set.copyOf(selected));changed.run();});
 }
 private void chooseDestination(){
  showExtra(a.getString(R.string.manage_choose_destination));
  ScrollView choices=new ScrollView(a);LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);choices.addView(body);
  ArrayList<MusicAlbums.Album> dest=new ArrayList<>();for(var x:MusicAlbums.all(a))if(!x.id().equals(albumId))dest.add(x);
  extra.addView(choices,new LinearLayout.LayoutParams(-1,dp(Math.min(184,Math.max(48,dest.size()*48)))));
  for(var x:dest){Button b=chip(R.string.manage_move);b.setText(x.name());b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);body.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));
   b.setOnClickListener(v->{if(MusicAlbums.moveTracks(a,albumId,x.id(),Set.copyOf(selected))){Toast.makeText(a,R.string.manage_moved,Toast.LENGTH_SHORT).show();changed.run();}else hideExtra();});
  }
 }
 private void rename(){
  if(selected.size()!=1)return;String id=selected.iterator().next();var album=MusicAlbums.find(a,id);if(album==null)return;
  showExtra(a.getString(R.string.album_rename));EditText name=new EditText(a);name.setSingleLine();name.setText(album.name());name.setSelectAllOnFocus(true);extra.addView(name);
  Button b=chip(R.string.album_rename);extra.addView(b);b.setOnClickListener(v->{if(MusicAlbums.rename(a,id,name.getText().toString()))changed.run();else name.setError(a.getString(R.string.album_bad_name));});
 }
 private final Runnable edge=new Runnable(){public void run(){if(dragging==null||settling)return;int[] pos=new int[2];scroll.getLocationOnScreen(pos);int offset=rawY<pos[1]+dp(52)?-dp(9):rawY>pos[1]+scroll.getHeight()-dp(52)?dp(9):0;if(offset!=0){scroll.scrollBy(0,offset);position();scroll.postDelayed(this,16);}}};
 private boolean drag(Row r,MotionEvent e){
  if(closed||!selected.isEmpty()||settling)return false;
  switch(e.getActionMasked()){
   case MotionEvent.ACTION_DOWN:
    if(rows.size()<2)return false;dragging=r;from=rows.indexOf(r);target=from;rawY=e.getRawY();int[] p=new int[2];r.view().getLocationOnScreen(p);grab=rawY-p[1];r.view().animate().cancel();r.view().setTranslationZ(dp(12));r.view().setAlpha(.94f);r.view().performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);r.grip().getParent().requestDisallowInterceptTouchEvent(true);return true;
   case MotionEvent.ACTION_MOVE:
    if(dragging!=r)return false;rawY=e.getRawY();position();scroll.removeCallbacks(edge);scroll.post(edge);return true;
   case MotionEvent.ACTION_UP:
    if(dragging!=r)return false;finishDrag(true);return true;
   case MotionEvent.ACTION_CANCEL:
   case MotionEvent.ACTION_POINTER_DOWN:
    if(dragging!=r)return false;finishDrag(false);return true;
   default:return dragging==r;
  }
 }
 private int rowSpan(Row r){ViewGroup.LayoutParams p=r.view().getLayoutParams();return r.view().getHeight()+(p instanceof ViewGroup.MarginLayoutParams m?m.topMargin+m.bottomMargin:0);}
 private void position(){
  if(dragging==null)return;int[] p=new int[2];list.getLocationOnScreen(p);
  float y=rawY-grab-p[1],offset=y-dragging.view().getTop();
  float min=rows.get(0).view().getTop()-dragging.view().getTop(),max=rows.get(rows.size()-1).view().getBottom()-dragging.view().getBottom();
  dragging.view().setTranslationY(Math.max(min,Math.min(max,offset)));
  // Target follows the unbounded finger position; clamping the rendered row
  // must not prevent crossing the centre of the first or last row.
  float center=y+dragging.view().getHeight()/2f;
  int next=from;
  for(int i=from+1;i<rows.size();i++)if(center>=rows.get(i).view().getTop()+rows.get(i).view().getHeight()/2f-dp(8))next=i;
  for(int i=from-1;i>=0;i--)if(center<=rows.get(i).view().getTop()+rows.get(i).view().getHeight()/2f+dp(8))next=i;
  if(next==target)return;target=next;
  for(int i=0;i<rows.size();i++){Row r=rows.get(i);if(r==dragging)continue;float shift=from<target&&i>from&&i<=target?-rowSpan(dragging):from>target&&i<from&&i>=target?rowSpan(dragging):0;r.view().animate().translationY(shift).setDuration(160).setInterpolator(new DecelerateInterpolator()).start();}
 }
 private void finishDrag(boolean commit){
  if(dragging==null||settling)return;scroll.removeCallbacks(edge);Row r=dragging;settling=true;int dest=commit?target:from;
  r.grip().getParent().requestDisallowInterceptTouchEvent(false);
  if(dest==from)for(Row other:rows)if(other!=r)other.view().animate().translationY(0).setDuration(150).start();
  float end=dest>from?rows.get(dest).view().getBottom()-r.view().getBottom():dest<from?rows.get(dest).view().getTop()-r.view().getTop():0;
  r.view().animate().translationY(end).setDuration(160).setInterpolator(new DecelerateInterpolator()).withEndAction(()->{
   if(closed)return;
   for(Row other:rows){other.view().animate().cancel();other.view().setTranslationY(0);}
   r.view().setTranslationZ(0);r.view().setAlpha(1f);
   if(dest!=from){rows.remove(from);rows.add(dest,r);list.removeView(r.view());list.addView(r.view(),dest);
    ArrayList<String> ids=new ArrayList<>();for(int i=0;i<rows.size();i++){Row row=rows.get(i);ids.add(row.id());if(albumId!=null&&row.view().getChildAt(0) instanceof TextView n)n.setText(Integer.toString(i+1));}reorder.accept(ids);
   }
   dragging=null;settling=false;
  }).start();
 }
 void dispose(){closed=true;scroll.removeCallbacks(edge);footer.animate().cancel();for(Row r:rows){r.view().animate().cancel();r.view().setTranslationY(0);}if(footer.getParent() instanceof ViewGroup p)p.removeView(footer);}
}
