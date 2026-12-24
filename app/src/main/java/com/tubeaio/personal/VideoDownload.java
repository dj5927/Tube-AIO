package com.tubeaio.personal;

import android.app.DownloadManager;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import org.schabi.newpipe.extractor.stream.*;

final class VideoDownload {
 private static final long MAX_BYTES=8L*1024*1024*1024;
 interface Progress {void update(String phase,long bytes,long total);}
 private VideoDownload(){}
 static VideoStream combined(StreamInfo info){
  return info.getVideoStreams().stream().filter(s->Extractor.direct(s)&&!s.isVideoOnly()&&Extractor.height(s)>0)
      .max(java.util.Comparator.comparingInt(Extractor::height).thenComparingInt(VideoStream::getFps)).orElse(null);
 }
 static VideoStream mp4Video(StreamInfo info){
  return info.getVideoOnlyStreams().stream().filter(s->Extractor.direct(s)&&s.getFormat()!=null&&"mp4".equals(s.getFormat().getSuffix())&&Extractor.height(s)>0&&(s.getCodec()==null||s.getCodec().startsWith("avc")))
      .max(java.util.Comparator.comparingInt(Extractor::height).thenComparingInt(VideoStream::getFps).thenComparingInt(VideoStream::getBitrate)).orElse(null);
 }
 static AudioStream m4a(StreamInfo info,String active){
  return info.getAudioStreams().stream()
      .filter(s->Extractor.direct(s)&&s.getFormat()!=null&&"m4a".equals(s.getFormat().getSuffix()))
      .max(java.util.Comparator.comparingInt(s->(active!=null&&active.equals(AudioTracks.key(s))?200000:s.getAudioTrackType()==AudioTrackType.ORIGINAL?100000:s.getAudioTrackType()==null?50000:0)+AudioTracks.bitrate(s))).orElse(null);
 }
 static void save(Context app,String video,String audio,String fallback,String name,Progress progress)throws Exception{
   File tmp=null;
   try{
    tmp=File.createTempFile("tube-save-",".mp4",app.getCacheDir());
    try{
     File v=File.createTempFile("tube-video-",".mp4",app.getCacheDir());
     try{
      File a=File.createTempFile("tube-audio-",".m4a",app.getCacheDir());
      try{
       fetch(video,v,DownloadJobs.VIDEO,progress);
       fetch(audio,a,DownloadJobs.AUDIO,progress);
       progress.update(DownloadJobs.MUX,0,-1);
       mux(v,a,tmp);android.util.Log.d("TubeDownload","MP4 audio and video joined");
      }
      finally{a.delete();}
     }finally{v.delete();}
    }catch(Exception e){
     if(fallback==null||Thread.currentThread().isInterrupted())throw e;
     fetch(fallback,tmp,DownloadJobs.FALLBACK,progress);validate(tmp);android.util.Log.d("TubeDownload","Saved combined source after "+e.getClass().getSimpleName());
    }
    checkInterrupted();
    publish(app,tmp,name,progress);
   }finally{if(tmp!=null)tmp.delete();}
 }
 private static void checkInterrupted()throws InterruptedIOException{
  if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
 }
 private static void fetch(String url,File target,String phase,Progress progress)throws IOException{
  checkInterrupted();
  progress.update(phase,0,-1);
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
  c.setConnectTimeout(12000);c.setReadTimeout(25000);c.setRequestProperty("User-Agent","Mozilla/5.0");
  try{
   if(c.getResponseCode()!=200||c.getContentLengthLong()>MAX_BYTES)throw new IOException("Invalid video response");
   try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(target)){
    byte[] buf=new byte[131072];int n;long bytes=0,total=c.getContentLengthLong();
    progress.update(phase,0,total);
    while(true){checkInterrupted();PlaybackPriority.beforeDownloadRead();n=in.read(buf);if(n==-1)break;bytes+=n;if(bytes>MAX_BYTES)throw new IOException("File too big");out.write(buf,0,n);progress.update(phase,bytes,total);}
    if(bytes==0||(c.getContentLengthLong()>0&&c.getContentLengthLong()!=bytes))throw new IOException("Incomplete download");
   }
  }finally{c.disconnect();}
 }
 private static int track(MediaExtractor e,String prefix)throws IOException{
  for(int i=0;i<e.getTrackCount();i++){
   String mime=e.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
   if(mime!=null&&mime.startsWith(prefix))return i;
  }
  throw new IOException("Missing track");
 }
 static void mux(File video,File audio,File dest)throws IOException{
  MediaExtractor v=new MediaExtractor(),a=new MediaExtractor();MediaMuxer mux=null;
  try{
   v.setDataSource(video.getAbsolutePath());a.setDataSource(audio.getAbsolutePath());
   int vi=track(v,"video/"),ai=track(a,"audio/");
   v.selectTrack(vi);a.selectTrack(ai);
   MediaFormat vf=v.getTrackFormat(vi),af=a.getTrackFormat(ai);
   if(!"video/avc".equals(vf.getString(MediaFormat.KEY_MIME))||!"audio/mp4a-latm".equals(af.getString(MediaFormat.KEY_MIME)))throw new IOException("Unsupported MP4 tracks");
   mux=new MediaMuxer(dest.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
   int vo=mux.addTrack(vf),ao=mux.addTrack(af);
   if(vf.containsKey(MediaFormat.KEY_ROTATION)){
    int angle=vf.getInteger(MediaFormat.KEY_ROTATION);
    if(angle==90||angle==180||angle==270)mux.setOrientationHint(angle);
   }
   mux.start();
   ByteBuffer buffer=ByteBuffer.allocateDirect(8*1024*1024);
   MediaCodec.BufferInfo part=new MediaCodec.BufferInfo();
   int nv=0,na=0;
   while(v.getSampleTrackIndex()>=0||a.getSampleTrackIndex()>=0){
    checkInterrupted();
    boolean takeVideo=a.getSampleTrackIndex()<0||(v.getSampleTrackIndex()>=0&&v.getSampleTime()<=a.getSampleTime());
    MediaExtractor e=takeVideo?v:a;
    buffer.clear();int bytes=e.readSampleData(buffer,0);
    if(bytes<0||bytes>buffer.capacity())throw new IOException("Invalid sample");
    if(bytes>0){
     part.set(0,bytes,e.getSampleTime(),(e.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0);
     mux.writeSampleData(takeVideo?vo:ao,buffer,part);
     if(takeVideo)nv++;else na++;
    }
    e.advance();
   }
   if(nv==0||na==0)throw new IOException("Empty audio or video");
   mux.stop();
  }finally{try{if(mux!=null)mux.release();}finally{v.release();a.release();}}
  validate(dest);
 }
 private static void validate(File file)throws IOException{
  MediaExtractor e=new MediaExtractor();
  try{e.setDataSource(file.getAbsolutePath());track(e,"video/");track(e,"audio/");}
  finally{e.release();}
 }
 private static void copy(File from,OutputStream os,Progress progress)throws IOException{
  try(InputStream in=new FileInputStream(from);OutputStream out=os){
   byte[] buf=new byte[131072];int n;long bytes=0,total=from.length();progress.update(DownloadJobs.SAVING,0,total);
   while((n=in.read(buf))!=-1){checkInterrupted();out.write(buf,0,n);bytes+=n;progress.update(DownloadJobs.SAVING,bytes,total);}
  }
 }
 private static void publish(Context app,File from,String name,Progress progress)throws IOException{
  if(Build.VERSION.SDK_INT>=29){
   ContentResolver resolver=app.getContentResolver();
   ContentValues values=new ContentValues();
   values.put(MediaStore.Downloads.DISPLAY_NAME,name);values.put(MediaStore.Downloads.MIME_TYPE,"video/mp4");
   values.put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/TubeAIO/");
   values.put(MediaStore.Downloads.IS_PENDING,1);
   Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
   if(uri==null)throw new IOException("Cannot create file");
   boolean saved=false;
   try{
    OutputStream out=resolver.openOutputStream(uri,"w");
    if(out==null)throw new IOException("Cannot save file");
    copy(from,out,progress);checkInterrupted();values.clear();values.put(MediaStore.Downloads.IS_PENDING,0);
    if(resolver.update(uri,values,null,null)!=1)throw new IOException("Cannot finalize file");
    saved=true;
   }finally{if(!saved)resolver.delete(uri,null,null);}
  }else{
   File dir=app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
   if(dir==null)throw new IOException("Storage unavailable");
   dir=new File(dir,"TubeAIO");
   if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create directory");
   File dest=new File(dir,name);boolean saved=false;
   try{
    copy(from,new FileOutputStream(dest),progress);checkInterrupted();
    long id=app.getSystemService(DownloadManager.class).addCompletedDownload(name,"Tube AIO",true,"video/mp4",dest.getAbsolutePath(),dest.length(),true);
    if(id<0)throw new IOException("Cannot register download");saved=true;
   }finally{if(!saved)dest.delete();}
  }
 }
}
