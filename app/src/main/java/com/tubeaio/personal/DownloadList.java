package com.tubeaio.personal;

import android.app.DownloadManager;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.util.*;

/** Unified snapshot of active mux jobs, Android DownloadManager and saved MP4 files. */
@androidx.media3.common.util.UnstableApi
final class DownloadList {
 record Item(String key,String title,String detail,boolean done,boolean busy,long bytes,long total,
             long downloadId,Uri uri,String mime,String jobId){}
 private DownloadList(){}
 static List<Item> read(Context c){
  LinkedHashMap<String,Item> rows=new LinkedHashMap<>();
  for(DownloadJobs.Job job:DownloadJobs.list(c)){
   boolean busy=!DownloadJobs.FAILED.equals(job.phase());
   String key="file:"+job.filename();
   rows.put(key,new Item(key,job.title(),DownloadService.phaseText(job.phase()),false,busy,job.bytes(),job.total(),-1,null,null,job.id()));
  }
  if(Build.VERSION.SDK_INT>=29){
   Uri table=MediaStore.Downloads.EXTERNAL_CONTENT_URI;
   String id=MediaStore.Downloads._ID,name=MediaStore.Downloads.DISPLAY_NAME;
   try(Cursor q=c.getContentResolver().query(table,new String[]{id,name},
       MediaStore.Downloads.RELATIVE_PATH+"=? AND "+name+" LIKE ? AND "+MediaStore.Downloads.IS_PENDING+"=0 AND "+MediaStore.Downloads.OWNER_PACKAGE_NAME+"=?",
       new String[]{Environment.DIRECTORY_DOWNLOADS+"/TubeAIO/","%-with-audio.mp4",c.getPackageName()},id+" DESC")){
    if(q!=null)while(q.moveToNext()){
     String filename=q.getString(1),key="file:"+filename;
     Uri uri=ContentUris.withAppendedId(table,q.getLong(0));
     rows.put(key,new Item(key,filename,UiText.t(R.string.ui_download_complete_video_audio),true,false,0,-1,-1,uri,"video/mp4",null));
    }
   }catch(RuntimeException ignored){}
  }
  DownloadManager dm=c.getSystemService(DownloadManager.class);
  try(Cursor q=dm.query(new DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_PENDING|DownloadManager.STATUS_RUNNING|DownloadManager.STATUS_PAUSED|DownloadManager.STATUS_SUCCESSFUL|DownloadManager.STATUS_FAILED))){
   if(q!=null)while(q.moveToNext()){
    long id=q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
    int state=q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
    boolean done=state==DownloadManager.STATUS_SUCCESSFUL;
    boolean busy=!done&&state!=DownloadManager.STATUS_FAILED;
    String detail=UiText.t(done?R.string.ui_download_complete:state==DownloadManager.STATUS_FAILED?R.string.ui_download_failed:
       state==DownloadManager.STATUS_PENDING?R.string.dl_waiting:state==DownloadManager.STATUS_PAUSED?R.string.dl_paused:R.string.ui_downloading);
    String title=q.getString(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
    long bytes=q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
    long total=q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
    String key="dm:"+id;
    rows.put(key,new Item(key,title,detail,done,busy,bytes,total,id,null,null,null));
   }
  }catch(RuntimeException ignored){}
  ArrayList<Item> list=new ArrayList<>(rows.values());
  // In-flight jobs stay above completed files; stable order within a group.
  list.sort(Comparator.comparing(Item::busy).reversed());
  return list;
 }
}
