package com.fvision.camera.view.customview;
import android.content.Context;
import android.util.AttributeSet;
import android.view.*;
import android.widget.*;
public class IconView extends FrameLayout {
 public IconView(Context c, AttributeSet attrs) {
   super(c,attrs);
   String ns="http://schemas.android.com/apk/res-auto";
   int b=attrs.getAttributeResourceValue(ns,"bg_nor",0), t=attrs.getAttributeResourceValue(ns,"icon_name",0);
   LayoutInflater.from(c).inflate(0x7f070010,this,true);
   findViewById(0x7f060041).setBackgroundResource(b);
   ((TextView)findViewById(0x7f060043)).setText(t);
 }
}