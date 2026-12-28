public final class PlaybackQualitySmoke {
    public static void main(String[] args){
        int cap=PlaybackQuality.MAX_HEIGHT;
        if(cap!=480||!PlaybackQuality.accepts(854,480,30,cap)||!PlaybackQuality.accepts(480,854,30,cap)||
           PlaybackQuality.accepts(1280,720,30,cap)||PlaybackQuality.accepts(854,480,60,cap)||
           PlaybackQuality.accepts(0,480,30,cap))throw new AssertionError("resolution/fps cap");
        if(!PlaybackQuality.separate(360,480,true)||PlaybackQuality.separate(480,480,true)||
           PlaybackQuality.separate(360,480,false)||!PlaybackQuality.separate(0,240,true))
            throw new AssertionError("combined vs separate");
        System.out.println("TUBE_PLAYBACK_QUALITY_OK synthetic supplied formats <=480p; no media lookup");
    }
}
