package com.fvision.camera.export;

import android.os.SystemClock;
import android.util.Log;
import com.huiying.cameramjpeg.UvcCamera;
import com.fvision.camera.manager.CmdManager;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Read the selected recording's MJPEG and PCM playback on endpoint cameras. */
public final class PlaybackCopy {
    private static final String TAG = "DashcamExport";
    private static native int receive(long handle, int stream, ByteBuffer dst, int length);

    private static native boolean selectCameraLayout(int base);

    private static boolean frameHeader(ByteBuffer b) {
        int size = b.getInt(12), audio = b.getInt(20);
        return b.getShort(0) != 0 && size > 0 && size <= 0x4b000 &&
               (audio == 0 || audio == 8192);
    }

    public static boolean checkEndpoint(UvcCamera camera) {
        long h = camera.playbackHandle();
        if (h == 0) return false;
        try {
            System.loadLibrary("dashread");
            ByteBuffer b = buffer(512);
            // Give the OEM layout probe time to finish after a USB timeout.
            for (int i=0; i<4; i++) {
                if (camera.playbackHandle() != h) return false;
                if (receive(h,0,b,512)==512 && frameHeader(b)) {
                    Log.i(TAG,"Camera header OK, flags=" + Integer.toHexString(b.getShort(0)&65535));
                    return true;
                }
                SystemClock.sleep(150);
            }
            // Only switch to an OEM layout with the board signature and advancing frames.
            for (int stream : new int[]{4,3}) {
                int base = stream==4 ? 0x380 : 0x300;
                int previous = 0;
                for (int n=0; n<6; n++) {
                    if (camera.playbackHandle() != h) return false;
                    if (receive(h,stream,b,512)!=512 || !frameHeader(b) || (b.get(52)&255)!=0xe9) break;
                    int sequence = b.getInt(16);
                    if (n>0 && sequence!=previous) {
                        if (camera.playbackHandle() != h || !selectCameraLayout(base)) return false;
                        SystemClock.sleep(80);
                        if (camera.playbackHandle() != h || receive(h,0,b,512)!=512 ||
                                !frameHeader(b) || (b.get(52)&255)!=0xe9) return false;
                        Log.i(TAG,"Recovered camera layout " + Integer.toHexString(base)
                            + " flags=" + Integer.toHexString(b.getShort(0)&65535)
                            + " video=" + b.getInt(12) + " seq=" + previous + "/" + sequence);
                        return true;
                    }
                    previous = sequence;
                    SystemClock.sleep(120);
                }
            }
            Log.i(TAG,"No valid camera header. Commands disabled");
            return false;
        } catch (LinkageError | RuntimeException ex) {
            Log.w(TAG,"Playback header unavailable",ex);
            return false;
        }
    }
    private final UvcCamera camera;
    private final CmdManager cmd;
    private final DashcamExport job;
    private final long handle;
    private final ByteBuffer header = buffer(512), audio = buffer(8192), video = buffer(0x4b200);
    private final byte[] bytes = new byte[0x4b200];

    PlaybackCopy(UvcCamera camera, DashcamExport job) throws IOException {
        this.camera = camera;
        this.job = job;
        this.cmd = CmdManager.getInstance();
        this.handle = camera.playbackHandle();
        if (handle == 0) throw new IOException("Playback transfer is unavailable");
        try { System.loadLibrary("dashread"); }
        catch (LinkageError e) { throw new IOException("Cannot load playback reader", e); }
    }

    private static ByteBuffer buffer(int size) {
        return ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private void read(int stream, ByteBuffer dst, int n) throws IOException {
        if (job.cancelled()) throw new IOException("Cancelled");
        if (!camera.isInit() || camera.playbackHandle() != handle) throw new IOException("Camera disconnected");
        dst.clear();
        int got = receive(handle, stream, dst, n);
        if (got != n) throw new IOException("Camera stream " + stream + " returned " + got + " of " + n);
    }

    File save(File directory, String name) throws IOException {
        if (!name.matches("(?i)(MOV|LOK)[0-9]+\\.avi")) throw new IOException("Invalid video filename");
        File dest = new File(directory, name);
        for (int n=2; dest.exists() && n<=1000; n++)
            dest = new File(directory, name.substring(0,name.length()-4) + " (" + n + ").avi");
        if (dest.exists()) throw new IOException("Too many saved copies");
        File temp = File.createTempFile(".dashcam-", ".part", directory);
        try {
            try (AviWriter out = new AviWriter(temp)) {
                capture(out, name);
            }
            job.update(100);
            RecordingTransfer.verify(temp);
            if (job.cancelled() || dest.exists() || !temp.renameTo(dest)) throw new IOException("Could not publish recording");
            return dest;
        } finally {
            if (temp.exists()) temp.delete();
        }
    }

    private void capture(AviWriter out, String name) throws IOException {
        read(0,header,512);
        int flags = header.getShort(0) & 65535;
        Log.i(TAG,"Playback request " + name + " state=" + Integer.toHexString(flags)
                + " items=" + (header.getShort(8)&65535));
        if ((flags & 0xc200) != 0x8200) throw new IOException("Return to the recording list");
        if ((flags & 4096) != 0) cmd.pausePlayBackFile();
        if (!cmd.setPlayBackFile(name)) throw new IOException("Cannot select recording");
        try {
            if (!cmd.playPlayBackFile()) throw new IOException("Cannot start playback");
            long start = SystemClock.elapsedRealtime(), first = 0, last = start;
            int duration = 0, current = 0, lastFrame = -1, lastAudio = -1, skipped = 0;
            int lastProgress = -1, logged = -1, invalid = 0, loops = 0;
            while (true) {
                read(0,header,512);
                long now = SystemClock.elapsedRealtime();
                flags = header.getShort(0) & 65535;
                int total = header.getShort(2) & 65535, t = header.getShort(4) & 65535;
                int len = header.getInt(12), seq = header.getInt(16);
                int audioSize = header.getInt(20), audioSeq = header.getInt(24);
                boolean playing = (flags & 4096) != 0;
                if (loops++ < 4 || (t != logged && (t < 3 || t % 10 == 0 || t+1 >= total))) {
                    Log.i(TAG, "State " + Integer.toHexString(flags) + " t=" + t + "/" + total
                        + " jpeg=" + len + ":" + seq + " audio=" + audioSize + ":" + audioSeq
                        + " frames=" + out.frames + " pcm=" + out.audioBytes);
                    logged=t;
                }
                if ((flags & 0xc200) != 0x8200) throw new IOException("Playback mode interrupted");
                if (first == 0) {
                    if (now-start > 8000) throw new IOException("Playback did not start");
                    if (!playing || total == 0 || total > 3600 || t > 2) {
                        SystemClock.sleep(20);
                        continue;
                    }
                    first=last=now;
                    duration=total;
                } else if (!playing || t+1 < current || total != duration) {
                    if (current + 2 < duration || now-first < Math.max(250, (duration-3)*1000L))
                        throw new IOException("Playback stopped early at " + current + " of " + duration);
                    break;
                }
                if (now-first > (duration+10)*1000L || now-last > 4500)
                    throw new IOException("Camera stopped sending video");
                current=t;
                if (audioSize == 8192 && audioSeq != lastAudio) {
                    read(1,audio,8192);
                    audio.get(bytes,0,8184);
                    out.audio(bytes,8184);
                    lastAudio=audioSeq;
                }
                if (seq == lastFrame || len < 16 || len > 0x4b000) {
                    SystemClock.sleep(5);
                    continue;
                }
                if (lastFrame >= 0 && seq > lastFrame+1) skipped += seq-lastFrame-1;
                lastFrame=seq;
                int count=(len & ~511) + 512;
                read(2,video,count);
                video.get(bytes,0,count);
                if (!out.video(bytes,count)) {
                    if (++invalid <= 3) Log.w(TAG,String.format("Invalid frame %d first %02x%02x%02x%02x",len,bytes[0],bytes[1],bytes[2],bytes[3]));
                    continue;
                }
                last=now;
                int progress = Math.min(99,t*100/duration);
                if (progress!=lastProgress) {
                    lastProgress=progress;
                    job.update(progress);
                }
            }
            int ms = (int)(SystemClock.elapsedRealtime()-first);
            Log.i(TAG,"Playback ended at "+current+"/"+duration+" s, elapsed="+ms+" ms frames="+out.frames+
                " gaps="+skipped+" invalid="+invalid+" audio="+out.audioBytes);
            if (out.frames < Math.max(2,duration*2)) throw new IOException("Too few video frames");
            out.finish(ms);
        } finally {
            if (camera.isInit() && camera.playbackHandle() == handle) cmd.pausePlayBackFile();
        }
    }
}
