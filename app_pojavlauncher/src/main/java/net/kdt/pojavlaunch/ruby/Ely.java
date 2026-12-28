package net.kdt.pojavlaunch.ruby;

import android.util.Log;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;

import java.io.*;
import java.security.MessageDigest;
import java.util.UUID;

/** Ely.by accounts: sign in, token refresh and authlib-injector. */
public final class Ely {
    private static final String AUTH = "https://authserver.ely.by/auth/";

    private static File agent() { return new File(Tools.DIR_DATA, "authlib-injector.jar"); }

    public static String agentArg() { return "-javaagent:" + agent().getAbsolutePath() + "=ely.by"; }

    /** The skin PNG. Follows Ely's redirects, including from http to https. */
    public static byte[] skin(String name) throws IOException {
        String url = "https://skinsystem.ely.by/skins/" + android.net.Uri.encode(name) + ".png";
        for (int hop = 0; hop < 5; hop++) {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", "RubyLauncher/2.0.0");
            try {
                int status = c.getResponseCode();
                if (status >= 300 && status < 400) {
                    url = new java.net.URL(new java.net.URL(url), c.getHeaderField("Location")).toString().replace("http://", "https://");
                    continue;
                }
                if (status != 200) throw new IOException("Ely.by skin: " + status);
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    for (int n; (n = in.read(chunk)) > 0; ) out.write(chunk, 0, n);
                    byte[] png = out.toByteArray();
                    android.graphics.Bitmap image = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.length);
                    if (image == null || image.getWidth() % 64 != 0) throw new IOException("Not a skin");
                    return png;
                }
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }

    /** Head with its hat layer, for the account list. */
    public static void face(String name, File target) throws IOException {
        byte[] png = skin(name);
        android.graphics.Bitmap image = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.length);
        int u = image.getWidth() / 64;
        android.graphics.Bitmap head = android.graphics.Bitmap.createBitmap(100, 100, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(head);
        android.graphics.Paint sharp = new android.graphics.Paint();
        android.graphics.Rect all = new android.graphics.Rect(0, 0, 100, 100);
        canvas.drawBitmap(image, new android.graphics.Rect(8 * u, 8 * u, 16 * u, 16 * u), all, sharp);
        canvas.drawBitmap(image, new android.graphics.Rect(40 * u, 8 * u, 48 * u, 16 * u), all, sharp);
        try (FileOutputStream out = new FileOutputStream(target)) {
            head.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    static String signIn(String user, String password, String code) throws Exception {
        String client = UUID.randomUUID().toString();
        JSONObject data = new JSONObject(Net.send("POST", AUTH + "authenticate", null, new JSONObject()
                .put("username", user).put("password", code.isEmpty() ? password : password + ":" + code)
                .put("clientToken", client).put("requestUser", false)));
        MinecraftAccount account = new MinecraftAccount();
        account.isEly = true;
        account.clientToken = client;
        fill(account, data);
        return account.username;
    }

    private static void fill(MinecraftAccount account, JSONObject data) throws Exception {
        JSONObject profile = data.getJSONObject("selectedProfile");
        account.accessToken = data.getString("accessToken");
        account.username = profile.getString("name");
        account.profileId = profile.getString("id").replaceFirst("^(.{8})-?(.{4})-?(.{4})-?(.{4})-?(.{12})$", "$1-$2-$3-$4-$5");
        account.save();
    }

    /** Runs on the launch thread, before the game arguments are built. */
    static void prepare(MinecraftAccount account) {
        try {
            fill(account, new JSONObject(Net.send("POST", AUTH + "refresh", null, new JSONObject()
                    .put("accessToken", account.accessToken).put("clientToken", account.clientToken))));
        } catch (Exception e) {
            Log.w("Ruby", "Ely.by refresh failed", e);
        }
        if (agent().exists()) return;
        try {
            JSONObject latest = Net.json("https://authlib-injector.yushi.moe/artifact/latest.json");
            byte[] jar = Net.bytes(latest.getString("download_url"));
            StringBuilder hash = new StringBuilder();
            for (byte v : MessageDigest.getInstance("SHA-256").digest(jar)) hash.append(String.format("%02x", v & 255));
            if (!hash.toString().equals(latest.getJSONObject("checksums").getString("sha256"))) throw new IOException("Corrupted download");
            try (FileOutputStream out = new FileOutputStream(agent())) { out.write(jar); }
        } catch (Exception e) {
            throw new RuntimeException("Could not download authlib-injector: " + e.getMessage(), e);
        }
    }
}
