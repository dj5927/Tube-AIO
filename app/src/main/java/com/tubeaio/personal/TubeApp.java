package com.tubeaio.personal;

import android.app.Application;

public final class TubeApp extends Application {
 @Override public void onCreate(){
  super.onCreate();
  UiText.init(this);
  VideoCapabilities.init(this);
 }
}
