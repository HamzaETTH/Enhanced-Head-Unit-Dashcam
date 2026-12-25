package com.fvision.camera.export;

import android.content.Context;
import android.graphics.PorterDuff;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import android.widget.RelativeLayout;
import android.widget.TextView;
import com.huiying.cameramjpeg.UvcCamera;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Display the connection phase only while the vendor's no-preview view is visible. */
public final class LiveStatus extends RelativeLayout implements Runnable {
    private boolean attached;
    private int last = -1;
    private long since;
    private static final int MISSING = 0, PERMISSION = 1, OPENING = 2, FRAMES = 3, UNKNOWN = 4;

    public LiveStatus(Context context, AttributeSet attrs) { super(context,attrs); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        refresh();
    }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(this);
        attached = false;
        last = -1;
        super.onDetachedFromWindow();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        refresh();
    }
    @Override protected void onVisibilityChanged(View view, int visibility) {
        super.onVisibilityChanged(view,visibility);
        refresh();
    }
    private void refresh() {
        if (attached) removeCallbacks(this);
        if (attached && isShown() && getWindowVisibility()==VISIBLE) {
            post(this);
        } else {
            last = -1;
        }
    }
    private int phase() {
        try {
            UsbManager usb = (UsbManager)getContext().getSystemService(Context.USB_SERVICE);
            if (usb==null) return UNKNOWN;
            for (UsbDevice device : usb.getDeviceList().values()) {
                if (device.getVendorId()!=6402 || device.getProductId()!=12865) continue;
                if (!usb.hasPermission(device)) return PERMISSION;
                return UvcCamera.getInstance().isInit() ? FRAMES : OPENING;
            }
            return MISSING;
        } catch (RuntimeException e) {
            return UNKNOWN;
        }
    }
    @Override public void run() {
        if (!attached || !isShown() || getWindowVisibility()!=VISIBLE) return;
        int state = phase();
        long now = SystemClock.elapsedRealtime();
        if (state!=last) {
            last = state;
            since = now;
        }
        display(state,(now-since)/1000);
        postDelayed(this,1000);
    }
    void display(int state, long elapsed) {
        String title, detail;
        boolean slow = elapsed>=25;
        switch (state) {
            case MISSING:
                title = slow ? "Camera not detected" : "Looking for the camera";
                detail = slow ? "Check the dashcam’s USB connection." : "Waiting for Android to detect the USB device.";
                break;
            case PERMISSION:
                title = "Waiting for USB access";
                detail = "Allow access to the dashcam when Android asks.";
                break;
            case OPENING:
                title = "Connecting to the camera";
                detail = "USB detected. Waiting for the camera to open.";
                break;
            case FRAMES:
                title = "Starting live video";
                detail = "Camera connected. Waiting for the first frame.";
                break;
            default:
                title = "Waiting for live video";
                detail = "USB status is unavailable.";
        }
        if (slow && state!=MISSING && state!=PERMISSION) {
            title = "Still waiting for video";
            detail = (state==UNKNOWN ? "" : "USB detected. ")+"If the preview stays blank, restart the app when parked.";
        }
        ((TextView)findViewById(android.R.id.title)).setText(title);
        ((TextView)findViewById(android.R.id.text1)).setText(detail);
        ((TextView)findViewById(android.R.id.text2)).setText(elapsed+" s");
    }

    /** Use the same hardware state frame as the OEM indicators, never infer state from taps. */
    public static void buttons(View root, boolean recording, boolean muted) {
        button(root.findViewById(0x7f060026), recording ? "Recording" : "Rec off",
                recording ? 0xffff646b : 0xffc4d1d9, recording ? "Stop recording" : "Start recording");
        View mic = root.findViewById(0x7f060022);
        if (mic!=null) mic.findViewById(0x7f060041).setActivated(muted);
        button(mic, muted ? "Mic off" : "Mic on",
                muted ? 0xffc4d1d9 : 0xff56dfc4, muted ? "Enable microphone" : "Mute microphone");
    }
    private static void button(View control, String text, int color, String action) {
        if (control==null) return;
        TextView label = control.findViewById(0x7f060043);
        if (label==null || text.contentEquals(label.getText())) return;
        label.setText(text);
        label.setTextSize(14);
        label.setTextColor(color);
        View image = control.findViewById(0x7f060041);
        if (image.getBackground()!=null)
            image.getBackground().mutate().setColorFilter(color,PorterDuff.Mode.SRC_IN);
        control.findViewById(0x7f060042).setContentDescription(text+". "+action);
    }

    public static String heading(long timestamp, String format) {
        Calendar date = Calendar.getInstance();
        date.setTimeInMillis(timestamp);
        Calendar today = Calendar.getInstance();
        String prefix = null;
        if (sameDate(today,date)) prefix = "Today";
        today.add(Calendar.DAY_OF_MONTH,-1);
        if (sameDate(today,date)) prefix = "Yesterday";
        return new SimpleDateFormat(prefix==null ? format : "'"+prefix+"'   ·   HH:00 – HH:59",
                Locale.getDefault()).format(new Date(timestamp));
    }
    private static boolean sameDate(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR)==b.get(Calendar.YEAR) &&
                a.get(Calendar.DAY_OF_YEAR)==b.get(Calendar.DAY_OF_YEAR);
    }
}
