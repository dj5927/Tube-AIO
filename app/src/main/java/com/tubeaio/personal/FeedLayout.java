package com.tubeaio.personal;

/** Responsive video list sizing independent of screen orientation. */
final class FeedLayout {
 private FeedLayout(){}
 static int columns(int availableDp){return availableDp>=600?2:1;}
 static int shortsColumns(int availableDp,boolean channel){return availableDp>=600?4:channel?3:2;}
 static int thumbnailHeight(int width){return Math.max(1,Math.round(width*9f/16f));}
}
