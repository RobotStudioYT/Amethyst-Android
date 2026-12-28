package net.kdt.pojavlaunch.ruby;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class SkinsPage extends Page {
    private static final String PROFILE = "https://api.minecraftservices.com/minecraft/profile";
    private static final int PICK = 4201;

    private MinecraftAccount account;
    private ImageView preview;
    private CapeView doll;
    private CheckBox slim;
    private LinearLayout mojang, ruby;

    private static class Cape {
        String id, name;
        boolean active;
        Bitmap image;
    }

    private static class Wardrobe {
        Bitmap skin;
        boolean slim;
        final List<Cape> capes = new ArrayList<>();
    }

    @Override
    protected String title() { return "Skins"; }

    @Override
    protected void build(Context c) {
        account = account(c);
        if (account == null) {
            status("Sign in with a Microsoft account to change your skin.");
            return;
        }
        preview = new ImageView(c);
        doll = new CapeView(c, account);
        Ui.add(content, doll, LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 280), 0);
        slim = new CheckBox(c);
        slim.setText("Slim arms");
        slim.setTextColor(Ui.TEXT);
        Ui.add(content, slim);
        Ui.add(content, Ui.button(c, "Upload a skin (PNG)", true, v -> {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/png");
            startActivityForResult(pick, PICK);
        }));
        Ui.add(content, Ui.text(c, "Mojang capes", 16, Ui.TEXT));
        mojang = strip(c);
        Ui.add(content, Ui.text(c, "Ruby capes", 16, Ui.TEXT));
        ruby = strip(c);
        status("Loading...");
        Ui.run(this::read, this::show);
        loadRuby();
    }

    private LinearLayout strip(Context c) {
        HorizontalScrollView scroll = new HorizontalScrollView(c);
        LinearLayout row = Ui.row(c);
        scroll.addView(row);
        Ui.add(content, scroll);
        return row;
    }

    private Wardrobe read() throws Exception {
        JSONObject profile = new JSONObject(Net.send("GET", PROFILE, account.accessToken, null));
        Wardrobe w = new Wardrobe();
        JSONArray skins = profile.optJSONArray("skins");
        for (int i = 0; skins != null && i < skins.length(); i++) {
            JSONObject s = skins.getJSONObject(i);
            if (!"ACTIVE".equals(s.optString("state"))) continue;
            w.slim = "SLIM".equals(s.optString("variant"));
            w.skin = Ui.body(Net.bytes(s.getString("url").replace("http://", "https://")), w.slim);
        }
        JSONArray capes = profile.optJSONArray("capes");
        for (int i = 0; capes != null && i < capes.length(); i++) {
            JSONObject s = capes.getJSONObject(i);
            Cape cape = new Cape();
            cape.id = s.getString("id");
            cape.name = s.optString("alias", "Cape");
            cape.active = "ACTIVE".equals(s.optString("state"));
            cape.image = capeImage(s.getString("url").replace("http://", "https://"));
            w.capes.add(cape);
        }
        return w;
    }

    /** The visible side of a cape texture. */
    private static Bitmap capeImage(String url) {
        try {
            byte[] data = Net.bytes(url);
            Bitmap full = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (full == null) return null;
            int s = full.getWidth() / 64;
            if (s < 1 || full.getHeight() < 17 * s) return full;
            return Bitmap.createScaledBitmap(Bitmap.createBitmap(full, s, s, 10 * s, 16 * s), 80, 128, false);
        } catch (IOException e) {
            return null;
        }
    }

    private void show(Wardrobe w, String error) {
        if (!isAdded()) return;
        status(error);
        if (w == null) return;
        preview.setImageBitmap(w.skin);
        slim.setChecked(w.slim);
        mojang.removeAllViews();
        Context c = getContext();
        boolean any = false;
        for (Cape cape : w.capes) {
            any |= cape.active;
            card(mojang, cape.image, cape.name, cape.active, () -> wear(cape.id));
        }
        card(mojang, null, "No cape", !any, () -> wear(null));
    }

    private void card(LinearLayout row, Bitmap image, String name, boolean active, Runnable click) {
        Context c = row.getContext();
        LinearLayout card = Ui.column(c);
        ImageView picture = new ImageView(c);
        picture.setImageBitmap(image);
        Ui.add(card, picture, Ui.dp(c, 70), Ui.dp(c, 90), 0);
        Button button = Ui.button(c, name, active, v -> click.run());
        Ui.add(card, button);
        Ui.add(row, card);
    }

    private void wear(String cape) {
        status("Saving...");
        Ui.run(() -> {
            if (cape == null) Net.send("DELETE", PROFILE + "/capes/active", account.accessToken, null);
            else Net.send("PUT", PROFILE + "/capes/active", account.accessToken, new JSONObject().put("capeId", cape));
            return read();
        }, this::show);
    }

    private void loadRuby() {
        Ui.run(() -> {
            JSONArray all = Net.json(Site.URL + "/api/cosmetics").getJSONArray("capes");
            String mine = Net.json(Site.URL + "/api/cosmetics/player/" + account.username).optString("cape");
            List<Cape> capes = new ArrayList<>();
            for (int i = 0; i < all.length(); i++) {
                Cape cape = new Cape();
                cape.id = all.getString(i);
                if (!cape.id.matches("[A-Za-z0-9_-]+")) continue;
                cape.active = cape.id.equals(mine);
                try {
                    byte[] data = Net.bytes(Site.URL + "/cosmetics/preview/" + cape.id + ".png");
                    cape.image = BitmapFactory.decodeByteArray(data, 0, data.length);
                } catch (IOException ignored) {
                }
                capes.add(cape);
            }
            return capes;
        }, (capes, error) -> {
            if (!isAdded()) return;
            if (capes == null) {
                status("Ruby site: " + error);
                return;
            }
            ruby.removeAllViews();
            boolean any = false;
            for (Cape cape : capes) {
                any |= cape.active;
                if (cape.active) doll.show(cape.id);
                card(ruby, CapeView.front(cape.image), cape.id, cape.active, () -> wearRuby(cape.id));
            }
            card(ruby, null, "No cape", !any, () -> wearRuby(null));
        });
    }

    private void wearRuby(String cape) {
        doll.show(cape);
        status("Saving...");
        Ui.run(() -> {
            Site.prove(account, "/api/cosmetics/equip", new JSONObject().put("cape", cape == null ? JSONObject.NULL : cape));
            return true;
        }, (ok, error) -> {
            if (!isAdded()) return;
            status(ok == null ? error : "Saved. Ruby capes show in Fabric versions.");
            if (ok != null) loadRuby();
        });
    }

    @Override
    public void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || result != Activity.RESULT_OK || data == null || data.getData() == null || account == null) return;
        Context app = requireContext().getApplicationContext();
        String variant = slim.isChecked() ? "slim" : "classic";
        status("Uploading...");
        Ui.run(() -> {
            byte[] png;
            try (InputStream in = app.getContentResolver().openInputStream(data.getData())) {
                if (in == null) throw new IOException("Cannot open the file");
                png = Net.read(in);
            }
            Bitmap check = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (check == null || check.getWidth() != 64 || (check.getHeight() != 64 && check.getHeight() != 32))
                throw new IOException("A skin must be a 64x64 or 64x32 PNG");
            String mark = "ruby" + Base64.encodeToString(Net.sha1(png).getBytes("UTF-8"), Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(("--" + mark + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n" + variant
                    + "\r\n--" + mark + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes("UTF-8"));
            body.write(png);
            body.write(("\r\n--" + mark + "--\r\n").getBytes("UTF-8"));
            Net.request("POST", PROFILE + "/skins", account.accessToken, "multipart/form-data; boundary=" + mark, body.toByteArray());
            return read();
        }, this::show);
    }
}
