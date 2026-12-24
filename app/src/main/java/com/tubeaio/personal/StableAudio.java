package com.tubeaio.personal;

import android.content.Context;
import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

@androidx.media3.common.util.UnstableApi
final class StableAudio extends BaseAudioProcessor {
 private volatile boolean enabled=true;
 private boolean previous=true;
 private SoundDynamics dynamics;
 private volatile int toneMode;
 private int lastTone=-1;
 private MusicTone tone;
 static int tone(Context c){return Math.max(0,Math.min(3,c.getSharedPreferences("sound_settings",0).getInt("music_tone",0)));}
 static void saveTone(Context c,int mode){c.getSharedPreferences("sound_settings",0).edit().putInt("music_tone",mode).apply();}
 void setTone(int mode){toneMode=mode;}
 static boolean enabled(Context c){return c.getSharedPreferences("sound_settings",0).getBoolean("stable_volume",true);}
 static void save(Context c,boolean on){c.getSharedPreferences("sound_settings",0).edit().putBoolean("stable_volume",on).apply();}
 void setEnabled(boolean on){enabled=on;}
 @Override protected AudioFormat onConfigure(AudioFormat format){
  return format.encoding==C.ENCODING_PCM_16BIT&&format.channelCount>0?format:AudioFormat.NOT_SET;
 }
 @Override protected void onFlush(){
  dynamics=new SoundDynamics(inputAudioFormat.sampleRate);
  previous=enabled;
  lastTone=-1;tone=null;
  android.util.Log.d("TubeSound","PCM processor configured "+inputAudioFormat.sampleRate+"Hz channels="+inputAudioFormat.channelCount+" enabled="+enabled);
 }
 @Override public void queueInput(ByteBuffer input){
  // The pipeline can pass EMPTY_BUFFER back to a processor during drain.
  // replaceOutputBuffer(0) may return that same instance.
  if(!input.hasRemaining())return;
  ByteBuffer out=replaceOutputBuffer(input.remaining()).order(ByteOrder.nativeOrder());
  boolean on=enabled;
  if(previous!=on){if(dynamics!=null)dynamics.reset();previous=on;}
  int channels=inputAudioFormat.channelCount,frame=channels*2;
  int mode=toneMode;
  if(mode!=lastTone){lastTone=mode;tone=mode==0||frame<=0?null:new MusicTone(inputAudioFormat.sampleRate,channels,mode);}
  if((!on&&tone==null)||dynamics==null||frame<=0){out.put(input);out.flip();return;}
  input.order(ByteOrder.nativeOrder());
  while(input.remaining()>=frame){
   int at=input.position(),peak=0;
   for(int ch=0;ch<channels;ch++)peak=Math.max(peak,Math.abs((int)input.getShort(at+ch*2)));
   double gain=on?dynamics.gainFor(peak):1;
   for(int ch=0;ch<channels;ch++){short sample=SoundDynamics.sample(input.getShort(),gain);out.putShort(tone==null?sample:tone.process(sample,ch));}
  }
  out.put(input);out.flip();
 }
 @Override protected void onReset(){dynamics=null;tone=null;lastTone=-1;}
}
