// Public search/list metadata only. No StreamInfo, media URL, signature deciphering,
// login credentials, player requests or alternate client retries. GPL-3.0-only.
import com.grack.nanojson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.downloader.*;
import org.schabi.newpipe.extractor.localization.*;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.*;
import org.schabi.newpipe.extractor.services.youtube.extractors.LocalizedViewCount;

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
    // Ordinary public search HTML, no device identity override, cookies, login,
    // or media request. Shorts shelf entries are explicitly typed by the page.
    static JsonObject object(JsonObject root,String... keys){for(String key:keys){if(root==null)return null;root=root.getObject(key,null);}return root;}
    static JsonObject initialData(String html)throws Exception {
        var mark=Pattern.compile("\\bytInitialData\\s*=\\s*").matcher(html);
        if(!mark.find()||mark.end()>=html.length()||html.charAt(mark.end())!='{')return new JsonObject();
        boolean quoted=false,escape=false;int depth=0,start=mark.end();
        for(int i=start;i<html.length();i++){
            char ch=html.charAt(i);
            if(quoted){if(escape)escape=false;else if(ch=='\\')escape=true;else if(ch=='"')quoted=false;}
            else if(ch=='"')quoted=true;else if(ch=='{')depth++;else if(ch=='}'&&--depth==0)return JsonParser.object().from(html.substring(start,i+1));
        }
        return new JsonObject();
    }
    static Long viewCount(String raw){
        if(raw==null)return null;
        String s=java.text.Normalizer.normalize(raw,java.text.Normalizer.Form.NFKC).trim();
        if(!Pattern.compile("(?i)^(?:조회\\s*수\\s*없음|조회\\s*없음|no views|(?:조회\\s*수|views?)\\s*[:：]?\\s*[0-9][0-9.,\\s]*(?:천만|백만|[천만억조KMB])?\\s*(?:회|views?)?|[0-9][0-9.,\\s]*(?:천만|백만|[천만억조KMB])?\\s*(?:회(?:\\s*조회)?|views?))$").matcher(s).matches())return null;
        try{long n=LocalizedViewCount.parse(s,true);return n>=0?n:null;}catch(Exception e){return null;}
    }
    static Long shelfViews(JsonObject overlay){
        if(overlay==null)return null;
        JsonObject detail=overlay.getObject("secondaryText",null);
        Long value=viewCount(detail==null?"":detail.getString("content",""));
        if(value!=null)return value;
        JsonObject second=overlay.getObject("secondRow",null);
        if(second==null)return null;
        for(Object part:second.getArray("metadataParts",new JsonArray())){
            if(part instanceof JsonObject p){
                JsonObject t=p.getObject("text",null);if(t==null)continue;
                for(String segment:t.getString("content","").split("\\s*[·•]\\s*")){
                    value=viewCount(segment);if(value!=null)return value;
                }
            }
        }
        return null;
    }
    static void collectShorts(Object value,Map<String,Map<String,Object>> rows,int depth){
        if(value==null||depth>24||rows.size()>=20)return;
        if(value instanceof JsonArray a){for(Object child:a)collectShorts(child,rows,depth+1);return;}
        if(!(value instanceof JsonObject obj))return;
        JsonObject shelf=obj.getObject("shortsLockupViewModel",null);
        if(shelf!=null){
            JsonObject endpoint=object(shelf,"onTap","innertubeCommand","reelWatchEndpoint");
            JsonObject title=object(shelf,"overlayMetadata","primaryText");
            if(endpoint==null||title==null)return;
            String id=endpoint.getString("videoId",""),name=text(title.getString("content",""),100);
            if(!ID.matcher(id).matches()||name.isEmpty()||rows.containsKey(id))return;
            Map<String,Object> row=new LinkedHashMap<>();row.put("id",id);row.put("title",name);row.put("channel","");
            row.put("views",shelfViews(shelf.getObject("overlayMetadata",null)));
            row.put("thumb","https://i.ytimg.com/vi/"+id+"/hqdefault.jpg");row.put("kind","shorts");
            rows.put(id,row);return;
        }
        for(String key:List.of("contents","itemSectionRenderer","gridShelfViewModel","richShelfRenderer","richItemRenderer","content","reelShelfRenderer","shelfRenderer"))collectShorts(obj.get(key),rows,depth+1);
    }
    static List<Map<String,Object>> publicShorts(String term)throws Exception {
        URI uri=URI.create("https://www.youtube.com/results?search_query="+URLEncoder.encode(term,StandardCharsets.UTF_8)+"&hl=ko&gl=KR");
        if(!allowed(uri,"GET"))throw new IOException("public catalog route excluded");
        HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection(Proxy.NO_PROXY);
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent","Tube-AIO/1.0 (public list metadata)");c.setRequestProperty("Accept-Language","ko-KR,ko;q=0.9");c.setRequestProperty("Accept-Encoding","identity");
            int code=c.getResponseCode();
            if(code==401||code==403||code==429||c.getHeaderField("Retry-After")!=null){failure="metadata-refused";throw new IOException("provider refused catalog request");}
            if(code!=200){failure="metadata-http-"+code;throw new IOException("public catalog unavailable");}
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>6*1024*1024)throw new IOException("public catalog too large");out.write(buf,0,n);}
                JsonObject root=initialData(out.toString(StandardCharsets.UTF_8));
                Map<String,Map<String,Object>> rows=new LinkedHashMap<>();
                collectShorts(object(root,"contents","twoColumnSearchResultsRenderer","primaryContents","sectionListRenderer"),rows,0);
                return new ArrayList<>(rows.values());
            }
        }finally{c.disconnect();}
    }
    public static void main(String[] args){
        if(args.length!=2||!Set.of("home","music","shorts").contains(args[0])||args[1].length()>100){System.out.println("{\"error\":\"invalid-request\"}");return;}
        try{
            PublicDownloader dl=new PublicDownloader();NewPipe.init(dl,new Localization("ko","KR"),new ContentCountry("KR"));
            String tab=args[0],query=args[1];
            // The old default trending kiosk is absent in the pinned extractor.
            // Home is an explicit public search, not an account recommendation.
            String term=query.isBlank()?(tab.equals("music")?"인기 음악":tab.equals("shorts")?"인기 쇼츠":"인기 동영상"):query;
            if(tab.equals("shorts")){System.out.println(JsonWriter.string(Map.of("rows",publicShorts(term))));return;}
            // This is a music-topic video search; "music" is local album context,
            // not a claim that a separate provider music entitlement is available.
            String filter="videos";
            if(tab.equals("music")&&!query.isBlank())term=query+" 음악";
            List<? extends InfoItem> items=SearchInfo.getInfo(ServiceList.YouTube,ServiceList.YouTube.getSearchQHFactory().fromQuery(term,List.of(filter),"")).getRelatedItems();
            if(dl.terminal){System.out.println(JsonWriter.string(Map.of("error",failure)));return;}
            List<Map<String,Object>> rows=new ArrayList<>();Set<String> seen=new HashSet<>();
            for(InfoItem raw:items){if(!(raw instanceof StreamInfoItem item))continue;
                var avail=item.getContentAvailability();if(avail==ContentAvailability.MEMBERSHIP||avail==ContentAvailability.PAID||avail==ContentAvailability.UPCOMING)continue;
                boolean shortForm=item.isShortFormContent()||item.getUrl()!=null&&item.getUrl().contains("/shorts/");
                String id=idOf(item.getUrl());if(id.isEmpty()||!seen.add(id)||tab.equals("shorts")&&!shortForm)continue;
                Map<String,Object> row=new LinkedHashMap<>();row.put("id",id);row.put("title",text(item.getName(),100));row.put("channel",text(item.getUploaderName(),80));row.put("views",item.getViewCount()>=0?item.getViewCount():null);row.put("thumb",thumb(item));row.put("kind",tab.equals("music")?"music":shortForm?"shorts":"video");rows.add(row);if(rows.size()>=20)break;
            }
            System.out.println(JsonWriter.string(Map.of("rows",rows)));
        }catch(Exception|LinkageError e){System.err.println("Metadata list failed: "+e.getClass().getSimpleName());System.out.println(JsonWriter.string(Map.of("error",failure)));}
    }
}
