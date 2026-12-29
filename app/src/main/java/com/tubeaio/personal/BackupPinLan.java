package com.tubeaio.personal;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Ephemeral, authenticated one-shot LAN backup. PIN is a short authentication
 * string for a committed ECDH transcript, never an encryption key. Both devices
 * must participate and the sender explicitly accepts before data leaves it. */
final class BackupPinLan implements AutoCloseable {
 private static final byte[] LABEL="Tube-AIO backup LAN PIN v1".getBytes(StandardCharsets.US_ASCII);
 private static final int MAGIC=0x54415031, ATTEMPTS=3;
 static final int EXPIRY_MS=120000;
 private static final SecureRandom RNG=new SecureRandom();
 private final ServerSocket server;
 private final byte[] data;
 private final int prefix;
 private final long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(EXPIRY_MS);
 private volatile Socket active;
 private volatile boolean closed;
 interface SenderUi {
  void pin(String pin);
  boolean approve(String pin,long waitMillis)throws Exception;
  void reset();
 }
 interface ReceiverUi { String enterPin(long waitMillis)throws Exception; }
 record Session(byte[] key,byte[] transcript,String pin){}
 record Hello(KeyPair pair,byte[] nonce,byte[] encoded,byte[] commitment){}
 BackupPinLan(Inet4Address address,int prefix,byte[] data)throws Exception{
  if(data.length==0||data.length>UserDataBackup.MAX_BYTES)throw new IOException("size");
  if(prefix<1||prefix>32)throw new IOException("subnet");
  this.prefix=prefix;this.data=data.clone();
  server=new ServerSocket();
  try{server.bind(new InetSocketAddress(address,0),1);server.setSoTimeout(1000);}
  catch(IOException e){server.close();throw e;}
 }
 Inet4Address address(){return (Inet4Address)server.getInetAddress();}
 int port(){return server.getLocalPort();}
 private long remaining(){return Math.max(0,TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime()));}
 private static byte[] hash(byte[]... values)throws Exception{
  MessageDigest digest=MessageDigest.getInstance("SHA-256");for(byte[] v:values)digest.update(v);return digest.digest();
 }
 private static byte[] hmac(byte[] key,byte[]... values)throws Exception{
  Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));for(byte[] v:values)m.update(v);return m.doFinal();
 }
 private static byte[] mark(int value){return new byte[]{(byte)value};}
 private static Hello hello(int role)throws Exception{
  KeyPairGenerator gen=KeyPairGenerator.getInstance("EC");gen.initialize(new ECGenParameterSpec("secp256r1"),RNG);
  KeyPair pair=gen.generateKeyPair();byte[] nonce=new byte[32];RNG.nextBytes(nonce);byte[] encoded=pair.getPublic().getEncoded();
  return new Hello(pair,nonce,encoded,hash(LABEL,mark(role),nonce,encoded));
 }
 private static byte[] reveal(Hello h,DataInputStream in,DataOutputStream out,int peerRole,byte[] peerCommit)throws Exception{
  out.write(h.nonce());out.writeShort(h.encoded().length);out.write(h.encoded());out.flush();
  byte[] nonce=new byte[32];in.readFully(nonce);int len=in.readUnsignedShort();
  if(len<64||len>256)throw new IOException("handshake");
  byte[] encoded=new byte[len];in.readFully(encoded);
  if(!MessageDigest.isEqual(peerCommit,hash(LABEL,mark(peerRole),nonce,encoded)))throw new IOException("handshake");
  return encoded;
 }
 private static Session session(boolean sender,DataInputStream in,DataOutputStream out)throws Exception{
  int role=sender?1:2,other=sender?2:1;Hello me=hello(role);
  // Both commitments are exchanged before either public key and nonce opens.
  // This prevents adaptive key selection to grind a matching PIN.
  out.writeInt(MAGIC);out.write(me.commitment());out.flush();
  if(in.readInt()!=MAGIC)throw new IOException("handshake");
  byte[] peerCommit=new byte[32];in.readFully(peerCommit);
  byte[] peerEncoded=reveal(me,in,out,other,peerCommit);
  PublicKey pub=KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(peerEncoded));
  if(!(pub instanceof java.security.interfaces.ECPublicKey p)
    ||p.getParams().getCurve().getField().getFieldSize()!=256)throw new IOException("handshake");
  byte[] transcript=sender?hash(LABEL,me.commitment(),peerCommit):hash(LABEL,peerCommit,me.commitment());
  KeyAgreement agree=KeyAgreement.getInstance("ECDH");agree.init(me.pair().getPrivate());agree.doPhase(pub,true);
  byte[] secret=agree.generateSecret();
  // HKDF-Extract and one-block Expand with distinct context labels.
  byte[] prk=hmac(transcript,secret);Arrays.fill(secret,(byte)0);
  byte[] key=hmac(prk,LABEL,"key".getBytes(StandardCharsets.US_ASCII),mark(1));
  byte[] sas=hmac(prk,LABEL,"pin".getBytes(StandardCharsets.US_ASCII),mark(1));Arrays.fill(prk,(byte)0);
  String pin=String.format(Locale.ROOT,"%04d",Integer.toUnsignedLong(ByteBuffer.wrap(sas).getInt())%10000);
  return new Session(key,transcript,pin);
 }
 private static byte[] proof(Session s,int role)throws Exception{return hmac(s.key(),LABEL,s.transcript(),mark(role));}
 private static byte[] crypt(int mode,Session s,byte[] nonce,byte[] input)throws Exception{
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(mode,new SecretKeySpec(s.key(),"AES"),new GCMParameterSpec(128,nonce));
  cipher.updateAAD(LABEL);cipher.updateAAD(s.transcript());return cipher.doFinal(input);
 }
 boolean send(SenderUi ui)throws Exception{
  try{
   int attempts=0;
   while(!closed&&remaining()>0&&attempts<ATTEMPTS){
    Socket socket;
    try{socket=server.accept();}catch(SocketTimeoutException e){continue;}catch(IOException e){if(closed)return false;throw e;}
    active=socket;
    // An advertised service is local to this explicitly selected interface.
    if(!(socket.getInetAddress() instanceof Inet4Address peer)||!BackupLan.sameSubnet(address(),peer,prefix)){socket.close();active=null;continue;}
    ++attempts;
    boolean released=false;
    try(socket){
     if(closed)return false;
     socket.setSoTimeout((int)Math.max(1,Math.min(5000,remaining())));
     DataInputStream in=new DataInputStream(socket.getInputStream());
     DataOutputStream out=new DataOutputStream(socket.getOutputStream());
     Session s=session(true,in,out);ui.pin(s.pin());
     socket.setSoTimeout((int)Math.max(1,Math.min(80000,remaining())));
     byte[] response=new byte[32];in.readFully(response);
     if(!MessageDigest.isEqual(response,proof(s,1)))continue;
     // Peer proof alone is not authorization. Human verifies that PIN entry
     // really succeeded on their receiving phone, then explicitly clicks Send.
     if(closed||remaining()==0||!ui.approve(s.pin(),Math.min(30000,remaining())))continue;
     byte[] nonce=new byte[12];RNG.nextBytes(nonce);
     byte[] sealed=crypt(Cipher.ENCRYPT_MODE,s,nonce,data);
     if(closed||remaining()==0)return false;
     released=true;
     out.writeInt(sealed.length);out.write(nonce);out.write(sealed);out.flush();
     socket.setSoTimeout((int)Math.max(1,Math.min(8000,remaining())));in.readFully(response);
     return MessageDigest.isEqual(response,proof(s,2));
    }catch(Exception e){if(closed||released)return false;}finally{active=null;ui.reset();}
   }
   return false;
  }finally{close();}
 }
 static byte[] receive(Inet4Address address,int port,Socket socket,ReceiverUi ui)throws Exception{
  try(socket){
   socket.connect(new InetSocketAddress(address,port),5000);socket.setSoTimeout(5000);
   DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
   Session s=session(false,in,out);
   long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(75);
   boolean valid=false;
   for(int i=0;i<ATTEMPTS;i++){
    long wait=Math.max(0,TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime()));
    if(wait==0)break;
    String typed=ui.enterPin(wait);
    if(typed==null)throw new IOException("cancel");
    if(MessageDigest.isEqual(typed.getBytes(StandardCharsets.US_ASCII),s.pin().getBytes(StandardCharsets.US_ASCII))){valid=true;break;}
   }
   if(!valid)throw new IOException("pin");
   out.write(proof(s,1));out.flush();socket.setSoTimeout(35000);
   int length=in.readInt();if(length<16||length>UserDataBackup.MAX_BYTES+16)throw new IOException("size");
   byte[] nonce=new byte[12],sealed=new byte[length];in.readFully(nonce);in.readFully(sealed);
   byte[] clear=crypt(Cipher.DECRYPT_MODE,s,nonce,sealed);
   if(clear.length==0)throw new IOException("size");
   out.write(proof(s,2));out.flush();return clear;
  }
 }
 @Override public void close(){closed=true;try{server.close();}catch(IOException ignored){}Socket s=active;if(s!=null)try{s.close();}catch(IOException ignored){}}
}
