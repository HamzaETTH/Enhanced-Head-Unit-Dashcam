package io.github.hamzaetth.insights;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.DisplayMetrics;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * One instance per Android application, owned by its Application object.
 * Local writes are synchronous. Run open, decisions and foreground callbacks on a worker.
 * The library never reads a location provider or an advertising or hardware identifier.
 */
public final class HeadUnitInsights {
    public enum App { VEHICLE, CAMERA, PHONE, DASHCAM }
    public enum Component { CAMERA, BLUETOOTH, DASHBOARD, SETTINGS, STARTUP, OTHER }
    static final int LIMIT = 32;
    static final long SESSION_GAP = 30 * 60_000L;
    private static final Executor NETWORK = Executors.newSingleThreadExecutor();

    /** Optional one-use data supplied by the host only after separate affirmative choices. */
    public static final class FirstLaunch {
        private final boolean ip;
        private final Double lat, lon;
        private FirstLaunch(Double lat, Double lon, boolean ip) {
            this.ip = ip; this.lat = lat; this.lon = lon;
        }
        public static FirstLaunch ipOnlyWithConsent() { return new FirstLaunch(null, null, true); }
        public static FirstLaunch locationWithConsent(double latitude, double longitude,
                                                       boolean ipConsent) {
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                    || Math.abs(latitude) > 90 || Math.abs(longitude) > 180)
                throw new IllegalArgumentException("Invalid coordinates");
            return new FirstLaunch(latitude, longitude, ipConsent);
        }
        void attach(JSONObject event, BooleanSupplier allowed) throws JSONException {
            if (ip) event.put("capture_ip", true);
            if (lat != null && allowed.getAsBoolean())
                event.put("consent_gps", true).put("latitude", lat).put("longitude", lon);
        }
    }

    interface Store {
        String load() throws IOException;
        void save(String json) throws IOException;
        void clear();
    }
    interface Transport { int post(String body) throws IOException; }
    interface Hardware { void append(JSONObject event) throws JSONException; }

    private final String app, version;
    private final Store store;
    private final Executor executor;
    private final Clock clock;
    private final Transport transport;
    private final Hardware hardware;
    private final BooleanSupplier finePermission;
    private final JSONObject state;
    private final JSONArray queue;
    private boolean firstRun, running;
    private FirstLaunch once;
    private long retryAt;
    private int failures;

    public static HeadUnitInsights open(Context context, App app, String version,
                                        String endpoint, String access) throws IOException {
        Context ctx = context.getApplicationContext();
        AndroidIO.Https https = new AndroidIO.Https(endpoint, access);
        return new HeadUnitInsights(app, version, new AndroidIO.Cache(ctx, app), https,
            event -> {
                DisplayMetrics metrics = ctx.getResources().getDisplayMetrics();
                int w = metrics.widthPixels, h = metrics.heightPixels;
                if (w < 10 || h < 10 || w > 99999 || h > 99999)
                    throw new JSONException("Missing screen size");
                String lang = ctx.getResources().getConfiguration().getLocales().get(0).getLanguage();
                event.put("brand", clean(Build.BRAND)).put("model", clean(Build.MODEL))
                    .put("screen", Math.max(w,h) + "x" + Math.min(w,h))
                    .put("language", lang.matches("[a-z]{2,3}") ? lang : "und");
            }, NETWORK, Clock.systemUTC(),
            () -> ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED);
    }

    HeadUnitInsights(App key, String version, Store storage, Transport service, Hardware hw,
                     Executor executor, Clock clock, BooleanSupplier finePermission) throws IOException {
        if (version == null || !version.matches("[0-9A-Za-z][0-9A-Za-z_+.-]{0,55}"))
            throw new IllegalArgumentException("Expected the app version name");
        this.app = key.name().toLowerCase(Locale.ROOT);
        this.version = version; store = storage; transport = service; hardware = hw;
        this.executor = executor; this.clock = clock;
        this.finePermission = finePermission;
        try {
            String saved = store.load();
            firstRun = saved == null;
            state = firstRun ? new JSONObject() : new JSONObject(saved);
            queue = firstRun ? new JSONArray() : state.getJSONArray("queue");
            if (firstRun) state.put("queue", queue).put("app", app);
            if (!app.equals(state.getString("app")) || queue.length() > LIMIT)
                throw new IOException("Invalid local state");
            purge();
            store.save(state.toString());
        } catch (JSONException failure) { throw new IOException("Invalid analytics state"); }
    }

    static String clean(String raw) {
        if (raw == null) return "Unknown";
        String value = raw.replaceAll("[^A-Za-z0-9_ .()+/-]", "").trim()
                .replaceFirst("^[^A-Za-z0-9_]+", "");
        return value.isEmpty() ? "Unknown" : value.substring(0, Math.min(64, value.length()));
    }

    public synchronized boolean hasDecided() { return state.optBoolean("decided"); }
    synchronized boolean usesDefault() { return state.optBoolean("usage_default"); }
    synchronized boolean canStartDefault() { return !hasDecided() && !deletionPending() && !state.has("usage"); }
    synchronized boolean startDefault(String country) throws IOException {
        if (!canStartDefault()) return false;
        // A default is not affirmative consent. Never include private samples.
        setChoices(true, true, country, null, true, false);
        return true;
    }
    public synchronized boolean usageAllowed() { return state.optBoolean("usage"); }
    public synchronized boolean crashesAllowed() { return state.optBoolean("crashes"); }
    synchronized boolean hasHistory() { return state.has("id"); }
    public synchronized boolean firstLaunchEligible() { return firstRun && !hasDecided(); }
    public synchronized boolean deletionPending() {
        return queue.length() > 0 && "delete".equals(queue.optJSONObject(0).optString("type"));
    }

    /**
     * Switching usage off discards queued usage, keeping the same local key for
     * erasure and resume. Only an explicit deleteAndRevoke erases past reports.
     */
    public synchronized void consent(boolean usage, boolean crashes, String country,
                                     FirstLaunch optional) throws IOException {
        setChoices(usage,crashes,country,optional,false,false);
    }
    synchronized void settings(boolean usage, boolean crashes, String country, FirstLaunch optional) throws IOException {
        boolean changed = usage && (canStartDefault() ? !crashes : usageAllowed() && crashes!=crashesAllowed());
        setChoices(usage,crashes,country,optional,optional==null && (canStartDefault() || usesDefault()),changed);
    }
    private void setChoices(boolean usage, boolean crashes, String country,
                            FirstLaunch optional, boolean byDefault, boolean changed) throws IOException {
        if (optional != null && (!usage || !firstLaunchEligible()))
            throw new IllegalStateException("Private fields are restricted to first consent");
        if (country != null && (!usage || !country.matches("[A-Z]{2}")))
            throw new IllegalArgumentException("Region requires usage consent and a two-letter code");
        if (deletionPending() && usage)
            throw new IllegalStateException("Wait for erasure acknowledgement");
        boolean fresh = usage && !hasHistory();
        firstRun = false;
        once = null;
        try {
            state.put("usage_default",byDefault);
            state.put("decided",true).put("usage",usage).put("crashes",crashes).put("country",country);
            if (!usage) state.remove("last");
            if (fresh) state.put("id", UUID.randomUUID().toString());
            purge();
            for (int i=0; i<queue.length(); i++) {
                JSONObject e = queue.getJSONObject(i);
                if (e.has("country") && !e.optString("country").equals(country)) e.remove("country");
            }
            if (fresh) {
                JSONObject event = usage("first_open");
                enqueue(event);
                once = optional;
                if (optional != null && optional.lat != null && !finePermission.getAsBoolean())
                    once = optional.ip ? FirstLaunch.ipOnlyWithConsent() : null;
            }
            if (changed) {
                enqueue(base("crash_setting").put("install_id",state.getString("id")).put("enabled",crashes));
                retryAt=0;
            }
            persist();
        } catch (JSONException e) { failClosed(); throw new IOException("Invalid consent state"); }
        flush();
    }

    /** Erase local telemetry, keep just a deletion request until the server accepts it. */
    public synchronized void deleteAndRevoke() throws IOException {
        try {
            String id = state.optString("id","");
            once = null;
            firstRun = false;
            state.put("decided",true).put("usage",false).put("crashes",false);
            state.remove("usage_default");
            state.remove("id"); state.remove("last"); state.remove("country");
            purge();
            if (!id.isEmpty()) {
                enqueue(base("delete").put("install_id",id));
                retryAt = 0;
            }
            persist();
        } catch (JSONException e) { failClosed(); throw new IOException("Cannot create erasure request"); }
        flush();
    }

    /** A new build's first foreground is a session even within the usual 30 minute gap. */
    public synchronized void foreground() throws IOException {
        if (usageAllowed()) {
            long now = clock.millis();
            long prev = state.optLong("last",0);
            try {
                if (prev == 0 || now < prev || now-prev >= SESSION_GAP
                        || now/86400000L != prev/86400000L || !version.equals(state.optString("lastVersion"))) {
                    enqueue(usage("session"));
                    state.put("lastVersion",version);
                }
                state.put("last",now);
                persist();
            } catch (JSONException e) { throw new IOException("Cannot create session"); }
        }
        flush();
    }

    /** Call on background to measure the gap from the end of the preceding session. */
    public synchronized void background() throws IOException {
        once = null;
        if (!usageAllowed() || !state.has("last")) return;
        try { state.put("last",clock.millis()); persist(); }
        catch (JSONException e) { throw new IOException("Cannot store session boundary"); }
    }

    /** Best effort. This method does not install a process handler or perform network I/O. */
    public synchronized void crash(Component component, Throwable error) {
        if (!crashesAllowed() || component == null || error == null) return;
        try {
            enqueue(base("crash").put("component",component.name().toLowerCase(Locale.ROOT))
                    .put("exception",category(error)));
            persist();
        } catch (IOException | JSONException | RuntimeException ignored) { }
    }

    static String category(Throwable t) {
        if (t instanceof NullPointerException) return "NullPointerException";
        if (t instanceof IllegalArgumentException) return "IllegalArgumentException";
        if (t instanceof IllegalStateException) return "IllegalStateException";
        if (t instanceof SecurityException) return "SecurityException";
        if (t instanceof IndexOutOfBoundsException) return "IndexOutOfBoundsException";
        if (t instanceof ClassCastException) return "ClassCastException";
        if (t instanceof OutOfMemoryError) return "OutOfMemoryError";
        if (t instanceof ArithmeticException) return "ArithmeticException";
        if (t instanceof IOException) return "IOException";
        if (t instanceof RuntimeException) return "RuntimeException";
        return "Other";
    }

    private LocalDate today() { return LocalDate.now(clock.withZone(ZoneOffset.UTC)); }
    private JSONObject base(String kind) throws JSONException {
        JSONObject e = new JSONObject().put("type",kind).put("app",app)
                .put("event_id",UUID.randomUUID().toString());
        if (kind.equals("delete")) return e;
        if (kind.equals("crash_setting")) return e.put("day",today().toString());
        if (usesDefault()) e.put("reporting","default");
        else e.put("consent",true);
        return e.put("version",version).put("day",today().toString()).put("android",Build.VERSION.SDK_INT);
    }
    private JSONObject usage(String kind) throws JSONException {
        JSONObject e = base(kind).put("install_id",state.getString("id"));
        if (state.has("country")) e.put("country",state.getString("country"));
        hardware.append(e);
        return e;
    }
    private boolean allowed(JSONObject e) {
        if (e == null || !app.equals(e.optString("app")) || e.has("latitude") || e.has("longitude")
                || e.has("capture_ip") || e.has("consent_gps")) return false;
        String kind = e.optString("type");
        if (kind.equals("delete")) return true;
        if (kind.equals("crash_setting"))
            return usageAllowed() && state.optString("id").equals(e.optString("install_id")) && e.optString("day").compareTo(today().minusDays(6).toString())>=0;
        if (e.optString("day").compareTo(today().minusDays(6).toString()) < 0) return false;
        if (kind.equals("crash")) return crashesAllowed() && !e.has("install_id");
        return (kind.equals("first_open") || kind.equals("session")) && usageAllowed()
                && state.optString("id").equals(e.optString("install_id"));
    }
    private void purge() {
        for (int i=queue.length()-1; i>=0; i--)
            if (!allowed(queue.optJSONObject(i))) queue.remove(i);
    }
    private void enqueue(JSONObject e) {
        purge();
        if (queue.length() >= LIMIT) {
            int i=0;
            while (i<queue.length()) {
                String kind=queue.optJSONObject(i).optString("type");
                if (kind.equals("crash") || kind.equals("session")) break;
                i++;
            }
            queue.remove(i==queue.length() ? 0 : i);
        }
        queue.put(e);
    }
    private void failClosed() {
        once = null;
        while (queue.length() > 0) queue.remove(0);
        state.remove("usage"); state.remove("crashes"); state.remove("id"); state.remove("country");
        store.clear();
    }
    private void persist() throws IOException {
        try { store.save(state.toString()); }
        catch (IOException e) { failClosed(); throw e; }
    }

    /** Flush a bounded batch while the host is running. No timer, boot receiver or wake lock. */
    public synchronized void flush() {
        if (running || queue.length()==0) return;
        if (clock.millis()<retryAt) { once=null; return; }
        running=true;
        try { executor.execute(this::drain); }
        catch (RuntimeException e) { running=false; once=null; }
    }

    private void drain() {
        try {
            for (int n=0; n<LIMIT; n++) {
                String body, id;
                synchronized (this) {
                    purge();
                    if (queue.length()==0) return;
                    JSONObject first=queue.getJSONObject(0);
                    id=first.getString("event_id");
                    JSONObject wire=new JSONObject(first.toString());
                    if (once!=null && "first_open".equals(first.optString("type")))
                        once.attach(wire, finePermission);
                    once=null;
                    body=wire.toString();
                }
                int code;
                try { code=transport.post(body); }
                catch (IOException | RuntimeException unavailable) { code=0; }
                synchronized (this) {
                    JSONObject first=queue.optJSONObject(0);
                    if (first==null || !id.equals(first.optString("event_id"))) continue;
                    if (code==202 || ((code==400 || code==413) && !deletionPending())) {
                        queue.remove(0); failures=0; retryAt=0; persist();
                    } else {
                        retryAt=clock.millis() + Math.min(3600000L, 30000L << Math.min(failures++,7));
                        return;
                    }
                }
            }
        } catch (IOException | JSONException ignored) {
            // Local failure leaves analytics disabled. No exception data is logged.
        } finally {
            synchronized (this) { running=false; once=null; }
        }
    }
}
