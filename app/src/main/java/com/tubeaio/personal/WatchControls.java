package com.tubeaio.personal;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.Player;
import java.util.Locale;

final class WatchControls {
 private final FrameLayout layer;
 private final TextView resolution,elapsed,duration;
 private final ImageButton play,previous,next,expand,audio,speed;
 private final LinearLayout topBar,bottomBar,socialBar;
 private ImageButton likeAction,followAction,albumAction;
 private final SeekBar seek;
 private final Runnable retry;
 private Player player;
 private boolean enabled,dragging,large,wasPlaying;
 private final Runnable hide=()->{if(!dragging&&player!=null&&player.getPlayWhenReady())setVisible(false);};
 WatchControls(FrameLayout host,Runnable close,Runnable fullscreen,Runnable selectAudio,Runnable goPrevious,Runnable goNext,Runnable retry,Runnable search,Runnable captions,Runnable quality,Runnable chooseSpeed){
  this.retry=retry;
  Context c=host.getContext();layer=new FrameLayout(c);
  host.addView(layer,new FrameLayout.LayoutParams(-1,-1));
  layer.setVisibility(View.GONE);
  LinearLayout bar=row(c);topBar=bar;bar.setPadding(dp(5),0,dp(14),0);bar.setBackground(shade(true));
  ImageButton dismiss=action(c,NavIcon.CLOSE,UiText.t(R.string.ui_close_video),close);
  bar.addView(dismiss,new LinearLayout.LayoutParams(dp(48),dp(43)));
  bar.addView(new View(c),new LinearLayout.LayoutParams(0,1,1));
  bar.addView(action(c,NavIcon.SEARCH,UiText.t(R.string.ui_search),search),new LinearLayout.LayoutParams(dp(45),dp(43)));
  bar.addView(action(c,NavIcon.CAPTIONS,UiText.t(R.string.cc_title),captions),new LinearLayout.LayoutParams(dp(45),dp(43)));
  audio=action(c,NavIcon.AUDIO,UiText.t(R.string.ui_audio_tracks),selectAudio);
  audio.setVisibility(View.GONE);bar.addView(audio,new LinearLayout.LayoutParams(dp(45),dp(43)));
  speed=action(c,NavIcon.SPEED,UiText.t(R.string.playback_speed),chooseSpeed);
  bar.addView(speed,new LinearLayout.LayoutParams(dp(42),dp(43)));
  resolution=label(c,13);resolution.setGravity(Gravity.CENTER);resolution.setMinWidth(dp(48));resolution.setContentDescription(UiText.t(R.string.playback_quality));resolution.setOnClickListener(v->quality.run());bar.addView(resolution,new LinearLayout.LayoutParams(-2,dp(43)));
  layer.addView(bar,new FrameLayout.LayoutParams(-1,dp(43),Gravity.TOP));

  play=action(c,NavIcon.PLAY,UiText.t(R.string.ui_playback),this::togglePlayback);
  LinearLayout center=row(c);center.setGravity(Gravity.CENTER);
  previous=action(c,NavIcon.PREVIOUS,UiText.t(R.string.ui_previous_video),goPrevious);
  next=action(c,NavIcon.NEXT,UiText.t(R.string.ui_next_video),goNext);
  center.addView(previous,new LinearLayout.LayoutParams(dp(54),dp(54)));
  center.addView(play,new LinearLayout.LayoutParams(dp(66),dp(62)));
  center.addView(next,new LinearLayout.LayoutParams(dp(54),dp(54)));
  layer.addView(center,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
  setNavigation(false,false);

  LinearLayout bottom=row(c);bottomBar=bottom;bottom.setPadding(dp(12),0,dp(3),0);bottom.setBackground(shade(false));
  elapsed=label(c,12);duration=label(c,12);bottom.addView(elapsed);
  seek=new SeekBar(c);seek.setContentDescription(UiText.t(R.string.ui_playback_position));seek.setMax(1000);
  int red=0xffff5369;
  seek.setProgressTintList(ColorStateList.valueOf(red));seek.setThumbTintList(ColorStateList.valueOf(red));
  seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x55ffffff));
  seek.setSecondaryProgressTintList(ColorStateList.valueOf(0xa5ffffff));
  seek.setSplitTrack(false);seek.setPadding(dp(10),0,dp(10),0);
  bottom.addView(seek,new LinearLayout.LayoutParams(0,dp(46),1));bottom.addView(duration);
  expand=action(c,NavIcon.EXPAND,UiText.t(R.string.ui_fullscreen),fullscreen);
  bottom.addView(expand,new LinearLayout.LayoutParams(dp(45),dp(46)));
  layer.addView(bottom,new FrameLayout.LayoutParams(-1,dp(46),Gravity.BOTTOM));
  socialBar=row(c);socialBar.setPadding(dp(7),0,dp(3),0);
  socialBar.setBackground(PanelUi.round(c,0xa5202020,20));
  FrameLayout.LayoutParams socialPlace=new FrameLayout.LayoutParams(-2,dp(44),Gravity.BOTTOM|Gravity.LEFT);
  socialPlace.leftMargin=dp(10);socialPlace.bottomMargin=dp(47);layer.addView(socialBar,socialPlace);
  socialBar.setVisibility(View.GONE);
  seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){dragging=true;layer.removeCallbacks(hide);}
   public void onProgressChanged(SeekBar b,int progress,boolean fromUser){
    if(fromUser&&player!=null&&player.getDuration()>0&&player.isCurrentMediaItemSeekable()){
     long at=player.getDuration()*progress/1000;
     if(dragging)elapsed.setText(time(at));else player.seekTo(at);
    }
   }
   public void onStopTrackingTouch(SeekBar b){
    if(player!=null&&player.getDuration()>0&&player.isCurrentMediaItemSeekable())
     player.seekTo(player.getDuration()*seek.getProgress()/1000);
    dragging=false;show();
   }
  });
 }
 void bindSocial(Runnable like,Runnable follow,Runnable share,Runnable comments,Runnable addAlbum){
  Context c=layer.getContext();
  likeAction=action(c,NavIcon.LIKE,UiText.t(R.string.local_like),()->{show();like.run();});
  followAction=action(c,NavIcon.FOLLOW,UiText.t(R.string.full_follow),()->{show();follow.run();});
  albumAction=action(c,NavIcon.ADD_ALBUM,UiText.t(R.string.album_add),()->{show();addAlbum.run();});
  for(ImageButton b:new ImageButton[]{likeAction,followAction,action(c,NavIcon.SHARE,UiText.t(R.string.ui_share_19143),()->{show();share.run();}),
    action(c,NavIcon.COMMENTS,UiText.t(R.string.ui_view_comments),comments),albumAction}){
   b.setPadding(dp(10),dp(10),dp(10),dp(10));socialBar.addView(b,new LinearLayout.LayoutParams(dp(44),dp(44)));
  }
  albumAction.setVisibility(View.GONE);
 }
 void socialState(boolean ready,boolean liked,boolean followReady,boolean followed,boolean album){
  if(likeAction==null)return;
  int selected=0xffff5369;
  likeAction.setImageDrawable(new NavIcon(NavIcon.LIKE,liked?selected:Color.WHITE));
  likeAction.setContentDescription(UiText.t(liked?R.string.local_unlike:R.string.local_like));likeAction.setSelected(liked);
  likeAction.setEnabled(ready);likeAction.setAlpha(ready?1f:.4f);
  followAction.setImageDrawable(new NavIcon(followed?NavIcon.FOLLOWED:NavIcon.FOLLOW,followed?selected:Color.WHITE));
  followAction.setContentDescription(UiText.t(followed?R.string.full_unfollow:R.string.full_follow));
  followAction.setEnabled(followReady);followAction.setAlpha(followReady?1f:.4f);
  albumAction.setVisibility(album?View.VISIBLE:View.GONE);albumAction.setEnabled(ready);albumAction.setAlpha(ready?1f:.4f);
 }
 boolean hitsSocial(float x,float y){
  if(!visible()||socialBar.getVisibility()!=View.VISIBLE)return false;
  android.graphics.Rect r=new android.graphics.Rect();return socialBar.getGlobalVisibleRect(r)&&r.contains((int)x,(int)y);
 }
 private int dp(int x){return PanelUi.dp(layer.getContext(),x);}
 private static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private static GradientDrawable shade(boolean top){return new GradientDrawable(
      top?GradientDrawable.Orientation.TOP_BOTTOM:GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xcc000000,0x00000000});}
 private static TextView label(Context c,int size){TextView t=new TextView(c);t.setTextColor(Color.WHITE);t.setTextSize(size);
  t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setShadowLayer(2,0,1,0xff000000);return t;}
 private ImageButton action(Context c,int type,String label,Runnable click){
  ImageButton b=new ImageButton(c);b.setScaleType(ImageView.ScaleType.FIT_CENTER);
  android.util.TypedValue r=new android.util.TypedValue();c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,r,true);
  if(r.resourceId!=0)b.setBackgroundResource(r.resourceId);else b.setBackgroundColor(Color.TRANSPARENT);
  int inset=dp(type==NavIcon.PLAY?15:11);b.setPadding(inset,inset,inset,inset);icon(b,type,label);
  b.setOnClickListener(v->click.run());return b;
 }
 private void icon(ImageButton b,int type,String label){b.setImageDrawable(new NavIcon(type,Color.WHITE));b.setContentDescription(label);}
 private static String time(long ms){
  long t=Math.max(0,ms)/1000;
  return t>=3600?String.format(Locale.US,"%d:%02d:%02d",t/3600,t/60%60,t%60):
    String.format(Locale.US,"%02d:%02d",t/60,t%60);
 }
 private void setVisible(boolean yes){
  layer.removeCallbacks(hide);
  layer.setVisibility(yes&&enabled?View.VISIBLE:View.GONE);
 }
 void setNavigation(boolean canGoBack,boolean canGoNext){
  navigationButton(previous,canGoBack);navigationButton(next,canGoNext);
 }
 private void navigationButton(ImageButton b,boolean available){
  b.setEnabled(available);b.setAlpha(available?1f:.35f);
 }
 boolean hitsPlaybackButton(float x,float y){
  if(!visible())return false;
  android.graphics.Rect rect=new android.graphics.Rect();
  for(ImageButton b:new ImageButton[]{previous,play,next})
   if(b.getGlobalVisibleRect(rect)&&rect.contains((int)x,(int)y))return true;
  return false;
 }
 boolean hitsControls(float x,float y){
  if(!visible())return false;
  android.graphics.Rect r=new android.graphics.Rect();
  return hitsSocial(x,y)||hitsPlaybackButton(x,y)||(topBar.getGlobalVisibleRect(r)&&r.contains((int)x,(int)y))||(bottomBar.getGlobalVisibleRect(r)&&r.contains((int)x,(int)y));
 }
 void hideForGesture(){setVisible(false);}
 boolean visible(){return enabled&&layer.getVisibility()==View.VISIBLE;}
 void configure(boolean show,boolean fullscreen){
  boolean became=show&&!enabled;
  enabled=show;
  if(large!=fullscreen){large=fullscreen;icon(expand,large?NavIcon.SHRINK:NavIcon.EXPAND,large?UiText.t(R.string.ui_exit_fullscreen):UiText.t(R.string.ui_fullscreen));}
  socialBar.setVisibility(show&&fullscreen?View.VISIBLE:View.GONE);
  if(!show){dragging=false;wasPlaying=false;setVisible(false);}
  else if(became)show();
 }
 void setAudioOptions(boolean available,String current){
  audio.setVisibility(available?View.VISIBLE:View.GONE);
  audio.setContentDescription(current==null?UiText.t(R.string.ui_audio_tracks):UiText.t(R.string.ui_audio_track)+current);
 }
 void show(){if(enabled){setVisible(true);layer.postDelayed(hide,2600);}}
 void tap(){if(!enabled)return;if(visible())setVisible(false);else show();}
 private void togglePlayback(){
  if(player==null||player.getPlayerError()!=null){retry.run();return;}
  if(player.getPlaybackState()==Player.STATE_ENDED){player.seekTo(0);player.play();}
  else if(player.getPlayWhenReady())player.pause();else player.play();
  show();
 }
 void update(Player p,boolean live,String quality){
  player=p;
  if(!enabled)return;
  speed.setEnabled(p!=null&&!live);speed.setAlpha(p!=null&&!live?1f:.4f);
  if(!android.text.TextUtils.equals(resolution.getText(),quality))resolution.setText(quality);
  boolean playing=p!=null&&p.getPlayerError()==null&&p.getPlayWhenReady()&&p.getPlaybackState()!=Player.STATE_ENDED;
  if(playing&&!wasPlaying&&visible()){layer.removeCallbacks(hide);layer.postDelayed(hide,2600);}
  wasPlaying=playing;
  play.setImageAlpha(playing&&p.getPlaybackState()==Player.STATE_BUFFERING?0:255);
  String desc=playing?UiText.t(R.string.ui_pause):UiText.t(R.string.ui_playback);
  if(!desc.contentEquals(play.getContentDescription()))icon(play,playing?NavIcon.PAUSE:NavIcon.PLAY,desc);
  if(!playing&&p!=null&&!visible())setVisible(true);
  if(!visible())return;
  boolean seekable=p!=null&&p.getDuration()>0&&p.isCurrentMediaItemSeekable();
  seek.setEnabled(seekable);
  if(!dragging){String e=time(p==null?0:p.getCurrentPosition()),d=seekable?time(p.getDuration()):"";
   if(!android.text.TextUtils.equals(elapsed.getText(),e))elapsed.setText(e);
   if(!android.text.TextUtils.equals(duration.getText(),d))duration.setText(d);
   seek.setProgress(seekable?(int)Math.min(1000,p.getCurrentPosition()*1000/p.getDuration()):0);
   seek.setSecondaryProgress(seekable?(int)Math.min(1000,p.getBufferedPosition()*1000/p.getDuration()):0);
  }
 }
}
