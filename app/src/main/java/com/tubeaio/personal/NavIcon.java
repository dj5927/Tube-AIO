package com.tubeaio.personal;

import android.graphics.*;
import android.graphics.drawable.Drawable;

final class NavIcon extends Drawable {
 static final int BACK=4, SEARCH=5, MORE=6, PLAY=7, PAUSE=8, CLOSE=9, SETTINGS=10, EXPAND=11, SHRINK=12, MENU=13, GAME=14, FILM=15, PODCAST=16, LIVE=17, HISTORY=18, DOWNLOAD=19, AUDIO=20, QUEUE=21, SHARE=22, LIKE=23, COPY=24, PICTURE_IN_PICTURE=25, HYPE=26, FOLLOWS=27, TRASH=28, PREVIOUS=29, NEXT=30,GLOBE=31,CAPTIONS=32;
 static final int BELL=33,BELL_OFF=34,SPEED=35,ALBUM=36,ADD_ALBUM=37,SHUFFLE=38,COMMENTS=39,FOLLOW=40,FOLLOWED=41,REPEAT=42,REPEAT_ONE=43;
 static final int GRIP=44;
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final int kind, offsetY;
 NavIcon(int kind,int color){this(kind,color,0);}
 NavIcon(int kind,int color,int offsetY){this.offsetY=offsetY;this.kind=kind;p.setColor(color);p.setStrokeWidth(1.85f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);}
 @Override public void draw(Canvas c){
  Rect b=getBounds();int saved=c.save();
  float side=Math.min(b.width(),b.height());c.translate(b.left+(b.width()-side)/2f,b.top+(b.height()-side)/2f+offsetY);c.scale(side/24f,side/24f);
  p.setStyle(Paint.Style.STROKE);Path path=new Path();
  switch(kind){
   case GRIP:
    for(int y=6;y<=18;y+=6)c.drawLine(5,y,19,y,p);break;
   case ALBUM:
   case ADD_ALBUM:
    c.drawRoundRect(3,4,20,20,3,3,p);c.drawCircle(11,12,4,p);
    if(kind==ADD_ALBUM){int old=p.getColor();p.setStyle(Paint.Style.FILL);c.drawCircle(20,19,5,p);p.setColor(Color.BLACK);p.setStyle(Paint.Style.STROKE);c.drawLine(17.5f,19,22.5f,19,p);c.drawLine(20,16.5f,20,21.5f,p);p.setColor(old);}
    break;
   case REPEAT:
   case REPEAT_ONE:
    path.moveTo(4,11);path.lineTo(4,7);path.quadTo(4,5,7,5);path.lineTo(20,5);
    path.moveTo(17,2);path.lineTo(20,5);path.lineTo(17,8);
    path.moveTo(20,13);path.lineTo(20,17);path.quadTo(20,19,17,19);path.lineTo(4,19);
    path.moveTo(7,16);path.lineTo(4,19);path.lineTo(7,22);c.drawPath(path,p);
    if(kind==REPEAT_ONE){p.setStyle(Paint.Style.FILL);p.setTextSize(9);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextAlign(Paint.Align.CENTER);c.drawText("1",12,15,p);}
    break;
   case SHUFFLE:
    c.drawLine(3,5,6,5,p);c.drawLine(6,5,18,19,p);c.drawLine(18,19,21,19,p);
    c.drawLine(3,19,6,19,p);c.drawLine(6,19,18,5,p);c.drawLine(18,5,21,5,p);
    c.drawLine(18,2,21,5,p);c.drawLine(18,8,21,5,p);c.drawLine(18,16,21,19,p);c.drawLine(18,22,21,19,p);break;
   case COMMENTS:
    path.moveTo(5,4);path.lineTo(19,4);path.quadTo(21,4,21,6);path.lineTo(21,15);path.quadTo(21,17,19,17);path.lineTo(10,17);path.lineTo(5,21);path.lineTo(5,17);path.quadTo(3,17,3,15);path.lineTo(3,6);path.quadTo(3,4,5,4);c.drawPath(path,p);
    c.drawLine(7,9,17,9,p);c.drawLine(7,12,14,12,p);break;
   case FOLLOW:
   case FOLLOWED:
    c.drawCircle(9,7,3.5f,p);c.drawArc(2,11,16,23,180,180,false,p);
    if(kind==FOLLOWED){c.drawLine(15,12,18,15,p);c.drawLine(18,15,22,9,p);}
    else{c.drawLine(15,12,22,12,p);c.drawLine(18.5f,8.5f,18.5f,15.5f,p);}break;
   case SPEED:
    c.drawCircle(12,12,9,p);c.drawLine(12,6.5f,12,12,p);c.drawLine(12,12,16,14.5f,p);break;
   case BELL:
   case BELL_OFF:
    path.moveTo(18,8);path.cubicTo(18,1,6,1,6,8);path.lineTo(6,13);
    path.quadTo(6,16,3,18);path.lineTo(21,18);path.quadTo(18,16,18,13);path.close();
    c.drawPath(path,p);c.drawArc(9.5f,18,14.5f,22,0,180,false,p);
    if(kind==BELL_OFF)c.drawLine(3,3,21,21,p);
    break;
   case CAPTIONS:
    c.drawRoundRect(2.5f,5,21.5f,19,2,2,p);
    c.drawArc(5.6f,9,11.1f,15,43,274,false,p);
    c.drawArc(13,9,18.5f,15,43,274,false,p);break;
   case GLOBE:
    c.drawCircle(12,12,9,p);c.drawOval(8,3,16,21,p);c.drawLine(3,12,21,12,p);break;
   case 0:
    path.moveTo(3,10.5f);path.lineTo(12,3);path.lineTo(21,10.5f);
    path.lineTo(19.4f,10.5f);path.lineTo(19.4f,21);path.lineTo(14.5f,21);
    path.lineTo(14.5f,15);path.lineTo(9.5f,15);path.lineTo(9.5f,21);
    path.lineTo(4.6f,21);path.lineTo(4.6f,10.5f);path.close();c.drawPath(path,p);break;
   case 1:
    c.drawRoundRect(4,3,16.5f,21,2.8f,2.8f,p);
    path.moveTo(19.6f,6);path.lineTo(19.6f,17.7f);path.quadTo(19.6f,21,17.4f,21);c.drawPath(path,p);
    path.reset();path.moveTo(8.5f,8.8f);path.lineTo(13.5f,12);path.lineTo(8.5f,15.2f);path.close();p.setStyle(Paint.Style.FILL);c.drawPath(path,p);break;
   case 2:
    c.drawArc(3.5f,3,20.5f,20,-180,180,false,p);
    c.drawLine(3.5f,11.5f,3.5f,16,p);c.drawLine(20.5f,11.5f,20.5f,16,p);
    c.drawRoundRect(3.5f,12,7.8f,20.5f,1.8f,1.8f,p);
    c.drawRoundRect(16.2f,12,20.5f,20.5f,1.8f,1.8f,p);
    c.drawLine(10.1f,13.5f,10.1f,16.5f,p);c.drawLine(12,11.5f,12,18.5f,p);c.drawLine(13.9f,13.5f,13.9f,16.5f,p);break;
   case TRASH:
    c.drawLine(4,6,20,6,p);
    path.moveTo(9,6);path.lineTo(9,4);path.lineTo(15,4);path.lineTo(15,6);
    path.moveTo(6,6);path.lineTo(7,19);path.quadTo(7,20,8,20);path.lineTo(16,20);path.quadTo(17,20,17,19);path.lineTo(18,6);
    c.drawPath(path,p);c.drawLine(10,10,10,16,p);c.drawLine(14,10,14,16,p);break;
   case BACK:
    c.drawLine(20,12,4,12,p);path.moveTo(11,5);path.lineTo(4,12);path.lineTo(11,19);c.drawPath(path,p);break;
   case SEARCH:
    c.drawCircle(10.4f,10.4f,6.3f,p);c.drawLine(15,15,20.5f,20.5f,p);break;
   case MORE:
    p.setStyle(Paint.Style.FILL);for(int x=5;x<=19;x+=7)c.drawCircle(x,12,1.55f,p);break;
   case PLAY:
    p.setStyle(Paint.Style.FILL);path.moveTo(8,4);path.lineTo(21,12);path.lineTo(8,20);path.close();c.drawPath(path,p);break;
   case PREVIOUS:
   case NEXT:
    if(kind==PREVIOUS)c.scale(-1,1,12,12);
    p.setStyle(Paint.Style.FILL);
    path.moveTo(5,5);path.lineTo(16,12);path.lineTo(5,19);path.close();c.drawPath(path,p);
    c.drawRoundRect(17,5,19.7f,19,1,1,p);break;
   case PAUSE:
    p.setStyle(Paint.Style.FILL);c.drawRoundRect(6,5,10,19,1,1,p);c.drawRoundRect(14,5,18,19,1,1,p);break;
   case CLOSE:
    c.drawLine(6.5f,6.5f,17.5f,17.5f,p);c.drawLine(17.5f,6.5f,6.5f,17.5f,p);break;
   case SETTINGS:
    for(int i=0;i<32;i++){
     double a=-Math.PI/2+Math.PI*2*i/32;float r=(i%4==1||i%4==2)?9.5f:7.4f;
     float x=12+r*(float)Math.cos(a),y=12+r*(float)Math.sin(a);
     if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
    }
    path.close();c.drawPath(path,p);c.drawCircle(12,12,3.2f,p);break;
   case EXPAND:
   case SHRINK:
    boolean small=kind==SHRINK;
    for(int j=0;j<4;j++){
     c.save();c.rotate(90*j,12,12);path.reset();
     if(small){path.moveTo(4,9);path.lineTo(9,9);path.lineTo(9,4);}
     else{path.moveTo(4,9);path.lineTo(4,4);path.lineTo(9,4);}
     c.drawPath(path,p);c.restore();
    }
    break;
   case MENU:
    for(int y=6;y<=18;y+=6)c.drawLine(4,y,20,y,p);break;
   case GAME:
    path.moveTo(7,7);path.lineTo(17,7);path.quadTo(19.8f,7,20.7f,10);path.lineTo(22,15.4f);
    path.quadTo(22.5f,19,19.3f,18.2f);path.lineTo(16.5f,15.5f);path.lineTo(7.5f,15.5f);
    path.lineTo(4.7f,18.2f);path.quadTo(1.5f,19,2,15.4f);path.lineTo(3.3f,10);path.quadTo(4.2f,7,7,7);
    c.drawPath(path,p);c.drawLine(5.5f,11.8f,10.5f,11.8f,p);c.drawLine(8,9.3f,8,14.2f,p);
    p.setStyle(Paint.Style.FILL);c.drawCircle(15.7f,11,1,p);c.drawCircle(18.5f,13,1,p);break;
   case FILM:
    c.drawRoundRect(3,5,21,19,2,2,p);c.drawLine(7.5f,5.5f,7.5f,18.5f,p);c.drawLine(16.5f,5.5f,16.5f,18.5f,p);
    c.drawLine(3.5f,12,7.5f,12,p);c.drawLine(16.5f,12,20.5f,12,p);break;
   case PODCAST:
    c.drawRoundRect(9,3,15,14,3,3,p);c.drawArc(5.8f,5,18.2f,17.7f,0,180,false,p);
    c.drawLine(12,18,12,21,p);c.drawLine(8.5f,21,15.5f,21,p);break;
   case LIVE:
    c.drawArc(3,3,21,21,135,90,false,p);c.drawArc(3,3,21,21,-45,90,false,p);
    c.drawArc(6,6,18,18,140,80,false,p);c.drawArc(6,6,18,18,-40,80,false,p);
    p.setStyle(Paint.Style.FILL);c.drawCircle(12,12,1.7f,p);break;
   case HISTORY:
    c.drawArc(3,3,21,21,205,302,false,p);c.drawLine(3,6,3,11,p);c.drawLine(3,11,8,11,p);
    c.drawLine(12,7,12,12,p);c.drawLine(12,12,15.3f,14,p);break;
   case DOWNLOAD:
    c.drawLine(12,3.5f,12,15.1f,p);path.moveTo(7.6f,11);path.lineTo(12,15.5f);path.lineTo(16.4f,11);
    c.drawPath(path,p);c.drawLine(4.6f,20,19.4f,20,p);break;
   case AUDIO:
    path.moveTo(3,9);path.lineTo(7,9);path.lineTo(12,5);path.lineTo(12,19);
    path.lineTo(7,15);path.lineTo(3,15);path.close();c.drawPath(path,p);
    c.drawArc(10,8,18,16,-52,104,false,p);c.drawArc(7,4,23,20,-45,90,false,p);break;
   case SHARE:
    c.drawPath(shareArrow(),p);break;
   case LIKE:
    c.drawRoundRect(2.8f,10,7,21,1.1f,1.1f,p);
    path.moveTo(7,11.5f);path.lineTo(11.2f,4);
    path.quadTo(12.4f,2,14,3.7f);path.quadTo(15,5,14.3f,7.5f);path.lineTo(13.7f,10.2f);
    path.lineTo(19,10.2f);path.quadTo(21.6f,10.2f,21.1f,12.7f);path.lineTo(19.8f,18.4f);
    path.quadTo(19.2f,21,16.6f,21);path.lineTo(10,21);path.quadTo(8.1f,21,7,19.7f);c.drawPath(path,p);break;
   case COPY:
    c.drawRoundRect(8,3.5f,20.2f,17.2f,1.5f,1.5f,p);
    path.moveTo(4.2f,8);path.lineTo(4.2f,20);path.quadTo(4.2f,21.5f,5.8f,21.5f);path.lineTo(16,21.5f);c.drawPath(path,p);break;
   case PICTURE_IN_PICTURE:
    c.drawRoundRect(2.5f,5,21.5f,19,2,2,p);c.drawRoundRect(12,11.2f,18.5f,16,1,1,p);break;
   case HYPE:
    path.moveTo(12,3);path.lineTo(14.7f,8.7f);path.lineTo(21,9.6f);path.lineTo(16.5f,14);
    path.lineTo(17.6f,20.2f);path.lineTo(12,17.3f);path.lineTo(6.4f,20.2f);path.lineTo(7.5f,14);
    path.lineTo(3,9.6f);path.lineTo(9.3f,8.7f);path.close();c.drawPath(path,p);break;
   case FOLLOWS:
    c.drawRoundRect(3,8,21,20.5f,2.3f,2.3f,p);
    c.drawLine(6,4.5f,18,4.5f,p);c.drawLine(9,2,15,2,p);
    path.moveTo(10.2f,11.5f);path.lineTo(15.4f,14.2f);path.lineTo(10.2f,17);path.close();c.drawPath(path,p);break;
   case QUEUE:
    for(int y=6;y<=18;y+=6){c.drawLine(7,y,20,y,p);c.drawLine(3,y,3.5f,y,p);}break;
   default:
    path.moveTo(3.5f,6.2f);path.lineTo(9.2f,6.2f);path.lineTo(11.2f,8.3f);path.lineTo(20.5f,8.3f);
    path.quadTo(21.5f,8.3f,21.5f,9.3f);path.lineTo(21.5f,18.5f);path.quadTo(21.5f,20,20,20);
    path.lineTo(4,20);path.quadTo(2.5f,20,2.5f,18.5f);path.lineTo(2.5f,7.2f);path.quadTo(2.5f,6.2f,3.5f,6.2f);c.drawPath(path,p);
  }
  c.restoreToCount(saved);
 }
 static Path shareArrow(){
  Path path=new Path();
  path.moveTo(21.5f,10.7f);path.lineTo(13.6f,3.8f);path.lineTo(13.6f,7.8f);
  path.cubicTo(7.5f,8.2f,3.3f,12.1f,2.7f,20.1f);
  path.cubicTo(5.2f,15.9f,9.2f,14.4f,13.6f,14.2f);
  path.lineTo(13.6f,17.6f);path.close();return path;
 }
 @Override public void setAlpha(int alpha){p.setAlpha(alpha);invalidateSelf();}
 @Override public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);invalidateSelf();}
 @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}

