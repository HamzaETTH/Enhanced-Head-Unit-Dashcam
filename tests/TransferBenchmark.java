package com.fvision.camera.export;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;

/** Desktop timing only. Use a short synthetic AVI that fits comfortably in memory. */
final class TransferBenchmark implements RecordingTransfer.Source {
    private final byte[] clip;
    private int offset;
    private long verifying, verified;

    private TransferBenchmark(byte[] clip) { this.clip = clip; }

    public int open(String name) { offset = 0; return clip.length; }

    public byte[] read(int index, int count) {
        int start = offset;
        offset += count;
        return Arrays.copyOfRange(clip, start, offset);
    }

    public boolean close(boolean complete) {
        verified = System.nanoTime();
        return complete && offset == clip.length;
    }

    private void run(Path dir, int iteration) throws Exception {
        verifying = verified = 0;
        long start = System.nanoTime();
        File saved = RecordingTransfer.save(dir.toFile(), "MOV0001.avi", this, percent -> {
            if (percent == 100) verifying = System.nanoTime();
        });
        long end = System.nanoTime();
        try {
            if (verifying == 0 || verified < verifying ||
                    !Arrays.equals(clip, Files.readAllBytes(saved.toPath()))) {
                throw new AssertionError("Transfer did not preserve the clip");
            }
            System.out.printf(Locale.ROOT, "%d,%.3f,%.3f%n", iteration,
                    (verified - verifying) / 1e6, (end - start) / 1e6);
        } finally {
            Files.delete(saved.toPath());
        }
    }

    public static void main(String[] args) throws Exception {
        Path fixture = Paths.get(args[0]).toAbsolutePath();
        TransferBenchmark test = new TransferBenchmark(Files.readAllBytes(fixture));
        Path dir = Files.createTempDirectory(fixture.getParent(), "avi-benchmark-");
        try {
            System.out.println("iteration,verify_ms,save_ms");
            for (int i = -2; i <= 9; i++) test.run(dir, i);
        } finally {
            Files.delete(dir);
        }
    }
}
