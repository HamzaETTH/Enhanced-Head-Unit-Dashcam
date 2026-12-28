package io.github.hamzaetth.insights;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import static io.github.hamzaetth.insights.HeadUnitInsights.*;

/** Entry point for the application's main process. Never opens UI during initialization. */
public final class InsightsHost implements Application.ActivityLifecycleCallbacks {
    private static final String TOKEN = "io.github.hamzaetth.insights.INGEST_TOKEN";
    private static final Executor DISK = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "insights-local");
        thread.setDaemon(true);
        return thread;
    });
    static volatile InsightsHost instance;
    final Application app;
    final App stream;
    final Executor worker;
    final String title;
    String domain;
    volatile HeadUnitInsights client;
    volatile boolean fresh;
    private volatile boolean ended;
    private final long launched = SystemClock.elapsedRealtime();
    private volatile int started;
    private Reporter reporter;
    private boolean handlerReplaced;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Activity visible;
    private boolean announced;
    private final Runnable enable = this::afterNotice;

    /** The build can supply the write-only stream credential through metadata or a release asset. */
    public static void initialize(Application app, String slug, String httpsBase) {
        initialize(app,slug,httpsBase,null);
    }

    /** Call once in Application.onCreate in the main process. */
    public static synchronized void initialize(Application app, String slug, String httpsBase, String token) {
        if (app == null || instance != null) return;
        try {
            if (Build.VERSION.SDK_INT >= 28 && app.getApplicationInfo().processName!=null
                    && !app.getApplicationInfo().processName.equals(Application.getProcessName())) return;
            App stream = App.valueOf(slug.toUpperCase(Locale.ROOT));
            InsightsHost host = new InsightsHost(app, stream, DISK);
            instance = host;
            app.registerActivityLifecycleCallbacks(host);
            DISK.execute(() -> host.open(httpsBase, token));
        } catch (RuntimeException ignored) { /* Optional diagnostics never block the host. */ }
    }

    /** Only call from a visible user action. */
    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        try {
            activity.startActivity(new Intent(activity, InsightsActivity.class));
        } catch (RuntimeException unavailable) {
            Toast.makeText(activity,"Diagnostics setup pending",Toast.LENGTH_SHORT).show();
        }
    }

    InsightsHost(Application app, App stream, Executor worker) {
        this.app=app; this.stream=stream; this.worker=worker;
        title=stream==App.VEHICLE ? "Vehicle+" : stream==App.CAMERA ? "Backup Camera" :
                stream==App.DASHCAM ? "Dashcam" : "Bluetooth Phone";
    }

    static boolean newInstall(PackageInfo info, boolean firstRun) {
        return firstRun && info.firstInstallTime>0 && info.firstInstallTime==info.lastUpdateTime;
    }

    void open(String base, String token) {
        try {
            // Mark even offline builds so later configuration cannot reopen the private choices.
            boolean first = new File(app.getNoBackupFilesDir(),"insights-first-session").createNewFile();
            if (base==null || base.trim().isEmpty()) return;
            PackageManager pm = app.getPackageManager();
            String name = app.getPackageName();
            PackageInfo info = pm.getPackageInfo(name,0);
            if (token==null) {
                ApplicationInfo ai = pm.getApplicationInfo(name,PackageManager.GET_META_DATA);
                if (ai.metaData!=null) token = ai.metaData.getString(TOKEN);
                if (token==null) {
                    try (java.io.DataInputStream in=new java.io.DataInputStream(
                            app.getAssets().open("insights-"+stream.name().toLowerCase(Locale.ROOT)+".key"))) {
                        byte[] bytes=new byte[64];
                        in.readFully(bytes);
                        if (in.read()!=-1) return;
                        token=new String(bytes,java.nio.charset.StandardCharsets.US_ASCII);
                    }
                }
            }
            if (token==null || !token.matches("[0-9a-f]{64}")) return;
            String endpoint=base.endsWith("/") ? base.substring(0,base.length()-1) : base;
            if (!endpoint.endsWith("/v1/events")) endpoint+="/v1/events";
            domain=URI.create(endpoint).getHost();
            String version=info.versionName==null ? "" : info.versionName.trim().replaceAll("\\s+","-");
            if (!version.matches("[0-9A-Za-z][0-9A-Za-z_+.-]{0,55}")) version="build-"+info.versionCode;
            fresh=newInstall(info,first);
            client=HeadUnitInsights.open(app,stream,version,endpoint,token);
            updateReporter();
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException ignored) { client=null; }
    }

    boolean privateEligible() {
        return fresh && !ended && started>0 && SystemClock.elapsedRealtime()-launched<SESSION_GAP
                && client!=null && client.firstLaunchEligible();
    }

    static String localeRegion(Locale locale) {
        String region=locale.getCountry();
        return Arrays.asList(Locale.getISOCountries()).contains(region) ? region : null;
    }

    void save(boolean usage, boolean crashes, FirstLaunch optional) throws IOException {
        HeadUnitInsights c=client;
        if (c==null) throw new IOException("Setup pending");
        String region=usage ? localeRegion(app.getResources().getConfiguration().getLocales().get(0)) : null;
        c.settings(usage,crashes,region,privateEligible() ? optional : null);
        updateReporter();
        if (started>0) c.foreground();
    }

    private void boundary(boolean foreground) {
        worker.execute(() -> {
            HeadUnitInsights c=client;
            if (c==null) return;
            try {
                if (foreground) c.foreground();
                else c.background();
            } catch (IOException | RuntimeException ignored) { }
        });
    }

    // Only a real foreground UI starts defaults. A boot receiver, service or a
    // process that never reached a visible Activity must not start reporting.
    private void offerDefaults(Activity a) {
        HeadUnitInsights c=client;
        if (a!=visible || a.isFinishing() || a.isDestroyed() || c==null || !c.canStartDefault()) return;
        if (!announced) {
            // Use the OS text notice. Never add a touch target over camera or call controls.
            Toast.makeText(a,"Usage, device info & crashes shared. See Diagnostics & privacy.",Toast.LENGTH_LONG).show();
            announced=true;
        }
        main.removeCallbacks(enable);
        main.postDelayed(enable,15000);
    }
    private void afterNotice() {
        if (!announced) return;
        worker.execute(() -> {
            HeadUnitInsights c=client;
            if (c==null) return;
            try {
                String region=localeRegion(app.getResources().getConfiguration().getLocales().get(0));
                if (c.startDefault(region)) { updateReporter(); c.foreground(); }
            } catch (IOException | RuntimeException ignored) { }
        });
    }

    public void onActivityStarted(Activity activity) {
        if (started++==0) boundary(true);
    }
    public void onActivityStopped(Activity activity) {
        if (started>0 && --started==0) {
            if (!activity.isChangingConfigurations()) {
                ended=true;
                if (!(activity instanceof InsightsActivity)) afterNotice();
            }
            boundary(false);
        }
    }
    public void onActivityCreated(Activity a, Bundle b) { }
    public void onActivityResumed(Activity a) {
        visible=a;
        main.removeCallbacks(enable);
        if (!(a instanceof InsightsActivity)) worker.execute(() -> a.runOnUiThread(() -> offerDefaults(a)));
    }
    public void onActivityPaused(Activity a) {
        if (visible==a) { visible=null; main.removeCallbacks(enable); }
    }
    public void onActivitySaveInstanceState(Activity a, Bundle b) { }
    public void onActivityDestroyed(Activity a) { onActivityPaused(a); }

    /** Preserve the host's handler. Never replace another SDK's later handler on withdrawal. */
    private void updateReporter() {
        try {
            Thread.UncaughtExceptionHandler current=Thread.getDefaultUncaughtExceptionHandler();
            if (reporter!=null && current!=reporter) handlerReplaced=true;
            if (client.crashesAllowed()) {
                if (!handlerReplaced && reporter==null && current!=null) {
                    Component component=(stream==App.CAMERA || stream==App.DASHCAM) ? Component.CAMERA :
                            stream==App.PHONE ? Component.BLUETOOTH : Component.DASHBOARD;
                    Reporter wrapper=new Reporter(current,client,component);
                    Thread.setDefaultUncaughtExceptionHandler(wrapper);
                    reporter=wrapper;
                }
            } else if (reporter!=null && current==reporter) {
                Thread.setDefaultUncaughtExceptionHandler(reporter.previous);
                reporter=null;
            }
        } catch (RuntimeException ignored) { }
    }

    static final class Reporter implements Thread.UncaughtExceptionHandler {
        final Thread.UncaughtExceptionHandler previous;
        final HeadUnitInsights client;
        final Component component;
        Reporter(Thread.UncaughtExceptionHandler previous, HeadUnitInsights c, Component component) {
            this.previous=previous; client=c; this.component=component;
        }
        public void uncaughtException(Thread thread, Throwable error) {
            try { client.crash(component,error); }
            catch (Throwable ignored) { /* Keep the original error and crash handling intact. */ }
            finally { previous.uncaughtException(thread,error); }
        }
    }
}
