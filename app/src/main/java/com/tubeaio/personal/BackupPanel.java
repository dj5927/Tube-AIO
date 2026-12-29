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
 private volatile BackupPinLan pinSender;
 private final java.util.ArrayList<BackupDiscovery> discoveries=new java.util.ArrayList<>();
 private volatile CompletableFuture<String> pinInput;
 private volatile CompletableFuture<Boolean> approval;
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
 private void send(){
  stopLan();
  try{
   var interfaces=BackupDiscovery.interfaces(a);
   if(interfaces.size()==1){sendPin(interfaces.get(0));return;}
   String[] labels=new String[interfaces.size()];
   for(int i=0;i<labels.length;i++)labels[i]=t(interfaces.get(i).network()==null?R.string.backup_hotspot:R.string.backup_wifi)+" "+(i+1);
   new AlertDialog.Builder(a).setTitle(t(R.string.backup_network_select)).setItems(labels,(d,n)->sendPin(interfaces.get(n)))
    .setNegativeButton(android.R.string.cancel,null).show();
  }catch(Exception e){toast(R.string.backup_wifi_required);}
 }
 private TextView lanText(String text){
  TextView view=new TextView(a);view.setText(text);int pad=(int)(24*a.getResources().getDisplayMetrics().density);view.setPadding(pad,pad,pad,pad);view.setTextSize(17);return view;
 }
 private void sendPin(BackupDiscovery.Wifi wifi){
  stopLan();int token=++generation;
  try{
   UserDataBackup.Backup backup=UserDataBackup.capture(a);
   BackupPinLan s=new BackupPinLan(wifi.address(),wifi.prefix(),backup.bytes());pinSender=s;
   String name=BackupDiscovery.name();
   String waiting=a.getString(R.string.backup_pin_waiting,name);
   TextView status=lanText(waiting);
   active=new AlertDialog.Builder(a).setTitle(t(R.string.backup_send)).setView(status)
    .setPositiveButton(t(R.string.backup_confirm_send),null).setNeutralButton(t(R.string.backup_qr_mode),null)
    .setNegativeButton(android.R.string.cancel,null).create();
   active.setOnDismissListener(d->{if(pinSender==s)stopLan();});active.show();
   Button approve=active.getButton(AlertDialog.BUTTON_POSITIVE);approve.setEnabled(false);
   approve.setOnClickListener(v->{var f=approval;if(f!=null&&f.complete(true)){approve.setEnabled(false);status.setText(t(R.string.backup_sending));active.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);}});
   active.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->sendQr(wifi));
   BackupDiscovery discovery=new BackupDiscovery(a,wifi);discoveries.add(discovery);discovery.advertise(name,s.port());
   new Handler(Looper.getMainLooper()).postDelayed(()->{if(alive(token)&&pinSender==s){stopLan();toast(R.string.backup_expired);}},BackupPinLan.EXPIRY_MS);
   worker.execute(()->{
    try{finish(token,s.send(new BackupPinLan.SenderUi(){
     public void pin(String pin){a.runOnUiThread(()->{if(alive(token)){status.setText(a.getString(R.string.backup_pin_show,name,pin));approve.setEnabled(false);}});}
     public boolean approve(String pin,long wait)throws Exception{
      CompletableFuture<Boolean> f=new CompletableFuture<>();approval=f;
      try{
       a.runOnUiThread(()->{if(!alive(token)){f.complete(false);return;}status.setText(a.getString(R.string.backup_pin_approve,pin));approve.setEnabled(true);});
       return Boolean.TRUE.equals(f.get(wait,TimeUnit.MILLISECONDS));
      }catch(TimeoutException e){return false;}finally{if(approval==f)approval=null;}
     }
     public void reset(){a.runOnUiThread(()->{if(alive(token)){status.setText(waiting);approve.setEnabled(false);}});}
    })?R.string.backup_sent:R.string.backup_expired);}catch(Exception e){finish(token,errorMessage(e,R.string.backup_failed));}
   });
  }catch(Exception e){stopLan();toast(errorMessage(e,R.string.backup_wifi_required));}
 }
 private void sendQr(BackupDiscovery.Wifi wifi){
  stopLan();int token=++generation;
  try{
   UserDataBackup.Backup b=UserDataBackup.capture(a);
   BackupLan s=new BackupLan(wifi.address(),wifi.prefix(),b.bytes());sender=s;
   String code=s.code();
   TextView text=lanText(t(R.string.backup_qr_send_help));
   LinearLayout content=new LinearLayout(a);content.setOrientation(LinearLayout.VERTICAL);content.addView(text);
   ImageView qr=new ImageView(a);qr.setImageBitmap(qr(code));qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
   int side=(int)(240*a.getResources().getDisplayMetrics().density);LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(side,side);qp.gravity=android.view.Gravity.CENTER_HORIZONTAL;content.addView(qr,qp);
   active=new AlertDialog.Builder(a).setTitle(t(R.string.backup_send)).setView(content).setNegativeButton(android.R.string.cancel,null).create();
   active.setOnDismissListener(d->{if(sender==s)stopLan();});active.show();
   new Handler(Looper.getMainLooper()).postDelayed(()->{if(alive(token)&&sender==s){stopLan();toast(R.string.backup_expired);}},120000);
   worker.execute(()->{try{finish(token,s.send()?R.string.backup_sent:R.string.backup_expired);}catch(Exception e){finish(token,errorMessage(e,R.string.backup_failed));}});
  }catch(Exception e){stopLan();toast(errorMessage(e,R.string.backup_wifi_required));}
 }
 private void launchQr(){
  stopLan();
  try{a.startActivityForResult(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),SCAN);}
  catch(Exception e){toast(R.string.backup_scan_failed);receive();}
 }
 private record Choice(BackupDiscovery.Wifi wifi,BackupDiscovery.Endpoint endpoint){}
 private void receive(){
  stopLan();int token=++generation;
  try{
   var interfaces=BackupDiscovery.interfaces(a);
   var entries=new java.util.ArrayList<Choice>();var labels=new java.util.ArrayList<String>();
   ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,labels);
   ListView list=new ListView(a);list.setAdapter(adapter);
   TextView status=lanText(t(R.string.backup_discovering));
   LinearLayout layout=new LinearLayout(a);layout.setOrientation(LinearLayout.VERTICAL);layout.addView(status);
   int h=(int)(180*a.getResources().getDisplayMetrics().density);
   layout.addView(list,new LinearLayout.LayoutParams(-1,h));
   active=new AlertDialog.Builder(a).setTitle(t(R.string.backup_receive)).setView(layout)
    .setNeutralButton(t(R.string.backup_scan),(d,w)->launchQr()).setNegativeButton(android.R.string.cancel,null).create();
   active.setOnDismissListener(d->{if(alive(token))stopLan();});active.show();
   list.setOnItemClickListener((parent,view,index,id)->{if(alive(token)&&index<entries.size())receivePin(entries.get(index));});
   for(BackupDiscovery.Wifi wifi:interfaces){
    BackupDiscovery discovery=new BackupDiscovery(a,wifi);discoveries.add(discovery);
    discovery.discover(endpoint->{
     if(!alive(token)||entries.size()>=32)return;
     for(Choice c:entries)if(c.endpoint().address().equals(endpoint.address())&&c.endpoint().port()==endpoint.port())return;
     entries.add(new Choice(wifi,endpoint));adapter.add(endpoint.name());status.setText(t(R.string.backup_select_sender));
    });
   }
   new Handler(Looper.getMainLooper()).postDelayed(()->{if(alive(token)&&entries.isEmpty())status.setText(t(R.string.backup_discover_empty));},8000);
   new Handler(Looper.getMainLooper()).postDelayed(()->{if(alive(token)){stopLan();toast(R.string.backup_expired);}},120000);
  }catch(Exception e){
   stopLan();new AlertDialog.Builder(a).setTitle(t(R.string.backup_receive)).setMessage(t(R.string.backup_wifi_required))
    .setNeutralButton(t(R.string.backup_scan),(d,w)->launchQr()).setNegativeButton(android.R.string.cancel,null).show();
  }
 }
 private void receivePin(Choice choice){
  stopLan();int token=++generation;
  try{
   var wifi=choice.wifi();var endpoint=choice.endpoint();
   if(!wifi.contains(endpoint.address()))throw new IOException("subnet");
   Socket s=wifi.socket();receiver=s;
   LinearLayout layout=new LinearLayout(a);layout.setOrientation(LinearLayout.VERTICAL);
   TextView status=lanText(t(R.string.backup_connecting));layout.addView(status);
   EditText digits=new EditText(a);digits.setSingleLine(true);digits.setTextSize(24);digits.setHint("0000");
   digits.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
   digits.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
   digits.setGravity(android.view.Gravity.CENTER);digits.setEnabled(false);layout.addView(digits);
   active=new AlertDialog.Builder(a).setTitle(t(R.string.backup_receive)).setView(layout)
    .setPositiveButton(t(R.string.backup_pair),null).setNegativeButton(android.R.string.cancel,null).create();
   active.setOnDismissListener(d->{if(receiver==s)stopLan();});active.show();
   Button pair=active.getButton(AlertDialog.BUTTON_POSITIVE);pair.setEnabled(false);
   pair.setOnClickListener(v->{
    var f=pinInput;String typed=digits.getText().toString();
    if(typed.matches("[0-9]{4}")&&f!=null&&f.complete(typed)){pair.setEnabled(false);digits.setEnabled(false);status.setText(t(R.string.backup_pin_entered));}
    else digits.setError(t(R.string.backup_pin_four));
   });
   worker.execute(()->{
    try{
     int[] count={0};
     byte[] clear=BackupPinLan.receive(endpoint.address(),endpoint.port(),s,wait->{
      CompletableFuture<String> f=new CompletableFuture<>();pinInput=f;
      try{
       int attempt=++count[0];
       a.runOnUiThread(()->{if(!alive(token)){f.complete(null);return;}
        status.setText(t(attempt==1?R.string.backup_pin_enter:R.string.backup_pin_wrong));
        digits.setText("");digits.setEnabled(true);digits.requestFocus();pair.setEnabled(true);
        android.view.inputmethod.InputMethodManager ime=a.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(ime!=null)ime.showSoftInput(digits,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
       });
       return f.get(wait,TimeUnit.MILLISECONDS);
      }catch(TimeoutException e){return null;}finally{if(pinInput==f)pinInput=null;}
     });
     UserDataBackup.Backup b=UserDataBackup.decode(clear);
     a.runOnUiThread(()->{if(alive(token)){stopLan();confirm(b);}});
    }catch(Exception e){finish(token,errorMessage(e,"pin".equals(e.getMessage())?R.string.backup_pin_failed:R.string.backup_failed));}
   });
  }catch(Exception e){stopLan();toast(R.string.backup_failed);}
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
   BackupLan.Address address=BackupLan.parse(text);
   var wifi=BackupDiscovery.interfaces(a).stream().filter(w->w.contains(address.ip())).findFirst().orElseThrow(()->new IOException("subnet"));
   int token=++generation;Socket s=wifi.socket();receiver=s;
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
  BackupPinLan p=pinSender;pinSender=null;if(p!=null)p.close();
  for(BackupDiscovery discovery:discoveries)discovery.close();discoveries.clear();
  var input=pinInput;pinInput=null;if(input!=null)input.complete(null);
  var approve=approval;approval=null;if(approve!=null)approve.complete(false);
  Socket r=receiver;receiver=null;if(r!=null)try{r.close();}catch(IOException ignored){}
  AlertDialog d=active;active=null;if(d!=null)d.dismiss();
 }
 void destroy(){destroyed=true;stopLan();boolean writing=applying!=null;if(writing){applying.dismiss();applying=null;worker.shutdown();}else worker.shutdownNow();}
}
