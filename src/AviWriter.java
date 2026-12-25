package com.fvision.camera.export;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Seekable MJPEG/PCM AVI. JPEG payloads pass through without recompression. */
final class AviWriter implements Closeable {
    private static final int HEADER = 512, MOVI = HEADER - 4;
    private final RandomAccessFile out;
    private final ByteArrayOutputStream index = new ByteArrayOutputStream();
    private final ByteBuffer entry = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
    private int width, height, maxVideo;
    int frames, audioBytes;

    AviWriter(File file) throws IOException {
        out = new RandomAccessFile(file, "rw");
        out.seek(HEADER);
    }

    private void chunk(int id, byte[] data, int offset, int size) throws IOException {
        long pos = out.getFilePointer();
        if (pos + size + index.size() > 0x7ff00000L) throw new IOException("Recording exceeds AVI size limit");
        entry.clear();
        entry.putInt(id).putInt(0x10).putInt((int)pos - MOVI).putInt(size);
        index.write(entry.array());
        put(id);
        put(size);
        out.write(data, offset, size);
        if ((size & 1) != 0) out.write(0);
    }

    boolean video(byte[] jpeg, int bytes) throws IOException {
        int start = 0;
        while (start + 2 < bytes && start < 64 &&
                !(jpeg[start] == (byte)255 && jpeg[start+1] == (byte)216)) start++;
        if (start >= 64) return false;
        while (bytes > start + 4 && !(jpeg[bytes-2] == (byte)255 && jpeg[bytes-1] == (byte)217)) bytes--;
        if (bytes <= start + 4) return false;
        int w = 0, h = 0;
        for (int pos = start + 2; pos + 9 < bytes && jpeg[pos] == (byte)255;) {
            int marker = jpeg[pos+1] & 255;
            if (marker == 255) { pos++; continue; }
            if (marker == 192 || marker == 193 || marker == 194) {
                h = be16(jpeg,pos+5); w = be16(jpeg,pos+7); break;
            }
            int size = be16(jpeg,pos+2);
            if (size < 2) return false;
            pos += 2 + size;
        }
        if (w == 0 || h == 0 || w > 8192 || h > 8192) return false;
        if (frames > 0 && (w != width || h != height)) throw new IOException("Video resolution changed");
        width = w; height = h;
        chunk(0x63643030, jpeg, start, bytes-start);
        frames++;
        maxVideo = Math.max(maxVideo, bytes-start);
        return true;
    }

    private static int be16(byte[] b, int p) { return ((b[p] & 255) << 8) | (b[p+1] & 255); }

    void audio(byte[] pcm, int bytes) throws IOException {
        chunk(0x62773130, pcm, 0, bytes);
        audioBytes += bytes;
    }

    private void put(int value) throws IOException { out.writeInt(Integer.reverseBytes(value)); }
    private void word(int value) throws IOException { out.writeShort(Short.reverseBytes((short)value)); }
    private void tag(String s) throws IOException { out.writeBytes(s); }

    private void stream(boolean video, int ms) throws IOException {
        tag("LIST"); put(video ? 116 : 92); tag("strlstrh"); put(56);
        tag(video ? "vidsMJPG" : "auds"); if (!video) put(0);
        put(0); put(0); put(0);
        put(video ? ms : 2); put(video ? frames * 1000 : 32000); put(0);
        put(video ? frames : audioBytes / 2); put(video ? maxVideo : 8184); put(-1);
        put(video ? 0 : 2); put(0); word(video ? width : 0); word(video ? height : 0);
        tag("strf"); put(video ? 40 : 16);
        if (video) {
            put(40); put(width); put(height); word(1); word(24); tag("MJPG");
            put(width*height*3); put(0); put(0); put(0); put(0);
        } else {
            word(1); word(1); put(16000); put(32000); word(2); word(16);
        }
    }

    void finish(int milliseconds) throws IOException {
        if (frames < 2 || milliseconds < 100) throw new IOException("Missing playback frames");
        int end = (int)out.getFilePointer();
        tag("idx1"); put(index.size()); out.write(index.toByteArray());
        out.seek(0);
        tag("RIFF"); put((int)out.length()-8); tag("AVI LIST");
        put(4+64+124+(audioBytes>0 ? 100 : 0)); tag("hdrlavih"); put(56);
        put((int)(milliseconds*1000L/frames)); put((int)(end*1000L/milliseconds)); put(0); put(0x110);
        put(frames); put(0); put(audioBytes > 0 ? 2 : 1); put(maxVideo);
        put(width); put(height); put(0); put(0); put(0); put(0);
        stream(true, milliseconds);
        if (audioBytes > 0) stream(false, milliseconds);
        int remaining = HEADER - 12 - (int)out.getFilePointer();
        tag("JUNK"); put(remaining-8); out.write(new byte[remaining-8]);
        tag("LIST"); put(end - MOVI); tag("movi");
        if (out.getFilePointer() != HEADER) throw new IOException("AVI header mismatch");
    }

    @Override public void close() throws IOException { out.close(); }
}
