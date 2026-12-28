package io.github.hamzaetth.insights;

import android.content.Context;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONException;
import org.json.JSONObject;

final class AndroidIO {
    static final class Cache implements HeadUnitInsights.Store {
        private final AtomicFile file;
        Cache(Context ctx, HeadUnitInsights.App app) {
            file = new AtomicFile(new File(ctx.getNoBackupFilesDir(),"insights-"+app.name()+".json"));
        }
        public String load() throws IOException {
            File base = file.getBaseFile();
            if (!base.exists() && !new File(base+".bak").exists()) return null;
            return new String(file.readFully(), StandardCharsets.UTF_8);
        }
        public void save(String json) throws IOException {
            FileOutputStream out = file.startWrite();
            try {
                out.write(json.getBytes(StandardCharsets.UTF_8));
                file.finishWrite(out);
            } catch (IOException | RuntimeException error) {
                file.failWrite(out);
                throw new IOException("Cannot store analytics state");
            }
        }
        public void clear() { file.delete(); }
    }

    static final class Https implements HeadUnitInsights.Transport {
        private final URI uri;
        private final String token;
        Https(String endpoint, String access) {
            try { uri = URI.create(endpoint); }
            catch (RuntimeException e) { throw new IllegalArgumentException("Invalid endpoint"); }
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null
                    || uri.getRawUserInfo()!=null || uri.getRawFragment()!=null
                    || uri.getRawQuery()!=null || !"/v1/events".equals(uri.getRawPath())
                    || uri.getPort() > 65535 || uri.getPort() == 0)
                throw new IllegalArgumentException("Expected an HTTPS /v1/events endpoint");
            if (access == null || !access.matches("[!-~]{1,512}"))
                throw new IllegalArgumentException("Invalid application credential");
            token = access;
        }
        static boolean capturePeer(String body) {
            try {
                JSONObject envelope = new JSONObject(body);
                return "first_open".equals(envelope.opt("type"))
                        && Boolean.TRUE.equals(envelope.opt("consent"))
                        && Boolean.TRUE.equals(envelope.opt("capture_ip"));
            } catch (JSONException malformed) { return false; }
        }
        public int post(String body) throws IOException {
            HttpsURLConnection connection = (HttpsURLConnection) uri.toURL().openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setDoOutput(true);
                connection.setUseCaches(false);
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("Authorization", "Bearer "+token);
                if (capturePeer(body)) connection.setRequestProperty("X-Insights-Capture-IP", "1");
                connection.setRequestProperty("User-Agent", "HeadUnitInsights/1");
                byte[] payload = body.getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(payload.length);
                try (OutputStream stream = connection.getOutputStream()) {
                    stream.write(payload);
                }
                return connection.getResponseCode();
            } finally { connection.disconnect(); }
        }
    }
}
