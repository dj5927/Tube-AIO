package com.tubeaio.personal;

import android.app.Activity;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Virtualized searchable channel list. No eager views or avatar requests for thousands of rows. */
final class FollowChannelPicker {
 private FollowChannelPicker(){}
 static LinearLayout build(Activity activity,List<FollowStore.Channel> channels,Set<String> selected,Consumer<FollowStore.Channel> click){
  LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);
  EditText search=new EditText(activity);search.setSingleLine();search.setHint(activity.getString(R.string.follow_channel_search));body.addView(search,new LinearLayout.LayoutParams(-1,-2));
  ListView list=new ListView(activity);body.addView(list,new LinearLayout.LayoutParams(-1,PanelUi.dp(activity,300)));
  List<FollowStore.Channel> source=List.copyOf(channels),visible=new ArrayList<>(source);
  String[] terms=source.stream().map(c->(c.name+" "+c.id).toLowerCase(Locale.ROOT)).toArray(String[]::new);
  BaseAdapter adapter=new BaseAdapter(){
   public int getCount(){return visible.size();}
   public Object getItem(int position){return visible.get(position);}
   public long getItemId(int position){return position;}
   public View getView(int position,View reusable,android.view.ViewGroup parent){
    var ch=visible.get(position);TextView view;
    if(reusable instanceof TextView text)view=text;
    else view=(TextView)activity.getLayoutInflater().inflate(selected==null?android.R.layout.simple_list_item_1:android.R.layout.simple_list_item_multiple_choice,parent,false);
    view.setText(ch.name);if(view instanceof CheckedTextView checked)checked.setChecked(selected.contains(ch.id));
    return view;
   }
  };
  list.setAdapter(adapter);
  list.setOnItemClickListener((parent,view,position,id)->{
   var ch=visible.get(position);
   if(selected==null){click.accept(ch);return;}
   if(!selected.add(ch.id))selected.remove(ch.id);adapter.notifyDataSetChanged();
  });
  search.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){
    String q=s.toString().strip().toLowerCase(Locale.ROOT);visible.clear();
    for(int i=0;i<source.size();i++)if(q.isEmpty()||terms[i].contains(q))visible.add(source.get(i));
    adapter.notifyDataSetChanged();
   }
   public void afterTextChanged(Editable e){}
  });
  return body;
 }
}
