package v4;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import java.io.File;

/** Test stand-in for the manifest's external_storage_root mapping. */
public class FileProvider {
    public static Uri getUriForFile(Context ctx, String authority, File file) {
        java.nio.file.Path root = Environment.getExternalStorageDirectory().toPath().toAbsolutePath();
        java.nio.file.Path path = file.toPath().toAbsolutePath().normalize();
        if (!path.startsWith(root)) throw new IllegalArgumentException();
        Uri.Builder builder = new Uri.Builder().scheme("content").authority(authority)
            .appendPath("external_storage_root");
        for (java.nio.file.Path part : root.relativize(path)) {
            builder.appendPath(part.toString());
        }
        return builder.build();
    }
}
