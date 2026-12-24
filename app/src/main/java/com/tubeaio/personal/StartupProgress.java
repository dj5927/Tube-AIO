package com.tubeaio.personal;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A thin, determinate startup indicator; completion is controlled by the startup gate. */
final class StartupProgress extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private float fraction;
 StartupProgress(Context context){super(context);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
 void fraction(float value){fraction=Math.max(0,Math.min(1,value));invalidate();}
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);
  float w=getWidth(),h=getHeight(),r=h/2;
  paint.setColor(0x55ffffff);c.drawRoundRect(0,0,w,h,r,r,paint);
  if(fraction>0){paint.setColor(0xffeeeeee);c.drawRoundRect(0,0,w*fraction,h,r,r,paint);}
 }
}
