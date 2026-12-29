// GPL-3.0-only. One short-lived extractor per selected video.
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.downloader.*;
import org.schabi.newpipe.extractor.stream.*;

public final class PlaybackSource extends Downloader {
    public Response execute(Request req) throws IOException {
        URI uri=URI.create(req.url());
        String host=uri.getHost();
        if(!"https".equals(uri.getScheme()) || host==null || uri.getUserInfo()!=null ||
           uri.getPort()!=-1 || !(host.equals("youtube.com") || host.endsWith(".youtube.com")
           || host.equals("youtubei.googleapis.com"))) throw new IOException("host");
        HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection(Proxy.NO_PROXY);
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(6000); c.setReadTimeout(9000);
            c.setRequestMethod(req.httpMethod());
            c.setRequestProperty("User-Agent","Mozilla/5.0");
            for(var h:req.headers().entrySet()) for(String v:h.getValue())
                c.setRequestProperty(h.getKey(),v);
            c.setRequestProperty("Accept-Encoding","identity");
            if(req.dataToSend()!=null){
                c.setDoOutput(true);
                try(var out=c.getOutputStream()){out.write(req.dataToSend());}
            }
            int code=c.getResponseCode();
            if(code<200 || code>=300) throw new IOException("http "+code);
            try(var in=c.getInputStream();var bytes=new ByteArrayOutputStream()){
                byte[] buf=new byte[16384];
                for(int n;(n=in.read(buf))!=-1;){
                    if(bytes.size()+n>8*1024*1024)throw new IOException("size");
                    bytes.write(buf,0,n);
                }
                return new Response(code,c.getResponseMessage(),c.getHeaderFields(),
                    bytes.toString(StandardCharsets.UTF_8),uri.toString());
            }
        }finally{c.disconnect();}
    }
    static boolean direct(Stream s){
        if(!s.isUrl() || s.getDeliveryMethod()!=DeliveryMethod.PROGRESSIVE_HTTP)return false;
        URI u=URI.create(s.getContent());
        return "https".equals(u.getScheme()) && u.getHost()!=null && u.getHost().endsWith(".googlevideo.com")
            && u.getPort()==-1 && u.getUserInfo()==null;
    }
    static int height(VideoStream v){return PlaybackQuality.height(v.getWidth(),v.getHeight());}
    static VideoStream pick(List<VideoStream> list,int cap){
        return list.stream().filter(v->direct(v)&&v.getFormat()==MediaFormat.MPEG_4
            &&PlaybackQuality.accepts(v.getWidth(),v.getHeight(),v.getFps(),cap))
            .max(Comparator.comparingInt(PlaybackSource::height)).orElse(null);
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=2||!args[0].matches("[a-zA-Z0-9_-]{11}"))return;
        NewPipe.init(new PlaybackSource());
        var info=StreamInfo.getInfo(ServiceList.YouTube,"https://www.youtube.com/watch?v="+args[0]);
        int cap=Boolean.getBoolean("tube.lite")?360:PlaybackQuality.MAX_HEIGHT;
        var combined=pick(info.getVideoStreams(),cap);
        var video=pick(info.getVideoOnlyStreams(),cap);
        var audio=info.getAudioStreams().stream().filter(a->direct(a)&&a.getFormat()==MediaFormat.M4A)
            .min(Comparator.comparingInt(a->Math.abs(a.getAverageBitrate()-96))).orElse(null);
        if(PlaybackQuality.separate(combined==null?0:height(combined),video==null?0:height(video),audio!=null)){
            System.out.println(video.getContent());
            System.out.println(audio.getContent());
        }else if(combined!=null){
            System.out.println(combined.getContent());
        }
    }
}
