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
