package com.huiying.cameramjpeg;
public class UvcCamera {
    public static final UvcCamera SINGLETON = new UvcCamera();
    public static UvcCamera getInstance() {return SINGLETON;}
    public long playbackHandle() { return 0; }
    public boolean isInit(){return true;}
    public static boolean preview=true;
    public void stopPreview(){preview=false;}
    public void startPreview(){preview=true;}
}