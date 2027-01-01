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
        // Only a Discord account that sent the one-time code counts
        String id = new JSONObject(Net.text(Site.URL + "/api/link/" + name)).optString("discordId");
        if (id.isEmpty()) return null;
        JSONArray all = new JSONArray(Net.text(Site.URL + "/api/players"));
        for (int i = 0; i < all.length(); i++) {
            JSONObject p = all.getJSONObject(i);
            if (p.optString("discordId").equals(id)) return p;
        }
        return null;
    }

    @Override protected String title() { return "Extra"; }

    @Override protected void build(Context c) {
        MinecraftAccount account = account(c);
        section(c, "Recording");
        toggle(c, "replay", "Ruby Replay: record servers", false);
        Ui.add(content, Ui.text(c, "Fabric 1.21.11 فقط. التسجيل لا يعمل على: بقية الإصدارات، Vanilla وOptiFine وForge وNeoForge، وQuilt غير مجرب. للمشاهدة اترك الزر مفعلاً واضغط Ruby Replays في القائمة الرئيسية للعبة.", 12, Ui.MUTED));
        if (account == null) { status("Sign in to use Discord, tiers and capes"); return; }

        section(c, "Discord and tiers");
        EditText id = new EditText(c);
        id.setHint("Discord user ID");
        id.setInputType(InputType.TYPE_CLASS_NUMBER);
        id.setTextColor(Ui.TEXT);
        id.setHintTextColor(Ui.MUTED);
        id.setText(prefs(c).getString("discordId", ""));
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
        LinearLayout linkRow = Ui.row(c);
        Button link = Ui.button(c, "Link Discord", true, v -> {
            prefs(c).edit().putString("discordId", id.getText().toString().trim()).apply();
            load.run();
        });
        android.graphics.drawable.LayerDrawable blue = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{Ui.box(c, 0xFF2C338F, 10), Ui.box(c, 0xFF5865F2, 10)});
        blue.setLayerInset(1, 0, 0, 0, Ui.dp(c, 3));
        link.setBackground(blue);
        Fx.shine(link);
        Ui.add(linkRow, link, 0, Ui.dp(c, 44), 1);
        Ui.add(linkRow, Ui.button(c, "?", false, v -> new AlertDialog.Builder(c)
                .setTitle("Discord ID")
                .setMessage("١. افتح Discord واضغط صورتك تحت (You).\n٢. اضغط الترس ⚙ ثم Advanced.\n٣. فعّل Developer Mode.\n٤. ارجع لملفك، اضغط ⋯ ثم Copy User ID.\n٥. الصقه هنا واضغط Link Discord.\n\n1. Open Discord and tap your avatar (You).\n2. Tap the gear, then Advanced.\n3. Turn on Developer Mode.\n4. Back on your profile, tap ⋯ then Copy User ID.\n5. Paste it here and tap Link Discord.")
                .setPositiveButton("OK", null).show()), Ui.dp(c, 48), Ui.dp(c, 44), 0);
        Ui.add(content, Ui.button(c, "Link Discord", true, v -> {
            status("Getting a code...");
            Ui.run(() -> new JSONObject(Site.prove(account, "/api/link/start", new JSONObject())).getString("code"), (String code, String error) -> {
                if (code == null) { status(error); return; }
                status("");
                ((android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE))
                        .setPrimaryClip(android.content.ClipData.newPlainText("Ruby", code));
                new AlertDialog.Builder(c).setTitle(code)
                        .setMessage("انسخنا الكود. أرسله في أي روم بسيرفر Ruby خلال 30 ثانية، وبعدها اضغط تم.\nلا ترسل أبداً كود أعطاك إياه شخص ثاني.\n\nSend this code in the Ruby Discord within 30 seconds, then tap Done. Never send a code someone else gave you.")
                        .setPositiveButton("تم / Done", (d, i) -> load.run()).show();
            });
        }));
        Ui.add(content, tier);
        Ui.add(content, kit);
        toggle(c, "showMine", "Show my tier", true);
        toggle(c, "showOthers", "Show other players' tiers", true);
        load.run();

        section(c, "Capes");
        CapeView doll = new CapeView(c, account);
        Ui.add(content, doll, LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 280), 0);
        HorizontalScrollView scroll = new HorizontalScrollView(c);
        LinearLayout picks = Ui.row(c);
        scroll.addView(picks);
        Ui.add(content, scroll);
        Ui.add(content, Ui.button(c, "Remove cape", false, v -> { doll.show(null); equip(account, null); }));
        Ui.run(() -> {
            JSONArray capes = new JSONObject(Net.text(Site.URL + "/api/cosmetics")).getJSONArray("capes");
            doll.post(() -> {
                for (int i = 0; i < capes.length(); i++) cape(c, account, doll, picks, capes.optString(i));
            });
            return new JSONObject(Net.text(Site.URL + "/api/cosmetics/player/" + account.username)).optString("cape");
        }, (String mine, String error) -> { if (mine != null) doll.show(mine); else status(error); });
    }

    private void cape(Context c, MinecraftAccount account, CapeView doll, LinearLayout picks, String name) {
        ImageButton pick = new ImageButton(c);
        pick.setBackground(Ui.box(c, Ui.PANEL, 10));
        pick.setContentDescription(name);
        pick.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pick.setOnClickListener(v -> { doll.show(name); equip(account, name); });
        Ui.add(picks, pick, Ui.dp(c, 68), Ui.dp(c, 96), 0);
        ((LinearLayout.LayoutParams) pick.getLayoutParams()).rightMargin = Ui.dp(c, 8);
        Ui.run(() -> Net.bytes(Site.URL + "/cosmetics/preview/" + name + ".png"), (byte[] png, String error) -> {
            if (png != null) pick.setImageBitmap(CapeView.front(BitmapFactory.decodeByteArray(png, 0, png.length)));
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
