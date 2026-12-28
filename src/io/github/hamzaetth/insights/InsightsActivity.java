package io.github.hamzaetth.insights;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import static android.view.ViewGroup.LayoutParams.*;
import static io.github.hamzaetth.insights.HeadUnitInsights.FirstLaunch;

/** A manually opened dialog. Nothing is submitted until the user chooses Save. */
public final class InsightsActivity extends Activity {
    static final int INK=0xfff0f4f6, SECOND=0xffbdc6ce, MUTED=0xffa1abb5, ACCENT=0xff82dfcd;
    private static final int LOCATION=917;
    private final Handler main = new Handler(Looper.getMainLooper());
    private InsightsHost host;
    private TextView status;
    private boolean usage;
    private Switch crashes, gps, ip;
    private LinearLayout privateGroup;
    private Button save;
    private boolean busy, resumed, pendingGps, waitingPermission;
    private LocationManager manager;
    private LocationListener listener;
    private final Runnable timeout=() -> completeFix(null);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        host=InsightsHost.instance;
        getWindow().setBackgroundDrawable(fill(0xff171b20,16));
        setFinishOnTouchOutside(true);
        setTitle("Diagnostics");
        if (host==null) render();
        else host.worker.execute(() -> runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) render();
        }));
    }

    private void render() {
        HeadUnitInsights c=host==null ? null : host.client;
        boolean enabled=c!=null;
        boolean pending=enabled && c.deletionPending();
        String name=host==null ? "App" : host.title;
        LinearLayout page=column();
        page.setPadding(dp(24),dp(16),dp(24),dp(12));
        TextView title=label(name+" diagnostics",22,INK,true);
        page.addView(title);
        status=label("",14,SECOND,false);
        status.setPadding(0,dp(4),0,dp(12));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setText(!enabled ? "Setup pending. This build cannot send reports." :
                pending ? "Deletion pending. Usage stays off until the server confirms." :
                "Reports go to "+host.domain+". No automatic expiry for usage or crash reports.");
        page.addView(status);
        divider(page);
        ScrollView scroller=new ScrollView(this);
        LinearLayout rows=column();
        scroller.addView(rows);
        page.addView(scroller,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,1));
        usage=enabled && (c.usageAllowed() || c.canStartDefault());
        TextView label=label(usage ? "App usage  ·  Always on" : "App usage  ·  Off",17,INK,true);
        label.setPadding(0,dp(12),0,dp(4)); rows.addView(label);
        TextView info=label(usage ?
                "Shares sessions, a random app ID, device details, language, region and versions. Changes to crash sharing are recorded with this ID." :
                "Your previous choice is saved. No usage or setting changes are sent.",14,SECOND,false);
        info.setPadding(0,0,0,dp(12)); rows.addView(info);
        divider(rows);
        crashes=option(rows,"Share crash reports","Anonymous error type, app section, day and versions. No app ID, messages or stack traces.",
                enabled && (c.crashesAllowed() || c.canStartDefault()),enabled);
        if (usage && host.privateEligible()) {
            privateGroup=column();
            divider(privateGroup);
            TextView heading=label("First launch only",16,ACCENT,true);
            heading.setPadding(0,dp(12),0,dp(4));
            privateGroup.addView(heading);
            privateGroup.addView(label("Show where the app is used. Samples expire at midnight UTC.",14,SECOND,false));
            gps=option(privateGroup,"Precise GPS location","Send your current coordinates once. Android may ask for permission.",false,true);
            divider(privateGroup);
            ip=option(privateGroup,"Public IP address","Allow the server to save the address of this connection once.",false,true);
            rows.addView(privateGroup);
        }
        divider(page);
        LinearLayout actions=new LinearLayout(this);
        actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        actions.setPadding(0,dp(12),0,0);
        Button cancel=action(enabled ? "Cancel" : "Done",false);
        cancel.setOnClickListener(v -> finish());
        actions.addView(cancel);
        if (enabled) {
            save=action("Save",true);
            save.setOnClickListener(v -> applyChoices());
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
            params.setMarginStart(dp(12));
            actions.addView(save,params);
        }
        page.addView(actions);
        setContentView(page);
        int width=Math.max(dp(200),Math.min(dp(608),getResources().getDisplayMetrics().widthPixels-dp(32)));
        getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private void applyChoices() {
        if (busy) return;
        busy=true;
        save.setEnabled(false);
        crashes.setEnabled(false);
        if (gps!=null) { gps.setEnabled(false); ip.setEnabled(false); }
        if (host.privateEligible() && usage && gps!=null && gps.isChecked()) {
            if (precise()) requestFix();
            else {
                waitingPermission=true;
                try {
                    requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION},LOCATION);
                } catch (RuntimeException denied) { waitingPermission=false; submit(null,true); }
            }
        } else submit(null,false);
    }

    private boolean precise() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(code,permissions,grants);
        if (code!=LOCATION || !waitingPermission || isFinishing() || isDestroyed()) return;
        waitingPermission=false;
        if (resumed) requestFix();
        else pendingGps=true;
    }

    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        if (pendingGps) { pendingGps=false; requestFix(); }
        if (privateGroup!=null && !host.privateEligible()) privateGroup.setVisibility(View.GONE);
    }

    private void requestFix() {
        if (!resumed || !host.privateEligible() || !precise()) { submit(null,true); return; }
        status.setText("Waiting up to 8 seconds for a fresh GPS position");
        final long requested=SystemClock.elapsedRealtimeNanos();
        try {
            manager=(LocationManager)getSystemService(LOCATION_SERVICE);
            if (manager==null || !manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                submit(null,true); return;
            }
            listener=new LocationListener() {
                public void onLocationChanged(Location loc) {
                    if (listener==this && loc!=null && loc.getElapsedRealtimeNanos()>=requested
                            && LocationManager.GPS_PROVIDER.equals(loc.getProvider())
                            && loc.hasAccuracy()) completeFix(loc);
                }
                public void onProviderDisabled(String provider) { if (listener==this) completeFix(null); }
                public void onProviderEnabled(String provider) { }
                public void onStatusChanged(String provider,int status,Bundle extras) { }
            };
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,0,0,listener,Looper.getMainLooper());
            main.postDelayed(timeout,8000);
        } catch (RuntimeException unavailable) { stopGps(); submit(null,true); }
    }

    private void completeFix(Location fix) {
        if (listener==null) return;
        stopGps();
        if (!resumed || isFinishing() || isDestroyed()) return;
        if (!precise()) fix=null;
        submit(fix,fix==null);
    }

    private void stopGps() {
        main.removeCallbacks(timeout);
        if (manager!=null && listener!=null) {
            try { manager.removeUpdates(listener); }
            catch (RuntimeException ignored) { }
        }
        listener=null;
        manager=null;
    }

    @Override protected void onPause() {
        resumed=false;
        if (listener!=null) {
            stopGps();
            if (!isFinishing()) finish(); // Abandon the unsaved sample when the dialog loses focus.
        }
        super.onPause();
    }

    private void submit(Location fix,boolean skipped) {
        if (isFinishing() || isDestroyed()) return;
        boolean share=usage, anonymous=crashes.isChecked();
        boolean peer=share && host.privateEligible() && ip!=null && ip.isChecked();
        FirstLaunch choice=peer ? FirstLaunch.ipOnlyWithConsent() : null;
        if (fix!=null && share && host.privateEligible() && precise()) {
            try { choice=FirstLaunch.locationWithConsent(fix.getLatitude(),fix.getLongitude(),peer); }
            catch (IllegalArgumentException invalid) { skipped=true; }
        }
        final FirstLaunch sample=choice;
        final boolean missed=skipped;
        host.worker.execute(() -> {
            try {
                host.save(share,anonymous,sample);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (missed) Toast.makeText(this,"Saved without GPS",Toast.LENGTH_SHORT).show();
                    else if (host.client.deletionPending()) Toast.makeText(this,"Deletion queued",Toast.LENGTH_SHORT).show();
                    finish();
                });
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    busy=false; render(); status.setText("Could not save these settings. Please try again.");
                });
            }
        });
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout column() {
        LinearLayout result=new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }
    private TextView label(String text,int size,int color,boolean medium) {
        TextView label=new TextView(this);
        label.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif",Typeface.NORMAL));
        label.setTextSize(size); label.setTextColor(color); label.setText(text);
        return label;
    }
    private GradientDrawable fill(int color,int radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setCornerRadius(dp(radius)); shape.setColor(color);
        return shape;
    }
    private void divider(LinearLayout container) {
        View line=new View(this);
        line.setBackgroundColor(0x20f0f4f6);
        container.addView(line,MATCH_PARENT,1);
    }
    private Switch option(LinearLayout parent,String name,String detail,boolean current,boolean enabled) {
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(12),0,dp(12));
        LinearLayout text=column();
        text.setPaddingRelative(0,0,dp(16),0);
        text.addView(label(name,17,enabled ? INK : SECOND,true));
        text.addView(label(detail,14,enabled ? SECOND : MUTED,false));
        text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(text,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        Switch control=new Switch(this);
        control.setMinHeight(dp(48)); control.setMinWidth(dp(48));
        control.setContentDescription(name+". "+detail);
        control.setSwitchMinWidth(dp(44));
        int[][] states={{android.R.attr.state_checked},{}};
        control.setThumbTintList(new ColorStateList(states,new int[]{ACCENT,enabled ? SECOND : MUTED}));
        control.setTrackTintList(new ColorStateList(states,new int[]{0xff37675f,0xff49545d}));
        control.setChecked(current); control.setEnabled(enabled);
        row.addView(control);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (enabled) {
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24ffffff),null,fill(INK,8)));
            row.setOnClickListener(v -> { if (control.isEnabled()) control.performClick(); });
            row.setFocusable(false);
        }
        parent.addView(row);
        return control;
    }
    private Button action(String text,boolean primary) {
        Button button=new Button(this);
        button.setAllCaps(false); button.setText(text);
        button.setTextSize(16); button.setTextColor(primary ? 0xff071c19 : INK);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44000000),
                fill(primary ? ACCENT : 0xff2b323a,8),null));
        button.setPadding(dp(20),0,dp(20),0);
        button.setMinWidth(dp(96)); button.setMinHeight(dp(48));
        return button;
    }
}
