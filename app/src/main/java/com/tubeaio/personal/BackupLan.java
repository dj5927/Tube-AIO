package com.tubeaio.personal;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** One-shot encrypted transfer; listener is opened only for an explicit send. */
final class BackupLan implements AutoCloseable {
 private static final byte[] AAD="Tube-AIO backup LAN v1".getBytes(StandardCharsets.UTF_8);
 private static final SecureRandom RNG=new SecureRandom();
 private final ServerSocket server;
 private final int prefix;
 private final byte[] key=new byte[32],nonce=new byte[12],sealed;
 private volatile Socket active;
 private volatile boolean closed;
 BackupLan(Inet4Address address,byte[] data)throws Exception{this(address,32,data);}
 BackupLan(Inet4Address address,int prefix,byte[] data)throws Exception{
  if(prefix<1||prefix>32)throw new IOException("subnet");this.prefix=prefix;
  if(data.length==0||data.length>UserDataBackup.MAX_BYTES)throw new IOException("size");
  RNG.nextBytes(key);RNG.nextBytes(nonce);
  sealed=crypt(Cipher.ENCRYPT_MODE,key,nonce,data);

  server=new ServerSocket();server.bind(new InetSocketAddress(address,0),1);server.setSoTimeout(1000);
 }
 String code(){return server.getInetAddress().getHostAddress()+":"+server.getLocalPort()+":"+Base64.getUrlEncoder().withoutPadding().encodeToString(key);}
 private static byte[] proof(byte[] key,byte[] challenge,byte type)throws Exception{
  Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));mac.update(AAD);mac.update(type);return mac.doFinal(challenge);
 }
 private static byte[] crypt(int mode,byte[] key,byte[] nonce,byte[] input)throws Exception{
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(AAD);
  return cipher.doFinal(input);
 }
 boolean send()throws Exception{
  long deadline=System.nanoTime()+120_000_000_000L;
  try{
   int attempts=0;
   while(!closed&&System.nanoTime()<deadline&&attempts<3){
    Socket s;
    try{s=server.accept();}catch(SocketTimeoutException e){continue;}catch(IOException e){if(closed)return false;throw e;}
    active=s;
    boolean released=false;
    try(s){
     if(!(s.getInetAddress() instanceof Inet4Address peer)||!sameSubnet((Inet4Address)server.getInetAddress(),peer,prefix))continue;
     attempts++;
     if(closed)return false;
     s.setSoTimeout(3000);
     DataInputStream in=new DataInputStream(s.getInputStream());
     byte[] challenge=new byte[32],response=new byte[32];RNG.nextBytes(challenge);
     DataOutputStream out=new DataOutputStream(s.getOutputStream());out.write(challenge);out.flush();
     in.readFully(response);
     if(!MessageDigest.isEqual(response,proof(key,challenge,(byte)1)))continue;
     released=true;
     out.writeInt(sealed.length);out.write(nonce);out.write(sealed);out.flush();
     s.setSoTimeout(8000);in.readFully(response);
     return MessageDigest.isEqual(response,proof(key,challenge,(byte)2));
    }catch(IOException e){if(closed||released)return false;}finally{active=null;}
   }
   return false;
  }finally{close();}
 }
 static boolean sameSubnet(Inet4Address a,Inet4Address b,int bits){
  if(bits<1||bits>32)return false;
  byte[] x=a.getAddress(),y=b.getAddress();
  for(int i=0;i<4&&bits>0;i++,bits-=8){
   int mask=(0xff<<(8-Math.min(bits,8)))&0xff;
   if(((x[i]^y[i])&mask)!=0)return false;
  }return true;
 }
 record Address(Inet4Address ip,int port,byte[] key){}
 static Address parse(String code)throws Exception{
  String[] p=code.strip().split(":",-1);
  if(p.length!=3||!p[0].matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")||!p[1].matches("[0-9]{1,5}")||!p[2].matches("[A-Za-z0-9_-]{43}"))throw new IOException("code");
  String[] octets=p[0].split("\\.");byte[] ip=new byte[4];for(int i=0;i<4;i++){int n=Integer.parseInt(octets[i]);if(n>255)throw new IOException("ip");ip[i]=(byte)n;}
  Inet4Address addr=(Inet4Address)InetAddress.getByAddress(ip);int port=Integer.parseInt(p[1]);byte[] key=Base64.getUrlDecoder().decode(p[2]);
  if(port<1024||port>65535||key.length!=32||addr.isAnyLocalAddress()||addr.isMulticastAddress()||addr.isLoopbackAddress()||!addr.isSiteLocalAddress())throw new IOException("address");
  return new Address(addr,port,key);
 }
 static byte[] receive(Address address,Socket socket)throws Exception{
  try(socket){
   socket.connect(new InetSocketAddress(address.ip(),address.port()),5000);socket.setSoTimeout(8000);
   DataInputStream in=new DataInputStream(socket.getInputStream());
   byte[] challenge=new byte[32];in.readFully(challenge);
   DataOutputStream out=new DataOutputStream(socket.getOutputStream());out.write(proof(address.key(),challenge,(byte)1));out.flush();
   int length=in.readInt();
   if(length<16||length>UserDataBackup.MAX_BYTES+16)throw new IOException("size");
   byte[] nonce=new byte[12],sealed=new byte[length];in.readFully(nonce);in.readFully(sealed);
   byte[] clear=crypt(Cipher.DECRYPT_MODE,address.key(),nonce,sealed);out.write(proof(address.key(),challenge,(byte)2));out.flush();return clear;
  }
 }
 @Override public void close(){closed=true;try{server.close();}catch(IOException ignored){}Socket s=active;if(s!=null)try{s.close();}catch(IOException ignored){}}
}
