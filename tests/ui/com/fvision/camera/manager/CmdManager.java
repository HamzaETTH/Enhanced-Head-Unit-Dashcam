package com.fvision.camera.manager;
import com.fvision.camera.bean.DataPaket;
public class CmdManager {
    public static boolean locked;
    public static int locks;
    public boolean isSupportBackPlayLock(){return true;}
    public boolean lockBackPlay(String file){locks++;return locked=file.equals("MOV01875.avi");}
    public com.fvision.camera.bean.CameraStateBean getCurrentState() {return new com.fvision.camera.bean.CameraStateBean();}
    public int getFiles(byte[] dest) {
      int[] words={1875|(locked?0x1000:0x8000), (46<<9)|(12<<5)|25, (16<<11)|(55<<5)|5};
      for(int i=0;i<3;i++){dest[i*2]=(byte)words[i];dest[i*2+1]=(byte)(words[i]>>8);}
      return 6;
    }
    public static final CmdManager SINGLETON = new CmdManager();
    public static CmdManager getInstance(){ return SINGLETON; }
    public static byte[] data;
    public static volatile int result;
    public static boolean waitForCancel;
    public static volatile boolean entered;
    public boolean setPlayBackFile(String name) { return false; }
    public boolean playPlayBackFile() { return false; }
    public boolean pausePlayBackFile() { return false; }
    public int openReadFile(int index,String name){return data.length;}
    public DataPaket getFileData(int chunk,int requested){
        entered=true;
        if (waitForCancel) try{Thread.sleep(400);}catch(Exception e){}
        DataPaket d = new DataPaket();
        d.length=requested;
        d.data=java.util.Arrays.copyOfRange(data,chunk*8192,chunk*8192+requested);
        return d;
    }
    public boolean closeDownloadFile(){result=1;return true;}
    public boolean closeReadFile(){result=-1;return true;}
}