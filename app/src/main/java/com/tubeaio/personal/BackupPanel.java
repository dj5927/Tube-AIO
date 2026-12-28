package com.tubeaio.personal;

import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class BackupPanel {
 static final int EXPORT=6721,IMPORT=6722,SCAN=6723,NEWPIPE=6724;
 private final MainActivity a;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private volatile BackupLan sender;
 private volatile Socket receiver;
 private AlertDialog active,applying;
 private int generation;
 private boolean destroyed;
 BackupPanel(MainActivity a){this.a=a;}
 private String t(int id){return a.getString(id);}
 private boolean alive(int token){return !destroyed&&token==generation&&!a.isFinishing()&&!a.isDestroyed();}
 private int errorMessage(Exception e,int fallback){return "size".equals(e.getMessage())?R.string.backup_limit_error:fallback;}
 private void toast(int id){Toast.makeText(a,t(id),Toast.LENGTH_LONG).show();}
 private void finish(int token,int message){a.runOnUiThread(()->{if(alive(token)){stopLan();toast(message);}});}
 void show(){
  new AlertDialog.Builder(a).setTitle(t(R.string.backup_title)).setMessage(t(R.string.backup_scope))
   .setPositiveButton(t(R.string.backup_options),(d,w)->options()).setNegativeButton(android.R.string.cancel,null).show();
 }
 private void options(){
  new AlertDialog.Builder(a).setTitle(t(R.string.backup_title)).setItems(new String[]{t(R.string.backup_export),t(R.string.backup_import),t(R.string.backup_send),t(R.string.backup_receive),t(R.string.newpipe_import)},(d,n)->{
   if(n==0)document(true);else if(n==1)document(false);else if(n==2)send();else if(n==3)receive();else newPipeDocument();
  }).setNegativeButton(android.R.string.cancel,null).show();
 }
 private void document(boolean export){
  stopLan();
  Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);
  if(export)i.putExtra(Intent.EXTRA_TITLE,"Tube-AIO-backup-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.ROOT).format(new java.util.Date())+".json");
  else i.setType("*/*");
  try{a.startActivityForResult(i,export?EXPORT:IMPORT);}catch(Exception e){toast(R.string.backup_failed);}
 }
 private void newPipeDocument(){
  stopLan();
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
  try{a.startActivityForResult(i,NEWPIPE);}catch(Exception e){toast(R.string.newpipe_failed);}
 }
 boolean result(int request,int code,Intent data){
  if(request==SCAN){
   if(code==Activity.RESULT_OK&&data!=null){
    try{
     android.graphics.Bitmap image=(android.graphics.Bitmap)data.getParcelableExtra("data");
     if(image==null)throw new IOException("image");
     receiveCode(decodeQr(image));
    }catch(Exception e){toast(R.string.backup_scan_failed);receive();}
   }return true;
  }
  if(request!=EXPORT&&request!=IMPORT&&request!=NEWPIPE)return false;
  if(code!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
  Uri uri=data.getData();int token=++generation;
  worker.execute(()->{
   try{
    if(request==EXPORT){
     byte[] bytes=UserDataBackup.capture(a).bytes();if(bytes.length>UserDataBackup.MAX_BYTES)throw new IOException("size");
     try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException();out.write(bytes);}
     a.runOnUiThread(()->{if(alive(token))toast(R.string.backup_saved);});
    }else if(request==NEWPIPE){
     NewPipeSubscriptions.Parsed parsed;
     try(InputStream in=a.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();parsed=NewPipeSubscriptions.decode(UserDataBackup.read(in,UserDataBackup.MAX_BYTES));}
     a.runOnUiThread(()->{if(alive(token))confirmNewPipe(parsed);});
    }else{
     UserDataBackup.Backup backup;
     try(InputStream in=a.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();backup=UserDataBackup.decode(UserDataBackup.read(in,UserDataBackup.MAX_BYTES));}
     a.runOnUiThread(()->{if(alive(token))confirm(backup);});
    }
   }catch(Exception e){a.runOnUiThread(()->{if(alive(token))toast(errorMessage(e,request==NEWPIPE?R.string.newpipe_failed:R.string.backup_failed));});}
  });return true;
 }
 private void confirmNewPipe(NewPipeSubscriptions.Parsed parsed){
  var p=parsed.preview(FollowStore.all(a));var rows=p.candidates();
  String summary=a.getString(R.string.newpipe_summary,rows.size(),p.duplicates(),p.otherServices(),p.invalid(),p.remaining(),FollowStore.MAX_CHANNELS);
  if(rows.isEmpty()||p.remaining()==0){
   new AlertDialog.Builder(a).setTitle(t(R.string.newpipe_import)).setMessage(summary+"\n\n"+t(rows.isEmpty()?R.string.newpipe_none:R.string.newpipe_full)).setPositiveButton(android.R.string.ok,null).show();return;
  }
  if(rows.size()<=p.remaining()){
   new AlertDialog.Builder(a).setTitle(t(R.string.newpipe_import)).setMessage(summary)
    .setPositiveButton(a.getString(R.string.newpipe_add_count,rows.size()),(d,w)->mergeNewPipe(rows)).setNegativeButton(android.R.string.cancel,null).show();return;
  }
  LinearLayout content=new LinearLayout(a);content.setOrientation(LinearLayout.VERTICAL);
  int pad=(int)(16*a.getResources().getDisplayMetrics().density);content.setPadding(pad,pad,pad,0);
  TextView note=new TextView(a);note.setText(summary+"\n\n"+t(R.string.newpipe_select));content.addView(note);
  ListView list=new ListView(a);list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
  String[] names=rows.stream().map(e->e.name()+" · "+e.id()).toArray(String[]::new);
  list.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_list_item_multiple_choice,names));
  int height=(int)(220*a.getResources().getDisplayMetrics().density);content.addView(list,new LinearLayout.LayoutParams(-1,height));
  boolean[] checked=new boolean[rows.size()];int[] count={0};
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle(t(R.string.newpipe_import)).setView(content)
   .setPositiveButton(a.getString(R.string.newpipe_add_count,0),(d,w)->{
    java.util.List<NewPipeSubscriptions.Entry> selected=new java.util.ArrayList<>();
    for(int i=0;i<checked.length;i++)if(checked[i])selected.add(rows.get(i));
    if(!selected.isEmpty())mergeNewPipe(selected);
   }).setNegativeButton(android.R.string.cancel,null).create();
  dialog.show();Button add=dialog.getButton(AlertDialog.BUTTON_POSITIVE);add.setEnabled(false);
  list.setOnItemClickListener((parent,view,at,id)->{
   boolean next=list.isItemChecked(at);
   if(next&&!checked[at]&&count[0]>=p.remaining()){
    list.setItemChecked(at,false);Toast.makeText(a,a.getString(R.string.newpipe_limit,p.remaining()),Toast.LENGTH_SHORT).show();return;
   }
   if(next!=checked[at]){checked[at]=next;count[0]+=next?1:-1;}
   add.setText(a.getString(R.string.newpipe_add_count,count[0]));add.setEnabled(count[0]>0);
  });
 }
 private void applyData(Callable<Integer> action,java.util.function.IntConsumer success,int error){
  if(applying!=null||destroyed)return;
  AlertDialog progress=new AlertDialog.Builder(a).setMessage(t(R.string.backup_applying)).setCancelable(false).create();
  applying=progress;progress.show();
  worker.execute(()->{
   try{
    int result=action.call();
    a.runOnUiThread(()->{if(!destroyed&&!a.isDestroyed()){applying=null;progress.dismiss();success.accept(result);}});
   }catch(Exception e){a.runOnUiThread(()->{if(!destroyed&&!a.isDestroyed()){applying=null;progress.dismiss();toast(error);}});}
  });
 }
 private void mergeNewPipe(java.util.List<NewPipeSubscriptions.Entry> rows){
  applyData(()->FollowStore.importSubscriptions(a,rows),added->{
   if(added>0)a.onSubscriptionsImported();
   Toast.makeText(a,added==0?t(R.string.newpipe_none):a.getString(R.string.newpipe_added,added),Toast.LENGTH_LONG).show();
  },R.string.newpipe_failed);
 }
 private void confirm(UserDataBackup.Backup b){
  try{
   String summary=a.getString(R.string.backup_summary,b.channels(),b.albums(),b.tracks(),t(b.personalized()?R.string.backup_on:R.string.backup_off));
   new AlertDialog.Builder(a).setTitle(t(R.string.backup_import)).setMessage(summary)
    .setPositiveButton(t(R.string.backup_replace),(d,w)->{
     applyData(()->{UserDataBackup.restore(a,b);return 0;},n->{a.onUserDataRestored();toast(R.string.backup_restored);},R.string.backup_failed);
    }).setNegativeButton(android.R.string.cancel,null).show();
  }catch(Exception e){toast(R.string.backup_failed);}
 }
 private record Wifi(Network network,Inet4Address address,int prefix){}
 private Wifi wifi()throws IOException{
  ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
  for(Network n:cm.getAllNetworks()){
   NetworkCapabilities cap=cm.getNetworkCapabilities(n);LinkProperties lp=cm.getLinkProperties(n);
   if(cap==null||lp==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
   for(LinkAddress l:lp.getLinkAddresses())if(l.getAddress() instanceof Inet4Address ip&&ip.isSiteLocalAddress())
    return new Wifi(n,ip,l.getPrefixLength());
  }throw new IOException("wifi");
 }
 private void send(){
  stopLan();int token=++generation;
  try{
   Wifi wifi=wifi();
   UserDataBackup.Backup b=UserDataBackup.capture(a);
   BackupLan s=new BackupLan(wifi.address(),b.bytes());sender=s;
   String code=s.code();
   TextView text=new TextView(a);text.setText(t(R.string.backup_send_help)+"\n\n"+code);text.setTextIsSelectable(true);text.setPadding(32,16,32,16);
   LinearLayout content=new LinearLayout(a);content.setOrientation(LinearLayout.VERTICAL);content.addView(text);
   ImageView qr=new ImageView(a);qr.setImageBitmap(qr(code));qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
   int side=(int)(240*a.getResources().getDisplayMetrics().density);LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(side,side);qp.gravity=android.view.Gravity.CENTER_HORIZONTAL;content.addView(qr,qp);
   active=new AlertDialog.Builder(a).setTitle(t(R.string.backup_send)).setView(content)
    .setPositiveButton(t(R.string.backup_copy),null).setNegativeButton(android.R.string.cancel,null).create();
   active.setOnDismissListener(d->{if(sender==s)stopLan();});active.show();
   active.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
    android.content.ClipboardManager clipboard=a.getSystemService(android.content.ClipboardManager.class);
    ClipData clip=ClipData.newPlainText("Tube-AIO",code);
    if(Build.VERSION.SDK_INT>=24){PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);}
    clipboard.setPrimaryClip(clip);toast(R.string.backup_copied);
   });
   new Handler(Looper.getMainLooper()).postDelayed(()->{if(alive(token)&&sender==s){stopLan();toast(R.string.backup_expired);}},120000);
   worker.execute(()->{try{finish(token,s.send()?R.string.backup_sent:R.string.backup_expired);}catch(Exception e){finish(token,errorMessage(e,R.string.backup_failed));}});
  }catch(Exception e){stopLan();toast(errorMessage(e,R.string.backup_wifi_required));}
 }
 private void receive(){
  stopLan();EditText code=new EditText(a);code.setSingleLine(false);code.setHint("192.168.x.x:port:code");code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  new AlertDialog.Builder(a).setTitle(t(R.string.backup_receive)).setMessage(t(R.string.backup_receive_help)).setView(code)
   .setPositiveButton(t(R.string.backup_receive),(d,w)->receiveCode(code.getText().toString()))
   .setNeutralButton(t(R.string.backup_scan),(d,w)->{
    try{a.startActivityForResult(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),SCAN);}catch(Exception e){toast(R.string.backup_scan_failed);receive();}
   }).setNegativeButton(android.R.string.cancel,null).show();
 }
 static android.graphics.Bitmap qr(String code)throws Exception{
  var matrix=new com.google.zxing.qrcode.QRCodeWriter().encode(code,com.google.zxing.BarcodeFormat.QR_CODE,384,384,
   java.util.Map.of(com.google.zxing.EncodeHintType.ERROR_CORRECTION,com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M));
  int size=matrix.getWidth();int[] pixels=new int[size*size];for(int y=0;y<size;y++)for(int x=0;x<size;x++)pixels[y*size+x]=matrix.get(x,y)?0xff000000:0xffffffff;
  return android.graphics.Bitmap.createBitmap(pixels,size,size,android.graphics.Bitmap.Config.ARGB_8888);
 }
 static String decodeQr(android.graphics.Bitmap image)throws Exception{
  int w=image.getWidth(),h=image.getHeight();if(w<30||h<30||w>4096||h>4096)throw new IOException("image");
  int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
  var source=new com.google.zxing.RGBLuminanceSource(w,h,pixels);
  var binary=new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(source));
  return new com.google.zxing.qrcode.QRCodeReader().decode(binary,java.util.Map.of(com.google.zxing.DecodeHintType.TRY_HARDER,true)).getText();
 }
 private void receiveCode(String text){
  try{
   Wifi wifi=wifi();BackupLan.Address address=BackupLan.parse(text);
   if(!BackupLan.sameSubnet(wifi.address(),address.ip(),wifi.prefix())||wifi.address().equals(address.ip()))throw new IOException("subnet");
   int token=++generation;Socket s=wifi.network().getSocketFactory().createSocket();receiver=s;
   active=new AlertDialog.Builder(a).setTitle(t(R.string.backup_receive)).setMessage(t(R.string.backup_receiving)).setNegativeButton(android.R.string.cancel,null).create();
   active.setOnDismissListener(d->{if(receiver==s)stopLan();});active.show();
   worker.execute(()->{try{
    UserDataBackup.Backup b=UserDataBackup.decode(BackupLan.receive(address,s));
    a.runOnUiThread(()->{if(alive(token)){stopLan();confirm(b);}});
   }catch(Exception e){finish(token,errorMessage(e,R.string.backup_failed));}});
  }catch(Exception e){toast(R.string.backup_failed);}
 }
 void stopLan(){
  generation++;BackupLan s=sender;sender=null;if(s!=null)s.close();
  Socket r=receiver;receiver=null;if(r!=null)try{r.close();}catch(IOException ignored){}
  AlertDialog d=active;active=null;if(d!=null)d.dismiss();
 }
 void destroy(){destroyed=true;stopLan();boolean writing=applying!=null;if(writing){applying.dismiss();applying=null;worker.shutdown();}else worker.shutdownNow();}
}
