package com.fvision.camera.export;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class RecordingTransferTest {
    private static final String MOV = "MOV0001.avi";
    private static int checks;

    public static void main(String[] args) throws Exception {
        Path root = new File(args[0]).toPath();
        for (int size : new int[] {128, 8192, 8193, 8194, 8195, 65540}) {
            File dir = root.resolve("size-" + size).toFile();
            Fake source = new Fake(size);
            List<Integer> progress = new ArrayList<>();
            String name = size == 128 ? "LOK0002.avi" : MOV;
            File result = RecordingTransfer.save(dir, name, source, percent -> {
                check(!new File(dir, name).exists(), "unpublished while transferring");
                check(percent > 0 && percent <= 100, "progress within range");
                check(progress.isEmpty() || percent > progress.get(progress.size() - 1), "monotonic progress");
                progress.add(percent);
            });
            check(Arrays.equals(source.data, Files.readAllBytes(result.toPath())), "exact AVI bytes");
            check(source.name.equals(name), "open the selected filename");
            check(source.closed.equals(Arrays.asList(true)), "one success close");
            checkOnly(dir, name);
            reject(() -> RecordingTransfer.save(dir, name, source, n -> {}), "already saved");
            check(source.openCount == 1, "no second camera call for an existing result");
            check(Arrays.equals(source.data, Files.readAllBytes(result.toPath())), "no overwrite");
        }

        File bad = root.resolve("bad").toFile();
        Fake source = new Fake(9000);
        reject(() -> RecordingTransfer.save(bad, "../MOV0001.avi", source, n -> {}), "supported dashcam video");
        reject(() -> RecordingTransfer.save(bad, "PHO0001.jpg", source, n -> {}), "supported dashcam video");
        check(!bad.exists() && source.openCount == 0, "bad names don't touch storage or camera");

        File obstruction = Files.createFile(root.resolve("not-a-folder")).toFile();
        reject(() -> RecordingTransfer.save(obstruction, MOV, source, n -> {}), "video folder");
        check(source.openCount == 0, "bad path doesn't open the camera");

        Fake noOpen = new Fake(9000);
        noOpen.openError = true;
        reject(() -> RecordingTransfer.save(bad, MOV, noOpen, n -> {}), "couldn't open");
        check(noOpen.closed.isEmpty(), "failed open not closed");
        checkOnly(bad);

        Fake zeros = new Fake(32768);
        Arrays.fill(zeros.data, 8192, 16384, (byte) 0);
        reject(() -> RecordingTransfer.save(bad, MOV, zeros, n -> {}), "Empty camera block");
        check(zeros.closed.equals(Arrays.asList(false)), "midstream zero block aborts");
        checkOnly(bad);

        checkVideoBlocks(root.resolve("blocks.avi"));

        Fake echo = new Fake(128) {
            @Override public int open(String name) { return 0x30564f4d; }
        };
        reject(() -> RecordingTransfer.save(bad, MOV, echo, n -> {}), "No size response");
        check(zeros.offset > 0 && echo.offset == 0, "reject echoed filename before reads");
        checkOnly(bad);

        Fake truncated = new Fake(16384);
        truncated.data[4] = (byte) 255;
        reject(() -> RecordingTransfer.save(bad, MOV, truncated, n -> {}), "Truncated recording");
        checkOnly(bad);

        Fake invalid = new Fake(9000);
        invalid.data[0] = 'X';
        reject(() -> RecordingTransfer.save(bad, MOV, invalid, n -> {}), "not an AVI");
        check(invalid.closed.equals(Arrays.asList(false)), "invalid AVI aborts");
        checkOnly(bad);

        Fake shortRead = new Fake(9000);
        shortRead.badChunk = 1;
        reject(() -> RecordingTransfer.save(bad, MOV, shortRead, n -> {}), "read failed at 8192");
        check(shortRead.closed.equals(Arrays.asList(false)), "read error after one chunk aborts");
        checkOnly(bad);

        Fake failedClose = new Fake(9000);
        failedClose.closeError = true;
        reject(() -> RecordingTransfer.save(bad, MOV, failedClose, n -> {}), "finish the transfer");
        check(failedClose.closed.equals(Arrays.asList(true)), "one finish attempt");
        checkOnly(bad);

        // Even a late destination collision must not overwrite existing data.
        Fake collision = new Fake(9000) {
            @Override public boolean close(boolean complete) {
                try {
                    Files.write(bad.toPath().resolve(MOV), new byte[] {42});
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
                return super.close(complete);
            }
        };
        reject(() -> RecordingTransfer.save(bad, MOV, collision, n -> {}), "final AVI");
        checkOnly(bad, MOV);
        check(Arrays.equals(new byte[] {42}, Files.readAllBytes(bad.toPath().resolve(MOV))), "late collision not overwritten");

        Fake second = new Fake(16384);
        File copy = RecordingTransfer.save(bad, MOV, second, n -> {}, true);
        check(copy.getName().equals("MOV0001 (2).avi"), "collision gets its own filename");
        check(second.name.equals(MOV), "camera still receives original filename");
        check(Arrays.equals(new byte[] {42}, Files.readAllBytes(bad.toPath().resolve(MOV))), "old file intact");

        if (args.length > 1) {
            byte[] avi = Files.readAllBytes(new File(args[1]).toPath());
            Fake fixture = new Fake(avi);
            File result = RecordingTransfer.save(root.resolve("fixture").toFile(), MOV, fixture, n -> {});
            check(Arrays.equals(avi, Files.readAllBytes(result.toPath())), "real AVI fixture preserved byte for byte");
            check(fixture.closed.equals(Arrays.asList(true)), "real AVI fixture finished");
        }
        System.out.println("Recording transfer: " + checks + " checks passed with a mock camera");
    }

    private static void checkVideoBlocks(Path path) throws IOException {
        // One compressed frame begins at byte 32. Check aligned runs, runs spanning
        // two reads, and runs ending in the final short slice.
        for (int start : new int[] {0, 1, 4096, 8192, 65535, 65536, 65537}) {
            byte[] avi = new Fake(32 + start + 8192).data;
            Arrays.fill(avi, 32, avi.length, (byte) 1);
            Arrays.fill(avi, 32 + start, avi.length - 1, (byte) 0);
            Files.write(path, avi);
            RecordingTransfer.verify(path.toFile()); // 8191 zeros are legal
            avi[avi.length - 1] = 0;
            Files.write(path, avi);
            reject(() -> RecordingTransfer.verify(path.toFile()), "Empty camera block");
        }
        byte[] raw = new Fake(32 + 65537).data;
        raw[27] = 'b'; // uncompressed 00db may contain long black regions
        Arrays.fill(raw, 32, raw.length, (byte) 0);
        Files.write(path, raw);
        reject(() -> RecordingTransfer.verify(path.toFile()), "Empty frame");
        raw[raw.length - 1] = 1;
        Files.write(path, raw);
        RecordingTransfer.verify(path.toFile());
    }

    private static void checkOnly(File dir, String... names) {
        check(Arrays.equals(names, dir.list()), "expected only " + Arrays.toString(names));
    }

    private static void reject(Action action, String message) {
        try {
            action.run();
            throw new AssertionError("expected failure: " + message);
        } catch (IOException e) {
            check(e.getMessage().contains(message), e.getMessage());
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private interface Action {
        void run() throws IOException;
    }

    private static class Fake implements RecordingTransfer.Source {
        final byte[] data;
        final List<Boolean> closed = new ArrayList<>();
        boolean openError;
        boolean closeError;
        int badChunk = -1;
        int openCount;
        int offset;
        int nextChunk;
        String name;

        Fake(int length) {
            data = new byte[length];
            for (int i = 0; i < length; i++) data[i] = (byte) i;
            data[0] = 'R'; data[1] = 'I'; data[2] = 'F'; data[3] = 'F';
            data[8] = 'A'; data[9] = 'V'; data[10] = 'I'; data[11] = ' ';
            java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            b.putInt(4, length - 8);
            b.position(12);
            b.putInt(0x5453494c).putInt(length - 20).putInt(0x69766f6d);
            b.putInt(0x63643030).putInt(length - 32);
        }

        Fake(byte[] data) {
            this.data = data;
        }

        @Override public int open(String selected) {
            openCount++;
            name = selected;
            return openError ? -2 : data.length;
        }

        @Override public byte[] read(int chunkIndex, int requested) {
            check(chunkIndex == nextChunk++, "monotonic chunk index");
            check(requested == Math.min(8192, data.length - offset), "correct final chunk length");
            byte[] chunk = Arrays.copyOfRange(data, offset, offset + requested);
            offset += requested;
            return chunkIndex == badChunk ? Arrays.copyOf(chunk, requested - 1) : chunk;
        }

        @Override public boolean close(boolean complete) {
            closed.add(complete);
            if (complete) check(offset == data.length, "only finish after all bytes");
            return !closeError;
        }
    }
}
