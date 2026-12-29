package com.tubeaio.personal;

import android.content.Context;
import android.net.*;
import android.net.nsd.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;

/** Discover only the app's ephemeral backup service while the pairing dialog is open. */
final class BackupDiscovery implements AutoCloseable {
 static final String TYPE="_tubeaio-backup._tcp.";
 // A bounded app-specific discovery fallback: same Wi-Fi broadcast / directly
 // attached gateway only. No address enumeration, port scanning or secrets.
 private static final int UDP_PORT=43871,QUERY=0x54415131,REPLY=0x54415231;
 private static final SecureRandom RNG=new SecureRandom();
 private final Handler main=new Handler(Looper.getMainLooper());
 private final NsdManager nsd;
 private final Wifi wifi;
 private android.net.wifi.WifiManager.MulticastLock multicastLock;
 private volatile boolean closed;
 private volatile DatagramSocket udp;
 private NsdManager.RegistrationListener registration;
 private NsdManager.DiscoveryListener discovery;
 private boolean registered,discovering,resolving;
 private final ArrayDeque<NsdServiceInfo> pending=new ArrayDeque<>();
 private final Set<String> known=new HashSet<>();
 record Wifi(Network network,Inet4Address address,int prefix,Inet4Address gateway) {
  boolean contains(Inet4Address peer){return peer.isSiteLocalAddress()&&!peer.equals(address)&&BackupLan.sameSubnet(address,peer,prefix);}
  Socket socket()throws IOException{
   Socket socket=network==null?new Socket():network.getSocketFactory().createSocket();
   try{socket.bind(new InetSocketAddress(address,0));return socket;}catch(IOException e){socket.close();throw e;}
  }
 }
 record Endpoint(String name,Inet4Address address,int port){}
 static List<Wifi> interfaces(Context context)throws IOException{
  ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
  List<Wifi> found=new ArrayList<>();Set<Inet4Address> used=new HashSet<>();
  if(cm!=null)for(Network network:cm.getAllNetworks()){
   NetworkCapabilities cap=cm.getNetworkCapabilities(network);LinkProperties lp=cm.getLinkProperties(network);
   if(cap==null||lp==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
   for(LinkAddress l:lp.getLinkAddresses()){
    if(!(l.getAddress() instanceof Inet4Address ip)||!ip.isSiteLocalAddress()||l.getPrefixLength()<1||!used.add(ip))continue;
    Inet4Address gateway=null;
    for(RouteInfo route:lp.getRoutes())if(route.isDefaultRoute()&&route.getGateway() instanceof Inet4Address gw&&gw.isSiteLocalAddress()
      &&BackupLan.sameSubnet(ip,gw,l.getPrefixLength())){gateway=gw;break;}
    found.add(new Wifi(network,ip,l.getPrefixLength(),gateway));
   }
  }
  // Android's SoftAP downstream is often NOT represented by a Network.
  // Accept only recognisable Wi-Fi interface names and private IPv4 addresses;
  // never fall back to cellular, VPN, USB, or an arbitrary default route.
  Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
  while(all!=null&&all.hasMoreElements()){
   NetworkInterface link=all.nextElement();String name=link.getName().toLowerCase(Locale.ROOT);
   if(!name.matches("(?:wlan|swlan|wifi|softap|ap|sap)[0-9_.-]*")||!link.isUp()||link.isLoopback())continue;
   for(InterfaceAddress ia:link.getInterfaceAddresses())
    if(ia.getAddress() instanceof Inet4Address ip&&ip.isSiteLocalAddress()&&ia.getNetworkPrefixLength()>0&&used.add(ip))
     found.add(new Wifi(null,ip,ia.getNetworkPrefixLength(),null));
  }
  if(found.isEmpty())throw new IOException("wifi");
  return found;
 }
 BackupDiscovery(Context context,Wifi wifi){
  this.nsd=context.getSystemService(NsdManager.class);this.wifi=wifi;
  // Android <=12 (and some 13 builds) filter mDNS without a multicast lock.
  // Hold it only while the explicit discovery/advertisement dialog is active.
  if(Build.VERSION.SDK_INT<=33)try{
   var manager=context.getApplicationContext().getSystemService(android.net.wifi.WifiManager.class);
   if(manager!=null){multicastLock=manager.createMulticastLock("tubeaio-backup");multicastLock.setReferenceCounted(false);multicastLock.acquire();}
  }catch(RuntimeException ignored){}
 }
 static String name(){return String.format(Locale.ROOT,"Tube-AIO-%06X",RNG.nextInt(0x1000000));}
 private static boolean validName(String name){return name!=null&&name.matches("Tube-AIO-[A-F0-9]{6}(?: \\([0-9]{1,4}\\))?");}
 private static boolean validPort(int port){return port>=1024&&port<=65535;}
 private void emit(Consumer<Endpoint> listener,String name,InetAddress address,int port){
  if(closed||!validName(name)||!validPort(port)||!(address instanceof Inet4Address ip)||!wifi.contains(ip))return;
  listener.accept(new Endpoint(name,ip,port));
 }
 void advertise(String name,int port){
  NsdServiceInfo service=new NsdServiceInfo();service.setServiceName(name);service.setServiceType(TYPE);service.setPort(port);
  if(Build.VERSION.SDK_INT>=33&&wifi.network()!=null)service.setNetwork(wifi.network());
  registration=new NsdManager.RegistrationListener(){
   @Override public void onServiceRegistered(NsdServiceInfo info){main.post(()->{registered=true;if(closed)unregister();});}
   @Override public void onRegistrationFailed(NsdServiceInfo info,int error){}
   @Override public void onServiceUnregistered(NsdServiceInfo info){}
   @Override public void onUnregistrationFailed(NsdServiceInfo info,int error){}
  };
  try{if(nsd!=null)nsd.registerService(service,NsdManager.PROTOCOL_DNS_SD,registration);}catch(RuntimeException ignored){}
  Thread fallback=new Thread(()->replyDiscovery(name,port),"backup-lan-advertise");fallback.setDaemon(true);fallback.start();
 }
 void discover(Consumer<Endpoint> listener){
  discovery=new NsdManager.DiscoveryListener(){
   @Override public void onDiscoveryStarted(String type){main.post(()->{discovering=true;if(closed)stopDiscovery();});}
   @Override public void onStartDiscoveryFailed(String type,int error){}
   @Override public void onDiscoveryStopped(String type){}
   @Override public void onStopDiscoveryFailed(String type,int error){}
   @Override public void onServiceLost(NsdServiceInfo info){main.post(()->known.remove(info.getServiceName()));}
   @Override public void onServiceFound(NsdServiceInfo info){main.post(()->{
    if(!closed&&validName(info.getServiceName())&&known.size()<32&&known.add(info.getServiceName())){pending.add(info);resolveNext(listener);}
   });}
  };
  try{
   if(nsd!=null){
    if(Build.VERSION.SDK_INT>=33&&wifi.network()!=null)nsd.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,wifi.network(),main::post,discovery);
    else nsd.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,discovery);
   }
  }catch(RuntimeException ignored){}
  Thread fallback=new Thread(()->queryDiscovery(listener),"backup-lan-discover");fallback.setDaemon(true);fallback.start();
 }
 private void resolveNext(Consumer<Endpoint> listener){
  if(closed||resolving||pending.isEmpty()||nsd==null)return;
  NsdServiceInfo service=pending.remove();resolving=true;
  try{nsd.resolveService(service,new NsdManager.ResolveListener(){
   @Override public void onResolveFailed(NsdServiceInfo info,int error){main.post(()->{resolving=false;resolveNext(listener);});}
   @Override public void onServiceResolved(NsdServiceInfo info){main.post(()->{
    resolving=false;
    if(Build.VERSION.SDK_INT>=34){for(InetAddress ip:info.getHostAddresses())emit(listener,info.getServiceName(),ip,info.getPort());}
    else emit(listener,info.getServiceName(),info.getHost(),info.getPort());
    resolveNext(listener);
   });}
  });}catch(RuntimeException e){resolving=false;resolveNext(listener);}
 }
 private void replyDiscovery(String name,int port){
  byte[] ident=name.getBytes(StandardCharsets.US_ASCII);
  try(DatagramSocket server=new DatagramSocket(null)){
   server.setReuseAddress(false);server.bind(new InetSocketAddress(UDP_PORT));server.setSoTimeout(1000);udp=server;
   if(closed)return;
   byte[] buffer=new byte[32];long window=0;int responses=0;
   while(!closed){
    DatagramPacket packet=new DatagramPacket(buffer,buffer.length);
    try{server.receive(packet);}catch(SocketTimeoutException e){continue;}
    if(packet.getLength()!=12||!(packet.getAddress() instanceof Inet4Address peer)||!wifi.contains(peer))continue;
    ByteBuffer q=ByteBuffer.wrap(buffer,0,12);if(q.getInt()!=QUERY)continue;
    long nonce=q.getLong();
    long now=android.os.SystemClock.elapsedRealtime();
    if(now-window>=1000){window=now;responses=0;}
    if(responses>=8)continue;responses++;
    byte[] reply=ByteBuffer.allocate(14+ident.length).putInt(REPLY).putLong(nonce).putShort((short)port).put(ident).array();
    // Reply is bounded, carries no PIN/key/data, and only to a local source.
    server.send(new DatagramPacket(reply,reply.length,peer,packet.getPort()));
   }
  }catch(IOException ignored){}finally{udp=null;}
 }
 private void queryDiscovery(Consumer<Endpoint> listener){
  try(DatagramSocket socket=new DatagramSocket(null)){
   if(wifi.network()!=null)wifi.network().bindSocket(socket);
   socket.bind(new InetSocketAddress(wifi.address(),0));socket.setBroadcast(true);socket.setSoTimeout(300);udp=socket;
   if(closed)return;
   Set<InetAddress> destinations=new LinkedHashSet<>();
   if(wifi.gateway()!=null&&wifi.contains(wifi.gateway()))destinations.add(wifi.gateway());
   // Restrict fallback to the attached Wi-Fi network; no off-subnet traffic.
   if(wifi.prefix()>=16&&wifi.prefix()<31){
    byte[] bytes=wifi.address().getAddress();int bits=wifi.prefix();
    for(int i=0;i<4;i++,bits-=8){int host=bits>=8?0:bits<=0?255:((1<<(8-bits))-1);bytes[i]=(byte)(bytes[i]|host);}
    destinations.add(InetAddress.getByAddress(bytes));
   }
   if(destinations.isEmpty())return;
   long nonce=RNG.nextLong();byte[] request=ByteBuffer.allocate(12).putInt(QUERY).putLong(nonce).array();
   long start=android.os.SystemClock.elapsedRealtime();
   for(int round=0;round<3&&!closed;round++){
    for(InetAddress dest:destinations)try{socket.send(new DatagramPacket(request,request.length,dest,UDP_PORT));}catch(IOException ignored){}
    long till=start+(round+1)*1000;byte[] bytes=new byte[96];
    int accepted=0;
    while(!closed&&android.os.SystemClock.elapsedRealtime()<till&&accepted<8){
     DatagramPacket packet=new DatagramPacket(bytes,bytes.length);
     try{socket.receive(packet);}catch(SocketTimeoutException e){continue;}
     if(packet.getLength()<15||packet.getLength()>64||packet.getPort()!=UDP_PORT||!(packet.getAddress() instanceof Inet4Address ip)||!wifi.contains(ip))continue;
     ByteBuffer p=ByteBuffer.wrap(bytes,0,packet.getLength());
     if(p.getInt()!=REPLY||p.getLong()!=nonce)continue;
     int port=p.getShort()&0xffff;String name=new String(bytes,14,packet.getLength()-14,StandardCharsets.US_ASCII);
     if(validName(name)&&validPort(port)){++accepted;main.post(()->emit(listener,name,ip,port));}
    }
   }
  }catch(IOException ignored){}finally{udp=null;}
 }
 private void unregister(){if(registered&&nsd!=null){registered=false;try{nsd.unregisterService(registration);}catch(RuntimeException ignored){}}}
 private void stopDiscovery(){if(discovering&&nsd!=null){discovering=false;try{nsd.stopServiceDiscovery(discovery);}catch(RuntimeException ignored){}}}
 @Override public void close(){closed=true;DatagramSocket s=udp;if(s!=null)s.close();main.post(()->{
  pending.clear();unregister();stopDiscovery();
  var lock=multicastLock;multicastLock=null;if(lock!=null&&lock.isHeld())try{lock.release();}catch(RuntimeException ignored){}
 });}
}
