import com.grack.nanojson.*;
import java.util.*;

/** Synthetic catalog fixture. No network, player or media access. */
final class PublicMetadataTest {
    static void expect(boolean ok,String detail){if(!ok)throw new AssertionError(detail);}
    public static void main(String[] args)throws Exception{
        String html="""
            <script>var ytInitialData = {"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[
            {"shortsLockupViewModel":{"onTap":{"innertubeCommand":{"reelWatchEndpoint":{"videoId":"qaShort0001"}}},"overlayMetadata":{"primaryText":{"content":"Fixture \\"quoted\\" } title"},"secondRow":{"metadataParts":[{"text":{"content":"조회수 1.4만회 · 2년 전"}}]}}}},
            {"shortsLockupViewModel":{"onTap":{"innertubeCommand":{"reelWatchEndpoint":{"videoId":"qaShort0002"}}},"overlayMetadata":{"primaryText":{"content":"No count"},"secondRow":{"metadataParts":[{"text":{"content":"2년 전"}}]}}}},
            {"shortsLockupViewModel":{"onTap":{"innertubeCommand":{"reelWatchEndpoint":{"videoId":"qaShort0003"}}},"overlayMetadata":{"primaryText":{"content":"Old shape"},"secondaryText":{"content":"3.2만회"}}}}
            ]}}]}}}}};</script><p>tail</p>
            """;
        JsonObject data=PublicMetadata.initialData(html);
        var root=PublicMetadata.object(data,"contents","twoColumnSearchResultsRenderer","primaryContents","sectionListRenderer");
        Map<String,Map<String,Object>> rows=new LinkedHashMap<>();
        PublicMetadata.collectShorts(root,rows,0);
        expect(rows.size()==3,"three valid shelf rows");
        expect(Objects.equals(rows.get("qaShort0001").get("views"),14000L),"new secondRow labeled count");
        expect(rows.get("qaShort0002").get("views")==null,"age is not a view count");
        expect(Objects.equals(rows.get("qaShort0003").get("views"),32000L),"legacy secondary text");
        expect(PublicMetadata.viewCount("2026년")==null,"unlabeled value");
        System.out.println("TUBE_PUBLIC_SHORTS_CATALOG_OK");
    }
}
