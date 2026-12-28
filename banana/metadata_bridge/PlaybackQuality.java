// Pure selection policy over formats already supplied by an authorized source.
// Does not resolve or fetch media.
final class PlaybackQuality {
    static final int MAX_HEIGHT = 480;
    static int height(int width,int height){return Math.min(width,height);}
    static boolean accepts(int width,int height,int fps,int cap){
        int h=height(width,height);
        return h>0&&h<=cap&&fps<=30;
    }
    // Prefer a combined stream at equal quality; separate audio/video only
    // when it is available and yields a better supported resolution.
    static boolean separate(int combinedHeight,int videoHeight,boolean audioAvailable){
        return audioAvailable&&videoHeight>0&&videoHeight>combinedHeight;
    }
}
