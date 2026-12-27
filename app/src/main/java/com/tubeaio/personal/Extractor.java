package com.tubeaio.personal;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.downloader.*;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Extractor {
 private static final ThreadLocal<Trace> metadataTrace=new ThreadLocal<>();
 private static final class Trace {
  int status;boolean rejected;
  void response(int code){if(code>=400){if(status==0||code==401||code==403||code==429)status=code;if(code>=400&&code<500)rejected=true;}}
 }
 static void init() { NewPipe.init(new Downloader() {
  @Override public Response execute(Request req) throws IOException {
   URL url = new URL(req.url());
   if (!"https".equalsIgnoreCase(url.getProtocol())) throw new IOException("HTTPS only");
   HttpURLConnection c=(HttpURLConnection)url.openConnection();
   try {
    c.setConnectTimeout(15000); c.setReadTimeout(25000); c.setRequestMethod(req.httpMethod());
    c.setRequestProperty("User-Agent","Mozilla/5.0");

    for (Map.Entry<String,List<String>> h:req.headers().entrySet()) for(String v:h.getValue()) c.addRequestProperty(h.getKey(),v);
    c.setRequestProperty("Accept-Language",ContentLocale.header(ContentLocale.current()));
    if(req.dataToSend()!=null){c.setDoOutput(true);try(OutputStream o=c.getOutputStream()){o.write(req.dataToSend());}}
    int code=c.getResponseCode();
    Trace trace=metadataTrace.get();if(trace!=null)trace.response(code);
    InputStream in=code>=400?c.getErrorStream():c.getInputStream();
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    if(in!=null) try(InputStream i=in){byte[] buf=new byte[16384];int n;while((n=i.read(buf))!=-1){out.write(buf,0,n);if(out.size()>24*1024*1024)throw new IOException("Response too large");}}
    return new Response(code,c.getResponseMessage(),c.getHeaderFields(),out.toString(StandardCharsets.UTF_8.name()),c.getURL().toString());
   }finally{c.disconnect();}
  }
 }); }
 static List<InfoItem> search(String query, boolean music)throws Exception {
  return SearchInfo.getInfo(ContentLocale.YOUTUBE,ContentLocale.YOUTUBE.getSearchQHFactory().fromQuery(query,Collections.singletonList(music?"music_songs":"videos"),"")).getRelatedItems();
 }
 static StreamInfo info(String url)throws Exception {
  Trace trace=new Trace();metadataTrace.set(trace);
  try{StreamInfo info=StreamInfo.getInfo(ContentLocale.YOUTUBE,url);PlaybackDiagnostics.acquired(info);return info;}
  catch(Exception failure){throw new MetadataFailure(failure,trace.status,trace.rejected);}
  finally{metadataTrace.remove();}
 }
 static boolean direct(Stream s){return s.isUrl()&&s.getContent()!=null&&s.getContent().startsWith("https://")&&s.getDeliveryMethod()==DeliveryMethod.PROGRESSIVE_HTTP;}
 static int height(VideoStream s){
  // The quality label is based on the vertical video's short edge (144x256 is 144p).
  String label=s.getResolution();
  if(label!=null){var m=java.util.regex.Pattern.compile("^([0-9]{2,4})p").matcher(label);if(m.find())return Integer.parseInt(m.group(1));}
  int w=s.getWidth(),h=s.getHeight();return w>0&&h>0?Math.min(w,h):Math.max(0,h);
 }
 static AudioStream audio(StreamInfo i){return AudioTracks.pick(i,null);}
 static VideoStream video(StreamInfo i,int quality){
  List<VideoStream> all=new ArrayList<>(); all.addAll(i.getVideoStreams());all.addAll(i.getVideoOnlyStreams());
  final boolean hasAudio=audio(i)!=null;
  return all.stream().filter(Extractor::direct).filter(s->height(s)>0&&(quality==0||height(s)==quality)).filter(s->!s.isVideoOnly()||hasAudio)
    .max(Comparator.comparingInt(Extractor::height).thenComparingInt(s->s.isVideoOnly()?0:1).thenComparingInt(s->s.getFps()).thenComparingInt(s->s.getBitrate())).orElse(null);
 }
 static SortedSet<Integer> qualities(StreamInfo i){SortedSet<Integer> out=new TreeSet<>();for(VideoStream s:i.getVideoStreams())if(direct(s)&&height(s)>0)out.add(height(s));for(VideoStream s:i.getVideoOnlyStreams())if(direct(s)&&height(s)>0&&audio(i)!=null)out.add(height(s));return out;}

 static java.util.List<StreamInfoItem> home()throws Exception {
  return org.schabi.newpipe.extractor.kiosk.KioskInfo.getInfo(ContentLocale.YOUTUBE.getKioskList().getDefaultKioskExtractor()).getRelatedItems();
 }
 private static org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler query(String term,String filter)throws Exception {
  return ContentLocale.YOUTUBE.getSearchQHFactory().fromQuery(term,Collections.singletonList(filter),"");
 }
 static SearchInfo searchPage(String term,String filter)throws Exception {
  return SearchInfo.getInfo(ContentLocale.YOUTUBE,query(term,filter));
 }
 static org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage<InfoItem> more(String term,String filter,org.schabi.newpipe.extractor.Page page)throws Exception {
  return SearchInfo.getMoreItems(ContentLocale.YOUTUBE,query(term,filter),page);
 }
 static java.util.List<StreamInfoItem> playlist(String url)throws Exception {
  return org.schabi.newpipe.extractor.playlist.PlaylistInfo.getInfo(ContentLocale.YOUTUBE,url).getRelatedItems();
 }
 static java.util.List<InfoItem> channel(String url)throws Exception {
  var info=org.schabi.newpipe.extractor.channel.ChannelInfo.getInfo(ContentLocale.YOUTUBE,url);
  var tabs=info.getTabs();
  if(tabs.isEmpty())return Collections.emptyList();
  var tab=tabs.stream().filter(t->t.getContentFilters().contains("videos")).findFirst().orElse(tabs.get(0));
  return org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo.getInfo(ContentLocale.YOUTUBE,tab).getRelatedItems();
 }

 static java.util.List<InfoItem> channelShorts(String id)throws Exception {
  var tab=org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeChannelTabLinkHandlerFactory.getInstance().fromQuery(id,Collections.singletonList("shorts"),"");
  return org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo.getInfo(ContentLocale.YOUTUBE,tab).getRelatedItems();
 }
}
