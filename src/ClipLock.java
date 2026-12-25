package com.fvision.camera.export;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.widget.ImageButton;
import android.widget.Toast;
import com.fvision.camera.bean.CameraStateBean;
import com.fvision.camera.bean.FileBeans;
import com.fvision.camera.manager.CmdManager;
import com.fvision.camera.view.activity.PlaybackActivity;

/** Lock only the selected MOV. Confirm both its identity and the resulting directory flag. */
public final class ClipLock {
    private ClipLock() {}

    public static void bind(View row, Context context, FileBeans item) {
        ImageButton button = (ImageButton)row.findViewById(0x7f06006a);
        button.setOnClickListener(null);
        button.setClickable(false);
        button.setFocusable(false);
        button.setVisibility(View.GONE);
        if (!(context instanceof PlaybackActivity) || item.fileName == null || item.fileType == 1) return;
        PlaybackActivity host = (PlaybackActivity)context;
        boolean locked = item.fileType == 2;
        if (!locked) {
            if (item.fileType != 0 || !item.fileName.matches("MOV[0-9]{1,5}\\.avi")) return;
            try { if (!CmdManager.getInstance().isSupportBackPlayLock()) return; }
            catch (RuntimeException ex) { return; }
        }
        button.setImageResource(locked ? 0x7f050013 : 0x7f050012);
        button.setVisibility(View.VISIBLE);
        button.setContentDescription((locked ? "Locked " : "Lock ") + item.fileName);
        if (locked) return;
        button.setOnClickListener(v -> {
            if (host.isFinishing() || item.fileType != 0) return;
            CameraPanel panel = new CameraPanel(host,"Lock " + item.fileName + "?",
                    "Move this recording to Locked to protect it from loop recording.");
            panel.primary.setText("Lock");
            panel.primary.setVisibility(View.VISIBLE);
            panel.primary.setOnClickListener(buttonView -> {
                buttonView.setEnabled(false);
                panel.dismiss();
                request(host,item);
            });
            panel.show();
        });
        button.setFocusable(false);
    }

    private static void request(PlaybackActivity host, FileBeans item) {
        if (host.isFinishing() || item.fileType != 0) return;
        CameraPanel dialog = new CameraPanel(host,"Checking recording",item.fileName);
        dialog.cancel.setVisibility(View.GONE);
        dialog.setCancelable(false);
        dialog.show();
        new Thread(() -> {
            boolean verified = false;
            String message = "Could not confirm the lock. Reopen Playback to check.";
            try {
                CmdManager camera = CmdManager.getInstance();
                int id = Integer.parseInt(item.fileName.substring(3,item.fileName.length()-4));
                if (!contains(camera,item,id,false)) {
                    message = "Recording unavailable. Reopen Playback and try again.";
                } else if (!host.isFinishing() && camera.lockBackPlay(item.fileName)) {
                    for (int i=0; i<3 && !host.isFinishing(); i++) {
                        SystemClock.sleep(250L*(i+1));
                        if (contains(camera,item,id,true)) {
                            verified = true;
                            message = "Recording moved to Locked";
                            break;
                        }
                    }
                }
            } catch (RuntimeException ignored) { /* State may change during a disconnect. */ }
            final boolean moved = verified;
            final String status = message;
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                dialog.dismiss();
                if (moved) host.moveToLocked(item);
                Toast.makeText(host,status,Toast.LENGTH_LONG).show();
            });
        }, "CameraLock").start();
    }

    private static int word(byte[] data,int off) {
        return (data[off]&255) | ((data[off+1]&255)<<8);
    }

    private static boolean contains(CmdManager camera, FileBeans item, int id, boolean locked) {
        CameraStateBean state = camera.getCurrentState();
        if (state==null || !state.isCam_mode_state() || state.isCam_rec_state() ||
                state.isCam_play_state() || !state.isCam_sd_state()) return false;
        int count=state.getFile_index();
        if (count < 1 || count > 16384 || id > 4095) return false;
        byte[] data = new byte[count*6];
        if (camera.getFiles(data) < 0) return false;
        int date = ((item.year-1980)<<9) | (item.month<<5) | item.day;
        int time = (item.hour<<11) | (item.minute<<5) | (item.sencond/2);
        for (int i=0; i<data.length; i+=6) {
            int entry = word(data,i);
            if ((entry&4095)!=id || ((entry&0x1000)!=0)!=locked ||
                    (!locked && (entry&0x8000)==0)) continue;
            if (word(data,i+2)==date && word(data,i+4)==time) return true;
        }
        return false;
    }
}
