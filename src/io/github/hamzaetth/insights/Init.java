package io.github.hamzaetth.insights;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;

/** Private, non-exported initialization. Never start an activity or request a permission here. */
public final class Init extends ContentProvider {
    @Override public boolean onCreate() {
        if (android.os.Build.VERSION.SDK_INT >= 26 && getContext() != null && getContext().getApplicationContext() instanceof Application) {
            InsightsHost.initialize((Application)getContext().getApplicationContext(), "dashcam",
                "https://carshare.hamzae.com/v1/events");
        }
        return true;
    }
    @Override public String getType(Uri uri) {return null;}
    @Override public Cursor query(Uri uri,String[] columns,String filter,String[] args,String sort) {return null;}
    @Override public Uri insert(Uri uri,ContentValues values) {return null;}
    @Override public int update(Uri uri,ContentValues values,String filter,String[] args) {return 0;}
    @Override public int delete(Uri uri,String filter,String[] args) {return 0;}
}
