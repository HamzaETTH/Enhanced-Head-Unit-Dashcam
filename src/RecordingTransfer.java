package com.fvision.camera.export;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Whole-file transfer; the transport is supplied by the OEM camera adapter. */
final class RecordingTransfer {
    private static final int CHUNK = 8192;

    interface Source {
        int open(String name);
        byte[] read(int chunkIndex, int requested);
        boolean close(boolean complete);
    }

    interface Progress {
        void update(int percent) throws IOException;
    }

    static File save(File directory, String name, Source source, Progress progress)
            throws IOException {
        return save(directory, name, source, progress, false);
    }

    static File save(File directory, String name, Source source, Progress progress, boolean keepBoth)
            throws IOException {
        // The camera file list supplies MOVxxxx.avi / LOKxxxx.avi as a basename.
        if (name == null || !name.matches("(?i)(MOV|LOK)[0-9]+\\.avi")) {
            throw new IOException("Not a supported dashcam video");
        }
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Can't create the video folder; check storage access");
        }
        File destination = new File(directory, name);
        if (keepBoth) {
            for (int i = 2; destination.exists() && i <= 1000; i++) {
                destination = new File(directory, name.substring(0, name.length() - 4) + " (" + i + ").avi");
            }
        }
        if (destination.exists()) {
            throw new IOException("A recording with this name is already saved");
        }

        File staging = File.createTempFile(".dashcam-", ".part", directory);
        boolean opened = false;
        try {
            int expected = source.open(name);
            if (expected <= 0) {
                throw new IOException("Camera couldn't open the selected recording (" + expected + ")");
            }
            opened = true;
            if (expected < 12) {
                throw new IOException("Camera reported an incomplete AVI");
            }
            int echo = name.charAt(0) | (name.charAt(1) << 8) | (name.charAt(2) << 16) | (name.charAt(3) << 24);
            if (expected == echo) {
                throw new IOException("No size response from the camera");
            }
            long available = directory.getUsableSpace();
            if (available > 0 && available < expected + 1048576L) {
                throw new IOException("Not enough storage for this video");
            }
            try (FileOutputStream out = new FileOutputStream(staging)) {
                int written = 0;
                int lastPercent = 0;
                for (int chunk = 0; written < expected; chunk++) {
                    int requested = Math.min(CHUNK, expected - written);
                    byte[] data = source.read(chunk, requested);
                    if (data == null || data.length != requested) {
                        throw new IOException("Camera read failed at " + written + " of " + expected + " bytes");
                    }
                    if (chunk == 0 && !isAvi(data)) {
                        throw new IOException("Camera returned data that is not an AVI");
                    }
                    out.write(data);
                    written += data.length;
                    int percent = (int) ((100L * written) / expected);
                    if (percent < 100 && percent > lastPercent) {
                        progress.update(percent);
                        lastPercent = percent;
                    }
                }
            }
            if (staging.length() != expected) {
                throw new IOException("Saved size doesn't match the camera's reported size");
            }
            progress.update(100);
            verify(staging);
            // The OEM uses different finish commands for the success and abort paths.
            opened = false;
            if (!source.close(true)) {
                throw new IOException("Camera could not finish the transfer");
            }
            if (destination.exists() || !staging.renameTo(destination)) {
                throw new IOException("Can't save the final AVI; no existing recording was replaced");
            }
            return destination;
        } finally {
            try {
                if (opened) {
                    source.close(false);
                }
            } finally {
                // Never publish a failed file under the .avi name.
                if (staging.exists()) {
                    staging.delete();
                }
            }
        }
    }

    private static boolean isAvi(byte[] data) {
        return data.length >= 12 && data[0] == 'R' && data[1] == 'I'
                && data[2] == 'F' && data[3] == 'F' && data[8] == 'A'
                && data[9] == 'V' && data[10] == 'I' && data[11] == ' ';
    }

    // Inspect the RIFF structure without decoding a recording into memory.
    // The JNI wrapper can claim a full read even when its output is zero-filled.
    static void verify(File file) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            long length = in.length();
            byte[] header = new byte[12];
            byte[] block = new byte[64 * 1024];
            int frames = 0;
            long declared = 0;
            long pos = 0;
            while (pos + 12 <= length) {
                in.seek(pos);
                in.readFully(header);
                if (pos == 0 ? !isAvi(header) : !tag(header, 0, "RIFF") || !tag(header, 8, "AVIX")) {
                    if (pos > 0 && length - pos < CHUNK && padding(in, pos, length)) break;
                    throw new IOException("Invalid recording header at " + pos);
                }
                long end = pos + 8 + uint(header, 4);
                if (end > length || end < pos + 12) throw new IOException("Truncated recording");
                long cursor = pos + 12;
                while (cursor + 8 <= end) {
                    in.seek(cursor);
                    in.readFully(header, 0, 8);
                    long size = uint(header, 4);
                    long data = cursor + 8;
                    if (data + size > end) throw new IOException("Truncated AVI section at " + cursor);
                    if (tag(header, 0, "LIST") && size >= 4) {
                        in.readFully(header, 8, 4);
                        if (tag(header, 8, "movi")) {
                            frames += videoFrames(in, data + 4, data + size, false, block);
                        } else if (tag(header, 8, "hdrl") && size >= 32) {
                            in.readFully(header, 0, 8);
                            if (tag(header, 0, "avih") && uint(header, 4) >= 20) {
                                in.seek(data + 28);
                                in.readFully(header, 0, 4);
                                declared = uint(header, 0);
                            }
                        }
                    } else if (uint(header, 0) == 0) {
                        if (end - cursor < CHUNK && padding(in, cursor, end)) break;
                        throw new IOException("Missing AVI data at " + cursor);
                    }
                    cursor = data + size + (size & 1);
                }
                pos = end + (end & 1);
            }
            if (frames == 0 || (declared > 0 && frames < declared)) {
                throw new IOException("Incomplete video (" + frames + " of " + declared + " frames)");
            }
        }
    }

    private static int videoFrames(RandomAccessFile in, long pos, long end, boolean nested,
                                   byte[] block) throws IOException {
        int count = 0;
        while (pos + 8 <= end) {
            in.seek(pos);
            in.readFully(block, 0, 8);
            long size = uint(block, 4);
            long data = pos + 8;
            if (data + size > end) throw new IOException("Truncated frame at " + pos);
            if (uint(block, 0) == 0) {
                if (end - pos < CHUNK && padding(in, pos, end)) break;
                throw new IOException("Missing video data at " + pos);
            }
            if (tag(block, 0, "LIST") && !nested && size >= 4) {
                in.readFully(block, 8, 4);
                if (tag(block, 8, "rec ")) count += videoFrames(in, data + 4, data + size, true, block);
            } else if ((tag(block, 2, "dc") || tag(block, 2, "db")) && size > 0) {
                // Silence and JUNK alignment are legal. Only inspect the video payload.
                boolean compressed = block[3] == 'c';
                int zeros = 0;
                boolean hasData = false;
                for (long left = size; left > 0;) {
                    int n = (int) Math.min(left, block.length);
                    in.readFully(block, 0, n);
                    // A CHUNK-long zero run must fill a slice or cross its edge.
                    // Carry the trailing zeros across slices and reads within this frame.
                    for (int start = 0; start < n; start += CHUNK) {
                        int limit = Math.min(start + CHUNK, n);
                        int first = start;
                        while (first < limit && block[first] == 0) first++;
                        if (compressed && zeros + (first - start) >= CHUNK) {
                            throw new IOException("Empty camera block in video at " + pos);
                        }
                        if (first == limit) continue;
                        hasData = true;
                        if (!compressed) continue;
                        int last = limit - 1;
                        while (last > first && block[last] == 0) last--;
                        zeros = limit - 1 - last;
                    }
                    left -= n;
                }
                if (!hasData) throw new IOException("Empty frame at " + pos);
                count++;
            }
            pos = data + size + (size & 1);
        }
        return count;
    }

    private static boolean padding(RandomAccessFile in, long pos, long end) throws IOException {
        in.seek(pos);
        while (pos++ < end) if (in.read() != 0) return false;
        return true;
    }

    private static long uint(byte[] block, int offset) {
        return (block[offset] & 255L) | ((block[offset + 1] & 255L) << 8)
                | ((block[offset + 2] & 255L) << 16) | ((block[offset + 3] & 255L) << 24);
    }

    private static boolean tag(byte[] block, int offset, String value) {
        for (int i = 0; i < value.length(); i++) if (block[offset + i] != value.charAt(i)) return false;
        return true;
    }
}
