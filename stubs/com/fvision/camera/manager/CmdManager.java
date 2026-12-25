package com.fvision.camera.manager;
import com.fvision.camera.bean.DataPaket;
public class CmdManager {
    public boolean isSupportBackPlayLock() { throw new UnsupportedOperationException(); }
    public boolean lockBackPlay(String file) { throw new UnsupportedOperationException(); }
    public com.fvision.camera.bean.CameraStateBean getCurrentState() { throw new UnsupportedOperationException(); }
    public int getFiles(byte[] dest) { throw new UnsupportedOperationException(); }
    public static CmdManager getInstance() { throw new UnsupportedOperationException(); }
    public boolean setPlayBackFile(String name) { throw new UnsupportedOperationException(); }
    public boolean playPlayBackFile() { throw new UnsupportedOperationException(); }
    public boolean pausePlayBackFile() { throw new UnsupportedOperationException(); }
    public int openReadFile(int index, String name) { throw new UnsupportedOperationException(); }
    public DataPaket getFileData(int chunk, int requested) { throw new UnsupportedOperationException(); }
    public boolean closeDownloadFile() { throw new UnsupportedOperationException(); }
    public boolean closeReadFile() { throw new UnsupportedOperationException(); }
}
