package com.fvision.camera.export;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import com.fvision.camera.App;
import com.fvision.camera.bean.DataPaket;
import com.fvision.camera.manager.CmdManager;
import com.huiying.cameramjpeg.UvcCamera;
import java.io.File;
import java.io.IOException;
import v4.FileProvider;

/** All dialog state is confined to the main thread. No camera I/O runs there. */
public final class DashcamExport implements Runnable, RecordingTransfer.Progress {
    private static final String TAG = "DashcamExport";
    private static final String MIME = "video/x-msvideo";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static DashcamExport active;
    private static File pendingPlayer;

    private Activity host;
    private final Context app;
    private final String name;
    private final int fileIndex;
    private Dialog dialog;
    private volatile boolean cancelled;
    private volatile boolean working;
    private volatile boolean playback;

    boolean cancelled() { return cancelled; }

    private DashcamExport(Activity host, String name, int fileIndex) {
        this.host = host;
        this.app = host.getApplicationContext();
        this.name = name;
        this.fileIndex = fileIndex;
    }

    public static void start(Context context, String name, int fileIndex) {
        if (!(context instanceof Activity) || ((Activity) context).isFinishing()) return;
        if (active != null) {
            Toast.makeText(context, "A dashcam download is already running", Toast.LENGTH_SHORT).show();
            return;
        }
        DashcamExport job = new DashcamExport((Activity) context, name, fileIndex);
        active = job;
        try {
            job.begin();
        } catch (RuntimeException e) {
            job.dismiss();
            active = null;
            Log.w(TAG, "Could not start", e);
            Toast.makeText(context, "Could not start the download", Toast.LENGTH_LONG).show();
        }
    }

    public static void detach(Activity activity) {
        DashcamExport job = active;
        if (job == null || job.host != activity) return;
        job.cancelled = true;
        job.dismiss();
        job.host = null;
        if (!job.working) active = null;
    }

    private void dismiss() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    private void begin() {
        CameraPanel progress = new CameraPanel(host,"Downloading",name);
        dialog = progress;
        progress.setCancelable(false);
        progress.progress(0,"Opening the recording…");
        progress.cancel.setOnClickListener(v -> {
            cancelled = true;
            v.setEnabled(false);
            progress.detail.setText("Stopping after the current camera request…");
        });
        progress.show();
        working = true;
        new Thread(this, TAG).start();
    }

    @Override public void update(int percent) {
        if (percent % 10 == 0) Log.i(TAG, "Progress " + percent + "%");
        MAIN.post(() -> {
            if (!cancelled && working && dialog instanceof CameraPanel) {
                ((CameraPanel)dialog).progress(percent,percent >= 100 ? "Checking video frames…" :
                    playback ? "Saving from camera playback in real time" : "Saving to the VIDEO folder");
            }
        });
    }

    @Override public void run() {
        try {
            File file = transfer();
            try {
                MediaScannerConnection.scanFile(app, new String[] {file.getPath()}, new String[] {MIME}, null);
            } catch (RuntimeException e) {
                Log.w(TAG, "Media scan unavailable", e);
            }
            Log.i(TAG, "Saved " + file.getName() + " (" + file.length() + " bytes)");
            MAIN.post(() -> finish(file, null));
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Download failed", e);
            MAIN.post(() -> finish(null, e.getMessage()));
        }
    }

    private void finish(File file, String reason) {
        working = false;
        dismiss();
        if (host == null || host.isFinishing() || file == null) {
            active = null;
            String message = file != null ? "Saved " + file.getName() : cancelled ? "Download cancelled" :
                    "Download failed: " + (reason == null ? "camera or storage error" : reason);
            Toast.makeText(app, message, Toast.LENGTH_LONG).show();
            return;
        }
        CameraPanel saved = new CameraPanel(host,playback ? "Playback copy saved" : "Video saved",
                "uvccameramjpeg/VIDEO/" + file.getName());
        saved.cancel.setText("Done");
        saved.primary.setText("Open with…");
        saved.primary.setVisibility(View.VISIBLE);
        saved.primary.setOnClickListener(v -> {
            saved.dismiss();
            open(file);
        });
        saved.setOnDismissListener(d -> {
            if (active == this) active = null;
            dialog = null;
        });
        dialog = saved;
        saved.show();
    }

    private void open(File file) {
        if (host == null || host.isFinishing()) return;
        // PlaybackActivity keeps the camera in playback mode. Return through
        // MainPresenter.onResume so the OEM can resume recording first.
        pendingPlayer = file;
        MAIN.postDelayed(() -> {
            if (pendingPlayer == file) pendingPlayer = null;
        }, 8000);
        host.finish();
    }

    public static void onLiveResume(Activity host) {
        File file = pendingPlayer;
        pendingPlayer = null;
        if (file == null || host.isFinishing()) return;
        try {
            Uri uri = FileProvider.getUriForFile(host, host.getPackageName() + ".fileProvider", file);
            Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            host.startActivity(Intent.createChooser(view, "Open video with"));
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to open saved file", e);
            Toast.makeText(host, "Video saved. No compatible player available", Toast.LENGTH_LONG).show();
        }
    }

    private File transfer() throws IOException {
        UvcCamera camera = UvcCamera.getInstance();
        if (!camera.isInit()) throw new IOException("Dashcam is not connected");
        CameraSource source = new CameraSource(camera);
        try {
            File directory = new File(App.VIDEO_PATH);
            try {
                return RecordingTransfer.save(directory, name, source, this, true);
            } catch (IOException first) {
                if (cancelled || camera.playbackHandle() == 0 || !source.unavailable) throw first;
                Log.i(TAG, "No original AVI. Trying the playback stream");
                playback = true;
                update(0);
                return new PlaybackCopy(camera, this).save(directory, name);
            } catch (LinkageError error) {
                throw new IOException("Camera reader unavailable", error);
            }
        } finally {
            try {
                if (source.restore && camera.isInit()) camera.startPreview();
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not restore preview", e);
            }
        }
    }

    private final class CameraSource implements RecordingTransfer.Source {
        private final UvcCamera camera;
        private final CmdManager commands = CmdManager.getInstance();
        private boolean restore;
        private boolean unavailable;
        CameraSource(UvcCamera camera) { this.camera = camera; }

        @Override public int open(String selected) {
            if (cancelled) return -1;
            restore = true;
            camera.stopPreview();
            int size = commands.openReadFile(fileIndex, selected);
            unavailable = size < 12;
            Log.i(TAG, "Open 0x27: " + selected + ", bytes=" + size);
            return size;
        }

        @Override public byte[] read(int chunk, int requested) {
            if (cancelled || !camera.isInit()) return null;
            DataPaket packet = commands.getFileData(chunk, requested);
            if (packet == null || packet.length != requested || cancelled) return null;
            if (chunk == 0 && packet.data != null && packet.data.length >= 12) {
                byte[] b = packet.data;
                unavailable = b[0]!='R' || b[1]!='I' || b[2]!='F' || b[3]!='F' ||
                        b[8]!='A' || b[9]!='V' || b[10]!='I' || b[11]!=' ';
                Log.i(TAG, String.format("First 0x28 tags: %02x%02x%02x%02x / %02x%02x%02x%02x",
                        b[0], b[1], b[2], b[3], b[8], b[9], b[10], b[11]));
            }
            return packet.data;
        }

        @Override public boolean close(boolean complete) {
            if (complete && !cancelled) return commands.closeDownloadFile();
            commands.closeReadFile();
            return false;
        }
    }
}
