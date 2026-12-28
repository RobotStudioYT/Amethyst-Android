package net.kdt.pojavlaunch.ruby;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.text.InputType;
import android.widget.*;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.*;

import java.util.*;

/** Discord link, tiers, capes and recording. */
public class ExtraPage extends Page {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ruby_extra", 0); }

    /** The linked player, else the one with this Minecraft name, else null. */
    static JSONObject player(Context c, String name) throws Exception {
        String id = prefs(c).getString("discordId", "");
        JSONArray all = new JSONArray(Net.text(Site.URL + "/api/players"));
        for (int i = 0; i < all.length(); i++) {
            JSONObject p = all.getJSONObject(i);
            if (id.isEmpty() ? p.optString("username").equalsIgnoreCase(name) : p.optString("discordId").equals(id)) return p;
        }
        return null;
    }

    @Override protected String title() { return "Extra"; }

    @Override protected void build(Context c) {
        MinecraftAccount account = account(c);
        section(c, "Recording");
        toggle(c, "replay", "Record replays with Flashback (may not work on phones)", false);
        if (account == null) { status("Sign in to use Discord, tiers and capes"); return; }

        section(c, "Discord and tiers");
        EditText id = new EditText(c);
        id.setHint("Discord user ID");
        id.setInputType(InputType.TYPE_CLASS_NUMBER);
        id.setTextColor(Ui.TEXT);
        id.setHintTextColor(Ui.MUTED);
        id.setText(prefs(c).getString("discordId", ""));
        Ui.add(content, id);
        TextView tier = Ui.text(c, "", 13, Ui.MUTED);
        Button kit = Ui.button(c, "Choose kit", false, v -> {});
        Runnable load = () -> {
            tier.setText("Loading...");
            Ui.run(() -> player(c, account.username), (JSONObject p, String error) -> {
                if (p == null) { tier.setText(error != null ? error : "Not registered in Ruby Tiers"); return; }
                JSONObject tiers = p.optJSONObject("tiers");
                List<String> ranked = new ArrayList<>();
                if (tiers != null) for (Iterator<String> it = tiers.keys(); it.hasNext(); ) {
                    String k = it.next();
                    if (!k.equals("overall") && !tiers.optString(k).equals("Unranked")) ranked.add(k);
                }
                String chosen = prefs(c).getString("kit", "sword");
                tier.setText(p.optString("username") + " - " + chosen + ": " + (tiers == null ? "Unranked" : tiers.optString(chosen, "Unranked")));
                kit.setOnClickListener(v -> {
                    String[] names = new String[ranked.size()];
                    for (int i = 0; i < names.length; i++) names[i] = ranked.get(i) + "  " + tiers.optString(ranked.get(i));
                    new AlertDialog.Builder(c).setTitle("Kit").setItems(names, (d, i) -> {
                        prefs(c).edit().putString("kit", ranked.get(i)).apply();
                        tier.setText(p.optString("username") + " - " + names[i]);
                    }).show();
                });
            });
        };
        Ui.add(content, Ui.button(c, "Link Discord", true, v -> {
            prefs(c).edit().putString("discordId", id.getText().toString().trim()).apply();
            load.run();
        }));
        Ui.add(content, tier);
        Ui.add(content, kit);
        toggle(c, "showMine", "Show my tier", true);
        toggle(c, "showOthers", "Show other players' tiers", true);
        load.run();

        section(c, "Capes");
        Ui.add(content, Ui.button(c, "Remove cape", false, v -> equip(account, null)));
        Ui.run(() -> new JSONObject(Net.text(Site.URL + "/api/cosmetics")).getJSONArray("capes"), (JSONArray capes, String error) -> {
            if (capes == null) { status(error); return; }
            for (int i = 0; i < capes.length(); i++) cape(c, account, capes.optString(i));
        });
    }

    private void cape(Context c, MinecraftAccount account, String name) {
        LinearLayout row = Ui.row(c);
        ImageView picture = new ImageView(c);
        Ui.add(row, picture, Ui.dp(c, 60), Ui.dp(c, 90), 0);
        Ui.add(row, Ui.button(c, "Wear " + name, false, v -> equip(account, name)));
        Ui.add(content, row);
        Ui.run(() -> Net.bytes(Site.URL + "/cosmetics/preview/" + name + ".png"), (byte[] png, String error) -> {
            if (png != null) picture.setImageBitmap(BitmapFactory.decodeByteArray(png, 0, png.length));
        });
    }

    private void equip(MinecraftAccount account, String name) {
        status("Saving...");
        Ui.run(() -> {
            Site.prove(account, "/api/cosmetics/equip", new JSONObject().put("cape", name == null ? JSONObject.NULL : name));
            return true;
        }, (Boolean ok, String error) -> status(ok != null ? "Saved" : error));
    }

    private void section(Context c, String name) { Ui.add(content, Ui.text(c, name, 17, Ui.ACCENT)); }

    private void toggle(Context c, String key, String label, boolean initial) {
        Switch s = new Switch(c);
        s.setText(label);
        s.setTextColor(Ui.TEXT);
        s.setChecked(prefs(c).getBoolean(key, initial));
        s.setOnCheckedChangeListener((v, on) -> prefs(c).edit().putBoolean(key, on).apply());
        Ui.add(content, s);
    }
}
