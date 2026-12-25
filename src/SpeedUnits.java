package com.fvision.camera.export;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import com.fvision.camera.ui.MainActivity;
import com.fvision.camera.service.ForegroundService;
import java.util.Locale;
import java.util.TimeZone;

/** The camera expects integer km/h with a +1000 flag for miles. Keep the OEM key and spelling. */
public final class SpeedUnits {
    private static final String KEY = "speed_unit", AUTO = "auto", KM = "km/h", MI = "mi/h";
    private static String cached;
    private static long expires;
    private SpeedUnits() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("save_file_name", Context.MODE_PRIVATE);
    }

    private static String selection(Context ctx) {
        String value = prefs(ctx).getString(KEY,AUTO);
        return KM.equals(value) || MI.equals(value) ? value : AUTO;
    }

    private static boolean country(String s) {
        return s != null && s.length()==2 && Character.isLetter(s.charAt(0)) &&
            Character.isLetter(s.charAt(1)) && !"ZZ".equalsIgnoreCase(s);
    }

    // Unicode CLDR speed/default. Use the serving network, not the SIM's home country.
    static String choose(String network, String zone, String locale) {
        String region = country(network) ? network : country(zone) ? zone : locale;
        return "US".equalsIgnoreCase(region) || "GB".equalsIgnoreCase(region) ? MI : KM;
    }

    private static synchronized String detect(Context ctx, boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && cached != null && now < expires) return cached;
        String network = null, zone = null;
        try {
            TelephonyManager phone = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (phone != null) network = phone.getNetworkCountryIso();
        } catch (RuntimeException ignored) { /* Offline or no mobile radio */ }
        if (Build.VERSION.SDK_INT >= 24) {
            try { zone = android.icu.util.TimeZone.getRegion(TimeZone.getDefault().getID()); }
            catch (RuntimeException ignored) { /* Custom time zone */ }
        }
        cached = choose(network,zone,Locale.getDefault().getCountry());
        expires = now + 30000L;
        return cached;
    }

    public static String resolve(Context ctx) {
        String value = selection(ctx);
        return AUTO.equals(value) ? detect(ctx,false) : value;
    }

    public static void bind(RadioGroup group) {
        Context ctx = group.getContext();
        RadioButton auto = (RadioButton)group.getChildAt(0);
        RadioButton km = (RadioButton)group.getChildAt(1);
        RadioButton mi = (RadioButton)group.getChildAt(2);
        group.setOnCheckedChangeListener(null);
        String value = selection(ctx);
        String hint = MI.equals(detect(ctx,true)) ? "mph" : KM;
        auto.setText(ctx.getString(0x7f0a0067,hint));
        group.check((KM.equals(value) ? km : MI.equals(value) ? mi : auto).getId());
        group.setOnCheckedChangeListener((buttons,id) -> {
            if (id != km.getId() && id != mi.getId() && id != auto.getId()) return;
            String mode = id == km.getId() ? KM : id == mi.getId() ? MI : AUTO;
            prefs(ctx).edit().putString(KEY,mode).apply();
            Log.i("DashcamExport","Speed unit " + mode + " resolved to " + resolve(ctx));
            refresh(ctx);
        });
    }

    private static void refresh(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof MainActivity) {
                ForegroundService service = ((MainActivity)context).mService;
                if (service != null) new Thread(() -> {
                    try { service.resrefhSpeed(); }
                    catch (Exception e) { Log.w("DashcamExport","Speed refresh deferred",e); }
                }, "CameraSpeed").start();
                return;
            }
            Context base = ((ContextWrapper)context).getBaseContext();
            if (base == context) return;
            context = base;
        }
    }
}
