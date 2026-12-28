package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONArray;
import org.json.JSONObject;

/** The banner of the desktop home page, with the player standing on it. */
public final class Home {
    public static void banner(FrameLayout banner) {
        Context c = banner.getContext();
        banner.removeAllViews();
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF4A1526, 0xFF211015, Ui.PANEL});
        back.setCornerRadius(Ui.dp(c, 16));
        banner.setBackground(back);

        MinecraftAccount account = Page.account(c);
        LinearLayout words = Ui.column(c);
        words.addView(Ui.text(c, "Ruby Launcher", 24, Ui.TEXT));
        words.addView(Ui.text(c, account == null ? "Sign in to start playing" : "Welcome back, " + account.username, 13, Ui.MUTED));
        FrameLayout.LayoutParams left = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT);
        int pad = Ui.dp(c, 18);
        left.setMargins(pad, pad, pad, pad);
        banner.addView(words, left);
        if (account == null) return;

        ImageView player = new ImageView(c);
        FrameLayout.LayoutParams right = new FrameLayout.LayoutParams(Ui.dp(c, 120),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.RIGHT);
        right.setMargins(0, pad, pad * 2, pad);
        banner.addView(player, right);
        Ui.run(() -> {
            String id = account.profileId.replace("-", "");
            JSONObject profile = Net.json("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
            String encoded = profile.getJSONArray("properties").getJSONObject(0).getString("value");
            JSONObject skin = new JSONObject(new String(android.util.Base64.decode(encoded, android.util.Base64.DEFAULT), "UTF-8"))
                    .getJSONObject("textures").getJSONObject("SKIN");
            JSONObject meta = skin.optJSONObject("metadata");
            return Ui.body(Net.bytes(skin.getString("url").replace("http://", "https://")),
                    meta != null && "slim".equals(meta.optString("model")));
        }, (Bitmap image, String error) -> player.setImageBitmap(image));
    }
}
