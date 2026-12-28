package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Base64;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;

/** The banner of the desktop home page, with the player standing on it. */
public final class Home {
    public static void banner(FrameLayout banner) {
        Context c = banner.getContext();
        banner.removeAllViews();
        WebView web = new WebView(c);
        web.getSettings().setJavaScriptEnabled(true);
        web.setBackgroundColor(0xFF3D1604);
        banner.addView(web, new FrameLayout.LayoutParams(-1, -1));
        MinecraftAccount account = Page.account(c);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                Ui.run(() -> skin(account), (String data, String error) -> {
                    if (web.isAttachedToWindow())
                        web.evaluateJavascript("start('" + (data == null ? fallback() : data) + "')", null);
                });
            }
        });
        web.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { web.destroy(); }
        });
        web.loadUrl("file:///android_asset/ruby/scene.html");
    }

    private static String skin(MinecraftAccount account) throws Exception {
        if (account == null) return fallback();
        if (account.isEly) return "data:image/png;base64," + Base64.encodeToString(Net.bytes("https://skinsystem.ely.by/skins/" + account.username + ".png"), Base64.NO_WRAP);
        String id = account.profileId.replace("-", "");
        JSONObject profile = Net.json("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
        String encoded = profile.getJSONArray("properties").getJSONObject(0).getString("value");
        String url = new JSONObject(new String(Base64.decode(encoded, Base64.DEFAULT), "UTF-8"))
                .getJSONObject("textures").getJSONObject("SKIN").getString("url");
        return "data:image/png;base64," + Base64.encodeToString(Net.bytes(url.replace("http://", "https://")), Base64.NO_WRAP);
    }

    /** Plain skin for players without one. */
    private static String fallback() {
        Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF8A5A44);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }
}
