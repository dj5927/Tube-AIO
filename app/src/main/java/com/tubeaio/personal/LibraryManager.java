package com.tubeaio.personal;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Recycled checkbox rows and an explicit drag handle for local-library editing. */
final class LibraryManager {
 record Entry(String id,String name,String detail){}
 private static final int INK=0xfff8f8f8, MUTED=0xffbdbdbd;
 private final Activity activity;
 private final ArrayList<Entry> items,visible=new ArrayList<>();
 private final LinkedHashSet<String> selected=new LinkedHashSet<>();
 private final Consumer<Set<String>> delete;
 private final Consumer<List<String>> order;
 private final Runnable changedCallback;
 private final boolean searchable;
 private boolean changed;
 private String filter="";
 private final Dialog dialog;
 private final DragList list;
 private final Rows adapter;
 private final TextView count,empty;
 private final Button selectAll,remove;
 private int dp(int d){return PanelUi.dp(activity,d);}
 static void show(Activity a,String title,List<Entry> entries,boolean searchable,Consumer<Set<String>> delete,
                 Consumer<List<String>> order,Runnable changedCallback){
  new LibraryManager(a,title,entries,searchable,delete,order,changedCallback);
 }
 private LibraryManager(Activity a,String title,List<Entry> entries,boolean searchable,Consumer<Set<String>> delete,
                        Consumer<List<String>> order,Runnable changedCallback){
  activity=a;items=new ArrayList<>(entries);this.searchable=searchable;this.delete=delete;
  this.order=order;this.changedCallback=changedCallback;
  dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
  body.setBackground(PanelUi.card(a));body.setPadding(dp(14),dp(6),dp(14),dp(10));body.setClipToOutline(true);
  LinearLayout top=new LinearLayout(a);top.setGravity(Gravity.CENTER_VERTICAL);body.addView(top);
  TextView heading=text(title,19,INK);heading.setTypeface(null,Typeface.BOLD);heading.setMaxLines(2);
  top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));top.addView(PanelUi.close(a,a.getString(R.string.ui_close),dialog::dismiss));
  if(searchable){
   EditText search=new EditText(a);search.setSingleLine();search.setHint(a.getString(R.string.follow_channel_search));body.addView(search);
   search.addTextChangedListener(new TextWatcher(){
    public void beforeTextChanged(CharSequence s,int start,int n,int after){}
    public void onTextChanged(CharSequence s,int start,int before,int n){filter=s.toString().strip().toLowerCase(Locale.ROOT);refresh();}
    public void afterTextChanged(Editable e){}
   });
  }
  if(order!=null){
   TextView hint=text(a.getString(R.string.manage_drag_hint),13,MUTED);hint.setPadding(dp(4),dp(4),dp(4),dp(6));body.addView(hint);
  }
  LinearLayout tools=new LinearLayout(a);tools.setGravity(Gravity.CENTER_VERTICAL);
  count=text("",13,MUTED);count.setPadding(dp(5),0,0,0);tools.addView(count,new LinearLayout.LayoutParams(0,-2,1));
  selectAll=PanelUi.chip(a);selectAll.setOnClickListener(v->{
   boolean all=allVisibleSelected();
   for(Entry e:visible)if(all)selected.remove(e.id());else selected.add(e.id());
   adapterRefresh();
  });tools.addView(selectAll);body.addView(tools);
  FrameLayout frame=new FrameLayout(a);body.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
  list=new DragList(a);list.setDivider(new ColorDrawable(0xff333333));list.setDividerHeight(dp(1));
  list.setFastScrollEnabled(searchable);list.setItemsCanFocus(false);frame.addView(list,new FrameLayout.LayoutParams(-1,-1));
  adapter=new Rows();list.setAdapter(adapter);
  empty=text(a.getString(R.string.manage_no_results),15,MUTED);empty.setGravity(Gravity.CENTER);frame.addView(empty,new FrameLayout.LayoutParams(-1,-1));
  list.setEmptyView(empty);
  remove=PanelUi.chip(a);remove.setTextColor(INK);
  remove.setOnClickListener(v->confirmDelete());
  LinearLayout.LayoutParams bottom=new LinearLayout.LayoutParams(-1,dp(48));bottom.topMargin=dp(6);body.addView(remove,bottom);
  refresh();body.setFocusableInTouchMode(true);body.requestFocus();
  dialog.setContentView(body);dialog.setOnDismissListener(d->{if(changed&&changedCallback!=null)changedCallback.run();});
  dialog.show();Window w=dialog.getWindow();
  if(w!=null){
   w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.55f);
   w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
   int width=Math.min(dp(520),dp(Math.max(200,a.getResources().getConfiguration().screenWidthDp-24)));
   int height=dp(Math.max(250,Math.round(a.getResources().getConfiguration().screenHeightDp*.84f)));
   w.setLayout(width,height);
  }
 }
 private TextView text(String value,int size,int color){TextView t=new TextView(activity);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;}
 private void toggle(String id){
  if(id==null)return;
  if(!selected.add(id))selected.remove(id);adapterRefresh();
 }
 private boolean allVisibleSelected(){return !visible.isEmpty()&&visible.stream().allMatch(e->selected.contains(e.id()));}
 private void refresh(){
  visible.clear();for(Entry e:items)if(filter.isEmpty()||(e.name()+" "+e.id()+" "+e.detail()).toLowerCase(Locale.ROOT).contains(filter))visible.add(e);
  adapterRefresh();
 }
 private void adapterRefresh(){
  adapter.notifyDataSetChanged();
  count.setText(activity.getString(R.string.manage_selected_count,selected.size(),items.size()));
  selectAll.setText(activity.getString(allVisibleSelected()?R.string.manage_unselect_all:R.string.manage_select_all));
  selectAll.setEnabled(!visible.isEmpty());
  remove.setText(activity.getString(R.string.manage_delete_count,selected.size()));remove.setEnabled(!selected.isEmpty());
  remove.setAlpha(selected.isEmpty()?.45f:1f);
 }
 private void confirmDelete(){
  if(selected.isEmpty())return;
  Set<String> choice=Set.copyOf(selected);
  PanelUi.showCompact(activity,new AlertDialog.Builder(activity).setTitle(activity.getString(R.string.ui_delete))
      .setMessage(activity.getString(R.string.manage_delete_confirm,choice.size()))
      .setNegativeButton(activity.getString(R.string.ui_cancel),null)
      .setPositiveButton(activity.getString(R.string.ui_delete),(d,w)->{
       delete.accept(choice);items.removeIf(e->choice.contains(e.id()));selected.removeAll(choice);changed=true;refresh();
      }));
 }
 private List<String> ids(){List<String> out=new ArrayList<>(items.size());for(Entry e:items)out.add(e.id());return out;}
 private final class Row extends LinearLayout {
  final CheckBox check;final TextView title,detail,grip;
  String boundId;
  Row(){
   super(activity);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(3),dp(3),dp(2),dp(3));setMinimumHeight(dp(54));
   check=new CheckBox(activity);check.setButtonTintList(ColorStateList.valueOf(INK));
   check.setFocusable(false);check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   check.setOnClickListener(v->toggle(boundId));setOnClickListener(v->toggle(boundId));
   setFocusable(false);
   addView(check,new LinearLayout.LayoutParams(dp(44),dp(48)));
   LinearLayout words=new LinearLayout(activity);words.setOrientation(LinearLayout.VERTICAL);addView(words,new LinearLayout.LayoutParams(0,-2,1));
   title=text("",15,INK);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);words.addView(title);
   detail=text("",12,MUTED);detail.setSingleLine();detail.setEllipsize(TextUtils.TruncateAt.END);words.addView(detail);
   grip=text("≡",26,MUTED);grip.setGravity(Gravity.CENTER);grip.setContentDescription(activity.getString(R.string.manage_drag_hint));
   addView(grip,new LinearLayout.LayoutParams(dp(48),dp(48)));grip.setVisibility(order==null?View.GONE:View.VISIBLE);
  }
  void bind(Entry e){
   boundId=e.id();check.setChecked(selected.contains(e.id()));title.setText(e.name());detail.setText(e.detail());detail.setVisibility(e.detail().isEmpty()?View.GONE:View.VISIBLE);
   setBackgroundColor(e.id().equals(list.dragId)?0xff39434c:Color.TRANSPARENT);
   setContentDescription(e.name()+", "+activity.getString(selected.contains(e.id())?R.string.manage_checked:R.string.manage_unchecked));
  }
 }
 private final class Rows extends BaseAdapter{
  public int getCount(){return visible.size();}
  public Object getItem(int pos){return visible.get(pos);}
  public long getItemId(int pos){return pos;}
  public View getView(int pos,View recycled,ViewGroup parent){Row row=recycled instanceof Row?(Row)recycled:new Row();row.bind(visible.get(pos));return row;}
 }
 private final class DragList extends ListView{
  String dragId;ArrayList<Entry> before;float fingerY;
  final Runnable edgeScroll=new Runnable(){public void run(){
   if(dragId==null)return;
   int speed=fingerY<dp(38)?-dp(12):fingerY>getHeight()-dp(38)?dp(12):0;
   if(speed!=0){scrollListBy(speed);moveAt();postDelayed(this,45);}
  }};
  DragList(Activity a){super(a);}
  @Override public boolean dispatchTouchEvent(MotionEvent e){
   int action=e.getActionMasked();
   if(dragId==null&&action==MotionEvent.ACTION_DOWN&&order!=null&&e.getX()>getWidth()-dp(52)){
    int pos=pointToPosition((int)e.getX(),(int)e.getY());
    if(pos!=INVALID_POSITION&&pos<visible.size()){
     dragId=visible.get(pos).id();before=new ArrayList<>(items);fingerY=e.getY();
     if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
     adapter.notifyDataSetChanged();return true;
    }
   }
   if(dragId==null)return super.dispatchTouchEvent(e);
   if(action==MotionEvent.ACTION_MOVE){
    fingerY=e.getY();moveAt();removeCallbacks(edgeScroll);
    if(fingerY<dp(38)||fingerY>getHeight()-dp(38))post(edgeScroll);return true;
   }
   if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
    if(action==MotionEvent.ACTION_UP){fingerY=e.getY();moveAt();}
    finishDrag(action==MotionEvent.ACTION_UP);return true;
   }
   if(action==MotionEvent.ACTION_POINTER_DOWN){finishDrag(false);return true;}
   return true;
  }
  private void moveAt(){
   int y=Math.max(0,Math.min(getHeight()-1,(int)fingerY));
   int target=pointToPosition(Math.max(0,getWidth()/2),y);
   int from=-1;for(int n=0;n<visible.size();n++)if(visible.get(n).id().equals(dragId)){from=n;break;}
   if(target==INVALID_POSITION||target>=visible.size()||from<0||from==target)return;
   // Drag is enabled only with the unfiltered album or tracks collection.
   int first=getFirstVisiblePosition(),top=getChildCount()==0?0:getChildAt(0).getTop();
   items.add(target,items.remove(from));visible.clear();visible.addAll(items);adapter.notifyDataSetChanged();
   setSelectionFromTop(first,top);
  }
  private void finishDrag(boolean commit){
   removeCallbacks(edgeScroll);if(dragId==null)return;
   boolean reordered=!items.equals(before);
   if(!commit){items.clear();items.addAll(before);}
   dragId=null;before=null;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
   if(commit&&reordered){order.accept(ids());changed=true;}
   refresh();
  }
  @Override protected void onDetachedFromWindow(){if(dragId!=null)finishDrag(false);removeCallbacks(edgeScroll);super.onDetachedFromWindow();}
 }
}
