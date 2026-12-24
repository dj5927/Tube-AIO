package com.tubeaio.personal;

import android.graphics.*;
import android.graphics.drawable.Drawable;

final class RailIcon extends Drawable {
 static final int HEART=0, COMMENT=1, MORE=2, SHARE=3;
 private final int kind;
 private final int color;
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 RailIcon(int kind){this(kind,Color.WHITE);}
 RailIcon(int kind,int color){this.kind=kind;this.color=color;}
 @Override public void draw(Canvas canvas){
  Rect b=getBounds();int save=canvas.save();
  canvas.translate(b.left,b.top);canvas.scale(b.width()/24f,b.height()/24f);
  paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
  paint.setColor(0x76000000);paint.setStrokeWidth(kind==COMMENT||kind==SHARE?3.6f:1.7f);
  canvas.save();canvas.translate(.14f,.7f);drawShape(canvas);canvas.restore();
  paint.setColor(color);paint.setStrokeWidth(1.8f);drawShape(canvas);
  canvas.restoreToCount(save);
 }
 private void drawShape(Canvas canvas){
  Path p=new Path();
  if(kind==HEART){
   p.moveTo(12,20.35f);p.cubicTo(10.4f,19.8f,2.4f,14.0f,2.4f,8.7f);
   p.cubicTo(2.4f,3.9f,8.4f,1.8f,12,6.1f);p.cubicTo(15.6f,1.8f,21.6f,3.9f,21.6f,8.7f);
   p.cubicTo(21.6f,14f,13.6f,19.8f,12,20.35f);p.close();
   paint.setStyle(Paint.Style.FILL);canvas.drawPath(p,paint);
  }else if(kind==COMMENT){
   p.moveTo(5,4);p.lineTo(19,4);p.quadTo(22,4,22,7);p.lineTo(22,15);
   p.quadTo(22,18,19,18);p.lineTo(11,18);p.lineTo(6.2f,21);p.lineTo(6.2f,18);p.lineTo(5,18);
   p.quadTo(2,18,2,15);p.lineTo(2,7);p.quadTo(2,4,5,4);p.close();
   paint.setStyle(Paint.Style.STROKE);canvas.drawPath(p,paint);
   canvas.drawLine(7,9,17,9,paint);canvas.drawLine(7,13,13,13,paint);
  }else if(kind==SHARE){
   paint.setStyle(Paint.Style.STROKE);canvas.drawPath(NavIcon.shareArrow(),paint);
  }else{
   paint.setStyle(Paint.Style.FILL);for(int x=5;x<=19;x+=7)canvas.drawCircle(x,12,1.7f,paint);
  }
 }
 @Override public void setAlpha(int alpha){}
 @Override public void setColorFilter(ColorFilter colorFilter){}
 @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
