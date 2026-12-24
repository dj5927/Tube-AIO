package com.tubeaio.personal;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Bounded cache of public thumbnail bytes, independent of stream addresses. */
final class ThumbnailDisk {
 private static final int ENTRY_LIMIT=2_000_000;
 private static final long LIMIT=32L*1024*1024;
 private static int writes;
 private static File path(Context c,String url)throws Exception{
  byte[] hash=MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
  StringBuilder name=new StringBuilder(64);
  for(byte b:hash)name.append(Character.forDigit((b&255)>>>4,16)).append(Character.forDigit(b&15,16));
  return new File(new File(c.getCacheDir(),"feed_thumbnails_v1"),name+".img");
 }
 static synchronized byte[] read(Context c,String url){
  try{
   File file=path(c,url);if(!file.isFile()||file.length()<=0||file.length()>ENTRY_LIMIT)return null;
   byte[] bytes=new byte[(int)file.length()];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(bytes);}
   file.setLastModified(System.currentTimeMillis());return bytes;
  }catch(Exception ignored){return null;}
 }
 static synchronized void put(Context c,String url,byte[] bytes){
  if(bytes==null||bytes.length==0||bytes.length>ENTRY_LIMIT)return;
  try{
   File file=path(c,url);File dir=file.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())return;
   if(file.exists())return;
   File temp=new File(dir,file.getName()+".tmp");
   try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);}
   if(!temp.renameTo(file))temp.delete();
   if(++writes%8==0||writes==1)trim(dir);
  }catch(Exception ignored){}
 }
 private static void trim(File dir){
  File[] files=dir.listFiles((d,n)->n.endsWith(".img"));if(files==null)return;
  Arrays.sort(files,Comparator.comparingLong(File::lastModified));
  long total=0;for(File f:files)total+=f.length();
  for(File f:files){if(total<=LIMIT)break;long length=f.length();if(f.delete())total-=length;}
 }
}
