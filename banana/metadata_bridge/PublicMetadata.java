// Public search/list metadata only. No StreamInfo, media URL, signature deciphering,
// login credentials, player requests or alternate client retries. GPL-3.0-only.
import com.grack.nanojson.JsonWriter;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.downloader.*;
import org.schabi.newpipe.extractor.localization.*;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.kiosk.KioskInfo;
import org.schabi.newpipe.extractor.stream.*;

public final class PublicMetadata {
    static final Pattern ID=Pattern.compile("[A-Za-z0-9_-]{11}");
    static final Set<String> HOST=Set.of("www.youtube.com","youtube.com","m.youtube.com","music.youtube.com");
    static String failure="metadata-unavailable";
    static boolean allowed(URI u,String method){
        if(!"https".equals(u.getScheme())||!HOST.contains(u.getHost())||u.getRawUserInfo()!=null||u.getPort()!=-1)return false;
        String path=u.getPath();
        if("POST".equals(method))return Set.of("/youtubei/v1/search","/youtubei/v1/browse","/youtubei/v1/guide").contains(path);
        return "GET".equals(method)&&Set.of("/","/results","/feed/trending","/feed/explore","/sw.js","/sw.js_data","/youtubei/v1/search","/youtubei/v1/browse").contains(path);
    }
    static final class PublicDownloader extends Downloader {
        int requests=0;boolean terminal=false;
        @Override public Response execute(Request req)throws IOException {
            if(terminal||++requests>5)throw new IOException("metadata request stopped");
            URI uri;
            try{uri=URI.create(req.url());}catch(IllegalArgumentException e){throw new IOException("invalid metadata URL");}
            if(!allowed(uri,req.httpMethod())){terminal=true;failure="metadata-route-unavailable";System.err.println("Metadata-only route excluded: "+uri.getHost()+" "+uri.getPath());throw new IOException("metadata-only route");}
            HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection(Proxy.NO_PROXY);
            try{
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setRequestMethod(req.httpMethod());
                for(var entry:req.headers().entrySet()){
                    String n=entry.getKey();if(n==null||n.equalsIgnoreCase("Authorization")||n.equalsIgnoreCase("Cookie")||n.equalsIgnoreCase("Proxy-Authorization")||n.equalsIgnoreCase("Host")||n.equalsIgnoreCase("Accept-Encoding"))continue;
                    for(String v:entry.getValue())c.addRequestProperty(n,v);
                }
                c.setRequestProperty("Accept-Encoding","identity");
                byte[] body=req.dataToSend();if(body!=null){if(body.length>256*1024)throw new IOException("metadata request too large");c.setDoOutput(true);try(OutputStream o=c.getOutputStream()){o.write(body);}}
                int code=c.getResponseCode();
                if(code==401||code==403||code==429||c.getHeaderField("Retry-After")!=null){terminal=true;failure="metadata-refused";throw new IOException("provider refused metadata request");}
                if(code<200||code>=300){terminal=true;failure="metadata-http-"+code;throw new IOException("metadata HTTP failure");}
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("metadata response too large");out.write(buf,0,n);}
                    return new Response(code,c.getResponseMessage(),c.getHeaderFields(),out.toString(StandardCharsets.UTF_8),uri.toString());
                }
            }catch(IOException e){terminal=true;throw e;}finally{c.disconnect();}
        }
    }
    static String idOf(String url){
        try{URI u=URI.create(url);if(!HOST.contains(u.getHost())||!"https".equals(u.getScheme()))return "";String p=u.getPath();
            if(p.startsWith("/shorts/")||p.startsWith("/live/")){String s=p.substring(p.lastIndexOf('/')+1);return ID.matcher(s).matches()?s:"";}
            if(!"/watch".equals(p)||u.getRawQuery()==null)return "";
            for(String q:u.getRawQuery().split("&"))if(q.startsWith("v=")){String s=q.substring(2);return ID.matcher(s).matches()?s:"";}
        }catch(RuntimeException ignored){}return "";
    }
    static String text(String x,int max){if(x==null)return "";String s=x.replaceAll("[\\p{Cntrl}]"," ").trim();return s.substring(0,Math.min(s.length(),max));}
    static String thumb(StreamInfoItem item){
        if(item.getThumbnails()==null)return "";
        for(Image image:item.getThumbnails())try{URI u=URI.create(image.getUrl());if("https".equals(u.getScheme())&&"i.ytimg.com".equals(u.getHost())&&u.getRawUserInfo()==null&&image.getUrl().length()<=400)return image.getUrl();}catch(RuntimeException ignored){}
        return "";
    }
    public static void main(String[] args){
        if(args.length!=2||!Set.of("home","music","shorts").contains(args[0])||args[1].length()>100){System.out.println("{\"error\":\"invalid-request\"}");return;}
        try{
            PublicDownloader dl=new PublicDownloader();NewPipe.init(dl,new Localization("ko","KR"),new ContentCountry("KR"));
            String tab=args[0],query=args[1];List<? extends InfoItem> items;
            if(query.isBlank()&&tab.equals("home"))items=KioskInfo.getInfo(ServiceList.YouTube.getKioskList().getDefaultKioskExtractor()).getRelatedItems();
            else{
                String term=query.isBlank()?(tab.equals("music")?"음악":"쇼츠"):query;
                String filter=tab.equals("music")?"music_songs":"videos";
                items=SearchInfo.getInfo(ServiceList.YouTube,ServiceList.YouTube.getSearchQHFactory().fromQuery(term,List.of(filter),"")).getRelatedItems();
            }
            if(dl.terminal){System.out.println(JsonWriter.string(Map.of("error",failure)));return;}
            List<Map<String,Object>> rows=new ArrayList<>();Set<String> seen=new HashSet<>();
            for(InfoItem raw:items){if(!(raw instanceof StreamInfoItem item))continue;
                var avail=item.getContentAvailability();if(avail==ContentAvailability.MEMBERSHIP||avail==ContentAvailability.PAID||avail==ContentAvailability.UPCOMING)continue;
                String id=idOf(item.getUrl());if(id.isEmpty()||!seen.add(id)||tab.equals("shorts")&&!item.isShortFormContent())continue;
                Map<String,Object> row=new LinkedHashMap<>();row.put("id",id);row.put("title",text(item.getName(),100));row.put("channel",text(item.getUploaderName(),80));row.put("views",item.getViewCount()>=0?item.getViewCount():null);row.put("thumb",thumb(item));row.put("kind",tab.equals("music")?"music":item.isShortFormContent()?"shorts":"video");rows.add(row);if(rows.size()>=20)break;
            }
            System.out.println(JsonWriter.string(Map.of("rows",rows)));
        }catch(Exception|LinkageError e){System.out.println(JsonWriter.string(Map.of("error",failure)));}
    }
}
