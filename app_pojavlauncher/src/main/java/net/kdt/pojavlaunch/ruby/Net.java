package net.kdt.pojavlaunch.ruby;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** Small HTTP and file helpers. Never call these on the UI thread. */
final class Net {
    private static final String AGENT = "RubyLauncher/2.0.0 (Android)";

    static byte[] request(String method, String url, String bearer, String type, byte[] body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            c.setRequestMethod(method);
            c.setRequestProperty("User-Agent", AGENT);
            c.setRequestProperty("Accept", "application/json, image/png, */*");
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer " + bearer);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", type);
                try (OutputStream out = c.getOutputStream()) { out.write(body); }
            }
            int code = c.getResponseCode();
            if (code == 401) throw new IOException("Session expired. Select your account again.");
            if (code >= 400) throw new IOException("Server answered " + code);
            try (InputStream in = c.getInputStream()) { return read(in); }
        } finally {
            c.disconnect();
        }
    }

    static byte[] bytes(String url) throws IOException { return request("GET", url, null, null, null); }

    static String text(String url) throws IOException { return new String(bytes(url), "UTF-8"); }

    static JSONObject json(String url) throws IOException, JSONException { return new JSONObject(text(url)); }

    static String send(String method, String url, String bearer, JSONObject body) throws IOException {
        byte[] data = body == null ? null : body.toString().getBytes("UTF-8");
        return new String(request(method, url, bearer, "application/json", data), "UTF-8");
    }

    static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
            if (out.size() > 200 * 1024 * 1024) throw new IOException("File is too large");
        }
        return out.toByteArray();
    }

    static byte[] read(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) { return read(in); }
    }

    /** Writes through a temporary file so a stopped download never leaves half a mod behind. */
    static void write(File target, byte[] data) throws IOException {
        File dir = target.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
        File part = new File(target.getPath() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) { out.write(data); }
        if (!part.renameTo(target)) throw new IOException("Cannot save " + target.getName());
    }

    static void download(String url, String sha1, File target) throws IOException {
        byte[] data = bytes(url);
        if (sha1 != null && !sha1.isEmpty() && !sha1.equalsIgnoreCase(sha1(data))) throw new IOException("Damaged download");
        write(target, data);
    }

    static String sha1(byte[] data) throws IOException {
        try {
            StringBuilder s = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-1").digest(data)) s.append(String.format("%02x", b & 255));
            return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}
