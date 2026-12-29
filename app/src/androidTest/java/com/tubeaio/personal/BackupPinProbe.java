package com.tubeaio.personal;

import java.io.IOException;
import java.net.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Synthetic, loopback-only pairing contract tests. No real backup data or LAN scan. */
final class BackupPinProbe {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static final byte[] FIXTURE="synthetic test backup; no user data".getBytes(java.nio.charset.StandardCharsets.UTF_8);
 private static final Inet4Address LOOP;
 static {
  try{LOOP=(Inet4Address)InetAddress.getByAddress(new byte[]{127,0,0,1});}
  catch(UnknownHostException e){throw new ExceptionInInitializerError(e);}
 }
 private static final class Ui implements BackupPinLan.SenderUi {
  final BlockingQueue<String> pins=new LinkedBlockingQueue<>();
  final CountDownLatch requested=new CountDownLatch(1),reset=new CountDownLatch(1);
  final CompletableFuture<Boolean> approval=new CompletableFuture<>();
  public void pin(String p){pins.add(p);}
  public boolean approve(String pin,long wait)throws Exception{requested.countDown();return approval.get(wait,TimeUnit.MILLISECONDS);}
  public void reset(){reset.countDown();}
  String displayed()throws Exception{String p=pins.poll(5,TimeUnit.SECONDS);check(p!=null&&p.matches("[0-9]{4}"),"4-digit PIN");return p;}
 }
 static void run()throws Exception {
  ExecutorService pool=Executors.newCachedThreadPool();
  try{
   // Positive: receiver must enter sender's PIN, and no payload arrives before human approval.
   try(var sender=new BackupPinLan(LOOP,32,FIXTURE)){
    Ui ui=new Ui();Future<Boolean> sent=pool.submit(()->sender.send(ui));
    Future<byte[]> received=pool.submit(()->BackupPinLan.receive(LOOP,sender.port(),new Socket(),wait->ui.displayed()));
    check(ui.requested.await(5,TimeUnit.SECONDS),"sender approval requested only after correct PIN");
    check(!received.isDone(),"no payload before sender approval");ui.approval.complete(true);
    check(Arrays.equals(FIXTURE,received.get(5,TimeUnit.SECONDS))&&sent.get(5,TimeUnit.SECONDS),"approved encrypted transfer");
    try{BackupPinLan.receive(LOOP,sender.port(),new Socket(),wait->"0000");throw new AssertionError("repeated send accepted");}catch(IOException expected){}
   }
   // Wrong PIN: three local entries, no approval prompt and no bytes returned.
   try(var sender=new BackupPinLan(LOOP,32,FIXTURE)){
    Ui ui=new Ui();Future<Boolean> sent=pool.submit(()->sender.send(ui));AtomicInteger entered=new AtomicInteger();AtomicReference<String> wrong=new AtomicReference<>();
    try{
     BackupPinLan.receive(LOOP,sender.port(),new Socket(),wait->{
      if(entered.incrementAndGet()==1){String actual=ui.displayed();wrong.set(actual.equals("0000")?"0001":"0000");}
      return wrong.get();
     });
     throw new AssertionError("wrong PIN accepted");
    }catch(IOException expected){check("pin".equals(expected.getMessage()),"clear wrong PIN error");}
    check(entered.get()==3&&!ui.requested.await(150,TimeUnit.MILLISECONDS),"bounded PIN checks and no send consent");
    sender.close();check(!sent.get(5,TimeUnit.SECONDS),"wrong PIN delivered no payload");
   }
   // Correct PIN but sender refuses: receiving phone must receive nothing.
   try(var sender=new BackupPinLan(LOOP,32,FIXTURE)){
    Ui ui=new Ui();Future<Boolean> sent=pool.submit(()->sender.send(ui));
    Future<byte[]> received=pool.submit(()->BackupPinLan.receive(LOOP,sender.port(),new Socket(),wait->ui.displayed()));
    check(ui.requested.await(5,TimeUnit.SECONDS),"consent requested");ui.approval.complete(false);
    try{received.get(5,TimeUnit.SECONDS);throw new AssertionError("sender rejection ignored");}catch(ExecutionException expected){}
    sender.close();check(!sent.get(5,TimeUnit.SECONDS),"approval rejection delivered no payload");
   }
   // Three malformed peers terminate the ephemeral listener instead of accepting unlimited attempts.
   try(var sender=new BackupPinLan(LOOP,32,FIXTURE)){
    Ui ui=new Ui();Future<Boolean> sent=pool.submit(()->sender.send(ui));
    for(int i=0;i<3;i++){try(var socket=new Socket()){socket.connect(new InetSocketAddress(LOOP,sender.port()),1000);var out=new java.io.DataOutputStream(socket.getOutputStream());out.writeInt(0);out.flush();}}
    check(!sent.get(5,TimeUnit.SECONDS),"three malformed peers terminate sender");
   }
   // Scope: no public/off-subnet/local-self address from a discovered endpoint.
   var wifi=new BackupDiscovery.Wifi(null,(Inet4Address)InetAddress.getByAddress(new byte[]{(byte)192,(byte)168,43,1}),24,null);
   check(wifi.contains((Inet4Address)InetAddress.getByName("192.168.43.2")),"hotspot client allowed");
   check(!wifi.contains((Inet4Address)InetAddress.getByName("192.168.44.2"))&&!wifi.contains((Inet4Address)InetAddress.getByName("8.8.8.8"))&&!wifi.contains(wifi.address()),"discovery local interface scope");
   check(BackupDiscovery.name().matches("Tube-AIO-[A-F0-9]{6}"),"random ephemeral service name");
  }finally{pool.shutdownNow();}
 }
}
