package com.tubeaio.personal;

import java.util.*;
import org.schabi.newpipe.extractor.stream.*;

final class AudioTracks {
 private AudioTracks(){}
 static String key(AudioStream stream){
  String id=stream.getAudioTrackId();
  if(id!=null&&!id.trim().isEmpty())return "id:"+id;
  Locale language=stream.getAudioLocale();
  String name=stream.getAudioTrackName();
  String role=stream.getAudioTrackType()==null?"":stream.getAudioTrackType().name();
  return "lang:"+(language==null?name==null?"":name.trim():language.toLanguageTag())+":"+role;
 }
 static List<AudioStream> choices(StreamInfo info){
  LinkedHashMap<String,AudioStream> best=new LinkedHashMap<>();
  for(AudioStream a:info.getAudioStreams()){
   if(!Extractor.direct(a))continue;
   AudioStream previous=best.get(key(a));
   if(previous==null||quality(a)>quality(previous))best.put(key(a),a);
  }
  List<AudioStream> choices=new ArrayList<>(best.values());
  choices.sort(Comparator.comparingInt(AudioTracks::rank).thenComparing(Comparator.comparingDouble(AudioTracks::quality).reversed()).thenComparing(AudioTracks::label));
  return choices;
 }
 static AudioStream pick(StreamInfo info,String key){
  List<AudioStream> items=choices(info);
  for(AudioStream item:items)if(key!=null&&key.equals(key(item)))return item;
  return items.isEmpty()?null:items.get(0);
 }
 private static int rank(AudioStream a){
  AudioTrackType role=a.getAudioTrackType();
  if(role==AudioTrackType.ORIGINAL)return 0;
  if(role==null)return 1;
  if(role==AudioTrackType.DUBBED)return 2;
  return 3;
 }
 static int bitrate(AudioStream a){
  if(a.getAverageBitrate()>0)return a.getAverageBitrate();
  return a.getBitrate()>0?Math.round(a.getBitrate()/1000f):0;
 }
 // Opus is more efficient than AAC at comparable nominal bitrates.
 // Preserve higher-bitrate streams when the difference is substantial.
 private static double quality(AudioStream a){
  String codec=a.getCodec();
  return bitrate(a)*(codec!=null&&codec.toLowerCase(Locale.ROOT).contains("opus")?1.15:1.0);
 }
 static String label(AudioStream a){
  String name=a.getAudioTrackName();
  Locale language=a.getAudioLocale();
  String label=language!=null&&!language.getLanguage().isEmpty()?language.getDisplayName(UiText.locale()):name==null?"":name.trim();
  AudioTrackType role=a.getAudioTrackType();
  if(label.isEmpty())label=role==AudioTrackType.ORIGINAL?UiText.t(R.string.ui_original_audio):UiText.t(R.string.ui_default_audio);
  else if(role==AudioTrackType.ORIGINAL)label+=UiText.t(R.string.ui_original);
  if(role==AudioTrackType.DUBBED)label+=UiText.t(R.string.ui_dubbed);
  else if(role==AudioTrackType.DESCRIPTIVE)label+=UiText.t(R.string.ui_audio_description);
  else if(role==AudioTrackType.SECONDARY)label+=UiText.t(R.string.ui_other_audio);
  return label;
 }
}
