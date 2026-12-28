package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Everything Ruby adds before a Fabric game starts. None of it may stop the game. */
public final class RubyGame {
    private static final Pattern GAME = Pattern.compile("(?<![\\d.])(1\\.\\d+(\\.\\d+)?|[2-9]\\d\\.\\d+(\\.\\d+)?)$");

    /** "fabric-loader-0.16.10-1.21.1" gives "1.21.1"; null when the id has no release number. */
    static String gameVersion(String versionId) {
        Matcher m = GAME.matcher(versionId == null ? "" : versionId);
        return m.find() ? m.group(1) : null;
    }

    public static void prepare(Context context, MinecraftAccount account, File gameDir, String versionId) {
        if (account.isEly) Ely.prepare(account);
        Context app = context.getApplicationContext();
        Thread worker = new Thread(() -> {
            try {
                add(app, account, gameDir, versionId);
            } catch (Exception e) {
                Log.w("Ruby", "Could not add Ruby extras", e);
            }
        });
        worker.start();
        try {
            worker.join(20000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void add(Context context, MinecraftAccount account, File gameDir, String versionId) throws Exception {
        File mods = new File(gameDir, "mods");
        File skinMod = new File(mods, "ruby-customskinloader.jar");
        File tierMod = new File(mods, "rubytiers.jar");
        // Profiles can share one mods folder, so start clean for the version being launched
        skinMod.delete();
        tierMod.delete();
        String version = gameVersion(versionId);
        if (version == null || !versionId.toLowerCase(Locale.ROOT).contains("fabric") || account.isLocal()) return;

        try {
            addSkinMod(gameDir, mods, skinMod, version);
        } catch (Exception e) {
            Log.w("Ruby", "Skin mod is not available", e);
        }

        if (supportsTiers(version) && !new File(mods, "rubytiers.jar.disabled").exists()) {
            boolean legacy = version.startsWith("1.19") || version.startsWith("1.2");
            try (InputStream in = context.getAssets().open("ruby/rubytiers-" + (legacy ? "legacy" : "modern") + ".jar")) {
                Net.write(tierMod, Net.read(in));
            }
            SharedPreferences extra = ExtraPage.prefs(context);
            String kit = extra.getString("kit", "sword"), tier = "";
            try {
                JSONObject p = ExtraPage.player(context, account.username);
                if (p != null && p.optString("username").equalsIgnoreCase(account.username)) tier = p.getJSONObject("tiers").optString(kit);
            } catch (Exception e) {
                Log.w("Ruby", "Tier is not available", e);
            }
            JSONObject config = new JSONObject().put("site", Site.URL).put("showMine", extra.getBoolean("showMine", true)).put("showOthers", extra.getBoolean("showOthers", true))
                    .put("me", account.username).put("kit", kit).put("tier", tier);
            Net.write(new File(gameDir, "config/rubytiers.json"), config.toString().getBytes("UTF-8"));
        }

        try {
            replay(mods, version, ExtraPage.prefs(context).getBoolean("replay", false));
        } catch (Exception e) {
            Log.w("Ruby", "Recording is not available", e);
        }

        // Not awaited: a slow site must not delay the game
        new Thread(() -> {
            try {
                Site.prove(account, "/api/cosmetics/seen", new JSONObject());
            } catch (Exception e) {
                Log.w("Ruby", "Badge was not updated", e);
            }
        }).start();
    }

    private static void addSkinMod(File gameDir, File mods, File target, String version) throws Exception {
        File[] present = mods.listFiles();
        boolean theirs = false;
        if (present != null) for (File f : present) {
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (name.contains("customskinloader") && name.endsWith(".jar")) theirs = true;
        }
        if (!theirs) {
            String url = "https://api.modrinth.com/v2/project/customskinloader/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22" + version + "%22%5D";
            JSONArray list = new JSONArray(Net.text(url));
            if (list.length() == 0) return;
            JSONObject file = list.getJSONObject(0).getJSONArray("files").getJSONObject(0);
            Net.download(file.getString("url"), file.getJSONObject("hashes").optString("sha1"), target);
        }
        String texture = Site.URL + "/cosmetics/capes/{USERNAME}.png";
        JSONObject source = new JSONObject().put("name", "RubyLauncher").put("type", "Legacy").put("checkPNG", false)
                .put("cape", texture).put("elytra", texture);
        Net.write(new File(gameDir, "CustomSkinLoader/ExtraList/RubyLauncher.json"), source.toString().getBytes("UTF-8"));
    }

    private static void replay(File mods, String version, boolean on) throws Exception {
        boolean api = false, flashback = false;
        File[] present = mods.listFiles();
        if (present != null) for (File f : present) {
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (name.startsWith("fabric-api") && name.endsWith(".jar")) api = true;
            if (!name.startsWith("flashback")) continue;
            String from = on ? ".jar.disabled" : ".jar", to = on ? ".jar" : ".jar.disabled";
            if (name.endsWith(from)) f.renameTo(new File(mods, f.getName().substring(0, f.getName().length() - from.length()) + to));
            flashback = true;
        }
        if (!on) return;
        if (!api) modrinth(mods, "fabric-api", version);
        if (!flashback) modrinth(mods, "flashback", version);
    }

    private static void modrinth(File mods, String project, String version) throws Exception {
        String url = "https://api.modrinth.com/v2/project/" + project + "/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22" + version + "%22%5D";
        JSONArray list = new JSONArray(Net.text(url));
        if (list.length() == 0) return;
        JSONObject file = list.getJSONObject(0).getJSONArray("files").getJSONObject(0);
        Net.download(file.getString("url"), file.getJSONObject("hashes").optString("sha1"), new File(mods, new File(file.getString("filename")).getName()));
    }

    /** Must match "depends.minecraft" in the jars. */
    private static boolean supportsTiers(String version) {
        String[] n = version.split("\\.");
        int first = Integer.parseInt(n[0]);
        int second = Integer.parseInt(n[1]);
        if (first >= 26) return second >= 1;
        if (second == 19 || second == 20) return true;
        return second == 21 && (n.length < 3 || Integer.parseInt(n[2]) <= 11);
    }
}
